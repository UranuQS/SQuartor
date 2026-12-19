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
            // activates the canonical StatusBarEdgeVeil (36dp) as the Sheet Deck rises.
            val flipP = (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            val basePeak = if (isLight) 0.42f else 0.38f
            TabStatusScrimSpec(
                color = if (isLight) shelfBg else DarkCoolEdgeBlack,
                peakAlpha = basePeak * flipP,
                extraFadeDp = lerp(14f, 36f, flipP),
            )
        }
        1 -> {
            val wf = if (isLight) {
                (sharedTopChromeHost?.tab1WaterfallTopFracProvider?.invoke() ?: tab1WaterfallFracState.value).coerceIn(0f, 1f)
            } else {
                0f
            }
            val basePeak = if (isLight) 0.42f else 0.38f
            TabStatusScrimSpec(
                color = if (isLight) shelfBg else DarkCoolEdgeBlack,
                peakAlpha = basePeak * (1f - wf),
                extraFadeDp = lerp(36f, 14f, wf),
            )
        }
        2 -> {
            val flipP = statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            val annAlpha = if (isLight) 0.78f else 0.72f
            val annBg = if (isLight) palette.background else DarkCoolEdgeBlack
            val posterActive = statsAdaptiveChromeHost.statusBarIsLightOverrideState.value == false ||
                statsAdaptiveChromeHost.dockZoneLuminanceState.floatValue >= 0f
            val posterColor = if (posterActive) Color.Black else annBg
            val posterAlpha = if (posterActive) 0.45f else annAlpha
            TabStatusScrimSpec(
                color = lerpColor(posterColor, annBg, flipP),
                peakAlpha = lerp(posterAlpha, annAlpha, flipP),
                extraFadeDp = lerp(24f, 16f, flipP),
            )
        }
        3 -> TabStatusScrimSpec(
            color = iosSettingsCanvasBackground(palette),
            peakAlpha = 0f,
            extraFadeDp = 12f,
        )
        else -> TabStatusScrimSpec(
            color = palette.background,
            peakAlpha = 0f,
            extraFadeDp = 12f,
        )
    }

    fun resolveCurrentSpec(): TabStatusScrimSpec {
        if (readerFullyOpaqueState.value ||
            showStatsDetailState.value ||
            showImportPageState.value ||
            settingsSubPageOpenState.value
        ) {
            return TabStatusScrimSpec(palette.background, 0f, 12f)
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
            return TabStatusScrimSpec(
                color = blendedColor,
                peakAlpha = lerp(fromSpec.peakAlpha, toSpec.peakAlpha, t),
                extraFadeDp = lerp(fromSpec.extraFadeDp, toSpec.extraFadeDp, t),
            )
        }
        return specForTab(tabCoord.settledTabState.intValue)
    }

    UnifiedStatusBarEdgeVeil(
        topInset = topInset,
        maxExtraFadeDp = 48.dp,
        colorProvider = { resolveCurrentSpec().color },
        peakAlphaProvider = { resolveCurrentSpec().peakAlpha },
        extraFadeDpProvider = { resolveCurrentSpec().extraFadeDp.dp },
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
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val shelfBg = palette.unifiedCanvasBackground
    val darkCoolEdgeBlack = DarkCoolEdgeBlack
    val settingsBg = iosSettingsCanvasBackground(palette)

    fun specForTab(tab: Int): Pair<Color, Float> = when (tab) {
        // Light Mode follows iOS 26 .soft scroll-edge proportions (short 84dp airy fade, peak 0.44f)
        // so book rows above the Dock stay 100% crisp and vivid covers still refract through the glass;
        // Dark Mode preserves the deep cool obsidian (#0C0C11 @ 0.96f, 188dp) vignette untouched.
        0 -> (if (isLight) Color.White else darkCoolEdgeBlack) to (if (isLight) 0.44f else 0.96f)
        1 -> (if (isLight) shelfBg else darkCoolEdgeBlack) to (if (isLight) 0.44f else 0.96f)
        2 -> {
            val flipP = statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            val landT = ((flipP - 0.72f) / 0.28f).coerceIn(0f, 1f)
            val smoothLand = landT * landT * (3f - 2f * landT)
            (if (isLight) palette.background else darkCoolEdgeBlack) to lerp(0f, if (isLight) 0.44f else 0.96f, smoothLand)
        }
        3 -> if (isLight) (settingsBg to 0f) else (darkCoolEdgeBlack to 0.96f)
        else -> palette.background to 0f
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
            val positions: FloatArray = floatArrayOf(0.00f, 0.14f, 0.28f, 0.42f, 0.56f, 0.70f, 0.84f, 0.94f, 1.00f)
            val lightWeights: FloatArray = floatArrayOf(0.00f, 0.02f, 0.06f, 0.14f, 0.26f, 0.44f, 0.66f, 0.86f, 1.00f)
            val darkWeights: FloatArray = floatArrayOf(0.00f, 0.08f, 0.24f, 0.48f, 0.72f, 0.88f, 0.96f, 0.99f, 1.00f)
            val colors: IntArray = IntArray(9)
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
                val (color, peak) = if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                    val t = if (tabCoord.preparingState.value) 0f else tabCoord.progress.value.coerceIn(0f, 1f)
                    val (c0, a0) = specForTab(fromTab)
                    val (c1, a1) = specForTab(toTab)
                    val blended = when {
                        a0 <= 0.005f -> c1
                        a1 <= 0.005f -> c0
                        else -> lerpColor(c0, c1, t)
                    }
                    blended to lerp(a0, a1, t)
                } else {
                    specForTab(tabCoord.settledTabState.intValue)
                }
                if (peak <= 0.004f || size.height <= 1f) return@drawBehind
                val activeHeightPx = when {
                    isSingleSearchDrill -> (bottomInset + if (isLight) 72.dp else 136.dp).toPx().coerceAtMost(size.height)
                    isLight -> (bottomInset + 84.dp).toPx().coerceAtMost(size.height)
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
                    val activeWeights = if (isLight) ditherPaintCache.lightWeights else ditherPaintCache.darkWeights
                    for (i in ditherPaintCache.colors.indices) {
                        ditherPaintCache.colors[i] = color.copy(alpha = peak * activeWeights[i]).toArgb()
                    }
                    ditherPaintCache.paint.shader = AndroidLinearGradient(
                        0f,
                        topY,
                        0f,
                        size.height,
                        ditherPaintCache.colors,
                        ditherPaintCache.positions,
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
        // Tab 0 & Tab 1 Color-Wash waterfalls keep crisp white status icons.
        homeActive && homeSearchFaceActive -> isLight
        homeActive -> false
        effectiveTab == 1 && tab1WaterfallTopActive -> false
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
) {
    val isTabPagerTransitioningState = tabTransitionCoordinator.isTransitioningState
    // Switch WindowInsetsController light/dark bar polarity cleanly ONCE at the 0.48f slide midpoint
    // (and 0.50f Stats / Home 3D flip crossing), avoiding both Frame-0 IPC spikes and post-slide flashes.
    LaunchedEffect(view, isLight, statsAdaptiveChromeHost, homeSearchFlipHost, sharedTopChromeHost, tabTransitionCoordinator) {
        var appliedTop: Boolean? = null
        var appliedBot: Boolean? = null
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            // 最近阅读 / 追更更新全屏页位于纯画布之上（无封面瀑布墙），状态栏图标必须跟随主题极性（浅色模式深色图标）
            val isMainOverlayClear = activeReaderBookIdState.value == null &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                homeSearchFlipHost?.showRecentReadingPageState?.value != true &&
                homeSearchFlipHost?.showComicUpdatesPageState?.value != true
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
