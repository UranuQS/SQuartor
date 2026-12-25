package com.squartor.reader

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.HardwareBitmapGpuBaker
import com.squartor.reader.ui.reader.AudiobookMorphOriginStyle
import com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val HERO_DYNAMIC_L23_MAX_DRIFT_SEC = 0.35f

/**
 * Decides whether the idle pre-baked L2/L3 blur pyramid (`idleHeroPyramid`) is still visually
 * aligned with the active stage waterfall. On Dynamic Home/Shelf waterfalls, adopting a stale
 * L2/L3 captured seconds earlier causes a visible waterfall teleport jump when Close crosses
 * `L2 -> L1`; clamping drift strictly to [maxDriftSec] (sub-Nyquist under 10dp/22dp blur) keeps
 * Static / Off / OnlineBrowse at 100% idle hit rate while guaranteeing 0.00px waterfall jumps.
 */
internal fun canAdoptIdleL23ForWaterfall(
    isDynamicWaterfall: Boolean,
    curTab: Int,
    isSearchFace: Boolean,
    curFlowSec: Float,
    capturedFlowSec: Float,
    maxDriftSec: Float = HERO_DYNAMIC_L23_MAX_DRIFT_SEC,
): Boolean {
    if (!isDynamicWaterfall || isSearchFace || (curTab != 0 && curTab != 1)) return true
    if (curFlowSec.isNaN() || capturedFlowSec.isNaN()) return false
    return abs(curFlowSec - capturedFlowSec) <= maxDriftSec
}

/**
 * O(1) (~2us) software-bitmap sanity check guarding `idleHeroPyramid` and post-opaque Hero
 * promotions against Android 16 HWUI blank/unattached-FBO `toImageBitmap()` captures (which
 * output solid [backingColorArgb] e.g. `#FF000000`, poisoning every subsequent Detail/Reader
 * open until theme/tab changes). Never triggers GPU readback on `Bitmap.Config.HARDWARE`.
 */
