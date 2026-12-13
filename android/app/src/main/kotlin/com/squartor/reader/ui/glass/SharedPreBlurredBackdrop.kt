package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.SurfaceMaterialMode
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt

private val cachedGlassBackdropLayerField: java.lang.reflect.Field? by lazy {
    runCatching {
        GlassBackdrop::class.java.declaredFields
            .firstOrNull { androidx.compose.ui.graphics.layer.GraphicsLayer::class.java.isAssignableFrom(it.type) }
            ?.apply { isAccessible = true }
    }.getOrNull()
}

private val cachedGlassBackdropCoordsField: java.lang.reflect.Field? by lazy {
    runCatching {
        GlassBackdrop::class.java.declaredFields
            .firstOrNull { androidx.compose.ui.layout.LayoutCoordinates::class.java.isAssignableFrom(it.type) }
            ?.apply { isAccessible = true }
    }.getOrNull()
}

private val cachedGlassBackdropCtor: java.lang.reflect.Constructor<GlassBackdrop>? by lazy {
    runCatching {
        GlassBackdrop::class.java.getDeclaredConstructor(androidx.compose.ui.graphics.layer.GraphicsLayer::class.java)
            .apply { isAccessible = true }
    }.getOrNull()
}

internal fun readVitroBackdropLayer(backdrop: GlassBackdrop?): GraphicsLayer? {
    if (backdrop == null) return null
    return runCatching {
        cachedGlassBackdropLayerField?.get(backdrop) as? GraphicsLayer
    }.getOrNull()
}

internal fun readAttachedVitroBackdropCoordinates(backdrop: GlassBackdrop?): LayoutCoordinates? {
    if (backdrop == null) return null
    return runCatching {
        (cachedGlassBackdropCoordsField?.get(backdrop) as? LayoutCoordinates)?.takeIf { it.isAttached }
    }.getOrNull()
}

internal fun writeAttachedVitroBackdropCoordinates(backdrop: GlassBackdrop?, coords: LayoutCoordinates?) {
    if (backdrop == null || coords == null || !coords.isAttached) return
    runCatching {
        val field = cachedGlassBackdropCoordsField ?: return
        if (field.get(backdrop) !== coords) {
            field.set(backdrop, coords)
        }
    }
}

/**
 * 为共享同一个底层 [GraphicsLayer]（如 `sharedWaterfallVitroBackdrop`）但空间位置重叠的互斥卡片
 * （在读足迹卡、书架筛选栏、一镜到底形变壳）创建拥有独立 `_panes` 列表的轻量 [GlassBackdrop] 视图：
 * - 零额外 FBO 录制（直接复用同一个 `layer`）；
 * - 彻底杜绝 Vitro `glassBeneath` 将隐藏页/形变层的旧 `GlassPane` 叠加进当前可见卡片导致动画结束瞬间玻璃光影突变。
 */
@Composable
internal fun rememberIsolatedVitroBackdrop(source: GlassBackdrop?): GlassBackdrop? {
    val isolated = remember(source) {
        if (source == null) {
            null
        } else {
            runCatching {
                val layer = readVitroBackdropLayer(source)
                if (layer != null) cachedGlassBackdropCtor?.newInstance(layer) else null
            }.getOrNull() ?: source
        }
    }
    if (isolated != null && isolated !== source) {
        syncVitroBackdropCoordinates(from = source, to = isolated)
    }
    return isolated
}

internal fun syncVitroBackdropCoordinates(
    from: GlassBackdrop?,
    to: GlassBackdrop?,
    fallbackCoords: LayoutCoordinates? = null,
) {
    val resolved = readAttachedVitroBackdropCoordinates(from)
        ?: fallbackCoords?.takeIf { it.isAttached }
        ?: return
    if (from != null) {
        writeAttachedVitroBackdropCoordinates(from, resolved)
    }
    if (to != null && to !== from) {
        writeAttachedVitroBackdropCoordinates(to, resolved)
    }
}

/**
 * Builds a dedicated [GlassBackdrop] backed by a caller-driven composite [GraphicsLayer]
 * (e.g. combining `rootBackdrop` + `MainBottomNavigationDockSlot` while the `+` orb menu is open)
 * so overlays sitting above the Dock refract BOTH page content and Dock tabs with zero idle cost.
 */
@Composable
internal fun rememberCompositeVitroBackdrop(
    enabled: Boolean,
): Pair<androidx.compose.ui.graphics.layer.GraphicsLayer, GlassBackdrop?> {
    val compositeLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val compositeBackdrop = remember(compositeLayer, enabled) {
        if (!enabled) {
            null
        } else {
            runCatching { cachedGlassBackdropCtor?.newInstance(compositeLayer) }.getOrNull()
        }
    }
    return compositeLayer to compositeBackdrop
}

/**
 * Resolution scale for the Apple-grade shared downsampled hardware blur pass:
 * - `0f`: bypass pre-blur for CleanMinimal AND LiquidGlass across the full slider range so Vitro
 *   samples crisp 100% full-resolution content behind razor-sharp edge refraction (0 plastic haze,
 *   slider drives pure black/white tint depth).
 * - `0.25f` (1/4 res, 16x fewer pixels = 270x600 on 1080p): Frosted Glass, driven via a two-stage
 *   2x cascaded anti-aliasing pyramid (`1.0 -> 0.5 -> 0.25`).
 */
internal fun resolvePreBlurDownsampleScale(
    blurLevel: Float,
    material: SurfaceMaterialMode,
    enableLiquidPreBlur: Boolean = false,
    liquidPreBlurScale: Float = 0.5f,
): Float {
    if (!material.usesRealtimeBackdrop) return 0f
    if (material == SurfaceMaterialMode.frostedGlass) return 0.25f
    if (material == SurfaceMaterialMode.liquidGlass && enableLiquidPreBlur && blurLevel.coerceIn(0f, 1f) > 0.001f) {
        return liquidPreBlurScale.coerceIn(0.25f, 0.5f)
    }
    return 0f
}

/**
 * Any downsampling ratio `<= 0.25f` (e.g. Frosted Glass `0.25f` or 1/6-res tab-slide scale) MUST
 * pass through an intermediate 0.5x hardware bilinear pre-filter stage (`1.0 -> 0.5 -> target`)
 * instead of jumping directly from `1.0 -> <=0.25`, preserving Nyquist anti-aliasing.
 */
internal fun requiresTwoStageCascadePyramid(downsampleScale: Float): Boolean =
    downsampleScale > 0.01f && downsampleScale <= 0.25f + 0.001f

/**
 * Scales full-resolution equivalent Gaussian blur radius (px) proportionally into downsampled space
 * so `0.5f` and `0.25f` tiers preserve identical perceived optical blur density.
 */
internal fun computePreBlurDownsampledRadiusPx(
    fullResBlurPx: Float,
    downsampleScale: Float,
): Float = (fullResBlurPx * downsampleScale).coerceIn(0.5f, 48f)

/**
 * Full-resolution equivalent Gaussian blur radius (in dp) for the shared pre-blur pass:
 * - `0f` for CleanMinimal and un-preblurred LiquidGlass.
 * - Matches `computeOptimizedVitroBlurDp` (`5.6f * (0.72b + 0.28b^2)`) when `enableLiquidPreBlur` is ON.
 * - `2.6..7.0dp` for FrostedGlass (creamy Apple frosted glass at <0.6ms GPU).
 */
internal fun computeSharedPreBlurFullResDp(
    blurLevel: Float,
    material: SurfaceMaterialMode,
    enableLiquidPreBlur: Boolean = false,
): Float {
    val b = blurLevel.coerceIn(0f, 1f)
    if (material == SurfaceMaterialMode.frostedGlass) {
        val rawCurve = 0.32f * b + 0.68f * b * b
        return 2.6f + 4.4f * rawCurve
    }
    if (material == SurfaceMaterialMode.liquidGlass && enableLiquidPreBlur && b > 0.001f) {
        val liquidCurve = 0.72f * b + 0.28f * b * b
        return 5.6f * liquidCurve
    }
    return 0f
}

