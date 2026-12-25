package com.squartor.reader

import android.app.Activity
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader as AndroidShader
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.UnifiedStatusBarEdgeVeil
import com.squartor.reader.ui.glass.VITRO_LIGHT_MAIN_DOCK_EXTRA_DP
import com.squartor.reader.ui.glass.VITRO_LIGHT_MINI_DOCK_ONLY_EXTRA_DP
import com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_EASE
import com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_POSITIONS
import com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH
import com.squartor.reader.ui.glass.VITRO_LIGHT_TOP_BAR_EXTRA_DP
import com.squartor.reader.ui.glass.VITRO_LIGHT_WITH_MINI_DOCK_EXTRA_DP
import com.squartor.reader.ui.screens.HomeSearchFlipHost
import com.squartor.reader.ui.screens.StatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.StatsWallFace
import com.squartor.reader.ui.screens.iosSettingsCanvasBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

private data class TabStatusScrimSpec(
    val color: Color,
    val peakAlpha: Float,
    val extraFadeDp: Float,
    val useVitroLightEase: Boolean = false,
)

/**
 * Root-mounted unified status-bar atmospheric edge veil that smoothly cross-fades
 * color, peak alpha, and fade height in draw phase across horizontal tab transitions
 * and Stats 3D wall flips — eliminating hard vertical black/white seams at the status bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainUnifiedStatusBarEdgeVeilHost(
    palette: AppPalette,
    isLight: Boolean,
    tabCoord: TabTransitionCoordinator,
    statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    readerFullyOpaqueState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    sharedTopChromeHost: SharedTopChromeHost? = null,
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost? = null,
    modifier: Modifier = Modifier,
) {
    val topInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val shelfBg = palette.unifiedCanvasBackground
    val settingsBg = iosSettingsCanvasBackground(palette)
    val tab1WaterfallFracState = animateFloatAsState(
        targetValue = if (isLight && sharedTopChromeHost?.tab1WaterfallTopActive == true) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tab1StatusScrimWaterfallFrac",
    )

    fun specForTab(tab: Int): TabStatusScrimSpec = when (tab) {
        0 -> {
            // Tab 0 Front (ReadingNow waterfall) keeps 0f scrim; Tab 0 Back (Discover feed) smoothly
            // activates Vitro iOS 26 `.soft` Light top fade (`0.855f / 92dp` matching bottom Dock fade)
            // inside `rootBackdrop` so top capsules refract softened artwork with zero hard shadow band.
            val flipP = (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            val basePeak = if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.38f
            val activeExtra = if (isLight) VITRO_LIGHT_TOP_BAR_EXTRA_DP else 36f
            TabStatusScrimSpec(
                color = if (isLight) Color.White else DarkCoolEdgeBlack,
                peakAlpha = basePeak * flipP,
                extraFadeDp = lerp(14f, activeExtra, flipP),
                useVitroLightEase = isLight,
            )
        }
        1 -> {
            val wf = if (isLight) {
                (sharedTopChromeHost?.tab1WaterfallTopFracProvider?.invoke() ?: tab1WaterfallFracState.value).coerceIn(0f, 1f)
            } else {
                0f
            }
            val basePeak = if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.38f
            val activeExtra = if (isLight) VITRO_LIGHT_TOP_BAR_EXTRA_DP else 36f
            TabStatusScrimSpec(
                color = if (isLight) shelfBg else DarkCoolEdgeBlack,
                peakAlpha = basePeak * (1f - wf),
                extraFadeDp = lerp(activeExtra, 14f, wf),
                useVitroLightEase = isLight,
            )
        }
        2 -> {
            val flipP = statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            val annAlpha = if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.72f
            val annExtra = if (isLight) VITRO_LIGHT_TOP_BAR_EXTRA_DP else 16f
            val annBg = if (isLight) palette.background else DarkCoolEdgeBlack
            val posterActive = statsAdaptiveChromeHost.hasPosterWallContentState.value ||
                statsAdaptiveChromeHost.statusBarIsLightOverrideState.value == false ||
                statsAdaptiveChromeHost.dockZoneLuminanceState.floatValue >= 0f
            val posterColor = if (posterActive && !isLight) Color.Black else annBg
            val posterAlpha = when {
                !posterActive -> annAlpha
                isLight -> 0f // Plan B: zero edge fog over full-bleed Light PosterWall covers
                else -> 0.45f
            }
            TabStatusScrimSpec(
                color = lerpColor(posterColor, annBg, flipP),
                peakAlpha = lerp(posterAlpha, annAlpha, flipP),
                extraFadeDp = lerp(if (isLight && posterActive) 14f else 24f, annExtra, flipP),
                useVitroLightEase = isLight && (!posterActive || flipP > 0.5f),
            )
        }
        3 -> TabStatusScrimSpec(
            color = if (isLight) settingsBg else DarkCoolEdgeBlack,
            peakAlpha = if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.38f,
            extraFadeDp = if (isLight) 72f else 36f,
            useVitroLightEase = isLight,
        )
        else -> TabStatusScrimSpec(
            color = palette.background,
            peakAlpha = 0f,
            extraFadeDp = 12f,
            useVitroLightEase = false,
        )
    }

    fun resolveCurrentSpec(): TabStatusScrimSpec {
        if (readerFullyOpaqueState.value ||
            showStatsDetailState.value ||
            showImportPageState.value ||
            settingsSubPageOpenState.value
        ) {
            return TabStatusScrimSpec(palette.background, 0f, 12f, false)
        }
        val isTrans = tabCoord.isTransitioningState.value
        val fromTab = tabCoord.fromTabState.intValue
        val toTab = tabCoord.toTabState.intValue
        if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
            val t = if (tabCoord.preparingState.value) 0f else tabCoord.progress.value.coerceIn(0f, 1f)
            val fromSpec = specForTab(fromTab)
            val toSpec = specForTab(toTab)
            val blendedColor = when {
                fromSpec.peakAlpha <= 0.005f -> toSpec.color
                toSpec.peakAlpha <= 0.005f -> fromSpec.color
                else -> lerpColor(fromSpec.color, toSpec.color, t)
            }
            val useVitro = when {
                fromSpec.peakAlpha <= 0.005f -> toSpec.useVitroLightEase
                toSpec.peakAlpha <= 0.005f -> fromSpec.useVitroLightEase
                else -> if (t < 0.5f) fromSpec.useVitroLightEase else toSpec.useVitroLightEase
            }
            return TabStatusScrimSpec(
                color = blendedColor,
                peakAlpha = lerp(fromSpec.peakAlpha, toSpec.peakAlpha, t),
                extraFadeDp = lerp(fromSpec.extraFadeDp, toSpec.extraFadeDp, t),
                useVitroLightEase = useVitro,
            )
        }
        return specForTab(tabCoord.settledTabState.intValue)
    }

    UnifiedStatusBarEdgeVeil(
        topInset = topInset,
        maxExtraFadeDp = 104.dp,
        colorProvider = { resolveCurrentSpec().color },
        peakAlphaProvider = { resolveCurrentSpec().peakAlpha },
        extraFadeDpProvider = { resolveCurrentSpec().extraFadeDp.dp },
        useVitroLightEaseProvider = { resolveCurrentSpec().useVitroLightEase },
        modifier = modifier,
    )
}

/**
 * Apple iOS 26 `scrollEdgeEffectStyle.soft` list-only bottom content dissolve hosted inside
 * `rootBackdrop` beneath `LiquidNavigationDock`:
 * - Softly dissolves scrolling list/grid content (Tab 0 Reading, Tab 1 Shelf, Tab 3 Settings,
 *   and Tab 2 flipped AnnotationsWall) into each tab's exact canvas color so high-contrast book
 *   covers never clash harshly behind Dock icons while keeping vivid color warmth.
 * - Automatically fades to `0f` over Tab 2's full-bleed photo wall (and when Dock is hidden),
 *   drawn strictly in draw phase with a cached gradient brush (0 recompositions, 0 GPU->CPU readbacks).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainListBottomScrollEdgeFadeHost(
    palette: AppPalette,
    isLight: Boolean,
    tabCoord: TabTransitionCoordinator,
    statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    hideDockState: State<Boolean>,
    readerFullyOpaqueState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    homeSearchFlipHost: HomeSearchFlipHost? = null,
    sharedTopChromeHost: SharedTopChromeHost? = null,
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val shelfBg = palette.unifiedCanvasBackground
    val darkCoolEdgeBlack = DarkCoolEdgeBlack
    val settingsBg = iosSettingsCanvasBackground(palette)
    val effectiveChromeHost = sharedTopChromeHost ?: LocalSharedTopChromeHost.current
    val tab1MiniDockFracState = animateFloatAsState(
        targetValue = if (effectiveChromeHost?.tab1MiniDockVisible == true) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "tab1BottomScrollEdgeMiniDockFrac",
    )

    fun specForTab(tab: Int): Pair<Color, Float> = when (tab) {
        // Light Mode aligns 1:1 to Vitro 0.1.0 (`ScrollEdgeNode.kt`) iOS 26 calibrated `.soft` fade
        // (`Strength = 0.855f`, 11-stop `Ease`, `barTop + 46.dp` dynamic Reach covering Main Dock and
        // active Mini-Dock); Dark Mode preserves the deep cool obsidian (#0C0C11 @ 0.96f, 188dp) vignette.
        0 -> (if (isLight) Color.White else darkCoolEdgeBlack) to (if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.96f)
        1 -> (if (isLight) shelfBg else darkCoolEdgeBlack) to (if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.96f)
        2 -> {
            val flipP = statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            val landT = ((flipP - 0.72f) / 0.28f).coerceIn(0f, 1f)
            val smoothLand = landT * landT * (3f - 2f * landT)
            (if (isLight) palette.background else darkCoolEdgeBlack) to lerp(
                0f,
                if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.96f,
                smoothLand,
            )
        }
        3 -> (if (isLight) settingsBg else darkCoolEdgeBlack) to (if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.96f)
        else -> palette.background to 0f
    }

    fun lightExtraDpForTab(tab: Int): Float = when (tab) {
        0 -> {
            val flipP = (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            lerp(VITRO_LIGHT_MAIN_DOCK_EXTRA_DP, VITRO_LIGHT_WITH_MINI_DOCK_EXTRA_DP, flipP)
        }
        1 -> lerp(
            VITRO_LIGHT_MAIN_DOCK_EXTRA_DP,
            VITRO_LIGHT_WITH_MINI_DOCK_EXTRA_DP,
            tab1MiniDockFracState.value.coerceIn(0f, 1f),
        )
        2 -> VITRO_LIGHT_WITH_MINI_DOCK_EXTRA_DP
        else -> VITRO_LIGHT_MAIN_DOCK_EXTRA_DP
    }

    val ditherPaintCache = remember {
        object {
            var color: Color = Color.Unspecified
            var peak: Float = -1f
            var heightPx: Float = -1f
            var topYPx: Float = -1f
            var isLightMode: Boolean? = null
            val paint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
                isDither = true
                style = AndroidPaint.Style.FILL
            }
            val darkPositions: FloatArray = floatArrayOf(0.00f, 0.14f, 0.28f, 0.42f, 0.56f, 0.70f, 0.84f, 0.94f, 1.00f)
            val darkWeights: FloatArray = floatArrayOf(0.00f, 0.08f, 0.24f, 0.48f, 0.72f, 0.88f, 0.96f, 0.99f, 1.00f)
            val lightColors: IntArray = IntArray(VITRO_LIGHT_SCROLL_EDGE_EASE.size)
            val darkColors: IntArray = IntArray(9)
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(bottomInset + 188.dp)
            .drawBehind {
                val isSingleSearchDrill = tabCoord.settledTabState.intValue == 0 &&
                    homeSearchFlipHost?.isSearchFaceState?.value == true &&
                    homeSearchFlipHost.isSingleSearchDrillDownState.value &&
                    !homeSearchFlipHost.showRecentReadingPageState.value &&
                    !homeSearchFlipHost.showComicUpdatesPageState.value
                val effectiveHideDock = hideDockState.value && !isSingleSearchDrill
                if (effectiveHideDock ||
                    readerFullyOpaqueState.value ||
                    showStatsDetailState.value ||
                    showImportPageState.value ||
                    settingsSubPageOpenState.value
                ) {
                    return@drawBehind
                }
                val isTrans = tabCoord.isTransitioningState.value
                val fromTab = tabCoord.fromTabState.intValue
                val toTab = tabCoord.toTabState.intValue
                val transT = if (tabCoord.preparingState.value) 0f else tabCoord.progress.value.coerceIn(0f, 1f)
                val (color, peak) = if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                    val (c0, a0) = specForTab(fromTab)
                    val (c1, a1) = specForTab(toTab)
                    val blended = when {
                        a0 <= 0.005f -> c1
                        a1 <= 0.005f -> c0
                        else -> lerpColor(c0, c1, transT)
                    }
                    blended to lerp(a0, a1, transT)
                } else {
                    specForTab(tabCoord.settledTabState.intValue)
                }
                if (peak <= 0.004f || size.height <= 1f) return@drawBehind
                val activeHeightPx = when {
                    isSingleSearchDrill -> (
                        bottomInset + if (isLight) VITRO_LIGHT_MINI_DOCK_ONLY_EXTRA_DP.dp else 136.dp
                    ).toPx().coerceAtMost(size.height)
                    isLight -> {
                        val extraDp = if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                            lerp(lightExtraDpForTab(fromTab), lightExtraDpForTab(toTab), transT)
                        } else {
                            lightExtraDpForTab(tabCoord.settledTabState.intValue)
                        }
                        (bottomInset + extraDp.dp).toPx().coerceAtMost(size.height)
                    }
                    else -> size.height
                }
                val topY = (size.height - activeHeightPx).coerceAtLeast(0f)
                if (ditherPaintCache.paint.shader == null ||
                    ditherPaintCache.color != color ||
                    ditherPaintCache.isLightMode != isLight ||
                    kotlin.math.abs(ditherPaintCache.peak - peak) >= 0.002f ||
                    kotlin.math.abs(ditherPaintCache.heightPx - activeHeightPx) >= 0.5f ||
                    kotlin.math.abs(ditherPaintCache.topYPx - topY) >= 0.5f
                ) {
                    val activePositions = if (isLight) VITRO_LIGHT_SCROLL_EDGE_POSITIONS else ditherPaintCache.darkPositions
                    val activeWeights = if (isLight) VITRO_LIGHT_SCROLL_EDGE_EASE else ditherPaintCache.darkWeights
                    val activeColors = if (isLight) ditherPaintCache.lightColors else ditherPaintCache.darkColors
                    for (i in activeColors.indices) {
                        activeColors[i] = color.copy(alpha = peak * activeWeights[i]).toArgb()
                    }
                    ditherPaintCache.paint.shader = AndroidLinearGradient(
                        0f,
                        topY,
                        0f,
                        size.height,
                        activeColors,
                        activePositions,
                        AndroidShader.TileMode.CLAMP,
                    )
                    ditherPaintCache.color = color
                    ditherPaintCache.peak = peak
                    ditherPaintCache.heightPx = activeHeightPx
                    ditherPaintCache.topYPx = topY
                    ditherPaintCache.isLightMode = isLight
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, topY, size.width, size.height, ditherPaintCache.paint)
                }
            },
    )
}

/**
 * Pure-JVM deterministic status-bar & navigation-bar light/dark icon polarity resolver:
 * - During horizontal tab slides, switches cleanly ONCE at `transitionProgress >= 0.48f`
 *   (zero Frame-0 IPC spike, zero delayed post-slide flash).
 * - On Tab 2 during 3D PosterWall ↔ AnnotationsWall flips, switches cleanly at the exact
 *   90° edge-on zero-crossing (`wallFlipProgress >= 0.5f`).
 */
