package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PopoverRenderRow(
    val key: String,
    val item: VitroGlassPopoverItem,
    val parentIndex: Int,
    val isSubItem: Boolean,
)

internal class PopoverHighlightBrushCache {
    var top: Float = Float.NaN
    var bottom: Float = Float.NaN
    var brush: Brush? = null
}

/**
 * Live GPU DisplayList portal capturing a trigger capsule's pure foreground (text, dots, dividers,
 * icons) without glass or blur, matching Glasmio's `ToolbarMenuPortal` for zero-seam morph handoff.
 */
@Stable
class PopoverAnchorPortal internal constructor(
    val layer: GraphicsLayer,
    val cropRectProvider: () -> Rect,
) {
    /** Monotonic plain-field counter bumped on foreground redraws (zero Compose snapshot writes). */
    var version: Long = 0L
        internal set

    fun markUpdated() {
        version++
    }
}

internal class PopoverBlurEffectCache {
    var lastQuant: Int = 0
    var lastClampMode: Boolean = false
    var effect: androidx.compose.ui.graphics.RenderEffect? = null

    fun resolveBlurEffect(
        blurDp: Float,
        densityVal: Float,
        enabled: Boolean,
        clampEdges: Boolean = false,
    ): androidx.compose.ui.graphics.RenderEffect? {
        val rawPx = blurDp * densityVal
        if (!enabled || !rawPx.isFinite() || rawPx <= 0.12f) {
            if (lastQuant != 0) {
                lastQuant = 0
                effect = null
            }
            return null
        }
        // Fine sub-pixel quantization below 3px avoids any abrupt focus snap on text settle, while
        // stepping smoothly up to 48px (supports full 8dp Glasmio optical defocus on high-DPI displays).
        val clampedPx = rawPx.coerceAtMost(48f)
        val q = when {
            clampedPx < 3f -> (clampedPx * 4f).roundToInt().coerceAtLeast(1)
            clampedPx < 12f -> 12 + ((clampedPx - 3f) * 2f).roundToInt().coerceAtLeast(0)
            else -> 30 + (clampedPx - 12f).roundToInt().coerceAtLeast(0)
        }
        if (q != lastQuant || clampEdges != lastClampMode || effect == null) {
            val rPx = when {
                q <= 12 -> q * 0.25f
                q <= 30 -> 3f + (q - 12) * 0.5f
                else -> 12f + (q - 30).toFloat()
            }
            val tileMode = if (clampEdges) AndroidShader.TileMode.CLAMP else AndroidShader.TileMode.DECAL
            effect = runCatching {
                AndroidRenderEffect
                    .createBlurEffect(rPx.coerceAtLeast(0.12f), rPx.coerceAtLeast(0.12f), tileMode)
                    .asComposeRenderEffect()
            }.getOrNull()
            lastQuant = q
            lastClampMode = clampEdges
        }
        return effect
    }
}

/**
 * Foreground curved-meniscus lens refraction AGSL shader (ported from Glasmio's quarter-circle
 * morph lens profile, Apache 2.0). Applied ONLY during the ~200ms active Grow morph window when
 * `morphLensHeightPx > 0.5f`, bending interior menu glyphs organically along the rounded glass
 * droplet rim before chaining with native Glasmio `contentBlur + portalBlur`. Automatically
 * returns `null` (0 GPU cost) at rest.
 */
private const val FOREGROUND_MORPH_LENS_AGSL = """
uniform shader content;
uniform float2 uViewSize;
uniform float2 uScale;
uniform float2 uHalfScreen;
uniform float2 uRadiiScreen;
uniform float2 uLens;

half4 main(float2 coord) {
    float2 pScreen = (coord - uViewSize * 0.5) * uScale;
    float2 r = clamp(uRadiiScreen, float2(1.0), max(uHalfScreen, float2(1.0)));
    float rMin = min(r.x, r.y);
    float2 invAxis = rMin / r;
    float2 q = abs(pScreen * invAxis) - (uHalfScreen * invAxis) + rMin;
    float sdIso = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rMin;
    float2 posN = max(q, 0.0);
    float posLen = length(posN);
    float2 nIso = posLen > 0.0001 ? (posN / posLen) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    nIso *= float2(pScreen.x < 0.0 ? -1.0 : 1.0, pScreen.y < 0.0 ? -1.0 : 1.0);
    float2 grad = nIso * invAxis;
    float gradLen = max(length(grad), 0.0001);
    float sd = sdIso / gradLen;
    float2 dir = grad / gradLen;

    float inset = max(-sd, 0.0);
    float mu = clamp(inset / max(uLens.x, 1.0), 0.0, 1.0);
    float mProf = 1.0 - sqrt(max(mu * (2.0 - mu), 0.0));
    float2 shiftScreen = -dir * (uLens.y * mProf);
    float2 sampleCoord = clamp(coord + shiftScreen / max(uScale, float2(0.05)), float2(0.0), uViewSize);
    return content.eval(sampleCoord);
}
"""