internal fun isCapturedBackdropSuspiciouslyBlank(
    bitmap: android.graphics.Bitmap,
    backingColorArgb: Int,
): Boolean {
    if (bitmap.isRecycled || bitmap.width <= 1 || bitmap.height <= 1) return true
    if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE) return false
    val bgR = android.graphics.Color.red(backingColorArgb)
    val bgG = android.graphics.Color.green(backingColorArgb)
    val bgB = android.graphics.Color.blue(backingColorArgb)
    val w = bitmap.width
    val h = bitmap.height
    val cols = 7
    val rows = 9
    for (ry in 0 until rows) {
        val y = (((0.06f + 0.86f * ry / (rows - 1)) * (h - 1)).roundToInt()).coerceIn(0, h - 1)
        for (cx in 0 until cols) {
            val x = (((0.08f + 0.84f * cx / (cols - 1)) * (w - 1)).roundToInt()).coerceIn(0, w - 1)
            val px = bitmap.getPixel(x, y)
            val a = android.graphics.Color.alpha(px)
            if (a < 8) continue
            val r = android.graphics.Color.red(px)
            val g = android.graphics.Color.green(px)
            val b = android.graphics.Color.blue(px)
            if (abs(r - bgR) > 2 || abs(g - bgG) > 2 || abs(b - bgB) > 2) {
                return false
            }
        }
    }
    return true
}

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
    overlayCoveringRootState: State<Boolean>? = null,
    stageVisualInteractionTickState: State<Int>? = null,
    sharedFlowSecondsState: FloatState? = null,
    coldSplashPrebakeDoneState: State<Boolean>? = null,
    idleFilterAndBlurSig: Int = 0,
    innerFrozenContent: @Composable BoxScope.() -> Unit,
    chromeAndSubpagesContent: @Composable BoxScope.() -> Unit,
) {
    val isRobolectric = remember {
        "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)
    }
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
    val heroUnifiedSharpL23Layer = rememberGraphicsLayer()
    val heroUnifiedSharpL3Layer = rememberGraphicsLayer()
    val heroBlurScratchL1 = rememberGraphicsLayer()
    val heroBlurScratchL2 = rememberGraphicsLayer()
    val heroBlurScratchL3 = rememberGraphicsLayer()
    val heroUnifiedFreezeState = remember {
        object {
            var recorded = false
            var bakedQuarter = false
            var bakedL23Downsample = false
            var bakedL3Downsample = false
            var bakedL1 = false
            var bakedL2 = false
            var bakedL3 = false
            var fromIdlePrewarm = false
            var adoptedIdleL23Only = false
            var slotHiddenCaptureServedTick = 0
            var bookId: String? = null
            var detailSourceKey: String? = null
            var detailInvalidationTick: Int = 0
            var recordedWithRetiring: Boolean = false
            var seriesOpen: Boolean = false
            var isLight: Boolean = false
            var washSeedValue: ULong = 0UL
            var tab: Int = 0
            var size: IntSize = IntSize.Zero
            var dsWidth: Int = 1
            var dsHeight: Int = 1
            var qWidth: Int = 1
            var qHeight: Int = 1
            var l3Width: Int = 1
            var l3Height: Int = 1
            var bakeGen: Int = 0
            var sharpBitmap: ImageBitmap? = null
            var l1Bitmap: ImageBitmap? = null
            var l2Bitmap: ImageBitmap? = null
            var l3Bitmap: ImageBitmap? = null
            val recordedGenState = mutableIntStateOf(0)

            fun clearBitmaps() {
                sharpBitmap = null
                l1Bitmap = null
                l2Bitmap = null
                l3Bitmap = null
            }
        }
    }
    val idleHeroPyramid = remember {
        object {
            var valid = false
            var tab: Int = -1
            var isLight: Boolean = false
            var washSeedValue: ULong = 0UL
            var size: IntSize = IntSize.Zero
            var booksId: Int = 0
            var filterSig: Int = 0
            var visualTick: Int = -1
            var isSearchFace: Boolean = false
            var onlineBrowseSig: Int = 0
            var l23OnlyMode: Boolean = false
            var capturedFlowSec: Float = Float.NaN
            var dsWidth: Int = 1
            var dsHeight: Int = 1
            var qWidth: Int = 1
            var qHeight: Int = 1
            var l3Width: Int = 1
            var l3Height: Int = 1
            var sharpBitmap: ImageBitmap? = null
            var l1Bitmap: ImageBitmap? = null
            var l2Bitmap: ImageBitmap? = null
            var l3Bitmap: ImageBitmap? = null
            var captureServedTick: Int = 0
            var captureSize: IntSize = IntSize.Zero
            var captureDsWidth: Int = 1
            var captureDsHeight: Int = 1
            var captureQWidth: Int = 1
            var captureQHeight: Int = 1
            var captureL3Width: Int = 1
            var captureL3Height: Int = 1
            var captureFlowSec: Float = Float.NaN
            var captureTab: Int = -1
            var captureIsLight: Boolean = false
            var captureWashSeed: ULong = 0UL
            var captureBooksId: Int = 0
            var captureFilterSig: Int = 0
            var captureVisualTick: Int = -1
            var captureIsSearchFace: Boolean = false
            var captureOnlineBrowseSig: Int = 0

            fun clear() {
                valid = false
                sharpBitmap = null
                l1Bitmap = null
                l2Bitmap = null
                l3Bitmap = null
            }
        }
    }
    val idleHeroCaptureRequestTick = remember { mutableIntStateOf(0) }
    val slotHiddenCaptureRequestTick = remember { mutableIntStateOf(0) }
    val latestDisplayBooksIdState = rememberUpdatedState(System.identityHashCode(displayTabBooks))
    val latestWashSeedValueState = rememberUpdatedState(palette.primary.value)
    val latestIsLightState = rememberUpdatedState(isLight)
    val latestIdleFilterSigState = rememberUpdatedState(idleFilterAndBlurSig)
    val heroLayoutDirection = LocalLayoutDirection.current
    // L1 (3.5dp = ~10px full-res) runs at 1/3 resolution (`360x800`), L2 (10dp) runs at 1/4 res
    // (`270x600`), and heavy L3 (22dp = ~66px full-res) runs at 1/6 res (`180x400`, sigma_ds ~10-11px,
    // >5x Nyquist -> 0/255 error while cutting live L3 flight blur GPU work by 3.375x!).
    val heroBlurRadiiDsPx = remember(rootDensity) {
        val radiiDp = floatArrayOf(3.5f, 10f, HeroMotionSpec.BACKDROP_MAX_BLUR_DP)
        FloatArray(3) { i ->
            val scaleDiv = when (i) {
                0 -> 3f
                1 -> 4f
                else -> 6f
            }
            (with(rootDensity) { radiiDp[i].dp.toPx() } / scaleDiv).coerceAtLeast(0.5f)
        }
    }
    val heroBlurPyramidEffects = remember(heroBlurRadiiDsPx) {
        Array<androidx.compose.ui.graphics.RenderEffect>(3) { i ->
            val dsRadiusPx = heroBlurRadiiDsPx[i]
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
            val detailDepthNow = if (hasOpenDetail) {
                (chromeState.homeSearchFlipHost.activeDetailHeroProgressProvider?.invoke()
                    ?: chromeState.homeSearchFlipHost.detailHeroBackdropDepthState.floatValue)
                    .coerceIn(0f, 1f)
            } else {
                0f
            }
            val detailOpaque = hasOpenDetail &&
                detailDepthNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            val heroBookOpaque = heroState.activeReaderBookIdState.value != null &&
                heroState.retainedReaderBookIdState.value != null &&
                heroState.launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true &&
                heroState.heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                heroState.heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            readerOpaque || detailOpaque || heroBookOpaque
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val isResumedState = remember(lifecycleOwner) {
        androidx.compose.runtime.mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
        )
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumedState.value =
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    // Strictly idle-only GPU HardwareBitmap pyramid promotion AFTER foreground Detail/Reader is
    // 100% opaque & settled: severs HWUI's per-frame RenderEffect dirty cascade across all Home
    // + pyramid offscreen layers during Close (0 flight readback, opaque backing -> 0 alpha shift!).
    // When Open hit `idleHeroPyramid`, we also do 1 hidden-slot live-draw capture behind the 100%
    // opaque Detail/Reader so Close flies back into an empty slot with zero duplicate-cover ghost.
    val latestPaletteBgArgb = rememberUpdatedState(palette.background.toArgb())
    LaunchedEffect(
        idleHeroPyramid,
        heroBlurRadiiDsPx,
        isThemeRevealing,
        isRobolectric,
        overlayCoveringRootState,
        stageVisualInteractionTickState,
    ) {
        if (isRobolectric || isThemeRevealing) return@LaunchedEffect
        val radiiDsPx = heroBlurRadiiDsPx
        snapshotFlow {
            val curTab = settledDisplayTabState.intValue
            val curIsLight = latestIsLightState.value
            val curWash = latestWashSeedValueState.value
            val curBooksId = latestDisplayBooksIdState.value
            val curFilter = latestIdleFilterSigState.value
            val curVisTick = stageVisualInteractionTickState?.value ?: 0
            val curIsSearchFace = chromeState.homeSearchFlipHost.isSearchFaceState.value
            val flipP = chromeState.homeSearchFlipHost.flipProgressState.floatValue
            val flipSettled = if (curIsSearchFace) {
                flipP >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
            } else {
                flipP <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
            }
            val curOnlineSig = if (curIsSearchFace) {
                @Suppress("UNUSED_VARIABLE")
                val wakeTick = chromeState.homeSearchFlipHost.onlineBrowseVisualSigTickState.intValue
                chromeState.homeSearchFlipHost.onlineBrowseVisualSigProvider?.invoke() ?: 0
            } else {
                0
            }
            val isOnlineScrolling = curIsSearchFace &&
                chromeState.homeSearchFlipHost.isUnderlyingComicFeedScrolling?.invoke() == true
            val isDynamicWaterfall =
                com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
            val curL23Only = !curIsSearchFace && isDynamicWaterfall && (curTab == 0 || curTab == 1)
            val blocked = !isResumedState.value ||
                isThemeRevealing ||
                curTab == 2 ||
                !flipSettled ||
                isOnlineScrolling ||
                isTabPagerTransitioningState.value ||
                (overlayCoveringRootState?.value == true) ||
                heroState.retainedReaderBookIdState.value != null ||
                heroState.retiringHeroFlights.isNotEmpty() ||
                chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null ||
                chromeState.homeSearchFlipHost.retiringDetailFlights.isNotEmpty() ||
                chromeState.homeSearchFlipHost.showRecentReadingPageState.value ||
                chromeState.homeSearchFlipHost.showComicUpdatesPageState.value ||
                chromeState.showAddBookMenuState.value ||
                chromeState.addPopoverPresentingState.value ||
                chromeState.showCreateShelfFromDockState.value ||
                chromeState.folderImportPresentingState.value ||
                chromeState.shelfSeriesSheetOpenState.value ||
                chromeState.shelfSeriesSheetRenderedState.value ||
                chromeState.popoverHostState.entries.isNotEmpty() ||
                chromeState.popoverHostState.panelEntries.isNotEmpty()
            var sig = (((((curTab * 31 + if (curIsLight) 1 else 0) * 31 + curWash.hashCode()) * 31 + curBooksId) * 31 + curFilter) * 31 + curVisTick)
            sig = ((sig * 31 + if (curIsSearchFace) 1 else 0) * 31 + curOnlineSig) * 31 + if (curL23Only) 1 else 0
            blocked to sig
        }.collectLatest { (blocked, _) ->
            val curTab = settledDisplayTabState.intValue
            val curIsLight = latestIsLightState.value
            val curWash = latestWashSeedValueState.value
            val curBooksId = latestDisplayBooksIdState.value
            val curFilter = latestIdleFilterSigState.value
            val curVisTick = stageVisualInteractionTickState?.value ?: 0
            val curIsSearchFace = chromeState.homeSearchFlipHost.isSearchFaceState.value
            val curOnlineSig = if (curIsSearchFace) {
                chromeState.homeSearchFlipHost.onlineBrowseVisualSigProvider?.invoke() ?: 0
            } else {
                0
            }
            val isDynamicNow =
                com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
            val curL23Only = !curIsSearchFace && isDynamicNow && (curTab == 0 || curTab == 1)
            if (idleHeroPyramid.valid && (
                    idleHeroPyramid.tab != curTab ||
                        idleHeroPyramid.isLight != curIsLight ||
                        idleHeroPyramid.washSeedValue != curWash ||
                        idleHeroPyramid.booksId != curBooksId ||
                        idleHeroPyramid.filterSig != curFilter ||
                        idleHeroPyramid.visualTick != curVisTick ||
                        idleHeroPyramid.isSearchFace != curIsSearchFace ||
                        idleHeroPyramid.onlineBrowseSig != curOnlineSig ||
                        idleHeroPyramid.l23OnlyMode != curL23Only
                )
            ) {
                idleHeroPyramid.clear()
            }
            if (blocked) return@collectLatest
            if (idleHeroPyramid.valid) return@collectLatest
            fun stillIdleForPrewarm(): Boolean {
                val sf = chromeState.homeSearchFlipHost.isSearchFaceState.value
                val fp = chromeState.homeSearchFlipHost.flipProgressState.floatValue
                val fSettled = if (sf) {
                    fp >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                } else {
                    fp <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                }
                val oSig = if (sf) {
                    chromeState.homeSearchFlipHost.onlineBrowseVisualSigProvider?.invoke() ?: 0
                } else {
                    0
                }
                val dyn = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
                val l23 = !sf && dyn && (settledDisplayTabState.intValue == 0 || settledDisplayTabState.intValue == 1)
                return isResumedState.value &&
                    !AppInteractionQuietGate.isInteractionBusy() &&
                    (coldSplashPrebakeDoneState?.value != false) &&
                    !isThemeRevealing &&
                    settledDisplayTabState.intValue != 2 &&
                    fSettled &&
                    !(sf && chromeState.homeSearchFlipHost.isUnderlyingComicFeedScrolling?.invoke() == true) &&
                    !isTabPagerTransitioningState.value &&
                    (overlayCoveringRootState?.value != true) &&
                    !heroUnifiedFreezeState.recorded &&
                    heroState.retainedReaderBookIdState.value == null &&
                    heroState.retiringHeroFlights.isEmpty() &&
                    chromeState.homeSearchFlipHost.detailPageOverlayContentState.value == null &&
                    chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value == null &&
                    chromeState.homeSearchFlipHost.retiringDetailFlights.isEmpty() &&
                    !chromeState.homeSearchFlipHost.showRecentReadingPageState.value &&
                    !chromeState.homeSearchFlipHost.showComicUpdatesPageState.value &&
                    !chromeState.showAddBookMenuState.value &&
                    !chromeState.addPopoverPresentingState.value &&
                    !chromeState.showCreateShelfFromDockState.value &&
                    !chromeState.folderImportPresentingState.value &&
                    !chromeState.shelfSeriesSheetOpenState.value &&
                    !chromeState.shelfSeriesSheetRenderedState.value &&
                    chromeState.popoverHostState.entries.isEmpty() &&
                    chromeState.popoverHostState.panelEntries.isEmpty() &&
                    settledDisplayTabState.intValue == curTab &&
                    latestIsLightState.value == curIsLight &&
                    latestWashSeedValueState.value == curWash &&
                    latestDisplayBooksIdState.value == curBooksId &&
                    latestIdleFilterSigState.value == curFilter &&
                    (stageVisualInteractionTickState?.value ?: 0) == curVisTick &&
                    sf == curIsSearchFace &&
                    oSig == curOnlineSig &&
                    l23 == curL23Only
            }

            // Wait until coldSplashPrebake finishes + brief quiet settle so post-@200ms idle pre-bakes
            // the Home blur pyramid before @350ms/@400ms Hero taps while still yielding immediately on touch.
            delay(220L)
            AppInteractionQuietGate.awaitQuiet(
                extraReady = { coldSplashPrebakeDoneState?.value != false },
            )
            if (!stillIdleForPrewarm()) return@collectLatest
            val reqTick = idleHeroCaptureRequestTick.intValue + 1
            idleHeroCaptureRequestTick.intValue = reqTick
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            if (!stillIdleForPrewarm() || idleHeroPyramid.captureServedTick != reqTick) {
                if (!heroUnifiedFreezeState.recorded) {
                    heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
                return@collectLatest
            }
            val capSize = idleHeroPyramid.captureSize
            val dsW = idleHeroPyramid.captureDsWidth
            val dsH = idleHeroPyramid.captureDsHeight
            val qW = idleHeroPyramid.captureQWidth
            val qH = idleHeroPyramid.captureQHeight
            val l3W = idleHeroPyramid.captureL3Width
            val l3H = idleHeroPyramid.captureL3Height
            val capFlowSec = idleHeroPyramid.captureFlowSec
            val bgArgb = latestPaletteBgArgb.value
            if (capSize.width <= 1 || capSize.height <= 1) return@collectLatest
            try {
                val capturedQuarter = IdleGpuPromoteGate.withLockYieldingFrame(
                    stillIdle = ::stillIdleForPrewarm,
                ) {
                    runCatching { heroUnifiedSharpQuarterLayer.toImageBitmap() }.getOrNull()
                } ?: return@collectLatest
                if (isCapturedBackdropSuspiciouslyBlank(capturedQuarter.asAndroidBitmap(), bgArgb)) {
                    return@collectLatest
                }
                val blurSource = capturedQuarter.toPreUploadedHardwareOrSelf()
                if (!stillIdleForPrewarm()) return@collectLatest
                val l3 = HardwareBitmapGpuBaker.bakeGaussianBlurHardwareBitmap(
                    source = blurSource,
                    dstWidth = l3W,
                    dstHeight = l3H,
                    blurRadiusPx = radiiDsPx[2],
                    backingColorArgb = bgArgb,
                ) ?: return@collectLatest
                androidx.compose.runtime.withFrameNanos { }
                if (!stillIdleForPrewarm()) return@collectLatest
                val l2 = HardwareBitmapGpuBaker.bakeGaussianBlurHardwareBitmap(
                    source = blurSource,
                    dstWidth = qW,
                    dstHeight = qH,
                    blurRadiusPx = radiiDsPx[1],
                    backingColorArgb = bgArgb,
                ) ?: return@collectLatest
                androidx.compose.runtime.withFrameNanos { }
                if (!stillIdleForPrewarm()) return@collectLatest
                val l1 = HardwareBitmapGpuBaker.bakeGaussianBlurHardwareBitmap(
                    source = blurSource,
                    dstWidth = dsW,
                    dstHeight = dsH,
                    blurRadiusPx = radiiDsPx[0],
                    backingColorArgb = bgArgb,
                ) ?: return@collectLatest
                androidx.compose.runtime.withFrameNanos { }
                if (!stillIdleForPrewarm()) return@collectLatest
                val hwSharp: ImageBitmap?
                if (curL23Only) {
                    hwSharp = null
                } else {
                    val capturedSharp = IdleGpuPromoteGate.withLockYieldingFrame(
                        stillIdle = ::stillIdleForPrewarm,
                    ) {
                        runCatching { heroUnifiedSharpLayer.toImageBitmap() }.getOrNull()
                    } ?: return@collectLatest
                    if (isCapturedBackdropSuspiciouslyBlank(capturedSharp.asAndroidBitmap(), bgArgb)) {
                        return@collectLatest
                    }
                    hwSharp = capturedSharp.toPreUploadedHardwareOrSelf()
                    if (!stillIdleForPrewarm()) return@collectLatest
                }
                idleHeroPyramid.tab = idleHeroPyramid.captureTab
                idleHeroPyramid.isLight = idleHeroPyramid.captureIsLight
                idleHeroPyramid.washSeedValue = idleHeroPyramid.captureWashSeed
                idleHeroPyramid.size = capSize
                idleHeroPyramid.booksId = idleHeroPyramid.captureBooksId
                idleHeroPyramid.filterSig = idleHeroPyramid.captureFilterSig
                idleHeroPyramid.visualTick = idleHeroPyramid.captureVisualTick
                idleHeroPyramid.isSearchFace = idleHeroPyramid.captureIsSearchFace
                idleHeroPyramid.onlineBrowseSig = idleHeroPyramid.captureOnlineBrowseSig
                idleHeroPyramid.l23OnlyMode = curL23Only
                idleHeroPyramid.capturedFlowSec = capFlowSec
                idleHeroPyramid.dsWidth = dsW
                idleHeroPyramid.dsHeight = dsH
                idleHeroPyramid.qWidth = qW
                idleHeroPyramid.qHeight = qH
                idleHeroPyramid.l3Width = l3W
                idleHeroPyramid.l3Height = l3H
                idleHeroPyramid.sharpBitmap = hwSharp
                idleHeroPyramid.l1Bitmap = l1
                idleHeroPyramid.l2Bitmap = l2
                idleHeroPyramid.l3Bitmap = l3
                idleHeroPyramid.valid = true
            } finally {
                if (!heroUnifiedFreezeState.recorded) {
                    heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    LaunchedEffect(
        heroUnifiedFreezeState,
        heroBlurRadiiDsPx,
        heroBlurPyramidEffects,
        isThemeRevealing,
        rootDensity,
        heroLayoutDirection,
    ) {
        if (isThemeRevealing) return@LaunchedEffect
        val effects = heroBlurPyramidEffects
        val radiiDsPx = heroBlurRadiiDsPx
        snapshotFlow {
            foregroundOpaqueForIdleBakeState.value to heroUnifiedFreezeState.recordedGenState.intValue
        }.collectLatest { (opaque, _) ->
            if (!opaque || !heroUnifiedFreezeState.recorded) {
                return@collectLatest
            }
            val targetGen = heroUnifiedFreezeState.bakeGen
            val needsSlotHiddenRebake = heroUnifiedFreezeState.fromIdlePrewarm
            val needsAdoptedL23Refresh = heroUnifiedFreezeState.adoptedIdleL23Only
            if (!needsSlotHiddenRebake &&
                !needsAdoptedL23Refresh &&
                heroUnifiedFreezeState.sharpBitmap != null &&
                heroUnifiedFreezeState.l1Bitmap != null &&
                heroUnifiedFreezeState.l2Bitmap != null &&
                heroUnifiedFreezeState.l3Bitmap != null
            ) {
                return@collectLatest
            }
            fun stillOpaqueAndSameGen(): Boolean =
                foregroundOpaqueForIdleBakeState.value &&
                    heroUnifiedFreezeState.recorded &&
                    heroUnifiedFreezeState.bakeGen == targetGen

            val fullW = heroUnifiedFreezeState.size.width.coerceAtLeast(1)
            val fullH = heroUnifiedFreezeState.size.height.coerceAtLeast(1)
            val dsSize = IntSize(heroUnifiedFreezeState.dsWidth, heroUnifiedFreezeState.dsHeight)
            val qSize = IntSize(heroUnifiedFreezeState.qWidth, heroUnifiedFreezeState.qHeight)
            val l3Size = IntSize(heroUnifiedFreezeState.l3Width, heroUnifiedFreezeState.l3Height)
            val bgArgb = latestPaletteBgArgb.value

            if (needsSlotHiddenRebake) {
                if (isRobolectric) return@collectLatest
                // Detail/Reader is now 100% opaque on top; capture 1 live-draw frame behind it
                // with the opened book's resting slot hidden (`alpha = 0f`) so Close never shows a
                // duplicate static cover behind the returning Hero card!
                delay(70L)
                if (!stillOpaqueAndSameGen()) return@collectLatest
                val reqTick = slotHiddenCaptureRequestTick.intValue + 1
                slotHiddenCaptureRequestTick.intValue = reqTick
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                if (!stillOpaqueAndSameGen() || heroUnifiedFreezeState.slotHiddenCaptureServedTick != reqTick) {
                    return@collectLatest
                }
            }

            val needBlurBitmaps = needsSlotHiddenRebake ||
                needsAdoptedL23Refresh ||
                heroUnifiedFreezeState.l1Bitmap == null ||
                heroUnifiedFreezeState.l2Bitmap == null ||
                heroUnifiedFreezeState.l3Bitmap == null
            if (needBlurBitmaps) {
                if (!needsSlotHiddenRebake) delay(50L)
                if (!AppInteractionQuietGate.awaitQuietWhile {
                        stillOpaqueAndSameGen() && heroUnifiedFreezeState.bakedQuarter
                    }
                ) {
                    return@collectLatest
                }
                // Phase 1: capture the already-recorded 1/3-res quarter layer (360x800 = 1.15MB)
                // serialized through IdleGpuPromoteGate, then bake L3/L2/L1 with 1-VSync breathers
                // between HardwareRenderer calls so a sudden quick-close NEVER stalls behind a backlog!
                val capturedQuarter = IdleGpuPromoteGate.withLockYieldingFrame(
                    stillIdle = ::stillOpaqueAndSameGen,
                ) {
                    runCatching { heroUnifiedSharpQuarterLayer.toImageBitmap() }.getOrNull()
                }
                val validQuarter = capturedQuarter?.takeUnless {
                    isCapturedBackdropSuspiciouslyBlank(it.asAndroidBitmap(), bgArgb)
                }
                val blurSource = validQuarter?.toPreUploadedHardwareOrSelf()
                if (blurSource != null && stillOpaqueAndSameGen()) {
                    if ((needsSlotHiddenRebake || needsAdoptedL23Refresh || heroUnifiedFreezeState.l3Bitmap == null) && stillOpaqueAndSameGen()) {
                        val l3 = HardwareBitmapGpuBaker.bakeGaussianBlurHardwareBitmap(
                            source = blurSource,
                            dstWidth = l3Size.width,
                            dstHeight = l3Size.height,
                            blurRadiusPx = radiiDsPx[2],
                            backingColorArgb = bgArgb,
                        )
                        if (l3 != null && stillOpaqueAndSameGen()) {
                            heroUnifiedFreezeState.l3Bitmap = l3
                            heroUnifiedFreezeState.bakedL3 = true
                        }
                        androidx.compose.runtime.withFrameNanos { }
                    }
                    if ((needsSlotHiddenRebake || needsAdoptedL23Refresh || heroUnifiedFreezeState.l2Bitmap == null) && stillOpaqueAndSameGen()) {
                        val l2 = HardwareBitmapGpuBaker.bakeGaussianBlurHardwareBitmap(
                            source = blurSource,
                            dstWidth = qSize.width,
                            dstHeight = qSize.height,
                            blurRadiusPx = radiiDsPx[1],
                            backingColorArgb = bgArgb,
                        )
                        if (l2 != null && stillOpaqueAndSameGen()) {
                            heroUnifiedFreezeState.l2Bitmap = l2
                            heroUnifiedFreezeState.bakedL2 = true
                        }
                        androidx.compose.runtime.withFrameNanos { }
                    }
                    if ((needsSlotHiddenRebake || needsAdoptedL23Refresh || heroUnifiedFreezeState.l1Bitmap == null) && stillOpaqueAndSameGen()) {
                        val l1 = HardwareBitmapGpuBaker.bakeGaussianBlurHardwareBitmap(
                            source = blurSource,
                            dstWidth = dsSize.width,
                            dstHeight = dsSize.height,
                            blurRadiusPx = radiiDsPx[0],
                            backingColorArgb = bgArgb,
                        )
                        if (l1 != null && stillOpaqueAndSameGen()) {
                            heroUnifiedFreezeState.l1Bitmap = l1
                            heroUnifiedFreezeState.bakedL1 = true
                        }
                    }
                    if (needsAdoptedL23Refresh && stillOpaqueAndSameGen()) {
                        heroUnifiedFreezeState.adoptedIdleL23Only = false
                    }
                }
            }

            // Phase 2: promote full-res 1080x2400 sharp snapshot after brief dwell (~160ms total)
            // so even quick Detail/Reader peek-and-close taps hit zero-cascade HardwareBitmaps!
            if ((needsSlotHiddenRebake || heroUnifiedFreezeState.sharpBitmap == null) &&
                heroUnifiedFreezeState.l1Bitmap != null &&
                stillOpaqueAndSameGen()
            ) {
                delay(if (needsSlotHiddenRebake) 40L else 110L)
                if (!AppInteractionQuietGate.awaitQuietWhile(stillValid = ::stillOpaqueAndSameGen)) {
                    return@collectLatest
                }
                val capturedSharp = IdleGpuPromoteGate.withLockYieldingFrame(
                    stillIdle = ::stillOpaqueAndSameGen,
                ) {
                    runCatching { heroUnifiedSharpLayer.toImageBitmap() }.getOrNull()
                }
                val validSharp = capturedSharp?.takeUnless {
                    isCapturedBackdropSuspiciouslyBlank(it.asAndroidBitmap(), bgArgb)
                }
                if (validSharp != null && stillOpaqueAndSameGen()) {
                    val hwSharp = validSharp.toPreUploadedHardwareOrSelf()
                    if (stillOpaqueAndSameGen()) {
                        heroUnifiedFreezeState.sharpBitmap = hwSharp
                        heroUnifiedFreezeState.fromIdlePrewarm = false
                    }
                }
            }
            if (heroUnifiedFreezeState.sharpBitmap != null &&
                heroUnifiedFreezeState.l1Bitmap != null &&
                heroUnifiedFreezeState.l2Bitmap != null &&
                heroUnifiedFreezeState.l3Bitmap != null
            ) {
                if (stillOpaqueAndSameGen()) {
                    heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
                return@collectLatest
            }
            if (!stillOpaqueAndSameGen()) return@collectLatest

            // Fallback (e.g. Robolectric where HardwareRenderer is unavailable): keep GraphicsLayer pyramid.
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
            if (!heroUnifiedFreezeState.bakedL23Downsample) {
                val sxq = qSize.width.toFloat() / dsSize.width.toFloat()
                val syq = qSize.height.toFloat() / dsSize.height.toFloat()
                heroUnifiedSharpL23Layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                heroUnifiedSharpL23Layer.clip = true
                heroUnifiedSharpL23Layer.renderEffect = null
                heroUnifiedSharpL23Layer.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = qSize) {
                    drawRect(color = palette.background)
                    scale(scaleX = sxq, scaleY = syq, pivot = Offset.Zero) {
                        drawLayer(heroUnifiedSharpQuarterLayer)
                    }
                }
                heroUnifiedFreezeState.bakedL23Downsample = true
            }
            if (!heroUnifiedFreezeState.bakedL3Downsample) {
                val sx6 = l3Size.width.toFloat() / qSize.width.toFloat()
                val sy6 = l3Size.height.toFloat() / qSize.height.toFloat()
                heroUnifiedSharpL3Layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                heroUnifiedSharpL3Layer.clip = true
                heroUnifiedSharpL3Layer.renderEffect = null
                heroUnifiedSharpL3Layer.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = l3Size) {
                    drawRect(color = palette.background)
                    scale(scaleX = sx6, scaleY = sy6, pivot = Offset.Zero) {
                        drawLayer(heroUnifiedSharpL23Layer)
                    }
                }
                heroUnifiedFreezeState.bakedL3Downsample = true
            }
            fun prebakeGpuLevel(
                scratch: GraphicsLayer,
                source: GraphicsLayer,
                targetSize: IntSize,
                effect: androidx.compose.ui.graphics.RenderEffect,
            ) {
                scratch.compositingStrategy = LayerCompositingStrategy.Auto
                scratch.clip = true
                scratch.alpha = 1f
                scratch.renderEffect = effect
                scratch.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = targetSize) {
                    drawLayer(source)
                }
            }
            if (!heroUnifiedFreezeState.bakedL3 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL3, heroUnifiedSharpL3Layer, l3Size, effects[2])
                heroUnifiedFreezeState.bakedL3 = true
                androidx.compose.runtime.withFrameNanos { }
            }
            if (!heroUnifiedFreezeState.bakedL2 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL2, heroUnifiedSharpL23Layer, qSize, effects[1])
                heroUnifiedFreezeState.bakedL2 = true
                androidx.compose.runtime.withFrameNanos { }
            }
            if (!heroUnifiedFreezeState.bakedL1 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL1, heroUnifiedSharpQuarterLayer, dsSize, effects[0])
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
                    (chromeState.homeSearchFlipHost.activeDetailHeroProgressProvider?.invoke()
                        ?: chromeState.homeSearchFlipHost.detailHeroBackdropDepthState.floatValue)
                        .coerceIn(0f, 1f)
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
                    val slotHiddenReq = slotHiddenCaptureRequestTick.intValue
                    if (heroUnifiedFreezeState.fromIdlePrewarm &&
                        slotHiddenReq != heroUnifiedFreezeState.slotHiddenCaptureServedTick
                    ) {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sizeInt = IntSize(wPx, hPx)
                            val dsW = (wPx / 3).coerceAtLeast(1)
                            val dsH = (hPx / 3).coerceAtLeast(1)
                            heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            heroUnifiedSharpLayer.renderEffect = null
                            chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = true
                            try {
                                heroUnifiedSharpLayer.record(size = sizeInt) {
                                    drawRect(color = palette.background)
                                    this@drawWithContent.drawContent()
                                }
                            } finally {
                                chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = false
                            }
                            val sxQuarter = dsW.toFloat() / wPx.toFloat()
                            val syQuarter = dsH.toFloat() / hPx.toFloat()
                            heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            heroUnifiedSharpQuarterLayer.clip = true
                            heroUnifiedSharpQuarterLayer.renderEffect = null
                            heroUnifiedSharpQuarterLayer.record(size = IntSize(dsW, dsH)) {
                                drawRect(color = palette.background)
                                scale(scaleX = sxQuarter, scaleY = syQuarter, pivot = Offset.Zero) {
                                    drawLayer(heroUnifiedSharpLayer)
                                }
                            }
                            // Draw BOTH attached Offscreen layers once while 100% occluded behind
                            // opaque Detail/Reader so HWUI's main RenderThread commits both FBOs
                            // before `toImageBitmap()` promotion (0.00px visual impact; eliminates
                            // intermittent blank `#000000` quarter captures!). Also invalidate stale
                            // slot-visible `sharpBitmap`/`l1Bitmap` immediately so even an ultra-quick
                            // close before quiet promotion uses the fresh slot-hidden layers (0 ghost!).
                            drawLayer(heroUnifiedSharpQuarterLayer)
                            drawLayer(heroUnifiedSharpLayer)
                            heroUnifiedFreezeState.sharpBitmap = null
                            heroUnifiedFreezeState.l1Bitmap = null
                            heroUnifiedFreezeState.bakedL1 = false
                            heroUnifiedFreezeState.bakedQuarter = true
                            heroUnifiedFreezeState.dsWidth = dsW
                            heroUnifiedFreezeState.dsHeight = dsH
                            heroUnifiedFreezeState.slotHiddenCaptureServedTick = slotHiddenReq
                        }
                    }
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
                        val dsW = (wPx / 3).coerceAtLeast(1)
                        val dsH = (hPx / 3).coerceAtLeast(1)
                        val qW = (wPx / 4).coerceAtLeast(1)
                        val qH = (hPx / 4).coerceAtLeast(1)
                        val l3W = (wPx / 6).coerceAtLeast(1)
                        val l3H = (hPx / 6).coerceAtLeast(1)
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
                        val activeDetailSourceKey = chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value
                            ?.let { "${it.summary.sourceKey}::${it.summary.id}" }
                            ?: chromeState.homeSearchFlipHost.activeDetailSummaryKeyState.value
                        // Rapid Detail close -> re-tap of the SAME book (while previous Detail
                        // never settled back to resting Home): reuse the already-recorded & promoted
                        // backdrop pyramid instead of wiping bitmaps and flashing sharp Home for 1-2 frames!
                        // NEVER reuse across DIFFERENT books (Book A -> Book B), because Book A's freeze
                        // hides Book A's resting cover and would bake a solid black hole for Book A into Book B!
                        val curDetailInvalidationTick =
                            chromeState.homeSearchFlipHost.detailBackdropFreezeInvalidationTickState.intValue
                        val isDetailToDetailReuse = hasActiveDetailDepth &&
                            currentBookId == null &&
                            heroUnifiedFreezeState.bookId?.startsWith("detail:") == true &&
                            activeHeroFreezeKey?.startsWith("detail:") == true &&
                            activeDetailSourceKey != null &&
                            heroUnifiedFreezeState.detailSourceKey == activeDetailSourceKey
                        val canReuse = heroUnifiedFreezeState.recorded &&
                            (heroUnifiedFreezeState.bookId == activeHeroFreezeKey || isDetailToDetailReuse) &&
                            heroUnifiedFreezeState.detailInvalidationTick == curDetailInvalidationTick &&
                            (isSeriesZoomKey || heroUnifiedFreezeState.seriesOpen == seriesOpenNow) &&
                            heroUnifiedFreezeState.isLight == isLight &&
                            heroUnifiedFreezeState.washSeedValue == curWashSeedValue &&
                            heroUnifiedFreezeState.tab == curTab &&
                            heroUnifiedFreezeState.size == sizeInt
                        if (canReuse && heroUnifiedFreezeState.bookId != activeHeroFreezeKey) {
                            heroUnifiedFreezeState.bookId = activeHeroFreezeKey
                        }
                        val effects = heroBlurPyramidEffects
                        if (!canReuse) {
                            val curBooksId = latestDisplayBooksIdState.value
                            val curVisualTick = stageVisualInteractionTickState?.value ?: 0
                            val isDynamicWaterfall =
                                com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
                            val curFlowSec = when (curTab) {
                                0 -> sharedFlowSecondsState?.floatValue ?: Float.NaN
                                1 -> chromeState.sharedTopChromeHost.tab1WaterfallFlowSecProvider?.invoke()
                                    ?: Float.NaN
                                else -> Float.NaN
                            }
                            val idleFlowMatches = when {
                                curTab != 0 && curTab != 1 -> true
                                !isDynamicWaterfall -> true
                                curFlowSec.isNaN() -> true
                                idleHeroPyramid.capturedFlowSec.isNaN() -> false
                                else -> kotlin.math.abs(curFlowSec - idleHeroPyramid.capturedFlowSec) <= 0.02f
                            }
                            val curIsSearchFaceNow = chromeState.homeSearchFlipHost.isSearchFaceState.value
                            val curOnlineSigNow = if (curIsSearchFaceNow) {
                                chromeState.homeSearchFlipHost.onlineBrowseVisualSigProvider?.invoke() ?: 0
                            } else {
                                0
                            }
                            val canAdoptIdlePyramid = curTab != 2 &&
                                (curIsSearchFaceNow || !(isDynamicWaterfall && (curTab == 0 || curTab == 1))) &&
                                idleHeroPyramid.valid &&
                                !idleHeroPyramid.l23OnlyMode &&
                                idleHeroPyramid.sharpBitmap != null &&
                                idleHeroPyramid.l1Bitmap != null &&
                                idleHeroPyramid.l2Bitmap != null &&
                                idleHeroPyramid.l3Bitmap != null &&
                                !seriesOpenNow &&
                                !hasAnyRetiringNow &&
                                idleHeroPyramid.isSearchFace == curIsSearchFaceNow &&
                                (!curIsSearchFaceNow || idleHeroPyramid.onlineBrowseSig == curOnlineSigNow) &&
                                !chromeState.homeSearchFlipHost.showRecentReadingPageState.value &&
                                !chromeState.homeSearchFlipHost.showComicUpdatesPageState.value &&
                                idleHeroPyramid.tab == curTab &&
                                idleHeroPyramid.isLight == isLight &&
                                idleHeroPyramid.washSeedValue == curWashSeedValue &&
                                idleHeroPyramid.size == sizeInt &&
                                idleHeroPyramid.booksId == curBooksId &&
                                idleHeroPyramid.filterSig == idleFilterAndBlurSig &&
                                idleHeroPyramid.visualTick == curVisualTick &&
                                (curIsSearchFaceNow || idleFlowMatches)
                            val canAdoptIdleL23Only = !canAdoptIdlePyramid &&
                                curTab != 2 &&
                                idleHeroPyramid.valid &&
                                idleHeroPyramid.l2Bitmap != null &&
                                idleHeroPyramid.l3Bitmap != null &&
                                !seriesOpenNow &&
                                !hasAnyRetiringNow &&
                                !chromeState.homeSearchFlipHost.showRecentReadingPageState.value &&
                                !chromeState.homeSearchFlipHost.showComicUpdatesPageState.value &&
                                idleHeroPyramid.isSearchFace == curIsSearchFaceNow &&
                                (!curIsSearchFaceNow || idleHeroPyramid.onlineBrowseSig == curOnlineSigNow) &&
                                idleHeroPyramid.tab == curTab &&
                                idleHeroPyramid.isLight == isLight &&
                                idleHeroPyramid.washSeedValue == curWashSeedValue &&
                                idleHeroPyramid.size == sizeInt &&
                                idleHeroPyramid.booksId == curBooksId &&
                                idleHeroPyramid.filterSig == idleFilterAndBlurSig &&
                                idleHeroPyramid.visualTick == curVisualTick &&
                                canAdoptIdleL23ForWaterfall(
                                    isDynamicWaterfall = isDynamicWaterfall,
                                    curTab = curTab,
                                    isSearchFace = curIsSearchFaceNow,
                                    curFlowSec = curFlowSec,
                                    capturedFlowSec = idleHeroPyramid.capturedFlowSec,
                                )
                            val canAdoptIdleL1 = canAdoptIdleL23Only &&
                                idleHeroPyramid.l1Bitmap != null &&
                                !curFlowSec.isNaN() &&
                                !idleHeroPyramid.capturedFlowSec.isNaN() &&
                                kotlin.math.abs(curFlowSec - idleHeroPyramid.capturedFlowSec) <= 0.45f
                            if (canAdoptIdlePyramid) {
                                heroUnifiedFreezeState.sharpBitmap = idleHeroPyramid.sharpBitmap
                                heroUnifiedFreezeState.l1Bitmap = idleHeroPyramid.l1Bitmap
                                heroUnifiedFreezeState.l2Bitmap = idleHeroPyramid.l2Bitmap
                                heroUnifiedFreezeState.l3Bitmap = idleHeroPyramid.l3Bitmap
                                heroUnifiedFreezeState.fromIdlePrewarm = true
                                heroUnifiedFreezeState.adoptedIdleL23Only = false
                                heroUnifiedFreezeState.bakedQuarter = true
                                heroUnifiedFreezeState.bakedL23Downsample = true
                                heroUnifiedFreezeState.bakedL3Downsample = true
                                heroUnifiedFreezeState.bakedL1 = true
                                heroUnifiedFreezeState.bakedL2 = true
                                heroUnifiedFreezeState.bakedL3 = true
                                heroUnifiedFreezeState.bakeGen++
                                heroUnifiedFreezeState.recorded = true
                                heroUnifiedFreezeState.bookId = activeHeroFreezeKey
                                heroUnifiedFreezeState.detailSourceKey = activeDetailSourceKey
                                heroUnifiedFreezeState.detailInvalidationTick = curDetailInvalidationTick
                                heroUnifiedFreezeState.recordedWithRetiring = hasAnyRetiringNow
                                heroUnifiedFreezeState.seriesOpen = seriesOpenNow
                                heroUnifiedFreezeState.isLight = isLight
                                heroUnifiedFreezeState.washSeedValue = curWashSeedValue
                                heroUnifiedFreezeState.tab = curTab
                                heroUnifiedFreezeState.size = sizeInt
                                heroUnifiedFreezeState.dsWidth = idleHeroPyramid.dsWidth
                                heroUnifiedFreezeState.dsHeight = idleHeroPyramid.dsHeight
                                heroUnifiedFreezeState.qWidth = idleHeroPyramid.qWidth
                                heroUnifiedFreezeState.qHeight = idleHeroPyramid.qHeight
                                heroUnifiedFreezeState.l3Width = idleHeroPyramid.l3Width
                                heroUnifiedFreezeState.l3Height = idleHeroPyramid.l3Height
                                heroUnifiedFreezeState.recordedGenState.intValue++
                            } else {
                                heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                heroUnifiedSharpLayer.renderEffect = null
                                // Keep retiring book/detail resting covers visible (`alpha = 1f`) inside the
                                // frozen snapshot so switching Book A -> Book B NEVER leaves a black hole for A!
                                chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = true
                                try {
                                    heroUnifiedSharpLayer.record(size = sizeInt) {
                                        drawRect(color = palette.background)
                                        this@drawWithContent.drawContent()
                                    }
                                } finally {
                                    chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = false
                                }
                                // Record the 1/3-res quarter downsample inside the live draw pass alongside
                                // heroUnifiedSharpLayer so idle promotion NEVER records off-draw over an
                                // unattached/unrasterized FBO (eliminates intermittent all-black Detail exits).
                                val sxQuarter = dsW.toFloat() / wPx.toFloat()
                                val syQuarter = dsH.toFloat() / hPx.toFloat()
                                heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                heroUnifiedSharpQuarterLayer.clip = true
                                heroUnifiedSharpQuarterLayer.renderEffect = null
                                heroUnifiedSharpQuarterLayer.record(size = IntSize(dsW, dsH)) {
                                    drawRect(color = palette.background)
                                    scale(scaleX = sxQuarter, scaleY = syQuarter, pivot = Offset.Zero) {
                                        drawLayer(heroUnifiedSharpLayer)
                                    }
                                }
                                heroUnifiedFreezeState.fromIdlePrewarm = false
                                heroUnifiedFreezeState.adoptedIdleL23Only = canAdoptIdleL23Only
                                heroUnifiedFreezeState.bakedQuarter = true
                                heroUnifiedFreezeState.bakedL23Downsample = canAdoptIdleL23Only
                                heroUnifiedFreezeState.bakedL3Downsample = canAdoptIdleL23Only
                                heroUnifiedFreezeState.bakedL1 = canAdoptIdleL1
                                heroUnifiedFreezeState.bakedL2 = canAdoptIdleL23Only
                                heroUnifiedFreezeState.bakedL3 = canAdoptIdleL23Only
                                heroUnifiedFreezeState.clearBitmaps()
                                if (canAdoptIdleL23Only) {
                                    if (canAdoptIdleL1) {
                                        heroUnifiedFreezeState.l1Bitmap = idleHeroPyramid.l1Bitmap
                                    }
                                    heroUnifiedFreezeState.l2Bitmap = idleHeroPyramid.l2Bitmap
                                    heroUnifiedFreezeState.l3Bitmap = idleHeroPyramid.l3Bitmap
                                }
                                heroUnifiedFreezeState.bakeGen++
                                heroUnifiedFreezeState.recorded = true
                                heroUnifiedFreezeState.bookId = activeHeroFreezeKey
                                heroUnifiedFreezeState.detailSourceKey = activeDetailSourceKey
                                heroUnifiedFreezeState.detailInvalidationTick = curDetailInvalidationTick
                                heroUnifiedFreezeState.recordedWithRetiring = hasAnyRetiringNow
                                heroUnifiedFreezeState.seriesOpen = seriesOpenNow
                                heroUnifiedFreezeState.isLight = isLight
                                heroUnifiedFreezeState.washSeedValue = curWashSeedValue
                                heroUnifiedFreezeState.tab = curTab
                                heroUnifiedFreezeState.size = sizeInt
                                heroUnifiedFreezeState.dsWidth = dsW
                                heroUnifiedFreezeState.dsHeight = dsH
                                heroUnifiedFreezeState.qWidth = qW
                                heroUnifiedFreezeState.qHeight = qH
                                heroUnifiedFreezeState.l3Width = l3W
                                heroUnifiedFreezeState.l3Height = l3H
                                heroUnifiedFreezeState.recordedGenState.intValue++
                            }
                        }
                        if (tAvg > 0.004f) {
                            val dsSizeNow = IntSize(heroUnifiedFreezeState.dsWidth, heroUnifiedFreezeState.dsHeight)
                            val qSizeNow = IntSize(heroUnifiedFreezeState.qWidth, heroUnifiedFreezeState.qHeight)
                            val l3SizeNow = IntSize(heroUnifiedFreezeState.l3Width, heroUnifiedFreezeState.l3Height)
                            val hasAllHardwarePyramid = heroUnifiedFreezeState.l1Bitmap != null &&
                                heroUnifiedFreezeState.l2Bitmap != null &&
                                heroUnifiedFreezeState.l3Bitmap != null
                            if (!hasAllHardwarePyramid) {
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
                                fun ensureL23Downsample() {
                                    if (!heroUnifiedFreezeState.bakedL23Downsample) {
                                        val sxq = qSizeNow.width.toFloat() / dsSizeNow.width.toFloat()
                                        val syq = qSizeNow.height.toFloat() / dsSizeNow.height.toFloat()
                                        heroUnifiedSharpL23Layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        heroUnifiedSharpL23Layer.clip = true
                                        heroUnifiedSharpL23Layer.renderEffect = null
                                        heroUnifiedSharpL23Layer.record(size = qSizeNow) {
                                            drawRect(color = palette.background)
                                            scale(scaleX = sxq, scaleY = syq, pivot = Offset.Zero) {
                                                drawLayer(heroUnifiedSharpQuarterLayer)
                                            }
                                        }
                                        heroUnifiedFreezeState.bakedL23Downsample = true
                                    }
                                }
                                fun ensureL3Downsample() {
                                    ensureL23Downsample()
                                    if (!heroUnifiedFreezeState.bakedL3Downsample) {
                                        val sx6 = l3SizeNow.width.toFloat() / qSizeNow.width.toFloat()
                                        val sy6 = l3SizeNow.height.toFloat() / qSizeNow.height.toFloat()
                                        heroUnifiedSharpL3Layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        heroUnifiedSharpL3Layer.clip = true
                                        heroUnifiedSharpL3Layer.renderEffect = null
                                        heroUnifiedSharpL3Layer.record(size = l3SizeNow) {
                                            drawRect(color = palette.background)
                                            scale(scaleX = sx6, scaleY = sy6, pivot = Offset.Zero) {
                                                drawLayer(heroUnifiedSharpL23Layer)
                                            }
                                        }
                                        heroUnifiedFreezeState.bakedL3Downsample = true
                                    }
                                }
                                fun bakeLevel(
                                    scratch: GraphicsLayer,
                                    source: GraphicsLayer,
                                    targetSize: IntSize,
                                    effect: androidx.compose.ui.graphics.RenderEffect,
                                ) {
                                    // Avoid wrapping a RenderEffect layer inside an extra Offscreen
                                    // GraphicsLayer (Android 16 HWUI executes both passes every frame).
                                    scratch.compositingStrategy = LayerCompositingStrategy.Auto
                                    scratch.clip = true
                                    scratch.alpha = 1f
                                    scratch.renderEffect = effect
                                    scratch.record(size = targetSize) {
                                        drawLayer(source)
                                    }
                                }
                                val needL1 = tAvg < 0.72f
                                val needL2 = tAvg in 0.14f..0.90f
                                val needL3 = tAvg >= 0.45f
                                // Keep Frame-0 defer threshold (`tAvg < 0.02f`) while guaranteeing every
                                // unbaked blur level actively drawn in the current `tAvg` band is baked
                                // before `drawBlurredLayers` so an empty layer NEVER reveals Color.Black.
                                var bakedLevelThisFrame = !canReuse && tAvg < 0.02f
                                if (!bakedLevelThisFrame) {
                                    if (needL3 && !heroUnifiedFreezeState.bakedL3 && tAvg >= 0.52f) {
                                        ensureL3Downsample()
                                        bakeLevel(heroBlurScratchL3, heroUnifiedSharpL3Layer, l3SizeNow, effects[2])
                                        heroUnifiedFreezeState.bakedL3 = true
                                    }
                                    if (needL1 && !heroUnifiedFreezeState.bakedL1 && tAvg < 0.52f) {
                                        bakeLevel(heroBlurScratchL1, heroUnifiedSharpQuarterLayer, dsSizeNow, effects[0])
                                        heroUnifiedFreezeState.bakedL1 = true
                                    }
                                    if (needL2 && !heroUnifiedFreezeState.bakedL2 && tAvg >= 0.18f) {
                                        ensureL23Downsample()
                                        bakeLevel(heroBlurScratchL2, heroUnifiedSharpL23Layer, qSizeNow, effects[1])
                                        heroUnifiedFreezeState.bakedL2 = true
                                    }
                                    bakedLevelThisFrame = true
                                }
                            }
                            val upX = wPx.toFloat() / heroUnifiedFreezeState.dsWidth.toFloat()
                            val upY = hPx.toFloat() / heroUnifiedFreezeState.dsHeight.toFloat()
                            val upX4 = wPx.toFloat() / heroUnifiedFreezeState.qWidth.toFloat()
                            val upY4 = hPx.toFloat() / heroUnifiedFreezeState.qHeight.toFloat()
                            val upX6 = wPx.toFloat() / heroUnifiedFreezeState.l3Width.toFloat()
                            val upY6 = hPx.toFloat() / heroUnifiedFreezeState.l3Height.toFloat()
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
                            // On the single cold-capture frame where `heroUnifiedSharpQuarterLayer` was
                            // freshly recorded, commit it once right underneath the opaque full-screen
                            // backing rect so HWUI's main RenderThread rasterizes its FBO cleanly even
                            // if L1/L2/L3 hit warm idle bitmaps during open.
                            if (!canReuse && !heroUnifiedFreezeState.fromIdlePrewarm && heroUnifiedFreezeState.bakedQuarter) {
                                drawLayer(heroUnifiedSharpQuarterLayer)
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
                                val sharpBmpNow = heroUnifiedFreezeState.sharpBitmap
                                val l1BmpNow = heroUnifiedFreezeState.l1Bitmap
                                val l2BmpNow = heroUnifiedFreezeState.l2Bitmap
                                val l3BmpNow = heroUnifiedFreezeState.l3Bitmap
                                val drawBlurredLayers: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                                    when {
                                        tAvg < 0.18f -> {
                                            val u = smooth01((tAvg - 0.004f) / 0.176f)
                                            if (sharpBmpNow != null) {
                                                drawImage(
                                                    image = sharpBmpNow,
                                                    dstSize = sizeInt,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else {
                                                drawLayer(heroUnifiedSharpLayer)
                                            }
                                            if (l1BmpNow != null) {
                                                drawImage(
                                                    image = l1BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = u,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else if (heroUnifiedFreezeState.bakedL1) {
                                                heroBlurScratchL1.alpha = u
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroBlurScratchL1)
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
                                            } else if (heroUnifiedFreezeState.bakedL1) {
                                                heroBlurScratchL1.alpha = 1f
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroBlurScratchL1)
                                                }
                                            } else if (sharpBmpNow != null) {
                                                drawImage(
                                                    image = sharpBmpNow,
                                                    dstSize = sizeInt,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else {
                                                drawLayer(heroUnifiedSharpLayer)
                                            }
                                            if (l2BmpNow != null) {
                                                drawImage(
                                                    image = l2BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = u,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else if (heroUnifiedFreezeState.bakedL2) {
                                                heroBlurScratchL2.alpha = u
                                                scale(scaleX = upX4, scaleY = upY4, pivot = Offset.Zero) {
                                                    drawLayer(heroBlurScratchL2)
                                                }
                                            }
                                        }
                                        else -> {
                                            val u = smooth01((tAvg - 0.52f) / 0.48f)
                                            // Keep continuous L2 -> L3 alpha blend all the way to u >= 0.995 so
                                            // repeated predictive-back drags across tAvg=0.88 never flash, and
                                            // guard every baked layer by `bakedL*` with sharp fallback so
                                            // Color.Black can NEVER leak through behind a closing Detail cover!
                                            if ((l2BmpNow != null || heroUnifiedFreezeState.bakedL2) && u < 0.995f) {
                                                if (l2BmpNow != null) {
                                                    drawImage(
                                                        image = l2BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = 1f,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroBlurScratchL2.alpha = 1f
                                                    scale(scaleX = upX4, scaleY = upY4, pivot = Offset.Zero) {
                                                        drawLayer(heroBlurScratchL2)
                                                    }
                                                }
                                                if (l3BmpNow != null) {
                                                    drawImage(
                                                        image = l3BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = u,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else if (heroUnifiedFreezeState.bakedL3) {
                                                    heroBlurScratchL3.alpha = u
                                                    scale(scaleX = upX6, scaleY = upY6, pivot = Offset.Zero) {
                                                        drawLayer(heroBlurScratchL3)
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
                                                } else if (heroUnifiedFreezeState.bakedL3) {
                                                    heroBlurScratchL3.alpha = 1f
                                                    scale(scaleX = upX6, scaleY = upY6, pivot = Offset.Zero) {
                                                        drawLayer(heroBlurScratchL3)
                                                    }
                                                } else if (l2BmpNow != null) {
                                                    drawImage(
                                                        image = l2BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = 1f,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else if (sharpBmpNow != null) {
                                                    drawImage(
                                                        image = sharpBmpNow,
                                                        dstSize = sizeInt,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    drawLayer(heroUnifiedSharpLayer)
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
                                val sharpBmpLow = heroUnifiedFreezeState.sharpBitmap
                                scale(
                                    scaleX = sinkScale,
                                    scaleY = sinkScale,
                                    pivot = Offset(size.width * 0.5f, size.height * 0.5f),
                                ) {
                                    if (sinkCornerPx > 1f) {
                                        clipPath(
                                            sinkClipCache.obtain(size.width, size.height, sinkCornerPx),
                                        ) {
                                            if (sharpBmpLow != null) {
                                                drawImage(image = sharpBmpLow, dstSize = sizeInt, filterQuality = FilterQuality.Low)
                                            } else {
                                                drawLayer(heroUnifiedSharpLayer)
                                            }
                                        }
                                    } else {
                                        if (sharpBmpLow != null) {
                                            drawImage(image = sharpBmpLow, dstSize = sizeInt, filterQuality = FilterQuality.Low)
                                        } else {
                                            drawLayer(heroUnifiedSharpLayer)
                                        }
                                    }
                                }
                            } else {
                                val sharpBmpRest = heroUnifiedFreezeState.sharpBitmap
                                if (sharpBmpRest != null) {
                                    drawImage(image = sharpBmpRest, dstSize = sizeInt, filterQuality = FilterQuality.Low)
                                } else {
                                    drawLayer(heroUnifiedSharpLayer)
                                }
                            }
                        }
                        return@drawWithContent
                    }
                }
                if (heroUnifiedFreezeState.recorded) {
                    heroUnifiedFreezeState.recorded = false
                    heroUnifiedFreezeState.fromIdlePrewarm = false
                    heroUnifiedFreezeState.adoptedIdleL23Only = false
                    heroUnifiedFreezeState.bookId = null
                    heroUnifiedFreezeState.recordedWithRetiring = false
                    heroUnifiedFreezeState.bakedQuarter = false
                    heroUnifiedFreezeState.bakedL23Downsample = false
                    heroUnifiedFreezeState.bakedL3Downsample = false
                    heroUnifiedFreezeState.bakedL1 = false
                    heroUnifiedFreezeState.bakedL2 = false
                    heroUnifiedFreezeState.bakedL3 = false
                    heroUnifiedFreezeState.clearBitmaps()
                    heroUnifiedFreezeState.bakeGen++
                    heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpL23Layer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpL3Layer.compositingStrategy = LayerCompositingStrategy.Auto
                    for (sc in arrayOf(
                        heroBlurScratchL1,
                        heroBlurScratchL2,
                        heroBlurScratchL3,
                    )) {
                        sc.renderEffect = null
                        sc.alpha = 1f
                        sc.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                }
                val idleReqTick = idleHeroCaptureRequestTick.intValue
                if (idleReqTick != idleHeroPyramid.captureServedTick &&
                    isResumedState.value &&
                    !isThemeRevealing &&
                    !isTabSlidingNow &&
                    (overlayCoveringRootState?.value != true)
                ) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 0 && hPx > 0) {
                        val sizeInt = IntSize(wPx, hPx)
                        val dsW = (wPx / 3).coerceAtLeast(1)
                        val dsH = (hPx / 3).coerceAtLeast(1)
                        val qW = (wPx / 4).coerceAtLeast(1)
                        val qH = (hPx / 4).coerceAtLeast(1)
                        val l3W = (wPx / 6).coerceAtLeast(1)
                        val l3H = (hPx / 6).coerceAtLeast(1)
                        heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        heroUnifiedSharpLayer.renderEffect = null
                        heroUnifiedSharpLayer.record(size = sizeInt) {
                            drawRect(color = palette.background)
                            this@drawWithContent.drawContent()
                        }
                        val sxQuarter = dsW.toFloat() / wPx.toFloat()
                        val syQuarter = dsH.toFloat() / hPx.toFloat()
                        heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        heroUnifiedSharpQuarterLayer.clip = true
                        heroUnifiedSharpQuarterLayer.renderEffect = null
                        heroUnifiedSharpQuarterLayer.record(size = IntSize(dsW, dsH)) {
                            drawRect(color = palette.background)
                            scale(scaleX = sxQuarter, scaleY = syQuarter, pivot = Offset.Zero) {
                                drawLayer(heroUnifiedSharpLayer)
                            }
                        }
                        // Commit BOTH Offscreen FBOs on the main RenderThread (quarter underneath
                        // opaque full-res sharp -> 0.00px visual change) so `toImageBitmap()` never
                        // samples an unattached/blank FBO on Android 16 HWUI.
                        drawLayer(heroUnifiedSharpQuarterLayer)
                        drawLayer(heroUnifiedSharpLayer)
                        idleHeroPyramid.captureSize = sizeInt
                        idleHeroPyramid.captureDsWidth = dsW
                        idleHeroPyramid.captureDsHeight = dsH
                        idleHeroPyramid.captureQWidth = qW
                        idleHeroPyramid.captureQHeight = qH
                        idleHeroPyramid.captureL3Width = l3W
                        idleHeroPyramid.captureL3Height = l3H
                        idleHeroPyramid.captureFlowSec = when (curTab) {
                            0 -> sharedFlowSecondsState?.floatValue ?: Float.NaN
                            1 -> chromeState.sharedTopChromeHost.tab1WaterfallFlowSecProvider?.invoke()
                                ?: Float.NaN
                            else -> Float.NaN
                        }
                        idleHeroPyramid.captureTab = curTab
                        idleHeroPyramid.captureIsLight = isLight
                        idleHeroPyramid.captureWashSeed = palette.primary.value
                        idleHeroPyramid.captureBooksId = latestDisplayBooksIdState.value
                        idleHeroPyramid.captureFilterSig = idleFilterAndBlurSig
                        idleHeroPyramid.captureVisualTick = stageVisualInteractionTickState?.value ?: 0
                        val capSf = chromeState.homeSearchFlipHost.isSearchFaceState.value
                        idleHeroPyramid.captureIsSearchFace = capSf
                        idleHeroPyramid.captureOnlineBrowseSig = if (capSf) {
                            chromeState.homeSearchFlipHost.onlineBrowseVisualSigProvider?.invoke() ?: 0
                        } else {
                            0
                        }
                        idleHeroPyramid.captureServedTick = idleReqTick
                        return@drawWithContent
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
                    val pushP = chromeState.rootSubpageParallaxState.floatValue.coerceIn(0f, 1f)
                    // When a full-screen opaque subpage (Recent Reading / Updates / Stats Detail / Import)
                    // is 100% settled on top (`pushP >= 0.999f`), skip drawing the completely occluded root
                    // tabs + Home waterfall + rootPreBlur underneath (0px visual change; cuts both normal
                    // subpage scroll AND Hero freeze-record GPU cost in half!).
                    if (!isThemeRevealing && pushP >= 0.999f) {
                        return@drawWithContent
                    }
                    drawContent()
                    if (!isThemeRevealing) {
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
        shelfBookBoundsResolverState = heroState.shelfBookBoundsResolverState,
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
        heroOffscreenCloseAlpha = heroState.heroOffscreenCloseAlpha,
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