internal fun resolveEffectiveStatusBarPolarity(
    settledTab: Int,
    selectedTab: Int,
    isTransitioning: Boolean,
    fromTab: Int,
    toTab: Int,
    transitionProgress: Float,
    isLight: Boolean,
    wallFace: StatsWallFace,
    wallFlipProgress: Float,
    statsStatusBarOverride: Boolean?,
    statsDockOverride: Boolean?,
    isMainOverlayClear: Boolean,
    settingsSubPageOpen: Boolean = false,
    homeSearchFaceActive: Boolean = false,
    tab1WaterfallTopActive: Boolean = false,
    lightWaterfallUsesColorWash: Boolean = true,
    tab0HasWaterfallCovers: Boolean = true,
): Pair<Boolean, Boolean> {
    if (!isMainOverlayClear) {
        return isLight to isLight
    }
    val effectiveTab = if (isTransitioning && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
        if (transitionProgress >= 0.48f) toTab else fromTab
    } else if (settledTab in 0..3) {
        settledTab
    } else {
        selectedTab
    }
    val homeActive = effectiveTab == 0
    val statsActive = effectiveTab == 2
    val statsAnnotationsActive = statsActive &&
        (wallFlipProgress >= 0.5f || (wallFace == StatsWallFace.AnnotationsWall && wallFlipProgress >= 0.5f))
    val topLight = when {
        statsAnnotationsActive -> isLight
        statsActive -> statsStatusBarOverride ?: isLight
        // Tab 0 Online Search face sits on pure unified canvas (dark icons in light mode);
        // Empty first-launch library (0 waterfall covers) sits on pure #FFFFFF / #000000 canvas;
        // Light Color-Wash waterfalls (`duotone`/`tritone`) keep crisp white status icons,
        // while Light Clear Colorless waterfalls (`split`/`cinema`) use dark icons over bright airy covers.
        homeActive && homeSearchFaceActive -> isLight
        homeActive && !tab0HasWaterfallCovers -> isLight
        homeActive -> if (isLight && !lightWaterfallUsesColorWash) true else false
        effectiveTab == 1 && tab1WaterfallTopActive -> if (isLight && !lightWaterfallUsesColorWash) true else false
        else -> isLight
    }
    val botLight = when {
        statsAnnotationsActive -> isLight
        statsActive -> statsDockOverride ?: isLight
        else -> isLight
    }
    return topLight to botLight
}

