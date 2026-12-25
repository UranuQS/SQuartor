package com.squartor.reader.ui.glass

import android.os.Build
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 底部主 Dock 距屏幕物理底边的统一边距：
 * - 全面屏手势导航（navBarBottom <= 28dp）：严格等于 20.dp，与主 Dock 左右 20.dp 边距 1:1 等距；
 * - 传统三键虚拟导航栏（navBarBottom > 28dp）：自动抬升至 navBarBottom + 8.dp 防止遮挡系统按键。
 */
internal fun computeMainDockBottomDp(navBarBottom: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
    if (navBarBottom <= 28.dp) 20.dp else navBarBottom + 8.dp

/**
 * Resolves the Dock's effective `(darkSurfaceFrac, photoOverlayFrac)` targets.
 */
internal fun resolveDockEffectiveSurfacePolarity(
    appIsLight: Boolean,
    adaptiveSurfaceOverride: Boolean?,
    hasAdaptiveOverrideState: Boolean,
    legacyPhotoOverlayMode: Boolean,
): Pair<Float, Float> {
    val effIsLight = adaptiveSurfaceOverride ?: appIsLight
    val effPhoto = if (hasAdaptiveOverrideState) {
        adaptiveSurfaceOverride == false
    } else {
        legacyPhotoOverlayMode
    }
    return Pair(if (effIsLight) 0f else 1f, if (effPhoto) 1f else 0f)
}

internal fun shouldFreezeDockDuringSlide(
    isRobolectric: Boolean,
    effectiveHidden: Boolean,
    clampedSlide: Float,
    usesFastSinglePassGlass: Boolean,
): Boolean {
    if (isRobolectric || usesFastSinglePassGlass) return false
    // Never freeze during slide-in (`!effectiveHidden`): on Frame 1 of waking up from offscreen,
    // `translationY` is still ~+130dp below the viewport, so recording a freeze layer there locks
    // an off-screen black/opaque fallback snapshot for the entire slide-in animation!
    if (!effectiveHidden) return false
    return clampedSlide > 0.002f && clampedSlide < 0.994f
}

/**
 * 基于 Vitro 0.1.0 (`glassEffectContainer(spacing = 10.dp)` + `glassEffect`) 的 iOS 27 底部液态玻璃导航栏：
 * - 底部主 4-Tab 胶囊与右侧上下文动作圆球同处一个 `glassEffectContainer(spacing = 10.dp)`，随显隐和近距离交互产生液态融合与分离；
 * - 保留 120Hz/144Hz 物理阻尼弹性滑块与跟手 scrub 拖拽、微放大光学折射与色散、分段触感反馈；
 * - 无 Vitro 上下文时优雅退化为 iOS 27 高对比磨砂胶囊。
 */
@Composable
fun LiquidNavigationDock(
    selectedIndex: Int,
    palette: AppPalette,
    hidden: Boolean,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    destinations: List<DockDestination> = defaultDockDestinations,
    contextualAction: DockContextualAction? = null,
    onOffscreenSettledChanged: ((Boolean) -> Unit)? = null,
    backdrop: GlassBackdrop? = null,
    batchMode: Boolean = false,
    batchVariant: DockBatchModeVariant = DockBatchModeVariant.ShelfBooks,
    batchAllSelected: Boolean = false,
    batchHasSelection: Boolean = false,
    batchSingleSelected: Boolean = false,
    batchDeleteArmed: Boolean = false,
    onBatchSelectAll: () -> Unit = {},
    onBatchMoveToShelf: () -> Unit = {},
    onBatchReadingStatus: () -> Unit = {},
    onBatchEditSingleBook: () -> Unit = {},
    onBatchMergeSeries: () -> Unit = {},
    onBatchEditAnnotation: () -> Unit = {},
    onBatchDelete: () -> Unit = {},
    onBatchExit: () -> Unit = {},
    importInProgress: Boolean = false,
    importProgress: Float = 0f,
    importJustCompleted: Boolean = false,
    onCancelImport: (() -> Unit)? = null,
    unmountWhenOffscreen: Boolean = true,
    suspendGlassBlur: Boolean = false,
    suspendBackgroundBlur: Boolean = false,
    selectedIndexState: State<Int>? = null,
    onCenterDestinationCenterXChanged: ((Float) -> Unit)? = null,
    adaptivePhotoOverlayMode: Boolean = false,
    adaptiveSurfaceIsLightOverride: Boolean? = null,
    adaptiveSurfaceOverrideState: State<Boolean?>? = null,
    adaptiveLuminanceState: State<Float>? = null,
    compactMode: Boolean = false,
    onExpandFromCompact: (() -> Unit)? = null,
    settingsAccentPalette: AppPalette? = null,
    shelfAccentPaletteProvider: (() -> AppPalette?)? = null,
    hideContextualActionOnSettingsTab: Boolean = false,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val appIsLight = palette.isLight
    val latestLegacyOverrideState = rememberUpdatedState(adaptiveSurfaceIsLightOverride)
    val latestLegacyPhotoModeState = rememberUpdatedState(adaptivePhotoOverlayMode)
    val initialOverride = remember(adaptiveSurfaceOverrideState) {
        Snapshot.withoutReadObservation { adaptiveSurfaceOverrideState?.value } ?: adaptiveSurfaceIsLightOverride
    }
    val (initialDarkFrac, initialPhotoFrac) = resolveDockEffectiveSurfacePolarity(
        appIsLight = appIsLight,
        adaptiveSurfaceOverride = initialOverride,
        hasAdaptiveOverrideState = adaptiveSurfaceOverrideState != null,
        legacyPhotoOverlayMode = adaptivePhotoOverlayMode,
    )
    val darkSurfaceFracAnim = remember { Animatable(initialDarkFrac) }
    val photoOverlayFracAnim = remember { Animatable(initialPhotoFrac) }
    LaunchedEffect(appIsLight, adaptiveSurfaceOverrideState) {
        snapshotFlow {
            val ov = if (adaptiveSurfaceOverrideState != null) {
                adaptiveSurfaceOverrideState.value
            } else {
                latestLegacyOverrideState.value
            }
            resolveDockEffectiveSurfacePolarity(
                appIsLight = appIsLight,
                adaptiveSurfaceOverride = ov,
                hasAdaptiveOverrideState = adaptiveSurfaceOverrideState != null,
                legacyPhotoOverlayMode = latestLegacyPhotoModeState.value,
            )
        }.distinctUntilChanged().collectLatest { (targetDark, targetPhoto) ->
            coroutineScope {
                if (abs(darkSurfaceFracAnim.value - targetDark) > 0.001f) {
                    launch {
                        darkSurfaceFracAnim.animateTo(
                            targetValue = targetDark,
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        )
                    }
                } else {
                    darkSurfaceFracAnim.snapTo(targetDark)
                }
                if (abs(photoOverlayFracAnim.value - targetPhoto) > 0.001f) {
                    launch {
                        photoOverlayFracAnim.animateTo(
                            targetValue = targetPhoto,
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        )
                    }
                } else {
                    photoOverlayFracAnim.snapTo(targetPhoto)
                }
            }
        }
    }
    val darkSurfaceFracState = darkSurfaceFracAnim.asState()
    val photoOverlayFracState = photoOverlayFracAnim.asState()
    // Smoothly track both the sampled luminance value AND its active presence weight [0f..1f]
    // so entering/leaving Tab 2, switching 周|月|年|全部, or panning bright<->dark covers glides organically
    // with ZERO abrupt Frame-0 snap or mid-transition veil pop!
    val initialValidLum = remember {
        Snapshot.withoutReadObservation { adaptiveLuminanceState?.value ?: -1f }
    }
    val smoothedLuminanceAnim = remember {
        Animatable(if (initialValidLum >= 0f) initialValidLum else 0.42f)
    }
    val hasSmoothedLumInitializedRef = remember { booleanArrayOf(initialValidLum >= 0f) }
    val adaptiveLumWeightAnim = remember {
        Animatable(if (initialValidLum >= 0f) 1f else 0f)
    }
    val dockLumSmoothSpec = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 135f, visibilityThreshold = 0.002f)
    }
    LaunchedEffect(adaptiveLuminanceState) {
        if (adaptiveLuminanceState == null) {
            adaptiveLumWeightAnim.snapTo(0f)
            return@LaunchedEffect
        }
        snapshotFlow { adaptiveLuminanceState.value }.collectLatest { lum ->
            val targetWeight = if (lum >= 0f) 1f else 0f
            coroutineScope {
                if (lum >= 0f) {
                    if (!hasSmoothedLumInitializedRef[0] && adaptiveLumWeightAnim.value <= 0.01f) {
                        hasSmoothedLumInitializedRef[0] = true
                        smoothedLuminanceAnim.snapTo(lum)
                    } else {
                        hasSmoothedLumInitializedRef[0] = true
                        if (abs(smoothedLuminanceAnim.value - lum) > 0.003f) {
                            launch {
                                smoothedLuminanceAnim.animateTo(
                                    targetValue = lum,
                                    animationSpec = dockLumSmoothSpec,
                                )
                            }
                        }
                    }
                }
                if (abs(adaptiveLumWeightAnim.value - targetWeight) > 0.001f) {
                    launch {
                        adaptiveLumWeightAnim.animateTo(
                            targetValue = targetWeight,
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        )
                    }
                } else {
                    adaptiveLumWeightAnim.snapTo(targetWeight)
                }
            }
        }
    }
    val smoothedLuminanceState = smoothedLuminanceAnim.asState()
    val adaptiveLumWeightState = adaptiveLumWeightAnim.asState()
    val vitroBackdrop = backdrop ?: LocalVitroBackdrop.current
    val readingStyle = LocalReadingStyle.current
    val lastIndex = max(0, destinations.size - 1)
    val latestSelectedIndexParam = rememberUpdatedState(selectedIndex)
    val resolvedSelectedIndexState = remember(selectedIndexState) {
        selectedIndexState ?: latestSelectedIndexParam
    }
    val safeSelectedState = remember(lastIndex, resolvedSelectedIndexState) {
        derivedStateOf { resolvedSelectedIndexState.value.coerceIn(0, lastIndex) }
    }
    val currentOnSelected by rememberUpdatedState(onSelected)
    val currentOnOffscreenSettledChanged by rememberUpdatedState(onOffscreenSettledChanged)
    val currentBatchModeState = rememberUpdatedState(batchMode)
    val isSettingsTabState = remember(safeSelectedState) {
        derivedStateOf { !currentBatchModeState.value && safeSelectedState.value == 3 }
    }
    val settingsAccentFracAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { isSettingsTabState.value }) 1f else 0f)
    }
    LaunchedEffect(isSettingsTabState) {
        snapshotFlow { isSettingsTabState.value }.distinctUntilChanged().collectLatest { active ->
            val target = if (active) 1f else 0f
            settingsAccentFracAnim.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
        }
    }
    val settingsAccentFracState = settingsAccentFracAnim.asState()
    val isShelfTabState = remember(safeSelectedState) {
        derivedStateOf { safeSelectedState.value == 1 }
    }
    val shelfAccentFracAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { isShelfTabState.value }) 1f else 0f)
    }
    LaunchedEffect(isShelfTabState) {
        snapshotFlow { isShelfTabState.value }.distinctUntilChanged().collectLatest { active ->
            val target = if (active) 1f else 0f
            shelfAccentFracAnim.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
        }
    }
    val shelfAccentFracState = shelfAccentFracAnim.asState()
    val latestShelfAccentPaletteProvider = rememberUpdatedState(shelfAccentPaletteProvider)
    val resolveEffectiveOrbAccentPalette: () -> AppPalette = remember(
        palette,
        shelfAccentFracState,
    ) {
        {
            val shFrac = shelfAccentFracState.value.coerceIn(0f, 1f)
            val shPalette = latestShelfAccentPaletteProvider.value?.invoke()
            if (shFrac <= 0.001f || shPalette == null) {
                palette
            } else if (shFrac >= 0.999f) {
                shPalette
            } else {
                palette.copy(
                    primary = lerpColor(palette.primary, shPalette.primary, shFrac),
                    primarySoft = lerpColor(palette.primarySoft, shPalette.primarySoft, shFrac),
                )
            }
        }
    }
    val currentBatchMode by currentBatchModeState
    val currentBatchSelectAll by rememberUpdatedState(onBatchSelectAll)
    val currentBatchMoveToShelf by rememberUpdatedState(onBatchMoveToShelf)
    val currentBatchReadingStatus by rememberUpdatedState(onBatchReadingStatus)
    val currentBatchEditSingleBook by rememberUpdatedState(onBatchEditSingleBook)
    val currentBatchMergeSeries by rememberUpdatedState(onBatchMergeSeries)
    val currentBatchEditAnnotation by rememberUpdatedState(onBatchEditAnnotation)
    val currentBatchDelete by rememberUpdatedState(onBatchDelete)
    val currentBatchExit by rememberUpdatedState(onBatchExit)

    // Stats Tab 2 "All" pure showcase mode: smoothly glide Main Dock + contextual `+` orb off-screen
    // while keeping MainStatsMiniDockSlot alive so StatsBottomPeriodCapsule can lower to the bottom edge.
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val statsPureShowcaseHidden by remember(statsAdaptiveChrome, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                safeSelectedState.value == 2 &&
                statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true
        }
    }
    val statsDualWallModeState = remember(statsAdaptiveChrome, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                safeSelectedState.value == 2 &&
                statsAdaptiveChrome != null
        }
    }
    val suppressAddOrbOnStatsTabState = remember(statsAdaptiveChrome, safeSelectedState) {
        derivedStateOf {
            safeSelectedState.value == 2 && statsAdaptiveChrome != null
        }
    }
    val statsAnnotationsFaceState = remember(statsAdaptiveChrome, statsDualWallModeState) {
        derivedStateOf {
            statsDualWallModeState.value &&
                statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
        }
    }
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val shelfScrollToTopModeState = remember(sharedTopChromeHost, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                safeSelectedState.value == 1 &&
                sharedTopChromeHost?.tab1ScrollToTopReady == true
        }
    }
    // iOS 26 scroll compaction on Discover (Tab 0 back face ONLY) & Shelf (Tab 1):
    // never stays compacted when flipping back to the Tab 0 ReadingNow front face!
    val scrollCompactedByFeed by remember(sharedTopChromeHost, safeSelectedState, homeSearchFlipHost) {
        derivedStateOf {
            !currentBatchModeState.value &&
                (
                    (safeSelectedState.value == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true) ||
                        safeSelectedState.value == 1
                    ) &&
                sharedTopChromeHost?.mainDockScrollHidden == true
        }
    }
    val homeSearchModeState = remember(homeSearchFlipHost, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                safeSelectedState.value == 0 &&
                homeSearchFlipHost != null &&
                homeSearchFlipHost.anyOnlineExtensionEnabled
        }
    }
    val hideOrbOnHomeTabState = remember(homeSearchFlipHost, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                safeSelectedState.value == 0 &&
                homeSearchFlipHost != null &&
                !homeSearchFlipHost.anyOnlineExtensionEnabled
        }
    }
    val homeSearchActiveFaceState = remember(homeSearchFlipHost, homeSearchModeState) {
        derivedStateOf {
            homeSearchModeState.value &&
                homeSearchFlipHost?.isSearchFaceState?.value == true
        }
    }
    val effectiveHidden = hidden || statsPureShowcaseHidden
    val effectiveHiddenState = rememberUpdatedState(effectiveHidden)

    // iOS 26 scroll compaction: compacts 4-Tab pill -> single [CurrentTabOrb] when scrolling
    // Discover/Shelf feeds (shrinking BOTH left & right orbs to 44dp to match Mini-Dock height)
    // or when the audiobook mini-bar is active and scrolled down (keeping 62dp height).
    val audiobookCompactState = com.squartor.reader.ui.reader.LocalAudiobookDockCompactState.current
    val latestCompactModeParam = rememberUpdatedState(compactMode)
    val latestOnExpandFromCompact = rememberUpdatedState(onExpandFromCompact)
    val effectiveCompactActive by remember(audiobookCompactState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                !effectiveHiddenState.value &&
                (
                    scrollCompactedByFeed ||
                        latestCompactModeParam.value ||
                        (
                            audiobookCompactState?.isAudiobookMiniVisibleState?.value == true &&
                                audiobookCompactState.isCompactRequestedState.value
                        )
                )
        }
    }
    // Unified Glasmio physical underdamped liquid spring (`response = 0.30s`, `stiffness = (2*PI/0.30)^2 = 438.65`,
    // `damping = 0.72`) so horizontal width, vertical height (`62dp <-> 44dp`), and right orb (`58dp <-> 44dp`)
    // bounce as ONE unified elastic liquid body with genuine ~4% overshoot & elastic settle!
    val compactProgressState = animateFloatAsState(
        targetValue = if (effectiveCompactActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 438.65f,
            visibilityThreshold = 0.0001f,
        ),
        label = "dockAudiobookCompact",
    )
    val feedCompactShrinkActive = scrollCompactedByFeed &&
        !effectiveHidden &&
        audiobookCompactState?.isAudiobookMiniVisibleState?.value != true
    val feedCompactShrinkState = animateFloatAsState(
        targetValue = if (feedCompactShrinkActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 438.65f,
            visibilityThreshold = 0.0001f,
        ),
        label = "dockFeedCompactShrink44",
    )
    // Glasmio dual-clock scroll anticipation hint: 5% live finger-tracking compression before collapse fires.
    val scrollHintAnim = remember { Animatable(0f) }
    LaunchedEffect(sharedTopChromeHost, homeSearchFlipHost) {
        if (sharedTopChromeHost == null) {
            scrollHintAnim.snapTo(0f)
            return@LaunchedEffect
        }
        snapshotFlow {
            val onScrollFeed = (safeSelectedState.value == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true) ||
                safeSelectedState.value == 1
            if (!currentBatchModeState.value && !effectiveHiddenState.value && onScrollFeed) {
                sharedTopChromeHost.mainDockScrollHintState.floatValue to sharedTopChromeHost.mainDockScrollTracking
            } else {
                0f to false
            }
        }.collect { (target, isTracking) ->
            val clampedTarget = target.coerceIn(0f, 1f)
            val response = when {
                clampedTarget <= 0.0001f -> 0.30f
                isTracking -> 0.10f
                else -> 0.50f
            }
            val stiffness = ((2.0 * kotlin.math.PI / response) * (2.0 * kotlin.math.PI / response)).toFloat()
            launch {
                scrollHintAnim.animateTo(
                    targetValue = clampedTarget,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = stiffness,
                        visibilityThreshold = 0.0001f,
                    ),
                )
            }
        }
    }
    LaunchedEffect(audiobookCompactState) {
        if (audiobookCompactState != null) {
            snapshotFlow { compactProgressState.value }.collect { t ->
                audiobookCompactState.compactProgressState.floatValue = t
            }
        }
    }
    DisposableEffect(audiobookCompactState) {
        onDispose {
            if (audiobookCompactState != null) {
                audiobookCompactState.compactProgressState.floatValue = 0f
            }
        }
    }

    val batchProgressState = animateFloatAsState(
        targetValue = if (batchMode) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 438.65f,
            visibilityThreshold = 0.0001f,
        ),
        label = "dockBatchMode",
    )
    // Multi-select condenses the bottom Main Dock + `[ × ]` orb from 62dp -> 44dp (`MINI_DOCK_HEIGHT`)
    // icon-only centered pair, mirroring the 44dp top capsules and Mini-Dock!
    val batchCompactShrinkActive = batchMode && !effectiveHidden
    val batchCompactShrinkState = animateFloatAsState(
        targetValue = if (batchCompactShrinkActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 438.65f,
            visibilityThreshold = 0.0001f,
        ),
        label = "dockBatchCompactShrink44",
    )
    // Retain batch variant & selection state across exit animation so caller state resets
    // never flash Shelf icons or jump pill width while `AnimatedContent(batchMode)` fades out.
    var retainedBatchVariant by remember { mutableStateOf(batchVariant) }
    var retainedBatchAllSelected by remember { mutableStateOf(batchAllSelected) }
    var retainedBatchHasSelection by remember { mutableStateOf(batchHasSelection) }
    var retainedBatchSingleSelected by remember { mutableStateOf(batchSingleSelected) }
    var retainedBatchDeleteArmed by remember { mutableStateOf(batchDeleteArmed) }
    if (batchMode) {
        retainedBatchVariant = batchVariant
        retainedBatchAllSelected = batchAllSelected
        retainedBatchHasSelection = batchHasSelection
        retainedBatchSingleSelected = batchSingleSelected
        retainedBatchDeleteArmed = batchDeleteArmed
    }
    val annotationEditMorphAnim = remember {
        Animatable(if (batchMode && retainedBatchVariant == DockBatchModeVariant.Annotations && batchSingleSelected) 1f else 0f)
    }
    var prevBatchModeForEditMorph by remember { mutableStateOf(batchMode) }
    LaunchedEffect(batchMode, retainedBatchVariant, batchSingleSelected) {
        val target = if (batchMode && retainedBatchVariant == DockBatchModeVariant.Annotations && batchSingleSelected) 1f else 0f
        if (batchMode && !prevBatchModeForEditMorph) {
            annotationEditMorphAnim.snapTo(target)
        } else if (batchMode) {
            if (abs(annotationEditMorphAnim.value - target) > 0.0005f) {
                annotationEditMorphAnim.animateTo(
                    targetValue = target,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = 380f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            }
        }
        prevBatchModeForEditMorph = batchMode
    }
    val annotationEditMorphState = annotationEditMorphAnim.asState()
    val combined44ShrinkState = remember(feedCompactShrinkState, batchCompactShrinkState) {
        derivedStateOf {
            val f = feedCompactShrinkState.value
            val b = batchCompactShrinkState.value
            when {
                f > 0.001f && b > 0.001f -> maxOf(f, b)
                abs(b) >= abs(f) -> b
                else -> f
            }
        }
    }

    val lens = remember { DockSpring(safeSelectedState.value.toFloat()) }
    val lift = remember { DockSpring(0f) }
    val swell = remember { DockSpring(0f) }
    val buoyancy = remember { DockSpring(0f) }
    val stretch = remember { DockSpring(0f) }
    val dropletFlex = remember { GlasmioDropletFlexController() }
    val glow = remember { DockSpring(0f) }
    val glowSpread = remember { DockSpring(0f) }
    val orbGlow = remember { DockSpring(0f) }
    val orbGlowSpread = remember { DockSpring(0f) }
    val liveSlotPitchDpRef = remember { floatArrayOf(70f) }

    val touchState = remember { LiquidDockTouchState() }
    var isDragScrubbing by remember { mutableStateOf(false) }

    LaunchedEffect(batchMode, effectiveCompactActive) {
        if (batchMode || effectiveCompactActive) {
            touchState.pressedIndex = null
            touchState.dropping = false
            touchState.liftRequested = false
            touchState.liftedForSec = 0f
            isDragScrubbing = false
            lift.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
            swell.springTo(0f, pressSpring)
            buoyancy.springTo(0f, pressSpring)
            stretch.springTo(0f, GLASMIO_DRAG_SETTLE_SPRING)
            glow.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
            glowSpread.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
            dropletFlex.reset(lens.value * liveSlotPitchDpRef[0])
        }
    }

    val allowDragDropletLiftState = rememberUpdatedState(true)
    val allowTapDropletLiftState = rememberUpdatedState(RenderPerfLabState.tapLiftsDockDroplet)

    LaunchedEffect(safeSelectedState) {
        snapshotFlow { safeSelectedState.value }.collect { targetIdx ->
            if (touchState.pressedIndex == null && lens.target != targetIdx.toFloat()) {
                if (allowTapDropletLiftState.value) {
                    touchState.dropping = true
                    if (!touchState.liftRequested || lift.value <= 0.01f) {
                        touchState.liftedForSec = 0f
                    }
                    touchState.liftRequested = true
                    lift.springTo(1f, GLASMIO_LENS_LIFT_UP_SPRING)
                } else {
                    touchState.dropping = false
                    touchState.liftRequested = false
                    touchState.liftedForSec = 0f
                    lift.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
                }
                lens.springTo(targetIdx.toFloat(), GLASMIO_MAIN_RESTING_CENTER_SPRING)
            }
        }
    }

    val choreographer = remember { Choreographer.getInstance() }
    val loopState = remember { DockSpringLoopState() }

    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (loopState.lastFrameNanos == 0L) {
                    0.008f
                } else {
                    ((frameTimeNanos - loopState.lastFrameNanos) / 1_000_000_000.0).toFloat()
                }
                loopState.lastFrameNanos = frameTimeNanos

                val slotPitchDp = liveSlotPitchDpRef[0].coerceAtLeast(1f)
                val lensWasMoving = lens.isActive
                lens.step(dt)
                lift.step(dt)
                swell.step(dt)
                buoyancy.step(dt)
                stretch.step(dt)
                glow.step(dt)
                glowSpread.step(dt)
                orbGlow.step(dt)
                orbGlowSpread.step(dt)

                val curLifted = lift.value.coerceIn(0f, 1f)
                val restBaseWDp = slotPitchDp + BAR_PADDING_DP * 2f
                val liftedExtraWDp = (MIN_FOUR_TAB_LENS_BASE_DP - restBaseWDp).coerceAtLeast(0f) * curLifted
                val liveDropletWDp = restBaseWDp + liftedExtraWDp + LENS_GROWTH_X_DP * 2f * curLifted
                val liveDropletHDp = (BAR_HEIGHT_DP - BAR_PADDING_DP * 2f) + LENS_GROWTH_DP * 2f * curLifted
                dropletFlex.step(
                    dt = dt,
                    centerDp = lens.value * slotPitchDp,
                    liveWidthDp = liveDropletWDp,
                    liveHeightDp = liveDropletHDp,
                    isMoving = lensWasMoving || lens.isActive,
                    isTracking = touchState.pressedIndex != null,
                )

                if (touchState.liftRequested) {
                    touchState.liftedForSec = (touchState.liftedForSec + dt).coerceAtMost(GLASMIO_MIN_LIFT_SECONDS)
                }
                if (touchState.dropping && touchState.pressedIndex == null) {
                    val arrivalDp = abs(lens.target - lens.value) * slotPitchDp
                    val dwellMet = !touchState.liftRequested || touchState.liftedForSec >= GLASMIO_MIN_LIFT_SECONDS
                    if (dwellMet && arrivalDp <= GLASMIO_LIFT_ARRIVAL_DP) {
                        touchState.dropping = false
                        touchState.liftRequested = false
                        touchState.liftedForSec = 0f
                        lift.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
                    }
                }

                val anyActive = lens.isActive || lift.isActive || swell.isActive || buoyancy.isActive ||
                    stretch.isActive || dropletFlex.isActive || glow.isActive || glowSpread.isActive ||
                    orbGlow.isActive || orbGlowSpread.isActive ||
                    (touchState.liftRequested && touchState.liftedForSec < GLASMIO_MIN_LIFT_SECONDS) ||
                    (touchState.dropping && (touchState.liftRequested || lift.value > 0.001f))
                if (anyActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopState.running = false
                    loopState.lastFrameNanos = 0L
                }
            }
        }
    }

    val ensureSpringLoop: () -> Unit = remember {
        {
            if (!loopState.running) {
                loopState.running = true
                loopState.lastFrameNanos = 0L
                choreographer.postFrameCallback(frameCallback)
            }
        }
    }

    DisposableEffect(frameCallback) {
        lens.onActive = ensureSpringLoop
        lift.onActive = ensureSpringLoop
        swell.onActive = ensureSpringLoop
        buoyancy.onActive = ensureSpringLoop
        stretch.onActive = ensureSpringLoop
        dropletFlex.onActive = ensureSpringLoop
        glow.onActive = ensureSpringLoop
        glowSpread.onActive = ensureSpringLoop
        orbGlow.onActive = ensureSpringLoop
        orbGlowSpread.onActive = ensureSpringLoop

        if (lens.isActive || lift.isActive || swell.isActive || buoyancy.isActive ||
            stretch.isActive || dropletFlex.isActive || glow.isActive || glowSpread.isActive ||
            orbGlow.isActive || orbGlowSpread.isActive
        ) {
            ensureSpringLoop()
        }

        onDispose {
            loopState.running = false
            loopState.lastFrameNanos = 0L
            choreographer.removeFrameCallback(frameCallback)
            lens.onActive = null
            lift.onActive = null
            swell.onActive = null
            buoyancy.onActive = null
            stretch.onActive = null
            dropletFlex.onActive = null
            glow.onActive = null
            glowSpread.onActive = null
            orbGlow.onActive = null
            orbGlowSpread.onActive = null
        }
    }

    fun performTickHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (!view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun performConfirmHaptic() {
        if (!view.performHapticFeedback(HapticFeedbackConstants.CONFIRM, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    fun performEdgeHaptic() {
        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
    }

    fun performLimitHaptic() {
        view.performHapticFeedback(HapticFeedbackConstants.REJECT)
    }

    // Unified full-app Dock retreat/rise springs (1:1 parity with Reader Hero, Online Detail,
    // Annotations Zoom, and Series Modal: 420f critically damped down, 220f / 0.92 cushioned up).
    val slideProgressState = animateFloatAsState(
        targetValue = if (effectiveHidden) 1f else 0f,
        animationSpec = if (effectiveHidden) {
            com.squartor.reader.ui.theme.SquartorMotion.DockRetreatDown
        } else {
            com.squartor.reader.ui.theme.SquartorMotion.DockRetreatUp
        },
        label = "dockSlide",
    )
    val isSlideVisible by remember {
        derivedStateOf { slideProgressState.value <= 0.05f }
    }
    val currentSuspendGlassBlurState = rememberUpdatedState(suspendGlassBlur)
    val currentSuspendBgBlurState = rememberUpdatedState(suspendBackgroundBlur)
    val isDockGlassSuspended by remember {
        derivedStateOf {
            currentSuspendGlassBlurState.value
        }
    }
    val isBackgroundGlassSuspended by remember {
        derivedStateOf {
            currentSuspendGlassBlurState.value || currentSuspendBgBlurState.value
        }
    }
    val slideSettledOffscreen by remember {
        derivedStateOf { slideProgressState.value >= 0.995f }
    }
    val isOffscreenSettled = effectiveHidden && slideSettledOffscreen
    LaunchedEffect(isOffscreenSettled) {
        currentOnOffscreenSettledChanged?.invoke(isOffscreenSettled)
    }
    DisposableEffect(Unit) {
        onDispose {
            currentOnOffscreenSettledChanged?.invoke(true)
        }
    }

    // Lock Vitro GlassAppearance & Glass material to constant app theme (`appIsLight`) so switching
    // Tab 0/1 <-> Tab 2 NEVER tears down or rebuilds pillGlass/actionGlass GlassNodes or ShaderRenderers!
    // When over Tab 2's full-bleed photo wall (`isLight != appIsLight`), a crisp GPU smoked-frost veil
    // is painted directly inside LiquidDockPillBase & LiquidDockActionOrb under the rim & icons.
    val dockAppearance = if (appIsLight) GlassAppearance.Light else GlassAppearance.Dark
    val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val distortionLevel = readingStyle.glassDistortionLevel.coerceIn(0f, 1f)
    val appDockTint = remember(appIsLight, blurLevel) {
        ios27ChromeTint(
            baseTintAlpha = ios27BaseTintAlpha(blur = blurLevel, isDark = !appIsLight),
            isDark = !appIsLight,
        )
    }
    val rawPillGlass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Chrome,
        isInteractive = false,
        appearanceOverride = dockAppearance,
        tintOverride = appDockTint,
    )
    val preBlurredLayers = LocalPreBlurredVitroLayers.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val dockPreBlurredHolder = remember(vitroBackdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(vitroBackdrop, preBlurredBackdrops)
    }
    val useSinglePassAgslDock = dockPreBlurredHolder != null
    val dockBackdropPreBlurred = remember(vitroBackdrop, preBlurredLayers, dockPreBlurredHolder) {
        dockPreBlurredHolder != null || isBackdropLayerPreBlurred(vitroBackdrop, preBlurredLayers)
    }
    val pillGlass = remember(rawPillGlass, appIsLight, blurLevel, dockBackdropPreBlurred) {
        val base = rawPillGlass.withCleanDockFrostedLook(isLight = appIsLight, blurLevel = blurLevel)
        if (dockBackdropPreBlurred) base.copy(blurRadius = 0.dp) else base
    }
    // 右侧动作圆球与主胶囊采用同一 GlassMaterial 参数（isInteractive 不参与 GlassMaterial 哈希），
    // 确保 Vitro glassEffectContainer 自动合并同组渲染管线并由单层 SDF 同步绘制拉伸投影与融合桥投影。
    val rawActionGlass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Chrome,
        isInteractive = true,
        appearanceOverride = dockAppearance,
        tintOverride = appDockTint,
    )
    val actionGlass = remember(rawActionGlass, appIsLight, blurLevel, dockBackdropPreBlurred) {
        val base = rawActionGlass.withCleanDockFrostedLook(isLight = appIsLight, blurLevel = blurLevel)
        if (dockBackdropPreBlurred) base.copy(blurRadius = 0.dp) else base
    }
    // 落地弹性缩放期间临时关闭 MotionStretch，避免居中的 Layout 尺寸变化触发横向果冻拉伸
    val staticActionGlass = remember(actionGlass) { actionGlass.interactive(false) }
    val pillGlassState = rememberSafeGlassEffectState(active = vitroBackdrop != null)
    val actionInteractionSource = remember { MutableInteractionSource() }
    val actionPressed by actionInteractionSource.collectIsPressedAsState()
    val orbGlowScope = rememberCoroutineScope()
    val orbGlowDownMsRef = remember { longArrayOf(0L) }
    val orbGlowReleaseJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val onOrbPressDown: () -> Unit = {
        if (!effectiveHidden) {
            orbGlowReleaseJobRef[0]?.cancel()
            orbGlowDownMsRef[0] = android.os.SystemClock.uptimeMillis()
            orbGlowSpread.jumpTo(0f)
            orbGlow.springTo(1f, GLASMIO_GLOW_IN_SPRING)
        }
    }
    val onOrbPressUp: () -> Unit = {
        orbGlowReleaseJobRef[0]?.cancel()
        orbGlowReleaseJobRef[0] = orbGlowScope.launch {
            val held = (android.os.SystemClock.uptimeMillis() - orbGlowDownMsRef[0]).coerceAtLeast(0L)
            if (held < 95L && !effectiveHidden) {
                kotlinx.coroutines.delay((95L - held).coerceIn(40L, 95L))
            }
            orbGlow.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
            orbGlowSpread.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
        }
    }
    LaunchedEffect(effectiveHidden) {
        if (effectiveHidden) {
            orbGlowReleaseJobRef[0]?.cancel()
            orbGlow.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
        }
    }

    val pillShape = CircleShape
    val fallbackBorderColor = ios27ContrastBorderColor(palette = palette)

    // 预缓存所有绘制对象，保证 120Hz/144Hz 静止与拖拽期间零 Path / Paint / Brush 分配（已全面迁移至 PrebakedOuterShadow，零 BlurMaskFilter）
    val cachedShadowClipPath = remember { Path() }
    val cachedInactiveClipPath = remember { Path() }
    val cachedActiveClipPath = remember { Path() }
    val cachedPillRimPath = remember { Path() }
    val rimStrokeWidthPx = with(density) { 0.8.dp.toPx() }
    val cachedRimStroke = remember(rimStrokeWidthPx) {
        Stroke(width = rimStrokeWidthPx)
    }
    val lightOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.62f),
            0.36f to Color.Black.copy(alpha = 0.045f),
            1f to Color.Black.copy(alpha = 0.075f),
        )
    }
    val darkBaseOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.08f),
            0.38f to Color.White.copy(alpha = 0.025f),
            1f to Color.White.copy(alpha = 0.045f),
        )
    }
    val darkPhotoOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.14f),
            0.38f to Color.White.copy(alpha = 0.045f),
            1f to Color.White.copy(alpha = 0.08f),
        )
    }
    val cachedUnitGlowBrush = remember {
        Brush.radialGradient(
            0f to Color.White,
            1f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f,
        )
    }

    val resolvedSettingsPalette = settingsAccentPalette ?: palette
    val lightRestCapsuleFill = remember(palette.primary, palette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = palette, blurLevel = blurLevel, isDark = false, isPhotoWall = false)
    }
    val settingsLightRestCapsuleFill = remember(resolvedSettingsPalette.primary, resolvedSettingsPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = resolvedSettingsPalette, blurLevel = blurLevel, isDark = false, isPhotoWall = false)
    }
    val darkPhotoRestCapsuleFill = remember(palette.primary, palette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = palette, blurLevel = blurLevel, isDark = true, isPhotoWall = true)
    }
    val darkBaseRestCapsuleFill = remember(palette.primary, palette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = palette, blurLevel = blurLevel, isDark = true, isPhotoWall = false)
    }
    val settingsDarkBaseRestCapsuleFill = remember(resolvedSettingsPalette.primary, resolvedSettingsPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = resolvedSettingsPalette, blurLevel = blurLevel, isDark = true, isPhotoWall = false)
    }
    val resolveCurrentRestPillColor: () -> Color = remember(
        lightRestCapsuleFill,
        settingsLightRestCapsuleFill,
        darkBaseRestCapsuleFill,
        settingsDarkBaseRestCapsuleFill,
        darkPhotoRestCapsuleFill,
        darkSurfaceFracState,
        photoOverlayFracState,
        settingsAccentFracState,
        shelfAccentFracState,
        blurLevel,
    ) {
        {
            val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
            val photoFrac = photoOverlayFracState.value.coerceIn(0f, 1f)
            val sFrac = settingsAccentFracState.value.coerceIn(0f, 1f)
            val shFrac = shelfAccentFracState.value.coerceIn(0f, 1f)
            val shPalette = if (shFrac > 0.001f) latestShelfAccentPaletteProvider.value?.invoke() else null
            val baseLightRestFill = if (shPalette != null) {
                val shelfLightFill = ios27DockRestingPillColorFor(
                    palette = shPalette,
                    blurLevel = blurLevel,
                    isDark = false,
                    isPhotoWall = false,
                )
                if (shFrac >= 0.999f) shelfLightFill else lerpColor(lightRestCapsuleFill, shelfLightFill, shFrac)
            } else {
                lightRestCapsuleFill
            }
            val baseDarkRestFill = if (shPalette != null) {
                val shelfDarkFill = ios27DockRestingPillColorFor(
                    palette = shPalette,
                    blurLevel = blurLevel,
                    isDark = true,
                    isPhotoWall = false,
                )
                if (shFrac >= 0.999f) shelfDarkFill else lerpColor(darkBaseRestCapsuleFill, shelfDarkFill, shFrac)
            } else {
                darkBaseRestCapsuleFill
            }
            val effLightRestFill = when {
                sFrac <= 0.001f -> baseLightRestFill
                sFrac >= 0.999f -> settingsLightRestCapsuleFill
                else -> lerpColor(baseLightRestFill, settingsLightRestCapsuleFill, sFrac)
            }
            val effDarkBaseRestFill = when {
                sFrac <= 0.001f -> baseDarkRestFill
                sFrac >= 0.999f -> settingsDarkBaseRestCapsuleFill
                else -> lerpColor(baseDarkRestFill, settingsDarkBaseRestCapsuleFill, sFrac)
            }
            val darkRestFill = premulLerpColor(effDarkBaseRestFill, darkPhotoRestCapsuleFill, photoFrac)
            premulLerpColor(effLightRestFill, darkRestFill, darkFrac)
        }
    }

    val importSpinActive = !batchMode && importInProgress
    val importSpinAngle = remember { Animatable(0f) }
    val orbRingProgressAnim = remember { Animatable(0f) }
    val orbRingAlphaAnim = remember { Animatable(0f) }
    var showImportCompletedCheck by remember { mutableStateOf(false) }
    var prevImportInProgress by remember { mutableStateOf(false) }
    val effectiveImportTarget = when {
        batchMode -> 0f
        importJustCompleted -> 1f
        importInProgress -> importProgress.coerceIn(0f, 1f).coerceAtLeast(0.04f)
        else -> 0f
    }
    LaunchedEffect(batchMode, importInProgress, importJustCompleted, effectiveImportTarget) {
        when {
            batchMode -> {
                prevImportInProgress = false
                showImportCompletedCheck = false
                orbRingAlphaAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                )
                orbRingProgressAnim.snapTo(0f)
            }
            importInProgress -> {
                if (!prevImportInProgress) {
                    prevImportInProgress = true
                    showImportCompletedCheck = false
                    orbRingProgressAnim.snapTo(0f)
                }
                launch {
                    orbRingAlphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    )
                }
                orbRingProgressAnim.animateTo(
                    targetValue = maxOf(orbRingProgressAnim.value, effectiveImportTarget),
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                )
            }
            importJustCompleted -> {
                prevImportInProgress = false
                if (orbRingAlphaAnim.value < 0.99f) {
                    launch {
                        orbRingAlphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                        )
                    }
                }
                orbRingProgressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
                showImportCompletedCheck = true
            }
            else -> {
                prevImportInProgress = false
                showImportCompletedCheck = false
                if (orbRingAlphaAnim.value > 0.005f) {
                    orbRingAlphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    )
                }
                orbRingProgressAnim.snapTo(0f)
            }
        }
    }
    val importSpinScale by animateFloatAsState(
        targetValue = if (importSpinActive) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "dockImportSpinScale",
    )
    LaunchedEffect(importSpinActive) {
        if (importSpinActive) {
            // 平缓加速切入适中转速（1440ms/圈），与外圈进度环同步呈现
            importSpinAngle.animateTo(
                targetValue = importSpinAngle.value + 90f,
                animationSpec = tween(durationMillis = 420, easing = CubicBezierEasing(0.35f, 0f, 1f, 1f)),
            )
            while (true) {
                val base = importSpinAngle.value % 360f
                importSpinAngle.snapTo(base)
                importSpinAngle.animateTo(
                    targetValue = base + 360f,
                    animationSpec = tween(durationMillis = 1440, easing = LinearEasing),
                )
            }
        } else {
            val current = importSpinAngle.value
            val remainder = ((current % 90f) + 90f) % 90f
            if (remainder > 0.5f) {
                importSpinAngle.animateTo(
                    targetValue = current + (90f - remainder),
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                )
            }
            importSpinAngle.snapTo(0f)
        }
    }

    var lastAction by remember { mutableStateOf(contextualAction) }
    if (contextualAction != null) {
        lastAction = contextualAction
    }
    val latestContextualActionState = rememberUpdatedState(contextualAction)
    val latestHideOrbOnSettingsState = rememberUpdatedState(hideContextualActionOnSettingsTab)
    val orbVisibleState = remember(isSettingsTabState, hideOrbOnHomeTabState) {
        derivedStateOf {
            currentBatchModeState.value ||
                (latestContextualActionState.value != null &&
                    !(latestHideOrbOnSettingsState.value && isSettingsTabState.value) &&
                    !(latestHideOrbOnSettingsState.value && hideOrbOnHomeTabState.value))
        }
    }
    val orbRevealAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { orbVisibleState.value }) 1f else 0f)
    }
    LaunchedEffect(orbVisibleState) {
        snapshotFlow { orbVisibleState.value }.distinctUntilChanged().collectLatest { visibleNow ->
            val target = if (visibleNow) 1f else 0f
            orbRevealAnim.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 0.94f,
                    stiffness = 680f,
                    visibilityThreshold = 0.008f,
                ),
            )
        }
    }
    val orbRevealState = orbRevealAnim.asState()
    val lastReportedOrbBoundsState = remember(contextualAction?.contentDescription) {
        mutableStateOf<Rect?>(null)
    }

    val dockWindowWidthPx = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1)
    val fallbackDockWidthPx = (dockWindowWidthPx - with(density) { 40.dp.roundToPx() }).coerceAtLeast(1)
    var dockContainerWidthPx by remember { mutableIntStateOf(-1) }
    val dockMeasured = dockContainerWidthPx > 0
    val effectiveDockWidthPx = if (dockMeasured) dockContainerWidthPx else fallbackDockWidthPx

    val maxWidth = with(density) { effectiveDockWidthPx.toDp() }
    val hasContextual = batchMode || contextualAction != null
    val desiredOrbFootprintDp = if (hasContextual) (ORB_SIZE_DP + 8f).dp else 0.dp

    val stretchCompressThresholdPx = with(density) { 5.5.dp.toPx() }
    val isStretchCompressed by remember(stretch, stretchCompressThresholdPx) {
        derivedStateOf { stretch.value > stretchCompressThresholdPx }
    }
    val actionGapDpState = animateDpAsState(
        targetValue = if (isStretchCompressed) 5.dp else 8.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "dockActionGap",
    )

    if (unmountWhenOffscreen && isOffscreenSettled) {
        return
    }
    val suppressOffscreenDraw = !unmountWhenOffscreen && isOffscreenSettled

    val isRobolectricDock = remember { isRobolectricRuntime() }
    val dockSlideFreezeLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val dockSlideFreezeState = remember {
        object {
            var recorded = false
            var recordedKey = 0
            var recordedSize = IntSize.Zero
        }
    }
    DisposableEffect(dockSlideFreezeLayer) {
        onDispose {
            dockSlideFreezeLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
    }
    val dockSlideFreezeBaseKey = remember(
        appIsLight,
        batchMode,
        palette.primary.toArgb(),
        readingStyle.glassBlurLevel,
        hasContextual,
    ) {
        var h = if (appIsLight) 1 else 0
        h = 31 * h + if (batchMode) 1 else 0
        h = 31 * h + palette.primary.toArgb()
        h = 31 * h + (readingStyle.glassBlurLevel * 100f).roundToInt()
        h = 31 * h + if (hasContextual) 1 else 0
        h
    }

    // Lift boolean freeze predicate OUT of drawWithContent so intermediate slideProgressState
    // frames NEVER re-record this Box's DisplayList or force HWUI to re-flush dockSlideFreezeLayer!
    val isDockSlideFrozenState = remember(isRobolectricDock, effectiveHidden, useSinglePassAgslDock) {
        derivedStateOf {
            shouldFreezeDockDuringSlide(
                isRobolectric = isRobolectricDock,
                effectiveHidden = effectiveHidden,
                clampedSlide = slideProgressState.value.coerceIn(0f, 1f),
                usesFastSinglePassGlass = useSinglePassAgslDock,
            )
        }
    }

    val parentDockLiveSlideTick = LocalDockLiveSlideTickProvider.current
    val combinedDockLiveSlideTick = remember(parentDockLiveSlideTick, slideProgressState) {
        { (parentDockLiveSlideTick?.invoke() ?: 0f) + slideProgressState.value.coerceIn(0f, 1f) }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalDockLiveSlideTickProvider provides combinedDockLiveSlideTick,
    ) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { sz ->
                if (sz.width > 0 && dockContainerWidthPx != sz.width) {
                    dockContainerWidthPx = sz.width
                }
            }
            .graphicsLayer {
                val clampedSlide = slideProgressState.value.coerceIn(0f, 1f)
                // Full 132.dp travel strictly clears max dockBottom (32dp) + barHeight (62dp) + outer shadow (18dp),
                // driven purely in GPU RenderNode layer phase (zero per-frame layout/placement invalidation at 185Hz!).
                translationY = (clampedSlide * 132.dp.toPx()) + LENS_OVERFLOW_PAD_DP.dp.toPx()
                val hintScale = 1f - 0.05f * scrollHintAnim.value
                scaleX = hintScale
                scaleY = hintScale
                transformOrigin = TransformOrigin.Center
                if (clampedSlide <= 0.001f) {
                    alpha = 1f
                } else {
                    val rawFade = (1f - ((clampedSlide - 0.12f) / 0.72f).coerceIn(0f, 1f))
                    val smoothFade = rawFade * rawFade * (3f - 2f * rawFade)
                    // Keep alpha >= 0.01f until settled offscreen so Vitro GlassNode.draw() never freezes a stale pane.
                    alpha = smoothFade.coerceAtLeast(0.01f)
                }
                compositingStrategy = if (isDockSlideFrozenState.value) {
                    androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                } else {
                    androidx.compose.ui.graphics.CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                if (suppressOffscreenDraw) {
                    if (dockSlideFreezeState.recorded) {
                        dockSlideFreezeState.recorded = false
                        dockSlideFreezeLayer.compositingStrategy =
                            androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                    }
                    return@drawWithContent
                }
                if (isDockSlideFrozenState.value) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val padPx = 24.dp.roundToPx()
                    val paddedSize = IntSize(wPx + padPx * 2, hPx + padPx * 2)
                    if (wPx > 0 && hPx > 0) {
                        val curFreezeKey = dockSlideFreezeBaseKey * 31 + safeSelectedState.value
                        if (!dockSlideFreezeState.recorded ||
                            dockSlideFreezeState.recordedKey != curFreezeKey ||
                            dockSlideFreezeState.recordedSize != paddedSize
                        ) {
                            dockSlideFreezeLayer.compositingStrategy =
                                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                            val padF = padPx.toFloat()
                            dockSlideFreezeLayer.record(size = paddedSize) {
                                translate(left = padF, top = padF) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            dockSlideFreezeState.recorded = true
                            dockSlideFreezeState.recordedKey = curFreezeKey
                            dockSlideFreezeState.recordedSize = paddedSize
                        }
                        val padF = padPx.toFloat()
                        translate(left = -padF, top = -padF) {
                            drawLayer(dockSlideFreezeLayer)
                        }
                        return@drawWithContent
                    }
                } else if (dockSlideFreezeState.recorded) {
                    dockSlideFreezeState.recorded = false
                    dockSlideFreezeLayer.compositingStrategy =
                        androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                }
                drawContent()
            },
        contentAlignment = Alignment.Center,
    ) {
        val maxWidthState = rememberUpdatedState(maxWidth)
        val minPillWidth = if (hasContextual) 216.dp else 240.dp
        val expandedPillWidthState = remember(minPillWidth, orbRevealState) {
            derivedStateOf {
                val footprintDp = ((ORB_SIZE_DP + 8f) * orbRevealState.value.coerceIn(0f, 1f)).dp
                (maxWidthState.value - footprintDp).coerceAtLeast(minPillWidth)
            }
        }
        SideEffect {
            liveSlotPitchDpRef[0] = ((expandedPillWidthState.value.value - BAR_PADDING_DP * 4f).coerceAtLeast(1f)) /
                max(1, destinations.size)
        }
        val compactOrbWidthState = remember(combined44ShrinkState) {
            derivedStateOf {
                val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw).dp
                    .coerceIn(38.dp, 68.dp)
            }
        }
        val latestBatchVariantState = rememberUpdatedState(retainedBatchVariant)
        val batchTargetPillWidthState = remember(expandedPillWidthState, annotationEditMorphState) {
            derivedStateOf {
                val rawSlots = if (latestBatchVariantState.value == DockBatchModeVariant.Annotations) {
                    2f + annotationEditMorphState.value.coerceIn(0f, 1f)
                } else {
                    5f
                }
                val desiredDp = (rawSlots * DOCK_BATCH_ICON_SLOT_WIDTH_DP + DOCK_BATCH_ROW_HPAD_DP * 2f).dp
                desiredDp.coerceIn(96.dp, expandedPillWidthState.value)
            }
        }
        val animatedPillWidthState = remember(
            expandedPillWidthState,
            compactProgressState,
            compactOrbWidthState,
            batchCompactShrinkState,
            batchTargetPillWidthState,
        ) {
            derivedStateOf {
                val expanded = expandedPillWidthState.value
                val rawBatchT = batchCompactShrinkState.value
                val rawCompactT = compactProgressState.value
                val maxAllowedW = maxWidthState.value + 16.dp
                if (abs(rawBatchT) > 0.0005f && abs(rawBatchT) >= abs(rawCompactT)) {
                    val batchTarget = batchTargetPillWidthState.value
                    val batchW = expanded + (batchTarget - expanded) * rawBatchT
                    batchW.coerceIn(30.dp, maxAllowedW)
                } else if (abs(rawCompactT) > 0.0005f) {
                    val targetCompactW = compactOrbWidthState.value
                    val visualW = expanded + (targetCompactW - expanded) * rawCompactT
                    visualW.coerceIn(30.dp, maxAllowedW)
                } else {
                    expanded
                }
            }
        }
        val barHeightPx = with(density) { BAR_HEIGHT_DP.dp.toPx() }
        val vPadPx = with(density) { LENS_OVERFLOW_PAD_DP.dp.toPx() }
        val padPx = with(density) { BAR_PADDING_DP.dp.toPx() }
        val lensGrowthXPx = with(density) { LENS_GROWTH_X_DP.dp.toPx() }
        val lensGrowthYPx = with(density) { LENS_GROWTH_DP.dp.toPx() }
        val minFourTabLensBasePx = with(density) { MIN_FOUR_TAB_LENS_BASE_DP.dp.toPx() }
        val innerHeightPx = max(1f, barHeightPx - padPx * 2f)
        val trackStartX = padPx * 2f
        val barTopPx = vPadPx
        val barBottomPx = vPadPx + barHeightPx

        val computeLensRectPx = { containerWidthPx: Float ->
            val safeW = max(1f, containerWidthPx)
            val innerSpan = max(1f, safeW - padPx * 4f)
            val pitchPx = innerSpan / max(1, destinations.size)
            val restBaseWidthPx = pitchPx + padPx * 2f
            val curLifted = lift.value.coerceIn(0f, 1.08f)
            // Keep resting selection pill strictly concentric (4dp inset on all 4 sides);
            // expand to wide stadium droplet proportions ONLY while lifted/dragging!
            val liftedExtraBasePx = (minFourTabLensBasePx.coerceAtMost(safeW * 0.36f) - restBaseWidthPx)
                .coerceAtLeast(0f) * curLifted.coerceIn(0f, 1f)
            val curGrowthX = lensGrowthXPx * 2f * curLifted
            val curGrowthY = lensGrowthYPx * 2f * curLifted
            val baseW = restBaseWidthPx + liftedExtraBasePx + curGrowthX
            val baseH = innerHeightPx + curGrowthY
            val curW = baseW * dropletFlex.scaleX
            val curH = baseH * dropletFlex.scaleY
            val driftPx = with(density) { dropletFlex.driftDp.dp.toPx() }
            val rawLeft = trackStartX + (lens.value + 0.5f) * pitchPx - curW / 2f + driftPx
            val restInsetPx = padPx * (1f - curLifted).coerceIn(0f, 1f)
            val edgeHaloPx = lensGrowthXPx * curLifted + abs(driftPx).coerceAtMost(with(density) { 10.dp.toPx() })
            val minLeft = restInsetPx - edgeHaloPx
            val maxLeft = (safeW - curW - restInsetPx + edgeHaloPx).coerceAtLeast(minLeft)
            val curLeft = rawLeft.coerceIn(minLeft, maxLeft)
            val curTop = vPadPx + padPx + (innerHeightPx - curH) / 2f
            Rect(
                left = curLeft,
                top = curTop,
                right = curLeft + curW,
                bottom = curTop + curH,
            )
        }
        val isLensSettledAtRestNow = {
            lift.value.coerceIn(0f, 1.08f) <= 0.005f && abs(lens.value - safeSelectedState.value) <= 0.01f
        }

        val useVitroDroplet = vitroBackdrop != null
        val isLensLiftedState = remember {
            derivedStateOf {
                lift.value > 0.005f &&
                    batchProgressState.value < 0.98f &&
                    compactProgressState.value < 0.05f
            }
        }
        val backdropOverflowDp = 24.dp
        // Always record Dock content inside `dockKyantBackdrop` (zero conditional skip!) and keep both
        // `dockKyantBackdrop.graphicsLayer` and `activeIconsLayer` permanently on `Auto` compositing:
        // skipping `drawContent()` at rest or toggling `compositingStrategy` mid-gesture on HWUI wipes
        // the backing RenderNode buffer to blank transparent across Tab 3 <-> Tab 0/1/2 width transitions!
        val dockKyantBackdrop = rememberLayerBackdrop {
            drawContent()
        }
        val activeIconsLayer = rememberGraphicsLayer()
        val activeIconsCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
        val activeIconsRecordCache = remember { LiquidDockActiveIconsRecordCache() }
        val dockPressScaleProvider: () -> Float = {
            val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
            val livePillHDp = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw).coerceIn(38f, 68f)
            computeGlasmioPressScale(
                widthDp = animatedPillWidthState.value.value,
                heightDp = livePillHDp,
                puff = buoyancy.value,
            )
        }
        val dockActiveIconsBackdrop = remember(activeIconsLayer, activeIconsCoordsState) {
            DockActiveIconsBackdrop(
                layer = activeIconsLayer,
                layerCoordsState = activeIconsCoordsState,
            )
        }
        SideEffect {
            dockActiveIconsBackdrop.contentScaleProvider = dockPressScaleProvider
        }
        val useKyantDockDroplet = useVitroDroplet

        val orbDragX = remember { Animatable(0f) }
        val orbDragY = remember { Animatable(0f) }
        val batchDragX = remember { Animatable(0f) }
        val batchDragY = remember { Animatable(0f) }
        var batchGlowTouchX by remember { mutableFloatStateOf(Float.NaN) }
        val batchDragScope = rememberCoroutineScope()
        val batchPuffReleaseJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
        DisposableEffect(Unit) {
            onDispose {
                batchPuffReleaseJobRef[0]?.cancel()
                batchPuffReleaseJobRef[0] = null
            }
        }
        LaunchedEffect(batchMode) {
            if (!batchMode) {
                batchPuffReleaseJobRef[0]?.cancel()
                batchPuffReleaseJobRef[0] = null
                batchDragX.snapTo(0f)
                batchDragY.snapTo(0f)
                buoyancy.springTo(0f, glasmioPuffReleaseSpring(max(animatedPillWidthState.value.value, BAR_HEIGHT_DP)))
            }
        }
        // 连续平滑接触融合进度（0f = 独立，1f = 完全融合）：仅局部缺口消隐接触弧段，绝不闪烁整圈描边与投影
        val computeFusionContactProgress: Density.() -> Float = {
            val reveal = orbRevealState.value.coerceIn(0f, 1f)
            if (reveal <= 0.005f || compactProgressState.value > 0.01f) {
                0f
            } else {
                val baseGapPx = actionGapDpState.value.toPx() * reveal
                val livePillWDp = animatedPillWidthState.value.value
                val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                val livePillHDp = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw).coerceIn(38f, 68f)
                val pillPuffExpandPx = (computeGlasmioPressScale(livePillWDp, livePillHDp, buoyancy.value) - 1f)
                    .coerceAtLeast(0f) * (livePillWDp * 0.5f).dp.toPx()
                val orbPressExpandPx = if (actionPressed) (ORB_SIZE_DP * 0.5f * 0.20f).dp.toPx() else 0f
                val pullClosePx = stretch.value.coerceAtLeast(0f) +
                    pillPuffExpandPx +
                    orbPressExpandPx +
                    batchDragX.value.coerceAtLeast(0f)
                val currentGapPx = baseGapPx + orbDragX.value - pullClosePx
                val startPx = 7.2.dp.toPx()
                val fullPx = 1.5.dp.toPx()
                val raw = ((startPx - currentGapPx) / (startPx - fullPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val smooth = raw * raw * (3f - 2f * raw)
                val orbPresence = (reveal / 0.22f).coerceIn(0f, 1f)
                (smooth * orbPresence).coerceIn(0f, 1f)
            }
        }

        val dockFusionGeo = remember { DockBatchedGlassGeometry() }
        val fusedDockHolder = if (vitroBackdrop != null && useSinglePassAgslDock) dockPreBlurredHolder else null
        val useFusedAgslDock = fusedDockHolder != null
        val useZeroLayoutOrbMorph = useFusedAgslDock
        if (useZeroLayoutOrbMorph) {
            SideEffect {
                dockFusionGeo.zeroLayoutPillWidthPxProvider = {
                    with(density) { animatedPillWidthState.value.toPx() }
                }
                dockFusionGeo.zeroLayoutPillHeightPxProvider = {
                    with(density) {
                        val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                        (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw)
                            .coerceIn(38f, 68f).dp.toPx()
                    }
                }
                dockFusionGeo.zeroLayoutPillOffsetXPxProvider = {
                    batchDragX.value
                }
                dockFusionGeo.zeroLayoutPillOffsetYPxProvider = {
                    with(density) {
                        val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                        ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                    } + batchDragY.value
                }
                dockFusionGeo.zeroLayoutDockSpanWidthPxProvider = {
                    with(density) { maxWidthState.value.toPx() }
                }
                dockFusionGeo.zeroLayoutStretchPxProvider = { stretch.value }
                dockFusionGeo.zeroLayoutOrbRevealProvider = { orbRevealState.value }
                dockFusionGeo.zeroLayoutOrbGapPxProvider = {
                    with(density) { actionGapDpState.value.toPx() }
                }
                dockFusionGeo.zeroLayoutOrbRadiusScaleProvider = {
                    val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                    1f + (MINI_DOCK_HEIGHT.value / ORB_SIZE_DP - 1f) * shrinkRaw
                }
                dockFusionGeo.zeroLayoutOrbOffsetXPxProvider = { 0f }
                dockFusionGeo.zeroLayoutOrbOffsetYPxProvider = {
                    with(density) {
                        val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                        ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                    }
                }
                dockFusionGeo.zeroLayoutOrbDragProvider = {
                    Offset(orbDragX.value, orbDragY.value)
                }
            }
        } else {
            SideEffect {
                dockFusionGeo.zeroLayoutPillWidthPxProvider = null
                dockFusionGeo.zeroLayoutPillHeightPxProvider = null
                dockFusionGeo.zeroLayoutPillOffsetXPxProvider = null
                dockFusionGeo.zeroLayoutPillOffsetYPxProvider = null
                dockFusionGeo.zeroLayoutDockSpanWidthPxProvider = null
                dockFusionGeo.zeroLayoutStretchPxProvider = null
                dockFusionGeo.zeroLayoutOrbRevealProvider = null
                dockFusionGeo.zeroLayoutOrbGapPxProvider = null
                dockFusionGeo.zeroLayoutOrbRadiusScaleProvider = null
                dockFusionGeo.zeroLayoutOrbOffsetXPxProvider = null
                dockFusionGeo.zeroLayoutOrbOffsetYPxProvider = null
                dockFusionGeo.zeroLayoutOrbDragProvider = null
            }
        }
        val activeAction = contextualAction ?: lastAction

        Box(contentAlignment = Alignment.CenterStart) {
            Box(
                modifier = if (useKyantDockDroplet) {
                    Modifier
                        .layout { measurable, constraints ->
                            val padIntPx = backdropOverflowDp.roundToPx()
                            val expandedMaxW = if (constraints.hasBoundedWidth) {
                                constraints.maxWidth + padIntPx * 2
                            } else {
                                constraints.maxWidth
                            }
                            val placeable = measurable.measure(constraints.copy(maxWidth = expandedMaxW))
                            val reportedW = (placeable.width - padIntPx * 2).coerceAtLeast(0)
                            layout(reportedW, placeable.height) {
                                placeable.placeRelative(-padIntPx, 0)
                            }
                        }
                        .drawBehind {
                            // Keep dockKyantBackdrop freshly recorded while lifted/landing so decaying
                            // BigGlow / puff frames never freeze stale and flash on handoff.
                            if (lift.value > 0.005f) {
                                glow.value
                                buoyancy.value
                                lens.value
                            }
                        }
                        .layerBackdrop(dockKyantBackdrop)
                } else {
                    Modifier
                },
            ) {

        Row(
            modifier = Modifier
                .then(
                    if (useVitroDroplet) Modifier.padding(horizontal = backdropOverflowDp) else Modifier,
                )
                .then(
                    if (vitroBackdrop != null && !useSinglePassAgslDock) {
                        Modifier.glassEffectContainer(spacing = 10.dp)
                    } else if (fusedDockHolder != null) {
                        Modifier.trueRefractionFusedDockGlass(
                            geometry = dockFusionGeo,
                            holder = fusedDockHolder,
                            fusionSpacing = 10.dp,
                            appIsLight = appIsLight,
                            blurLevel = blurLevel,
                            darkSurfaceFracProvider = { darkSurfaceFracState.value },
                            buoyancyProvider = { buoyancy.value },
                            adaptiveVeilProvider = {
                                val df = darkSurfaceFracState.value.coerceIn(0f, 1f)
                                val pf = photoOverlayFracState.value.coerceIn(0f, 1f)
                                val lumWeight = adaptiveLumWeightState.value.coerceIn(0f, 1f)
                                val photoVeilWeight = maxOf(lumWeight, pf)
                                val photoVeil = if (photoVeilWeight > 0.004f) {
                                    val effectiveLum = if (lumWeight > 0.004f) smoothedLuminanceState.value else -1f
                                    val raw = resolveAdaptiveDockVeilColor(
                                        appIsLight = appIsLight,
                                        blurLevel = blurLevel,
                                        darkFrac = df,
                                        luminance = effectiveLum,
                                        lightPhotoFrost = appIsLight,
                                    )
                                    raw.copy(alpha = (raw.alpha * photoVeilWeight).coerceIn(0f, 0.92f))
                                } else {
                                    Color.Transparent
                                }
                                photoVeil
                            },
                            fallbackColorProvider = { resolveAdaptiveDockFallbackBg(darkSurfaceFracState.value) },
                            fallbackBorderColor = fallbackBorderColor,
                            suspended = isBackgroundGlassSuspended,
                            shadowScaleProvider = {
                                if (appIsLight) {
                                    1f + 0.5f * adaptiveLumWeightState.value.coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                            },
                            pressGlowProvider = { pillW, pillH, pillCx, pillCy, orbCx, orbCy, orbHalf ->
                                val pGlow = glow.value.coerceIn(0f, 1f)
                                val oGlow = orbGlow.value.coerceIn(0f, 1f)
                                val df = darkSurfaceFracState.value.coerceIn(0f, 1f)
                                when {
                                    oGlow > pGlow && oGlow > 0.002f && orbHalf > 1f -> {
                                        val orbDiaDp = (orbHalf * 2f) / this.density
                                        val gp = computeGlasmioPressGlowParams(
                                            widthDp = orbDiaDp,
                                            heightDp = orbDiaDp,
                                            glow = oGlow,
                                            dissipation = orbGlowSpread.value,
                                            darkFrac = df,
                                        )
                                        val baseRad = min(orbHalf * 1.5f, 80.dp.toPx())
                                        val r = baseRad * gp.radiusScale
                                        DockAgslPressGlow(
                                            centerX = orbCx,
                                            centerY = orbCy,
                                            radiusX = r,
                                            radiusY = r,
                                            bigOpacity = gp.bigOpacity,
                                            littleOpacity = gp.littleOpacity,
                                            dodgeGain = gp.dodgeGain,
                                            targetMask = 1f,
                                        )
                                    }
                                    pGlow > 0.002f && pillW > 1f && pillH > 1f -> {
                                        val pillWDp = pillW / this.density
                                        val pillHDp = pillH / this.density
                                        val gp = computeGlasmioPressGlowParams(
                                            widthDp = pillWDp,
                                            heightDp = pillHDp,
                                            glow = pGlow,
                                            dissipation = glowSpread.value,
                                            darkFrac = df,
                                        )
                                        val zScale = computeGlasmioPressScale(pillWDp, pillHDp, buoyancy.value)
                                        val rawCenterX = if (batchMode) {
                                            batchGlowTouchX.takeIf { it.isFinite() } ?: (pillW * 0.5f)
                                        } else {
                                            computeLensRectPx(pillW).center.x
                                        }
                                        val liveCenterX = pillCx + (rawCenterX - pillW * 0.5f) * zScale
                                        val baseRad = min(pillH * 0.75f, 80.dp.toPx())
                                        val r = baseRad * gp.radiusScale
                                        DockAgslPressGlow(
                                            centerX = liveCenterX,
                                            centerY = pillCy,
                                            radiusX = r,
                                            radiusY = r,
                                            bigOpacity = gp.bigOpacity,
                                            littleOpacity = gp.littleOpacity,
                                            dodgeGain = gp.dodgeGain,
                                            targetMask = 0f,
                                        )
                                    }
                                    else -> DockAgslPressGlow.None
                                }
                            },
                        )
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            // =====================================================================
            // 1. 底部主 4-Tab 液态玻璃胶囊（严禁对 .glassEffect 节点施加 graphicsLayer 缩放/平移）
            // =====================================================================
            LiquidDockPillBase(
                animatedPillWidthState = animatedPillWidthState,
                fixedFullWidthState = if (useZeroLayoutOrbMorph) maxWidthState else null,
                stretch = stretch,
                swell = swell,
                buoyancy = buoyancy,
                feedCompactShrinkState = combined44ShrinkState,
                slideProgressState = slideProgressState,
                vitroBackdrop = vitroBackdrop,
                dockFusionGeo = if (useFusedAgslDock) dockFusionGeo else null,
                isBackgroundGlassSuspended = isBackgroundGlassSuspended,
                isDockGlassSuspended = isDockGlassSuspended,
                appIsLight = appIsLight,
                blurLevel = blurLevel,
                darkSurfaceFracState = darkSurfaceFracState,
                photoOverlayFracState = photoOverlayFracState,
                adaptiveLuminanceState = smoothedLuminanceState,
                adaptiveLumWeightState = adaptiveLumWeightState,
                pillGlass = pillGlass,
                pillGlassState = pillGlassState,
                pillShape = pillShape,
                fallbackBorderColor = fallbackBorderColor,
                computeFusionContactProgress = computeFusionContactProgress,
                cachedPillRimPath = cachedPillRimPath,
                cachedRimStroke = cachedRimStroke,
                lightOpticalRimBrush = lightOpticalRimBrush,
                darkBaseOpticalRimBrush = darkBaseOpticalRimBrush,
                darkPhotoOpticalRimBrush = darkPhotoOpticalRimBrush,
                rimStrokeWidthPx = rimStrokeWidthPx,
            )

            // Compensating center slot for the compacted GlobalAudiobookMiniBar:
            // pillWidth + centerSpacerWidth == expandedPillWidth at every frame t in [0, 1],
            // keeping left [CurrentTabOrb] anchored at 20.dp and right [+] orb stationary.
            Spacer(
                modifier = Modifier.layout { measurable, _ ->
                    // In zero-layout AGSL mode, LiquidDockPillBase already holds constant maxWidth
                    // so the Row stays fixed with 0 per-frame relayout during compact morph!
                    val t = compactProgressState.value.coerceIn(0f, 1f)
                    val spacerPx = if (useZeroLayoutOrbMorph || t <= 0.0005f) {
                        0
                    } else {
                        ((expandedPillWidthState.value - compactOrbWidthState.value).coerceAtLeast(0.dp).toPx() * t)
                            .roundToInt()
                            .coerceAtLeast(0)
                    }
                    val placeable = measurable.measure(Constraints.fixed(spacerPx, 0))
                    layout(spacerPx, 0) {
                        placeable.placeRelative(0, 0)
                    }
                },
            )

            // =====================================================================
            // 2. 右侧上下文独立动作圆球（非零布局模式随 Row 排列；零布局 AGSL 模式挂载于外层 Box 右端，
            //    彻底根除 0/1/2 <-> 3 切页期间每帧 measureAndLayout / activeIconsLayer 重录风暴！）
            // =====================================================================
            if (!useZeroLayoutOrbMorph && (batchMode || activeAction != null)) {
                LiquidDockActionOrb(
                    palette = palette,
                    hidden = effectiveHidden,
                    isSlideVisible = isSlideVisible,
                    orbVisibleState = orbVisibleState,
                    batchMode = batchMode,
                    batchDeleteArmed = batchDeleteArmed,
                    activeAction = activeAction,
                    unmountWhenOffscreen = unmountWhenOffscreen,
                    orbRevealState = orbRevealState,
                    actionGapDpState = actionGapDpState,
                    slideProgressState = slideProgressState,
                    feedCompactShrinkState = combined44ShrinkState,
                    orbDragX = orbDragX,
                    orbDragY = orbDragY,
                    vitroBackdrop = vitroBackdrop,
                    dockFusionGeo = if (useFusedAgslDock) dockFusionGeo else null,
                    appIsLight = appIsLight,
                    blurLevel = blurLevel,
                    darkSurfaceFracState = darkSurfaceFracState,
                    photoOverlayFracState = photoOverlayFracState,
                    adaptiveLuminanceState = smoothedLuminanceState,
                    adaptiveLumWeightState = adaptiveLumWeightState,
                    isDockGlassSuspended = isDockGlassSuspended,
                    isBackgroundGlassSuspended = isBackgroundGlassSuspended,
                    actionInteractionSource = actionInteractionSource,
                    actionPressed = actionPressed,
                    actionGlass = actionGlass,
                    staticActionGlass = staticActionGlass,
                    fallbackBorderColor = fallbackBorderColor,
                    computeFusionContactProgress = computeFusionContactProgress,
                    cachedRimStroke = cachedRimStroke,
                    lightOpticalRimBrush = lightOpticalRimBrush,
                    darkBaseOpticalRimBrush = darkBaseOpticalRimBrush,
                    darkPhotoOpticalRimBrush = darkPhotoOpticalRimBrush,
                    rimStrokeWidthPx = rimStrokeWidthPx,
                    orbRingAlphaAnim = orbRingAlphaAnim,
                    orbRingProgressAnim = orbRingProgressAnim,
                    showImportCompletedCheck = showImportCompletedCheck,
                    importSpinScale = importSpinScale,
                    importSpinActive = importSpinActive,
                    importSpinAngle = importSpinAngle,
                    onCancelImport = onCancelImport,
                    lastReportedOrbBoundsState = lastReportedOrbBoundsState,
                    performConfirmHaptic = ::performConfirmHaptic,
                    onBatchExit = { currentBatchExit() },
                    onOrbPressDown = onOrbPressDown,
                    onOrbPressUp = onOrbPressUp,
                    statsDualWallModeState = statsDualWallModeState,
                    suppressAddOrbIconState = suppressAddOrbOnStatsTabState,
                    statsAnnotationsFaceState = statsAnnotationsFaceState,
                    statsWallFlipTickState = statsAdaptiveChrome?.wallFlipTickState,
                    onStatsToggleWallFace = if (statsAdaptiveChrome != null) {
                        { statsAdaptiveChrome.toggleWallFace() }
                    } else {
                        null
                    },
                    homeSearchModeState = homeSearchModeState,
                    homeSearchActiveFaceState = homeSearchActiveFaceState,
                    homeSearchFlipTickState = homeSearchFlipHost?.flipTickState,
                    onHomeToggleSearchFace = if (homeSearchFlipHost != null) {
                        { homeSearchFlipHost.toggleSearchFace() }
                    } else {
                        null
                    },
                    shelfScrollToTopModeState = shelfScrollToTopModeState,
                    onShelfScrollToTop = if (sharedTopChromeHost != null) {
                        { sharedTopChromeHost.tab1OnScrollToTop?.invoke() }
                    } else {
                        null
                    },
                    accentPaletteProvider = resolveEffectiveOrbAccentPalette,
                )
            }
        }
            } // close dockSceneBackdrop Box

            // B. 静止选中胶囊隔离在 dockKyantBackdrop 外层，抬起与归位由水滴着色器内 (1 - lift) 连续接管，0 白闪空洞
            LiquidDockRestingPillOverlay(
                animatedPillWidthState = animatedPillWidthState,
                expandedPillWidthState = expandedPillWidthState,
                fixedFullWidthState = if (useZeroLayoutOrbMorph) maxWidthState else null,
                stretch = stretch,
                buoyancy = buoyancy,
                lift = lift,
                glow = glow,
                glowSpread = glowSpread,
                glowAtProvider = { touchState.glowAt },
                batchMode = batchMode,
                batchProgressState = batchProgressState,
                compactProgressState = compactProgressState,
                feedCompactShrinkState = combined44ShrinkState,
                isDockGlassSuspended = isDockGlassSuspended,
                darkSurfaceFracState = darkSurfaceFracState,
                useVitroDroplet = useVitroDroplet,
                restPillColorProvider = resolveCurrentRestPillColor,
                computeLensRectPx = computeLensRectPx,
                cachedShadowClipPath = cachedShadowClipPath,
                cachedUnitGlowBrush = cachedUnitGlowBrush,
            )

            // C. 图标与手势跟手 Scrub 层 / 书架批量选择操作切换层（全程保持恒定容器宽度，
            //    4 个槽位在折叠/展开与 Tab 3 切页期间均由纯 GPU graphicsLayer 驱动吸入与归位，0 measureAndLayout！）
            Box(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val w = if (useZeroLayoutOrbMorph) {
                            maxWidthState.value.roundToPx().coerceAtLeast(1)
                        } else {
                            expandedPillWidthState.value.roundToPx().coerceAtLeast(1)
                        }
                        val h = TOTAL_CONTAINER_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) {
                            placeable.placeRelative(stretch.value.roundToInt(), 0)
                        }
                    },
            ) {
                // Draw-phase ink endpoints (0 Dock recompositions across Tab 0/1/2/3 transitions!)
                val lightActiveTint = remember(palette.primary) {
                    resolveVibrantDockActiveInk(palette.primary, isDark = false)
                }
                val darkActiveTint = remember(palette.primary) {
                    resolveVibrantDockActiveInk(palette.primary, isDark = true)
                }
                val settingsLightActiveTint = remember(resolvedSettingsPalette.primary) {
                    resolveVibrantDockActiveInk(resolvedSettingsPalette.primary, isDark = false)
                }
                val settingsDarkActiveTint = remember(resolvedSettingsPalette.primary) {
                    resolveVibrantDockActiveInk(resolvedSettingsPalette.primary, isDark = true)
                }
                val lightInactiveColor = Color(0xFF14151A)
                val darkInactiveColor = Color(0xFFF2F2F7)
                val batchPalette = if (batchMode && retainedBatchVariant == DockBatchModeVariant.ShelfBooks) {
                    resolveEffectiveOrbAccentPalette()
                } else {
                    palette
                }
                val batchActiveTint = resolveVibrantDockActiveInk(batchPalette.primary, isDark = !appIsLight)
                val batchInactiveColor = if (appIsLight) lightInactiveColor else darkInactiveColor
                val batchDangerTint = if (appIsLight) Color(0xFFDC3545) else Color(0xFFFF6B76)

                val inactiveTintResolver: () -> Color = remember(lightInactiveColor, darkInactiveColor, darkSurfaceFracState) {
                    { lerpColor(lightInactiveColor, darkInactiveColor, resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value)) }
                }
                val activeTintResolver: () -> Color = remember(
                    lightActiveTint,
                    darkActiveTint,
                    settingsLightActiveTint,
                    settingsDarkActiveTint,
                    darkSurfaceFracState,
                    settingsAccentFracState,
                    shelfAccentFracState,
                ) {
                    {
                        val sFrac = settingsAccentFracState.value.coerceIn(0f, 1f)
                        val shFrac = shelfAccentFracState.value.coerceIn(0f, 1f)
                        val shPalette = if (shFrac > 0.001f) latestShelfAccentPaletteProvider.value?.invoke() else null
                        val baseLightTint = if (shPalette != null) {
                            val shelfLightTint = resolveVibrantDockActiveInk(shPalette.primary, isDark = false)
                            if (shFrac >= 0.999f) shelfLightTint else lerpColor(lightActiveTint, shelfLightTint, shFrac)
                        } else {
                            lightActiveTint
                        }
                        val baseDarkTint = if (shPalette != null) {
                            val shelfDarkTint = resolveVibrantDockActiveInk(shPalette.primary, isDark = true)
                            if (shFrac >= 0.999f) shelfDarkTint else lerpColor(darkActiveTint, shelfDarkTint, shFrac)
                        } else {
                            darkActiveTint
                        }
                        val lTint = if (sFrac <= 0.001f) {
                            baseLightTint
                        } else if (sFrac >= 0.999f) {
                            settingsLightActiveTint
                        } else {
                            lerpColor(baseLightTint, settingsLightActiveTint, sFrac)
                        }
                        val dTint = if (sFrac <= 0.001f) {
                            baseDarkTint
                        } else if (sFrac >= 0.999f) {
                            settingsDarkActiveTint
                        } else {
                            lerpColor(baseDarkTint, settingsDarkActiveTint, sFrac)
                        }
                        lerpColor(lTint, dTint, resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value))
                    }
                }
                val inactiveLabelColorProducer = remember(inactiveTintResolver) {
                    ColorProducer { inactiveTintResolver() }
                }
                val activeLabelColorProducer = remember(activeTintResolver) {
                    ColorProducer { activeTintResolver() }
                }
                val baseDockTextStyle = LocalTextStyle.current
                val inactiveLabelStyle = remember(baseDockTextStyle) {
                    baseDockTextStyle.merge(
                        TextStyle(
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
                val activeLabelStyle = remember(baseDockTextStyle) {
                    baseDockTextStyle.merge(
                        TextStyle(
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }

                val pillIconsClipPath = remember { Path() }
                AnimatedContent(
                    targetState = batchMode,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val livePillWDp = animatedPillWidthState.value.value
                            val livePillW = with(density) { livePillWDp.dp.toPx() }.coerceAtLeast(1f)
                            val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                            val livePillHDp = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw)
                                .coerceIn(38f, 68f)
                            val livePillH = with(density) { livePillHDp.dp.toPx() }.coerceAtLeast(1f)
                            val zScale = computeGlasmioPressScale(livePillWDp, livePillHDp, buoyancy.value)
                            val pillOffsetX = batchDragX.value
                            val compactOffYPx = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                            val pillCenterX = pillOffsetX + livePillW * 0.5f
                            val pillCenterY = barTopPx + barHeightPx * 0.5f + compactOffYPx + batchDragY.value
                            val scaledHalfW = livePillW * 0.5f * zScale
                            val scaledHalfH = livePillH * 0.5f * zScale
                            pillIconsClipPath.rewind()
                            pillIconsClipPath.addRoundRect(
                                RoundRect(
                                    left = pillCenterX - scaledHalfW,
                                    top = pillCenterY - scaledHalfH,
                                    right = pillCenterX + scaledHalfW,
                                    bottom = pillCenterY + scaledHalfH,
                                    cornerRadius = CornerRadius(scaledHalfH, scaledHalfH),
                                ),
                            )
                            clipPath(pillIconsClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .graphicsLayer {
                            // 与 Dock 玻璃底座严格同步绕 livePill 中心等比向外鼓胀；
                            // batchMode 下由内层 pill 自身中心缩放，避免宽容器居中缩放把靠左胶囊横向推离。
                            val b = buoyancy.value
                            if (!batchMode && abs(b) > 0.0005f && size.width > 1f && size.height > 1f) {
                                val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                                val livePillWDp = animatedPillWidthState.value.value
                                val livePillHDp = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw)
                                    .coerceIn(38f, 68f)
                                val zScale = computeGlasmioPressScale(livePillWDp, livePillHDp, b)
                                val compactOffYPx = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                                val pivotX = ((livePillWDp.dp.toPx() * 0.5f) / size.width).coerceIn(0f, 1f)
                                val pivotY = ((barTopPx + barHeightPx * 0.5f + compactOffYPx) / size.height).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(pivotX, pivotY)
                                scaleX = zScale
                                scaleY = zScale
                            } else {
                                transformOrigin = TransformOrigin.Center
                                scaleX = 1f
                                scaleY = 1f
                            }
                        },
                    transitionSpec = {
                        (fadeIn(tween(durationMillis = 180, delayMillis = 75, easing = FastOutSlowInEasing)) + scaleIn(
                            initialScale = 0.86f,
                            transformOrigin = TransformOrigin(0.14f, 0.5f),
                            animationSpec = tween(durationMillis = 200, delayMillis = 75, easing = FastOutSlowInEasing),
                        )) togetherWith (fadeOut(tween(durationMillis = 75, easing = FastOutLinearInEasing)) + scaleOut(
                            targetScale = 0.84f,
                            transformOrigin = TransformOrigin(0.14f, 0.5f),
                            animationSpec = tween(durationMillis = 85, easing = FastOutLinearInEasing),
                        ))
                    },
                    label = "dockBatchContentMorph",
                ) { isBatch ->
                    if (isBatch) {
                        Box(
                            modifier = Modifier.layout { measurable, constraints ->
                                val w = animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
                                val shrinkRaw = combined44ShrinkState.value.coerceIn(-0.10f, 1.10f)
                                val liveH = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw)
                                    .coerceIn(38f, 68f).dp.roundToPx().coerceAtLeast(1)
                                val compactOffYPx = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                                val pillCenterY = barTopPx + barHeightPx * 0.5f + compactOffYPx
                                val placeY = (pillCenterY - liveH * 0.5f).roundToInt()
                                val p = measurable.measure(Constraints.fixed(w, liveH))
                                layout(constraints.maxWidth.coerceAtLeast(w), constraints.maxHeight.coerceAtLeast(liveH)) {
                                    p.placeRelative(0, placeY)
                                }
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(batchMode, effectiveHidden, isSlideVisible) {
                                        if (!batchMode || effectiveHidden || !isSlideVisible) return@pointerInput
                                        val maxPullPx = 22.dp.toPx()
                                        val dragThresholdPx = viewConfiguration.touchSlop * 0.7f
                                        awaitEachGesture {
                                            val down = awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Initial,
                                            )
                                            if (effectiveHidden || !isSlideVisible) return@awaitEachGesture
                                            val downUptimeMs = down.uptimeMillis
                                            var upUptimeMs = downUptimeMs
                                            batchPuffReleaseJobRef[0]?.cancel()
                                            batchPuffReleaseJobRef[0] = null
                                            batchGlowTouchX = down.position.x
                                            glowSpread.jumpTo(0f)
                                            glow.springTo(1f, GLASMIO_GLOW_IN_SPRING)
                                            val batchLongDp = max(animatedPillWidthState.value.value, MINI_DOCK_HEIGHT.value)
                                            buoyancy.springTo(1f, glasmioPuffPressSpring(batchLongDp))
                                            var rawX = 0f
                                            var rawY = 0f
                                            var dragging = false
                                            var completedNormally = false
                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    upUptimeMs = change.uptimeMillis
                                                    batchGlowTouchX = change.position.x
                                                    if (!change.pressed) {
                                                        if (dragging) change.consume()
                                                        completedNormally = true
                                                        break
                                                    }
                                                    val delta = change.position - change.previousPosition
                                                    rawX += delta.x
                                                    rawY += delta.y
                                                    val dist = hypot(rawX, rawY)
                                                    if (!dragging && dist > dragThresholdPx) {
                                                        dragging = true
                                                    }
                                                    if (dragging) {
                                                        change.consume()
                                                        val damped = if (dist > 0.001f) {
                                                            maxPullPx * tanh(dist / maxPullPx)
                                                        } else {
                                                            0f
                                                        }
                                                        val tx = if (dist > 0.001f) rawX / dist * damped else 0f
                                                        val ty = if (dist > 0.001f) rawY / dist * damped else 0f
                                                        batchDragScope.launch {
                                                            batchDragX.snapTo(tx)
                                                            batchDragY.snapTo(ty)
                                                        }
                                                    }
                                                }
                                            } finally {
                                                glow.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
                                                glowSpread.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
                                                val releaseLongDp = max(animatedPillWidthState.value.value, MINI_DOCK_HEIGHT.value)
                                                val releaseSpring = glasmioPuffReleaseSpring(releaseLongDp)
                                                val heldMs = (upUptimeMs - downUptimeMs).coerceAtLeast(0L)
                                                if (completedNormally && !dragging && heldMs < 110L) {
                                                    if (buoyancy.value < 0.85f) {
                                                        buoyancy.springTo(
                                                            1f,
                                                            glasmioPuffPressSpring(releaseLongDp),
                                                            velocityOverride = max(buoyancy.velocity, 3.0f),
                                                        )
                                                    }
                                                    val holdDelayMs = (110L - heldMs).coerceIn(40L, 110L)
                                                    batchPuffReleaseJobRef[0]?.cancel()
                                                    batchPuffReleaseJobRef[0] = batchDragScope.launch {
                                                        kotlinx.coroutines.delay(holdDelayMs)
                                                        buoyancy.springTo(0f, releaseSpring)
                                                        batchPuffReleaseJobRef[0] = null
                                                    }
                                                } else {
                                                    buoyancy.springTo(0f, releaseSpring)
                                                }
                                                if (dragging || abs(batchDragX.value) > 0.1f || abs(batchDragY.value) > 0.1f) {
                                                    val rebound = spring<Float>(dampingRatio = 0.62f, stiffness = 460f)
                                                    batchDragScope.launch { batchDragX.animateTo(0f, rebound) }
                                                    batchDragScope.launch { batchDragY.animateTo(0f, rebound) }
                                                }
                                            }
                                        }
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationX = batchDragX.value
                                            translationY = batchDragY.value
                                            val b = buoyancy.value
                                            val s = if (abs(b) > 0.0005f) {
                                                computeGlasmioPressScale(
                                                    widthDp = size.width / density.density,
                                                    heightDp = size.height / density.density,
                                                    puff = b,
                                                )
                                            } else {
                                                1f
                                            }
                                            scaleX = s
                                            scaleY = s
                                        },
                                ) {
                                    LiquidDockBatchRow(
                                        batchInteractive = !effectiveHidden && isSlideVisible,
                                        batchVariant = retainedBatchVariant,
                                        batchAllSelected = retainedBatchAllSelected,
                                        batchHasSelection = retainedBatchHasSelection,
                                        batchSingleSelected = retainedBatchSingleSelected,
                                        batchDeleteArmed = retainedBatchDeleteArmed,
                                        annotationEditMorph = annotationEditMorphState.value,
                                        activeTint = batchActiveTint,
                                        inactiveColor = batchInactiveColor,
                                        dangerTint = batchDangerTint,
                                        onBatchSelectAll = { currentBatchSelectAll() },
                                        onBatchMoveToShelf = { currentBatchMoveToShelf() },
                                        onBatchReadingStatus = { currentBatchReadingStatus() },
                                        onBatchEditSingleBook = { currentBatchEditSingleBook() },
                                        onBatchMergeSeries = { currentBatchMergeSeries() },
                                        onBatchEditAnnotation = { currentBatchEditAnnotation() },
                                        onBatchDelete = { currentBatchDelete() },
                                        performTickHaptic = ::performTickHaptic,
                                        performConfirmHaptic = ::performConfirmHaptic,
                                    )
                                }
                            }
                        }
                    } else {
                        LiquidDockExpandedTabsOverlay(
                            destinations = destinations,
                            effectiveHidden = effectiveHidden,
                            effectiveHiddenState = effectiveHiddenState,
                            batchMode = batchMode,
                            currentBatchMode = currentBatchMode,
                            isSlideVisible = isSlideVisible,
                            compactProgressState = compactProgressState,
                            feedCompactShrinkState = feedCompactShrinkState,
                            slideProgressState = slideProgressState,
                            animatedPillWidthState = animatedPillWidthState,
                            expandedPillWidthState = expandedPillWidthState,
                            maxWidthState = maxWidthState,
                            orbRevealState = orbRevealState,
                            safeSelectedState = safeSelectedState,
                            lastIndex = lastIndex,
                            padPx = padPx,
                            barTopPx = barTopPx,
                            barBottomPx = barBottomPx,
                            barHeightPx = barHeightPx,
                            touchState = touchState,
                            isDragScrubbing = isDragScrubbing,
                            onDragScrubbingChanged = { isDragScrubbing = it },
                            allowTapDropletLiftState = allowTapDropletLiftState,
                            allowDragDropletLiftState = allowDragDropletLiftState,
                            lens = lens,
                            lift = lift,
                            swell = swell,
                            buoyancy = buoyancy,
                            stretch = stretch,
                            glow = glow,
                            glowSpread = glowSpread,
                            performTickHaptic = ::performTickHaptic,
                            performConfirmHaptic = ::performConfirmHaptic,
                            performEdgeHaptic = ::performEdgeHaptic,
                            performLimitHaptic = ::performLimitHaptic,
                            onSelected = { currentOnSelected(it) },
                            isLensSettledAtRestNow = isLensSettledAtRestNow,
                            computeLensRectPx = computeLensRectPx,
                            cachedInactiveClipPath = cachedInactiveClipPath,
                            cachedActiveClipPath = cachedActiveClipPath,
                            useZeroLayoutOrbMorph = useZeroLayoutOrbMorph,
                            inactiveTintResolver = inactiveTintResolver,
                            activeTintResolver = activeTintResolver,
                            inactiveLabelStyle = inactiveLabelStyle,
                            activeLabelStyle = activeLabelStyle,
                            inactiveLabelColorProducer = inactiveLabelColorProducer,
                            activeLabelColorProducer = activeLabelColorProducer,
                            activeIconsCoordsState = activeIconsCoordsState,
                            useKyantDockDroplet = useKyantDockDroplet,
                            isDockGlassSuspended = isDockGlassSuspended,
                            isLensLiftedState = isLensLiftedState,
                            darkSurfaceFracState = darkSurfaceFracState,
                            settingsAccentFracState = settingsAccentFracState,
                            palette = palette,
                            appIsLight = appIsLight,
                            activeIconsRecordCache = activeIconsRecordCache,
                            activeIconsLayer = activeIconsLayer,
                            onCenterDestinationCenterXChanged = onCenterDestinationCenterXChanged,
                            latestOnExpandFromCompact = latestOnExpandFromCompact,
                            audiobookCompactState = audiobookCompactState,
                        )
                    }
                }
            }
            // C2. 零布局 AGSL 模式的右侧动作圆球图标与手势层：锚定在恒定 maxWidth 右端，
            //     与主胶囊玻璃合批共享同一 AGSL 融桥，0 动画期 measureAndLayout 抖动！
            if (useZeroLayoutOrbMorph && (batchMode || activeAction != null)) {
                Box(
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    LiquidDockActionOrb(
                        palette = palette,
                        hidden = effectiveHidden,
                        isSlideVisible = isSlideVisible,
                        orbVisibleState = orbVisibleState,
                        batchMode = batchMode,
                        batchDeleteArmed = batchDeleteArmed,
                        activeAction = activeAction,
                        unmountWhenOffscreen = unmountWhenOffscreen,
                        orbRevealState = orbRevealState,
                        actionGapDpState = actionGapDpState,
                        slideProgressState = slideProgressState,
                        feedCompactShrinkState = combined44ShrinkState,
                        orbDragX = orbDragX,
                        orbDragY = orbDragY,
                        vitroBackdrop = vitroBackdrop,
                        dockFusionGeo = dockFusionGeo,
                        appIsLight = appIsLight,
                        blurLevel = blurLevel,
                        darkSurfaceFracState = darkSurfaceFracState,
                        photoOverlayFracState = photoOverlayFracState,
                        adaptiveLuminanceState = smoothedLuminanceState,
                        adaptiveLumWeightState = adaptiveLumWeightState,
                        isDockGlassSuspended = isDockGlassSuspended,
                        isBackgroundGlassSuspended = isBackgroundGlassSuspended,
                        actionInteractionSource = actionInteractionSource,
                        actionPressed = actionPressed,
                        actionGlass = actionGlass,
                        staticActionGlass = staticActionGlass,
                        fallbackBorderColor = fallbackBorderColor,
                        computeFusionContactProgress = computeFusionContactProgress,
                        cachedRimStroke = cachedRimStroke,
                        lightOpticalRimBrush = lightOpticalRimBrush,
                        darkBaseOpticalRimBrush = darkBaseOpticalRimBrush,
                        darkPhotoOpticalRimBrush = darkPhotoOpticalRimBrush,
                        rimStrokeWidthPx = rimStrokeWidthPx,
                        orbRingAlphaAnim = orbRingAlphaAnim,
                        orbRingProgressAnim = orbRingProgressAnim,
                        showImportCompletedCheck = showImportCompletedCheck,
                        importSpinScale = importSpinScale,
                        importSpinActive = importSpinActive,
                        importSpinAngle = importSpinAngle,
                        onCancelImport = onCancelImport,
                        lastReportedOrbBoundsState = lastReportedOrbBoundsState,
                        performConfirmHaptic = ::performConfirmHaptic,
                        onBatchExit = { currentBatchExit() },
                    onOrbPressDown = onOrbPressDown,
                    onOrbPressUp = onOrbPressUp,
                        statsDualWallModeState = statsDualWallModeState,
                        suppressAddOrbIconState = suppressAddOrbOnStatsTabState,
                        statsAnnotationsFaceState = statsAnnotationsFaceState,
                        statsWallFlipTickState = statsAdaptiveChrome?.wallFlipTickState,
                        onStatsToggleWallFace = if (statsAdaptiveChrome != null) {
                            { statsAdaptiveChrome.toggleWallFace() }
                        } else {
                            null
                        },
                        homeSearchModeState = homeSearchModeState,
                        homeSearchActiveFaceState = homeSearchActiveFaceState,
                        homeSearchFlipTickState = homeSearchFlipHost?.flipTickState,
                        onHomeToggleSearchFace = if (homeSearchFlipHost != null) {
                            { homeSearchFlipHost.toggleSearchFace() }
                        } else {
                            null
                        },
                        shelfScrollToTopModeState = shelfScrollToTopModeState,
                        onShelfScrollToTop = if (sharedTopChromeHost != null) {
                            { sharedTopChromeHost.tab1OnScrollToTop?.invoke() }
                        } else {
                            null
                        },
                        accentPaletteProvider = resolveEffectiveOrbAccentPalette,
                        zeroLayoutMode = true,
                    )
                }
            }
            // D. 抬升/拖拽态双层光学水滴（Pass 1 透明折射背后真实页面+底栏四角棱镜色散，Pass 2 独立锐利图标凸镜）
            val rootPageKyantBackdrop = LocalKyantBackdrop.current
            LiquidDockDropletOverlay(
                useVitroDroplet = useVitroDroplet,
                pageKyantBackdrop = if (useKyantDockDroplet) rootPageKyantBackdrop else null,
                dockPreBlurredHolder = if (useKyantDockDroplet) dockPreBlurredHolder else null,
                dockKyantBackdrop = if (useKyantDockDroplet) dockKyantBackdrop else null,
                dockActiveIconsBackdrop = if (useKyantDockDroplet) dockActiveIconsBackdrop else null,
                batchProgressState = batchProgressState,
                isDockGlassSuspended = isDockGlassSuspended,
                isLensLiftedState = isLensLiftedState,
                lift = lift,
                stretch = stretch,
                animatedPillWidthState = animatedPillWidthState,
                // Constant midpoint pill width across ALL 4 tabs (never changes when `+` orb shows/hides)
                // so Kyant0 DrawBackdropNode never resizes or churns RenderNodes mid-tap!
                targetPillWidthDp = (maxWidth - ((ORB_SIZE_DP + 8f) * 0.5f).dp).coerceAtLeast(240.dp),
                computeLensRectPx = computeLensRectPx,
                pressScaleProvider = dockPressScaleProvider,
                restPillColorProvider = resolveCurrentRestPillColor,
                appIsLight = appIsLight,
                darkSurfaceFracState = darkSurfaceFracState,
            )
        } // close wrapContent Box
    }
    } // end LocalDockLiveSlideTickProvider
}
