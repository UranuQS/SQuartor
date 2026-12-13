package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader as AndroidShader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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
    var effect: androidx.compose.ui.graphics.RenderEffect? = null

    fun resolveBlurEffect(blurDp: Float, densityVal: Float, enabled: Boolean): androidx.compose.ui.graphics.RenderEffect? {
        val rawPx = blurDp * densityVal
        if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !rawPx.isFinite() || rawPx <= 0.12f) {
            if (lastQuant != 0) {
                lastQuant = 0
                effect = null
            }
            return null
        }
        // Fine sub-pixel quantization below 3px avoids any abrupt 1.5px -> 0px focus snap on text settle.
        val clampedPx = rawPx.coerceAtMost(48f)
        val q = if (clampedPx < 3f) {
            (clampedPx * 4f).roundToInt().coerceAtLeast(1)
        } else {
            12 + ((clampedPx - 3f) * 2f).roundToInt().coerceAtLeast(0)
        }
        if (q != lastQuant || effect == null) {
            val rPx = if (q <= 12) q * 0.25f else 3f + (q - 12) * 0.5f
            effect = runCatching {
                AndroidRenderEffect
                    .createBlurEffect(rPx.coerceAtLeast(0.12f), rPx.coerceAtLeast(0.12f), AndroidShader.TileMode.DECAL)
                    .asComposeRenderEffect()
            }.getOrNull()
            lastQuant = q
        }
        return effect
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
    tintOverride: Color,
    usingFallback: Boolean,
): Color = when {
    usingFallback -> stablePopoverTint
    tintOverride.isSpecified ->
        stablePopoverTint.copy(alpha = (stablePopoverTint.alpha + 0.10f).coerceAtMost(0.58f))
    isDark ->
        lerpColor(stablePopoverTint, Color(0xFF343846), 0.24f)
            .copy(alpha = (stablePopoverTint.alpha + 0.10f).coerceAtMost(0.76f))
    else ->
        stablePopoverTint.copy(alpha = (stablePopoverTint.alpha + 0.06f).coerceAtMost(0.64f))
}

internal fun resolveMorphPanelStableTint(
    usingFallback: Boolean,
    isDark: Boolean,
    blurLevel: Float,
    baseTintAlpha: Float,
    tintOverride: Color,
): Color = if (tintOverride.isSpecified) {
    tintOverride
} else if (usingFallback) {
    val restingFallbackAlpha = (0.52f + blurLevel * 0.42f).coerceIn(0.45f, 0.96f)
    if (isDark) {
        Color(0xFF202330).copy(alpha = (restingFallbackAlpha + 0.14f).coerceAtMost(0.95f))
    } else {
        Color(0xFFF8F9FC).copy(alpha = (restingFallbackAlpha + 0.10f).coerceAtMost(0.97f))
    }
} else {
    ios27ReaderSheetTint(baseTintAlpha, isDark)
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

internal fun createMorphPanelOpticalRimBrush(isLight: Boolean): Brush =
    if (isLight) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.76f),
            0.35f to Color.Black.copy(alpha = 0.05f),
            1f to Color.Black.copy(alpha = 0.08f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.30f),
            0.38f to Color.White.copy(alpha = 0.10f),
            1f to Color.White.copy(alpha = 0.18f),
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
    saturationOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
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
    var saturationOverride by mutableFloatStateOf(saturationOverride)
    var textShadow by mutableStateOf(textShadow)
    var placement by mutableStateOf(placement)
    var opening by mutableStateOf(opening)
    var anchorGapDp by mutableStateOf(anchorGapDp)
    var bottomClearanceDp by mutableStateOf(bottomClearanceDp)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    internal var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
}

@Stable
internal class VitroMorphingPanelEntry(
    val token: Any,
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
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
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color,
    scrimAlpha: Float = 0f,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
    content: @Composable () -> Unit,
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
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
    var anchorContent by mutableStateOf(anchorContent)
    var anchorPortal by mutableStateOf(anchorPortal)
    var tintOverride by mutableStateOf(tintOverride)
    var scrimAlpha by mutableFloatStateOf(scrimAlpha)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
    var content by mutableStateOf(content)
}