/**
 * Identity-checked list of [GraphicsLayer] instances whose pixels are ALREADY hardware-blurred once
 * per frame via [SharedPreBlurredVitroBackdrop]. Any Vitro pane whose backdrop wraps one of these
 * layers passes `blurRadius = 0.dp` to Vitro — skipping Vitro's Pass-1 `across` shader & dropping
 * `seen()` from 33 taps/px to 1 single texture tap/px while keeping 100% authentic bevel refraction,
 * specular rim lighting, and adaptive dark/light veil.
 * Modals/popovers using their own un-blurred composite backdrop are NOT in this list and keep full blur.
 */
internal val LocalPreBlurredVitroLayers = staticCompositionLocalOf<List<GraphicsLayer>> {
    emptyList()
}

/**
 * Active [SharedPreBlurredVitroBackdrop] holders in the current tree, allowing
 * [SurfaceMaterialMode.frostedGlass] panes to sample the pre-blurred [GraphicsLayer] directly via a
 * single native hardware texture blit (0 Vitro `GlassNode`, 0 AGSL `RuntimeShader`, 0 per-pane FBO).
 */
internal val LocalPreBlurredVitroBackdrops = staticCompositionLocalOf<List<SharedPreBlurredVitroBackdrop>> {
    emptyList()
}

internal fun findPreBlurredBackdrop(
    backdrop: GlassBackdrop?,
    holders: List<SharedPreBlurredVitroBackdrop>,
): SharedPreBlurredVitroBackdrop? {
    if (backdrop == null || holders.isEmpty()) return null
    for (i in holders.indices) {
        if (holders[i].backdrop === backdrop) return holders[i]
    }
    val layer = readVitroBackdropLayer(backdrop) ?: return null
    for (i in holders.indices) {
        if (holders[i].outputLayer === layer) return holders[i]
    }
    return null
}

internal fun isBackdropLayerPreBlurred(
    backdrop: GlassBackdrop?,
    preBlurredLayers: List<GraphicsLayer>,
): Boolean {
    if (backdrop == null || preBlurredLayers.isEmpty()) return false
    val layer = readVitroBackdropLayer(backdrop) ?: return false
    for (i in preBlurredLayers.indices) {
        if (preBlurredLayers[i] === layer) return true
    }
    return false
}

/**
 * Shared 1/4-resolution (or 1/2-res at ultra-low blur) hardware pre-blur pipeline for Vitro & native
 * FrostedGlass backdrops:
 * - [bakeTopRegion]: crops to top fraction (e.g. 68% waterfall region), cutting blur pixels by 32%.
 * - [bakeTab0Composite]: composites already-blurred `waterfallPreBlur.bakedLayer` (top 68%) with a
 *   signature-cached bottom Dock strip (re-baked ONLY on scroll/theme/material/data change -> 0.00ms
 *   replay of 24 covers & 0.00ms replay of ReadingNow's 3 Vitro cards on Tab 0 idle!).
 * - [bakeDualBands]: blurs ONLY top chrome band + bottom Dock band on Tabs 1..3 & tab transitions,
 *   letting Skia quickReject ~55% middle screen content and cutting blur area by >2x.
 * - [bakeFull]: full-screen 1/4-res blur whenever middle-of-screen popovers/modals/sheets are open.
 */