internal class PopoverContentOpticalEffectCache {
    private val blurCache = PopoverBlurEffectCache()
    private var lensShader: RuntimeShader? = null
    private var lensShaderFailed = false
    private var lastBlurQuant = 0
    private var lastBlurEffect: AndroidRenderEffect? = null

    fun resolveEffect(
        blurDp: Float,
        densityVal: Float,
        lensHeightPx: Float,
        lensAmountPx: Float,
        viewWidthPx: Float,
        viewHeightPx: Float,
        scaleX: Float,
        scaleY: Float,
        panelWidthPx: Float,
        panelHeightPx: Float,
        radiusXPx: Float,
        radiusYPx: Float,
        enableMeniscusLens: Boolean,
    ): androidx.compose.ui.graphics.RenderEffect? {
        val useLens = enableMeniscusLens &&
            !lensShaderFailed &&
            lensHeightPx > 0.75f &&
            lensAmountPx > 0.25f &&
            viewWidthPx > 2f &&
            viewHeightPx > 2f &&
            scaleX > 0.05f &&
            scaleY > 0.05f &&
            panelWidthPx > 4f &&
            panelHeightPx > 4f

        if (!useLens) {
            return blurCache.resolveBlurEffect(blurDp = blurDp, densityVal = densityVal, enabled = true)
        }

        val shader = lensShader ?: runCatching { RuntimeShader(FOREGROUND_MORPH_LENS_AGSL) }
            .onFailure { lensShaderFailed = true }
            .getOrNull()
            ?.also { lensShader = it }
            ?: return blurCache.resolveBlurEffect(blurDp = blurDp, densityVal = densityVal, enabled = true)

        val rawBlurPx = (blurDp * densityVal).coerceAtMost(48f)
        val blurEff: AndroidRenderEffect? = if (rawBlurPx.isFinite() && rawBlurPx > 0.12f) {
            val q = when {
                rawBlurPx < 3f -> (rawBlurPx * 4f).roundToInt().coerceAtLeast(1)
                rawBlurPx < 12f -> 12 + ((rawBlurPx - 3f) * 2f).roundToInt().coerceAtLeast(0)
                else -> 30 + (rawBlurPx - 12f).roundToInt().coerceAtLeast(0)
            }
            if (q != lastBlurQuant || lastBlurEffect == null) {
                val rPx = when {
                    q <= 12 -> q * 0.25f
                    q <= 30 -> 3f + (q - 12) * 0.5f
                    else -> 12f + (q - 30).toFloat()
                }
                lastBlurEffect = runCatching {
                    AndroidRenderEffect.createBlurEffect(
                        rPx.coerceAtLeast(0.12f),
                        rPx.coerceAtLeast(0.12f),
                        AndroidShader.TileMode.DECAL,
                    )
                }.getOrNull()
                lastBlurQuant = q
            }
            lastBlurEffect
        } else {
            if (lastBlurQuant != 0) {
                lastBlurQuant = 0
                lastBlurEffect = null
            }
            null
        }

        return runCatching {
            val fgLensAmount = (lensAmountPx * 1.45f).coerceAtMost(15f * densityVal)
            shader.setFloatUniform("uViewSize", viewWidthPx, viewHeightPx)
            shader.setFloatUniform("uScale", scaleX, scaleY)
            shader.setFloatUniform("uHalfScreen", panelWidthPx * 0.5f, panelHeightPx * 0.5f)
            shader.setFloatUniform("uRadiiScreen", radiusXPx.coerceAtLeast(1f), radiusYPx.coerceAtLeast(1f))
            shader.setFloatUniform("uLens", lensHeightPx, fgLensAmount)
            val lensEff = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
            val combined = if (blurEff != null) {
                AndroidRenderEffect.createChainEffect(lensEff, blurEff)
            } else {
                lensEff
            }
            combined.asComposeRenderEffect()
        }.getOrElse {
            blurCache.resolveBlurEffect(blurDp = blurDp, densityVal = densityVal, enabled = true)
        }
    }
}