internal fun shouldRestoreStatusBarsAfterReader(
    activeReaderBookId: String?,
    retainedReaderBookId: String?,
): Boolean = activeReaderBookId == null && retainedReaderBookId == null

/**
 * Coordinates Android system status-bar / navigation-bar light/dark icon polarity (switching
 * cleanly once at the 0.48f horizontal-slide midpoint and 0.50f 3D wall-flip midpoint) and
 * Reader immersive status-bar hide/restore lifecycle.
 */
@Composable
internal fun MainSystemBarsSyncEffects(
    view: View,
    isLight: Boolean,
    statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost? = null,
    sharedTopChromeHost: SharedTopChromeHost? = null,
    tabTransitionCoordinator: TabTransitionCoordinator,
    selectedTabState: MutableIntState,
    activeReaderBookIdState: State<String?>,
    retainedReaderBookIdState: State<String?>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    @Suppress("UNUSED_PARAMETER") shelfSeriesSheetOpenState: State<Boolean>,
    @Suppress("UNUSED_PARAMETER") shelfSeriesSheetRenderedState: State<Boolean>,
    @Suppress("UNUSED_PARAMETER") hideDockState: State<Boolean>,
    readerExpandSettledState: State<Boolean>,
    readerContentReveal: androidx.compose.animation.core.Animatable<Float, *>,
    lightWaterfallUsesColorWash: Boolean = true,
) {
    val isTabPagerTransitioningState = tabTransitionCoordinator.isTransitioningState
    val latestLightWaterfallUsesColorWash = androidx.compose.runtime.rememberUpdatedState(lightWaterfallUsesColorWash)
    // Switch WindowInsetsController light/dark bar polarity cleanly ONCE at the 0.48f slide midpoint
    // (and 0.50f Stats / Home 3D flip crossing), avoiding both Frame-0 IPC spikes and post-slide flashes.
    LaunchedEffect(view, isLight, lightWaterfallUsesColorWash, statsAdaptiveChromeHost, homeSearchFlipHost, sharedTopChromeHost, tabTransitionCoordinator) {
        var appliedTop: Boolean? = null
        var appliedBot: Boolean? = null
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            // 最近阅读 / 追更更新全屏页位于纯画布之上（无封面瀑布墙），状态栏图标必须跟随主题极性（浅色模式深色图标）
            val isMainOverlayClear = activeReaderBookIdState.value == null &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                homeSearchFlipHost?.showRecentReadingPageState?.value != true &&
                homeSearchFlipHost?.showComicUpdatesPageState?.value != true &&
                (homeSearchFlipHost?.activeDetailOverlayCountState?.intValue ?: 0) == 0
            val transProgress = if (tabTransitionCoordinator.preparingState.value) {
                0f
            } else {
                tabTransitionCoordinator.progress.value
            }
            val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            val homeSearchActive = homeSearchFlipHost != null &&
                (homeFlipT >= 0.5f || (homeSearchFlipHost.isSearchFaceState.value && homeFlipT >= 0.5f))
            resolveEffectiveStatusBarPolarity(
                settledTab = tabTransitionCoordinator.settledTabState.intValue,
                selectedTab = selectedTabState.intValue,
                isTransitioning = isTrans,
                fromTab = tabTransitionCoordinator.fromTabState.intValue,
                toTab = tabTransitionCoordinator.toTabState.intValue,
                transitionProgress = transProgress,
                isLight = isLight,
                wallFace = statsAdaptiveChromeHost.wallFaceState.value,
                wallFlipProgress = statsAdaptiveChromeHost.wallFlipProgressState.floatValue,
                statsStatusBarOverride = statsAdaptiveChromeHost.statusBarIsLightOverrideState.value,
                statsDockOverride = statsAdaptiveChromeHost.dockIsLightOverrideState.value,
                isMainOverlayClear = isMainOverlayClear,
                settingsSubPageOpen = settingsSubPageOpenState.value,
                homeSearchFaceActive = homeSearchActive,
                tab1WaterfallTopActive = sharedTopChromeHost?.tab1WaterfallTopActive == true,
                lightWaterfallUsesColorWash = latestLightWaterfallUsesColorWash.value,
                tab0HasWaterfallCovers = sharedTopChromeHost?.tab0HasWaterfallCovers ?: true,
            )
        }.distinctUntilChanged().collectLatest { (topLight, botLight) ->
            if (appliedTop == topLight && appliedBot == botLight) return@collectLatest
            // Wait cleanly until active tab slide or 3D wall flip settles before invoking
            // WindowInsetsController IPC (prevents mid-flight relayoutWindow + dispatchApplyInsets
            // stalls AND guarantees the final settled polarity is NEVER dropped!).
            val isAnimBusyNow = {
                isTabPagerTransitioningState.value ||
                    (statsAdaptiveChromeHost.wallFlipProgressState.floatValue in 0.005f..0.995f) ||
                    ((homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f) in 0.005f..0.995f)
            }
            if (isAnimBusyNow()) {
                snapshotFlow { isAnimBusyNow() }.first { !it }
            }
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = topLight
                controller.isAppearanceLightNavigationBars = botLight
                appliedTop = topLight
                appliedBot = botLight
            }
        }
    }

    LaunchedEffect(isLight) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        window.decorView.setBackgroundColor(if (isLight) 0xFFF5F5F7.toInt() else 0xFF0A0B0F.toInt())
    }

    val wantImmersiveStatusBarsState = remember {
        derivedStateOf {
            activeReaderBookIdState.value != null &&
                readerExpandSettledState.value &&
                readerContentReveal.value >= 0.99f
        }
    }
    val isUiSettledForStatusBarRestoreState = remember {
        derivedStateOf {
            // Restore system status bars as soon as the immersive Reader has completely closed,
            // including when returning to full-screen subpages (RecentReading, Updates, StatsDetail,
            // Expanded Search, Series Sheet, Settings Subpages) where `hideDockState` remains true.
            shouldRestoreStatusBarsAfterReader(
                activeReaderBookId = activeReaderBookIdState.value,
                retainedReaderBookId = retainedReaderBookIdState.value,
            )
        }
    }
    var didHideStatusBars by remember(view) { mutableStateOf(false) }
    LaunchedEffect(view) {
        snapshotFlow {
            wantImmersiveStatusBarsState.value to isUiSettledForStatusBarRestoreState.value
        }.collectLatest { (wantImmersive, uiSettledForRestore) ->
            val window = (view.context as? Activity)?.window ?: return@collectLatest
            val controller = WindowCompat.getInsetsController(window, view)
            if (wantImmersive && !didHideStatusBars) {
                delay(550L)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.statusBars())
                didHideStatusBars = true
            } else if (!wantImmersive && didHideStatusBars && uiSettledForRestore) {
                delay(340L)
                controller.show(WindowInsetsCompat.Type.statusBars())
                didHideStatusBars = false
            }
        }
    }
    DisposableEffect(view) {
        onDispose {
            if (didHideStatusBars) {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.statusBars())
                }
                didHideStatusBars = false
            }
        }
    }
}