internal class SharedPreBlurredVitroBackdrop(
    private val halfResLayer: GraphicsLayer,
    private val downsampleLayer: GraphicsLayer,
    val bakedLayer: GraphicsLayer,
    private val bottomHalfResLayer: GraphicsLayer,
    private val bottomDownsampleLayer: GraphicsLayer,
    private val bottomBakedLayer: GraphicsLayer,
    val outputLayer: GraphicsLayer,
    val backdrop: GlassBackdrop?,
) {
    private var cachedBlurPx: Float = -1f
    private var cachedEffect: RenderEffect? = null
    private var cachedBottomSig: Long = Long.MIN_VALUE
    private var cachedBottomBaseSig: Long = Long.MIN_VALUE
    private var hasBakedBottom: Boolean = false
    private var bakedBottomTopPx: Float = 0f
    private var bakedBottomInvSx: Float = 1f
    private var bakedBottomInvSy: Float = 1f
    private var lastBakeUptimeMs: Long = 0L
    private var lastContentSig: Long = Long.MIN_VALUE
    private var lastCompositedWaterfallVersion: Long = -1L
    private var lastCompositeWasTab0: Boolean = false

    var bakeVersion: Long = 0L
        private set
    var sourceCoords: LayoutCoordinates? = null
        private set
    var hasBaked: Boolean = false
        private set
    val readyTickState: androidx.compose.runtime.MutableIntState =
        androidx.compose.runtime.mutableIntStateOf(0)

    fun attachSourceCoords(sourceBackdrop: GlassBackdrop? = null, coords: LayoutCoordinates?) {
        val prev = sourceCoords
        val target = backdrop
        if (coords != null && coords.isAttached) {
            sourceCoords = coords
            if (sourceBackdrop != null) {
                writeAttachedVitroBackdropCoordinates(sourceBackdrop, coords)
            }
            if (target != null) {
                writeAttachedVitroBackdropCoordinates(target, coords)
            }
            if (prev == null || prev !== coords) {
                readyTickState.intValue++
            }
        }
    }

    fun notifyReadyIfBaked() {
        if (hasBaked && sourceCoords?.isAttached == true) {
            readyTickState.intValue++
        }
    }
    var bakedFullWidthPx: Int = 0
        private set
    var bakedRegionHeightPx: Int = 0
        private set
    var bakedInvSx: Float = 1f
        private set
    var bakedInvSy: Float = 1f
        private set
    var directImageBitmap: ImageBitmap? = null
        private set
    var directImageSize: IntSize = IntSize.Zero
        private set
    var isFrozenSnapshot: Boolean = false
        private set
    private var needsReadyNotifyOnNextBake: Boolean = false
    private var bakedFullHeightPx: Int = 0
    private var bakedTopBandPx: Int = 0
    private var bakedBotAtlasY: Float = 0f
    private var lastBakeWasSingleAtlasDualBand: Boolean = false
    private var lastBakeWasTwoBandDualBand: Boolean = false
    private var frozenTopAtlasBmp: ImageBitmap? = null
    private var frozenBottomBandBmp: ImageBitmap? = null
    private var bakedFullResBlurPx: Float = -1f
    private var bakedDownsampleScale: Float = -1f

    fun matchesBlurConfig(fullResBlurPx: Float, downsampleScale: Float): Boolean =
        hasBaked &&
            abs(bakedFullResBlurPx - fullResBlurPx) <= 0.15f &&
            abs(bakedDownsampleScale - downsampleScale) <= 0.01f

    fun isTab0BottomCached(bottomStripSignature: Long): Boolean =
        hasBaked &&
            hasBakedBottom &&
            lastCompositeWasTab0 &&
            cachedBottomBaseSig == bottomStripSignature

    fun releaseOffscreen() {
        halfResLayer.renderEffect = null
        halfResLayer.compositingStrategy = LayerCompositingStrategy.Auto
        downsampleLayer.renderEffect = null
        downsampleLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bottomHalfResLayer.renderEffect = null
        bottomHalfResLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bottomDownsampleLayer.renderEffect = null
        bottomDownsampleLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bottomBakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
        outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
        cachedBlurPx = -1f
        cachedEffect = null
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        lastBakeUptimeMs = 0L
        lastContentSig = Long.MIN_VALUE
        lastCompositedWaterfallVersion = -1L
        lastCompositeWasTab0 = false
        hasBaked = false
        hasBakedBottom = false
        directImageBitmap = null
        directImageSize = IntSize.Zero
        isFrozenSnapshot = false
        needsReadyNotifyOnNextBake = false
        frozenTopAtlasBmp = null
        frozenBottomBandBmp = null
        lastBakeWasSingleAtlasDualBand = false
        lastBakeWasTwoBandDualBand = false
        bakedFullResBlurPx = -1f
        bakedDownsampleScale = -1f
    }

    /**
     * Records a region of [srcLayer] into [targetBakedLayer], automatically inserting an unblurred
     * `0.5f` hardware bilinear anti-aliasing pre-filter stage (`midHalfResLayer`) whenever
     * [requiresTwoStageCascadePyramid] is true (`downsampleScale <= 0.25f`).
     */
    private fun recordBlurredBand(
        drawScope: DrawScope,
        srcLayer: GraphicsLayer,
        srcW: Int,
        srcH: Int,
        srcOffsetY: Float,
        dsW: Int,
        dsH: Int,
        downsampleScale: Float,
        blurEffect: RenderEffect,
        midHalfResLayer: GraphicsLayer,
        targetDownsampleLayer: GraphicsLayer,
        targetBakedLayer: GraphicsLayer,
    ) {
        val dsSize = IntSize(dsW, dsH)
        if (requiresTwoStageCascadePyramid(downsampleScale)) {
            val halfW = (srcW * 0.5f).roundToInt().coerceAtLeast(2)
            val halfH = (srcH * 0.5f).roundToInt().coerceAtLeast(2)
            val halfSx = halfW.toFloat() / srcW.toFloat()
            val halfSy = halfH.toFloat() / srcH.toFloat()
            if (midHalfResLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                midHalfResLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
            }
            midHalfResLayer.clip = true
            midHalfResLayer.renderEffect = null
            with(drawScope) {
                midHalfResLayer.record(size = IntSize(halfW, halfH)) {
                    withTransform({
                        scale(scaleX = halfSx, scaleY = halfSy, pivot = Offset.Zero)
                        if (srcOffsetY != 0f) {
                            translate(left = 0f, top = srcOffsetY)
                        }
                    }) {
                        drawLayer(srcLayer)
                    }
                }
            }
            val stage2Sx = dsW.toFloat() / halfW.toFloat()
            val stage2Sy = dsH.toFloat() / halfH.toFloat()
            targetDownsampleLayer.clip = true
            targetDownsampleLayer.compositingStrategy = LayerCompositingStrategy.Auto
            targetDownsampleLayer.renderEffect = blurEffect
            with(drawScope) {
                targetDownsampleLayer.record(size = dsSize) {
                    withTransform({
                        scale(scaleX = stage2Sx, scaleY = stage2Sy, pivot = Offset.Zero)
                    }) {
                        drawLayer(midHalfResLayer)
                    }
                }
            }
        } else {
            if (midHalfResLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                midHalfResLayer.renderEffect = null
                midHalfResLayer.compositingStrategy = LayerCompositingStrategy.Auto
            }
            val sx = dsW.toFloat() / srcW.toFloat()
            val sy = dsH.toFloat() / srcH.toFloat()
            targetDownsampleLayer.clip = true
            targetDownsampleLayer.compositingStrategy = LayerCompositingStrategy.Auto
            targetDownsampleLayer.renderEffect = blurEffect
            with(drawScope) {
                targetDownsampleLayer.record(size = dsSize) {
                    withTransform({
                        scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                        if (srcOffsetY != 0f) {
                            translate(left = 0f, top = srcOffsetY)
                        }
                    }) {
                        drawLayer(srcLayer)
                    }
                }
            }
        }
        if (targetBakedLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
            targetBakedLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
        }
        targetBakedLayer.clip = true
        targetBakedLayer.renderEffect = null
        with(drawScope) {
            targetBakedLayer.record(size = dsSize) {
                drawLayer(targetDownsampleLayer)
            }
        }
    }

    private fun resolveBlurEffect(dsBlurPx: Float): RenderEffect? {
        if (cachedEffect == null || abs(dsBlurPx - cachedBlurPx) > 0.05f) {
            cachedEffect = runCatching {
                AndroidRenderEffect.createBlurEffect(
                    dsBlurPx,
                    dsBlurPx,
                    AndroidShader.TileMode.CLAMP,
                ).asComposeRenderEffect()
            }.getOrNull()
            cachedBlurPx = dsBlurPx
        }
        return cachedEffect
    }

    private fun resolveSourceLayer(sourceBackdrop: GlassBackdrop): GraphicsLayer? =
        runCatching {
            cachedGlassBackdropLayerField?.get(sourceBackdrop) as? GraphicsLayer
        }.getOrNull()

    private fun updateCoords(sourceBackdrop: GlassBackdrop?, targetBackdrop: GlassBackdrop, explicitCoords: LayoutCoordinates?) {
        val resolved = explicitCoords?.takeIf { it.isAttached }
            ?: sourceBackdrop?.let { readAttachedVitroBackdropCoordinates(it) }
        if (resolved != null) {
            if (sourceBackdrop != null) {
                writeAttachedVitroBackdropCoordinates(sourceBackdrop, resolved)
            }
            writeAttachedVitroBackdropCoordinates(targetBackdrop, resolved)
            sourceCoords = resolved
        }
    }

    fun bakeFrom(
        drawScope: DrawScope,
        sourceBackdrop: GlassBackdrop,
        fullResBlurPx: Float,
        downsampleScale: Float,
        sourceCoords: LayoutCoordinates? = null,
        minBakeIntervalMs: Long = 0L,
        contentSignature: Long = Long.MIN_VALUE,
    ) {
        bakeTopRegion(
            drawScope = drawScope,
            sourceBackdrop = sourceBackdrop,
            fullResBlurPx = fullResBlurPx,
            downsampleScale = downsampleScale,
            heightFraction = 1f,
            sourceCoords = sourceCoords,
            minBakeIntervalMs = minBakeIntervalMs,
            contentSignature = contentSignature,
        )
    }

    /**
     * Bakes directly from a caller-owned static [GraphicsLayer] (recorded once when size changes)
     * without attaching a per-frame Vitro `.glassBackdrop(...)` recorder on static artwork.
     */
    fun bakeFromLayer(
        drawScope: DrawScope,
        sourceLayer: GraphicsLayer,
        fullResBlurPx: Float,
        downsampleScale: Float,
        sourceCoords: LayoutCoordinates? = null,
        minBakeIntervalMs: Long = 0L,
        contentSignature: Long = Long.MIN_VALUE,
    ) {
        val targetBackdrop = backdrop ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return

        val nowMs = if (minBakeIntervalMs > 0L) SystemClock.uptimeMillis() else 0L
        if (minBakeIntervalMs > 0L &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == hPx &&
            matchesBlurConfig(fullResBlurPx, downsampleScale) &&
            contentSignature == lastContentSig &&
            (nowMs - lastBakeUptimeMs) in 0L until minBakeIntervalMs
        ) {
            updateCoords(null, targetBackdrop, sourceCoords)
            return
        }

        val dsW = (wPx * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsH = (hPx * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsBlurPx = computePreBlurDownsampledRadiusPx(fullResBlurPx, downsampleScale)
        val blurEffect = resolveBlurEffect(dsBlurPx) ?: return

        recordBlurredBand(
            drawScope = drawScope,
            srcLayer = sourceLayer,
            srcW = wPx,
            srcH = hPx,
            srcOffsetY = 0f,
            dsW = dsW,
            dsH = dsH,
            downsampleScale = downsampleScale,
            blurEffect = blurEffect,
            midHalfResLayer = halfResLayer,
            targetDownsampleLayer = downsampleLayer,
            targetBakedLayer = bakedLayer,
        )

        val invSx = wPx.toFloat() / dsW.toFloat()
        val invSy = hPx.toFloat() / dsH.toFloat()
        outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
        with(drawScope) {
            outputLayer.record(size = IntSize(wPx, hPx)) {
                withTransform({
                    scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                }) {
                    drawLayer(bakedLayer)
                }
            }
        }
        val notifyReady = !hasBaked || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
        bakedFullWidthPx = wPx
        bakedRegionHeightPx = hPx
        bakedInvSx = invSx
        bakedInvSy = invSy
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = fullResBlurPx
        bakedDownsampleScale = downsampleScale
        lastBakeUptimeMs = if (minBakeIntervalMs > 0L) nowMs else SystemClock.uptimeMillis()
        lastContentSig = contentSignature
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastCompositedWaterfallVersion = -1L
        lastBakeWasSingleAtlasDualBand = false
        lastBakeWasTwoBandDualBand = false
        hasBaked = true
        bakeVersion++
        updateCoords(null, targetBackdrop, sourceCoords)
        if (notifyReady) {
            readyTickState.intValue++
        }
    }

    /**
     * Self-contained offscreen bake directly from an in-memory [ImageBitmap] (e.g. cached
     * `SettingsAtmosphereGlowBitmapCache` bitmap). Never references a transient `GlassBackdrop`
     * `GraphicsLayer`, so `outputLayer` stays 100% valid even when never drawn onscreen until a
     * SubPage opens later (completely prevents disposed/empty black `srcLayer` in Light Mode!).
     */
    fun bakeImageBitmap(
        drawScope: DrawScope,
        bitmap: ImageBitmap,
        fullResBlurPx: Float,
        downsampleScale: Float,
        sourceCoords: LayoutCoordinates? = null,
        contentSignature: Long = Long.MIN_VALUE,
    ) {
        val targetBackdrop = backdrop ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return

        val resolved = sourceCoords?.takeIf { it.isAttached }
        if (resolved != null) {
            writeAttachedVitroBackdropCoordinates(targetBackdrop, resolved)
            this.sourceCoords = resolved
        }
        val unchanged = hasBaked &&
            contentSignature != Long.MIN_VALUE &&
            contentSignature == lastContentSig &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == hPx &&
            kotlin.math.abs(bakedFullResBlurPx - fullResBlurPx) < 0.05f &&
            kotlin.math.abs(bakedDownsampleScale - downsampleScale) < 0.005f
        if (unchanged) return

        // Release any stale auxiliary Offscreen FBOs so Android 16 HWUI can never evict an
        // unreferenced Offscreen backdrop to transparent black (0,0,0) during mid-close subpage
        // switches. `bitmap` (e.g. 270×600 SettingsAtmosphereGlowBitmapCache radial blobs) is
        // already far smoother than a screen-space Gaussian blur; recording `drawImage(bitmap)`
        // directly into `outputLayer` (LayerCompositingStrategy.Auto) is permanently backed by
        // the cached ImageBitmap, 100% immune to FBO eviction, and saves ~2.6MB VRAM + flush cost.
        if (halfResLayer.compositingStrategy != LayerCompositingStrategy.Auto || halfResLayer.renderEffect != null) {
            halfResLayer.renderEffect = null
            halfResLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
        if (downsampleLayer.compositingStrategy != LayerCompositingStrategy.Auto || downsampleLayer.renderEffect != null) {
            downsampleLayer.renderEffect = null
            downsampleLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
        if (bakedLayer.compositingStrategy != LayerCompositingStrategy.Auto || bakedLayer.renderEffect != null) {
            bakedLayer.renderEffect = null
            bakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }

        val fullSize = IntSize(wPx, hPx)
        outputLayer.clip = true
        outputLayer.renderEffect = null
        outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
        with(drawScope) {
            outputLayer.record(size = fullSize) {
                drawImage(
                    image = bitmap,
                    dstSize = fullSize,
                    filterQuality = FilterQuality.Low,
                )
            }
        }
        val notifyReady = !hasBaked || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
        bakedFullWidthPx = wPx
        bakedRegionHeightPx = hPx
        bakedInvSx = 1f
        bakedInvSy = 1f
        directImageBitmap = bitmap
        directImageSize = fullSize
        bakedFullResBlurPx = fullResBlurPx
        bakedDownsampleScale = downsampleScale
        lastBakeUptimeMs = SystemClock.uptimeMillis()
        lastContentSig = contentSignature
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastCompositedWaterfallVersion = -1L
        lastBakeWasSingleAtlasDualBand = false
        lastBakeWasTwoBandDualBand = false
        hasBaked = true
        bakeVersion++
        if (notifyReady) {
            readyTickState.intValue++
        }
    }

    fun bakeTopRegion(
        drawScope: DrawScope,
        sourceBackdrop: GlassBackdrop,
        fullResBlurPx: Float,
        downsampleScale: Float,
        heightFraction: Float = 0.68f,
        sourceCoords: LayoutCoordinates? = null,
        minBakeIntervalMs: Long = 0L,
        contentSignature: Long = Long.MIN_VALUE,
    ) {
        val targetBackdrop = backdrop ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return
        val clampedFrac = heightFraction.coerceIn(0.20f, 1f)
        val regionHPx = (hPx * clampedFrac).roundToInt().coerceIn(4, hPx)

        val nowMs = if (minBakeIntervalMs > 0L) SystemClock.uptimeMillis() else 0L
        if (minBakeIntervalMs > 0L &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == regionHPx &&
            matchesBlurConfig(fullResBlurPx, downsampleScale) &&
            contentSignature == lastContentSig &&
            (nowMs - lastBakeUptimeMs) in 0L until minBakeIntervalMs
        ) {
            updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
            return
        }

        val srcLayer = resolveSourceLayer(sourceBackdrop) ?: return
        val dsW = (wPx * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsH = (regionHPx * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsBlurPx = computePreBlurDownsampledRadiusPx(fullResBlurPx, downsampleScale)
        val blurEffect = resolveBlurEffect(dsBlurPx) ?: return

        recordBlurredBand(
            drawScope = drawScope,
            srcLayer = srcLayer,
            srcW = wPx,
            srcH = regionHPx,
            srcOffsetY = 0f,
            dsW = dsW,
            dsH = dsH,
            downsampleScale = downsampleScale,
            blurEffect = blurEffect,
            midHalfResLayer = halfResLayer,
            targetDownsampleLayer = downsampleLayer,
            targetBakedLayer = bakedLayer,
        )

        val invSx = wPx.toFloat() / dsW.toFloat()
        val invSy = regionHPx.toFloat() / dsH.toFloat()
        outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
        with(drawScope) {
            outputLayer.record(size = IntSize(wPx, hPx)) {
                withTransform({
                    scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                }) {
                    drawLayer(bakedLayer)
                }
            }
        }
        val notifyReady = !hasBaked || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
        bakedFullWidthPx = wPx
        bakedRegionHeightPx = regionHPx
        bakedInvSx = invSx
        bakedInvSy = invSy
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = fullResBlurPx
        bakedDownsampleScale = downsampleScale
        lastBakeUptimeMs = if (minBakeIntervalMs > 0L) nowMs else SystemClock.uptimeMillis()
        lastContentSig = contentSignature
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastCompositedWaterfallVersion = -1L
        lastBakeWasSingleAtlasDualBand = false
        lastBakeWasTwoBandDualBand = false
        hasBaked = true
        bakeVersion++
        updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
        if (notifyReady) {
            readyTickState.intValue++
        }
    }

    /**
     * Zero-replay Tab 0 settled composite: reuses [waterfallSource]'s already-blurred top region
     * directly and caches the bottom Dock strip across waterfall idle frames until
     * [bottomStripSignature] changes (scroll/theme/material/blur/data/size).
     */
    fun bakeTab0Composite(
        drawScope: DrawScope,
        sourceBackdrop: GlassBackdrop,
        waterfallSource: SharedPreBlurredVitroBackdrop,
        fullResBlurPx: Float,
        downsampleScale: Float,
        bottomBandPx: Float,
        bottomStripSignature: Long,
        forceRefreshBottom: Boolean = false,
        sourceCoords: LayoutCoordinates? = null,
    ) {
        val targetBackdrop = backdrop ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return
        if (!waterfallSource.hasBaked || waterfallSource.bakedFullWidthPx != wPx) {
            bakeDualBands(
                drawScope = drawScope,
                sourceBackdrop = sourceBackdrop,
                fullResBlurPx = fullResBlurPx,
                downsampleScale = downsampleScale,
                topBandPx = (hPx * 0.28f),
                bottomBandPx = bottomBandPx,
                sourceCoords = sourceCoords,
            )
            return
        }

        val bandH = bottomBandPx.roundToInt().coerceIn(8, hPx)
        val bottomTop = (hPx - bandH).coerceAtLeast(0).toFloat()
        val fullBottomSig = ((bottomStripSignature * 31L + wPx) * 31L + hPx) * 31L + bandH
        val needRebakeBottom = forceRefreshBottom ||
            !hasBakedBottom ||
            cachedBottomSig != fullBottomSig

        if (needRebakeBottom) {
            val srcLayer = resolveSourceLayer(sourceBackdrop) ?: return
            val dsW = (wPx * downsampleScale).roundToInt().coerceAtLeast(2)
            val dsH = (bandH * downsampleScale).roundToInt().coerceAtLeast(2)
            val dsBlurPx = computePreBlurDownsampledRadiusPx(fullResBlurPx, downsampleScale)
            val blurEffect = resolveBlurEffect(dsBlurPx) ?: return

            recordBlurredBand(
                drawScope = drawScope,
                srcLayer = srcLayer,
                srcW = wPx,
                srcH = bandH,
                srcOffsetY = -bottomTop,
                dsW = dsW,
                dsH = dsH,
                downsampleScale = downsampleScale,
                blurEffect = blurEffect,
                midHalfResLayer = bottomHalfResLayer,
                targetDownsampleLayer = bottomDownsampleLayer,
                targetBakedLayer = bottomBakedLayer,
            )
            bakedBottomTopPx = bottomTop
            bakedBottomInvSx = wPx.toFloat() / dsW.toFloat()
            bakedBottomInvSy = bandH.toFloat() / dsH.toFloat()
            cachedBottomSig = fullBottomSig
            cachedBottomBaseSig = bottomStripSignature
            hasBakedBottom = true
        }

        if (!needRebakeBottom &&
            hasBaked &&
            lastCompositeWasTab0 &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == hPx &&
            lastCompositedWaterfallVersion == waterfallSource.bakeVersion
        ) {
            updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
            return
        }

        val wfInvSx = waterfallSource.bakedInvSx
        val wfInvSy = waterfallSource.bakedInvSy
        val wfBaked = waterfallSource.bakedLayer
        val botTop = bakedBottomTopPx
        val botInvSx = bakedBottomInvSx
        val botInvSy = bakedBottomInvSy
        outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
        with(drawScope) {
            outputLayer.record(size = IntSize(wPx, hPx)) {
                withTransform({
                    scale(scaleX = wfInvSx, scaleY = wfInvSy, pivot = Offset.Zero)
                }) {
                    drawLayer(wfBaked)
                }
                withTransform({
                    translate(left = 0f, top = botTop)
                    scale(scaleX = botInvSx, scaleY = botInvSy, pivot = Offset.Zero)
                }) {
                    drawLayer(bottomBakedLayer)
                }
            }
        }
        bakedFullWidthPx = wPx
        bakedRegionHeightPx = hPx
        bakedInvSx = wfInvSx
        bakedInvSy = wfInvSy
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = fullResBlurPx
        bakedDownsampleScale = downsampleScale
        lastCompositeWasTab0 = true
        lastCompositedWaterfallVersion = waterfallSource.bakeVersion
        lastBakeWasSingleAtlasDualBand = false
        lastBakeWasTwoBandDualBand = false
        hasBaked = true
        bakeVersion++
        updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
    }

    /**
     * 185Hz single-atlas dual-band pre-blur for Tabs 1..3 and tab transitions when no middle overlay
     * is open:
     * - Packs BOTH top chrome band and bottom Dock band into ONE compact `downsampleLayer` atlas
     *   (separated by an isolated blur gutter) and executes ONE single hardware `RenderEffect` blur
     *   pass directly into `Offscreen`, eliminating 4 redundant RenderTarget switches & 2 full FBO
     *   copies per frame (`bakedLayer` / `bottomBakedLayer` bypassed!).
     * - When [skipBlurForFastSlide] is true (rapid tab slide), passes `srcLayer` straight through
     *   `outputLayer` with ZERO blur FBO allocations while keeping `outputLayer` identity intact so
     *   Vitro `GlassNode`s never detach or flicker.
     */
    fun bakeDualBands(
        drawScope: DrawScope,
        sourceBackdrop: GlassBackdrop,
        fullResBlurPx: Float,
        downsampleScale: Float,
        topBandPx: Float,
        bottomBandPx: Float,
        sourceCoords: LayoutCoordinates? = null,
        skipBlurForFastSlide: Boolean = false,
        minBakeIntervalMs: Long = 0L,
    ) {
        if (isFrozenSnapshot) return
        val targetBackdrop = backdrop ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return

        val topH = topBandPx.roundToInt().coerceIn(8, hPx)
        val botH = bottomBandPx.roundToInt().coerceIn(8, hPx)
        val nowMs = if (minBakeIntervalMs > 0L) SystemClock.uptimeMillis() else 0L
        if (!skipBlurForFastSlide &&
            !needsReadyNotifyOnNextBake &&
            minBakeIntervalMs > 0L &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == (topH + botH) &&
            matchesBlurConfig(fullResBlurPx, downsampleScale) &&
            (nowMs - lastBakeUptimeMs) in 0L until minBakeIntervalMs
        ) {
            updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
            return
        }

        val srcLayer = resolveSourceLayer(sourceBackdrop) ?: return

        if (skipBlurForFastSlide) {
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            with(drawScope) {
                outputLayer.record(size = IntSize(wPx, hPx)) {
                    drawLayer(srcLayer)
                }
            }
            bakedFullWidthPx = wPx
            bakedRegionHeightPx = hPx
            cachedBottomSig = Long.MIN_VALUE
            hasBakedBottom = false
            lastBakeWasSingleAtlasDualBand = false
            lastBakeWasTwoBandDualBand = false
            hasBaked = true
            bakeVersion++
            updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
            return
        }

        if (topH + botH >= (hPx * 0.88f).roundToInt()) {
            bakeFrom(drawScope, sourceBackdrop, fullResBlurPx, downsampleScale, sourceCoords)
            return
        }
        val dsW = (wPx * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsTopH = (topH * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsBotH = (botH * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsBlurPx = computePreBlurDownsampledRadiusPx(fullResBlurPx, downsampleScale)
        val blurEffect = resolveBlurEffect(dsBlurPx) ?: return
        val bottomTop = (hPx - botH).coerceAtLeast(0).toFloat()

        if (requiresTwoStageCascadePyramid(downsampleScale)) {
            // FrostedGlass 0.25x still uses 2x anti-aliased cascade per band
            recordBlurredBand(
                drawScope = drawScope,
                srcLayer = srcLayer,
                srcW = wPx,
                srcH = topH,
                srcOffsetY = 0f,
                dsW = dsW,
                dsH = dsTopH,
                downsampleScale = downsampleScale,
                blurEffect = blurEffect,
                midHalfResLayer = halfResLayer,
                targetDownsampleLayer = downsampleLayer,
                targetBakedLayer = bakedLayer,
            )
            recordBlurredBand(
                drawScope = drawScope,
                srcLayer = srcLayer,
                srcW = wPx,
                srcH = botH,
                srcOffsetY = -bottomTop,
                dsW = dsW,
                dsH = dsBotH,
                downsampleScale = downsampleScale,
                blurEffect = blurEffect,
                midHalfResLayer = bottomHalfResLayer,
                targetDownsampleLayer = bottomDownsampleLayer,
                targetBakedLayer = bottomBakedLayer,
            )
            val invSx = wPx.toFloat() / dsW.toFloat()
            val invSyTop = topH.toFloat() / dsTopH.toFloat()
            val invSyBot = botH.toFloat() / dsBotH.toFloat()
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            with(drawScope) {
                outputLayer.record(size = IntSize(wPx, hPx)) {
                    withTransform({
                        scale(scaleX = invSx, scaleY = invSyTop, pivot = Offset.Zero)
                    }) {
                        drawLayer(bakedLayer)
                    }
                    withTransform({
                        translate(left = 0f, top = bottomTop)
                        scale(scaleX = invSx, scaleY = invSyBot, pivot = Offset.Zero)
                    }) {
                        drawLayer(bottomBakedLayer)
                    }
                }
            }
            bakedInvSx = invSx
            bakedInvSy = invSyTop
            bakedBottomInvSx = invSx
            bakedBottomInvSy = invSyBot
            lastBakeWasSingleAtlasDualBand = false
            lastBakeWasTwoBandDualBand = true
            bakedBotAtlasY = 0f
        } else {
            // 185Hz Single-Atlas Fast Path (0.35x..0.5x LiquidGlass):
            // 1) Record both bands into `downsampleLayer` (`Auto` + `renderEffect = blurEffect`),
            // 2) Bake ONCE into `bakedLayer` (`Offscreen`, `renderEffect = null`) so HWUI caches the
            //    post-blur pixels in ONE compact 378x316 FBO (never re-running RenderEffect on every
            //    drawLayer call inside Vitro's 5 panes!),
            // 3) Expose both bands cleanly through `outputLayer` as pure zero-shader texture quads!
            val gutterPx = (dsBlurPx * 2.5f).roundToInt().coerceIn(8, 32)
            val atlasH = dsTopH + gutterPx + dsBotH
            val atlasSize = IntSize(dsW, atlasH)
            val sx = dsW.toFloat() / wPx.toFloat()
            val syTop = dsTopH.toFloat() / topH.toFloat()
            val syBot = dsBotH.toFloat() / botH.toFloat()
            val botAtlasY = (dsTopH + gutterPx).toFloat()

            downsampleLayer.clip = true
            downsampleLayer.compositingStrategy = LayerCompositingStrategy.Auto
            downsampleLayer.renderEffect = blurEffect
            with(drawScope) {
                downsampleLayer.record(size = atlasSize) {
                    // Top band -> [0, dsTopH]
                    withTransform({
                        clipRect(left = 0f, top = 0f, right = dsW.toFloat(), bottom = dsTopH.toFloat())
                        scale(scaleX = sx, scaleY = syTop, pivot = Offset.Zero)
                    }) {
                        drawLayer(srcLayer)
                    }
                    val botPadPx = (gutterPx * 0.5f).coerceAtLeast(1f)
                    withTransform({
                        clipRect(
                            left = 0f,
                            top = (botAtlasY - botPadPx).coerceAtLeast(dsTopH.toFloat() + 1f),
                            right = dsW.toFloat(),
                            bottom = atlasH.toFloat(),
                        )
                        translate(left = 0f, top = botAtlasY)
                        scale(scaleX = sx, scaleY = syBot, pivot = Offset.Zero)
                        translate(left = 0f, top = -bottomTop)
                    }) {
                        drawLayer(srcLayer)
                    }
                }
            }
            if (bakedLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                bakedLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
            }
            bakedLayer.clip = true
            bakedLayer.renderEffect = null
            with(drawScope) {
                bakedLayer.record(size = atlasSize) {
                    drawLayer(downsampleLayer)
                }
            }

            val invSx = wPx.toFloat() / dsW.toFloat()
            val invSyTop = topH.toFloat() / dsTopH.toFloat()
            val invSyBot = botH.toFloat() / dsBotH.toFloat()
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            with(drawScope) {
                outputLayer.record(size = IntSize(wPx, hPx)) {
                    withTransform({
                        clipRect(left = 0f, top = 0f, right = wPx.toFloat(), bottom = topH.toFloat())
                        scale(scaleX = invSx, scaleY = invSyTop, pivot = Offset.Zero)
                    }) {
                        drawLayer(bakedLayer)
                    }
                    withTransform({
                        clipRect(left = 0f, top = bottomTop, right = wPx.toFloat(), bottom = hPx.toFloat())
                        translate(left = 0f, top = bottomTop - botAtlasY * invSyBot)
                        scale(scaleX = invSx, scaleY = invSyBot, pivot = Offset.Zero)
                    }) {
                        drawLayer(bakedLayer)
                    }
                }
            }
            bakedInvSx = invSx
            bakedInvSy = invSyTop
            bakedBottomInvSx = invSx
            bakedBottomInvSy = invSyBot
            lastBakeWasSingleAtlasDualBand = true
            lastBakeWasTwoBandDualBand = false
            bakedBotAtlasY = botAtlasY
        }

        bakedFullWidthPx = wPx
        bakedFullHeightPx = hPx
        bakedTopBandPx = topH
        bakedRegionHeightPx = topH + botH
        bakedBottomTopPx = bottomTop
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        hasBakedBottom = false
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = fullResBlurPx
        bakedDownsampleScale = downsampleScale
        lastBakeUptimeMs = SystemClock.uptimeMillis()
        lastCompositeWasTab0 = false
        hasBaked = true
        bakeVersion++
        updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
        if (needsReadyNotifyOnNextBake) {
            needsReadyNotifyOnNextBake = false
            readyTickState.intValue++
        }
    }

    /**
     * Freezes the already-blurred tiny dual-band atlas (`~378×316`, `< 0.5ms`) into static
     * [ImageBitmap](s) and detaches [outputLayer] from live `srcLayer` so child `RenderNode`
     * invalidations (e.g. Stats 3D `SeriesCardFlip` exposing the `#0A0B0F` stage void) can NEVER
     * propagate dirty bits through HWUI and flash top/bottom glass chrome charcoal-black mid-flip!
     */
    suspend fun freezeDualBandAtlasSnapshot(
        density: androidx.compose.ui.unit.Density,
        layoutDirection: LayoutDirection,
        shouldStayFrozen: () -> Boolean = { true },
    ): Boolean {
        if (!shouldStayFrozen()) return false
        if (!hasBaked || bakedFullWidthPx <= 4 || bakedFullHeightPx <= 4) return false
        if (!lastBakeWasSingleAtlasDualBand && !lastBakeWasTwoBandDualBand) return false
        val wPx = bakedFullWidthPx
        val hPx = bakedFullHeightPx
        val topH = bakedTopBandPx.coerceIn(8, hPx)
        val bottomTop = bakedBottomTopPx.coerceIn(0f, hPx.toFloat())
        val invSx = bakedInvSx
        val invSyTop = bakedInvSy
        val invSyBot = bakedBottomInvSy
        if (lastBakeWasSingleAtlasDualBand) {
            val atlasBmp = try {
                bakedLayer.toImageBitmap()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return false
            }
            // Re-check AFTER suspending PixelCopy readback so a late callback can NEVER overwrite
            // `outputLayer` with a stale pre-flip bitmap after the flip has already unfrozen!
            if (!shouldStayFrozen()) return false
            val botAtlasY = bakedBotAtlasY
            frozenTopAtlasBmp = atlasBmp
            frozenBottomBandBmp = null
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            outputLayer.record(
                density = density,
                layoutDirection = layoutDirection,
                size = IntSize(wPx, hPx),
            ) {
                withTransform({
                    clipRect(left = 0f, top = 0f, right = wPx.toFloat(), bottom = topH.toFloat())
                    scale(scaleX = invSx, scaleY = invSyTop, pivot = Offset.Zero)
                }) {
                    drawImage(image = atlasBmp, filterQuality = FilterQuality.Low)
                }
                withTransform({
                    clipRect(left = 0f, top = bottomTop, right = wPx.toFloat(), bottom = hPx.toFloat())
                    translate(left = 0f, top = bottomTop - botAtlasY * invSyBot)
                    scale(scaleX = invSx, scaleY = invSyBot, pivot = Offset.Zero)
                }) {
                    drawImage(image = atlasBmp, filterQuality = FilterQuality.Low)
                }
            }
        } else {
            val topBmp = try {
                bakedLayer.toImageBitmap()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return false
            }
            if (!shouldStayFrozen()) return false
            val botBmp = try {
                bottomBakedLayer.toImageBitmap()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return false
            }
            if (!shouldStayFrozen()) return false
            frozenTopAtlasBmp = topBmp
            frozenBottomBandBmp = botBmp
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            outputLayer.record(
                density = density,
                layoutDirection = layoutDirection,
                size = IntSize(wPx, hPx),
            ) {
                withTransform({
                    scale(scaleX = invSx, scaleY = invSyTop, pivot = Offset.Zero)
                }) {
                    drawImage(image = topBmp, filterQuality = FilterQuality.Low)
                }
                withTransform({
                    translate(left = 0f, top = bottomTop)
                    scale(scaleX = invSx, scaleY = invSyBot, pivot = Offset.Zero)
                }) {
                    drawImage(image = botBmp, filterQuality = FilterQuality.Low)
                }
            }
        }
        isFrozenSnapshot = true
        needsReadyNotifyOnNextBake = false
        bakeVersion++
        readyTickState.intValue++
        return true
    }

    fun requestGlassPaneRefresh() {
        needsReadyNotifyOnNextBake = true
        lastBakeUptimeMs = 0L
    }

    fun unfreezeSnapshot() {
        val hadFrozen = isFrozenSnapshot || frozenTopAtlasBmp != null || frozenBottomBandBmp != null
        isFrozenSnapshot = false
        frozenTopAtlasBmp = null
        frozenBottomBandBmp = null
        if (hadFrozen) {
            needsReadyNotifyOnNextBake = true
            lastBakeUptimeMs = 0L
        }
    }
}

@Composable
internal fun rememberSharedPreBlurredVitroBackdrop(
    enabled: Boolean,
): SharedPreBlurredVitroBackdrop {
    val halfResLayer = rememberGraphicsLayer()
    val downsampleLayer = rememberGraphicsLayer()
    val bakedLayer = rememberGraphicsLayer()
    val bottomHalfResLayer = rememberGraphicsLayer()
    val bottomDownsampleLayer = rememberGraphicsLayer()
    val bottomBakedLayer = rememberGraphicsLayer()
    val outputLayer = rememberGraphicsLayer()
    val holder = remember(
        halfResLayer,
        downsampleLayer,
        bakedLayer,
        bottomHalfResLayer,
        bottomDownsampleLayer,
        bottomBakedLayer,
        outputLayer,
        enabled,
    ) {
        val backdrop = if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { cachedGlassBackdropCtor?.newInstance(outputLayer) }.getOrNull()
        } else {
            null
        }
        SharedPreBlurredVitroBackdrop(
            halfResLayer = halfResLayer,
            downsampleLayer = downsampleLayer,
            bakedLayer = bakedLayer,
            bottomHalfResLayer = bottomHalfResLayer,
            bottomDownsampleLayer = bottomDownsampleLayer,
            bottomBakedLayer = bottomBakedLayer,
            outputLayer = outputLayer,
            backdrop = backdrop,
        )
    }
    LaunchedEffect(holder, enabled) {
        if (!enabled) {
            holder.releaseOffscreen()
        }
    }
    androidx.compose.runtime.DisposableEffect(holder) {
        onDispose { holder.releaseOffscreen() }
    }
    return holder
}

/**
 * Native hardware-blit frosted glass surface for [SurfaceMaterialMode.frostedGlass]:
 * clips to [shape], translates to the pane's exact coordinates inside [holder], blits the shared
 * pre-blurred [SharedPreBlurredVitroBackdrop.outputLayer] in a single GPU texture draw call, and
 * layers a calibrated frosted veil + luminous hairline rim.
 * Zero Vitro `GlassNode`, zero AGSL `RuntimeShader`, zero per-pane `RenderEffect` FBO.
 */
@Composable
internal fun Modifier.nativePreBlurredFrostedSurface(
    shape: Shape,
    holder: SharedPreBlurredVitroBackdrop,
    veilColor: Color,
    luminanceLiftColor: Color,
    rimBrush: Brush?,
    fallbackColor: Color,
    suspended: Boolean = false,
    hidden: Boolean = false,
    rimWidthDp: Dp = 0.65.dp,
    backdropSampleRectProvider: ((LayoutCoordinates) -> Rect)? = null,
): Modifier {
    val paneCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val posTracker = remember {
        object {
            var x = Float.NaN
            var y = Float.NaN
            var w = -1
            var h = -1
        }
    }
    var coordsVersion by remember { mutableIntStateOf(0) }
    val latestHolder by rememberUpdatedState(holder)
    val latestVeil by rememberUpdatedState(veilColor)
    val latestLift by rememberUpdatedState(luminanceLiftColor)
    val latestRimBrush by rememberUpdatedState(rimBrush)
    val latestFallback by rememberUpdatedState(fallbackColor)
    val latestSuspended by rememberUpdatedState(suspended)
    val latestHidden by rememberUpdatedState(hidden)
    val latestRimWidthDp by rememberUpdatedState(rimWidthDp)
    val latestSampleRectProvider by rememberUpdatedState(backdropSampleRectProvider)
    val flipCoordCtx = LocalDualFaceFlipCoordContext.current
    val outlineCache = remember(shape) {
        object {
            var size: Size = Size.Unspecified
            var layoutDirection: LayoutDirection? = null
            var density: Float = -1f
            var cornerPx: Float = -1f
            var outline: Outline? = null
            val path: Path = Path()
            var strokePx: Float = -1f
            var stroke: Stroke? = null
        }
    }
    return this
        .onGloballyPositioned { coords ->
            paneCoordsRef[0] = coords
            if (flipCoordCtx?.isRotated() == true) return@onGloballyPositioned
            val pos = coords.positionInRoot()
            val sz = coords.size
            if (posTracker.x.isNaN() ||
                abs(pos.x - posTracker.x) > 0.25f ||
                abs(pos.y - posTracker.y) > 0.25f ||
                sz.width != posTracker.w ||
                sz.height != posTracker.h
            ) {
                posTracker.x = pos.x
                posTracker.y = pos.y
                posTracker.w = sz.width
                posTracker.h = sz.height
                coordsVersion++
            }
        }
        .drawBehind {
            @Suppress("UNUSED_EXPRESSION")
            coordsVersion
            @Suppress("UNUSED_EXPRESSION")
            latestHolder.readyTickState.intValue
            if (latestHidden || size.width <= 1f || size.height <= 1f) return@drawBehind
            val cornerProbe = if (shape is CornerBasedShape) shape.topStart.toPx(size, this) else -1f
            if (outlineCache.outline == null ||
                outlineCache.size != size ||
                outlineCache.layoutDirection != layoutDirection ||
                outlineCache.density != density ||
                abs(outlineCache.cornerPx - cornerProbe) > 0.25f
            ) {
                val created = shape.createOutline(size, layoutDirection, this)
                outlineCache.outline = created
                outlineCache.path.rewind()
                outlineCache.path.addOutline(created)
                outlineCache.size = size
                outlineCache.layoutDirection = layoutDirection
                outlineCache.density = density
                outlineCache.cornerPx = cornerProbe
            }
            val clipOutlinePath = outlineCache.path
            val outline = outlineCache.outline ?: return@drawBehind
            val h = latestHolder
            val bCoords = h.sourceCoords
            val pCoords = paneCoordsRef[0]
            val customRectProvider = latestSampleRectProvider
            val canSample = !latestSuspended &&
                h.hasBaked &&
                bCoords != null &&
                bCoords.isAttached &&
                (customRectProvider != null || (pCoords != null && pCoords.isAttached))
            if (canSample) {
                val sampleRect = if (customRectProvider != null) {
                    runCatching { customRectProvider(bCoords) }.getOrNull()
                        ?.takeIf {
                            it.left.isFinite() &&
                                it.top.isFinite() &&
                                it.width > 1f &&
                                it.height > 1f
                        }
                } else if (pCoords != null) {
                    val flatFlipRecording = flipCoordCtx?.isRotated() == true || activeDualFaceFlipFaceCoords != null
                    val p0 = resolveBackdropSampleOrigin(bCoords, pCoords, flipCoordCtx)
                    if (p0 != null && p0.x.isFinite() && p0.y.isFinite()) {
                        val p1 = if (flatFlipRecording) {
                            null
                        } else {
                            runCatching {
                                bCoords.localPositionOf(pCoords, Offset(size.width, size.height))
                            }.getOrNull()
                        }
                        val spanW = if (p1 != null && p1.x.isFinite()) (p1.x - p0.x) else size.width
                        val spanH = if (p1 != null && p1.y.isFinite()) (p1.y - p0.y) else size.height
                        Rect(
                            left = p0.x,
                            top = p0.y,
                            right = p0.x + if (spanW > 1f) spanW else size.width,
                            bottom = p0.y + if (spanH > 1f) spanH else size.height,
                        )
                    } else {
                        null
                    }
                } else {
                    null
                }
                if (sampleRect != null) {
                    val invSx = (size.width / sampleRect.width.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                    val invSy = (size.height / sampleRect.height.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                    clipPath(clipOutlinePath) {
                        withTransform({
                            if (abs(invSx - 1f) > 0.001f || abs(invSy - 1f) > 0.001f) {
                                scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                            }
                            translate(left = -sampleRect.left, top = -sampleRect.top)
                        }) {
                            val directBmp = h.directImageBitmap
                            val directSz = h.directImageSize
                            if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                drawImage(
                                    image = directBmp,
                                    dstSize = directSz,
                                    filterQuality = FilterQuality.Low,
                                )
                            } else {
                                drawLayer(h.outputLayer)
                            }
                        }
                        val veil = latestVeil
                        if (veil.alpha > 0.002f) {
                            drawPath(path = clipOutlinePath, color = veil)
                        }
                        val lift = latestLift
                        if (lift.alpha > 0.002f) {
                            drawPath(path = clipOutlinePath, color = lift)
                        }
                    }
                } else {
                    drawOutline(outline = outline, color = latestFallback)
                }
            } else {
                drawOutline(outline = outline, color = latestFallback)
            }
            val brush = latestRimBrush
            if (brush != null) {
                val wPx = latestRimWidthDp.toPx().coerceAtLeast(1f)
                val stroke = outlineCache.stroke?.takeIf { abs(outlineCache.strokePx - wPx) < 0.05f }
                    ?: Stroke(width = wPx).also {
                        outlineCache.stroke = it
                        outlineCache.strokePx = wPx
                    }
                drawOutline(outline = outline, brush = brush, style = stroke)
            }
        }
}

private const val WATERFALL_GRADIENT_MAP_AGSL = """
uniform shader content;
uniform half3 cShadow;
uniform half3 cMid;
uniform half3 cHigh;
uniform half midPos;
half4 main(float2 coord) {
    half4 src = content.eval(coord);
    if (src.a <= 0.001) return src;
    half3 rgb = src.rgb / max(src.a, 0.001);
    half luma = clamp(dot(rgb, half3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
    luma = clamp((luma - 0.5) * 1.04 + 0.5, 0.0, 1.0);
    half3 mapped = (luma < midPos)
        ? mix(cShadow, cMid, luma / max(midPos, 0.01))
        : mix(cMid, cHigh, (luma - midPos) / max(1.0 - midPos, 0.01));
    return half4(mapped * src.a, src.a);
}
"""

/**
 * Hardware AGSL 3-anchor gradient map (`Duotone` / `Tritone`) on API 33+, avoiding muddy grey midtones
 * between cool shadows and warm cream-gold highlights. Returns null on API < 33 or non-gradient-map modes.
 */
@Composable
fun rememberWaterfallAgslRenderEffect(
    filter: com.squartor.reader.model.LightWaterfallFilter,
    wash: LightColorWashPalette,
    enabled: Boolean,
): RenderEffect? {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    if (filter != com.squartor.reader.model.LightWaterfallFilter.duotone &&
        filter != com.squartor.reader.model.LightWaterfallFilter.tritone
    ) {
        return null
    }
    val (cS, cM, cH, midPos) = when (filter) {
        com.squartor.reader.model.LightWaterfallFilter.duotone ->
            arrayOf(wash.duotoneShadow, wash.duotoneMid, wash.duotoneHighlight, 0.54f)
        else ->
            arrayOf(wash.tritoneShadow, wash.tritoneMid, wash.tritoneHighlight, 0.46f)
    }
    val sCol = cS as Color
    val mCol = cM as Color
    val hCol = cH as Color
    val mPos = midPos as Float
    return remember(filter, sCol, mCol, hCol, mPos) {
        runCatching {
            val shader = RuntimeShader(WATERFALL_GRADIENT_MAP_AGSL).apply {
                setFloatUniform("cShadow", sCol.red, sCol.green, sCol.blue)
                setFloatUniform("cMid", mCol.red, mCol.green, mCol.blue)
                setFloatUniform("cHigh", hCol.red, hCol.green, hCol.blue)
                setFloatUniform("midPos", mPos)
            }
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }.getOrNull()
    }
}

private const val WATERFALL_AURORA_WAVE_DISSOLVE_AGSL = """
uniform float2 iRes;
uniform float uTime;
uniform half3 cBridge;
uniform half3 cWarm;
uniform half3 cFloor;
uniform float uIsDark;
half4 main(float2 coord) {
    float u = coord.x / max(iRes.x, 1.0);
    float v = coord.y / max(iRes.y, 1.0);
    // Broad, lazy, ocean-silk rolling wave (~1.05 cycles across width, ~5.5:1 aspect — zero pointy spikes)
    float w1 = sin(u * 6.60 - uTime * 0.34);
    float w2 = sin(u * 10.40 - uTime * 0.19 + 1.8);
    float wave = 0.028 * w1 + 0.011 * w2;
    float yEnd = 0.625 + wave;
    float yStart = yEnd - 0.210;
    if (v <= yStart) return half4(0.0);
    if (v >= yEnd) return half4(cFloor, 1.0);
    float t = clamp((v - yStart) / max(yEnd - yStart, 0.001), 0.0, 1.0);
    float uPow = pow(t, 1.12);
    float q = uPow * uPow * uPow * (10.0 + uPow * (-15.0 + 6.0 * uPow));
    float a;
    if (uIsDark < 0.5) {
        // Light mode: OKLAB perceptual lightness compensation so mist glides cleanly into pure #FFFFFF
        float lBg = 0.704;
        float lT = lBg + (1.0 - lBg) * q;
        float cOut = pow(lT, 1.3636);
        a = clamp((cOut - 0.62) / 0.38, 0.0, 1.0);
    } else {
        // Dark mode: smooth C2 quintic veil carrying deep-jewel aurora sheen into pure OLED #000000
        a = q;
    }
    float sheen = 0.5 + 0.5 * sin(u * 6.28318 - uTime * 0.28 + 0.9);
    half3 veil = mix(cBridge, cWarm, half(sheen * (uIsDark < 0.5 ? 0.36 : 0.48)));
    float wm = clamp((t - (uIsDark < 0.5 ? 0.26 : 0.36)) / (uIsDark < 0.5 ? 0.58 : 0.50), 0.0, 1.0);
    float swm = wm * wm * (3.0 - 2.0 * wm);
    half3 col = mix(veil, cFloor, half(swm));
    return half4(col * half(a), half(a));
}
"""

class OrganicDissolveShaderState(
    val shader: RuntimeShader,
    val brush: androidx.compose.ui.graphics.ShaderBrush,
)

/**
 * Zero-FBO hardware AGSL 2D organic dissolve curtain (`auroraWave`) on API 33+ for both Light (#FFFFFF)
 * and Dark (#000000) modes. Drawn directly via [ShaderBrush] on Layer 2 Canvas (~0.15ms GPU, zero FBOs).
 */
@Composable
fun rememberWaterfallTransitionShader(
    transitionStyle: com.squartor.reader.model.LightWaterfallTransitionStyle,
    wash: LightColorWashPalette,
    isLight: Boolean,
    enabled: Boolean,
    darkFloorColor: Color = Color(0xFF0A0B0F),
): OrganicDissolveShaderState? {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    if (transitionStyle != com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave) return null
    val cBridge = wash.dissolveBridge
    val cFloor = if (isLight) Color.White else darkFloorColor
    val cWarm = remember(wash.auroraOrb2, isLight, darkFloorColor) {
        if (isLight) lerpColor(Color.White, wash.auroraOrb2, 0.36f)
        else lerpColor(darkFloorColor, wash.auroraOrb2, 0.72f)
    }
    val state = remember {
        runCatching {
            val rs = RuntimeShader(WATERFALL_AURORA_WAVE_DISSOLVE_AGSL)
            OrganicDissolveShaderState(rs, androidx.compose.ui.graphics.ShaderBrush(rs))
        }.getOrNull()
    }
    if (state != null) {
        state.shader.setFloatUniform("cBridge", cBridge.red, cBridge.green, cBridge.blue)
        state.shader.setFloatUniform("cWarm", cWarm.red, cWarm.green, cWarm.blue)
        state.shader.setFloatUniform("cFloor", cFloor.red, cFloor.green, cFloor.blue)
        state.shader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
    }
    return state
}