internal fun resolvePopoverStableTint(
    usingFallback: Boolean,
    isDark: Boolean,
    blurLevel: Float,
    baseTintAlpha: Float,
    tintOverride: Color,
): Color = if (tintOverride.isSpecified) {
    if (usingFallback) {
        tintOverride.copy(alpha = (tintOverride.alpha + 0.36f).coerceIn(0.62f, 0.94f))
    } else {
        tintOverride
    }
} else if (usingFallback) {
    val restingFallbackAlpha = (0.52f + blurLevel * 0.42f).coerceIn(0.45f, 0.96f)
    if (isDark) {
        Color(0xFF23252E).copy(alpha = (restingFallbackAlpha + 0.10f).coerceAtMost(0.95f))
    } else {
        Color(0xFFF8F9FC).copy(alpha = (restingFallbackAlpha + 0.08f).coerceAtMost(0.97f))
    }
} else if (isDark) {
    ios27ChromeTint((baseTintAlpha + 0.08f).coerceAtMost(0.62f), isDark = true)
} else {
    ios27ChromeTint(baseTintAlpha, isDark = false)
}

internal fun resolveChildSubmenuStableTint(
    stablePopoverTint: Color,
    isDark: Boolean,
    blurLevel: Float,
    tintOverride: Color,
    usingFallback: Boolean,
): Color {
    if (usingFallback) return stablePopoverTint
    val blur = blurLevel.coerceIn(0f, 1f)
    val ease = 0.25f * blur + 0.75f * blur * blur
    return when {
        tintOverride.isSpecified && tintOverride.alpha <= 0.001f -> Color.Transparent
        tintOverride.isSpecified ->
            stablePopoverTint.copy(
                alpha = ((stablePopoverTint.alpha / 0.85f) + 0.04f).coerceIn(0.18f, 0.88f),
            )
        isDark ->
            // Match L1 SinglePassAgslPopoverGlass dark thick-glass depth (#1C1D27 @ 0.48..0.62)
            // with a subtle stacked-card lift (#21232E) while compensating for SinglePassAgslLiquidGlass's
            // 0.85x tint-alpha scaling so cascaded submenus never wash out over bright covers.
            Color(0xFF21232E).copy(alpha = (0.62f + ease * 0.16f).coerceIn(0.62f, 0.78f))
        else ->
            Color(0xFFFCFDFF).copy(alpha = (0.52f + ease * 0.16f).coerceIn(0.52f, 0.68f))
    }
}

internal fun createPopoverChildOpticalRimBrush(isDark: Boolean, hasLightInk: Boolean): Brush =
    if (isDark || hasLightInk) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.18f),
            0.35f to Color.White.copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = 0.12f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.82f),
            0.38f to Color.Black.copy(alpha = 0.06f),
            1f to Color.Black.copy(alpha = 0.10f),
        )
    }

internal fun DrawScope.drawPopoverHoverHighlightPill(
    highlightPath: Path,
    brushCache: PopoverHighlightBrushCache,
    isLight: Boolean,
    hasLightInk: Boolean,
    hlAlpha: Float,
    hlTop: Float,
    hlHeight: Float,
) {
    if (hlAlpha <= 0.01f || hlHeight <= 2f) return
    val hInset = 6.dp.toPx()
    val vInset = 1.dp.toPx()
    val pillRect = Rect(
        left = hInset,
        top = hlTop + vInset,
        right = (size.width - hInset).coerceAtLeast(hInset + 4f),
        bottom = hlTop + hlHeight - vInset,
    )
    val pillRadius = minOf(
        18.dp.toPx(),
        (pillRect.height * 0.44f).coerceAtLeast(10f),
    )
    highlightPath.reset()
    highlightPath.addRoundRect(RoundRect(pillRect, CornerRadius(pillRadius, pillRadius)))
    val fillBrush = if (brushCache.brush != null &&
        abs(brushCache.top - pillRect.top) <= 0.5f &&
        abs(brushCache.bottom - pillRect.bottom) <= 0.5f
    ) {
        brushCache.brush!!
    } else {
        (if (isLight && !hasLightInk) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.065f),
                    Color.Black.copy(alpha = 0.085f),
                ),
                startY = pillRect.top,
                endY = pillRect.bottom,
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.11f),
                ),
                startY = pillRect.top,
                endY = pillRect.bottom,
            )
        }).also {
            brushCache.top = pillRect.top
            brushCache.bottom = pillRect.bottom
            brushCache.brush = it
        }
    }
    drawPath(path = highlightPath, brush = fillBrush, alpha = hlAlpha.coerceIn(0f, 1f))
}

enum class VitroPopoverPlacement {
    CoverAnchor,
    AdjacentVertical,
}

internal data class PopoverParentFrameLayout(
    val startRect: Rect,
    val startW: Float,
    val startH: Float,
    val endW: Float,
    val endH: Float,
    val anchoredBottom: Boolean,
    val baseLeft: Float,
    val baseTop: Float,
    val curW: Float,
    val curH: Float,
    val curLeft: Float,
    val curTop: Float,
    val curCx: Float,
    val curCy: Float,
)

