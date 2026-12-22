package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.HeroSeriesModalEdgeFadeHolder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import org.intellij.lang.annotations.Language

/**
 * Unified AGSL progressive radial blur + S-curve alpha edge veil shader shared by all
 * floating scroll containers (`ScrollChrome.scrollEdgeVeil` / `floatingScrollEdgeBlurFade`)
 * and Hero modal clip synchronization (`heroSeriesModalEdgeBlurFade`).
 *
 * Defaults for regular scroll containers: `uOffsetY = 0.0`, both edge strengths `1.0`.
 */
@Language("AGSL")
private const val AGSL_UNIFIED_SCROLL_EDGE_VEIL = """
uniform shader uContent;
uniform float uOffsetY;
uniform float uHeight;
uniform float uTopEnabled;
uniform float uTopStart;
uniform float uTopEnd;
uniform float uBottomEnabled;
uniform float uBottomStart;
uniform float uBottomEnd;
uniform float uMaxBlurPx;
uniform float uTopStrength;
uniform float uBottomStrength;

half4 sampleClamped(float2 pt) {
    float minY = uOffsetY;
    float maxY = max(uOffsetY + uHeight - 1.0, minY);
    return uContent.eval(float2(pt.x, clamp(pt.y, minY, maxY)));
}

half4 sampleRadialBlur(float2 fragCoord, float r) {
    half4 acc = sampleClamped(fragCoord) * half(0.20);
    float r1 = 0.5 * r;
    acc += (
        sampleClamped(fragCoord + float2(1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(-0.5, -0.8660254) * r1) +
        sampleClamped(fragCoord + float2(0.5, -0.8660254) * r1)
    ) * half(0.08);
    acc += (
        sampleClamped(fragCoord + float2(0.8660254, 0.5) * r) +
        sampleClamped(fragCoord + float2(0.0, 1.0) * r) +
        sampleClamped(fragCoord + float2(-0.8660254, 0.5) * r) +
        sampleClamped(fragCoord + float2(-0.8660254, -0.5) * r) +
        sampleClamped(fragCoord + float2(0.0, -1.0) * r) +
        sampleClamped(fragCoord + float2(0.8660254, -0.5) * r)
    ) * half(0.053333);
    return acc;
}

half4 main(float2 fragCoord) {
    float localY = fragCoord.y - uOffsetY;
    if (uTopEnabled > 0.5 && localY < uTopEnd) {
        if (localY <= uTopStart) {
            if (uTopStrength >= 0.999) {
                return half4(0.0);
            }
            return uContent.eval(fragCoord) * half(1.0 - uTopStrength);
        }
        float t = clamp((localY - uTopStart) / max(uTopEnd - uTopStart, 1.0), 0.0, 1.0);
        float blurFactor = (1.0 - t) * (1.0 - t) * uTopStrength;
        float blurR = blurFactor * uMaxBlurPx;
        half4 acc = (blurR < 0.25) ? uContent.eval(fragCoord) : sampleRadialBlur(fragCoord, blurR);
        float s = t * t * (3.0 - 2.0 * t);
        float fadeAlpha = mix(1.0, s * mix(0.65, 1.0, s), uTopStrength);
        return acc * half(fadeAlpha);
    }
    if (uBottomEnabled > 0.5 && localY > uBottomStart) {
        if (localY >= uBottomEnd) {
            if (uBottomStrength >= 0.999) {
                return half4(0.0);
            }
            return uContent.eval(fragCoord) * half(1.0 - uBottomStrength);
        }
        float t = clamp((uBottomEnd - localY) / max(uBottomEnd - uBottomStart, 1.0), 0.0, 1.0);
        float blurFactor = (1.0 - t) * (1.0 - t) * uBottomStrength;
        float blurR = blurFactor * uMaxBlurPx;
        half4 acc = (blurR < 0.25) ? uContent.eval(fragCoord) : sampleRadialBlur(fragCoord, blurR);
        float s = t * t * (3.0 - 2.0 * t);
        float fadeAlpha = mix(1.0, s * mix(0.65, 1.0, s), uBottomStrength);
        return acc * half(fadeAlpha);
    }
    return uContent.eval(fragCoord);
}
"""

private class UnifiedScrollEdgeEffectCache {
    var offsetY = -1f
    var height = -1f
    var topEnabled = -1f
    var topStart = -1f
    var topEnd = -1f
    var bottomEnabled = -1f
    var bottomStart = -1f
    var bottomEnd = -1f
    var maxBlur = -1f
    var topStrengthQuant = -1
    var bottomStrengthQuant = -1
    var effect: RenderEffect? = null