@Composable
internal fun VitroPopoverGlassPane(
    modifier: Modifier = Modifier,
    glassShape: CornerBasedShape,
    surfaceAlphaProvider: () -> Float,
    elevationFactorProvider: () -> Float,
    boundsTProvider: () -> Float = { 1f },
    openingBloomProvider: () -> Float = { 0f },
    isMorphingBoundsState: State<Boolean>,
    isPaneHiddenState: State<Boolean>,
    isDark: Boolean,
    powerSave: Boolean,
    isFromLargeOrb: Boolean,
    alwaysRenderGlass: Boolean = false,
    usingFallback: Boolean,
    dockShadowCache: Ios27DockElevationRenderCache,
    dockRimCache: Ios27DockElevationRenderCache,
    dockLightRimBrush: Brush,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    backdrop: GlassBackdrop?,
    stableTint: Color,
    saturationOverride: Float = Float.NaN,
    disableLightCenterVeil: Boolean = false,
    glassState: GlassEffectState?,
    fingerPointerProvider: () -> Offset,
    fingerPressed: Boolean,
    showFingerHighlight: Boolean = true,
) {
    val isMorphingBounds = isMorphingBoundsState.value
    val isPaneHidden = isPaneHiddenState.value
    Box(
        modifier = modifier
            .then(
                if (isFromLargeOrb) {
                    Modifier
                } else {
                    Modifier.graphicsLayer {
                        val a = surfaceAlphaProvider()
                        alpha = a
                        compositingStrategy = if (a in 0.004f..0.996f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                    }
                },
            )
            .drawBehind {
                val elev = elevationFactorProvider()
                val bT = boundsTProvider().coerceIn(0f, 1f)
                if (isFromLargeOrb && !alwaysRenderGlass && !usingFallback && isMorphingBounds && !isPaneHidden && size.width > 1f && size.height > 1f) {
                    dockShadowCache.updateGeometry(glassShape, size, layoutDirection, this, 0f)
                    dockShadowCache.outline?.let { drawOutline(outline = it, color = stableTint) }
                }
                val smoothShadowFade = ((bT - 0.55f) / 0.45f).coerceIn(0f, 1f)
                val effectiveShadowScale = elev * smoothShadowFade
                if (!powerSave && !isDark && isFromLargeOrb && effectiveShadowScale > 0.004f) {
                    drawIos27DockOuterShadows(
                        cache = dockShadowCache,
                        shape = glassShape,
                        isDark = false,
                        shadowScale = effectiveShadowScale,
                    )
                }
            }
            .ios27GlassSurface(
                shape = glassShape,
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = backdrop,
                tintOverride = stableTint,
                saturationOverride = saturationOverride,
                isInteractive = false,
                state = glassState,
                showContrastBorder = usingFallback,
                shadowScale = 0f,
                isHidden = isPaneHidden || (isFromLargeOrb && !alwaysRenderGlass && isMorphingBounds),
                disableAcrossBlur = false,
                showFingerHighlight = showFingerHighlight,
                fingerPressedOverride = fingerPressed,
                externalFingerControlled = true,
                fingerPointerProvider = fingerPointerProvider,
            )
            .ios27FeatheredCenterVeil(
                isLight = !isDark,
                peakAlpha = 0.08f,
                enabled = !usingFallback && !isDark && !isPaneHidden && !disableLightCenterVeil,
            )
            .drawBehind {
                if (!usingFallback && !isDark && isFromLargeOrb) {
                    drawIos27DockOpticalRim(
                        cache = dockRimCache,
                        shape = glassShape,
                        rimBrush = dockLightRimBrush,
                        rimAlpha = elevationFactorProvider(),
                    )
                }
            },
    )
}

@Composable
internal fun VitroGlassMorphingPanelCore(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    horizontalMarginDp: Dp,
    bottomClearanceDp: Dp,
    anchorCornerDp: Dp,
    panelCornerDp: Dp,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 10.dp,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color,
    scrimAlpha: Float = 0f,
    animateOnEnter: Boolean,
    onPresentingChanged: ((Boolean) -> Unit)?,
    onOrbVisibilityChanged: ((Float) -> Unit)?,
    onSettled: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val currentOnOrbVisibilityChanged by rememberUpdatedState(onOrbVisibilityChanged)

    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastValidAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
        lastValidAnchorBounds = anchorBoundsInRoot
    }

    val anchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectRef = remember { arrayOfNulls<Rect>(1) }
    val driverPanelCornerPx = with(density) { panelCornerDp.toPx() }
    val driver = rememberLiquidGlassPopupDriver(
        visible = visible,
        opening = opening,
        animateOnEnter = animateOnEnter,
        instant = powerSave,
        itemCount = 1,
        anchorRectProvider = { anchorRectRef[0] },
        targetRectProvider = { targetRectRef[0] },
        densityVal = density.density,
        panelRadiusPx = driverPanelCornerPx,
        onSettledClosedSync = {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
        },
    )

    var closingSettledOut by remember { mutableStateOf(false) }
    if (visible) {
        closingSettledOut = false
    }
    val arrivedAtStart = !visible && driver.isSettledClosed
    val active = !closingSettledOut

    val isStretchMode = opening == LiquidGlassPopupOpening.Stretch
    val isDetachedMode = opening == LiquidGlassPopupOpening.DetachedPop
    val isAdjacentMode = isStretchMode || isDetachedMode
    val hasBorderlessAnchor = (anchorContent != null || anchorPortal != null) && !isAdjacentMode && anchorCornerDp < 20.dp
    val preBlurredBackdropsRoot = LocalPreBlurredVitroBackdrops.current
    val agslHolder = remember(backdrop, preBlurredBackdropsRoot, powerSave, surfaceMaterial) {
        if (!powerSave &&
            surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
            RenderPerfLabState.singlePassAgslGlass &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            findPreBlurredBackdrop(backdrop, preBlurredBackdropsRoot)
        } else {
            null
        }
    }
    val useSinglePassAgsl = agslHolder != null
    val keepRealAnchorInStretchFallback = isDetachedMode || (isStretchMode && !useSinglePassAgsl)

    fun resolveSmoothOrbVisibility(): Float = when {
        keepRealAnchorInStretchFallback -> 1f
        visible -> 0f
        arrivedAtStart -> 1f
        else -> 0f
    }
    fun resolveSmoothSurfaceAlpha(): Float = when {
        arrivedAtStart -> 0f
        isDetachedMode -> {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            driver.detachedSurfaceAlpha
        }
        hasBorderlessAnchor -> {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            driver.openProgress.coerceIn(0f, 1f)
        }
        else -> 1f
    }

    if (active) {
        SideEffect {
            if (visible) {
                currentOnPresentingChanged?.invoke(true)
                currentOnOrbVisibilityChanged?.invoke(if (keepRealAnchorInStretchFallback) 1f else 0f)
            } else if (arrivedAtStart) {
                currentOnOrbVisibilityChanged?.invoke(1f)
                currentOnPresentingChanged?.invoke(false)
            }
        }
        LaunchedEffect(visible, arrivedAtStart) {
            snapshotFlow { resolveSmoothOrbVisibility() }
                .distinctUntilChanged()
                .collect { frac ->
                    currentOnOrbVisibilityChanged?.invoke(frac)
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
        }
    }

    LaunchedEffect(visible, arrivedAtStart) {
        if (visible) {
            currentOnPresentingChanged?.invoke(true)
            currentOnOrbVisibilityChanged?.invoke(0f)
        } else if (arrivedAtStart) {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
            closingSettledOut = true
            onSettled?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (pos != overlayOriginInRoot) {
                    overlayOriginInRoot = pos
                }
            },
    ) {
        if (!active) return@Box

        BackHandler(enabled = visible) {
            currentOnDismiss()
        }

        val isLight = palette.isLight
        val isDark = !isLight
        val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        val baseTintAlpha = ios27BaseTintAlpha(blurLevel, isDark)
        val usingFallback = backdrop == null || powerSave || !surfaceMaterial.usesRealtimeBackdrop
        val glassState = if (!useSinglePassAgsl && backdrop != null) rememberGlassEffectState() else null
        val dockShadowCache = remember { Ios27DockElevationRenderCache() }
        val dockRimCache = remember { Ios27DockElevationRenderCache() }
        val dockLightRimBrush = rememberDockOpticalRimBrush(isDark = false)

        val basePopoverTint = remember(usingFallback, isDark, blurLevel, baseTintAlpha) {
            resolvePopoverStableTint(
                usingFallback = usingFallback,
                isDark = isDark,
                blurLevel = blurLevel,
                baseTintAlpha = baseTintAlpha,
                tintOverride = Color.Unspecified,
            )
        }
        val extraTintWashColor = remember(usingFallback, basePopoverTint, tintOverride) {
            if (usingFallback || !tintOverride.isSpecified) {
                Color.Transparent
            } else {
                val baseEff = basePopoverTint.alpha * 0.85f
                val targetEff = tintOverride.alpha.coerceIn(0f, 0.95f)
                val washA = ((targetEff - baseEff) / (1f - baseEff).coerceAtLeast(0.1f)).coerceIn(0f, 0.92f)
                tintOverride.copy(alpha = washA)
            }
        }

        val coroutineScope = rememberCoroutineScope()
        val dragPullX = remember { Animatable(0f) }
        val dragPullY = remember { Animatable(0f) }
        var isTouching by remember { mutableStateOf(false) }
        var localPointer by remember { mutableStateOf(Offset.Unspecified) }

        LaunchedEffect(visible) {
            if (!visible) {
                isTouching = false
                localPointer = Offset.Unspecified
                launch { dragPullX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
                launch { dragPullY.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
            }
        }

        val marginPx = with(density) { horizontalMarginDp.toPx() }
        val anchorGapPx = with(density) { anchorGapDp.toPx() }
        val anchorCornerPx = with(density) { anchorCornerDp.toPx() }
        val panelCornerPx = with(density) { panelCornerDp.toPx() }
        val hasExplicitWidth = width != Dp.Unspecified
        val targetWidthPx = if (hasExplicitWidth) with(density) { width.roundToPx().coerceAtLeast(160) } else 0
        val hasBottomClearance = bottomClearanceDp != Dp.Unspecified
        val bottomClearancePx = if (hasBottomClearance) with(density) { bottomClearanceDp.toPx() } else marginPx
        val fallbackAnchorPx = with(density) { 44.dp.toPx() }

        fun evaluateSnapshot(): LiquidPopupFrameSnapshot? {
            val a = anchorRectRef[0] ?: return null
            val t = targetRectRef[0] ?: return null
            return driver.evaluateSnapshot(
                anchorRect = a,
                targetRect = t,
                anchorCornerPx = anchorCornerPx,
                panelRadiusPx = panelCornerPx,
                density = density.density,
                sourceHasGlassBackground = !hasBorderlessAnchor,
            )
        }

        val dynamicGlassShape = remember(anchorCornerDp, panelCornerDp, driver) {
            RoundedCornerShape(
                corner = object : CornerSize {
                    override fun toPx(shapeSize: Size, density: Density): Float {
                        val snap = evaluateSnapshot()
                        return snap?.panelRadiusPx ?: (panelCornerDp.value * density.density)
                    }
                },
            )
        }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Fullscreen outside-tap scrim catching dismiss gestures outside the panel
                val animatedScrimAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (visible) scrimAlpha.coerceIn(0f, 0.65f) else 0f,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = if (visible) 180 else 140),
                    label = "morphPanelScrimAlpha",
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            @Suppress("UNUSED_EXPRESSION")
                            driver.frameTickState.intValue
                            val a = animatedScrimAlpha * driver.openProgress
                            if (a > 0.002f) {
                                drawRect(Color.Black.copy(alpha = a))
                            }
                        }
                        .then(
                            if (visible) {
                                Modifier.pointerInput(visible) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        currentOnDismiss()
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )

                // [1] Single-Pass True-Refraction AGSL Glass (API 33+) or Vitro fallback
                if (agslHolder != null) {
                    SinglePassAgslPopoverGlassLayer(
                        holder = agslHolder,
                        snapshotProvider = { evaluateSnapshot() },
                        dragPullProvider = { Offset(dragPullX.value, dragPullY.value) },
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        isDark = isDark,
                        blurLevel = blurLevel,
                        isDockOrbAnchor = anchorCornerDp > 25.dp,
                        panelTintOverride = tintOverride,
                        anchorTintOverride = tintOverride,
                        pointerOverlayProvider = {
                            val t = targetRectRef[0]
                            if (localPointer != Offset.Unspecified && t != null) {
                                Offset(
                                    x = t.left + dragPullX.value + localPointer.x,
                                    y = t.top + dragPullY.value + localPointer.y,
                                )
                            } else {
                                Offset.Unspecified
                            }
                        },
                        pointerPressedProvider = { isTouching },
                        reserveRectProvider = { targetRectRef[0] },
                    )
                } else {
                    val morphingBoundsState = remember { mutableStateOf(false) }
                    val paneHiddenState = remember(driver, visible, arrivedAtStart) {
                        derivedStateOf { resolveSmoothSurfaceAlpha() <= 0.004f }
                    }
                    VitroPopoverGlassPane(
                        modifier = Modifier.drawWithContent {
                            drawContent()
                            if (extraTintWashColor.alpha > 0.003f && size.width > 1f && size.height > 1f) {
                                val surfaceA = resolveSmoothSurfaceAlpha()
                                val raw = ((driver.openProgress - 0.08f) / 0.38f).coerceIn(0f, 1f)
                                val washAlpha = extraTintWashColor.alpha * (raw * raw * (3f - 2f * raw)) * surfaceA
                                if (washAlpha > 0.003f) {
                                    val rPx = evaluateSnapshot()?.panelRadiusPx ?: panelCornerPx
                                    drawRoundRect(
                                        color = extraTintWashColor.copy(alpha = washAlpha),
                                        cornerRadius = CornerRadius(rPx, rPx),
                                    )
                                }
                            }
                        },
                        glassShape = dynamicGlassShape,
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        elevationFactorProvider = { resolveSmoothSurfaceAlpha() },
                        boundsTProvider = { driver.openProgress },
                        isMorphingBoundsState = morphingBoundsState,
                        isPaneHiddenState = paneHiddenState,
                        isDark = isDark,
                        powerSave = powerSave,
                        isFromLargeOrb = false,
                        usingFallback = usingFallback,
                        dockShadowCache = dockShadowCache,
                        dockRimCache = dockRimCache,
                        dockLightRimBrush = dockLightRimBrush,
                        palette = palette,
                        readingStyle = readingStyle,
                        backdrop = backdrop,
                        stableTint = basePopoverTint,
                        glassState = glassState,
                        fingerPointerProvider = { localPointer },
                        fingerPressed = isTouching,
                        showFingerHighlight = true,
                    )
                }

                // [2] Interactive custom panel content anchored at targetRect & clipped to live glass rect
                val panelContentBlurCache = remember { PopoverBlurEffectCache() }
                val panelLiveClipPath = remember { Path() }
                Box(
                    modifier = Modifier
                        .drawWithContent {
                            val snap = evaluateSnapshot()
                            val t = targetRectRef[0]
                            if (snap != null && t != null) {
                                val clipL = snap.panelRect.left - t.left
                                val clipT = snap.panelRect.top - t.top
                                val clipR = snap.panelRect.right - t.left
                                val clipB = snap.panelRect.bottom - t.top
                                val radiusX = snap.panelRadiusXPx.coerceIn(1f, snap.panelRect.width * 0.5f)
                                val radiusY = snap.panelRadiusYPx.coerceIn(1f, snap.panelRect.height * 0.5f)
                                if (clipR > clipL + 1f && clipB > clipT + 1f) {
                                    panelLiveClipPath.rewind()
                                    panelLiveClipPath.addRoundRect(
                                        RoundRect(
                                            left = clipL,
                                            top = clipT,
                                            right = clipR,
                                            bottom = clipB,
                                            cornerRadius = CornerRadius(radiusX, radiusY),
                                        ),
                                    )
                                    if (snap.hasAnchorBody && snap.anchorBodyRect.width > 1f && snap.anchorBodyRect.height > 1f) {
                                        val aL = snap.anchorBodyRect.left - t.left
                                        val aT = snap.anchorBodyRect.top - t.top
                                        val aR = snap.anchorBodyRect.right - t.left
                                        val aB = snap.anchorBodyRect.bottom - t.top
                                        panelLiveClipPath.addRoundRect(
                                            RoundRect(
                                                left = aL,
                                                top = aT,
                                                right = aR,
                                                bottom = aB,
                                                cornerRadius = CornerRadius(
                                                    snap.anchorRadiusXPx.coerceIn(1f, snap.anchorBodyRect.width * 0.5f),
                                                    snap.anchorRadiusYPx.coerceIn(1f, snap.anchorBodyRect.height * 0.5f),
                                                ),
                                            ),
                                        )
                                    }
                                    clipPath(panelLiveClipPath) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            } else {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            val snap = evaluateSnapshot()
                            val target = targetRectRef[0]
                            if (snap != null) {
                                if (snap.contentUsesLiveBoundsScale && target != null) {
                                    val localL = snap.panelRect.left - target.left
                                    val localT = snap.panelRect.top - target.top
                                    val curW = snap.panelRect.width.coerceAtLeast(1f)
                                    val curH = snap.panelRect.height.coerceAtLeast(1f)
                                    val fullW = size.width.coerceAtLeast(1f)
                                    val fullH = size.height.coerceAtLeast(1f)
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = (curW / fullW) * snap.contentZoom
                                    scaleY = (curH / fullH) * snap.contentZoom
                                    translationX = localL + curW * 0.5f * (1f - snap.contentZoom)
                                    translationY = localT + curH * 0.5f * (1f - snap.contentZoom)
                                    alpha = snap.contentAlpha
                                    renderEffect = panelContentBlurCache.resolveBlurEffect(
                                        blurDp = snap.contentBlurDp,
                                        densityVal = this.density,
                                        enabled = !powerSave,
                                    )
                                } else if (snap.opening == LiquidGlassPopupOpening.Grow) {
                                    transformOrigin = TransformOrigin(snap.contentOriginX, snap.contentOriginY)
                                    scaleX = snap.contentZoom
                                    scaleY = snap.contentZoom
                                    translationX = snap.contentShiftX
                                    translationY = snap.contentShiftY
                                    alpha = snap.contentAlpha
                                    renderEffect = panelContentBlurCache.resolveBlurEffect(
                                        blurDp = snap.contentBlurDp,
                                        densityVal = this.density,
                                        enabled = !powerSave,
                                    )
                                } else {
                                    transformOrigin = TransformOrigin(snap.contentOriginX, snap.contentOriginY)
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = 0f
                                    translationY = (1f - snap.contentAlpha) * 6.dp.toPx()
                                    alpha = snap.contentAlpha
                                    renderEffect = null
                                }
                            }
                        }
                        .pointerInput(visible) {
                            if (!visible) return@pointerInput
                            val maxPullXPx = with(density) { 14.dp.toPx() }
                            val maxPullYPx = with(density) { 14.dp.toPx() }
                            val dismissPullUpPx = with(density) { 54.dp.toPx() }
                            awaitEachGesture {
                                val firstEvent = awaitPointerEvent(PointerEventPass.Main)
                                val down = firstEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                val startPos = down.position
                                val pointerId = down.id
                                isTouching = true
                                localPointer = startPos
                                var maxUpPull = 0f
                                var draggingPanel = false

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        isTouching = false
                                        localPointer = Offset.Unspecified
                                        if (draggingPanel && maxUpPull >= dismissPullUpPx) {
                                            currentOnDismiss()
                                        }
                                        coroutineScope.launch {
                                            dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        }
                                        coroutineScope.launch {
                                            dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        }
                                        break
                                    }
                                    localPointer = change.position
                                    if (!change.isConsumed) {
                                        val dx = change.position.x - startPos.x
                                        val dy = change.position.y - startPos.y
                                        if (!draggingPanel && hypot(dx, dy) > viewConfiguration.touchSlop) {
                                            draggingPanel = true
                                        }
                                        if (draggingPanel) {
                                            change.consume()
                                            if (-dy > maxUpPull) maxUpPull = -dy
                                            val rx = maxPullXPx * tanh(dx * 0.24f / maxPullXPx.coerceAtLeast(1f))
                                            val ry = maxPullYPx * tanh(dy * 0.24f / maxPullYPx.coerceAtLeast(1f))
                                            coroutineScope.launch {
                                                dragPullX.snapTo(rx)
                                                dragPullY.snapTo(ry)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                ) {
                    content()
                }

                // [3] Reserved slot
                Box(modifier = Modifier)

                // [4] Optional anchor portal / content overlay (Glasmio sourceLobe tracking for Grow, swaying pill for Stretch)
                if (anchorPortal != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorPortalOverlay(
                        portal = anchorPortal,
                        snapshotProvider = { evaluateSnapshot() },
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                    )
                } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorContentOverlay(
                        snapshotProvider = { evaluateSnapshot() },
                        anchorRectProvider = { anchorRectRef[0] },
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                        content = anchorContent,
                    )
                } else {
                    Box(modifier = Modifier)
                }
            },
        ) { measurables, constraints ->
            val overlayW = constraints.maxWidth.coerceAtLeast(1)
            val overlayH = constraints.maxHeight.coerceAtLeast(1)
            val overlayWf = overlayW.toFloat()
            val overlayHf = overlayH.toFloat()

            val scrimPlaceable = measurables[0].measure(Constraints.fixed(overlayW, overlayH))
            val startRect = resolveMorphPanelStartRect(
                rawAnchor = anchorBoundsInRoot ?: lastValidAnchorBounds,
                overlayOriginInRoot = overlayOriginInRoot,
                marginPx = marginPx,
                fallbackAnchorPx = fallbackAnchorPx,
            )

            val maxAvailWidthPx = (overlayW - (marginPx * 2f).roundToInt()).coerceAtLeast(160)
            val effectiveWidthPx = if (hasExplicitWidth) {
                targetWidthPx.coerceAtMost(maxAvailWidthPx)
            } else {
                maxAvailWidthPx
            }
            val maxPanelHeightPx = if (hasBottomClearance) {
                (overlayHf - startRect.top - bottomClearancePx).roundToInt().coerceAtLeast(180)
            } else if (isAdjacentMode && startRect.center.y >= overlayHf * 0.50f) {
                (startRect.top - anchorGapPx - marginPx).roundToInt().coerceAtLeast(160)
            } else {
                (overlayH - (marginPx * 2f).roundToInt()).coerceAtLeast(120)
            }
            val contentPlaceable = measurables[2].measure(
                if (hasBottomClearance) {
                    Constraints.fixed(effectiveWidthPx, maxPanelHeightPx)
                } else {
                    Constraints(
                        minWidth = effectiveWidthPx,
                        maxWidth = effectiveWidthPx,
                        minHeight = 0,
                        maxHeight = maxPanelHeightPx,
                    )
                },
            )
            val targetGeo = resolveMorphPanelTargetGeometry(
                overlayWf = overlayWf,
                overlayHf = overlayHf,
                marginPx = marginPx,
                bottomClearancePx = bottomClearancePx,
                hasExplicitWidth = hasExplicitWidth,
                hasBottomClearance = hasBottomClearance,
                startRect = startRect,
                contentWidthPx = contentPlaceable.width,
                contentHeightPx = contentPlaceable.height,
                opening = opening,
                anchorGapPx = anchorGapPx,
            )
            anchorRectRef[0] = targetGeo.anchorRect
            targetRectRef[0] = targetGeo.targetRect

            val fallbackSnap = if (!useSinglePassAgsl) evaluateSnapshot() else null
            val fallbackRect = if (fallbackSnap != null && fallbackSnap.hasAnchorBody && fallbackSnap.openProgress < 0.08f) {
                fallbackSnap.anchorBodyRect
            } else {
                fallbackSnap?.panelRect ?: targetGeo.targetRect
            }
            val glassPlaceable = if (useSinglePassAgsl) {
                measurables[1].measure(Constraints.fixed(overlayW, overlayH))
            } else {
                measurables[1].measure(
                    Constraints.fixed(
                        fallbackRect.width.roundToInt().coerceAtLeast(1),
                        fallbackRect.height.roundToInt().coerceAtLeast(1),
                    ),
                )
            }
            val rimPlaceable = measurables[3].measure(Constraints.fixed(0, 0))
            val useAnchorPortal = anchorPortal != null && !keepRealAnchorInStretchFallback
            val anchorPlaceable = if (useAnchorPortal) {
                measurables[4].measure(Constraints.fixed(overlayW, overlayH))
            } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                measurables[4].measure(Constraints())
            } else {
                measurables[4].measure(Constraints.fixed(0, 0))
            }

            layout(overlayW, overlayH) {
                scrimPlaceable.placeRelative(0, 0)
                val pullX = dragPullX.value
                val pullY = dragPullY.value
                if (useSinglePassAgsl) {
                    glassPlaceable.placeRelative(0, 0)
                } else {
                    glassPlaceable.placeRelative((fallbackRect.left + pullX).roundToInt(), (fallbackRect.top + pullY).roundToInt())
                }
                contentPlaceable.placeRelative(
                    (targetGeo.targetRect.left + pullX).roundToInt(),
                    (targetGeo.targetRect.top + pullY).roundToInt(),
                )
                if (useAnchorPortal) {
                    anchorPlaceable.placeRelative(0, 0)
                } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                    anchorPlaceable.placeRelative(
                        (targetGeo.anchorRect.center.x - anchorPlaceable.width * 0.5f).roundToInt(),
                        (targetGeo.anchorRect.center.y - anchorPlaceable.height * 0.5f).roundToInt(),
                    )
                }
                rimPlaceable.placeRelative(0, 0)
            }
        }
    }
}
