package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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

internal val cachedGlassBackdropCtor: java.lang.reflect.Constructor<GlassBackdrop>? by lazy {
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
 * Resolution scale for the shared downsampled hardware blur pass in Liquid Glass:
 * - `0f` at 0% blur slider (bypasses pre-blur so AGSL samples crisp full-res backdrop).
 * - `liquidPreBlurScale` (`0.35f` / `0.5f`) when blur > 0%.
 */
internal fun resolvePreBlurDownsampleScale(
    blurLevel: Float,
    liquidPreBlurScale: Float = 0.5f,
): Float = if (blurLevel.coerceIn(0f, 1f) > 0.001f) {
    liquidPreBlurScale.coerceIn(0.25f, 0.5f)
} else {
    0f
}

/**
 * Any downsampling ratio `<= 0.25f` MUST pass through an intermediate 0.5x hardware bilinear
 * pre-filter stage (`1.0 -> 0.5 -> target`) instead of jumping directly from `1.0 -> <=0.25`,
 * preserving Nyquist anti-aliasing.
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
 * matches `computeOptimizedVitroBlurDp` (`5.6f * (0.72b + 0.28b^2)`), returning `0f` at 0% blur.
 */
internal fun computeSharedPreBlurFullResDp(
    blurLevel: Float,
): Float {
    val b = blurLevel.coerceIn(0f, 1f)
    if (b <= 0.001f) return 0f
    val liquidCurve = 0.72f * b + 0.28f * b * b
    return 5.6f * liquidCurve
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
 * fast-blit modal/sheet panes to sample the pre-blurred [GraphicsLayer] directly via a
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
 * Shared 1/2-resolution (or 1/4-res cascade) hardware pre-blur pipeline for Liquid Glass & fast
 * sheet frosted-blit backdrops:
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
    private var cachedBottomStaticBaseSig: Long = Long.MIN_VALUE
    private var hasBakedBottom: Boolean = false
    var bottomBakedHardwarePromoted: Boolean = false
        private set
    val tab0BottomBakeTickState: androidx.compose.runtime.MutableIntState =
        androidx.compose.runtime.mutableIntStateOf(0)
    var bakedLayerHardwarePromoted: Boolean = false
        private set
    val bakedLayerBakeTickState: androidx.compose.runtime.MutableIntState =
        androidx.compose.runtime.mutableIntStateOf(0)
    private var bakedBottomTopPx: Float = 0f
    private var bakedBottomInvSx: Float = 1f
    private var bakedBottomInvSy: Float = 1f
    private var lastBakeUptimeMs: Long = 0L
    private var lastContentSig: Long = Long.MIN_VALUE
    private var lastTopOverrideIdentity: Int = 0
    private var lastCompositedWaterfallVersion: Long = -1L
    private var lastCompositeWasTab0: Boolean = false
    private val topReuseFeatherPaint: Paint = Paint()

    var bakeVersion: Long = 0L
        private set
    var topBakeVersion: Long = 0L
        private set
    var bottomBakeVersion: Long = 0L
        private set
    val directBottomLayer: GraphicsLayer
        get() = bottomBakedLayer
    val hasTab0DirectBottomBand: Boolean
        get() = hasBaked && lastCompositeWasTab0 && hasBakedBottom
    val directBottomTopPx: Float
        get() = bakedBottomTopPx
    val directBottomInvSx: Float
        get() = bakedBottomInvSx
    val directBottomInvSy: Float
        get() = bakedBottomInvSy

    fun canDirectSampleTab0Bottom(sampleTopY: Float, sampleHeightPx: Float): Boolean =
        hasTab0DirectBottomBand &&
            sampleHeightPx > 1f &&
            sampleTopY >= bakedBottomTopPx - 0.5f &&
            bakedBottomInvSx > 0.01f &&
            bakedBottomInvSy > 0.01f

    private fun bumpAllBakeVersions() {
        bakeVersion++
        topBakeVersion++
        bottomBakeVersion++
    }
    var bakedHeroPatchSignature: Long = 0L
        private set
    var sourceCoords: LayoutCoordinates? = null
        private set
    var hasBaked: Boolean = false
        private set
    var isFullFrameBaked: Boolean = false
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
    private var needsReadyNotifyOnNextBake: Boolean = false
    private var bakedFullResBlurPx: Float = -1f
    private var bakedDownsampleScale: Float = -1f
    private var lastDualOutW: Int = -1
    private var lastDualOutH: Int = -1
    private var lastDualTopH: Int = -1
    private var lastDualBotH: Int = -1
    private var lastDualDsW: Int = -1
    private var lastDualDsTopH: Int = -1
    private var lastDualDsBotH: Int = -1
    private var lastDualGutterPx: Int = -1
    private var lastTab0OutW: Int = -1
    private var lastTab0OutH: Int = -1
    private var lastTab0WfInvSx: Float = -1f
    private var lastTab0WfInvSy: Float = -1f
    private var lastTab0BotTop: Float = -1f
    private var lastTab0BotInvSx: Float = -1f
    private var lastTab0BotInvSy: Float = -1f
    private var lastTopOutW: Int = -1
    private var lastTopOutH: Int = -1
    private var lastTopInvSx: Float = -1f
    private var lastTopInvSy: Float = -1f

    fun matchesBlurConfig(fullResBlurPx: Float, downsampleScale: Float): Boolean =
        hasBaked &&
            abs(bakedFullResBlurPx - fullResBlurPx) <= 0.15f &&
            abs(bakedDownsampleScale - downsampleScale) <= 0.01f

    fun isTab0BottomCached(bottomStripSignature: Long): Boolean =
        hasBaked &&
            hasBakedBottom &&
            lastCompositeWasTab0 &&
            cachedBottomBaseSig == bottomStripSignature

    fun matchesTab0RestBottomCache(staticBaseSignature: Long): Boolean =
        hasTab0DirectBottomBand &&
            bakedHeroPatchSignature == 0L &&
            cachedBottomStaticBaseSig == staticBaseSignature

    suspend fun promoteTab0BottomToHardwareBitmap(
        density: androidx.compose.ui.unit.Density,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        toHardware: suspend (ImageBitmap) -> ImageBitmap,
    ): Boolean {
        if (!hasTab0DirectBottomBand || bottomBakedHardwarePromoted) return false
        val dsSize = bottomBakedLayer.size
        if (dsSize.width <= 1 || dsSize.height <= 1) return false
        val expectedSig = cachedBottomSig
        val expectedVer = bottomBakeVersion
        val captured = runCatching { bottomBakedLayer.toImageBitmap() }.getOrNull() ?: return false
        val hwBmp = toHardware(captured)
        if (!hasTab0DirectBottomBand ||
            bottomBakedHardwarePromoted ||
            cachedBottomSig != expectedSig ||
            bottomBakeVersion != expectedVer ||
            bottomBakedLayer.size != dsSize
        ) {
            return false
        }
        bottomBakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bottomBakedLayer.renderEffect = null
        bottomBakedLayer.clip = true
        bottomBakedLayer.record(
            density = density,
            layoutDirection = layoutDirection,
            size = dsSize,
        ) {
            drawImage(
                image = hwBmp,
                dstSize = dsSize,
                filterQuality = FilterQuality.Low,
            )
        }
        bottomBakedHardwarePromoted = true
        bottomBakeVersion++
        return true
    }

    /**
     * Strictly idle-only HardwareBitmap promotion for [bakedLayer] (used by static subpages such as
     * `OnlineComicDetailPage`, `ReaderScreen` static pages, and `Settings`): severs Android 16 HWUI's
     * per-frame `downsampleLayer` BlurEffect cascade across every subsequent frame (`378x235 x2 -> 0`,
     * `readerPreBlur -> 0`) while leaving `outputLayer`'s draw list and Vitro panes completely untouched!
     */
    suspend fun promoteBakedLayerToHardwareBitmap(
        density: androidx.compose.ui.unit.Density,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        toHardware: suspend (ImageBitmap) -> ImageBitmap,
    ): Boolean {
        if (!hasBaked || lastCompositeWasTab0 || directImageBitmap != null || bakedLayerHardwarePromoted) {
            return false
        }
        val dsSize = bakedLayer.size
        if (dsSize.width <= 1 || dsSize.height <= 1) return false
        val expectedVer = topBakeVersion
        val captured = runCatching { bakedLayer.toImageBitmap() }.getOrNull() ?: return false
        val hwBmp = toHardware(captured)
        if (!hasBaked ||
            lastCompositeWasTab0 ||
            directImageBitmap != null ||
            bakedLayerHardwarePromoted ||
            topBakeVersion != expectedVer ||
            bakedLayer.size != dsSize
        ) {
            return false
        }
        bakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bakedLayer.renderEffect = null
        bakedLayer.clip = true
        bakedLayer.record(
            density = density,
            layoutDirection = layoutDirection,
            size = dsSize,
        ) {
            drawImage(
                image = hwBmp,
                dstSize = dsSize,
                filterQuality = FilterQuality.Low,
            )
        }
        downsampleLayer.renderEffect = null
        bakedLayerHardwarePromoted = true
        lastBakeUptimeMs = SystemClock.uptimeMillis()
        bakeVersion++
        topBakeVersion++
        return true
    }

    /**
     * Fast read-only throttle probe used by `subpageGlassSceneBackdrop` to skip redundant full-screen
     * `singlePassContentLayer` + `backingRecordLayer` records on frames where `bakeTopRegion` /
     * `bakeDualBands` / `bakeFrom` will early-return due to [minBakeIntervalMs].
     */
    fun willSkipBakeForThrottle(
        widthPx: Int,
        heightPx: Int,
        fullResBlurPx: Float,
        downsampleScale: Float,
        minBakeIntervalMs: Long,
        heroPatchSignature: Long = 0L,
        expectedRegionHeightPx: Int = -1,
        requireFullFrame: Boolean = false,
    ): Boolean {
        if (minBakeIntervalMs <= 0L || !hasBaked || lastCompositeWasTab0 || needsReadyNotifyOnNextBake) {
            return false
        }
        if (bakedFullWidthPx != widthPx || bakedHeroPatchSignature != heroPatchSignature) {
            return false
        }
        if (requireFullFrame && !isFullFrameBaked) return false
        if (expectedRegionHeightPx > 0 && bakedRegionHeightPx != expectedRegionHeightPx) return false
        if (!matchesBlurConfig(fullResBlurPx, downsampleScale)) return false
        val nowMs = SystemClock.uptimeMillis()
        return (nowMs - lastBakeUptimeMs) in 0L until minBakeIntervalMs
    }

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
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        bakedLayerHardwarePromoted = false
        lastBakeUptimeMs = 0L
        lastContentSig = Long.MIN_VALUE
        lastCompositedWaterfallVersion = -1L
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastTopOutW = -1
        hasBaked = false
        isFullFrameBaked = false
        hasBakedBottom = false
        bumpAllBakeVersions()
        directImageBitmap = null
        directImageSize = IntSize.Zero
        needsReadyNotifyOnNextBake = false
        bakedFullResBlurPx = -1f
        bakedDownsampleScale = -1f
        bakedHeroPatchSignature = 0L
        lastDualOutW = -1
        lastDualOutH = -1
        lastDualTopH = -1
        lastDualBotH = -1
        lastDualDsW = -1
        lastDualDsTopH = -1
        lastDualDsBotH = -1
        lastDualGutterPx = -1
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
        bandOverlay: (DrawScope.() -> Unit)? = null,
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
                        bandOverlay?.invoke(this)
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
                        bandOverlay?.invoke(this)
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
        if (targetBakedLayer === bakedLayer) {
            bakedLayerHardwarePromoted = false
            bakedLayerBakeTickState.intValue++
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
        heroPatchSignature: Long = 0L,
        bottomBandOverlay: (DrawScope.() -> Unit)? = null,
        topReuseSource: SharedPreBlurredVitroBackdrop? = null,
        topReuseHeightPx: Float = 0f,
        topReuseFeatherPx: Float = 0f,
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
            heroPatchSignature = heroPatchSignature,
            bandOverlay = bottomBandOverlay,
            topReuseSource = topReuseSource,
            topReuseHeightPx = topReuseHeightPx,
            topReuseFeatherPx = topReuseFeatherPx,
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
        val wasFullFrame = isFullFrameBaked
        val notifyReady = !hasBaked || !wasFullFrame || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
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
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastTopOutW = -1
        lastCompositedWaterfallVersion = -1L
        hasBaked = true
        isFullFrameBaked = true
        bakedHeroPatchSignature = 0L
        bumpAllBakeVersions()
        updateCoords(null, targetBackdrop, sourceCoords)
        if (notifyReady) {
            readyTickState.intValue++
        }
    }

    /**
     * Copies an already-composited [sourceLayer] directly into [outputLayer] with ZERO extra
     * Gaussian blur pass. Used when [sourceLayer] already merges a 1x pre-blurred outer backdrop
     * with an overlay scrim/card for popovers that apply their own progressive thick-glass blur
     * (`computePopoverThickGlassExtraBlurDp`) when expanded, preserving 1:1 sharpness & luminance
     * parity at resting anchor handoff (zero double-blur snap).
     */
    fun copyDirectFromLayer(
        drawScope: DrawScope,
        sourceLayer: GraphicsLayer,
        sourceCoords: LayoutCoordinates? = null,
        minBakeIntervalMs: Long = 0L,
        contentSignature: Long = Long.MIN_VALUE,
    ) {
        val targetBackdrop = backdrop ?: return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4) return

        copyDirectFromScaledLayer(
            drawScope = drawScope,
            sourceLayer = sourceLayer,
            sourceScaleX = 1f,
            sourceScaleY = 1f,
            sourceCoords = sourceCoords,
            minBakeIntervalMs = minBakeIntervalMs,
            contentSignature = contentSignature,
        )
    }

    /**
     * Copies a pre-composited [sourceLayer] recorded at ([sourceScaleX], [sourceScaleY]) directly
     * into full-size [outputLayer] with ZERO extra Gaussian blur pass, cutting composite FBO
     * allocation & rasterization fillrate by `1 / (scaleX * scaleY)` (e.g. 4x at 0.5x scale)
     * while preserving 1:1 sharpness & luminance parity behind thick-glass popovers.
     */
    fun copyDirectFromScaledLayer(
        drawScope: DrawScope,
        sourceLayer: GraphicsLayer,
        sourceScaleX: Float,
        sourceScaleY: Float,
        sourceCoords: LayoutCoordinates? = null,
        minBakeIntervalMs: Long = 0L,
        contentSignature: Long = Long.MIN_VALUE,
    ) {
        val targetBackdrop = backdrop ?: return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || sourceScaleX <= 0.01f || sourceScaleY <= 0.01f) return

        val nowMs = if (minBakeIntervalMs > 0L) SystemClock.uptimeMillis() else 0L
        if (minBakeIntervalMs > 0L &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == hPx &&
            bakedFullResBlurPx == 0f &&
            abs(bakedDownsampleScale - sourceScaleX) <= 0.01f &&
            contentSignature == lastContentSig &&
            (nowMs - lastBakeUptimeMs) in 0L until minBakeIntervalMs
        ) {
            updateCoords(null, targetBackdrop, sourceCoords)
            return
        }

        val invSx = 1f / sourceScaleX
        val invSy = 1f / sourceScaleY
        outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
        with(drawScope) {
            outputLayer.record(size = IntSize(wPx, hPx)) {
                if (abs(invSx - 1f) <= 0.002f && abs(invSy - 1f) <= 0.002f) {
                    drawLayer(sourceLayer)
                } else {
                    withTransform({
                        scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                    }) {
                        drawLayer(sourceLayer)
                    }
                }
            }
        }
        val wasFullFrame = isFullFrameBaked
        val notifyReady = !hasBaked || !wasFullFrame || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
        bakedFullWidthPx = wPx
        bakedRegionHeightPx = hPx
        bakedInvSx = invSx
        bakedInvSy = invSy
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = 0f
        bakedDownsampleScale = sourceScaleX
        lastBakeUptimeMs = if (minBakeIntervalMs > 0L) nowMs else SystemClock.uptimeMillis()
        lastContentSig = contentSignature
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastTopOutW = -1
        lastCompositedWaterfallVersion = -1L
        hasBaked = true
        isFullFrameBaked = true
        bakedHeroPatchSignature = 0L
        bumpAllBakeVersions()
        updateCoords(null, targetBackdrop, sourceCoords)
        if (notifyReady) {
            readyTickState.intValue++
        }
    }

    /**
     * Self-contained offscreen bake directly from an in-memory [ImageBitmap] (e.g. a cached
     * in-memory pre-blurred or radial gradient bitmap). Never references a transient `GlassBackdrop`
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
        // switches. `bitmap` (e.g. a cached pre-blurred or radial gradient bitmap) is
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
        val wasFullFrame = isFullFrameBaked
        val notifyReady = !hasBaked || !wasFullFrame || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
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
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        bakedLayerHardwarePromoted = false
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastTopOutW = -1
        lastCompositedWaterfallVersion = -1L
        hasBaked = true
        isFullFrameBaked = true
        bakedHeroPatchSignature = 0L
        bumpAllBakeVersions()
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
        heroPatchSignature: Long = 0L,
        bandOverlay: (DrawScope.() -> Unit)? = null,
        topReuseSource: SharedPreBlurredVitroBackdrop? = null,
        topReuseHeightPx: Float = 0f,
        topReuseFeatherPx: Float = 0f,
    ) {
        val targetBackdrop = backdrop ?: return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return
        val clampedFrac = heightFraction.coerceIn(0.20f, 1f)
        val regionHPx = (hPx * clampedFrac).roundToInt().coerceIn(4, hPx)
        val activeTopReuse = topReuseSource?.takeIf {
            it.hasBaked && it.bakedFullWidthPx == wPx && topReuseHeightPx > 1f
        }
        val topReuseVersionMatches = if (activeTopReuse != null) {
            lastCompositedWaterfallVersion == activeTopReuse.bakeVersion
        } else {
            lastCompositedWaterfallVersion == -1L
        }

        val nowMs = if (minBakeIntervalMs > 0L) SystemClock.uptimeMillis() else 0L
        if (minBakeIntervalMs > 0L &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            topReuseVersionMatches &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == regionHPx &&
            bakedHeroPatchSignature == heroPatchSignature &&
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
            bandOverlay = bandOverlay,
        )

        val invSx = wPx.toFloat() / dsW.toFloat()
        val invSy = regionHPx.toFloat() / dsH.toFloat()
        lastDualOutW = -1
        val topOutputLayoutMatches = activeTopReuse == null &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            lastTopOutW == wPx &&
            lastTopOutH == hPx &&
            kotlin.math.abs(lastTopInvSx - invSx) < 0.0005f &&
            kotlin.math.abs(lastTopInvSy - invSy) < 0.0005f
        if (!topOutputLayoutMatches) {
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            with(drawScope) {
                outputLayer.record(size = IntSize(wPx, hPx)) {
                    withTransform({
                        scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                    }) {
                        drawLayer(bakedLayer)
                    }
                    if (activeTopReuse != null) {
                        val wfInvSx = activeTopReuse.bakedInvSx
                        val wfInvSy = activeTopReuse.bakedInvSy
                        val wfBaked = activeTopReuse.bakedLayer
                        val solidBottom = topReuseHeightPx.coerceIn(1f, hPx.toFloat())
                        val featherH = topReuseFeatherPx.coerceIn(0f, (hPx.toFloat() - solidBottom).coerceAtLeast(0f))
                        clipRect(left = 0f, top = 0f, right = wPx.toFloat(), bottom = solidBottom) {
                            withTransform({
                                scale(scaleX = wfInvSx, scaleY = wfInvSy, pivot = Offset.Zero)
                            }) {
                                drawLayer(wfBaked)
                            }
                        }
                        if (featherH > 1f) {
                            val featherRect = Rect(0f, solidBottom, wPx.toFloat(), solidBottom + featherH)
                            drawContext.canvas.saveLayer(featherRect, topReuseFeatherPaint)
                            clipRect(left = 0f, top = solidBottom, right = wPx.toFloat(), bottom = solidBottom + featherH) {
                                withTransform({
                                    scale(scaleX = wfInvSx, scaleY = wfInvSy, pivot = Offset.Zero)
                                }) {
                                    drawLayer(wfBaked)
                                }
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Black,
                                        1f to Color.Transparent,
                                        startY = solidBottom,
                                        endY = solidBottom + featherH,
                                    ),
                                    topLeft = Offset(0f, solidBottom),
                                    size = Size(wPx.toFloat(), featherH),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                            drawContext.canvas.restore()
                        }
                    }
                }
            }
            if (activeTopReuse == null) {
                lastTopOutW = wPx
                lastTopOutH = hPx
                lastTopInvSx = invSx
                lastTopInvSy = invSy
            } else {
                lastTopOutW = -1
            }
        }
        val fullFrameNow = regionHPx >= hPx
        val wasFullFrame = isFullFrameBaked
        val notifyReady = !hasBaked ||
            (fullFrameNow && !wasFullFrame) ||
            (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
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
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastCompositedWaterfallVersion = activeTopReuse?.bakeVersion ?: -1L
        hasBaked = true
        isFullFrameBaked = fullFrameNow
        bakedHeroPatchSignature = heroPatchSignature
        bumpAllBakeVersions()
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
        staticBottomBaseSignature: Long = Long.MIN_VALUE,
        forceRefreshBottom: Boolean = false,
        sourceCoords: LayoutCoordinates? = null,
        heroPatchSignature: Long = 0L,
        bottomBandOverlay: (DrawScope.() -> Unit)? = null,
    ) {
        val targetBackdrop = backdrop ?: return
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
                heroPatchSignature = heroPatchSignature,
                bottomBandOverlay = bottomBandOverlay,
            )
            return
        }

        val bandH = bottomBandPx.roundToInt().coerceIn(8, hPx)
        val bottomTop = (hPx - bandH).coerceAtLeast(0).toFloat()
        val fullBottomSig = ((bottomStripSignature * 31L + wPx) * 31L + hPx) * 31L + bandH
        val needRebakeBottom = forceRefreshBottom ||
            !hasBakedBottom ||
            cachedBottomSig != fullBottomSig ||
            bakedHeroPatchSignature != heroPatchSignature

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
                bandOverlay = bottomBandOverlay,
            )
            bakedBottomTopPx = bottomTop
            bakedBottomInvSx = wPx.toFloat() / dsW.toFloat()
            bakedBottomInvSy = bandH.toFloat() / dsH.toFloat()
            cachedBottomSig = fullBottomSig
            cachedBottomBaseSig = bottomStripSignature
            cachedBottomStaticBaseSig = staticBottomBaseSignature
            hasBakedBottom = true
            bottomBakedHardwarePromoted = false
            tab0BottomBakeTickState.intValue++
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

        val prevWasTab0 = lastCompositeWasTab0
        val wfInvSx = waterfallSource.bakedInvSx
        val wfInvSy = waterfallSource.bakedInvSy
        val wfBaked = waterfallSource.bakedLayer
        val botTop = bakedBottomTopPx
        val botInvSx = bakedBottomInvSx
        val botInvSy = bakedBottomInvSy
        val tab0OutputLayoutMatches = hasBaked &&
            prevWasTab0 &&
            lastTab0OutW == wPx &&
            lastTab0OutH == hPx &&
            kotlin.math.abs(lastTab0WfInvSx - wfInvSx) < 0.0005f &&
            kotlin.math.abs(lastTab0WfInvSy - wfInvSy) < 0.0005f &&
            kotlin.math.abs(lastTab0BotTop - botTop) < 0.5f &&
            kotlin.math.abs(lastTab0BotInvSx - botInvSx) < 0.0005f &&
            kotlin.math.abs(lastTab0BotInvSy - botInvSy) < 0.0005f
        if (!tab0OutputLayoutMatches) {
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
            lastTab0OutW = wPx
            lastTab0OutH = hPx
            lastTab0WfInvSx = wfInvSx
            lastTab0WfInvSy = wfInvSy
            lastTab0BotTop = botTop
            lastTab0BotInvSx = botInvSx
            lastTab0BotInvSy = botInvSy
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
        lastTopOutW = -1
        lastCompositedWaterfallVersion = waterfallSource.bakeVersion
        hasBaked = true
        isFullFrameBaked = false
        bakedHeroPatchSignature = heroPatchSignature
        bakeVersion++
        topBakeVersion++
        if (needRebakeBottom || !prevWasTab0) {
            bottomBakeVersion++
        }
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
        topBandSourceLayerOverride: GraphicsLayer? = null,
        heroPatchSignature: Long = 0L,
        bottomBandOverlay: (DrawScope.() -> Unit)? = null,
    ) {
        val targetBackdrop = backdrop ?: return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4 || downsampleScale <= 0.01f) return

        val topH = topBandPx.roundToInt().coerceIn(8, hPx)
        val botH = bottomBandPx.roundToInt().coerceIn(8, hPx)
        val topOverrideId = if (topBandSourceLayerOverride != null) System.identityHashCode(topBandSourceLayerOverride) else 0
        val nowMs = if (minBakeIntervalMs > 0L) SystemClock.uptimeMillis() else 0L
        if (!skipBlurForFastSlide &&
            !needsReadyNotifyOnNextBake &&
            minBakeIntervalMs > 0L &&
            hasBaked &&
            !lastCompositeWasTab0 &&
            lastTopOverrideIdentity == topOverrideId &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == (topH + botH) &&
            bakedHeroPatchSignature == heroPatchSignature &&
            matchesBlurConfig(fullResBlurPx, downsampleScale) &&
            (nowMs - lastBakeUptimeMs) in 0L until minBakeIntervalMs
        ) {
            updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
            return
        }

        val srcLayer = resolveSourceLayer(sourceBackdrop) ?: return
        val topSrcLayer = topBandSourceLayerOverride ?: srcLayer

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
            lastCompositeWasTab0 = false
            lastTab0OutW = -1
            lastTopOutW = -1
            hasBaked = true
            isFullFrameBaked = false
            bumpAllBakeVersions()
            updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
            return
        }

        if (topH + botH >= (hPx * 0.88f).roundToInt()) {
            bakeFrom(
                drawScope = drawScope,
                sourceBackdrop = sourceBackdrop,
                fullResBlurPx = fullResBlurPx,
                downsampleScale = downsampleScale,
                sourceCoords = sourceCoords,
                heroPatchSignature = heroPatchSignature,
                bottomBandOverlay = bottomBandOverlay,
            )
            return
        }
        val dsW = (wPx * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsTopH = (topH * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsBotH = (botH * downsampleScale).roundToInt().coerceAtLeast(2)
        val dsBlurPx = computePreBlurDownsampledRadiusPx(fullResBlurPx, downsampleScale)
        val blurEffect = resolveBlurEffect(dsBlurPx) ?: return
        val bottomTop = (hPx - botH).coerceAtLeast(0).toFloat()

        if (requiresTwoStageCascadePyramid(downsampleScale)) {
            // 0.25x downsample uses a 2x anti-aliased cascade per band
            recordBlurredBand(
                drawScope = drawScope,
                srcLayer = topSrcLayer,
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
                bandOverlay = bottomBandOverlay,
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
                        drawLayer(topSrcLayer)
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
                        bottomBandOverlay?.invoke(this)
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
            bakedLayerHardwarePromoted = false
            bakedLayerBakeTickState.intValue++

            val invSx = wPx.toFloat() / dsW.toFloat()
            val invSyTop = topH.toFloat() / dsTopH.toFloat()
            val invSyBot = botH.toFloat() / dsBotH.toFloat()
            val dualOutputLayoutMatches = hasBaked &&
                !lastCompositeWasTab0 &&
                lastDualOutW == wPx &&
                lastDualOutH == hPx &&
                lastDualTopH == topH &&
                lastDualBotH == botH &&
                lastDualDsW == dsW &&
                lastDualDsTopH == dsTopH &&
                lastDualDsBotH == dsBotH &&
                lastDualGutterPx == gutterPx
            if (!dualOutputLayoutMatches) {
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
                lastDualOutW = wPx
                lastDualOutH = hPx
                lastDualTopH = topH
                lastDualBotH = botH
                lastDualDsW = dsW
                lastDualDsTopH = dsTopH
                lastDualDsBotH = dsBotH
                lastDualGutterPx = gutterPx
            }
            bakedInvSx = invSx
            bakedInvSy = invSyTop
            bakedBottomInvSx = invSx
            bakedBottomInvSy = invSyBot
        }

        bakedFullWidthPx = wPx
        bakedRegionHeightPx = topH + botH
        bakedBottomTopPx = bottomTop
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        hasBakedBottom = false
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = fullResBlurPx
        bakedDownsampleScale = downsampleScale
        lastBakeUptimeMs = SystemClock.uptimeMillis()
        lastTopOverrideIdentity = topOverrideId
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastTopOutW = -1
        hasBaked = true
        isFullFrameBaked = false
        bakedHeroPatchSignature = heroPatchSignature
        bumpAllBakeVersions()
        updateCoords(sourceBackdrop, targetBackdrop, sourceCoords)
        if (needsReadyNotifyOnNextBake) {
            needsReadyNotifyOnNextBake = false
            readyTickState.intValue++
        }
    }

    /**
     * Bakes ONLY the top chrome band `[0, topBandPx]` from a caller-owned [GraphicsLayer] (e.g.
     * `flipCache.back.layer` during T1 vertical Sheet Deck flight) using the exact same blur sigma
     * and downsample scale as [bakeDualBands], guaranteeing 0.00 RGB Liquid Glass handoff parity
     * with live `SharedTopChromeBar` at rest while staying outside `rootBackdrop` (0 RenderNode cycle).
     */
    fun bakeTopBandFromLayer(
        drawScope: DrawScope,
        sourceLayer: GraphicsLayer,
        fullResBlurPx: Float,
        downsampleScale: Float,
        topBandPx: Float,
        sourceCoords: LayoutCoordinates? = null,
        contentSignature: Long = Long.MIN_VALUE,
        bandOverlay: (DrawScope.() -> Unit)? = null,
    ) {
        val targetBackdrop = backdrop ?: return
        val wPx = drawScope.size.width.roundToInt()
        val hPx = drawScope.size.height.roundToInt()
        if (wPx <= 4 || hPx <= 4) return
        val topH = topBandPx.roundToInt().coerceIn(8, hPx)
        val layerId = System.identityHashCode(sourceLayer)
        val effScale = downsampleScale.coerceIn(0.15f, 1f)
        val effBlurPx = fullResBlurPx.coerceAtLeast(0f)
        if (hasBaked &&
            !lastCompositeWasTab0 &&
            lastTopOverrideIdentity == layerId &&
            bakedFullWidthPx == wPx &&
            bakedRegionHeightPx == topH &&
            matchesBlurConfig(effBlurPx, effScale) &&
            contentSignature != Long.MIN_VALUE &&
            contentSignature == lastContentSig
        ) {
            updateCoords(null, targetBackdrop, sourceCoords)
            return
        }
        if (effBlurPx <= 0.01f) {
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            with(drawScope) {
                outputLayer.record(size = IntSize(wPx, hPx)) {
                    withTransform({
                        clipRect(left = 0f, top = 0f, right = wPx.toFloat(), bottom = topH.toFloat())
                    }) {
                        drawLayer(sourceLayer)
                        bandOverlay?.invoke(this)
                    }
                }
            }
            bakedInvSx = 1f
            bakedInvSy = 1f
        } else {
            val dsW = (wPx * effScale).roundToInt().coerceAtLeast(2)
            val dsTopH = (topH * effScale).roundToInt().coerceAtLeast(2)
            val dsBlurPx = computePreBlurDownsampledRadiusPx(effBlurPx, effScale)
            val blurEffect = resolveBlurEffect(dsBlurPx) ?: return

            recordBlurredBand(
                drawScope = drawScope,
                srcLayer = sourceLayer,
                srcW = wPx,
                srcH = topH,
                srcOffsetY = 0f,
                dsW = dsW,
                dsH = dsTopH,
                downsampleScale = effScale,
                blurEffect = blurEffect,
                midHalfResLayer = halfResLayer,
                targetDownsampleLayer = downsampleLayer,
                targetBakedLayer = bakedLayer,
                bandOverlay = bandOverlay,
            )

            val invSx = wPx.toFloat() / dsW.toFloat()
            val invSyTop = topH.toFloat() / dsTopH.toFloat()
            outputLayer.compositingStrategy = LayerCompositingStrategy.Auto
            with(drawScope) {
                outputLayer.record(size = IntSize(wPx, hPx)) {
                    withTransform({
                        clipRect(left = 0f, top = 0f, right = wPx.toFloat(), bottom = topH.toFloat())
                        scale(scaleX = invSx, scaleY = invSyTop, pivot = Offset.Zero)
                    }) {
                        drawLayer(bakedLayer)
                    }
                }
            }
            bakedInvSx = invSx
            bakedInvSy = invSyTop
        }
        val notifyReady = !hasBaked || (contentSignature != Long.MIN_VALUE && contentSignature != lastContentSig)
        bakedFullWidthPx = wPx
        bakedRegionHeightPx = topH
        directImageBitmap = null
        directImageSize = IntSize.Zero
        bakedFullResBlurPx = effBlurPx
        bakedDownsampleScale = effScale
        lastBakeUptimeMs = SystemClock.uptimeMillis()
        lastContentSig = contentSignature
        lastTopOverrideIdentity = layerId
        cachedBottomSig = Long.MIN_VALUE
        cachedBottomBaseSig = Long.MIN_VALUE
        cachedBottomStaticBaseSig = Long.MIN_VALUE
        bottomBakedHardwarePromoted = false
        hasBakedBottom = false
        lastCompositeWasTab0 = false
        lastTab0OutW = -1
        lastTopOutW = -1
        lastCompositedWaterfallVersion = -1L
        hasBaked = true
        isFullFrameBaked = false
        bumpAllBakeVersions()
        updateCoords(null, targetBackdrop, sourceCoords)
        if (notifyReady) {
            readyTickState.intValue++
        }
    }

    fun requestGlassPaneRefresh() {
        needsReadyNotifyOnNextBake = true
        lastBakeUptimeMs = 0L
    }
}