    fun getOrCreate(
        shader: RuntimeShader,
        offsetY: Float,
        height: Float,
        topEnabled: Float,
        topStart: Float,
        topEnd: Float,
        bottomEnabled: Float,
        bottomStart: Float,
        bottomEnd: Float,
        maxBlur: Float,
        topStrengthQuant: Int,
        quantTopStrength: Float,
        bottomStrengthQuant: Int,
        quantBottomStrength: Float,
    ): RenderEffect {
        val cached = effect
        if (cached != null &&
            abs(this.offsetY - offsetY) <= 0.5f &&
            abs(this.height - height) <= 0.5f &&
            this.topEnabled == topEnabled &&
            abs(this.topStart - topStart) <= 0.5f &&
            abs(this.topEnd - topEnd) <= 0.5f &&
            this.bottomEnabled == bottomEnabled &&
            abs(this.bottomStart - bottomStart) <= 0.5f &&
            abs(this.bottomEnd - bottomEnd) <= 0.5f &&
            abs(this.maxBlur - maxBlur) <= 0.5f &&
            this.topStrengthQuant == topStrengthQuant &&
            this.bottomStrengthQuant == bottomStrengthQuant
        ) {
            return cached
        }
        shader.setFloatUniform("uOffsetY", offsetY)
        shader.setFloatUniform("uHeight", height)
        shader.setFloatUniform("uTopEnabled", topEnabled)
        shader.setFloatUniform("uTopStart", topStart)
        shader.setFloatUniform("uTopEnd", topEnd)
        shader.setFloatUniform("uBottomEnabled", bottomEnabled)
        shader.setFloatUniform("uBottomStart", bottomStart)
        shader.setFloatUniform("uBottomEnd", bottomEnd)
        shader.setFloatUniform("uMaxBlurPx", maxBlur)
        shader.setFloatUniform("uTopStrength", quantTopStrength)
        shader.setFloatUniform("uBottomStrength", quantBottomStrength)
        val created = AndroidRenderEffect.createRuntimeShaderEffect(
            shader,
            "uContent",
        ).asComposeRenderEffect()
        this.offsetY = offsetY
        this.height = height
        this.topEnabled = topEnabled
        this.topStart = topStart
        this.topEnd = topEnd
        this.bottomEnabled = bottomEnabled
        this.bottomStart = bottomStart
        this.bottomEnd = bottomEnd
        this.maxBlur = maxBlur
        this.topStrengthQuant = topStrengthQuant
        this.bottomStrengthQuant = bottomStrengthQuant
        this.effect = created
        return created
    }
}

private class FloatingEdgeDstInCache {
    var height = -1f
    var topEnabled = false
    var bottomEnabled = false
    var topStart = -1f
    var topEnd = -1f
    var bottomStart = -1f
    var bottomEnd = -1f
    var topStrengthQuant = -1
    var bottomStrengthQuant = -1
    var brush: Brush? = null
}

/**
 * Unified scroll edge blur-fade implementation backed by [AGSL_UNIFIED_SCROLL_EDGE_VEIL].
 * - API 33+ (non-power-save): RenderEffect progressive radial blur + S-curve alpha edge fade.
 * - Fallback (pre-API 33 or power-save): smooth multi-stop DstIn vertical gradient mask.
 */