internal fun computePopoverParentFrameLayout(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    fallbackAnchorPx: Float,
    effectiveWidthPx: Int,
    contentHeightPx: Int,
    directStartRect: Rect?,
    rawAnchor: Rect?,
    overlayOriginInRoot: Offset,
    widthMorphT: Float,
    heightMorphT: Float,
    centerT: Float,
    parentInsetPx: Float,
    parentRisePx: Float,
    pParentLayout: Float,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    anchorGapPx: Float = 0f,
    bottomClearancePx: Float = 0f,
): PopoverParentFrameLayout {
    val endW = (directStartRect?.width ?: effectiveWidthPx.toFloat()).coerceAtLeast(1f)
    val endH = (directStartRect?.height ?: contentHeightPx.toFloat()).coerceAtLeast(1f)

    val anchorRect = if (rawAnchor != null && rawAnchor != Rect.Zero) {
        rawAnchor.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
    } else {
        Rect(
            left = overlayWf - marginPx - fallbackAnchorPx,
            top = marginPx + fallbackAnchorPx,
            right = overlayWf - marginPx,
            bottom = marginPx + fallbackAnchorPx * 2f,
        )
    }

    val maxEndLeft = (overlayWf - marginPx - endW).coerceAtLeast(marginPx)
    val maxEndTop = (overlayHf - marginPx - endH).coerceAtLeast(marginPx)
    val anchoredCentered = kotlin.math.abs(anchorRect.center.x - overlayWf * 0.5f) <= overlayWf * 0.14f
    val anchoredRight = !anchoredCentered && anchorRect.center.x >= overlayWf * 0.5f
    val anchoredBottom: Boolean
    val endLeft: Float
    val endTop: Float
    val startRect: Rect

    if (placement == VitroPopoverPlacement.AdjacentVertical && directStartRect == null) {
        val effectiveBottomLimit = (overlayHf - maxOf(marginPx, bottomClearancePx))
            .coerceAtLeast(marginPx + endH)
        val belowTop = anchorRect.bottom + anchorGapPx
        val aboveTop = anchorRect.top - anchorGapPx - endH
        val fitsBelow = belowTop + endH <= effectiveBottomLimit
        val fitsAbove = aboveTop >= marginPx
        val openAbove = !fitsBelow && (
            fitsAbove || (anchorRect.top - marginPx) > (effectiveBottomLimit - anchorRect.bottom)
            )
        anchoredBottom = openAbove
        endLeft = when {
            anchoredCentered -> (anchorRect.center.x - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
            anchoredRight -> (anchorRect.right - endW).coerceIn(marginPx, maxEndLeft)
            else -> anchorRect.left.coerceIn(marginPx, maxEndLeft)
        }
        val maxBelowTop = (effectiveBottomLimit - endH).coerceAtLeast(marginPx)
        endTop = if (openAbove) {
            aboveTop.coerceIn(marginPx, maxEndTop)
        } else {
            belowTop.coerceIn(marginPx, maxBelowTop)
        }
        val seedW = minOf(anchorRect.width * 0.72f, endW).coerceAtLeast(48f)
        val seedH = minOf(endH * 0.34f, 44f).coerceAtLeast(24f)
        val seedLeft = when {
            anchoredCentered -> (anchorRect.center.x - seedW * 0.5f).coerceIn(marginPx, (overlayWf - marginPx - seedW).coerceAtLeast(marginPx))
            anchoredRight -> (endLeft + endW - seedW).coerceIn(marginPx, (overlayWf - marginPx - seedW).coerceAtLeast(marginPx))
            else -> endLeft
        }
        val seedTop = if (openAbove) (endTop + endH - seedH) else endTop
        startRect = Rect(seedLeft, seedTop, seedLeft + seedW, seedTop + seedH)
    } else {
        anchoredBottom = anchorRect.center.y >= overlayHf * 0.55f
        endLeft = when {
            directStartRect != null -> directStartRect.left.coerceIn(4f, (overlayWf - endW - 4f).coerceAtLeast(4f))
            anchoredCentered -> (anchorRect.center.x - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
            anchoredRight -> (anchorRect.right - endW).coerceIn(marginPx, maxEndLeft)
            else -> anchorRect.left.coerceIn(marginPx, maxEndLeft)
        }
        endTop = if (directStartRect != null) {
            directStartRect.top.coerceIn(4f, (overlayHf - endH - 4f).coerceAtLeast(4f))
        } else if (anchoredBottom) {
            (anchorRect.bottom - endH).coerceIn(marginPx, maxEndTop)
        } else {
            anchorRect.top.coerceIn(marginPx, maxEndTop)
        }
        startRect = anchorRect
    }

    val startW = startRect.width.coerceAtLeast(16f)
    val startH = startRect.height.coerceAtLeast(16f)

    val baseCurW = lerpFloat(startW, endW, widthMorphT)
        .coerceIn(16f, (overlayWf - 8f).coerceAtLeast(16f))
    val curW = (baseCurW - parentInsetPx * 2f * pParentLayout).coerceAtLeast(16f)
    val curH = lerpFloat(startH, endH, heightMorphT)
        .coerceIn(16f, (overlayHf - 8f).coerceAtLeast(16f))
    val endCx = endLeft + endW * 0.5f
    val endCy = endTop + endH * 0.5f
    val rawCurCx = lerpFloat(startRect.center.x, endCx, centerT)
    val rawCurCy = lerpFloat(startRect.center.y, endCy, centerT)

    val baseLeft = (rawCurCx - baseCurW * 0.5f).coerceIn(4f, (overlayWf - baseCurW - 4f).coerceAtLeast(4f))
    val baseTop = (rawCurCy - curH * 0.5f).coerceIn(4f, (overlayHf - curH - 4f).coerceAtLeast(4f))
    val curLeft = (baseLeft + parentInsetPx * pParentLayout).coerceIn(4f, (overlayWf - curW - 4f).coerceAtLeast(4f))
    val curTop = (baseTop - parentRisePx * pParentLayout).coerceIn(4f, (overlayHf - curH - 4f).coerceAtLeast(4f))

    return PopoverParentFrameLayout(
        startRect = startRect,
        startW = startW,
        startH = startH,
        endW = endW,
        endH = endH,
        anchoredBottom = anchoredBottom,
        baseLeft = baseLeft,
        baseTop = baseTop,
        curW = curW,
        curH = curH,
        curLeft = curLeft,
        curTop = curTop,
        curCx = curLeft + curW * 0.5f,
        curCy = curTop + curH * 0.5f,
    )
}

internal data class PopoverChildCascadeLayout(
    val curLeft: Float,
    val curTop: Float,
    val curW: Float,
    val curH: Float,
)

internal fun computePopoverChildCascadeLayout(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    density: Density,
    childWInt: Int,
    childContentHeightPx: Int,
    lastExpandedParentIndex: Int,
    tappedLocalBounds: Pair<Float, Float>?,
    parentFrame: PopoverParentFrameLayout,
    cascadeProgress: Float,
    isDirectExitingFromChild: Boolean,
    visible: Boolean,
    directExitStartRect: Rect? = null,
): PopoverChildCascadeLayout {
    val childEndH = childContentHeightPx.toFloat().coerceAtLeast(44f)
    val defaultRowH = with(density) { 46.dp.toPx() }
    val defaultRowTop = with(density) { 5.dp.toPx() } + lastExpandedParentIndex * defaultRowH
    val rowLocalTop = tappedLocalBounds?.first ?: defaultRowTop
    val rowH = tappedLocalBounds?.second ?: defaultRowH

    // Compensate for the child Column's top `Spacer(5.dp)` so at cascadeProgress == 0
    // the L2 back-header text sits at the exact 0px vertical coordinate of the L1 parent row!
    val topLipPx = with(density) { 5.dp.toPx() }
    val childStartTop = (parentFrame.baseTop + rowLocalTop - topLipPx).coerceAtLeast(marginPx)
    val childStartH = (rowH + topLipPx * 2f).coerceAtLeast(with(density) { 54.dp.toPx() })
    val desiredChildTop = if (!parentFrame.anchoredBottom) {
        if (lastExpandedParentIndex == 0) {
            parentFrame.baseTop + topLipPx
        } else {
            childStartTop + with(density) { 2.dp.toPx() }
        }
    } else {
        (parentFrame.baseTop + rowLocalTop + rowH - childEndH).coerceAtLeast(marginPx)
    }
    val maxChildTop = (overlayHf - marginPx - childEndH).coerceAtLeast(marginPx)
    val childEndTop = desiredChildTop.coerceIn(marginPx, maxChildTop)

    return if (isDirectExitingFromChild || !visible) {
        // Tuck Level 2 briskly into the shrinking Level 1 frame during the first ~75% of cascadeProgress
        // so it NEVER balloons wider/taller than the anchor orb or overflows the bottom-right screen edge.
        val rawT = cascadeProgress.coerceIn(0f, 1f)
        val tuckLinear = ((rawT - 0.16f) / 0.84f).coerceIn(0f, 1f)
        val t = tuckLinear * tuckLinear * (3f - 2f * tuckLinear)

        val openW = (directExitStartRect?.width ?: childWInt.toFloat()).coerceAtLeast(16f)
        val openH = (directExitStartRect?.height ?: childEndH).coerceAtLeast(16f)
        val openLeft = (directExitStartRect?.left ?: parentFrame.baseLeft)
            .coerceIn(marginPx, (overlayWf - marginPx - openW).coerceAtLeast(marginPx))
        val openTop = (directExitStartRect?.top ?: childEndTop)
            .coerceIn(marginPx, (overlayHf - marginPx - openH).coerceAtLeast(marginPx))

        val childCurW = lerpFloat(parentFrame.curW, openW, t)
            .coerceIn(16f, (overlayWf - marginPx * 2f).coerceAtLeast(16f))
        val childCurH = lerpFloat(parentFrame.curH, openH, t)
            .coerceIn(16f, (overlayHf - marginPx * 2f).coerceAtLeast(16f))
        val curLeft = lerpFloat(parentFrame.curLeft, openLeft, t)
            .coerceIn(4f, (overlayWf - marginPx - childCurW).coerceAtLeast(4f))
        val curTop = lerpFloat(parentFrame.curTop, openTop, t)
            .coerceIn(4f, (overlayHf - marginPx - childCurH).coerceAtLeast(4f))
        PopoverChildCascadeLayout(
            curLeft = curLeft,
            curTop = curTop,
            curW = childCurW,
            curH = childCurH,
        )
    } else {
        val childCurW = childWInt.toFloat()
        PopoverChildCascadeLayout(
            curLeft = parentFrame.baseLeft.coerceIn(4f, (overlayWf - childCurW - 4f).coerceAtLeast(4f)),
            curTop = lerpFloat(childStartTop, childEndTop, cascadeProgress),
            curW = childCurW,
            curH = lerpFloat(childStartH, childEndH, cascadeProgress)
                .coerceIn(16f, (overlayHf - 8f).coerceAtLeast(16f)),
        )
    }
}

internal fun resolveMorphPanelStartRect(
    rawAnchor: Rect?,
    overlayOriginInRoot: Offset,
    marginPx: Float,
    fallbackAnchorPx: Float,
): Rect = if (rawAnchor != null && rawAnchor != Rect.Zero) {
    rawAnchor.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
} else {
    Rect(
        left = marginPx,
        top = marginPx + fallbackAnchorPx,
        right = marginPx + fallbackAnchorPx * 3f,
        bottom = marginPx + fallbackAnchorPx * 2f,
    )
}

internal data class PopoverTargetGeometry(
    val anchorRect: Rect,
    val targetRect: Rect,
    val anchoredBottom: Boolean,
)

internal fun resolvePopoverTargetGeometry(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    fallbackAnchorPx: Float,
    effectiveWidthPx: Int,
    contentHeightPx: Int,
    rawAnchor: Rect?,
    overlayOriginInRoot: Offset,
    placement: VitroPopoverPlacement,
    opening: LiquidGlassPopupOpening,
    anchorGapPx: Float,
    bottomClearancePx: Float,
    neckAnchorCenterX: Float? = null,
): PopoverTargetGeometry {
    val endW = effectiveWidthPx.toFloat().coerceAtLeast(1f)
    val endH = contentHeightPx.toFloat().coerceAtLeast(1f)
    val anchorRect = if (rawAnchor != null && rawAnchor != Rect.Zero) {
        rawAnchor.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
    } else {
        Rect(
            left = overlayWf - marginPx - fallbackAnchorPx,
            top = marginPx + fallbackAnchorPx,
            right = overlayWf - marginPx,
            bottom = marginPx + fallbackAnchorPx * 2f,
        )
    }
    val maxEndLeft = (overlayWf - marginPx - endW).coerceAtLeast(marginPx)
    val maxEndTop = (overlayHf - marginPx - endH).coerceAtLeast(marginPx)
    val isAdjacentOpening = opening == LiquidGlassPopupOpening.Stretch || opening == LiquidGlassPopupOpening.DetachedPop
    val anchoredCentered = isAdjacentOpening ||
        kotlin.math.abs(anchorRect.center.x - overlayWf * 0.5f) <= overlayWf * 0.14f
    val anchoredRight = !anchoredCentered && anchorRect.center.x >= overlayWf * 0.5f

    val useAdjacent = isAdjacentOpening || placement == VitroPopoverPlacement.AdjacentVertical
    val anchoredBottom: Boolean
    val endLeft: Float
    val endTop: Float
    if (useAdjacent) {
        val effectiveBottomLimit = (overlayHf - maxOf(marginPx, bottomClearancePx))
            .coerceAtLeast(marginPx + endH)
        val belowTop = anchorRect.bottom + anchorGapPx
        val aboveTop = anchorRect.top - anchorGapPx - endH
        val fitsBelow = belowTop + endH <= effectiveBottomLimit
        val fitsAbove = aboveTop >= marginPx
        val openAbove = if (isAdjacentOpening && anchorRect.center.y >= overlayHf * 0.50f) {
            fitsAbove || (anchorRect.top - marginPx) >= (effectiveBottomLimit - anchorRect.bottom)
        } else {
            !fitsBelow && (fitsAbove || (anchorRect.top - marginPx) > (effectiveBottomLimit - anchorRect.bottom))
        }
        anchoredBottom = openAbove
        val alignCenterX = if (isAdjacentOpening && neckAnchorCenterX != null) neckAnchorCenterX else anchorRect.center.x
        endLeft = when {
            anchoredCentered -> (alignCenterX - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
            anchoredRight -> (anchorRect.right - endW).coerceIn(marginPx, maxEndLeft)
            else -> anchorRect.left.coerceIn(marginPx, maxEndLeft)
        }
        val maxBelowTop = (effectiveBottomLimit - endH).coerceAtLeast(marginPx)
        endTop = if (openAbove) {
            aboveTop.coerceIn(marginPx, maxEndTop)
        } else {
            belowTop.coerceIn(marginPx, maxBelowTop)
        }
    } else {
        anchoredBottom = anchorRect.center.y >= overlayHf * 0.55f
        endLeft = when {
            anchoredCentered -> (anchorRect.center.x - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
            anchoredRight -> (anchorRect.right - endW).coerceIn(marginPx, maxEndLeft)
            else -> anchorRect.left.coerceIn(marginPx, maxEndLeft)
        }
        endTop = if (anchoredBottom) {
            (anchorRect.bottom - endH).coerceIn(marginPx, maxEndTop)
        } else {
            anchorRect.top.coerceIn(marginPx, maxEndTop)
        }
    }
    return PopoverTargetGeometry(
        anchorRect = anchorRect,
        targetRect = Rect(endLeft, endTop, endLeft + endW, endTop + endH),
        anchoredBottom = anchoredBottom,
    )
}

internal fun resolveMorphPanelTargetGeometry(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    bottomClearancePx: Float,
    hasExplicitWidth: Boolean,
    hasBottomClearance: Boolean,
    startRect: Rect,
    contentWidthPx: Int,
    contentHeightPx: Int,
    opening: LiquidGlassPopupOpening,
    anchorGapPx: Float,
): PopoverTargetGeometry {
    val endW = contentWidthPx.toFloat().coerceAtLeast(1f)
    val endH = contentHeightPx.toFloat().coerceAtLeast(1f)
    val maxEndLeft = (overlayWf - marginPx - endW).coerceAtLeast(marginPx)
    val maxEndTop = (overlayHf - bottomClearancePx - endH).coerceAtLeast(marginPx)
    val isAdjacentOpening = opening == LiquidGlassPopupOpening.Stretch || opening == LiquidGlassPopupOpening.DetachedPop
    val anchoredRight = startRect.center.x >= overlayWf * 0.55f
    val endLeft = if (!hasExplicitWidth) {
        marginPx
    } else if (isAdjacentOpening) {
        (startRect.center.x - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
    } else if (anchoredRight) {
        (startRect.right - endW).coerceIn(marginPx, maxEndLeft)
    } else {
        startRect.left.coerceIn(marginPx, maxEndLeft)
    }
    val anchoredBottom: Boolean
    val endTop: Float
    if (isAdjacentOpening) {
        val preferAbove = !hasBottomClearance && startRect.center.y >= overlayHf * 0.50f
        anchoredBottom = preferAbove
        endTop = if (preferAbove) {
            (startRect.top - anchorGapPx - endH).coerceIn(marginPx, maxEndTop)
        } else {
            (startRect.bottom + anchorGapPx).coerceIn(marginPx, maxEndTop)
        }
    } else {
        anchoredBottom = !hasBottomClearance && startRect.center.y >= overlayHf * 0.55f
        endTop = if (anchoredBottom) {
            (startRect.bottom - endH).coerceIn(marginPx, maxEndTop)
        } else {
            startRect.top.coerceIn(marginPx, maxEndTop)
        }
    }
    return PopoverTargetGeometry(
        anchorRect = startRect,
        targetRect = Rect(endLeft, endTop, endLeft + endW, endTop + endH),
        anchoredBottom = anchoredBottom,
    )
}

@Stable
internal class VitroPopoverEntry(
    val token: Any,
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    closeAnchorBoundsInRoot: Rect? = null,
    liveAnchorBoundsProvider: (() -> Rect?)? = null,
    items: List<VitroGlassPopoverItem>,
    palette: AppPalette,
    style: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    anchorCornerDp: Dp,
    anchorIcon: ImageVector?,
    anchorIconSize: Dp,
    anchorIconTint: Color = Color.Unspecified,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color = Color.Unspecified,
    anchorTintOverride: Color = Color.Unspecified,
    isDockAnchorOverride: Boolean? = null,
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    neckAnchorCenterXInRoot: Float? = null,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    onTargetBoundsChanged: ((Rect) -> Unit)? = null,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
    var closeAnchorBoundsInRoot by mutableStateOf(closeAnchorBoundsInRoot)
    var liveAnchorBoundsProvider: (() -> Rect?)? = liveAnchorBoundsProvider
    var items by mutableStateOf(items)
    var palette by mutableStateOf(palette)
    var style by mutableStateOf(style)
    var onDismiss by mutableStateOf(onDismiss)
    var backdrop by mutableStateOf(backdrop)
    var width by mutableStateOf(width)
    var anchorCornerDp by mutableStateOf(anchorCornerDp)
    var anchorIcon by mutableStateOf(anchorIcon)
    var anchorIconSize by mutableStateOf(anchorIconSize)
    var anchorIconTint by mutableStateOf(anchorIconTint)
    var anchorContent by mutableStateOf(anchorContent)
    var anchorPortal by mutableStateOf(anchorPortal)
    var tintOverride by mutableStateOf(tintOverride)
    var anchorTintOverride by mutableStateOf(anchorTintOverride)
    var isDockAnchorOverride by mutableStateOf(isDockAnchorOverride)
    var saturationOverride by mutableFloatStateOf(saturationOverride)
    var brightnessOverride by mutableFloatStateOf(brightnessOverride)
    var textShadow by mutableStateOf(textShadow)
    var placement by mutableStateOf(placement)
    var opening by mutableStateOf(opening)
    var anchorGapDp by mutableStateOf(anchorGapDp)
    var bottomClearanceDp by mutableStateOf(bottomClearanceDp)
    var neckAnchorCenterXInRoot by mutableStateOf(neckAnchorCenterXInRoot)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    internal var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
    var onTargetBoundsChanged by mutableStateOf(onTargetBoundsChanged)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
    internal var nearRestForEviction: Boolean = false
    internal var lastTargetBoundsInRoot: Rect? = null
}

@Stable
internal class VitroMorphingPanelEntry(
    val token: Any,
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    closeAnchorBoundsInRoot: Rect? = null,
    palette: AppPalette,
    style: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    horizontalMarginDp: Dp,
    bottomClearanceDp: Dp,
    anchorCornerDp: Dp,
    panelCornerDp: Dp,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 10.dp,
    neckAnchorCenterXInRoot: Float? = null,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color,
    anchorTintOverride: Color = Color.Unspecified,
    scrimAlpha: Float = 0f,
    wrapContentWidth: Boolean = false,
    thickBlurScale: Float = 1f,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
    content: @Composable () -> Unit,
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
    var closeAnchorBoundsInRoot by mutableStateOf(closeAnchorBoundsInRoot)
    var palette by mutableStateOf(palette)
    var style by mutableStateOf(style)
    var onDismiss by mutableStateOf(onDismiss)
    var backdrop by mutableStateOf(backdrop)
    var width by mutableStateOf(width)
    var horizontalMarginDp by mutableStateOf(horizontalMarginDp)
    var bottomClearanceDp by mutableStateOf(bottomClearanceDp)
    var anchorCornerDp by mutableStateOf(anchorCornerDp)
    var panelCornerDp by mutableStateOf(panelCornerDp)
    var opening by mutableStateOf(opening)
    var anchorGapDp by mutableStateOf(anchorGapDp)
    var neckAnchorCenterXInRoot by mutableStateOf(neckAnchorCenterXInRoot)
    var anchorContent by mutableStateOf(anchorContent)
    var anchorPortal by mutableStateOf(anchorPortal)
    var tintOverride by mutableStateOf(tintOverride)
    var anchorTintOverride by mutableStateOf(anchorTintOverride)
    var scrimAlpha by mutableFloatStateOf(scrimAlpha)
    var wrapContentWidth by mutableStateOf(wrapContentWidth)
    var thickBlurScale by mutableFloatStateOf(thickBlurScale)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
    var content by mutableStateOf(content)
    internal var nearRestForEviction: Boolean = false
}
