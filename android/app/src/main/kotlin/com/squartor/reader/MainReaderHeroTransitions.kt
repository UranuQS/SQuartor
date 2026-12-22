package com.squartor.reader

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.AudiobookMorphOriginStyle
import com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Unified full-app Hero freeze + 1/4-res 3-level lazy-baked blur pyramid (outer container) and
 * SeriesModal / ThemeReveal offscreen freeze cache (inner container).
 * Preserves exact GraphicsLayer recording boundaries: `innerFrozenContent` sits inside the inner
 * freeze Box (rootBackdrop + 4-Tab stage), while `chromeAndSubpagesContent` (`MainSubpagesAndDockLayer`)
 * sits inside the outer Hero blur pyramid so Top Chrome, Dock, and SeriesModal blur cohesively together!
 */
@Composable
internal fun MainHeroUnifiedBlurFreezeContainer(
    heroState: MainReaderHeroState,
    chromeState: MainChromeAndDockState,
    palette: AppPalette,
    isLight: Boolean,
    rootDensity: Density,
    displayTabBooks: List<BookEntry>,
    readerFullyOpaque: Boolean,
    readerFullyOpaqueState: State<Boolean>? = null,
    isThemeRevealing: Boolean,
    settledDisplayTabState: MutableIntState,
    isTabPagerTransitioningState: State<Boolean>,
    innerFrozenContent: @Composable BoxScope.() -> Unit,
    chromeAndSubpagesContent: @Composable BoxScope.() -> Unit,
) {
    val themeRevealCacheLayer = rememberGraphicsLayer()
    val themeRevealCacheState = remember {
        object {
            var recorded = false
            var recordedLight: Boolean? = null
            var recordedSize = IntSize.Zero
        }
    }
    val heroUnifiedSharpLayer = rememberGraphicsLayer()
    val heroUnifiedSharpQuarterLayer = rememberGraphicsLayer()
    val heroBlurScratchL1 = rememberGraphicsLayer()
    val heroBlurScratchL2 = rememberGraphicsLayer()
    val heroBlurScratchL3 = rememberGraphicsLayer()
    val heroUnifiedBlurL1Layer = rememberGraphicsLayer()
    val heroUnifiedBlurL2Layer = rememberGraphicsLayer()
    val heroUnifiedBlurL3Layer = rememberGraphicsLayer()
    val heroUnifiedFreezeState = remember {
        object {
            var recorded = false
            var bakedQuarter = false
            var bakedL1 = false
            var bakedL2 = false
            var bakedL3 = false
            var bookId: String? = null
            var recordedWithRetiring: Boolean = false
            var seriesOpen: Boolean = false
            var isLight: Boolean = false
            var washSeedValue: ULong = 0UL
            var tab: Int = 0
            var size: IntSize = IntSize.Zero
            var dsWidth: Int = 1
            var dsHeight: Int = 1
            var bakeGen: Int = 0
            var l1Bitmap: ImageBitmap? = null
            var l2Bitmap: ImageBitmap? = null
            var l3Bitmap: ImageBitmap? = null
            val recordedGenState = mutableIntStateOf(0)

            fun clearBitmaps() {
                l1Bitmap = null
                l2Bitmap = null
                l3Bitmap = null
            }
        }
    }
    val heroLayoutDirection = LocalLayoutDirection.current
    val heroBlurPyramidEffects = remember(rootDensity) {
        val radiiDp = floatArrayOf(3.5f, 10f, HeroMotionSpec.BACKDROP_MAX_BLUR_DP)
        Array<androidx.compose.ui.graphics.RenderEffect>(3) { i ->
            val dsRadiusPx = (with(rootDensity) { radiiDp[i].dp.toPx() } / 2f).coerceAtLeast(0.5f)
            android.graphics.RenderEffect.createBlurEffect(
                dsRadiusPx,
                dsRadiusPx,
                android.graphics.Shader.TileMode.CLAMP,
            ).asComposeRenderEffect()
        }
    }
    val foregroundOpaqueForIdleBakeState = remember(heroState, chromeState, readerFullyOpaqueState) {
        derivedStateOf {
            val readerOpaque = readerFullyOpaqueState?.value ?: false
            val hasOpenDetail = chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
            val detailOpaque = hasOpenDetail &&
                chromeState.homeSearchFlipHost.detailHeroBackdropDepthState.floatValue >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            val heroBookOpaque = heroState.activeReaderBookIdState.value != null &&
                heroState.retainedReaderBookIdState.value != null &&
                heroState.launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true &&
                heroState.heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                heroState.heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            readerOpaque || detailOpaque || heroBookOpaque
        }
    }
    // Strictly idle-only GPU pyramid pre-bake AFTER foreground Detail/Reader is 100% opaque & settled:
    // Keeps every pyramid level purely GPU-resident in `Offscreen` `GraphicsLayer`s (ZERO `toImageBitmap()`
    // synchronous GPU->CPU readbacks, ZERO sRGB/premultiplied-alpha darkening mismatch on Android 16 HWUI,
    // and ZERO post-reading dark->bright waterfall snap when returning to Home!).
    LaunchedEffect(
        heroUnifiedFreezeState,
        heroBlurPyramidEffects,
        isThemeRevealing,
        rootDensity,
        heroLayoutDirection,
    ) {
        if (isThemeRevealing) return@LaunchedEffect
        val effects = heroBlurPyramidEffects
        snapshotFlow {
            foregroundOpaqueForIdleBakeState.value to heroUnifiedFreezeState.recordedGenState.intValue
        }.collectLatest { (opaque, _) ->
            if (!opaque || !heroUnifiedFreezeState.recorded) {
                return@collectLatest
            }
            val targetGen = heroUnifiedFreezeState.bakeGen
            if (heroUnifiedFreezeState.bakedQuarter &&
                heroUnifiedFreezeState.bakedL3 &&
                heroUnifiedFreezeState.bakedL2 &&
                heroUnifiedFreezeState.bakedL1
            ) {
                return@collectLatest
            }
            delay(360L)
            if (!foregroundOpaqueForIdleBakeState.value ||
                !heroUnifiedFreezeState.recorded ||
                heroUnifiedFreezeState.bakeGen != targetGen
            ) {
                return@collectLatest
            }
            val fullW = heroUnifiedFreezeState.size.width.coerceAtLeast(1)
            val fullH = heroUnifiedFreezeState.size.height.coerceAtLeast(1)
            val dsSize = IntSize(heroUnifiedFreezeState.dsWidth, heroUnifiedFreezeState.dsHeight)
            if (!heroUnifiedFreezeState.bakedQuarter) {
                val sx = dsSize.width.toFloat() / fullW.toFloat()
                val sy = dsSize.height.toFloat() / fullH.toFloat()
                heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                heroUnifiedSharpQuarterLayer.clip = true
                heroUnifiedSharpQuarterLayer.renderEffect = null
                heroUnifiedSharpQuarterLayer.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = dsSize) {
                    drawRect(color = palette.background)
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        drawLayer(heroUnifiedSharpLayer)
                    }
                }
                heroUnifiedFreezeState.bakedQuarter = true
                androidx.compose.runtime.withFrameNanos { }
            }
            fun prebakeGpuLevel(
                scratch: GraphicsLayer,
                layer: GraphicsLayer,
                effect: androidx.compose.ui.graphics.RenderEffect,
            ) {
                // Keep `scratch.renderEffect` intact after recording: GraphicsLayer.record() captures a
                // deferred DisplayList referencing `scratch`, so clearing it synchronously on the UI thread
                // stripped the Gaussian blur before RenderThread ever rasterized `layer`!
                scratch.compositingStrategy = LayerCompositingStrategy.Auto
                scratch.clip = true
                scratch.renderEffect = effect
                scratch.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = dsSize) {
                    drawLayer(heroUnifiedSharpQuarterLayer)
                }
                layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                layer.clip = true
                layer.renderEffect = null
                layer.alpha = 1f
                layer.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = dsSize) {
                    drawLayer(scratch)
                }
            }
            if (!heroUnifiedFreezeState.bakedL3 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL3, heroUnifiedBlurL3Layer, effects[2])
                heroUnifiedFreezeState.bakedL3 = true
                androidx.compose.runtime.withFrameNanos { }
            }
            if (!heroUnifiedFreezeState.bakedL2 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL2, heroUnifiedBlurL2Layer, effects[1])
                heroUnifiedFreezeState.bakedL2 = true
                androidx.compose.runtime.withFrameNanos { }
            }
            if (!heroUnifiedFreezeState.bakedL1 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL1, heroUnifiedBlurL1Layer, effects[0])
                heroUnifiedFreezeState.bakedL1 = true
            }
        }
    }
    val heroBgFreezeLayer = rememberGraphicsLayer()
    val heroBgFreezeState = remember {
        object {
            var recorded = false
            var bookId: String? = null
            var seriesOpen: Boolean = false
            var booksIdentity: Int = 0
            var isLight: Boolean = false
            var tab: Int = 0
            var size: IntSize = IntSize.Zero
        }
    }
    val hostView = LocalView.current
    val screenCornerRadiusPx = remember(hostView, rootDensity) {
        val fallbackPx = with(rootDensity) { 36.dp.toPx() }
        val topLeft = hostView.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius
        if (topLeft != null && topLeft > 8) topLeft.toFloat() else fallbackPx
    }
    val sinkClipCache = remember {
        object {
            val path = androidx.compose.ui.graphics.Path()
            var w = -1f
            var h = -1f
            var r = -1f
            fun obtain(width: Float, height: Float, radius: Float): androidx.compose.ui.graphics.Path {
                if (w != width || h != height || kotlin.math.abs(r - radius) > 0.5f) {
                    path.rewind()
                    path.addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = 0f,
                            top = 0f,
                            right = width,
                            bottom = height,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                        ),
                    )
                    w = width
                    h = height
                    r = radius
                }
                return path
            }
        }
    }

    // 统一全应用冻结 + 1/4 分辨率 3 级预烘焙微金字塔（0 逐帧高斯重算，仅 GPU 纹理 alpha 叠画）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val currentBookId = heroState.retainedReaderBookIdState.value
                val isClosingNow = heroState.activeReaderBookIdState.value == null
                val retiringList = heroState.retiringHeroFlights
                val curTab = settledDisplayTabState.intValue
                val isTabSlidingNow = isTabPagerTransitioningState.value
                var retiringMaxDepth = 0f
                var hasRetiringOnCurTab = false
                for (i in retiringList.indices) {
                    val f = retiringList[i]
                    if (f.originTabIndex == curTab) {
                        hasRetiringOnCurTab = true
                        val d = f.backdropDepth.value.coerceIn(0f, 1f)
                        if (d > retiringMaxDepth) retiringMaxDepth = d
                    }
                }
                val hasActiveRetiringDepth = !isTabSlidingNow && hasRetiringOnCurTab
                val hasOpenDetail = chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                    chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
                val primaryDetailDepth = if (hasOpenDetail) {
                    chromeState.homeSearchFlipHost.detailHeroBackdropDepthState.floatValue.coerceIn(0f, 1f)
                } else {
                    0f
                }
                var retiringDetailMaxDepth = 0f
                val retiringDetailList = chromeState.homeSearchFlipHost.retiringDetailFlights
                for (i in retiringDetailList.indices) {
                    val d = retiringDetailList[i].progress.value.coerceIn(0f, 1f)
                    if (d > retiringDetailMaxDepth) retiringDetailMaxDepth = d
                }
                val detailBackdropDepth = maxOf(primaryDetailDepth, retiringDetailMaxDepth)
                val hasActiveDetailDepth = detailBackdropDepth > 0.002f
                val annotZoomDepth = chromeState.sharedTopChromeHost.tab2AnnotationsZoomDepthState.floatValue.coerceIn(0f, 1f)
                val hasActiveAnnotZoomDepth = chromeState.sharedTopChromeHost.tab2AnnotationsZoomModalActive ||
                    annotZoomDepth > 0.002f
                val seriesZoomDepth = chromeState.sharedTopChromeHost.tab1SeriesModalDepthState.floatValue.coerceIn(0f, 1f)
                val hasActiveSeriesZoomDepth = chromeState.shelfSeriesSheetOpenState.value ||
                    chromeState.shelfSeriesSheetRenderedState.value ||
                    seriesZoomDepth > 0.002f
                val isDetailObscuredNow = hasOpenDetail &&
                    primaryDetailDepth >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    !isThemeRevealing
                val isHeroObscuredNow = heroState.activeReaderBookIdState.value != null &&
                    currentBookId != null &&
                    !isThemeRevealing &&
                    heroState.launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true &&
                    heroState.heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    heroState.heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                val isReaderOpaqueNow = readerFullyOpaqueState?.value ?: readerFullyOpaque
                if (isReaderOpaqueNow || isHeroObscuredNow || isDetailObscuredNow) {
                    // Retain the already-baked sharp + 1/4-res 3-level blur pyramid while Reader or
                    // Online Comic Detail is opaque so Frame 0 of Close reuses warm GPU textures with
                    // 0ms live re-record & 0ms Gaussian blur bake!
                    return@drawWithContent
                }
                // Floating Series Modal & Annotations Zoom Modals use clean dimming scrim over
                // razor-sharp unblurred underlying walls (never muddy Gaussian blur behind floating
                // Liquid Glass orbs!), so ONLY Reader Hero / Retiring Flights / Online Detail drive
                // the 3-level 22dp background blur pyramid.
                val hasActiveBlurPyramidZoom = currentBookId != null || hasActiveRetiringDepth || hasActiveDetailDepth
                if (hasActiveBlurPyramidZoom && !isThemeRevealing && !isTabSlidingNow) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val seriesOpenNow = chromeState.shelfSeriesSheetOpenState.value
                    val isDoubleBackSeriesCollapsing = currentBookId != null &&
                        isClosingNow &&
                        heroState.launchedFromSeriesSheetState.value &&
                        !seriesOpenNow
                    val primaryDepth = if (currentBookId != null) {
                        ((heroState.heroExpandX.value + heroState.heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val tAvg = maxOf(primaryDepth, retiringMaxDepth, detailBackdropDepth).coerceIn(0f, 1f)
                    // Fast double-back Series collapse: bypass per-frame full-screen sharp re-record +
                    // dual Gaussian blur re-bakes so the collapsing Series Modal & accelerating Hero run at 144fps!
                    val bypassFreeze = isDoubleBackSeriesCollapsing
                    if (wPx > 0 && hPx > 0 && !bypassFreeze) {
                        val sizeInt = IntSize(wPx, hPx)
                        val dsW = (wPx / 2).coerceAtLeast(1)
                        val dsH = (hPx / 2).coerceAtLeast(1)
                        val curWashSeedValue = palette.primary.value
                        // Preserve Online Detail's already-warm backdrop freeze while Reader opens over
                        // an opaque Detail page, so returning Reader -> Detail -> Online Feed reuses the
                        // warm Online Feed textures with 0ms re-record instead of spiking 27.7ms on exit!
                        val activeDetailFreezeChSuffix = if (hasOpenDetail && currentBookId != null) {
                            val chIdx = chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value[currentBookId]
                                ?: heroState.launchedChapterOverrideState.value
                                    ?.takeIf { it.first == currentBookId }
                                    ?.second
                                ?: -1
                            if (chIdx >= 0) ":ch=$chIdx" else ""
                        } else {
                            ""
                        }
                        val isAnnotZoomLaunchActive = currentBookId != null &&
                            heroState.launchedFromAnnotationZoomState.value
                        val isSeriesZoomLaunchActive = currentBookId != null &&
                            heroState.launchedFromSeriesSheetState.value
                        val activeHeroFreezeKey = when {
                            isAnnotZoomLaunchActive ||
                                (hasActiveAnnotZoomDepth && chromeState.sharedTopChromeHost.tab2AnnotationsZoomModalActive) ->
                                "annotZoom:${chromeState.sharedTopChromeHost.tab2AnnotationsZoomSessionIdState.intValue}"
                            isSeriesZoomLaunchActive ||
                                (hasActiveSeriesZoomDepth && (chromeState.shelfSeriesSheetOpenState.value || chromeState.shelfSeriesSheetRenderedState.value)) ->
                                "seriesZoom:${chromeState.sharedTopChromeHost.tab1SeriesModalSessionIdState.intValue}"
                            hasOpenDetail && primaryDetailDepth >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD -> {
                                val detailId = chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value?.launchId
                                    ?: chromeState.homeSearchFlipHost.activeDetailLaunchIdState.longValue
                                "detail:$detailId$activeDetailFreezeChSuffix"
                            }
                            currentBookId != null -> "book:$currentBookId:${heroState.openSessionNonceState.intValue}"
                            hasOpenDetail -> {
                                val detailId = chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value?.launchId
                                    ?: chromeState.homeSearchFlipHost.activeDetailLaunchIdState.longValue
                                "detail:$detailId$activeDetailFreezeChSuffix"
                            }
                            hasActiveAnnotZoomDepth -> "annotZoom:${chromeState.sharedTopChromeHost.tab2AnnotationsZoomSessionIdState.intValue}"
                            hasActiveSeriesZoomDepth -> "seriesZoom:${chromeState.sharedTopChromeHost.tab1SeriesModalSessionIdState.intValue}"
                            else -> heroUnifiedFreezeState.bookId
                        }
                        val hasAnyRetiringNow = retiringList.isNotEmpty() || retiringDetailList.isNotEmpty()
                        val isSeriesZoomKey = activeHeroFreezeKey?.startsWith("seriesZoom:") == true
                        val canReuse = heroUnifiedFreezeState.recorded &&
                            heroUnifiedFreezeState.bookId == activeHeroFreezeKey &&
                            (isSeriesZoomKey || heroUnifiedFreezeState.seriesOpen == seriesOpenNow) &&
                            heroUnifiedFreezeState.isLight == isLight &&
                            heroUnifiedFreezeState.washSeedValue == curWashSeedValue &&
                            heroUnifiedFreezeState.tab == curTab &&
                            heroUnifiedFreezeState.size == sizeInt
                        val effects = heroBlurPyramidEffects
                        if (!canReuse) {
                            heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            heroUnifiedSharpLayer.renderEffect = null
                            // Keep retiring book/detail resting covers visible (`alpha = 1f`) inside the
                            // frozen snapshot so switching Book A -> Book B NEVER leaves a black hole for A!
                            chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = true
                            try {
                                heroUnifiedSharpLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                            } finally {
                                chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = false
                            }
                            heroUnifiedFreezeState.bakedQuarter = false
                            heroUnifiedFreezeState.bakedL1 = false
                            heroUnifiedFreezeState.bakedL2 = false
                            heroUnifiedFreezeState.bakedL3 = false
                            heroUnifiedFreezeState.clearBitmaps()
                            heroUnifiedFreezeState.bakeGen++
                            heroUnifiedFreezeState.recorded = true
                            heroUnifiedFreezeState.bookId = activeHeroFreezeKey
                            heroUnifiedFreezeState.recordedWithRetiring = hasAnyRetiringNow
                            heroUnifiedFreezeState.seriesOpen = seriesOpenNow
                            heroUnifiedFreezeState.isLight = isLight
                            heroUnifiedFreezeState.washSeedValue = curWashSeedValue
                            heroUnifiedFreezeState.tab = curTab
                            heroUnifiedFreezeState.size = sizeInt
                            heroUnifiedFreezeState.dsWidth = dsW
                            heroUnifiedFreezeState.dsHeight = dsH
                            heroUnifiedFreezeState.recordedGenState.intValue++
                        }
                        if (tAvg > 0.004f) {
                            val dsSizeNow = IntSize(heroUnifiedFreezeState.dsWidth, heroUnifiedFreezeState.dsHeight)
                            if (!heroUnifiedFreezeState.bakedQuarter) {
                                val sxInit = dsSizeNow.width.toFloat() / wPx.toFloat()
                                val syInit = dsSizeNow.height.toFloat() / hPx.toFloat()
                                heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                heroUnifiedSharpQuarterLayer.clip = true
                                heroUnifiedSharpQuarterLayer.renderEffect = null
                                heroUnifiedSharpQuarterLayer.record(size = dsSizeNow) {
                                    drawRect(color = palette.background)
                                    scale(scaleX = sxInit, scaleY = syInit, pivot = Offset.Zero) {
                                        drawLayer(heroUnifiedSharpLayer)
                                    }
                                }
                                heroUnifiedFreezeState.bakedQuarter = true
                            }
                            fun bakeLevel(
                                scratch: GraphicsLayer,
                                layer: GraphicsLayer,
                                effect: androidx.compose.ui.graphics.RenderEffect,
                            ) {
                                // Each pyramid level owns its own dedicated Auto scratch layer so baking
                                // L2/L3 NEVER mutates L1/L2's DisplayList. Never clear `scratch.renderEffect`
                                // synchronously after `record()` or RenderThread skips Gaussian blur completely!
                                scratch.compositingStrategy = LayerCompositingStrategy.Auto
                                scratch.clip = true
                                scratch.renderEffect = effect
                                scratch.record(size = dsSizeNow) {
                                    drawLayer(heroUnifiedSharpQuarterLayer)
                                }
                                layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                layer.clip = true
                                layer.renderEffect = null
                                layer.alpha = 1f
                                layer.record(size = dsSizeNow) {
                                    drawLayer(scratch)
                                }
                            }
                            // 懒烘焙模糊金字塔：首帧 (tAvg <= 0.004f) 仅录 sharp 层；
                            // 关书首帧 (tAvg >= 0.90f) L3 已接近 100% 不透明，先只烘焙 L3，待 tAvg 落入 0.90f 下再错峰烘焙 L2，
                            // 避免关书首帧同帧录制 sharp + 双级高斯模糊 (L2+L3) 造成掉帧尖峰！
                            val needL1 = tAvg < 0.72f
                            val needL2 = tAvg in 0.14f..0.90f
                            val needL3 = tAvg >= 0.45f
                            // Cap lazy pyramid bakes to at most ONE Gaussian level per frame, AND
                            // never stack L1 Gaussian blur onto the same VSync that just recorded
                            // the full 1080x2400 sharp + 270x600 quarter textures on an opening Hero!
                            var bakedLevelThisFrame = !canReuse && tAvg < 0.18f
                            if (needL3 && !heroUnifiedFreezeState.bakedL3 && tAvg >= 0.52f) {
                                bakeLevel(heroBlurScratchL3, heroUnifiedBlurL3Layer, effects[2])
                                heroUnifiedFreezeState.bakedL3 = true
                                bakedLevelThisFrame = true
                            }
                            if (!bakedLevelThisFrame && needL1 && !heroUnifiedFreezeState.bakedL1) {
                                bakeLevel(heroBlurScratchL1, heroUnifiedBlurL1Layer, effects[0])
                                heroUnifiedFreezeState.bakedL1 = true
                                bakedLevelThisFrame = true
                            }
                            if (!bakedLevelThisFrame && needL2 && !heroUnifiedFreezeState.bakedL2) {
                                bakeLevel(heroBlurScratchL2, heroUnifiedBlurL2Layer, effects[1])
                                heroUnifiedFreezeState.bakedL2 = true
                                bakedLevelThisFrame = true
                            }
                            if (!bakedLevelThisFrame && needL3 && !heroUnifiedFreezeState.bakedL3) {
                                bakeLevel(heroBlurScratchL3, heroUnifiedBlurL3Layer, effects[2])
                                heroUnifiedFreezeState.bakedL3 = true
                            }
                            val upX = wPx.toFloat() / heroUnifiedFreezeState.dsWidth.toFloat()
                            val upY = hPx.toFloat() / heroUnifiedFreezeState.dsHeight.toFloat()
                            fun smooth01(v: Float): Float {
                                val c = v.coerceIn(0f, 1f)
                                return c * c * (3f - 2f * c)
                            }
                            // App-launch depth sink-in: background UI smoothly recedes inward (~5.5%).
                            // For floating Annotations Today Zoom Modal, fill behind the scaled blur layer
                            // with the exact canvas color (0px bezel seam!) so the underlying Bento grid
                            // smoothly breathes in depth (`1.0 <-> 0.945`, matching iOS 26 UIZoomTransition).
                            val isAnnotZoomOnly = isAnnotZoomLaunchActive ||
                                isSeriesZoomLaunchActive ||
                                (hasActiveAnnotZoomDepth && chromeState.sharedTopChromeHost.tab2AnnotationsZoomModalActive) ||
                                (hasActiveSeriesZoomDepth && (chromeState.shelfSeriesSheetOpenState.value || chromeState.shelfSeriesSheetRenderedState.value)) ||
                                ((hasActiveAnnotZoomDepth || hasActiveSeriesZoomDepth) &&
                                    currentBookId == null &&
                                    !hasActiveRetiringDepth &&
                                    !hasActiveDetailDepth)
                            val sinkDepth = smooth01(tAvg)
                            val sinkScale = if (isAnnotZoomOnly) {
                                1f
                            } else {
                                1f - 0.055f * sinkDepth
                            }
                            val sinkPivot = Offset(size.width * 0.5f, size.height * 0.5f)
                            val sinkCornerPx = if (isAnnotZoomOnly) {
                                0f
                            } else {
                                (screenCornerRadiusPx * smooth01((tAvg / 0.30f).coerceIn(0f, 1f)))
                                    .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                            }
                            drawRect(
                                color = if (isAnnotZoomOnly) {
                                    if (isLight) palette.background else palette.unifiedDarkCanvas
                                } else if (isLight) {
                                    lerpColor(palette.background, Color(0xFF141820), 0.12f * sinkDepth)
                                } else {
                                    Color.Black
                                },
                            )
                            scale(scaleX = sinkScale, scaleY = sinkScale, pivot = sinkPivot) {
                                val l1BmpNow = heroUnifiedFreezeState.l1Bitmap
                                val l2BmpNow = heroUnifiedFreezeState.l2Bitmap
                                val l3BmpNow = heroUnifiedFreezeState.l3Bitmap
                                val drawBlurredLayers: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                                    when {
                                        tAvg < 0.18f -> {
                                            val u = smooth01((tAvg - 0.004f) / 0.176f)
                                            drawLayer(heroUnifiedSharpLayer)
                                            if (l1BmpNow != null) {
                                                drawImage(
                                                    image = l1BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = u,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else if (heroUnifiedFreezeState.bakedL1) {
                                                heroUnifiedBlurL1Layer.alpha = u
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroUnifiedBlurL1Layer)
                                                }
                                            }
                                        }
                                        tAvg < 0.52f -> {
                                            val u = smooth01((tAvg - 0.18f) / 0.34f)
                                            if (l1BmpNow != null) {
                                                drawImage(
                                                    image = l1BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = 1f,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else {
                                                heroUnifiedBlurL1Layer.alpha = 1f
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroUnifiedBlurL1Layer)
                                                }
                                            }
                                            if (l2BmpNow != null) {
                                                drawImage(
                                                    image = l2BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = u,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else {
                                                heroUnifiedBlurL2Layer.alpha = u
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroUnifiedBlurL2Layer)
                                                }
                                            }
                                        }
                                        else -> {
                                            val u = smooth01((tAvg - 0.52f) / 0.48f)
                                            // Keep continuous L2 -> L3 alpha blend all the way to u >= 0.995 so
                                            // repeated predictive-back drags across tAvg=0.88 never flash!
                                            if ((l2BmpNow != null || heroUnifiedFreezeState.bakedL2) && u < 0.995f) {
                                                if (l2BmpNow != null) {
                                                    drawImage(
                                                        image = l2BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = 1f,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroUnifiedBlurL2Layer.alpha = 1f
                                                    scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                        drawLayer(heroUnifiedBlurL2Layer)
                                                    }
                                                }
                                                if (l3BmpNow != null) {
                                                    drawImage(
                                                        image = l3BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = u,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroUnifiedBlurL3Layer.alpha = u
                                                    scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                        drawLayer(heroUnifiedBlurL3Layer)
                                                    }
                                                }
                                            } else {
                                                if (l3BmpNow != null) {
                                                    drawImage(
                                                        image = l3BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = 1f,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroUnifiedBlurL3Layer.alpha = 1f
                                                    scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                        drawLayer(heroUnifiedBlurL3Layer)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (sinkCornerPx > 1f) {
                                    clipPath(
                                        sinkClipCache.obtain(size.width, size.height, sinkCornerPx),
                                    ) {
                                        drawBlurredLayers()
                                    }
                                } else {
                                    drawBlurredLayers()
                                }
                            }
                            val depthScrimAlpha = (if (isLight) 0.045f else 0.08f) * sinkDepth
                            if (depthScrimAlpha > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = depthScrimAlpha))
                            }
                        } else {
                            val isAnnotZoomOnly = isAnnotZoomLaunchActive ||
                                isSeriesZoomLaunchActive ||
                                (hasActiveAnnotZoomDepth && chromeState.sharedTopChromeHost.tab2AnnotationsZoomModalActive) ||
                                (hasActiveSeriesZoomDepth && (chromeState.shelfSeriesSheetOpenState.value || chromeState.shelfSeriesSheetRenderedState.value)) ||
                                ((hasActiveAnnotZoomDepth || hasActiveSeriesZoomDepth) &&
                                    currentBookId == null &&
                                    !hasActiveRetiringDepth &&
                                    !hasActiveDetailDepth)
                            val sinkDepth = if (isAnnotZoomOnly) 0f else tAvg.coerceIn(0f, 1f)
                            if (sinkDepth > 0.004f) {
                                val sinkScale = 1f - 0.055f * sinkDepth
                                val sinkCornerPx = (screenCornerRadiusPx * (sinkDepth / 0.30f).coerceIn(0f, 1f))
                                    .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                                drawRect(
                                    color = if (isLight) {
                                        lerpColor(palette.background, Color(0xFF141820), 0.12f * sinkDepth)
                                    } else {
                                        Color.Black
                                    },
                                )
                                scale(
                                    scaleX = sinkScale,
                                    scaleY = sinkScale,
                                    pivot = Offset(size.width * 0.5f, size.height * 0.5f),
                                ) {
                                    if (sinkCornerPx > 1f) {
                                        clipPath(
                                            sinkClipCache.obtain(size.width, size.height, sinkCornerPx),
                                        ) {
                                            drawLayer(heroUnifiedSharpLayer)
                                        }
                                    } else {
                                        drawLayer(heroUnifiedSharpLayer)
                                    }
                                }
                            } else {
                                drawLayer(heroUnifiedSharpLayer)
                            }
                        }
                        return@drawWithContent
                    }
                }
                if (heroUnifiedFreezeState.recorded) {
                    heroUnifiedFreezeState.recorded = false
                    heroUnifiedFreezeState.bookId = null
                    heroUnifiedFreezeState.recordedWithRetiring = false
                    heroUnifiedFreezeState.bakedQuarter = false
                    heroUnifiedFreezeState.bakedL1 = false
                    heroUnifiedFreezeState.bakedL2 = false
                    heroUnifiedFreezeState.bakedL3 = false
                    heroUnifiedFreezeState.clearBitmaps()
                    heroUnifiedFreezeState.bakeGen++
                    heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    for (sc in arrayOf(heroBlurScratchL1, heroBlurScratchL2, heroBlurScratchL3)) {
                        sc.renderEffect = null
                        sc.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    for (lvl in arrayOf(heroUnifiedBlurL1Layer, heroUnifiedBlurL2Layer, heroUnifiedBlurL3Layer)) {
                        lvl.renderEffect = null
                        lvl.alpha = 1f
                        lvl.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                }
                drawContent()
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pushP = chromeState.rootSubpageParallaxState.floatValue.coerceIn(0f, 1f)
                    translationX = com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX(
                        widthPx = size.width,
                        foregroundPresence = pushP,
                    )
                }
                .drawWithContent {
                    if (isThemeRevealing) {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sizeInt = IntSize(wPx, hPx)
                            val canReuse = themeRevealCacheState.recorded &&
                                themeRevealCacheState.recordedLight == isLight &&
                                themeRevealCacheState.recordedSize == sizeInt
                            if (!canReuse) {
                                themeRevealCacheLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                themeRevealCacheLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                                themeRevealCacheState.recorded = true
                                themeRevealCacheState.recordedLight = isLight
                                themeRevealCacheState.recordedSize = sizeInt
                            }
                            drawLayer(themeRevealCacheLayer)
                            return@drawWithContent
                        }
                    } else if (themeRevealCacheState.recorded) {
                        themeRevealCacheState.recorded = false
                        themeRevealCacheLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    val currentBookId = heroState.retainedReaderBookIdState.value
                    val isDoubleBackSeriesCollapsing = currentBookId != null &&
                        heroState.activeReaderBookIdState.value == null &&
                        heroState.launchedFromSeriesSheetState.value &&
                        !chromeState.shelfSeriesSheetOpenState.value
                    val isSeriesFreezeActive = (chromeState.shelfSeriesSheetRenderedState.value || isDoubleBackSeriesCollapsing) &&
                        chromeState.selectedTabState.intValue == 1 &&
                        !isTabPagerTransitioningState.value
                    val isFolderImportFreezeActive = chromeState.folderImportPresentingState.value &&
                        !isTabPagerTransitioningState.value
                    // 系列弹窗与文件夹导入弹窗均驻留于 MainSubpagesAndDockLayer（位于本层之外、外层 heroUnifiedSharpLayer 之内）：
                    // 弹窗展开/浏览/收拢全程冻结底层 99 本书架/在读页为单张 Offscreen 纹理，避免 60~100 帧弹窗形变期反复重绘底层页面。
                    val shouldFreezeForHero = (isSeriesFreezeActive || isFolderImportFreezeActive) && !isThemeRevealing
                    if (shouldFreezeForHero) {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sizeInt = IntSize(wPx, hPx)
                            val seriesOpenNow = chromeState.shelfSeriesSheetOpenState.value
                            val booksId = System.identityHashCode(displayTabBooks)
                            val curTab = settledDisplayTabState.intValue
                            val booksMatch = heroBgFreezeState.booksIdentity == booksId ||
                                (currentBookId != null && heroState.launchedFromSeriesSheetState.value)
                            val canReuse = heroBgFreezeState.recorded &&
                                heroBgFreezeState.bookId == null &&
                                heroBgFreezeState.seriesOpen == seriesOpenNow &&
                                booksMatch &&
                                heroBgFreezeState.isLight == isLight &&
                                heroBgFreezeState.tab == curTab &&
                                heroBgFreezeState.size == sizeInt
                            if (!canReuse) {
                                heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                heroBgFreezeLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                                heroBgFreezeState.recorded = true
                                heroBgFreezeState.bookId = null
                                heroBgFreezeState.seriesOpen = seriesOpenNow
                                heroBgFreezeState.booksIdentity = booksId
                                heroBgFreezeState.isLight = isLight
                                heroBgFreezeState.tab = curTab
                                heroBgFreezeState.size = sizeInt
                            }
                            drawLayer(heroBgFreezeLayer)
                            return@drawWithContent
                        }
                    }
                    if (heroBgFreezeState.recorded) {
                        heroBgFreezeState.recorded = false
                        heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    drawContent()
                    if (!isThemeRevealing) {
                        val pushP = chromeState.rootSubpageParallaxState.floatValue.coerceIn(0f, 1f)
                        val scrimA = com.squartor.reader.ui.components.computeUnderlyingParallaxScrimAlpha(
                            foregroundPresence = pushP,
                            isLight = isLight,
                        )
                        if (scrimA > 0.002f) {
                            drawRect(color = Color.Black.copy(alpha = scrimA))
                        }
                    }
                },
        ) {
            innerFrozenContent()
        }
        chromeAndSubpagesContent()
    }
}

/**
 * Mounts `MainReaderPrewarmEffects` and `MainReaderHeroOverlay` cleanly in one dedicated host.
 */
@Composable
internal fun MainReaderHeroOverlayHost(
    viewModel: AppViewModel,
    heroState: MainReaderHeroState,
    chromeState: MainChromeAndDockState,
    tabCoord: TabTransitionCoordinator,
    books: List<BookEntry>,
    style: ReadingStyle,
    glassReadingStyle: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    dynamicSeed: Color?,
    rootDensity: Density,
    context: Context,
    isRobolectric: Boolean,
    readyForInitialPrewarm: Boolean,
    ambientHeroBook: BookEntry?,
    isThemeRevealingState: State<Boolean>,
    isTabPagerTransitioningState: State<Boolean>,
    resolveRootSizePx: () -> Pair<Float, Float>,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
    onPickFontFile: () -> Unit,
) {
    val retainedId = heroState.retainedReaderBookIdState.value
    val openSessionNonce = heroState.openSessionNonceState.intValue
    val annotationJumpTarget = heroState.launchAnnotationJumpTargetState.value
    val chapterOverride = heroState.launchedChapterOverrideState.value
    val transientOnlineBook by viewModel.transientOnlineBook.collectAsState()
    val recentTransientBooks by viewModel.recentTransientBooks.collectAsState()
    val displayedReaderBook = remember(books, transientOnlineBook, recentTransientBooks, retainedId, openSessionNonce, annotationJumpTarget, chapterOverride) {
        val rawBase = retainedId?.let { id ->
            books.firstOrNull { it.id == id }
                ?: transientOnlineBook?.takeIf { it.id == id }
                ?: recentTransientBooks.firstOrNull { it.id == id }
        } ?: return@remember null
        val pendingPatch = viewModel.peekPendingBookProgress(rawBase.id)
        val base = if (pendingPatch != null) {
            viewModel.applyProgressPatch(rawBase, pendingPatch)
        } else {
            rawBase
        }
        if (annotationJumpTarget != null && annotationJumpTarget.bookId == base.id) {
            base.copy(
                currentChapterIndex = annotationJumpTarget.chapterIndex,
                currentPage = annotationJumpTarget.page,
                pageCount = annotationJumpTarget.pageCount,
            )
        } else if (chapterOverride != null && chapterOverride.first == base.id) {
            val targetCh = chapterOverride.second.coerceIn(0, (base.chapters.size - 1).coerceAtLeast(0))
            base.copy(
                currentChapterIndex = targetCh,
                currentPage = if (base.currentChapterIndex == targetCh) base.currentPage else 0,
            )
        } else {
            base
        }
    }
    val displayedReaderBookState = rememberUpdatedState(displayedReaderBook)

    MainReaderPrewarmEffects(
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        books = books,
        style = style,
        isLight = isLight,
        dynamicSeed = dynamicSeed,
        palette = palette,
        resolveRootSizePx = resolveRootSizePx,
        rootDensity = rootDensity,
        context = context,
        isRobolectric = isRobolectric,
        readyForInitialPrewarm = readyForInitialPrewarm,
        ambientHeroBook = ambientHeroBook,
        glassReadingStyle = glassReadingStyle,
        isThemeRevealingState = isThemeRevealingState,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
    )

    RetiringHeroFlightOverlayLayer(
        retiringFlights = heroState.retiringHeroFlights,
        tabCoord = tabCoord,
        palette = palette,
        resolveRootSizePx = resolveRootSizePx,
        rootDensity = rootDensity,
        isLight = isLight,
    )

    MainReaderHeroOverlay(
        viewModel = viewModel,
        style = style,
        palette = palette,
        isLight = isLight,
        dynamicSeed = dynamicSeed,
        rootDensity = rootDensity,
        resolveRootSizePx = resolveRootSizePx,
        displayedReaderBookState = displayedReaderBookState,
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
        launchSourceRectState = heroState.launchSourceRectState,
        launchSlotKindState = heroState.launchSlotKindState,
        launchAnnotationSpecState = heroState.launchAnnotationSpecState,
        launchAnnotationJumpTargetState = heroState.launchAnnotationJumpTargetState,
        launchedChapterOverrideState = heroState.launchedChapterOverrideState,
        launchOriginTabState = heroState.launchOriginTabState,
        launchRestingSlotAlphaState = heroState.launchRestingSlotAlphaState,
        tabCoord = tabCoord,
        launchedFromSeriesSheetState = heroState.launchedFromSeriesSheetState,
        launchedFromAnnotationZoomState = heroState.launchedFromAnnotationZoomState,
        launchAnnotationWallSourceRectState = heroState.launchAnnotationWallSourceRectState,
        annotZoomOpenState = chromeState.sharedTopChromeHost.tab2AnnotationsZoomOpenState,
        selectedTabState = chromeState.selectedTabState,
        showStatsDetailState = chromeState.showStatsDetailState,
        showImportPageState = chromeState.showImportPageState,
        shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
        shelfSeriesSheetRenderedState = chromeState.shelfSeriesSheetRenderedState,
        shelfDismissSeriesRef = chromeState.shelfDismissSeriesRef,
        shelfBookBoundsResolverState = heroState.shelfBookBoundsResolverState,
        shelfClosingAlphaResolverState = heroState.shelfClosingAlphaResolverState,
        shelfSlotRestingAlphaResolverState = heroState.shelfSlotRestingAlphaResolverState,
        shelfClipBoundsResolverState = heroState.shelfClipBoundsResolverState,
        shelfSeriesLeadBookResolverState = heroState.shelfSeriesLeadBookResolverState,
        shelfIsGrid3State = heroState.shelfIsGrid3State,
        heroExpandX = heroState.heroExpandX,
        heroExpandY = heroState.heroExpandY,
        readerContentReveal = heroState.readerContentReveal,
        readerExpandSettledState = heroState.readerExpandSettledState,
        heroMountReaderState = heroState.heroMountReaderState,
        readerFirstContentReadyState = heroState.readerFirstContentReadyState,
        doubleBackRetargetAnim = heroState.doubleBackRetargetAnim,
        onSaveImageToGallery = onSaveImageToGallery,
        onImportFontClick = onPickFontFile,
        isFadeClosingToDetailState = heroState.isFadeClosingToDetailState,
        openSessionNonce = heroState.openSessionNonceState.intValue,
        isOnlineComicDetailOpenProvider = {
            chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
        },
    )
}

/**
 * Isolated recomposition host for the full-screen Apple Music Liquid Glass Audiobook Player:
 * collects `audiobookState`, `audiobookPlayerExpanded`, and `audiobookMorphAnchorRect` locally
 * so TTS ticks & open/close morphs never recompose `SQuartorRootApp` or the 4 Tab screens!
 */
@Composable
internal fun MainAudiobookFullScreenHost(
    viewModel: AppViewModel,
    activeBook: BookEntry?,
    activeBookState: State<BookEntry?>? = null,
    heroState: MainReaderHeroState,
    palette: AppPalette,
    activeRootGlassBackdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
) {
    val resolvedActiveBook = activeBookState?.value ?: activeBook
    val audiobookState by viewModel.audiobookState.collectAsState()
    val audiobookPlayerExpanded by viewModel.audiobookPlayerExpanded.collectAsState()
    val audiobookMorphAnchorRect by viewModel.audiobookMorphAnchorRect.collectAsState()
    val isReaderOrigin = resolvedActiveBook != null || heroState.retainedReaderBookIdState.value != null

    AudiobookPlayerFullScreenOverlay(
        visible = audiobookPlayerExpanded && audiobookState.active,
        state = audiobookState,
        fallbackBook = resolvedActiveBook,
        palette = palette,
        anchorBoundsInRoot = audiobookMorphAnchorRect,
        onCollapseMorphFinished = viewModel::onAudiobookCollapseMorphFinished,
        onMinimize = viewModel::minimizeAudiobookPlayer,
        onStopAndClose = viewModel::stopAudiobook,
        onTogglePlayPause = { viewModel.audiobookManager.togglePlayPause() },
        onSkipSentence = { viewModel.audiobookManager.skipSentence(it) },
        onSkipChapter = { viewModel.audiobookManager.skipChapter(it) },
        onSeekSentence = { viewModel.audiobookManager.seekToSentence(it) },
        onSetSpeechRate = viewModel::setAudiobookSpeechRate,
        onSetSleepTimer = { mins, chEnd -> viewModel.audiobookManager.setSleepTimer(mins, chEnd) },
        onSelectVoice = viewModel::selectAudiobookVoice,
        onSetFollowHighlight = viewModel::setAudiobookFollowHighlight,
        sourceCapsuleAlphaState = heroState.audiobookSourceCapsuleAlphaState,
        backdrop = if (isReaderOrigin) heroState.activeReaderBackdropState.value else activeRootGlassBackdrop,
        originStyle = if (isReaderOrigin) AudiobookMorphOriginStyle.ReaderStrip else AudiobookMorphOriginStyle.HomeMiniBar,
        originIsLight = if (isReaderOrigin) !heroState.activeReaderPaperDarkState.value else palette.isLight,
        anchorCoverBoundsInRoot = heroState.audiobookAnchorCoverBoundsState.value,
        expandProgressState = heroState.audiobookExpandProgressState,
        modifier = modifier,
    )
}
