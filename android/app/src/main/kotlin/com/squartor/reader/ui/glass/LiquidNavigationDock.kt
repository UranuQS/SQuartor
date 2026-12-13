package com.squartor.reader.ui.glass

import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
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
 * In `CleanMinimal` (`usesRealtimeBackdrop == false`), adaptive photo-wall polarity overrides are
 * bypassed so the Main Dock stays strictly unified with the app's Light/Dark porcelain theme.
 */
internal fun resolveDockEffectiveSurfacePolarity(
    appIsLight: Boolean,
    usesRealtimeBackdrop: Boolean,
    adaptiveSurfaceOverride: Boolean?,
    hasAdaptiveOverrideState: Boolean,
    legacyPhotoOverlayMode: Boolean,
): Pair<Float, Float> {
    if (!usesRealtimeBackdrop) {
        return Pair(if (appIsLight) 0f else 1f, 0f)
    }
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
    powerSave: Boolean,
    effectiveHidden: Boolean,
    clampedSlide: Float,
    usesFastSinglePassGlass: Boolean,
): Boolean {
    if (isRobolectric || powerSave || usesFastSinglePassGlass) return false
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
    batchAllSelected: Boolean = false,
    batchHasSelection: Boolean = false,
    batchSingleSelected: Boolean = false,
    batchDeleteArmed: Boolean = false,
    onBatchSelectAll: () -> Unit = {},
    onBatchMoveToShelf: () -> Unit = {},
    onBatchEditSingleBook: () -> Unit = {},
    onBatchMergeSeries: () -> Unit = {},
    onBatchDelete: () -> Unit = {},
    onBatchExit: () -> Unit = {},
    importInProgress: Boolean = false,
    importProgress: Float = 0f,
    importJustCompleted: Boolean = false,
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
    hideContextualActionOnSettingsTab: Boolean = false,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val appIsLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val allowAdaptiveSurfaceOverride = surfaceMaterial.usesRealtimeBackdrop
    val latestLegacyOverrideState = rememberUpdatedState(adaptiveSurfaceIsLightOverride)
    val latestLegacyPhotoModeState = rememberUpdatedState(adaptivePhotoOverlayMode)
    val initialOverride = remember(adaptiveSurfaceOverrideState, allowAdaptiveSurfaceOverride) {
        if (allowAdaptiveSurfaceOverride) {
            Snapshot.withoutReadObservation { adaptiveSurfaceOverrideState?.value } ?: adaptiveSurfaceIsLightOverride
        } else {
            null
        }
    }
    val (initialDarkFrac, initialPhotoFrac) = resolveDockEffectiveSurfacePolarity(
        appIsLight = appIsLight,
        usesRealtimeBackdrop = allowAdaptiveSurfaceOverride,
        adaptiveSurfaceOverride = initialOverride,
        hasAdaptiveOverrideState = adaptiveSurfaceOverrideState != null,
        legacyPhotoOverlayMode = adaptivePhotoOverlayMode,
    )
    val dockAdaptiveEasing = remember { CubicBezierEasing(0.32f, 0.0f, 0.20f, 1.0f) }
    val darkSurfaceFracAnim = remember { Animatable(initialDarkFrac) }
    val photoOverlayFracAnim = remember { Animatable(initialPhotoFrac) }
    LaunchedEffect(appIsLight, powerSave, allowAdaptiveSurfaceOverride, adaptiveSurfaceOverrideState) {
        snapshotFlow {
            val ov = if (adaptiveSurfaceOverrideState != null) {
                adaptiveSurfaceOverrideState.value
            } else {
                latestLegacyOverrideState.value
            }
            resolveDockEffectiveSurfacePolarity(
                appIsLight = appIsLight,
                usesRealtimeBackdrop = allowAdaptiveSurfaceOverride,
                adaptiveSurfaceOverride = ov,
                hasAdaptiveOverrideState = adaptiveSurfaceOverrideState != null,
                legacyPhotoOverlayMode = latestLegacyPhotoModeState.value,
            )
        }.distinctUntilChanged().collectLatest { (targetDark, targetPhoto) ->
            if (powerSave) {
                darkSurfaceFracAnim.snapTo(targetDark)
                photoOverlayFracAnim.snapTo(targetPhoto)
            } else {
                coroutineScope {
                    if (abs(darkSurfaceFracAnim.value - targetDark) > 0.001f) {
                        launch {
                            darkSurfaceFracAnim.animateTo(
                                targetValue = targetDark,
                                animationSpec = tween(durationMillis = 360, easing = dockAdaptiveEasing),
                            )
                        }
                    } else {
                        darkSurfaceFracAnim.snapTo(targetDark)
                    }
                    if (abs(photoOverlayFracAnim.value - targetPhoto) > 0.001f) {
                        launch {
                            photoOverlayFracAnim.animateTo(
                                targetValue = targetPhoto,
                                animationSpec = tween(durationMillis = 360, easing = dockAdaptiveEasing),
                            )
                        }
                    } else {
                        photoOverlayFracAnim.snapTo(targetPhoto)
                    }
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
    LaunchedEffect(adaptiveLuminanceState, powerSave, allowAdaptiveSurfaceOverride) {
        if (adaptiveLuminanceState == null || !allowAdaptiveSurfaceOverride) {
            adaptiveLumWeightAnim.snapTo(0f)
            return@LaunchedEffect
        }
        snapshotFlow { adaptiveLuminanceState.value }.collectLatest { lum ->
            val targetWeight = if (lum >= 0f) 1f else 0f
            if (powerSave) {
                if (lum >= 0f) {
                    hasSmoothedLumInitializedRef[0] = true
                    smoothedLuminanceAnim.snapTo(lum)
                }
                adaptiveLumWeightAnim.snapTo(targetWeight)
            } else {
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
                                animationSpec = tween(durationMillis = 360, easing = dockAdaptiveEasing),
                            )
                        }
                    } else {
                        adaptiveLumWeightAnim.snapTo(targetWeight)
                    }
                }
            }
        }
    }
    val smoothedLuminanceState = smoothedLuminanceAnim.asState()
    val adaptiveLumWeightState = adaptiveLumWeightAnim.asState()
    val vitroBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) null else (backdrop ?: LocalVitroBackdrop.current)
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
    LaunchedEffect(powerSave, isSettingsTabState) {
        snapshotFlow { isSettingsTabState.value }.distinctUntilChanged().collectLatest { active ->
            val target = if (active) 1f else 0f
            if (powerSave) {
                settingsAccentFracAnim.snapTo(target)
            } else {
                settingsAccentFracAnim.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    val settingsAccentFracState = settingsAccentFracAnim.asState()
    val currentBatchMode by currentBatchModeState
    val currentBatchSelectAll by rememberUpdatedState(onBatchSelectAll)
    val currentBatchMoveToShelf by rememberUpdatedState(onBatchMoveToShelf)
    val currentBatchEditSingleBook by rememberUpdatedState(onBatchEditSingleBook)
    val currentBatchMergeSeries by rememberUpdatedState(onBatchMergeSeries)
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
    val scrollHiddenByFeed by remember(sharedTopChromeHost, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                (safeSelectedState.value == 0 || safeSelectedState.value == 1) &&
                sharedTopChromeHost?.mainDockScrollHidden == true
        }
    }
    val statsDualWallModeState = remember(statsAdaptiveChrome, safeSelectedState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                safeSelectedState.value == 2 &&
                statsAdaptiveChrome != null
        }
    }
    val statsAnnotationsFaceState = remember(statsAdaptiveChrome, statsDualWallModeState) {
        derivedStateOf {
            statsDualWallModeState.value &&
                statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
        }
    }
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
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
    val effectiveHidden = hidden || statsPureShowcaseHidden || scrollHiddenByFeed
    val effectiveHiddenState = rememberUpdatedState(effectiveHidden)

    // iOS 26 Apple Music scroll compaction: compacts 4-Tab pill -> single [CurrentTabOrb] when
    // audiobook mini-bar is active and scrolled down, keeping left & right orbs anchored.
    val audiobookCompactState = com.squartor.reader.ui.reader.LocalAudiobookDockCompactState.current
    val latestCompactModeParam = rememberUpdatedState(compactMode)
    val latestOnExpandFromCompact = rememberUpdatedState(onExpandFromCompact)
    val effectiveCompactActive by remember(audiobookCompactState) {
        derivedStateOf {
            !currentBatchModeState.value &&
                !effectiveHiddenState.value &&
                (
                    latestCompactModeParam.value ||
                        (
                            audiobookCompactState?.isAudiobookMiniVisibleState?.value == true &&
                                audiobookCompactState.isCompactRequestedState.value
                        )
                )
        }
    }
    val compactProgressState = animateFloatAsState(
        targetValue = if (effectiveCompactActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = 430f,
            visibilityThreshold = 0.001f,
        ),
        label = "dockAudiobookCompact",
    )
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
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
        label = "dockBatchMode",
    )

    val lens = remember { DockSpring(safeSelectedState.value.toFloat()) }
    val lift = remember { DockSpring(0f) }
    val swell = remember { DockSpring(0f) }
    val buoyancy = remember { DockSpring(0f) }
    val stretch = remember { DockSpring(0f) }
    val jelly = remember { DockSpring(0f) }
    val glow = remember { DockSpring(0f) }
    val glowSpread = remember { DockSpring(0f) }
    val buoyancyReboundSpring = remember { SpringSpec(mass = 1.0, stiffness = 420.0, dampingRatio = 0.50) }

    val touchState = remember {
        object {
            var glowAt: Offset = Offset.Zero
            var pressedIndex: Int? = null
            var dropping: Boolean = false
            var pillSpotlightPos: Offset = Offset.Unspecified
        }
    }
    var isDragScrubbing by remember { mutableStateOf(false) }

    LaunchedEffect(batchMode, effectiveCompactActive) {
        if (batchMode || effectiveCompactActive) {
            touchState.pressedIndex = null
            touchState.dropping = false
            isDragScrubbing = false
            lift.springTo(0f, liftDownSpring)
            swell.springTo(0f, pressSpring)
            buoyancy.springTo(0f, pressSpring)
            stretch.springTo(0f, pressSpring)
            glow.springTo(0f, glowOutSpring)
            glowSpread.springTo(0f, glowOutSpring)
        }
    }

    val enableDropletShaders = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val lensContentShader = remember(enableDropletShaders) {
        if (enableDropletShaders) {
            try {
                RuntimeShader(AGSL_LIQUID_DOCK_LENS_CONTENT_SHADER)
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val lensShellShader = remember(enableDropletShaders) {
        if (enableDropletShaders) {
            try {
                RuntimeShader(AGSL_DOCK_LIFTED_DROPLET_SHADER)
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val cachedLensShellPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }

    val allowDragDropletLiftState = rememberUpdatedState(
        !powerSave && surfaceMaterial.usesRealtimeBackdrop,
    )
    val allowTapDropletLiftState = rememberUpdatedState(
        !powerSave && surfaceMaterial.usesRealtimeBackdrop && RenderPerfLabState.tapLiftsDockDroplet,
    )

    LaunchedEffect(safeSelectedState) {
        snapshotFlow { safeSelectedState.value }.collect { targetIdx ->
            if (touchState.pressedIndex == null && lens.target != targetIdx.toFloat()) {
                if (allowTapDropletLiftState.value) {
                    touchState.dropping = true
                    lift.springTo(1f, liftUpSpring)
                } else {
                    touchState.dropping = false
                    lift.springTo(0f, liftDownSpring)
                }
                lens.springTo(targetIdx.toFloat(), travelSpring)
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

                lens.step(dt)
                lift.step(dt)
                swell.step(dt)
                buoyancy.step(dt)
                stretch.step(dt)
                jelly.step(dt)
                glow.step(dt)
                glowSpread.step(dt)

                if (lens.isActive || jelly.isActive) {
                    val v = lens.velocity
                    val braking = max(0f, -lens.acceleration * sign(v))
                    val jellyTarget = JELLY_STRETCH * saturate(abs(v) / JELLY_SPEED) -
                        JELLY_SQUASH * saturate(braking / JELLY_BRAKE)
                    if (abs(jellyTarget - jelly.target) > 0.001f) {
                        jelly.springTo(jellyTarget, jellySpring)
                    }
                }

                if (touchState.dropping && touchState.pressedIndex == null && lift.value >= LIFT_SNAP) {
                    if (abs(lens.target - lens.value) <= LIFT_RELEASE) {
                        touchState.dropping = false
                        lift.springTo(0f, liftDownSpring)
                    }
                }

                val anyActive = lens.isActive || lift.isActive || swell.isActive || buoyancy.isActive ||
                    stretch.isActive || jelly.isActive || glow.isActive || glowSpread.isActive ||
                    (touchState.dropping && lift.value > 0.001f)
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
        jelly.onActive = ensureSpringLoop
        glow.onActive = ensureSpringLoop
        glowSpread.onActive = ensureSpringLoop

        if (lens.isActive || lift.isActive || swell.isActive || buoyancy.isActive ||
            stretch.isActive || jelly.isActive || glow.isActive || glowSpread.isActive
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
            jelly.onActive = null
            glow.onActive = null
            glowSpread.onActive = null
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!view.performHapticFeedback(HapticFeedbackConstants.CONFIRM, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    fun performEdgeHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun performLimitHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val slideProgressState = animateFloatAsState(
        targetValue = if (effectiveHidden) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (effectiveHidden) 520f else 560f,
            visibilityThreshold = 0.002f,
        ),
        label = "dockSlide",
    )
    val isSlideVisible by remember {
        derivedStateOf { slideProgressState.value <= 0.05f }
    }
    val currentPowerSaveState = rememberUpdatedState(powerSave)
    val currentSuspendGlassBlurState = rememberUpdatedState(suspendGlassBlur)
    val currentSuspendBgBlurState = rememberUpdatedState(suspendBackgroundBlur)
    val isDockGlassSuspended by remember {
        derivedStateOf {
            currentSuspendGlassBlurState.value || currentPowerSaveState.value
        }
    }
    val isBackgroundGlassSuspended by remember {
        derivedStateOf {
            currentSuspendGlassBlurState.value || currentSuspendBgBlurState.value || currentPowerSaveState.value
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
        val ease = 0.25f * blurLevel + 0.75f * blurLevel * blurLevel
        if (!appIsLight) {
            Color.Black.copy(alpha = (ease * 0.26f).coerceIn(0f, 0.28f))
        } else {
            Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
        }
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
    val useNativeFrostedDock = surfaceMaterial == com.squartor.reader.model.SurfaceMaterialMode.frostedGlass &&
        dockPreBlurredHolder != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useSinglePassAgslDock = surfaceMaterial == com.squartor.reader.model.SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        dockPreBlurredHolder != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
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

    val pillShape = CircleShape
    val fallbackBorderColor = ios27ContrastBorderColor(palette = palette)

    // 预缓存所有绘制对象，保证 120Hz/144Hz 静止与拖拽期间零 Path / Paint / Brush 分配（已全面迁移至 PrebakedOuterShadow，零 BlurMaskFilter）
    val cachedShadowClipPath = remember { Path() }
    val cachedInactiveClipPath = remember { Path() }
    val cachedActiveClipPath = remember { Path() }
    val cachedPillRimPath = remember { Path() }
    val rimStrokeWidthPx = with(density) { 0.8.dp.toPx() }
    val progressRingStrokePx = with(density) { 2.6.dp.toPx() }
    val progressGlowStrokePx = with(density) { 5.dp.toPx() }
    val cachedRimStroke = remember(rimStrokeWidthPx) {
        Stroke(width = rimStrokeWidthPx)
    }
    val cachedProgressArcStroke = remember(progressRingStrokePx) {
        Stroke(width = progressRingStrokePx, cap = StrokeCap.Round)
    }
    val cachedProgressGlowStroke = remember(progressGlowStrokePx) {
        Stroke(width = progressGlowStrokePx, cap = StrokeCap.Round)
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
    val lightRestCapsuleStroke = remember(palette.primary) {
        ios27DockRestingPillStrokeColorFor(palette = palette, isDark = false, isPhotoWall = false)
    }
    val darkBaseRestCapsuleStroke = remember(palette.primary) {
        ios27DockRestingPillStrokeColorFor(palette = palette, isDark = true, isPhotoWall = false)
    }
    val darkPhotoRestCapsuleStroke = remember(palette.primary) {
        ios27DockRestingPillStrokeColorFor(palette = palette, isDark = true, isPhotoWall = true)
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
    LaunchedEffect(orbVisibleState, powerSave) {
        snapshotFlow { orbVisibleState.value }.distinctUntilChanged().collectLatest { visibleNow ->
            val target = if (visibleNow) 1f else 0f
            if (powerSave) {
                orbRevealAnim.snapTo(target)
            } else {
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
    val desiredOrbFootprintDp = if (hasContextual) (ORB_SIZE_DP + 10f).dp else 0.dp

    val isStretchCompressed by remember(stretch) {
        derivedStateOf { stretch.value > 3f }
    }
    val actionGapDpState = animateDpAsState(
        targetValue = if (isStretchCompressed) 6.dp else 10.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "dockActionGap",
    )

    if (unmountWhenOffscreen && isOffscreenSettled) {
        return
    }
    val suppressOffscreenDraw = !unmountWhenOffscreen && isOffscreenSettled

    val isRobolectricDock = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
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
        surfaceMaterial.ordinal,
        readingStyle.glassBlurLevel,
        hasContextual,
    ) {
        var h = if (appIsLight) 1 else 0
        h = 31 * h + if (batchMode) 1 else 0
        h = 31 * h + palette.primary.toArgb()
        h = 31 * h + surfaceMaterial.ordinal
        h = 31 * h + (readingStyle.glassBlurLevel * 100f).roundToInt()
        h = 31 * h + if (hasContextual) 1 else 0
        h
    }

    // Lift boolean freeze predicate OUT of drawWithContent so intermediate slideProgressState
    // frames NEVER re-record this Box's DisplayList or force HWUI to re-flush dockSlideFreezeLayer!
    val isDockSlideFrozenState = remember(isRobolectricDock, powerSave, effectiveHidden, useSinglePassAgslDock, useNativeFrostedDock) {
        derivedStateOf {
            shouldFreezeDockDuringSlide(
                isRobolectric = isRobolectricDock,
                powerSave = powerSave,
                effectiveHidden = effectiveHidden,
                clampedSlide = slideProgressState.value.coerceIn(0f, 1f),
                usesFastSinglePassGlass = useSinglePassAgslDock || useNativeFrostedDock,
            )
        }
    }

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
                val footprintDp = ((ORB_SIZE_DP + 10f) * orbRevealState.value.coerceIn(0f, 1f)).dp
                (maxWidthState.value - footprintDp).coerceAtLeast(minPillWidth)
            }
        }
        val compactOrbWidthDp = BAR_HEIGHT_DP.dp
        val animatedPillWidthState = remember(expandedPillWidthState, compactProgressState) {
            derivedStateOf {
                val expanded = expandedPillWidthState.value
                val t = compactProgressState.value.coerceIn(0f, 1f)
                if (t <= 0.0005f) expanded else lerpDp(expanded, compactOrbWidthDp, t)
            }
        }

        val barHeightPx = with(density) { BAR_HEIGHT_DP.dp.toPx() }
        val vPadPx = with(density) { LENS_OVERFLOW_PAD_DP.dp.toPx() }
        val padPx = with(density) { BAR_PADDING_DP.dp.toPx() }
        val lensGrowthPx = with(density) { LENS_GROWTH_DP.dp.toPx() }
        val innerHeightPx = max(1f, barHeightPx - padPx * 2f)
        val trackStartX = padPx * 2f
        val barTopPx = vPadPx
        val barBottomPx = vPadPx + barHeightPx

        val computeLensRectPx = { containerWidthPx: Float ->
            val safeW = max(1f, containerWidthPx)
            val innerSpan = max(1f, safeW - padPx * 4f)
            val pitchPx = innerSpan / max(1, destinations.size)
            val lensBaseWidthPx = pitchPx + padPx * 2f
            val curLifted = lift.value.coerceIn(0f, 1.08f)
            val curGrowth = lensGrowthPx * 2f * curLifted
            val curW = (lensBaseWidthPx + curGrowth) * (1f + jelly.value)
            val jellyVert = 1f - max(0f, jelly.value) * 0.24f - min(0f, jelly.value) * 0.85f
            val curH = (innerHeightPx + curGrowth) * jellyVert
            val rawLeft = trackStartX + (lens.value + 0.5f) * pitchPx - curW / 2f
            val edgeHaloPx = lensGrowthPx * curLifted
            val minLeft = -edgeHaloPx
            val maxLeft = (safeW - curW + edgeHaloPx).coerceAtLeast(minLeft)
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

        val useVitroDroplet = vitroBackdrop != null &&
            enableDropletShaders
        val dockSceneBackdrop = if (useVitroDroplet) rememberGlassBackdrop() else null
        val isLensLiftedState = remember {
            derivedStateOf {
                lift.value > 0.005f &&
                    batchProgressState.value < 0.98f &&
                    compactProgressState.value < 0.05f
            }
        }
        val passthroughGlass = remember(dockAppearance) {
            Glass.Clear.copy(
                blurRadius = 0.dp,
                refractionHeight = 1.dp,
                refractionAmount = 0.dp,
                dispersion = 0f,
                magnification = 1f,
                saturation = 1f,
                brightness = 0f,
                appearance = dockAppearance,
                tint = Color.Unspecified,
                dimming = 0f,
                highlightIntensity = 0f,
                shadowRadius = 0.dp,
                shadowOffset = 0.dp,
                shadowOpacity = 0f,
                isInteractive = false,
            )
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
        val activeIconsRecordCache = remember {
            object {
                var recorded = false
                var size = IntSize.Zero
                var selectedIdx = -1
                var darkBucket = -1
                var tintArgb = 0
                var appIsLight = false
            }
        }
        val dockActiveIconsBackdrop = remember(activeIconsLayer, activeIconsCoordsState) {
            DockActiveIconsBackdrop(
                layer = activeIconsLayer,
                layerCoordsState = activeIconsCoordsState,
            )
        }
        val useKyantDockDroplet = useVitroDroplet &&
            !powerSave &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        val orbDragX = remember { Animatable(0f) }
        val orbDragY = remember { Animatable(0f) }
        // 连续平滑接触融合进度（0f = 独立，1f = 完全融合）：仅局部缺口消隐接触弧段，绝不闪烁整圈描边与投影
        val computeFusionContactProgress: Density.() -> Float = {
            val reveal = orbRevealState.value.coerceIn(0f, 1f)
            if (reveal <= 0.005f || compactProgressState.value > 0.01f) {
                0f
            } else {
                val baseGapPx = actionGapDpState.value.toPx() * reveal
                val pullClosePx = stretch.value.coerceAtLeast(0f) +
                    swell.value.coerceAtLeast(0f) * 1.5f.dp.toPx() +
                    (-buoyancy.value).coerceAtLeast(0f) * 3.dp.toPx()
                val currentGapPx = baseGapPx + orbDragX.value - pullClosePx
                val startPx = 10.5.dp.toPx()
                val fullPx = 2.0.dp.toPx()
                val raw = ((startPx - currentGapPx) / (startPx - fullPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val smooth = raw * raw * (3f - 2f * raw)
                val orbPresence = (reveal / 0.22f).coerceIn(0f, 1f)
                (smooth * orbPresence).coerceIn(0f, 1f)
            }
        }

        val dockFusionGeo = remember { DockBatchedGlassGeometry() }
        val fusedDockHolder = if (vitroBackdrop != null && useSinglePassAgslDock && !powerSave) dockPreBlurredHolder else null
        val useFusedAgslDock = fusedDockHolder != null
        val useZeroLayoutOrbMorph = useFusedAgslDock
        if (useZeroLayoutOrbMorph) {
            SideEffect {
                dockFusionGeo.zeroLayoutPillWidthPxProvider = {
                    with(density) { animatedPillWidthState.value.toPx() }
                }
                dockFusionGeo.zeroLayoutStretchPxProvider = { stretch.value }
                dockFusionGeo.zeroLayoutOrbRevealProvider = { orbRevealState.value }
                dockFusionGeo.zeroLayoutOrbGapPxProvider = {
                    with(density) { actionGapDpState.value.toPx() }
                }
                dockFusionGeo.zeroLayoutOrbDragProvider = {
                    Offset(orbDragX.value, orbDragY.value)
                }
            }
        } else {
            SideEffect {
                dockFusionGeo.zeroLayoutPillWidthPxProvider = null
                dockFusionGeo.zeroLayoutStretchPxProvider = null
                dockFusionGeo.zeroLayoutOrbRevealProvider = null
                dockFusionGeo.zeroLayoutOrbGapPxProvider = null
                dockFusionGeo.zeroLayoutOrbDragProvider = null
            }
        }
        val activeAction = contextualAction ?: lastAction

        Box(contentAlignment = Alignment.CenterStart) {
            Box(
                modifier = if (useVitroDroplet && dockSceneBackdrop != null) {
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
                        .then(if (!useKyantDockDroplet) Modifier.glassBackdrop(dockSceneBackdrop) else Modifier)
                        .then(
                            if (useKyantDockDroplet) {
                                Modifier.layerBackdrop(dockKyantBackdrop)
                            } else {
                                Modifier
                            },
                        )
                } else {
                    Modifier
                },
            ) {
                if (useVitroDroplet && !useKyantDockDroplet) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .glassEffectContainer(spacing = 0.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .layout { measurable, _ ->
                                    val pillW = animatedPillWidthState.value.toPx()
                                    val r = computeLensRectPx(pillW)
                                    val hPadPx = backdropOverflowDp.roundToPx()
                                    val w = r.width.roundToInt().coerceAtLeast(1)
                                    val h = r.height.roundToInt().coerceAtLeast(1)
                                    val placeable = measurable.measure(Constraints.fixed(w, h))
                                    layout(w, h) {
                                        placeable.placeRelative(
                                            hPadPx + stretch.value.roundToInt() + r.left.roundToInt(),
                                            r.top.roundToInt(),
                                        )
                                    }
                                }
                                .glassEffect(
                                    backdrop = vitroBackdrop,
                                    glass = if (isLensLiftedState.value && !isBackgroundGlassSuspended) passthroughGlass else Glass.Identity,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }

        Row(
            modifier = Modifier
                .then(
                    if (useVitroDroplet) Modifier.padding(horizontal = backdropOverflowDp) else Modifier,
                )
                .then(
                    if (vitroBackdrop != null && !useNativeFrostedDock && !useSinglePassAgslDock) {
                        Modifier.glassEffectContainer(spacing = 6.dp)
                    } else if (fusedDockHolder != null) {
                        Modifier.trueRefractionFusedDockGlass(
                            geometry = dockFusionGeo,
                            holder = fusedDockHolder,
                            fusionSpacing = 6.dp,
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
                            shadowScaleProvider = { 1f },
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
                lift = lift,
                glow = glow,
                glowSpread = glowSpread,
                glowAtProvider = { touchState.glowAt },
                batchProgressState = batchProgressState,
                compactProgressState = compactProgressState,
                slideProgressState = slideProgressState,
                vitroBackdrop = vitroBackdrop,
                nativeFrostedHolder = if (useNativeFrostedDock) dockPreBlurredHolder else null,
                dockFusionGeo = if (useFusedAgslDock) dockFusionGeo else null,
                nativeFrostedBaseTint = appDockTint,
                isBackgroundGlassSuspended = isBackgroundGlassSuspended,
                isDockGlassSuspended = isDockGlassSuspended,
                appIsLight = appIsLight,
                blurLevel = blurLevel,
                darkSurfaceFracState = darkSurfaceFracState,
                photoOverlayFracState = photoOverlayFracState,
                adaptiveLuminanceState = smoothedLuminanceState,
                adaptiveLumWeightState = adaptiveLumWeightState,
                powerSave = powerSave,
                useVitroDroplet = useVitroDroplet,
                pillGlass = pillGlass,
                pillGlassState = pillGlassState,
                pillShape = pillShape,
                fallbackBorderColor = fallbackBorderColor,
                lightRestCapsuleFill = lightRestCapsuleFill,
                settingsLightRestCapsuleFill = settingsLightRestCapsuleFill,
                darkBaseRestCapsuleFill = darkBaseRestCapsuleFill,
                settingsDarkBaseRestCapsuleFill = settingsDarkBaseRestCapsuleFill,
                darkPhotoRestCapsuleFill = darkPhotoRestCapsuleFill,
                settingsAccentFracState = settingsAccentFracState,
                lightRestCapsuleStroke = lightRestCapsuleStroke,
                darkBaseRestCapsuleStroke = darkBaseRestCapsuleStroke,
                darkPhotoRestCapsuleStroke = darkPhotoRestCapsuleStroke,
                computeLensRectPx = computeLensRectPx,
                computeFusionContactProgress = computeFusionContactProgress,
                lensShellShader = lensShellShader,
                cachedLensShellPaint = cachedLensShellPaint,
                cachedShadowClipPath = cachedShadowClipPath,
                cachedPillRimPath = cachedPillRimPath,
                cachedRimStroke = cachedRimStroke,
                lightOpticalRimBrush = lightOpticalRimBrush,
                darkBaseOpticalRimBrush = darkBaseOpticalRimBrush,
                darkPhotoOpticalRimBrush = darkPhotoOpticalRimBrush,
                cachedUnitGlowBrush = cachedUnitGlowBrush,
                rimStrokeWidthPx = rimStrokeWidthPx,
            )

            // Compensating center slot for the compacted GlobalAudiobookMiniBar:
            // pillWidth + centerSpacerWidth == expandedPillWidth at every frame t in [0, 1],
            // keeping left [CurrentTabOrb] anchored at 20.dp and right [+] orb stationary.
            Spacer(
                modifier = Modifier.layout { measurable, _ ->
                    val t = compactProgressState.value.coerceIn(0f, 1f)
                    val spacerPx = if (t <= 0.0005f) {
                        0
                    } else {
                        val extraOrbPx = if (useZeroLayoutOrbMorph) {
                            ((ORB_SIZE_DP + 10f) * orbRevealState.value.coerceIn(0f, 1f)).dp.toPx()
                        } else {
                            0f
                        }
                        (((expandedPillWidthState.value - compactOrbWidthDp).coerceAtLeast(0.dp).toPx() * t) + extraOrbPx)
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
                    orbDragX = orbDragX,
                    orbDragY = orbDragY,
                    vitroBackdrop = vitroBackdrop,
                    nativeFrostedHolder = if (useNativeFrostedDock) dockPreBlurredHolder else null,
                    dockFusionGeo = if (useFusedAgslDock) dockFusionGeo else null,
                    nativeFrostedBaseTint = appDockTint,
                    appIsLight = appIsLight,
                    blurLevel = blurLevel,
                    darkSurfaceFracState = darkSurfaceFracState,
                    photoOverlayFracState = photoOverlayFracState,
                    adaptiveLuminanceState = smoothedLuminanceState,
                    adaptiveLumWeightState = adaptiveLumWeightState,
                    powerSave = powerSave,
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
                    progressRingStrokePx = progressRingStrokePx,
                    cachedProgressArcStroke = cachedProgressArcStroke,
                    cachedProgressGlowStroke = cachedProgressGlowStroke,
                    showImportCompletedCheck = showImportCompletedCheck,
                    importSpinScale = importSpinScale,
                    importSpinActive = importSpinActive,
                    importSpinAngle = importSpinAngle,
                    lastReportedOrbBoundsState = lastReportedOrbBoundsState,
                    performConfirmHaptic = ::performConfirmHaptic,
                    onBatchExit = { currentBatchExit() },
                    statsDualWallModeState = statsDualWallModeState,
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
                )
            }
        }
            } // close dockSceneBackdrop Box

            // C. 图标与手势跟手 Scrub 层 / 书架批量选择操作切换层（零布局模式下保持恒定 maxWidth，
            //    4 个槽位通过纯 GPU graphicsLayer.translationX 同步平滑扩缩，0 measureAndLayout / 0 activeIconsLayer 重录！）
            Box(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val compactT = compactProgressState.value.coerceIn(0f, 1f)
                        val w = if (useZeroLayoutOrbMorph && compactT <= 0.0005f) {
                            maxWidthState.value.roundToPx().coerceAtLeast(1)
                        } else {
                            animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
                        }
                        val h = TOTAL_CONTAINER_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) {
                            placeable.placeRelative(stretch.value.roundToInt(), 0)
                        }
                    },
            ) {
                // Draw-phase ink endpoints (0 Dock recompositions across Tab 0/1/2/3 transitions!)
                val lightActiveTint = palette.accentText
                val darkActiveTint = remember(palette.primary, palette.primarySoft) {
                    lerpColor(palette.primary, palette.primarySoft, 0.30f)
                }
                val settingsLightActiveTint = resolvedSettingsPalette.accentText
                val settingsDarkActiveTint = remember(resolvedSettingsPalette.primary, resolvedSettingsPalette.primarySoft) {
                    lerpColor(resolvedSettingsPalette.primary, resolvedSettingsPalette.primarySoft, 0.30f)
                }
                val lightInactiveColor = Color(0xFF4A4D57)
                val darkInactiveColor = Color(0xFF8C909E)
                val batchActiveTint = if (appIsLight) lightActiveTint else darkActiveTint
                val batchInactiveColor = if (appIsLight) lightInactiveColor else darkInactiveColor
                val batchDangerTint = if (appIsLight) Color(0xFFDC3545) else Color(0xFFFF6B76)

                val inactiveTintResolver: () -> Color = remember(lightInactiveColor, darkInactiveColor, darkSurfaceFracState) {
                    { lerpColor(lightInactiveColor, darkInactiveColor, darkSurfaceFracState.value.coerceIn(0f, 1f)) }
                }
                val activeTintResolver: () -> Color = remember(
                    lightActiveTint,
                    darkActiveTint,
                    settingsLightActiveTint,
                    settingsDarkActiveTint,
                    darkSurfaceFracState,
                    settingsAccentFracState,
                ) {
                    {
                        val sFrac = settingsAccentFracState.value.coerceIn(0f, 1f)
                        val lTint = if (sFrac <= 0.001f) {
                            lightActiveTint
                        } else if (sFrac >= 0.999f) {
                            settingsLightActiveTint
                        } else {
                            lerpColor(lightActiveTint, settingsLightActiveTint, sFrac)
                        }
                        val dTint = if (sFrac <= 0.001f) {
                            darkActiveTint
                        } else if (sFrac >= 0.999f) {
                            settingsDarkActiveTint
                        } else {
                            lerpColor(darkActiveTint, settingsDarkActiveTint, sFrac)
                        }
                        lerpColor(lTint, dTint, darkSurfaceFracState.value.coerceIn(0f, 1f))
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
                            val livePillW = with(density) { animatedPillWidthState.value.toPx() }.coerceAtLeast(1f)
                            pillIconsClipPath.rewind()
                            pillIconsClipPath.addRoundRect(
                                RoundRect(
                                    left = 0f,
                                    top = barTopPx,
                                    right = livePillW,
                                    bottom = barBottomPx,
                                    cornerRadius = CornerRadius(barHeightPx * 0.5f, barHeightPx * 0.5f),
                                ),
                            )
                            clipPath(pillIconsClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .graphicsLayer {
                            // 与 Dock 玻璃底座严格同步纯 Z 轴景深缩放，保持视觉一体（零 Y 轴偏移，不干扰外层手势命中坐标）
                            val b = buoyancy.value
                            if (abs(b) > 0.0005f) {
                                val zScale = (1f - b * 0.035f).coerceIn(0.94f, 1.045f)
                                scaleX = zScale
                                scaleY = zScale
                            } else {
                                scaleX = 1f
                                scaleY = 1f
                            }
                        },
                    transitionSpec = {
                        (fadeIn(tween(durationMillis = 200)) + scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                        )) togetherWith (fadeOut(tween(durationMillis = 150)) + scaleOut(
                            targetScale = 0.94f,
                            animationSpec = tween(durationMillis = 150),
                        ))
                    },
                    label = "dockBatchContentMorph",
                ) { isBatch ->
                    if (isBatch) {
                        Box(
                            modifier = Modifier.layout { measurable, constraints ->
                                val w = animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
                                val h = constraints.maxHeight.coerceAtLeast(1)
                                val p = measurable.measure(Constraints.fixed(w, h))
                                // Report parent's full constraints.maxWidth so Compose never center-shifts
                                // the narrower pill row rightward by (maxWidth - w)/2!
                                layout(constraints.maxWidth.coerceAtLeast(w), h) {
                                    p.placeRelative(0, 0)
                                }
                            },
                        ) {
                            LiquidDockBatchRow(
                                batchInteractive = !effectiveHidden && isSlideVisible,
                                batchAllSelected = batchAllSelected,
                                batchHasSelection = batchHasSelection,
                                batchSingleSelected = batchSingleSelected,
                                batchDeleteArmed = batchDeleteArmed,
                                activeTint = batchActiveTint,
                                inactiveColor = batchInactiveColor,
                                dangerTint = batchDangerTint,
                                onBatchSelectAll = { currentBatchSelectAll() },
                                onBatchMoveToShelf = { currentBatchMoveToShelf() },
                                onBatchEditSingleBook = { currentBatchEditSingleBook() },
                                onBatchMergeSeries = { currentBatchMergeSeries() },
                                onBatchDelete = { currentBatchDelete() },
                                performTickHaptic = ::performTickHaptic,
                                performConfirmHaptic = ::performConfirmHaptic,
                            )
                        }
                    } else {
                        val showExpandedTabs by remember {
                            derivedStateOf { compactProgressState.value < 0.96f }
                        }
                        val showCompactOrbIcon by remember {
                            derivedStateOf { compactProgressState.value > 0.20f }
                        }
                        val compactOrbInteractive by remember {
                            derivedStateOf {
                                !effectiveHiddenState.value &&
                                    isSlideVisible &&
                                    compactProgressState.value > 0.45f
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (showExpandedTabs) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val t = compactProgressState.value.coerceIn(0f, 1f)
                                            if (t > 0.001f) {
                                                val f = (1f - t * 2.2f).coerceIn(0f, 1f)
                                                alpha = f
                                                val s = 0.86f + 0.14f * f
                                                scaleX = s
                                                scaleY = s
                                            } else {
                                                alpha = 1f
                                                scaleX = 1f
                                                scaleY = 1f
                                            }
                                        }
                                        .pointerInput(destinations.size, effectiveHidden, batchMode) {
                                            if (effectiveHidden || currentBatchMode) return@pointerInput
                                            val bottomGestureGuardPx = 1.5.dp.toPx()
                                            val topHitMarginPx = 3.dp.toPx()
                                            val upSwipeAbortThresholdPx = 22.dp.toPx()
                                            val horizontalDragSlopPx = viewConfiguration.touchSlop * 0.45f
                                            val edgeThresholdPx = 3.dp.toPx()
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = true)
                                                if (slideProgressState.value > 0.05f || compactProgressState.value > 0.35f) {
                                                    return@awaitEachGesture
                                                }

                                        val liveBarWidthPx = max(1f, animatedPillWidthState.value.toPx())
                                        val liveInnerSpan = max(1f, liveBarWidthPx - padPx * 4f)
                                        val livePitchPx = liveInnerSpan / max(1, destinations.size)
                                        val liveTrackStartX = padPx * 2f

                                        fun livePositionAt(xPx: Float): Float {
                                            val pos = (xPx - liveTrackStartX) / livePitchPx - 0.5f
                                            if (pos < 0f) return rubberBand(pos, OVERDRAG)
                                            if (pos > lastIndex) return lastIndex + rubberBand(pos - lastIndex, OVERDRAG)
                                            return pos
                                        }

                                        fun liveIndexAt(pos: Float): Int = pos.roundToInt().coerceIn(0, lastIndex)

                                        val startX = down.position.x
                                        val startY = down.position.y

                                        if (startX < 0f ||
                                            startX > liveBarWidthPx ||
                                            startY < barTopPx - topHitMarginPx ||
                                            startY > barBottomPx - bottomGestureGuardPx
                                        ) {
                                            return@awaitEachGesture
                                        }

                                        val tracker = VelocityTracker()
                                        tracker.addPosition(down.uptimeMillis, down.position)
                                        var dragging = false
                                        var abortedByVerticalGesture = false
                                        var lastX = startX
                                        var wasOverdragging = false
                                        var wasLimitReached = false

                                        val initialIdx = liveIndexAt(livePositionAt(startX))
                                        touchState.pressedIndex = initialIdx
                                        touchState.dropping = false
                                        isDragScrubbing = false
                                        touchState.glowAt = down.position
                                        glowSpread.jumpTo(0f)
                                        glow.springTo(1f, glowInSpring)
                                        if (allowTapDropletLiftState.value) {
                                            lift.springTo(1f, liftUpSpring)
                                        }
                                        buoyancy.springTo(1f, pressSpring)
                                        lens.springTo(initialIdx.toFloat(), travelSpring)

                                        var pointerId = down.id
                                        var committed = true
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                                            if (change == null) {
                                                committed = false
                                                break
                                            }
                                            if (change.isConsumed && !dragging) {
                                                abortedByVerticalGesture = true
                                                committed = false
                                                break
                                            }
                                            val dx = change.position.x
                                            val dy = change.position.y
                                            lastX = dx
                                            val rawDx = dx - startX
                                            val rawDy = dy - startY

                                            tracker.addPosition(change.uptimeMillis, change.position)

                                            if (!dragging) {
                                                if (abs(rawDx) > horizontalDragSlopPx && abs(rawDx) >= abs(rawDy) * 0.75f) {
                                                    dragging = true
                                                    isDragScrubbing = true
                                                    if (allowDragDropletLiftState.value) {
                                                        lift.springTo(1f, liftUpSpring)
                                                    }
                                                    swell.springTo(1f, pressSpring)
                                                    buoyancy.springTo(0f, pressSpring)
                                                } else if (rawDy < -upSwipeAbortThresholdPx && abs(rawDy) > abs(rawDx) * 1.6f) {
                                                    abortedByVerticalGesture = true
                                                    committed = false
                                                    break
                                                }
                                            }

                                            if (!change.pressed) {
                                                committed = true
                                                break
                                            }
                                            pointerId = change.id
                                            touchState.glowAt = change.position
                                            if (dragging) {
                                                val overshoot = dx - dx.coerceIn(0f, liveBarWidthPx)
                                                val isOverdrag = abs(overshoot) > edgeThresholdPx
                                                if (isOverdrag && !wasOverdragging) {
                                                    wasOverdragging = true
                                                    performEdgeHaptic()
                                                } else if (!isOverdrag && wasOverdragging) {
                                                    wasOverdragging = false
                                                }

                                                val maxPullPx = barHeightPx * PULL_LIMIT
                                                stretch.springTo(
                                                    rubberBand(overshoot, maxPullPx),
                                                    trackSpring,
                                                )

                                                val isAtLimit = abs(stretch.value) >= maxPullPx * 0.90f
                                                if (isAtLimit && !wasLimitReached) {
                                                    wasLimitReached = true
                                                    performLimitHaptic()
                                                } else if (!isAtLimit && wasLimitReached) {
                                                    wasLimitReached = false
                                                }

                                                val pos = livePositionAt(dx)
                                                lens.springTo(pos, followSpring)
                                                val idx = liveIndexAt(pos)
                                                if (idx != touchState.pressedIndex) {
                                                    performTickHaptic()
                                                    touchState.pressedIndex = idx
                                                }
                                                change.consume()
                                            }
                                        }

                                        if (abortedByVerticalGesture) {
                                            touchState.pressedIndex = null
                                            touchState.dropping = true
                                            isDragScrubbing = false
                                            lens.springTo(safeSelectedState.value.toFloat(), travelSpring)
                                            lift.springTo(0f, liftDownSpring)
                                            glow.springTo(0f, glowOutSpring)
                                            glowSpread.springTo(1f, glowOutSpring)
                                            stretch.springTo(0f, pressSpring)
                                            swell.springTo(0f, pressSpring)
                                            buoyancy.springTo(0f, pressSpring)
                                            return@awaitEachGesture
                                        }

                                        val currentPressed = touchState.pressedIndex
                                        var releaseVelocityOverride: Float? = null
                                        if (dragging && currentPressed != null && committed) {
                                            val vx = tracker.calculateVelocity().x
                                            val velSlots = (vx / livePitchPx).coerceIn(-12f, 12f)
                                            val endPos = livePositionAt(lastX)
                                            val deltaFromStart = endPos - initialIdx.toFloat()
                                            val lead = (vx / livePitchPx * 0.16f).coerceIn(-1.25f, 1.25f)
                                            var flingIdx = (endPos + lead).roundToInt().coerceIn(0, lastIndex)

                                            if (flingIdx == initialIdx) {
                                                if (abs(deltaFromStart) >= 0.22f && velSlots * deltaFromStart >= -0.4f) {
                                                    flingIdx = (initialIdx + sign(deltaFromStart).toInt()).coerceIn(0, lastIndex)
                                                } else if (abs(velSlots) >= 1.35f && velSlots * deltaFromStart >= -0.05f) {
                                                    flingIdx = (initialIdx + sign(velSlots).toInt()).coerceIn(0, lastIndex)
                                                }
                                            }

                                            if (flingIdx != currentPressed) {
                                                performTickHaptic()
                                                touchState.pressedIndex = flingIdx
                                            }
                                            releaseVelocityOverride = (velSlots * 0.65f + lens.velocity * 0.35f).coerceIn(-10f, 10f)
                                        }

                                        val finalIdx = touchState.pressedIndex
                                        touchState.pressedIndex = null
                                        touchState.dropping = true
                                        isDragScrubbing = false
                                        val currentSelected = safeSelectedState.value
                                        val settleIdx = if (committed && finalIdx != null) finalIdx else currentSelected
                                        lens.springTo(settleIdx.toFloat(), travelSpring, velocityOverride = releaseVelocityOverride)
                                        if (lift.value >= LIFT_SNAP && abs(lens.target - lens.value) <= LIFT_RELEASE) {
                                            touchState.dropping = false
                                            lift.springTo(0f, liftDownSpring)
                                        }
                                        glow.springTo(0f, glowOutSpring)
                                        glowSpread.springTo(1f, glowOutSpring)
                                        stretch.springTo(0f, pressSpring)
                                        swell.springTo(0f, pressSpring)
                                        // iOS Dock Z 轴沉浮回弹：按下压入景深（~0.965x），松手向屏幕外弹性浮起过冲（~1.022x）后稳落 1.0x
                                        buoyancy.springTo(
                                            0f,
                                            buoyancyReboundSpring,
                                            velocityOverride = if (committed && !dragging) -2.8f else 0f,
                                        )

                                        if (committed && finalIdx != null) {
                                            if (finalIdx != currentSelected) {
                                                performConfirmHaptic()
                                            } else {
                                                performTickHaptic()
                                            }
                                            currentOnSelected(finalIdx)
                                        }
                                    }
                                },
                        ) {
                            // 外部未选中图标文字层（静止时跳过 clipPath 离屏裁切，保留语义节点 count = 2）
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        if (isLensSettledAtRestNow()) {
                                            this@drawWithContent.drawContent()
                                        } else {
                                            val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
                                            val r = lensRectPx.height / 2f
                                            cachedInactiveClipPath.reset()
                                            cachedInactiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                            clipPath(cachedInactiveClipPath, clipOp = ClipOp.Difference) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                    }
                                    .padding(
                                        horizontal = (BAR_PADDING_DP * 2f).dp,
                                        vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    destinations.forEachIndexed { idx, dest ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .graphicsLayer {
                                                    if (useZeroLayoutOrbMorph) {
                                                        val deltaW = animatedPillWidthState.value.toPx() - maxWidthState.value.toPx()
                                                        translationX = ((idx + 0.5f) / destinations.size.coerceAtLeast(1)) * deltaW
                                                    } else {
                                                        translationX = 0f
                                                    }
                                                }
                                                .drawWithContent {
                                                    if (!(isLensSettledAtRestNow() && idx == safeSelectedState.value)) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            LiquidDockTabIcon(
                                                idx = idx,
                                                dest = dest,
                                                safeSelectedState = safeSelectedState,
                                                tintProvider = inactiveTintResolver,
                                                modifier = Modifier.size(23.dp),
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            BasicText(
                                                text = dest.label,
                                                style = inactiveLabelStyle,
                                                color = inactiveLabelColorProducer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            // 内部聚焦选中层：
                            // - 静止态零离屏直绘当前高亮项；
                            // - 抬升态（Kyant0 路径）将全行活跃主题色图标与文字无裁切录制进 activeIconsLayer，
                            //   交由上方 LiquidDockDropletOverlay 的单次 Kyant0 7 波段凸透镜统一折射、放大与色散，
                            //   同时在抬升/回落过渡区间（t < 0.985）直接同层补绘未折射高亮图标，彻底消除帧间闪烁与首帧空层！
                            val cachedBridgeLayerPaint = remember { androidx.compose.ui.graphics.Paint() }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onGloballyPositioned { coords ->
                                        activeIconsCoordsState.value = coords
                                    }
                                    .drawWithContent {
                                        val t = lift.value.coerceIn(0f, 1f)
                                        val liftedKyant = useKyantDockDroplet &&
                                            !isDockGlassSuspended &&
                                            isLensLiftedState.value &&
                                            t > 0.005f
                                        if (liftedKyant) {
                                            val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                            if (sz.width > 0 && sz.height > 0) {
                                                val sel = safeSelectedState.value
                                                val darkB = (darkSurfaceFracState.value.coerceIn(0f, 1f) * 20f).roundToInt()
                                                val accentB = (settingsAccentFracState.value.coerceIn(0f, 1f) * 16f).roundToInt()
                                                val tintA = (palette.accentText.toArgb() * 31) + accentB
                                                if (!activeIconsRecordCache.recorded ||
                                                    activeIconsRecordCache.size != sz ||
                                                    activeIconsRecordCache.selectedIdx != sel ||
                                                    activeIconsRecordCache.darkBucket != darkB ||
                                                    activeIconsRecordCache.tintArgb != tintA ||
                                                    activeIconsRecordCache.appIsLight != appIsLight
                                                ) {
                                                    activeIconsLayer.record(size = sz) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                    activeIconsRecordCache.recorded = true
                                                    activeIconsRecordCache.size = sz
                                                    activeIconsRecordCache.selectedIdx = sel
                                                    activeIconsRecordCache.darkBucket = darkB
                                                    activeIconsRecordCache.tintArgb = tintA
                                                    activeIconsRecordCache.appIsLight = appIsLight
                                                }
                                                // In-place seamless unrefracted bridge while Kyant0 droplet alpha
                                                // ramps 0 -> 1 on tap-lift and 1 -> 0 on tap-land: guarantees 100%
                                                // icon opacity with ZERO cross-sibling layer race and ZERO blink,
                                                // and skips completely during full drag (t >= 0.985) for 0ms cost.
                                                if (t < 0.985f) {
                                                    val bridgeAlpha = ((1f - t) / 0.28f).coerceIn(0f, 1f)
                                                    val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
                                                    if (lensRectPx.width > 1f && lensRectPx.height > 1f && bridgeAlpha > 0.005f) {
                                                        val r = lensRectPx.height * 0.5f
                                                        cachedActiveClipPath.reset()
                                                        cachedActiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                                        clipPath(cachedActiveClipPath, clipOp = ClipOp.Intersect) {
                                                            if (bridgeAlpha >= 0.99f) {
                                                                drawLayer(activeIconsLayer)
                                                            } else {
                                                                cachedBridgeLayerPaint.alpha = bridgeAlpha
                                                                drawContext.canvas.saveLayer(lensRectPx, cachedBridgeLayerPaint)
                                                                drawLayer(activeIconsLayer)
                                                                drawContext.canvas.restore()
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            activeIconsRecordCache.recorded = false
                                            if (isLensSettledAtRestNow()) {
                                                this@drawWithContent.drawContent()
                                            } else {
                                                val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
                                                val r = lensRectPx.height / 2f
                                                cachedActiveClipPath.reset()
                                                cachedActiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                                clipPath(cachedActiveClipPath, clipOp = ClipOp.Intersect) {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                        }
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (!useKyantDockDroplet &&
                                                !powerSave &&
                                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                lensContentShader != null &&
                                                isDragScrubbing
                                            ) {
                                                Modifier.graphicsLayer {
                                                    val lifted = lift.value.coerceIn(0f, 1.08f)
                                                    val lensRectPx = computeLensRectPx(size.width)
                                                    if (lifted > 0.005f &&
                                                        lensRectPx.width > 1f &&
                                                        lensRectPx.height > 1f
                                                    ) {
                                                        lensContentShader.setFloatUniform("uLensOrigin", lensRectPx.left, lensRectPx.top)
                                                        lensContentShader.setFloatUniform("uLensSize", lensRectPx.width, lensRectPx.height)
                                                        lensContentShader.setFloatUniform("uLift", lifted)
                                                        lensContentShader.setFloatUniform("uIsDark", darkSurfaceFracState.value.coerceIn(0f, 1f))
                                                        lensContentShader.setFloatUniform("uDensity", this.density)
                                                        renderEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                                                            lensContentShader,
                                                            "uTexture",
                                                        ).asComposeRenderEffect()
                                                    } else {
                                                        renderEffect = null
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(
                                            horizontal = (BAR_PADDING_DP * 2f).dp,
                                            vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
                                        ),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        destinations.forEachIndexed { idx, dest ->
                                            val isCenterAnchorDest = idx == if (destinations.size >= 4) 2 else destinations.size / 2
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .drawWithContent {
                                                        if (!isLensSettledAtRestNow() || idx == safeSelectedState.value) {
                                                            this@drawWithContent.drawContent()
                                                        }
                                                    }
                                                    .graphicsLayer {
                                                        val useAgslZoom = !powerSave &&
                                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                            (useKyantDockDroplet || (lensContentShader != null && isDragScrubbing))
                                                        val magnifyScale = if (useAgslZoom) {
                                                            1f
                                                        } else {
                                                            1f + LENS_MAGNIFY * lift.value.coerceIn(0f, 1.08f)
                                                        }
                                                        scaleX = magnifyScale
                                                        scaleY = magnifyScale
                                                        if (useZeroLayoutOrbMorph) {
                                                            val deltaW = animatedPillWidthState.value.toPx() - maxWidthState.value.toPx()
                                                            translationX = ((idx + 0.5f) / destinations.size.coerceAtLeast(1)) * deltaW
                                                        } else {
                                                            translationX = 0f
                                                        }
                                                    },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                LiquidDockTabIcon(
                                                    idx = idx,
                                                    dest = dest,
                                                    safeSelectedState = safeSelectedState,
                                                    tintProvider = activeTintResolver,
                                                    modifier = Modifier
                                                        .size(23.dp)
                                                        .then(
                                                            if (isCenterAnchorDest && onCenterDestinationCenterXChanged != null) {
                                                                Modifier.onGloballyPositioned { coords ->
                                                                    val orbSettled = orbRevealState.value <= 0.01f || orbRevealState.value >= 0.99f
                                                                    if (orbSettled &&
                                                                        abs(stretch.value) <= 0.5f &&
                                                                        slideProgressState.value <= 0.01f &&
                                                                        compactProgressState.value <= 0.01f &&
                                                                        !currentBatchMode
                                                                    ) {
                                                                        onCenterDestinationCenterXChanged(coords.boundsInRoot().center.x)
                                                                    }
                                                                }
                                                            } else {
                                                                Modifier
                                                            },
                                                        ),
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                BasicText(
                                                    text = dest.label,
                                                    style = activeLabelStyle,
                                                    color = activeLabelColorProducer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                                }
                            }
                            if (showCompactOrbIcon) {
                                val compactDest = destinations[safeSelectedState.value]
                                val compactInteraction = remember { MutableInteractionSource() }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(BAR_HEIGHT_DP.dp)
                                        .graphicsLayer {
                                            val f = ((compactProgressState.value - 0.30f) / 0.55f).coerceIn(0f, 1f)
                                            alpha = f
                                            val s = 0.72f + 0.28f * f
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .semantics {
                                            contentDescription = "展开导航栏"
                                            role = Role.Button
                                        }
                                        .clickable(
                                            interactionSource = compactInteraction,
                                            indication = null,
                                            enabled = compactOrbInteractive,
                                            onClick = {
                                                performConfirmHaptic()
                                                buoyancy.springTo(
                                                    0f,
                                                    buoyancyReboundSpring,
                                                    velocityOverride = -2.8f,
                                                )
                                                val expandAction = latestOnExpandFromCompact.value
                                                    ?: audiobookCompactState?.onExpandFromCompactOrb
                                                expandAction?.invoke()
                                            },
                                        ),
                                ) {
                                    LiquidDockVectorTintIcon(
                                        imageVector = compactDest.filled,
                                        contentDescription = null,
                                        tintProvider = activeTintResolver,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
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
                        orbDragX = orbDragX,
                        orbDragY = orbDragY,
                        vitroBackdrop = vitroBackdrop,
                        nativeFrostedHolder = if (useNativeFrostedDock) dockPreBlurredHolder else null,
                        dockFusionGeo = dockFusionGeo,
                        nativeFrostedBaseTint = appDockTint,
                        appIsLight = appIsLight,
                        blurLevel = blurLevel,
                        darkSurfaceFracState = darkSurfaceFracState,
                        photoOverlayFracState = photoOverlayFracState,
                        adaptiveLuminanceState = smoothedLuminanceState,
                        adaptiveLumWeightState = adaptiveLumWeightState,
                        powerSave = powerSave,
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
                        progressRingStrokePx = progressRingStrokePx,
                        cachedProgressArcStroke = cachedProgressArcStroke,
                        cachedProgressGlowStroke = cachedProgressGlowStroke,
                        showImportCompletedCheck = showImportCompletedCheck,
                        importSpinScale = importSpinScale,
                        importSpinActive = importSpinActive,
                        importSpinAngle = importSpinAngle,
                        lastReportedOrbBoundsState = lastReportedOrbBoundsState,
                        performConfirmHaptic = ::performConfirmHaptic,
                        onBatchExit = { currentBatchExit() },
                        statsDualWallModeState = statsDualWallModeState,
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
                        zeroLayoutMode = true,
                    )
                }
            }
            // D. 抬升/拖拽态 Kyant0 7 波段凸透镜棱镜水滴（置于活跃图标录制层之后，单次 Pass 同步折射胶囊外缘与活跃图标文字！）
            LiquidDockDropletOverlay(
                useVitroDroplet = useVitroDroplet,
                dockSceneBackdrop = dockSceneBackdrop,
                dockKyantBackdrop = if (useKyantDockDroplet) dockKyantBackdrop else null,
                dockActiveIconsBackdrop = if (useKyantDockDroplet) dockActiveIconsBackdrop else null,
                activeIconsLayer = if (useKyantDockDroplet) activeIconsLayer else null,
                activeIconsCoordsState = if (useKyantDockDroplet) activeIconsCoordsState else null,
                activeIconsRecordedProvider = { activeIconsRecordCache.recorded },
                dockPreBlurredHolder = dockPreBlurredHolder,
                batchProgressState = batchProgressState,
                isDockGlassSuspended = isDockGlassSuspended,
                isLensLiftedState = isLensLiftedState,
                lift = lift,
                stretch = stretch,
                glow = glow,
                glowSpread = glowSpread,
                glowAtProvider = { touchState.glowAt },
                animatedPillWidthState = animatedPillWidthState,
                // Constant midpoint pill width across ALL 4 tabs (never changes when `+` orb shows/hides)
                // so Kyant0 DrawBackdropNode + HighlightNode never resize or churn RenderNodes mid-tap!
                targetPillWidthDp = (maxWidth - ((ORB_SIZE_DP + 10f) * 0.5f).dp).coerceAtLeast(240.dp),
                computeLensRectPx = computeLensRectPx,
                appIsLight = appIsLight,
                darkSurfaceFracState = darkSurfaceFracState,
                powerSave = powerSave,
                blurLevel = blurLevel,
                distortionLevel = distortionLevel,
                dockAppearance = dockAppearance,
                lensShellShader = lensShellShader,
                cachedLensShellPaint = cachedLensShellPaint,
            )
        } // close wrapContent Box
    }
}

@Composable
private fun LiquidDockTabIcon(
    idx: Int,
    dest: DockDestination,
    safeSelectedState: State<Int>,
    tintProvider: () -> Color,
    modifier: Modifier = Modifier,
) {
    val isSelected = idx == safeSelectedState.value
    LiquidDockVectorTintIcon(
        imageVector = if (isSelected) dest.filled else dest.outlined,
        contentDescription = dest.label,
        tintProvider = tintProvider,
        modifier = modifier,
    )
}