internal fun Modifier.unifiedScrollEdgeBlurFade(
    enableTop: Boolean,
    topFadeStart: Dp = 8.dp,
    topFadeEnd: Dp = 74.dp,
    enableBottom: Boolean = false,
    bottomFadeSpan: Dp = 64.dp,
    bottomFadeInset: Dp = 8.dp,
    maxBlur: Dp = 9.dp,
    enabled: Boolean = true,
    offsetYPx: Float = 0f,
    strength: Float = 1f,
    topStrengthProvider: (() -> Float)? = null,
    bottomStrengthProvider: (() -> Float)? = null,
    keepEffectMounted: Boolean = false,
): Modifier = composed {
    val isRobolectric = remember { isRobolectricRuntime() }
    val shader = remember(isRobolectric) {
        if (!isRobolectric) RuntimeShader(AGSL_UNIFIED_SCROLL_EDGE_VEIL) else null
    }
    val effectCache = remember { UnifiedScrollEdgeEffectCache() }
    val topBandEffectCache = remember { UnifiedScrollEdgeEffectCache() }
    val bottomBandEffectCache = remember { UnifiedScrollEdgeEffectCache() }
    val dstInCache = remember { FloatingEdgeDstInCache() }
    val sourceContentLayer = rememberGraphicsLayer()
    val topBandLayer = rememberGraphicsLayer()
    val bottomBandLayer = rememberGraphicsLayer()
    val bandRecordCache = remember {
        object {
            var topW: Int = -1
            var topH: Int = -1
            var topSrc: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
            var botW: Int = -1
            var botTop: Int = -1
            var botH: Int = -1
            var botSrc: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
        }
    }

    this
        .graphicsLayer {
            val topStrength = if (enableTop) {
                (topStrengthProvider?.invoke() ?: strength).coerceIn(0f, 1f)
            } else {
                0f
            }
            val bottomStrength = if (enableBottom) {
                (bottomStrengthProvider?.invoke() ?: strength).coerceIn(0f, 1f)
            } else {
                0f
            }
            val hasActiveStrength = topStrength > 0.01f || bottomStrength > 0.01f
            val needFade = enabled &&
                size.height > 1f &&
                (hasActiveStrength || (keepEffectMounted && shader != null))
            val h = size.height
            val rawTopStart = topFadeStart.toPx().coerceIn(0f, h * 0.25f)
            val rawTopEnd = topFadeEnd.toPx()
                .coerceAtLeast(rawTopStart + 1f)
                .coerceAtMost(if (enableBottom) h * 0.45f else h * 0.65f)
            val rawBotEnd = (h - bottomFadeInset.toPx()).coerceAtLeast(rawTopEnd + 2f)
            val rawBotStart = (rawBotEnd - bottomFadeSpan.toPx())
                .coerceAtLeast(if (enableTop) h * 0.52f else rawTopEnd + 1f)
                .coerceAtMost(rawBotEnd - 1f)
            val blurPx = maxBlur.toPx().coerceAtLeast(0f)
            val topBandNeedPx = if (enableTop && topStrength > 0.01f) rawTopEnd + blurPx + 4f else 0f
            val botBandNeedPx = if (enableBottom && bottomStrength > 0.01f) (h - rawBotStart) + blurPx + 4f else 0f
            // Tall containers (Shelf, Online Feed, full-screen lists): split into tiny top/bottom
            // AGSL edge bands (~10% of screen) + zero-FBO direct middle (~90% of screen), avoiding
            // a 10.4MB 1080x2400 offscreen RenderEffect FBO on every 144Hz scroll/flip frame.
            val useBandSplit = shader != null &&
                !isRobolectric &&
                offsetYPx == 0f &&
                enabled &&
                h > 1f &&
                (topBandNeedPx + botBandNeedPx) < h * 0.65f
            if (!needFade || useBandSplit) {
                renderEffect = null
                compositingStrategy = CompositingStrategy.Auto
            } else if (shader != null) {
                val tEn = if (enableTop) 1f else 0f
                val bEn = if (enableBottom) 1f else 0f
                val topQuant = (topStrength * 40f).roundToInt().coerceIn(0, 40)
                val bottomQuant = (bottomStrength * 40f).roundToInt().coerceIn(0, 40)

                renderEffect = effectCache.getOrCreate(
                    shader = shader,
                    offsetY = offsetYPx,
                    height = h,
                    topEnabled = tEn,
                    topStart = rawTopStart,
                    topEnd = rawTopEnd,
                    bottomEnabled = bEn,
                    bottomStart = rawBotStart,
                    bottomEnd = rawBotEnd,
                    maxBlur = blurPx,
                    topStrengthQuant = topQuant,
                    quantTopStrength = topQuant / 40f,
                    bottomStrengthQuant = bottomQuant,
                    quantBottomStrength = bottomQuant / 40f,
                )
                compositingStrategy = CompositingStrategy.Auto
            } else {
                renderEffect = null
                compositingStrategy = CompositingStrategy.Offscreen
            }
        }
        .drawWithContent {
            val topStrength = if (enableTop) {
                (topStrengthProvider?.invoke() ?: strength).coerceIn(0f, 1f)
            } else {
                0f
            }
            val bottomStrength = if (enableBottom) {
                (bottomStrengthProvider?.invoke() ?: strength).coerceIn(0f, 1f)
            } else {
                0f
            }
            val h = size.height
            val wPx = ceil(size.width).toInt().coerceAtLeast(1)
            val hPx = ceil(h).toInt().coerceAtLeast(1)
            val topActive = enabled && enableTop && topStrength > 0.01f
            val botActive = enabled && enableBottom && bottomStrength > 0.01f
            val rawTopStart = topFadeStart.toPx().coerceIn(0f, h * 0.25f)
            val rawTopEnd = topFadeEnd.toPx()
                .coerceAtLeast(rawTopStart + 1f)
                .coerceAtMost(if (enableBottom) h * 0.45f else h * 0.65f)
            val rawBotEnd = (h - bottomFadeInset.toPx()).coerceAtLeast(rawTopEnd + 2f)
            val rawBotStart = (rawBotEnd - bottomFadeSpan.toPx())
                .coerceAtLeast(if (enableTop) h * 0.52f else rawTopEnd + 1f)
                .coerceAtMost(rawBotEnd - 1f)
            val blurPx = maxBlur.toPx().coerceAtLeast(0f)
            val blurPadPx = ceil(blurPx + 4f).toInt().coerceAtLeast(4)
            val topBandNeedPx = if (topActive) rawTopEnd + blurPadPx.toFloat() else 0f
            val botBandNeedPx = if (botActive) (h - rawBotStart) + blurPadPx.toFloat() else 0f
            val canBandSplit = shader != null &&
                !isRobolectric &&
                offsetYPx == 0f &&
                enabled &&
                h > 2f &&
                wPx >= 2 &&
                (topBandNeedPx + botBandNeedPx) < h * 0.65f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated

            if (canBandSplit) {
                if (!topActive && !botActive) {
                    drawContent()
                    return@drawWithContent
                }
                val topSplitY = if (topActive) ceil(rawTopEnd).toInt().coerceIn(2, hPx) else 0
                val botSplitY = if (botActive) floor(rawBotStart).toInt().coerceIn(topSplitY, hPx) else hPx

                // Record child display list ONCE (CompositingStrategy.Auto = 0 Offscreen FBO).
                sourceContentLayer.clip = false
                sourceContentLayer.renderEffect = null
                sourceContentLayer.compositingStrategy = LayerCompositingStrategy.Auto
                sourceContentLayer.record(size = IntSize(wPx, hPx)) {
                    this@drawWithContent.drawContent()
                }

                // 1) Middle 80-90% of screen: zero offscreen FBO, zero AGSL shader!
                if (botSplitY > topSplitY) {
                    clipRect(
                        left = 0f,
                        top = topSplitY.toFloat(),
                        right = size.width,
                        bottom = botSplitY.toFloat(),
                    ) {
                        drawLayer(sourceContentLayer)
                    }
                }

                // 2) Top edge band only (~9-12% of screen): identical 13-tap radial blur + S-curve fade.
                if (topActive && topSplitY > 0) {
                    val topRecordH = (topSplitY + blurPadPx).coerceIn(2, hPx)
                    val topQuant = (topStrength * 40f).roundToInt().coerceIn(0, 40)
                    topBandLayer.clip = true
                    topBandLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    topBandLayer.renderEffect = topBandEffectCache.getOrCreate(
                        shader = shader,
                        offsetY = 0f,
                        height = topRecordH.toFloat(),
                        topEnabled = 1f,
                        topStart = rawTopStart,
                        topEnd = rawTopEnd,
                        bottomEnabled = 0f,
                        bottomStart = topRecordH.toFloat(),
                        bottomEnd = topRecordH.toFloat(),
                        maxBlur = blurPx,
                        topStrengthQuant = topQuant,
                        quantTopStrength = topQuant / 40f,
                        bottomStrengthQuant = 0,
                        quantBottomStrength = 0f,
                    )
                    if (bandRecordCache.topW != wPx ||
                        bandRecordCache.topH != topRecordH ||
                        bandRecordCache.topSrc !== sourceContentLayer
                    ) {
                        topBandLayer.record(size = IntSize(wPx, topRecordH)) {
                            drawLayer(sourceContentLayer)
                        }
                        bandRecordCache.topW = wPx
                        bandRecordCache.topH = topRecordH
                        bandRecordCache.topSrc = sourceContentLayer
                    }
                    clipRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = topSplitY.toFloat(),
                    ) {
                        drawLayer(topBandLayer)
                    }
                }

                // 3) Bottom edge band only (~8-10% of screen): identical 13-tap radial blur + S-curve fade.
                if (botActive && botSplitY < hPx) {
                    val botRecordTop = (botSplitY - blurPadPx).coerceAtLeast(0)
                    val botRecordH = (hPx - botRecordTop).coerceAtLeast(2)
                    val bottomQuant = (bottomStrength * 40f).roundToInt().coerceIn(0, 40)
                    val localBotStart = (rawBotStart - botRecordTop.toFloat()).coerceIn(0f, (botRecordH - 1).toFloat())
                    val localBotEnd = (rawBotEnd - botRecordTop.toFloat()).coerceIn(localBotStart + 1f, botRecordH.toFloat())
                    bottomBandLayer.clip = true
                    bottomBandLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    bottomBandLayer.renderEffect = bottomBandEffectCache.getOrCreate(
                        shader = shader,
                        offsetY = 0f,
                        height = botRecordH.toFloat(),
                        topEnabled = 0f,
                        topStart = 0f,
                        topEnd = 0f,
                        bottomEnabled = 1f,
                        bottomStart = localBotStart,
                        bottomEnd = localBotEnd,
                        maxBlur = blurPx,
                        topStrengthQuant = 0,
                        quantTopStrength = 0f,
                        bottomStrengthQuant = bottomQuant,
                        quantBottomStrength = bottomQuant / 40f,
                    )
                    if (bandRecordCache.botW != wPx ||
                        bandRecordCache.botTop != botRecordTop ||
                        bandRecordCache.botH != botRecordH ||
                        bandRecordCache.botSrc !== sourceContentLayer
                    ) {
                        bottomBandLayer.record(size = IntSize(wPx, botRecordH)) {
                            translate(left = 0f, top = -botRecordTop.toFloat()) {
                                drawLayer(sourceContentLayer)
                            }
                        }
                        bandRecordCache.botW = wPx
                        bandRecordCache.botTop = botRecordTop
                        bandRecordCache.botH = botRecordH
                        bandRecordCache.botSrc = sourceContentLayer
                    }
                    clipRect(
                        left = 0f,
                        top = botSplitY.toFloat(),
                        right = size.width,
                        bottom = size.height,
                    ) {
                        translate(left = 0f, top = botRecordTop.toFloat()) {
                            drawLayer(bottomBandLayer)
                        }
                    }
                }
                return@drawWithContent
            }

            drawContent()
            val needFallback = enabled &&
                (enableTop || enableBottom) &&
                shader == null &&
                size.height > 2f &&
                (topStrength > 0.01f || bottomStrength > 0.01f)
            if (needFallback) {

                val cachedBrush = dstInCache.brush
                val brush = if (
                    cachedBrush != null &&
                    abs(dstInCache.height - h) <= 0.5f &&
                    dstInCache.topEnabled == enableTop &&
                    dstInCache.bottomEnabled == enableBottom &&
                    abs(dstInCache.topStart - rawTopStart) <= 0.5f &&
                    abs(dstInCache.topEnd - rawTopEnd) <= 0.5f &&
                    abs(dstInCache.bottomStart - rawBotStart) <= 0.5f &&
                    abs(dstInCache.bottomEnd - rawBotEnd) <= 0.5f &&
                    dstInCache.topStrengthQuant == (topStrength * 40f).roundToInt() &&
                    dstInCache.bottomStrengthQuant == (bottomStrength * 40f).roundToInt()
                ) {
                    cachedBrush
                } else {
                    val stops = buildList {
                        if (enableTop) {
                            val sF = (rawTopStart / h).coerceIn(0f, 0.99f)
                            val eF = (rawTopEnd / h).coerceIn(sF + 0.002f, 0.995f)
                            val span = eF - sF
                            add(0.0f to Color.Transparent)
                            if (sF > 0.001f) add(sF to Color.Transparent)
                            add((sF + span * 0.20f) to Color.Black.copy(alpha = 0.08f * topStrength))
                            add((sF + span * 0.42f) to Color.Black.copy(alpha = 0.28f * topStrength))
                            add((sF + span * 0.66f) to Color.Black.copy(alpha = 0.60f * topStrength))
                            add((sF + span * 0.86f) to Color.Black.copy(alpha = 0.88f * topStrength))
                            add(eF to Color.Black.copy(alpha = topStrength))
                        } else {
                            add(0.0f to Color.Black)
                        }
                        if (enableBottom) {
                            val bSF = (rawBotStart / h).coerceIn(0.01f, 0.995f)
                            val bEF = (rawBotEnd / h).coerceIn(bSF + 0.002f, 1.0f)
                            val span = bEF - bSF
                            add(bSF to Color.Black.copy(alpha = bottomStrength))
                            add((bSF + span * 0.14f) to Color.Black.copy(alpha = 0.88f * bottomStrength))
                            add((bSF + span * 0.34f) to Color.Black.copy(alpha = 0.60f * bottomStrength))
                            add((bSF + span * 0.58f) to Color.Black.copy(alpha = 0.28f * bottomStrength))
                            add((bSF + span * 0.80f) to Color.Black.copy(alpha = 0.08f * bottomStrength))
                            add(bEF to Color.Transparent)
                            if (bEF < 0.999f) add(1.0f to Color.Transparent)
                        } else {
                            add(1.0f to Color.Black)
                        }
                    }.toTypedArray()
                    Brush.verticalGradient(colorStops = stops).also {
                        dstInCache.height = h
                        dstInCache.topEnabled = enableTop
                        dstInCache.bottomEnabled = enableBottom
                        dstInCache.topStart = rawTopStart
                        dstInCache.topEnd = rawTopEnd
                        dstInCache.bottomStart = rawBotStart
                        dstInCache.bottomEnd = rawBotEnd
                        dstInCache.topStrengthQuant = (topStrength * 40f).roundToInt()
                        dstInCache.bottomStrengthQuant = (bottomStrength * 40f).roundToInt()
                        dstInCache.brush = it
                    }
                }
                drawRect(
                    brush = brush,
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/**
 * Legacy wrapper delegating to [unifiedScrollEdgeBlurFade] so existing callers
 * (`ShelfSeriesModal.kt`, `FolderImportSelectionModal.kt`) share the exact unified AGSL shader.
 */
internal fun Modifier.floatingScrollEdgeBlurFade(
    enableTop: Boolean,
    topFadeStart: Dp = 8.dp,
    topFadeEnd: Dp = 74.dp,
    enableBottom: Boolean = false,
    bottomFadeSpan: Dp = 64.dp,
    bottomFadeInset: Dp = 8.dp,
    maxBlur: Dp = 9.dp,
    enabled: Boolean = true,
): Modifier = unifiedScrollEdgeBlurFade(
    enableTop = enableTop,
    topFadeStart = topFadeStart,
    topFadeEnd = topFadeEnd,
    enableBottom = enableBottom,
    bottomFadeSpan = bottomFadeSpan,
    bottomFadeInset = bottomFadeInset,
    maxBlur = maxBlur,
    enabled = enabled,
    offsetYPx = 0f,
    strength = 1f,
)

/**
 * Legacy wrapper delegating to the unified [AGSL_UNIFIED_SCROLL_EDGE_VEIL] shader for
 * Hero cover transitions in/out of the Series modal volume grid.
 */
internal fun Modifier.heroSeriesModalEdgeBlurFade(
    resolveModalClipRect: () -> Rect?,
    expandAverageProgressProvider: () -> Float,
): Modifier = composed {
    val isRobolectric = remember { isRobolectricRuntime() }
    val shader = remember(isRobolectric) {
        if (!isRobolectric) RuntimeShader(AGSL_UNIFIED_SCROLL_EDGE_VEIL) else null
    }
    val effectCache = remember { UnifiedScrollEdgeEffectCache() }

    this.graphicsLayer {
        val modalRect = resolveModalClipRect()
        val topEn = HeroSeriesModalEdgeFadeHolder.topEnabled
        val botEn = HeroSeriesModalEdgeFadeHolder.bottomEnabled
        val tAvg = expandAverageProgressProvider().coerceIn(0f, 1f)
        val u = (tAvg / 0.35f).coerceIn(0f, 1f)
        val clipT = u * u * (3f - 2f * u)
        val strength = (1f - clipT).coerceIn(0f, 1f)
        val needEffect = modalRect != null &&
            (topEn || botEn) &&
            modalRect.height > 20f &&
            strength > 0.01f &&
            shader != null
        if (!needEffect) {
            renderEffect = null
            compositingStrategy = CompositingStrategy.Auto
        } else {
            val h = modalRect.height
            val offY = modalRect.top
            val tEn = if (topEn) 1f else 0f
            val bEn = if (botEn) 1f else 0f
            val rawTopStart = HeroSeriesModalEdgeFadeHolder.topStartPx.coerceIn(0f, h * 0.25f)
            val rawTopEnd = HeroSeriesModalEdgeFadeHolder.topEndPx
                .coerceAtLeast(rawTopStart + 1f)
                .coerceAtMost(if (botEn) h * 0.45f else h * 0.65f)
            val rawBotEnd = (h - HeroSeriesModalEdgeFadeHolder.bottomInsetPx).coerceAtLeast(rawTopEnd + 2f)
            val rawBotStart = (rawBotEnd - HeroSeriesModalEdgeFadeHolder.bottomSpanPx)
                .coerceAtLeast(if (topEn) h * 0.52f else rawTopEnd + 1f)
                .coerceAtMost(rawBotEnd - 1f)
            val blurPx = HeroSeriesModalEdgeFadeHolder.maxBlurPx.coerceAtLeast(0f)
            val sQuant = (strength * 40f).roundToInt().coerceIn(0, 40)
            val quantStrength = sQuant / 40f

            renderEffect = effectCache.getOrCreate(
                shader = shader,
                offsetY = offY,
                height = h,
                topEnabled = tEn,
                topStart = rawTopStart,
                topEnd = rawTopEnd,
                bottomEnabled = bEn,
                bottomStart = rawBotStart,
                bottomEnd = rawBotEnd,
                maxBlur = blurPx,
                topStrengthQuant = sQuant,
                quantTopStrength = quantStrength,
                bottomStrengthQuant = sQuant,
                quantBottomStrength = quantStrength,
            )
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
}

@Language("AGSL")
private const val AGSL_HORIZONTAL_SCROLL_EDGE_VEIL = """
uniform shader uContent;
uniform float uWidth;
uniform float uLeftEnabled;
uniform float uLeftStart;
uniform float uLeftEnd;
uniform float uRightEnabled;
uniform float uRightStart;
uniform float uRightEnd;
uniform float uMaxBlurPx;
uniform float uLeftStrength;
uniform float uRightStrength;

half4 sampleClampedX(float2 pt) {
    float maxX = max(uWidth - 1.0, 0.0);
    return uContent.eval(float2(clamp(pt.x, 0.0, maxX), pt.y));
}

half4 sampleRadialBlurX(float2 fragCoord, float r) {
    half4 acc = sampleClampedX(fragCoord) * half(0.24);
    float r1 = 0.55 * r;
    acc += (
        sampleClampedX(fragCoord + float2(1.0, 0.0) * r1) +
        sampleClampedX(fragCoord + float2(-1.0, 0.0) * r1) +
        sampleClampedX(fragCoord + float2(0.0, 1.0) * r1) +
        sampleClampedX(fragCoord + float2(0.0, -1.0) * r1)
    ) * half(0.11);
    acc += (
        sampleClampedX(fragCoord + float2(0.707, 0.707) * r) +
        sampleClampedX(fragCoord + float2(-0.707, 0.707) * r) +
        sampleClampedX(fragCoord + float2(-0.707, -0.707) * r) +
        sampleClampedX(fragCoord + float2(0.707, -0.707) * r)
    ) * half(0.08);
    return acc;
}

half4 main(float2 fragCoord) {
    float x = fragCoord.x;
    if (uLeftEnabled > 0.5 && x < uLeftEnd) {
        if (x <= uLeftStart) {
            if (uLeftStrength >= 0.999) {
                return half4(0.0);
            }
            return uContent.eval(fragCoord) * half(1.0 - uLeftStrength);
        }
        float t = clamp((x - uLeftStart) / max(uLeftEnd - uLeftStart, 1.0), 0.0, 1.0);
        float blurFactor = (1.0 - t) * (1.0 - t) * uLeftStrength;
        half4 acc = sampleRadialBlurX(fragCoord, blurFactor * uMaxBlurPx);
        float s = t * t * (3.0 - 2.0 * t);
        float fadeAlpha = mix(1.0, s * mix(0.65, 1.0, s), uLeftStrength);
        return acc * half(fadeAlpha);
    }
    if (uRightEnabled > 0.5 && x > uRightStart) {
        if (x >= uRightEnd) {
            if (uRightStrength >= 0.999) {
                return half4(0.0);
            }
            return uContent.eval(fragCoord) * half(1.0 - uRightStrength);
        }
        float t = clamp((uRightEnd - x) / max(uRightEnd - uRightStart, 1.0), 0.0, 1.0);
        float blurFactor = (1.0 - t) * (1.0 - t) * uRightStrength;
        half4 acc = sampleRadialBlurX(fragCoord, blurFactor * uMaxBlurPx);
        float s = t * t * (3.0 - 2.0 * t);
        float fadeAlpha = mix(1.0, s * mix(0.65, 1.0, s), uRightStrength);
        return acc * half(fadeAlpha);
    }
    return uContent.eval(fragCoord);
}
"""

private class HorizontalScrollEdgeEffectCache {
    var width = -1f
    var leftEnabled = -1f
    var leftStart = -1f
    var leftEnd = -1f
    var rightEnabled = -1f
    var rightStart = -1f
    var rightEnd = -1f
    var maxBlur = -1f
    var leftStrengthQuant = -1
    var rightStrengthQuant = -1
    var effect: RenderEffect? = null

    fun getOrCreate(
        shader: RuntimeShader,
        width: Float,
        leftEnabled: Float,
        leftStart: Float,
        leftEnd: Float,
        rightEnabled: Float,
        rightStart: Float,
        rightEnd: Float,
        maxBlur: Float,
        leftStrengthQuant: Int,
        quantLeftStrength: Float,
        rightStrengthQuant: Int,
        quantRightStrength: Float,
    ): RenderEffect? {
        val same = effect != null &&
            abs(this.width - width) <= 0.5f &&
            this.leftEnabled == leftEnabled &&
            abs(this.leftStart - leftStart) <= 0.5f &&
            abs(this.leftEnd - leftEnd) <= 0.5f &&
            this.rightEnabled == rightEnabled &&
            abs(this.rightStart - rightStart) <= 0.5f &&
            abs(this.rightEnd - rightEnd) <= 0.5f &&
            abs(this.maxBlur - maxBlur) <= 0.25f &&
            this.leftStrengthQuant == leftStrengthQuant &&
            this.rightStrengthQuant == rightStrengthQuant
        if (same) return effect

        shader.setFloatUniform("uWidth", width)
        shader.setFloatUniform("uLeftEnabled", leftEnabled)
        shader.setFloatUniform("uLeftStart", leftStart)
        shader.setFloatUniform("uLeftEnd", leftEnd)
        shader.setFloatUniform("uRightEnabled", rightEnabled)
        shader.setFloatUniform("uRightStart", rightStart)
        shader.setFloatUniform("uRightEnd", rightEnd)
        shader.setFloatUniform("uMaxBlurPx", maxBlur)
        shader.setFloatUniform("uLeftStrength", quantLeftStrength)
        shader.setFloatUniform("uRightStrength", quantRightStrength)
        val created = AndroidRenderEffect
            .createRuntimeShaderEffect(shader, "uContent")
            .asComposeRenderEffect()
        this.width = width
        this.leftEnabled = leftEnabled
        this.leftStart = leftStart
        this.leftEnd = leftEnd
        this.rightEnabled = rightEnabled
        this.rightStart = rightStart
        this.rightEnd = rightEnd
        this.maxBlur = maxBlur
        this.leftStrengthQuant = leftStrengthQuant
        this.rightStrengthQuant = rightStrengthQuant
        this.effect = created
        return created
    }
}

/**
 * Horizontal AGSL progressive blur + S-curve alpha edge veil safe inside Vitro Liquid Glass
 * containers (`CompositingStrategy.Auto`, zero `BlendMode.DstIn` holes on Android 16 HWUI).
 */
internal fun Modifier.horizontalScrollEdgeBlurFade(
    enableLeft: Boolean,
    enableRight: Boolean,
    leftInset: Dp = 2.dp,
    leftSpan: Dp = 26.dp,
    rightInset: Dp = 2.dp,
    rightSpan: Dp = 30.dp,
    maxBlur: Dp = 6.dp,
    leftStrengthProvider: (() -> Float)? = null,
    rightStrengthProvider: (() -> Float)? = null,
    keepEffectMounted: Boolean = false,
): Modifier = composed {
    val isRobolectric = remember { isRobolectricRuntime() }
    val shader = remember(isRobolectric) {
        if (!isRobolectric) RuntimeShader(AGSL_HORIZONTAL_SCROLL_EDGE_VEIL) else null
    }
    val effectCache = remember { HorizontalScrollEdgeEffectCache() }

    this.graphicsLayer {
        val lStr = if (enableLeft) (leftStrengthProvider?.invoke() ?: 1f).coerceIn(0f, 1f) else 0f
        val rStr = if (enableRight) (rightStrengthProvider?.invoke() ?: 1f).coerceIn(0f, 1f) else 0f
        val active = (lStr > 0.01f || rStr > 0.01f) || (keepEffectMounted && shader != null)
        if (!active || shader == null || size.width <= 4f) {
            renderEffect = null
            compositingStrategy = CompositingStrategy.Auto
        } else {
            val w = size.width
            val rawLeftStart = leftInset.toPx().coerceIn(0f, w * 0.15f)
            val rawLeftEnd = (rawLeftStart + leftSpan.toPx()).coerceAtMost(w * 0.35f).coerceAtLeast(rawLeftStart + 1f)
            val rawRightEnd = (w - rightInset.toPx()).coerceAtLeast(rawLeftEnd + 2f)
            val rawRightStart = (rawRightEnd - rightSpan.toPx()).coerceAtLeast(w * 0.60f).coerceAtMost(rawRightEnd - 1f)
            val blurPx = maxBlur.toPx().coerceAtLeast(0f)
            val lQuant = (lStr * 40f).roundToInt().coerceIn(0, 40)
            val rQuant = (rStr * 40f).roundToInt().coerceIn(0, 40)
            renderEffect = effectCache.getOrCreate(
                shader = shader,
                width = w,
                leftEnabled = if (enableLeft) 1f else 0f,
                leftStart = rawLeftStart,
                leftEnd = rawLeftEnd,
                rightEnabled = if (enableRight) 1f else 0f,
                rightStart = rawRightStart,
                rightEnd = rawRightEnd,
                maxBlur = blurPx,
                leftStrengthQuant = lQuant,
                quantLeftStrength = lQuant / 40f,
                rightStrengthQuant = rQuant,
                quantRightStrength = rQuant / 40f,
            )
            compositingStrategy = CompositingStrategy.Auto
        }
    }
}