/**
 * Decides whether the root shared pre-blur pass should execute on the current frame.
 *
 * Even when a hero/modal backdrop freeze is active (`heroFreezeCapturing == true`), if a
 * middle-of-screen overlay (such as the Bookshelf Series modal or a popover) opens while
 * `rootPreBlur` only holds dual-band (`top + bottom`) strips (`!isFullFrameBaked`), we MUST
 * upgrade to one full-frame `bakeFrom` pass immediately so Liquid Glass controls in the middle
 * band never refract unbaked `(0, 0, 0, 0)` black void.
 */
internal fun shouldRunRootSharedPreBlurBake(
    useSharedPreBlur: Boolean,
    needRootBackdrop: Boolean,
    heroFreezeCapturing: Boolean,
    hasBaked: Boolean,
    isFullFrameBaked: Boolean,
    matchesBlurConfig: Boolean,
    heroPatchDirty: Boolean,
    anyMiddleOverlayOpen: Boolean,
): Boolean {
    if (!useSharedPreBlur || !needRootBackdrop) return false
    val needsFullFrameUpgrade = anyMiddleOverlayOpen && (!isFullFrameBaked || !matchesBlurConfig)
    return !(heroFreezeCapturing && hasBaked) || heroPatchDirty || needsFullFrameUpgrade
}
