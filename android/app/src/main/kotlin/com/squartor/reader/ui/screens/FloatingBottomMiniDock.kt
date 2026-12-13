package com.squartor.reader.ui.screens

import android.os.Build
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.AGSL_KYANT_DOCK_PRISM_DISPERSION_SHADER
import com.squartor.reader.ui.glass.DockActiveIconsBackdrop
import com.squartor.reader.ui.glass.DockBatchedGlassGeometry
import com.squartor.reader.ui.glass.DockSpring
import com.squartor.reader.ui.glass.DockSpringLoopState
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.JELLY_BRAKE
import com.squartor.reader.ui.glass.JELLY_SPEED
import com.squartor.reader.ui.glass.JELLY_SQUASH
import com.squartor.reader.ui.glass.JELLY_STRETCH
import com.squartor.reader.ui.glass.LIFT_RELEASE
import com.squartor.reader.ui.glass.LIFT_SNAP
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.PULL_LIMIT
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.followSpring
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.ios27DockMilkyTintColor
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.jellySpring
import com.squartor.reader.ui.glass.liftDownSpring
import com.squartor.reader.ui.glass.liftUpSpring
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.pressSpring
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rubberBand
import com.squartor.reader.ui.glass.saturate
import com.squartor.reader.ui.glass.trackSpring
import com.squartor.reader.ui.glass.travelSpring
import com.squartor.reader.ui.glass.trueRefractionFusedDockGlass
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

internal enum class UnifiedMiniDockMode {
    None,
    Discovery,
    Shelf,
    StatsPoster,
    StatsAnnotations,
}

private val SHELF_MINI_LABELS = listOf("在读", "未读", "全部")
private val POSTER_MINI_LABELS = listOf("周", "月", "年", "全部")
private val ANNOT_MINI_LABELS = listOf("书签", "划线", "想法")

private val MINI_DOCK_HEIGHT = 44.dp
private val MINI_DOCK_PAD = 4.dp
private val MINI_DOCK_OVERFLOW_PAD = 18.dp
private val MINI_DOCK_MAX_WIDTH = 248.dp
private val MINI_DOCK_LIGHT_INACTIVE_INK = Color(0xFF4A4D57)
private val MINI_DOCK_DARK_INACTIVE_INK = Color(0xFF8C909E)

private fun smoothStep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Single persistent full-app Bottom Floating Mini-Dock (`44.dp` tall, centered `12.dp` above Main Dock):
 * - Shares `LiquidNavigationDock`'s exact single-pass AGSL Liquid Glass shader (`trueRefractionFusedDockGlass`),
 *   creamy porcelain Light frost / velvety Dark smoked tint, and calm slate-grey (`#4A4D57`) Light inactive ink
 *   so there is ZERO flicker, ZERO `AnimatedContent` glass teardown, and 1:1 visual unity with Main Dock.
 * - Continuously morphs pill width & cross-slides inner slots across Tab switches (`Discovery ↔ Shelf ↔ Stats`)
 *   and 3D flips (`ReadingNow ↔ Discovery`, `PosterWall ↔ AnnotationsWall`) in pure GPU draw phase.
 * - Preserves Kyant0 refractive scrub droplet + horizontal-only drag capture on segmented modes, and whole-capsule
 *   canonical `UI_DESIGN_SPEC §4` morph + elastic landing bounce on Discovery popovers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnifiedFloatingBottomMiniDock(
    selectedTabState: State<Int>,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>,
    isShelfBatchDockActive: Boolean,
    hideDockState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    readerFullyOpaque: Boolean,
    appPalette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassBackdrop?,
    dockBottom: Dp,
    // Discovery (Tab 0 Back)
    discoveryVisible: Boolean,
    discoveryPage: Int,
    discoveryMaxPage: Int?,
    discoveryHasNext: Boolean,
    discoveryLoading: Boolean,
    discoveryCategoryLabel: String,
    discoveryCategoryActive: Boolean,
    discoveryCategoryIsRanking: Boolean,
    discoveryLeftVisProvider: () -> Float,
    discoveryCenterVisProvider: () -> Float,
    onDiscoveryLeftPlaced: (Rect) -> Unit,
    onDiscoveryCenterPlaced: (Rect) -> Unit,
    onDiscoveryCategoryClick: () -> Unit,
    onDiscoveryPrevPage: () -> Unit,
    onDiscoveryNextPage: () -> Unit,
    onDiscoveryPageJumpClick: () -> Unit,
    // Shelf (Tab 1)
    shelfVisible: Boolean,
    shelfSelectedIndex: Int,
    onShelfSelectIndex: (Int) -> Unit,
    // Stats PosterWall (Tab 2 Front)
    posterCameraFocused: Boolean,
    posterGranularity: StatsGranularity,
    onPosterSelectGranularity: (StatsGranularity) -> Unit,
    posterBotIsLightState: State<Boolean>?,
    posterBotLuminanceState: State<Float>?,
    // Stats AnnotationsWall (Tab 2 Back)
    annotVisible: Boolean,
    annotSelectedIndex: Int,
    onAnnotSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    lowerToMainDockBottom: Boolean = false,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val homeSearchFlipHost = LocalHomeSearchFlipHost.current
    val statsAdaptiveChrome = LocalStatsAdaptiveChromeHost.current

    val latestBatchActive by rememberUpdatedState(isShelfBatchDockActive)
    val latestReaderOpaque by rememberUpdatedState(readerFullyOpaque)
    val latestDiscoveryVisible by rememberUpdatedState(discoveryVisible)
    val latestShelfVisible by rememberUpdatedState(shelfVisible)
    val latestPosterCameraFocused by rememberUpdatedState(posterCameraFocused)
    val latestAnnotVisible by rememberUpdatedState(annotVisible)
    val latestOnShelfSelect by rememberUpdatedState(onShelfSelectIndex)
    val latestOnPosterSelect by rememberUpdatedState(onPosterSelectGranularity)
    val latestOnAnnotSelect by rememberUpdatedState(onAnnotSelectIndex)
    val latestOnLeftPlaced by rememberUpdatedState(onDiscoveryLeftPlaced)
    val latestOnCenterPlaced by rememberUpdatedState(onDiscoveryCenterPlaced)

    // Discovery dynamic width (compact Scheme A `[ ⊞ 分类 | ‹ 1 › ]`, smoothly animated when label changes)
    val cleanCatLabel = discoveryCategoryLabel.trim().ifEmpty { "分类" }
    val hasMaxPage = discoveryMaxPage != null && discoveryMaxPage > 1
    val pageText = if (hasMaxPage) "$discoveryPage/$discoveryMaxPage" else "$discoveryPage"
    val (targetDiscLeftW, targetDiscRightW) = resolveDiscoveryMiniDockSegmentWidths(
        categoryLabel = cleanCatLabel,
        pageText = pageText,
        hasMaxPage = hasMaxPage,
    )
    val animDiscLeftW by animateDpAsState(
        targetValue = targetDiscLeftW,
        animationSpec = if (powerSave) tween(1) else spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "unifiedMiniDockDiscLeftW",
    )
    val animDiscRightW by animateDpAsState(
        targetValue = targetDiscRightW,
        animationSpec = if (powerSave) tween(1) else spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "unifiedMiniDockDiscRightW",
    )
    val discoveryWidthDp = (animDiscLeftW + animDiscRightW + 1.dp).coerceAtMost(MINI_DOCK_MAX_WIDTH)

    fun widthDpForMode(mode: UnifiedMiniDockMode): Float = when (mode) {
        UnifiedMiniDockMode.Discovery -> discoveryWidthDp.value
        UnifiedMiniDockMode.Shelf -> 200f
        UnifiedMiniDockMode.StatsPoster -> 224f
        UnifiedMiniDockMode.StatsAnnotations -> 200f
        UnifiedMiniDockMode.None -> 200f
    }

    fun resolveModeForTab(tab: Int): UnifiedMiniDockMode = when (tab) {
        0 -> {
            val isDiscoveryFace = homeSearchFlipHost != null && (
                homeSearchFlipHost.isSearchFaceState.value ||
                    homeSearchFlipHost.flipProgressState.floatValue >= 0.5f
                )
            if (isDiscoveryFace && latestDiscoveryVisible) UnifiedMiniDockMode.Discovery else UnifiedMiniDockMode.None
        }
        1 -> if (!latestBatchActive && latestShelfVisible) UnifiedMiniDockMode.Shelf else UnifiedMiniDockMode.None
        2 -> {
            val flipP = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                ?: if (statsAdaptiveChrome?.wallFaceState?.value == StatsWallFace.AnnotationsWall) 1f else 0f
            if (flipP >= 0.5f) {
                if (latestAnnotVisible) UnifiedMiniDockMode.StatsAnnotations else UnifiedMiniDockMode.None
            } else if (!latestPosterCameraFocused) {
                UnifiedMiniDockMode.StatsPoster
            } else {
                UnifiedMiniDockMode.None
            }
        }
        else -> UnifiedMiniDockMode.None
    }

    val globallySuppressedState = remember(hideDockState, showStatsDetailState, showImportPageState) {
        derivedStateOf {
            hideDockState.value ||
                showStatsDetailState.value ||
                showImportPageState.value ||
                latestReaderOpaque
        }
    }

    val settledModeState = remember(
        selectedTabState,
        globallySuppressedState,
        homeSearchFlipHost,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            if (globallySuppressedState.value) {
                UnifiedMiniDockMode.None
            } else {
                resolveModeForTab(selectedTabState.value)
            }
        }
    }

    var lastNonNoneMode by remember {
        mutableStateOf(
            Snapshot.withoutReadObservation { settledModeState.value }
                .takeIf { it != UnifiedMiniDockMode.None }
                ?: UnifiedMiniDockMode.Shelf,
        )
    }
    val curSettledMode = settledModeState.value
    if (!isTabPagerTransitioningState.value && curSettledMode != UnifiedMiniDockMode.None && lastNonNoneMode != curSettledMode) {
        lastNonNoneMode = curSettledMode
    }

    // Internal spring reveal for in-tab visibility toggles (batch mode, search, camera focus, reader hide)
    val internalRevealAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { settledModeState.value != UnifiedMiniDockMode.None }) 1f else 0f)
    }
    val externalHandoffState = remember {
        object {
            var wasExternallyDriven: Boolean = false
        }
    }

    LaunchedEffect(powerSave, statsAdaptiveChrome, homeSearchFlipHost) {
        var prevDrivenExternally = false
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            val isHomeFlipping = !isTrans &&
                selectedTabState.value == 0 &&
                homeSearchFlipHost != null &&
                homeSearchFlipHost.flipProgressState.floatValue in 0.002f..0.998f
            val isStatsFlipping = !isTrans &&
                selectedTabState.value == 2 &&
                statsAdaptiveChrome != null &&
                statsAdaptiveChrome.wallFlipProgressState.floatValue in 0.002f..0.998f
            val isDriven = isTrans || isHomeFlipping || isStatsFlipping
            val showTarget = when {
                globallySuppressedState.value -> false
                isTrans -> resolveModeForTab(transitionToTabState.value) != UnifiedMiniDockMode.None
                isHomeFlipping -> homeSearchFlipHost.flipProgressState.floatValue >= 0.50f && latestDiscoveryVisible
                isStatsFlipping -> if (statsAdaptiveChrome.wallFlipProgressState.floatValue >= 0.50f) {
                    latestAnnotVisible
                } else {
                    !latestPosterCameraFocused
                }
                else -> settledModeState.value != UnifiedMiniDockMode.None
            }
            Triple(showTarget, isDriven, settledModeState.value)
        }.collectLatest { (show, isDrivenExternally, mode) ->
            if (isDrivenExternally) {
                prevDrivenExternally = true
                externalHandoffState.wasExternallyDriven = true
                // Pre-align internalRevealAnim to the destination tab's resting visibility while
                // external transition progress drives live rise, eliminating any 1-frame vanish or ghost drop on settle.
                val targetVal = if (show) 1f else 0f
                if (abs(internalRevealAnim.value - targetVal) > 0.005f) {
                    internalRevealAnim.snapTo(targetVal)
                }
                return@collectLatest
            }
            if (prevDrivenExternally) {
                prevDrivenExternally = false
                val settledVal = if (show) 1f else 0f
                if (abs(internalRevealAnim.value - settledVal) > 0.005f) {
                    internalRevealAnim.snapTo(settledVal)
                }
                externalHandoffState.wasExternallyDriven = false
                return@collectLatest
            }
            externalHandoffState.wasExternallyDriven = false
            if (powerSave) {
                internalRevealAnim.snapTo(if (show) 1f else 0f)
            } else if (show) {
                internalRevealAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 480f,
                        visibilityThreshold = 0.002f,
                    ),
                )
            } else {
                if (statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true && mode == UnifiedMiniDockMode.None) {
                    internalRevealAnim.snapTo(0f)
                } else {
                    internalRevealAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 540f,
                            visibilityThreshold = 0.004f,
                        ),
                    )
                }
            }
        }
    }

    // Drop-down offset for Stats pureAllShowcaseMode (and future scroll-down dock lowering)
    val mainDockBottom = dockBottom
    val normalPillBottom = mainDockBottom + 62.dp + 12.dp
    val dropDistancePx = with(density) { (normalPillBottom - mainDockBottom).coerceAtLeast(0.dp).toPx() }
    val isPureAllShowcase = settledModeState.value == UnifiedMiniDockMode.StatsPoster &&
        statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true
    val shouldDropToBottom = isPureAllShowcase || (lowerToMainDockBottom && settledModeState.value != UnifiedMiniDockMode.None)
    val dropProgressState = animateFloatAsState(
        targetValue = if (shouldDropToBottom) 1f else 0f,
        animationSpec = if (powerSave) {
            tween(durationMillis = 1)
        } else {
            spring(
                dampingRatio = 0.84f,
                stiffness = if (shouldDropToBottom) 400f else 540f,
                visibilityThreshold = 0.002f,
            )
        },
        label = "unifiedMiniDockDropProgress",
    )

    // Discovery popovers now use Stretch liquid-neck choreography: the Mini-Dock stays intact in place,
    // sags/recoils physically with the liquid bridge, and hands back atomically without an artificial bounce.

    // Continuous morph math evaluated in draw/graphicsLayer phase (0 per-frame recompositions!)
    fun evalLiveRise(): Float {
        if (globallySuppressedState.value) return internalRevealAnim.value.coerceIn(0f, 1f)
        val isTrans = isTabPagerTransitioningState.value
        val fromTab = transitionFromTabState.value
        val toTab = transitionToTabState.value
        if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
            externalHandoffState.wasExternallyDriven = true
            val t = transitionProgressState.value.coerceIn(0f, 1f)
            val s = smoothStep(t)
            val fromMode = resolveModeForTab(fromTab)
            val toMode = resolveModeForTab(toTab)
            return when {
                fromMode != UnifiedMiniDockMode.None && toMode != UnifiedMiniDockMode.None -> 1f
                fromMode == UnifiedMiniDockMode.None && toMode != UnifiedMiniDockMode.None -> s
                fromMode != UnifiedMiniDockMode.None && toMode == UnifiedMiniDockMode.None -> 1f - s
                else -> 0f
            }
        }
        val tab = selectedTabState.value
        if (tab == 0 && homeSearchFlipHost != null) {
            val fp = homeSearchFlipHost.flipProgressState.floatValue.coerceIn(0f, 1f)
            if (fp in 0.002f..0.998f) {
                externalHandoffState.wasExternallyDriven = true
                // Smooth Parallax Dissolve handoff across fp in [0.12, 0.88] with zero 90° delay pop-in.
                return if (latestDiscoveryVisible && fp >= 0.12f) {
                    smoothStep((fp - 0.12f) / 0.76f)
                } else {
                    0f
                }
            }
        }
        if (tab == 2 && statsAdaptiveChrome != null) {
            val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            if (fp in 0.002f..0.998f) {
                externalHandoffState.wasExternallyDriven = true
                val pAvail = !latestPosterCameraFocused
                val aAvail = latestAnnotVisible
                return when {
                    pAvail && aAvail -> 1f
                    pAvail -> 1f - smoothStep(fp)
                    aAvail -> smoothStep(fp)
                    else -> 0f
                }
            }
        }
        if (externalHandoffState.wasExternallyDriven) {
            // Synchronous draw-phase bridge: holds the exact settled visibility across the 1-frame window
            // between `isTabPagerTransitioningState` flipping false and LaunchedEffect snapping `internalRevealAnim`.
            val targetRise = if (settledModeState.value != UnifiedMiniDockMode.None) 1f else 0f
            if (abs(internalRevealAnim.value - targetRise) <= 0.02f) {
                externalHandoffState.wasExternallyDriven = false
                return internalRevealAnim.value.coerceIn(0f, 1f)
            }
            return targetRise
        }
        return internalRevealAnim.value.coerceIn(0f, 1f)
    }

    fun evalLiveWidthDp(): Float {
        if (!globallySuppressedState.value) {
            val isTrans = isTabPagerTransitioningState.value
            val fromTab = transitionFromTabState.value
            val toTab = transitionToTabState.value
            if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                val s = smoothStep(transitionProgressState.value.coerceIn(0f, 1f))
                val fromMode = resolveModeForTab(fromTab)
                val toMode = resolveModeForTab(toTab)
                return when {
                    fromMode != UnifiedMiniDockMode.None && toMode != UnifiedMiniDockMode.None ->
                        lerp(widthDpForMode(fromMode), widthDpForMode(toMode), s)
                    toMode != UnifiedMiniDockMode.None -> widthDpForMode(toMode)
                    fromMode != UnifiedMiniDockMode.None -> widthDpForMode(fromMode)
                    else -> widthDpForMode(lastNonNoneMode)
                }
            }
            if (selectedTabState.value == 2 && statsAdaptiveChrome != null) {
                val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp in 0.002f..0.998f) {
                    val pAvail = !latestPosterCameraFocused
                    val aAvail = latestAnnotVisible
                    return when {
                        pAvail && aAvail -> lerp(224f, 200f, smoothStep(fp))
                        aAvail -> 200f
                        else -> 224f
                    }
                }
            }
            if (selectedTabState.value == 0 && homeSearchFlipHost != null) {
                val fp = homeSearchFlipHost.flipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp > 0.002f && latestDiscoveryVisible) {
                    return discoveryWidthDp.value
                }
            }
        }
        val activeRestMode = settledModeState.value.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode
        return widthDpForMode(activeRestMode).coerceIn(180f, MINI_DOCK_MAX_WIDTH.value)
    }

    fun evalPhotoWallWeight(): Float {
        if (!globallySuppressedState.value) {
            val isTrans = isTabPagerTransitioningState.value
            val fromTab = transitionFromTabState.value
            val toTab = transitionToTabState.value
            if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                val s = smoothStep(transitionProgressState.value.coerceIn(0f, 1f))
                val fromIsPoster = resolveModeForTab(fromTab) == UnifiedMiniDockMode.StatsPoster
                val toIsPoster = resolveModeForTab(toTab) == UnifiedMiniDockMode.StatsPoster
                return lerp(if (fromIsPoster) 1f else 0f, if (toIsPoster) 1f else 0f, s)
            }
            if (selectedTabState.value == 2 && statsAdaptiveChrome != null) {
                val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp in 0.002f..0.998f) {
                    return (1f - smoothStep(fp)).coerceIn(0f, 1f)
                }
            }
        }
        val restMode = settledModeState.value.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode
        return if (restMode == UnifiedMiniDockMode.StatsPoster) 1f else 0f
    }

    fun evalModeVisual(mode: UnifiedMiniDockMode): Pair<Float, Float> {
        // Returns (alpha [0..1], slideOffsetDp)
        if (!globallySuppressedState.value) {
            val isTrans = isTabPagerTransitioningState.value
            val fromTab = transitionFromTabState.value
            val toTab = transitionToTabState.value
            if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                val t = transitionProgressState.value.coerceIn(0f, 1f)
                val dir = if (toTab > fromTab) 1f else -1f
                val fromMode = resolveModeForTab(fromTab)
                val toMode = resolveModeForTab(toTab)
                return when {
                    fromMode == mode && toMode == mode -> 1f to 0f
                    fromMode != UnifiedMiniDockMode.None && toMode != UnifiedMiniDockMode.None -> when (mode) {
                        fromMode -> (1f - t / 0.62f).coerceIn(0f, 1f) to (-dir * 10f * t)
                        toMode -> ((t - 0.14f) / 0.64f).coerceIn(0f, 1f) to (dir * 10f * (1f - t))
                        else -> 0f to 0f
                    }
                    toMode == mode -> 1f to 0f
                    fromMode == mode -> 1f to 0f
                    else -> 0f to 0f
                }
            }
            if (selectedTabState.value == 2 && statsAdaptiveChrome != null) {
                val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp in 0.002f..0.998f) {
                    return when (mode) {
                        UnifiedMiniDockMode.StatsPoster -> (1f - (fp - 0.12f) / 0.44f).coerceIn(0f, 1f) to (-10f * fp)
                        UnifiedMiniDockMode.StatsAnnotations -> ((fp - 0.44f) / 0.44f).coerceIn(0f, 1f) to (10f * (1f - fp))
                        else -> 0f to 0f
                    }
                }
            }
            if (selectedTabState.value == 0 && homeSearchFlipHost != null) {
                val fp = homeSearchFlipHost.flipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp > 0.002f && latestDiscoveryVisible) {
                    return if (mode == UnifiedMiniDockMode.Discovery) 1f to 0f else 0f to 0f
                }
            }
        }
        val restMode = settledModeState.value.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode
        return if (mode == restMode) 1f to 0f else 0f to 0f
    }

    // Coarse mount state (only changes on mode entry/exit, NOT per-frame!)
    val mountedModesState = remember(
        selectedTabState,
        isTabPagerTransitioningState,
        transitionFromTabState,
        transitionToTabState,
        homeSearchFlipHost,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            val active = HashSet<UnifiedMiniDockMode>(2)
            if (isTabPagerTransitioningState.value) {
                val fm = resolveModeForTab(transitionFromTabState.value)
                val tm = resolveModeForTab(transitionToTabState.value)
                if (fm != UnifiedMiniDockMode.None) active.add(fm)
                if (tm != UnifiedMiniDockMode.None) active.add(tm)
            } else {
                val tab = selectedTabState.value
                val restMode = settledModeState.value.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode
                if (tab == 2 && statsAdaptiveChrome != null) {
                    val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue
                    if (fp in 0.002f..0.998f) {
                        if (!latestPosterCameraFocused) active.add(UnifiedMiniDockMode.StatsPoster)
                        if (latestAnnotVisible) active.add(UnifiedMiniDockMode.StatsAnnotations)
                    } else if (restMode != UnifiedMiniDockMode.None) {
                        active.add(restMode)
                    }
                } else if (tab == 0 && homeSearchFlipHost != null &&
                    homeSearchFlipHost.flipProgressState.floatValue > 0.002f &&
                    latestDiscoveryVisible
                ) {
                    active.add(UnifiedMiniDockMode.Discovery)
                } else if (restMode != UnifiedMiniDockMode.None) {
                    active.add(restMode)
                }
            }
            active
        }
    }

    val isActiveNowState = remember(settledModeState, isTabPagerTransitioningState, internalRevealAnim) {
        derivedStateOf {
            settledModeState.value != UnifiedMiniDockMode.None ||
                isTabPagerTransitioningState.value ||
                internalRevealAnim.value > 0.005f ||
                evalLiveRise() > 0.005f
        }
    }
    var hasEverActivated by remember { mutableStateOf(Snapshot.withoutReadObservation { isActiveNowState.value }) }
    if (!hasEverActivated && isActiveNowState.value) {
        hasEverActivated = true
    }
    if (!hasEverActivated) return

    // PhotoWall adaptive light fraction (used strictly when StatsPoster weight > 0)
    val miniDockAdaptiveEasing = remember { CubicBezierEasing(0.32f, 0.0f, 0.20f, 1.0f) }
    val usesGlassMiniDock = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val posterLightFracAnim = remember {
        val initLight = Snapshot.withoutReadObservation { posterBotIsLightState?.value } ?: false
        Animatable(if (initLight) 1f else 0f)
    }
    LaunchedEffect(posterBotIsLightState, powerSave, usesGlassMiniDock) {
        if (posterBotIsLightState == null) return@LaunchedEffect
        snapshotFlow { posterBotIsLightState.value }
            .distinctUntilChanged()
            .collectLatest { isLight ->
                val target = if (isLight) 1f else 0f
                if (powerSave || !usesGlassMiniDock) {
                    posterLightFracAnim.snapTo(target)
                } else if (abs(posterLightFracAnim.value - target) > 0.001f) {
                    posterLightFracAnim.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 320, easing = miniDockAdaptiveEasing),
                    )
                }
            }
    }

    // 144Hz Choreographer + DockSpring liquid bubble physics engine (1:1 parity with LiquidNavigationDock):
    // real spring follow, flick VelocityTracker momentum, velocity-stretch & braking-squash jelly, and arrival-locked landing!
    val shelfIdx = shelfSelectedIndex.coerceIn(0, SHELF_MINI_LABELS.lastIndex)
    val posterIdx = StatsGranularity.entries.indexOf(posterGranularity).coerceIn(0, POSTER_MINI_LABELS.lastIndex)
    val annotIdx = annotSelectedIndex.coerceIn(0, ANNOT_MINI_LABELS.lastIndex)
    val shelfLens = remember { DockSpring(shelfIdx.toFloat()) }
    val posterLens = remember { DockSpring(posterIdx.toFloat()) }
    val annotLens = remember { DockSpring(annotIdx.toFloat()) }

    val liftSpringVal = remember { DockSpring(0f) }
    val swellSpringVal = remember { DockSpring(0f) }
    val buoyancySpringVal = remember { DockSpring(0f) }
    val stretchSpringVal = remember { DockSpring(0f) }
    val jellySpringVal = remember { DockSpring(0f) }
    val bubbleTouchState = remember {
        object {
            var pointerActive: Boolean = false
            var dropping: Boolean = false
            var activeMode: UnifiedMiniDockMode? = null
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

                shelfLens.step(dt)
                posterLens.step(dt)
                annotLens.step(dt)
                liftSpringVal.step(dt)
                swellSpringVal.step(dt)
                buoyancySpringVal.step(dt)
                stretchSpringVal.step(dt)
                jellySpringVal.step(dt)

                val drivingLens = when (bubbleTouchState.activeMode) {
                    UnifiedMiniDockMode.Shelf -> shelfLens
                    UnifiedMiniDockMode.StatsPoster -> posterLens
                    UnifiedMiniDockMode.StatsAnnotations -> annotLens
                    else -> when {
                        shelfLens.isActive -> shelfLens
                        posterLens.isActive -> posterLens
                        annotLens.isActive -> annotLens
                        else -> null
                    }
                }
                if (drivingLens != null && (drivingLens.isActive || jellySpringVal.isActive)) {
                    val v = drivingLens.velocity
                    val braking = max(0f, -drivingLens.acceleration * sign(v))
                    val jellyTarget = JELLY_STRETCH * saturate(abs(v) / JELLY_SPEED) -
                        JELLY_SQUASH * saturate(braking / JELLY_BRAKE)
                    if (abs(jellyTarget - jellySpringVal.target) > 0.001f) {
                        jellySpringVal.springTo(jellyTarget, jellySpring)
                    }
                } else if (abs(jellySpringVal.target) > 0.001f) {
                    jellySpringVal.springTo(0f, jellySpring)
                }

                if (bubbleTouchState.dropping && !bubbleTouchState.pointerActive && liftSpringVal.value >= LIFT_SNAP) {
                    val arrived = drivingLens == null || abs(drivingLens.target - drivingLens.value) <= LIFT_RELEASE
                    if (arrived) {
                        bubbleTouchState.dropping = false
                        liftSpringVal.springTo(0f, liftDownSpring)
                    }
                }

                val anyActive = shelfLens.isActive ||
                    posterLens.isActive ||
                    annotLens.isActive ||
                    liftSpringVal.isActive ||
                    swellSpringVal.isActive ||
                    buoyancySpringVal.isActive ||
                    stretchSpringVal.isActive ||
                    jellySpringVal.isActive ||
                    (bubbleTouchState.dropping && liftSpringVal.value > 0.001f)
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
        shelfLens.onActive = ensureSpringLoop
        posterLens.onActive = ensureSpringLoop
        annotLens.onActive = ensureSpringLoop
        liftSpringVal.onActive = ensureSpringLoop
        swellSpringVal.onActive = ensureSpringLoop
        buoyancySpringVal.onActive = ensureSpringLoop
        stretchSpringVal.onActive = ensureSpringLoop
        jellySpringVal.onActive = ensureSpringLoop
        onDispose {
            choreographer.removeFrameCallback(frameCallback)
            loopState.running = false
            loopState.lastFrameNanos = 0L
            shelfLens.onActive = null
            posterLens.onActive = null
            annotLens.onActive = null
            liftSpringVal.onActive = null
            swellSpringVal.onActive = null
            buoyancySpringVal.onActive = null
            stretchSpringVal.onActive = null
            jellySpringVal.onActive = null
        }
    }

    LaunchedEffect(shelfIdx, powerSave) {
        if (!bubbleTouchState.pointerActive && abs(shelfLens.target - shelfIdx.toFloat()) > 0.01f) {
            if (powerSave || settledModeState.value != UnifiedMiniDockMode.Shelf) {
                shelfLens.jumpTo(shelfIdx.toFloat())
            } else {
                bubbleTouchState.activeMode = UnifiedMiniDockMode.Shelf
                bubbleTouchState.dropping = true
                liftSpringVal.springTo(1f, liftUpSpring)
                shelfLens.springTo(shelfIdx.toFloat(), travelSpring)
            }
        }
    }
    LaunchedEffect(posterIdx, powerSave) {
        if (!bubbleTouchState.pointerActive && abs(posterLens.target - posterIdx.toFloat()) > 0.01f) {
            if (powerSave || settledModeState.value != UnifiedMiniDockMode.StatsPoster) {
                posterLens.jumpTo(posterIdx.toFloat())
            } else {
                bubbleTouchState.activeMode = UnifiedMiniDockMode.StatsPoster
                bubbleTouchState.dropping = true
                liftSpringVal.springTo(1f, liftUpSpring)
                posterLens.springTo(posterIdx.toFloat(), travelSpring)
            }
        }
    }
    LaunchedEffect(annotIdx, powerSave) {
        if (!bubbleTouchState.pointerActive && abs(annotLens.target - annotIdx.toFloat()) > 0.01f) {
            if (powerSave || settledModeState.value != UnifiedMiniDockMode.StatsAnnotations) {
                annotLens.jumpTo(annotIdx.toFloat())
            } else {
                bubbleTouchState.activeMode = UnifiedMiniDockMode.StatsAnnotations
                bubbleTouchState.dropping = true
                liftSpringVal.springTo(1f, liftUpSpring)
                annotLens.springTo(annotIdx.toFloat(), travelSpring)
            }
        }
    }

    // Unified Main-Dock palette tokens (calm slate grey `#4A4D57` in Light Mode — zero dirty black clash!)
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val lightSelectedInk = remember(appPalette) {
        buildAdaptiveGlassPalette(appPalette, isLightSurface = true).accentText
    }
    val darkSelectedInk = remember(appPalette.primarySoft) {
        lerpColor(appPalette.primarySoft, Color.White, 0.26f)
    }
    val lightRestPillFill = remember(appPalette.primary, appPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = appPalette, blurLevel = blurLevel, isDark = false, isPhotoWall = false)
    }
    val darkPhotoRestPillFill = remember(appPalette.primary, appPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = appPalette, blurLevel = blurLevel, isDark = true, isPhotoWall = true)
    }
    val darkBaseRestPillFill = remember(appPalette.primary, appPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = appPalette, blurLevel = blurLevel, isDark = true, isPhotoWall = false)
    }
    val darkPhotoInactiveInk = Color.White.copy(alpha = 0.84f)
    val fallbackBorderColor = ios27ContrastBorderColor(palette = appPalette)

    val selectedLabelStyle = remember {
        TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val unselectedLabelStyle = remember {
        TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }

    // Resolve Main Dock's exact single-pass AGSL pre-blurred backdrop (zero Vitro teardown / zero flicker!)
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val dockPreBlurredHolder = remember(backdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(backdrop, preBlurredBackdrops)
    }
    val useSinglePassAgslMini = !powerSave &&
        surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        dockPreBlurredHolder != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val agslHolder = if (useSinglePassAgslMini) dockPreBlurredHolder else null
    val isolatedFallbackBackdrop = rememberIsolatedVitroBackdrop(if (agslHolder != null) null else backdrop)

    val miniDockGlassGeo = remember { DockBatchedGlassGeometry() }
    SideEffect {
        miniDockGlassGeo.centerZeroLayoutPill = true
        miniDockGlassGeo.orbVisibleProvider = { false }
        miniDockGlassGeo.zeroLayoutPillWidthPxProvider = { with(density) { evalLiveWidthDp().dp.toPx() } }
        miniDockGlassGeo.zeroLayoutStretchPxProvider = { stretchSpringVal.value }
    }

    val useKyantDroplet = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // Match LiquidNavigationDock 1:1: always record miniDockKyantBackdrop with Auto compositing so HWUI never
    // wipes the RenderNode across width transitions, and composite active labels into the SAME 7-band prism pass!
    val miniDockKyantBackdrop = rememberLayerBackdrop {
        drawContent()
    }
    val miniDockActiveLabelsLayer = rememberGraphicsLayer()
    val miniDockActiveLabelsCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val miniDockActiveLabelsBackdrop = remember(miniDockActiveLabelsLayer, miniDockActiveLabelsCoordsState) {
        DockActiveIconsBackdrop(
            layer = miniDockActiveLabelsLayer,
            layerCoordsState = miniDockActiveLabelsCoordsState,
        )
    }
    val activeLabelsCache = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            var mode: UnifiedMiniDockMode? = null
            var lightBucket = -1
            var isLightApp = false
        }
    }
    val cachedBridgeLayerPaint = remember { Paint() }
    val staticDropletHighlight = remember(appPalette.isLight) {
        Highlight.Default.copy(alpha = if (appPalette.isLight) 0.56f else 0.72f)
    }

    LaunchedEffect(isTabPagerTransitioningState.value) {
        if (isTabPagerTransitioningState.value) {
            bubbleTouchState.pointerActive = false
            bubbleTouchState.dropping = false
            bubbleTouchState.activeMode = null
            liftSpringVal.jumpTo(0f)
            swellSpringVal.jumpTo(0f)
            buoyancySpringVal.jumpTo(0f)
            stretchSpringVal.jumpTo(0f)
            jellySpringVal.jumpTo(0f)
        }
    }

    val padPx = with(density) { MINI_DOCK_PAD.toPx() }
    val barHeightPx = with(density) { MINI_DOCK_HEIGHT.toPx() }
    val overflowPadPx = with(density) { MINI_DOCK_OVERFLOW_PAD.toPx() }
    val growthPx = with(density) { 6.5.dp.toPx() }
    val riseOffsetPx = with(density) { 66.dp.toPx() }
    val dockTopRimOffsetFromBoxBottomPx = with(density) { 3.dp.toPx() }
    val clipHorizontalMarginPx = with(density) { 64.dp.toPx() }

    val activeSegmentedMode = when (curSettledMode) {
        UnifiedMiniDockMode.Shelf,
        UnifiedMiniDockMode.StatsPoster,
        UnifiedMiniDockMode.StatsAnnotations,
        -> curSettledMode
        else -> null
    }
    val activeSegLabels = when (activeSegmentedMode) {
        UnifiedMiniDockMode.Shelf -> SHELF_MINI_LABELS
        UnifiedMiniDockMode.StatsPoster -> POSTER_MINI_LABELS
        UnifiedMiniDockMode.StatsAnnotations -> ANNOT_MINI_LABELS
        else -> emptyList()
    }
    val activeSegSlotWidthDp = when (activeSegmentedMode) {
        UnifiedMiniDockMode.StatsPoster -> 54.dp
        else -> 64.dp
    }
    val activeSegLens = when (activeSegmentedMode) {
        UnifiedMiniDockMode.Shelf -> shelfLens
        UnifiedMiniDockMode.StatsPoster -> posterLens
        UnifiedMiniDockMode.StatsAnnotations -> annotLens
        else -> shelfLens
    }
    val activeSegSelectedIdx = when (activeSegmentedMode) {
        UnifiedMiniDockMode.Shelf -> shelfIdx
        UnifiedMiniDockMode.StatsPoster -> posterIdx
        UnifiedMiniDockMode.StatsAnnotations -> annotIdx
        else -> 0
    }
    val latestActiveSegMode by rememberUpdatedState(activeSegmentedMode)
    val latestActiveSegIdx by rememberUpdatedState(activeSegSelectedIdx)
    val activeSegSlotWidthPx = with(density) { activeSegSlotWidthDp.toPx() }

    fun rubberBandOverdrag(over: Float, limit: Float): Float {
        val a = abs(over)
        val s = if (over >= 0f) 1f else -1f
        return s * (limit * a) / (a + limit * 1.4f)
    }

    fun posToIndex(xPx: Float, slotWPx: Float, lastIdx: Int): Float {
        val raw = ((xPx - padPx) / slotWPx) - 0.5f
        return when {
            raw < 0f -> rubberBandOverdrag(raw, 0.36f)
            raw > lastIdx -> lastIdx + rubberBandOverdrag(raw - lastIdx, 0.36f)
            else -> raw
        }
    }

    fun evalEffectiveDarkFrac(): Float {
        val cleanDark = if (appPalette.isLight) 0f else 1f
        val photoW = evalPhotoWallWeight()
        if (photoW <= 0.003f) return cleanDark
        val posterDark = if (usesGlassMiniDock) (1f - posterLightFracAnim.value).coerceIn(0f, 1f) else cleanDark
        return lerp(cleanDark, posterDark, photoW)
    }

    fun evalEffectiveLightFrac(): Float = (1f - evalEffectiveDarkFrac()).coerceIn(0f, 1f)

    // Exact 12.dp vertical gap above Main Navigation Dock (62.dp height), minus 18.dp overflow padding
    val miniDockOuterBottomPad = (mainDockBottom + 62.dp + 12.dp - MINI_DOCK_OVERFLOW_PAD).coerceAtLeast(0.dp)
    val capsuleClipPath = remember { Path() }
    val pillContainerCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun publishDiscoveryAnchorIfReady() {
        val coords = pillContainerCoordsRef[0]?.takeIf { it.isAttached } ?: return
        if (settledModeState.value != UnifiedMiniDockMode.Discovery || isTabPagerTransitioningState.value) return
        val fullRect = coords.boundsInRoot()
        if (fullRect.isEmpty) return
        val liveW = with(density) { discoveryWidthDp.toPx() }.coerceAtMost(fullRect.width)
        val insetX = (fullRect.width - liveW) * 0.5f
        val pillLeft = fullRect.left + insetX
        val pillRight = fullRect.right - insetX
        val leftZoneW = with(density) { animDiscLeftW.toPx() }.coerceIn(28f, (liveW - 28f).coerceAtLeast(28f))
        val padPxH = with(density) { 4.dp.toPx() }
        val divPx = with(density) { 1.dp.toPx() }
        val chevronPx = with(density) { 34.dp.toPx() }
        // Exact sub-button bounds: left `分类` zone & right-center page number (`1`) inside `< 1 >`.
        val leftAnchorRect = Rect(
            left = (pillLeft + padPxH).coerceAtMost(pillRight - 16f),
            top = fullRect.top,
            right = (pillLeft + leftZoneW).coerceIn(pillLeft + 24f, pillRight),
            bottom = fullRect.bottom,
        )
        val pageLeft = (pillLeft + leftZoneW + divPx + chevronPx).coerceIn(pillLeft + leftZoneW, (pillRight - chevronPx - 12f).coerceAtLeast(pillLeft + leftZoneW))
        val pageRight = (pillRight - padPxH - chevronPx).coerceAtLeast(pageLeft + 24f).coerceAtMost(pillRight)
        val pageAnchorRect = Rect(
            left = pageLeft,
            top = fullRect.top,
            right = pageRight,
            bottom = fullRect.bottom,
        )
        latestOnLeftPlaced(leftAnchorRect)
        latestOnCenterPlaced(pageAnchorRect)
    }
    LaunchedEffect(curSettledMode, discoveryWidthDp, isTabPagerTransitioningState.value) {
        if (curSettledMode == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
            publishDiscoveryAnchorIfReady()
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(bottom = miniDockOuterBottomPad)
            .offset {
                val dropY = (dropDistancePx * dropProgressState.value).roundToInt()
                IntOffset(0, dropY)
            }
            .width(MINI_DOCK_MAX_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2)
            .height(MINI_DOCK_HEIGHT + MINI_DOCK_OVERFLOW_PAD * 2)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isActiveNowState.value) {
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {
                        placeable.placeRelative(-10000, -10000)
                    }
                }
            }
            .drawWithContent {
                val p = evalLiveRise()
                val revealAlpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot = true)
                val dropP = dropProgressState.value
                if (revealAlpha <= 0.004f || (settledModeState.value == UnifiedMiniDockMode.None && dropP > 0.02f && !isTabPagerTransitioningState.value)) {
                    return@drawWithContent
                }
                // Clip cleanly at Main Dock's top rim during rise/retract; disable clip when intentionally dropped to Main Dock bottom
                if (!shouldDropToBottom && dropP < 0.02f) {
                    val clipBottomY = (size.height - dockTopRimOffsetFromBoxBottomPx).coerceAtLeast(0f)
                    if (clipBottomY <= 0.5f) return@drawWithContent
                    clipRect(
                        left = -clipHorizontalMarginPx,
                        top = -clipHorizontalMarginPx,
                        right = size.width + clipHorizontalMarginPx,
                        bottom = clipBottomY,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = evalLiveRise()
                    val revealAlpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot = true)
                    val discPopoverVis = if (settledModeState.value == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
                        minOf(discoveryLeftVisProvider(), discoveryCenterVisProvider()).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    translationY = (1f - p) * riseOffsetPx
                    val riseScale = 0.80f + 0.20f * p.coerceIn(0f, 1.06f)
                    scaleX = riseScale
                    scaleY = riseScale
                    alpha = (revealAlpha * discPopoverVis).coerceIn(0f, 1f)
                },
        ) {
            // Layer A: Single Persistent Liquid Glass Shell + Continuous Cross-Morphing Slot Content
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useKyantDroplet) {
                            Modifier
                                .drawBehind {
                                    if (liftSpringVal.value > 0.008f) {
                                        activeSegLens.value
                                    }
                                }
                                .layerBackdrop(miniDockKyantBackdrop)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(MINI_DOCK_MAX_WIDTH)
                        .height(MINI_DOCK_HEIGHT)
                        .onGloballyPositioned { coords ->
                            pillContainerCoordsRef[0] = coords
                            miniDockGlassGeo.updatePillCoords(coords)
                            if (settledModeState.value == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
                                publishDiscoveryAnchorIfReady()
                            }
                        }
                        .then(
                            if (agslHolder != null) {
                                Modifier.trueRefractionFusedDockGlass(
                                    geometry = miniDockGlassGeo,
                                    holder = agslHolder,
                                    fusionSpacing = 0.dp,
                                    appIsLight = appPalette.isLight,
                                    blurLevel = blurLevel,
                                    darkSurfaceFracProvider = { evalEffectiveDarkFrac() },
                                    buoyancyProvider = { buoyancySpringVal.value - swellSpringVal.value * 0.6f },
                                    adaptiveVeilProvider = {
                                        val photoW = evalPhotoWallWeight()
                                        val cleanW = 1f - photoW
                                        val lf = evalEffectiveLightFrac()
                                        val lum = posterBotLuminanceState?.value ?: (if (lf > 0.5f) 0.84f else 0.28f)
                                        val photoVeil = if (photoW > 0.004f) {
                                            val raw = Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor(
                                                appIsLight = appPalette.isLight,
                                                blurLevel = blurLevel,
                                                lightFrac = lf,
                                                luminance = lum,
                                                standaloneNeutralVitro = true,
                                            )
                                            raw.copy(alpha = (raw.alpha * photoW).coerceIn(0f, 0.90f))
                                        } else {
                                            Color.Transparent
                                        }
                                        // On clean Light Mode pages (Discovery / Shelf / Annotations), add soft milky
                                        // porcelain frost matching Main Dock's calm readability over colorful covers.
                                        val cleanLightVeil = if (appPalette.isLight && cleanW > 0.004f) {
                                            Color(0xFFFAFAFC).copy(alpha = (0.28f * cleanW).coerceIn(0f, 0.30f))
                                        } else {
                                            Color.Transparent
                                        }
                                        when {
                                            photoVeil.alpha <= 0.003f -> cleanLightVeil
                                            cleanLightVeil.alpha <= 0.003f -> photoVeil
                                            else -> lerpColor(cleanLightVeil, photoVeil, photoW)
                                        }
                                    },
                                    fallbackColorProvider = {
                                        val df = evalEffectiveDarkFrac()
                                        lerpColor(
                                            Color(0xFFFAFAFC).copy(alpha = 0.94f),
                                            Color(0xFF1F1E2A).copy(alpha = 0.92f),
                                            df,
                                        )
                                    },
                                    fallbackBorderColor = fallbackBorderColor,
                                    suspended = false,
                                    shadowScaleProvider = { 1f },
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // Fallback single-capsule glass for FrostedGlass / Solid / PowerSave / Robolectric
                    if (agslHolder == null) {
                        val fallbackWidthDp = evalLiveWidthDp().dp
                        val fallbackTint = ios27DockMilkyTintColor(palette = appPalette, style = style)
                        Box(
                            modifier = Modifier
                                .width(fallbackWidthDp)
                                .height(MINI_DOCK_HEIGHT)
                                .graphicsLayer {
                                    val s = swellSpringVal.value
                                    val b = buoyancySpringVal.value
                                    val zScale = 1f - b * 0.028f + s * 0.018f
                                    scaleX = zScale
                                    scaleY = zScale
                                    translationX = stretchSpringVal.value
                                }
                                .ios27GlassSurface(
                                    shape = CircleShape,
                                    palette = appPalette,
                                    style = style,
                                    variant = Ios27GlassVariant.Chrome,
                                    backdrop = isolatedFallbackBackdrop,
                                    tintOverride = fallbackTint,
                                    showContrastBorder = false,
                                    shadowScale = if (!powerSave && surfaceMaterial.usesOpticalRefraction) 1f else 0f,
                                    showFingerHighlight = false,
                                ),
                        )
                    }

                    // Capsule-clipped inner slot stage: morphing content never overflows the live glass rim!
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                val s = swellSpringVal.value
                                val b = buoyancySpringVal.value
                                val zScale = 1f - b * 0.028f + s * 0.018f
                                val curW = (evalLiveWidthDp().dp.toPx() * zScale).coerceIn(2f, size.width)
                                val curH = (size.height * zScale).coerceIn(2f, size.height)
                                val cx = size.width * 0.5f + stretchSpringVal.value
                                val cy = size.height * 0.5f
                                capsuleClipPath.rewind()
                                capsuleClipPath.addRoundRect(
                                    RoundRect(
                                        left = cx - curW * 0.5f,
                                        top = cy - curH * 0.5f,
                                        right = cx + curW * 0.5f,
                                        bottom = cy + curH * 0.5f,
                                        cornerRadius = CornerRadius(curH * 0.5f, curH * 0.5f),
                                    ),
                                )
                                clipPath(capsuleClipPath) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    ) {
                        CompositionLocalProvider(
                            LocalVitroBackdrop provides null,
                            LocalKyantBackdrop provides null,
                        ) {
                            val mounted = mountedModesState.value
                            val primaryMode = curSettledMode.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode

                            if (UnifiedMiniDockMode.Discovery in mounted) {
                                val isPrimary = primaryMode == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value
                                DiscoveryMiniDockInnerRow(
                                    leftWidth = animDiscLeftW,
                                    rightWidth = animDiscRightW,
                                    categoryLabel = cleanCatLabel,
                                    categoryActive = discoveryCategoryActive,
                                    categoryIsRanking = discoveryCategoryIsRanking,
                                    pageText = pageText,
                                    canGoPrev = discoveryPage > 1 && !discoveryLoading,
                                    canGoNext = discoveryHasNext && !discoveryLoading,
                                    canJumpPage = discoveryPage > 1 || discoveryHasNext || hasMaxPage,
                                    isLoading = discoveryLoading,
                                    appPalette = appPalette,
                                    interactive = isPrimary,
                                    onCategoryClick = onDiscoveryCategoryClick,
                                    onPrevPage = onDiscoveryPrevPage,
                                    onNextPage = onDiscoveryNextPage,
                                    onPageJumpClick = onDiscoveryPageJumpClick,
                                    modifier = Modifier
                                        .then(if (!isPrimary) Modifier.clearAndSetSemantics {} else Modifier)
                                        .graphicsLayer {
                                            val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.Discovery)
                                            alpha = a
                                            translationX = dxDp.dp.toPx()
                                        },
                                )
                            }

                            if (UnifiedMiniDockMode.Shelf in mounted) {
                                val isPrimary = primaryMode == UnifiedMiniDockMode.Shelf && !isTabPagerTransitioningState.value
                                MiniDockSegmentedInnerTrack(
                                    labels = SHELF_MINI_LABELS,
                                    selectedIndex = shelfIdx,
                                    slotWidth = 64.dp,
                                    lensSpring = shelfLens,
                                    liftSpring = if (activeSegmentedMode == UnifiedMiniDockMode.Shelf) liftSpringVal else null,
                                    jellySpring = if (activeSegmentedMode == UnifiedMiniDockMode.Shelf) jellySpringVal else null,
                                    useKyantDroplet = useKyantDroplet && activeSegmentedMode == UnifiedMiniDockMode.Shelf,
                                    growthPx = growthPx,
                                    barHeightPx = barHeightPx,
                                    padPx = padPx,
                                    selectedLabelStyle = selectedLabelStyle,
                                    unselectedLabelStyle = unselectedLabelStyle,
                                    lightFracProvider = { evalEffectiveLightFrac() },
                                    photoWeightProvider = { 0f },
                                    lightSelectedInk = lightSelectedInk,
                                    darkSelectedInk = darkSelectedInk,
                                    lightRestPillFill = lightRestPillFill,
                                    darkBaseRestPillFill = darkBaseRestPillFill,
                                    darkPhotoRestPillFill = darkPhotoRestPillFill,
                                    darkPhotoInactiveInk = darkPhotoInactiveInk,
                                    modifier = Modifier
                                        .then(if (!isPrimary) Modifier.clearAndSetSemantics {} else Modifier)
                                        .graphicsLayer {
                                            val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.Shelf)
                                            val s = swellSpringVal.value
                                            val b = buoyancySpringVal.value
                                            val zScale = if (isPrimary) 1f - b * 0.028f + s * 0.018f else 1f
                                            alpha = a
                                            translationX = dxDp.dp.toPx() + if (isPrimary) stretchSpringVal.value else 0f
                                            scaleX = zScale
                                            scaleY = zScale
                                        },
                                )
                            }

                            if (UnifiedMiniDockMode.StatsPoster in mounted) {
                                val isPrimary = primaryMode == UnifiedMiniDockMode.StatsPoster && !isTabPagerTransitioningState.value
                                MiniDockSegmentedInnerTrack(
                                    labels = POSTER_MINI_LABELS,
                                    selectedIndex = posterIdx,
                                    slotWidth = 54.dp,
                                    lensSpring = posterLens,
                                    liftSpring = if (activeSegmentedMode == UnifiedMiniDockMode.StatsPoster) liftSpringVal else null,
                                    jellySpring = if (activeSegmentedMode == UnifiedMiniDockMode.StatsPoster) jellySpringVal else null,
                                    useKyantDroplet = useKyantDroplet && activeSegmentedMode == UnifiedMiniDockMode.StatsPoster,
                                    growthPx = growthPx,
                                    barHeightPx = barHeightPx,
                                    padPx = padPx,
                                    selectedLabelStyle = selectedLabelStyle,
                                    unselectedLabelStyle = unselectedLabelStyle,
                                    lightFracProvider = { evalEffectiveLightFrac() },
                                    photoWeightProvider = { evalPhotoWallWeight() },
                                    lightSelectedInk = lightSelectedInk,
                                    darkSelectedInk = darkSelectedInk,
                                    lightRestPillFill = lightRestPillFill,
                                    darkBaseRestPillFill = darkBaseRestPillFill,
                                    darkPhotoRestPillFill = darkPhotoRestPillFill,
                                    darkPhotoInactiveInk = darkPhotoInactiveInk,
                                    modifier = Modifier
                                        .then(if (!isPrimary) Modifier.clearAndSetSemantics {} else Modifier)
                                        .graphicsLayer {
                                            val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.StatsPoster)
                                            val s = swellSpringVal.value
                                            val b = buoyancySpringVal.value
                                            val zScale = if (isPrimary) 1f - b * 0.028f + s * 0.018f else 1f
                                            alpha = a
                                            translationX = dxDp.dp.toPx() + if (isPrimary) stretchSpringVal.value else 0f
                                            scaleX = zScale
                                            scaleY = zScale
                                        },
                                )
                            }

                            if (UnifiedMiniDockMode.StatsAnnotations in mounted) {
                                val isPrimary = primaryMode == UnifiedMiniDockMode.StatsAnnotations && !isTabPagerTransitioningState.value
                                MiniDockSegmentedInnerTrack(
                                    labels = ANNOT_MINI_LABELS,
                                    selectedIndex = annotIdx,
                                    slotWidth = 64.dp,
                                    lensSpring = annotLens,
                                    liftSpring = if (activeSegmentedMode == UnifiedMiniDockMode.StatsAnnotations) liftSpringVal else null,
                                    jellySpring = if (activeSegmentedMode == UnifiedMiniDockMode.StatsAnnotations) jellySpringVal else null,
                                    useKyantDroplet = useKyantDroplet && activeSegmentedMode == UnifiedMiniDockMode.StatsAnnotations,
                                    growthPx = growthPx,
                                    barHeightPx = barHeightPx,
                                    padPx = padPx,
                                    selectedLabelStyle = selectedLabelStyle,
                                    unselectedLabelStyle = unselectedLabelStyle,
                                    lightFracProvider = { evalEffectiveLightFrac() },
                                    photoWeightProvider = { 0f },
                                    lightSelectedInk = lightSelectedInk,
                                    darkSelectedInk = darkSelectedInk,
                                    lightRestPillFill = lightRestPillFill,
                                    darkBaseRestPillFill = darkBaseRestPillFill,
                                    darkPhotoRestPillFill = darkPhotoRestPillFill,
                                    darkPhotoInactiveInk = darkPhotoInactiveInk,
                                    modifier = Modifier
                                        .then(if (!isPrimary) Modifier.clearAndSetSemantics {} else Modifier)
                                        .graphicsLayer {
                                            val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.StatsAnnotations)
                                            val s = swellSpringVal.value
                                            val b = buoyancySpringVal.value
                                            val zScale = if (isPrimary) 1f - b * 0.028f + s * 0.018f else 1f
                                            alpha = a
                                            translationX = dxDp.dp.toPx() + if (isPrimary) stretchSpringVal.value else 0f
                                            scaleX = zScale
                                            scaleY = zScale
                                        },
                                )
                            }
                        }
                    }
                }
            }

            // Layer B: 1:1 Main-Dock-Parity Lifted 7-Band Prism Chromatic Droplet + Live Active Labels Pass
            if (useKyantDroplet && activeSegmentedMode != null && activeSegLabels.isNotEmpty()) {
                key(activeSegmentedMode) {
                val segPillWidthDp = activeSegSlotWidthDp * activeSegLabels.size + MINI_DOCK_PAD * 2
                val segBoxLeftOffsetPx = with(density) {
                    ((MINI_DOCK_MAX_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2 - segPillWidthDp) * 0.5f).toPx()
                }
                val baseInnerH = (barHeightPx - padPx * 2f).coerceAtLeast(1f)
                val staticBaseW = (activeSegSlotWidthPx + growthPx * 2f).roundToInt().coerceAtLeast(1)
                val staticBaseH = (baseInnerH + growthPx * 2f).roundToInt().coerceAtLeast(1)
                val dropletClipPath = remember { Path() }
                val latestAppIsLight = appPalette.isLight

                // Record active-colored segment labels into `miniDockActiveLabelsLayer` (Auto compositing)
                // so the prism shader optically refracts, curves, and disperses live characters identically to Main Dock!
                Row(
                    modifier = Modifier
                        .clearAndSetSemantics {}
                        .width(segPillWidthDp)
                        .height(MINI_DOCK_HEIGHT)
                        .graphicsLayer {
                            val s = swellSpringVal.value
                            val b = buoyancySpringVal.value
                            val zScale = 1f - b * 0.028f + s * 0.018f
                            translationX = stretchSpringVal.value
                            scaleX = zScale
                            scaleY = zScale
                        }
                        .onGloballyPositioned { coords ->
                            miniDockActiveLabelsCoordsState.value = coords
                        }
                        .drawWithContent {
                            val t = liftSpringVal.value.coerceIn(0f, 1f)
                            if (t <= 0.008f) {
                                activeLabelsCache.recorded = false
                                return@drawWithContent
                            }
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 0 && hPx > 0) {
                                val sz = IntSize(wPx, hPx)
                                val lightBucket = (evalEffectiveLightFrac() * 20f).roundToInt()
                                val needRecord = !activeLabelsCache.recorded ||
                                    activeLabelsCache.size != sz ||
                                    activeLabelsCache.mode != activeSegmentedMode ||
                                    activeLabelsCache.lightBucket != lightBucket ||
                                    activeLabelsCache.isLightApp != latestAppIsLight
                                if (needRecord) {
                                    miniDockActiveLabelsLayer.record(size = sz) {
                                        this@drawWithContent.drawContent()
                                    }
                                    activeLabelsCache.recorded = true
                                    activeLabelsCache.size = sz
                                    activeLabelsCache.mode = activeSegmentedMode
                                    activeLabelsCache.lightBucket = lightBucket
                                    activeLabelsCache.isLightApp = latestAppIsLight
                                }
                                // Seamless in-place unrefracted bridge while droplet alpha ramps 0->1 / 1->0 (0 blink!)
                                if (t < 0.985f) {
                                    val bridgeAlpha = ((1f - t) / 0.28f).coerceIn(0f, 1f)
                                    if (bridgeAlpha > 0.005f) {
                                        val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                                        val curW = (activeSegSlotWidthPx + growthPx * 2f * t) * (1f + j)
                                        val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                                        val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                                        val cx = padPx + (activeSegLens.value + 0.5f) * activeSegSlotWidthPx
                                        val cy = barHeightPx * 0.5f
                                        val bridgeRect = Rect(
                                            left = cx - curW * 0.5f,
                                            top = cy - curH * 0.5f,
                                            right = cx + curW * 0.5f,
                                            bottom = cy + curH * 0.5f,
                                        )
                                        dropletClipPath.rewind()
                                        dropletClipPath.addRoundRect(
                                            RoundRect(bridgeRect, CornerRadius(curH * 0.5f, curH * 0.5f)),
                                        )
                                        clipPath(dropletClipPath, clipOp = ClipOp.Intersect) {
                                            if (bridgeAlpha >= 0.99f) {
                                                drawLayer(miniDockActiveLabelsLayer)
                                            } else {
                                                cachedBridgeLayerPaint.alpha = bridgeAlpha
                                                drawContext.canvas.saveLayer(bridgeRect, cachedBridgeLayerPaint)
                                                drawLayer(miniDockActiveLabelsLayer)
                                                drawContext.canvas.restore()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        .padding(MINI_DOCK_PAD),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    activeSegLabels.forEach { label ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(activeSegSlotWidthDp)
                                .fillMaxHeight(),
                        ) {
                            BasicText(
                                text = label,
                                style = selectedLabelStyle,
                                color = ColorProducer {
                                    val lf = evalEffectiveLightFrac()
                                    lerpColor(darkSelectedInk, lightSelectedInk, lf)
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Soft lifted outer drop shadow beneath the hovering prism droplet (1:1 Main Dock depth!)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val t = liftSpringVal.value.coerceIn(0f, 1f)
                    if (t <= 0.01f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
                    val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                    val curW = (activeSegSlotWidthPx + growthPx * 2f * t) * (1f + j)
                    val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                    val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                    val centerX = segBoxLeftOffsetPx + padPx + (activeSegLens.value + 0.5f) * activeSegSlotWidthPx + stretchSpringVal.value
                    val centerY = overflowPadPx + barHeightPx * 0.5f
                    val darkFrac = evalEffectiveDarkFrac()
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = centerX - curW * 0.5f,
                        top = centerY - curH * 0.5f,
                        width = curW,
                        height = curH,
                        spreadPx = 11.dp.toPx() * t.coerceAtLeast(0.30f),
                        tint = Color.Black,
                        alpha = (0.09f + 0.13f * darkFrac) * t,
                        cornerRadiusPx = curH * 0.5f,
                    )
                }

                // Single-pass Kyant0 7-band chromatic prism dispersion droplet (exact Main Dock shader + optics!)
                val effectiveMiniDockKyantBackdrop = remember(miniDockKyantBackdrop, miniDockActiveLabelsBackdrop, liftSpringVal) {
                    object : Backdrop {
                        override val isCoordinatesDependent: Boolean = true
                        override fun DrawScope.drawBackdrop(
                            density: Density,
                            coordinates: LayoutCoordinates?,
                            layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
                        ) {
                            val t = liftSpringVal.value.coerceIn(0f, 1f)
                            if (t <= 0.008f) return
                            // Proportionally calibrated for Mini-Dock's 44dp height (vs Main Dock's 62dp)
                            // so the capsule's specular rims sit crisply along the outer bevel without bloated quadrant blobs.
                            scale(scaleX = 1f - 0.025f * t, scaleY = 1f - 0.055f * t) {
                                with(miniDockKyantBackdrop) {
                                    drawBackdrop(density, coordinates, layerBlock)
                                }
                            }
                            with(miniDockActiveLabelsBackdrop) {
                                drawBackdrop(density, coordinates, layerBlock)
                            }
                        }
                    }
                }
                val miniDropletEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(latestAppIsLight) {
                    {
                        if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                            vibrancy()
                            val refractionHeightPx = 6.5.dp.toPx().coerceAtMost(size.minDimension * 0.28f)
                            val refractionAmountPx = (if (latestAppIsLight) 9.5.dp else 9.dp).toPx()
                            if (padding > 0f) {
                                padding = (padding - refractionHeightPx).coerceAtLeast(0f)
                            }
                            runtimeShaderEffect(
                                key = "SQuartorDockPrismLensV5",
                                shaderString = AGSL_KYANT_DOCK_PRISM_DISPERSION_SHADER,
                                uniformShaderName = "content",
                            ) {
                                setFloatUniform("size", size.width, size.height)
                                setFloatUniform("offset", -padding, -padding)
                                setFloatUniform("refractionHeight", refractionHeightPx)
                                setFloatUniform("refractionAmount", -refractionAmountPx)
                                setFloatUniform("depthEffect", if (latestAppIsLight) 0.72f else 0.70f)
                                setFloatUniform("chromaticAberration", if (latestAppIsLight) 0.86f else 0.92f)
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .layout { measurable, _ ->
                            val placeable = measurable.measure(Constraints.fixed(staticBaseW, staticBaseH))
                            layout(staticBaseW, staticBaseH) { placeable.placeRelative(0, 0) }
                        }
                        .drawWithContent {
                            if (liftSpringVal.value > 0.008f) {
                                drawContent()
                            }
                        }
                        .drawBackdrop(
                            backdrop = effectiveMiniDockKyantBackdrop,
                            shape = { CircleShape },
                            effects = miniDropletEffects,
                            highlight = { staticDropletHighlight },
                            shadow = null,
                            innerShadow = null,
                            layerBlock = {
                                val t = liftSpringVal.value.coerceIn(0f, 1f)
                                clip = true
                                shape = CircleShape
                                if (t <= 0.008f) {
                                    alpha = 0f
                                } else {
                                    val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                                    val curW = (activeSegSlotWidthPx + growthPx * 2f * t) * (1f + j)
                                    val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                                    val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                                    val centerX = segBoxLeftOffsetPx + padPx + (activeSegLens.value + 0.5f) * activeSegSlotWidthPx + stretchSpringVal.value
                                    val centerY = overflowPadPx + barHeightPx * 0.5f
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    translationX = centerX - curW * 0.5f
                                    translationY = centerY - curH * 0.5f
                                    scaleX = (curW / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.24f)
                                    scaleY = (curH / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.18f)
                                    alpha = t
                                }
                            },
                            onDrawBackdrop = { drawBg -> drawBg() },
                            onDrawSurface = {
                                val t = liftSpringVal.value.coerceIn(0f, 1f)
                                if (t > 0.008f) {
                                    val darkFrac = evalEffectiveDarkFrac()
                                    val surfAlpha = (0.028f + (0.018f - 0.028f) * darkFrac) * t
                                    val r = size.minDimension * 0.5f
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = surfAlpha),
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                }
                            },
                        ),
                )
                }
            }

            // Layer C: Horizontal-only Scrub & Tap Gesture with 1:1 Main Dock VelocityTracker + DockSpring inertia
            if (activeSegmentedMode != null && activeSegLabels.isNotEmpty() && !isTabPagerTransitioningState.value) {
                val segPillWidthDp = activeSegSlotWidthDp * activeSegLabels.size + MINI_DOCK_PAD * 2
                val segPillWidthPx = with(density) { segPillWidthDp.toPx() }
                val lastIdx = activeSegLabels.lastIndex
                Box(
                    modifier = Modifier
                        .width(segPillWidthDp)
                        .height(MINI_DOCK_HEIGHT)
                        .pointerInput(activeSegmentedMode, activeSegSlotWidthPx, segPillWidthPx, lastIdx) {
                            val touchSlop = viewConfiguration.touchSlop * 0.5f
                            val maxPullPx = barHeightPx * PULL_LIMIT
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (evalLiveRise() < 0.5f) return@awaitEachGesture
                                val modeAtDown = latestActiveSegMode ?: return@awaitEachGesture
                                val activeLens = when (modeAtDown) {
                                    UnifiedMiniDockMode.Shelf -> shelfLens
                                    UnifiedMiniDockMode.StatsPoster -> posterLens
                                    UnifiedMiniDockMode.StatsAnnotations -> annotLens
                                    UnifiedMiniDockMode.None, UnifiedMiniDockMode.Discovery -> return@awaitEachGesture
                                }
                                fun commitSelect(idx: Int) {
                                    when (modeAtDown) {
                                        UnifiedMiniDockMode.Shelf -> latestOnShelfSelect(idx)
                                        UnifiedMiniDockMode.StatsPoster -> {
                                            StatsGranularity.entries.getOrNull(idx)?.let { latestOnPosterSelect(it) }
                                        }
                                        UnifiedMiniDockMode.StatsAnnotations -> latestOnAnnotSelect(idx)
                                        UnifiedMiniDockMode.None, UnifiedMiniDockMode.Discovery -> Unit
                                    }
                                }

                                val tracker = VelocityTracker()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                bubbleTouchState.pointerActive = true
                                bubbleTouchState.dropping = false
                                bubbleTouchState.activeMode = modeAtDown

                                val startX = down.position.x
                                val startY = down.position.y
                                var lastX = startX
                                var dragged = false
                                var yieldedVertical = false
                                val initialIdx = posToIndex(startX, activeSegSlotWidthPx, lastIdx).roundToInt().coerceIn(0, lastIdx)
                                var pressedIdx = initialIdx

                                liftSpringVal.springTo(1f, liftUpSpring)
                                buoyancySpringVal.springTo(1f, pressSpring)
                                activeLens.springTo(initialIdx.toFloat(), travelSpring)

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val curX = change.position.x
                                    val curY = change.position.y
                                    lastX = curX
                                    tracker.addPosition(change.uptimeMillis, change.position)

                                    if (!change.pressed) {
                                        break
                                    }

                                    if (!dragged) {
                                        val totalDx = abs(curX - startX)
                                        val totalDy = abs(curY - startY)
                                        if (totalDy > touchSlop && totalDy > totalDx * 1.25f) {
                                            yieldedVertical = true
                                            break
                                        }
                                        if (totalDx > touchSlop) {
                                            dragged = true
                                            swellSpringVal.springTo(1f, pressSpring)
                                            buoyancySpringVal.springTo(0f, pressSpring)
                                        }
                                    }

                                    if (dragged) {
                                        change.consume()
                                        val overshoot = curX - curX.coerceIn(0f, segPillWidthPx)
                                        stretchSpringVal.springTo(rubberBand(overshoot, maxPullPx), trackSpring)

                                        val livePos = posToIndex(curX, activeSegSlotWidthPx, lastIdx)
                                        activeLens.springTo(livePos, followSpring)
                                        val hoveredIdx = livePos.roundToInt().coerceIn(0, lastIdx)
                                        if (hoveredIdx != pressedIdx) {
                                            pressedIdx = hoveredIdx
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            commitSelect(hoveredIdx)
                                        }
                                    }
                                }

                                bubbleTouchState.pointerActive = false
                                stretchSpringVal.springTo(0f, pressSpring)
                                swellSpringVal.springTo(0f, pressSpring)
                                buoyancySpringVal.springTo(0f, pressSpring)

                                if (yieldedVertical) {
                                    bubbleTouchState.dropping = true
                                    activeLens.springTo(latestActiveSegIdx.toFloat(), travelSpring)
                                    liftSpringVal.springTo(0f, liftDownSpring)
                                    return@awaitEachGesture
                                }

                                var releaseVelocityOverride: Float? = null
                                var finalIdx = pressedIdx
                                if (dragged) {
                                    val vx = tracker.calculateVelocity().x
                                    val velSlots = (vx / activeSegSlotWidthPx).coerceIn(-12f, 12f)
                                    val endPos = posToIndex(lastX, activeSegSlotWidthPx, lastIdx)
                                    val deltaFromStart = endPos - initialIdx.toFloat()
                                    val lead = (velSlots * 0.16f).coerceIn(-1.25f, 1.25f)
                                    var flingIdx = (endPos + lead).roundToInt().coerceIn(0, lastIdx)
                                    if (flingIdx == initialIdx) {
                                        if (abs(deltaFromStart) >= 0.22f && velSlots * deltaFromStart >= -0.4f) {
                                            flingIdx = (initialIdx + sign(deltaFromStart).toInt()).coerceIn(0, lastIdx)
                                        } else if (abs(velSlots) >= 1.35f && velSlots * deltaFromStart >= -0.05f) {
                                            flingIdx = (initialIdx + sign(velSlots).toInt()).coerceIn(0, lastIdx)
                                        }
                                    }
                                    finalIdx = flingIdx
                                    releaseVelocityOverride = (velSlots * 0.65f + activeLens.velocity * 0.35f).coerceIn(-10f, 10f)
                                } else {
                                    finalIdx = posToIndex(lastX, activeSegSlotWidthPx, lastIdx).roundToInt().coerceIn(0, lastIdx)
                                }

                                if (finalIdx != latestActiveSegIdx) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    commitSelect(finalIdx)
                                } else if (!dragged) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }

                                bubbleTouchState.dropping = true
                                activeLens.springTo(
                                    finalIdx.toFloat(),
                                    travelSpring,
                                    velocityOverride = releaseVelocityOverride,
                                )
                                if (liftSpringVal.value >= LIFT_SNAP && abs(activeLens.target - activeLens.value) <= LIFT_RELEASE) {
                                    bubbleTouchState.dropping = false
                                    liftSpringVal.springTo(0f, liftDownSpring)
                                }
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun MiniDockSegmentedInnerTrack(
    labels: List<String>,
    selectedIndex: Int,
    slotWidth: Dp,
    lensSpring: DockSpring,
    liftSpring: DockSpring?,
    jellySpring: DockSpring?,
    useKyantDroplet: Boolean,
    growthPx: Float,
    barHeightPx: Float,
    padPx: Float,
    selectedLabelStyle: TextStyle,
    unselectedLabelStyle: TextStyle,
    lightFracProvider: () -> Float,
    photoWeightProvider: () -> Float,
    lightSelectedInk: Color,
    darkSelectedInk: Color,
    lightRestPillFill: Color,
    darkBaseRestPillFill: Color,
    darkPhotoRestPillFill: Color,
    darkPhotoInactiveInk: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val pillWidth = slotWidth * labels.size + MINI_DOCK_PAD * 2
    val safeSelectedIdx = selectedIndex.coerceIn(0, labels.lastIndex.coerceAtLeast(0))
    val baseLabelPunchPath = remember { Path() }

    Box(
        modifier = modifier
            .width(pillWidth)
            .height(MINI_DOCK_HEIGHT)
            .padding(MINI_DOCK_PAD),
    ) {
        // Resting translucent selection capsule (1:1 Main Dock resting pill + real jelly squash/stretch)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val t = liftSpring?.value?.coerceIn(0f, 1f) ?: 0f
                    val j = jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f
                    translationX = lensSpring.value * slotWidthPx
                    scaleX = 1f + j
                    scaleY = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                    alpha = if (useKyantDroplet) (1f - t * 1.25f).coerceIn(0f, 1f) else 1f
                }
                .width(slotWidth)
                .fillMaxHeight()
                .drawBehind {
                    val lf = lightFracProvider().coerceIn(0f, 1f)
                    val photoW = photoWeightProvider().coerceIn(0f, 1f)
                    val darkFill = lerpColor(darkBaseRestPillFill, darkPhotoRestPillFill, photoW)
                    val r = size.height * 0.5f
                    drawRoundRect(
                        color = lerpColor(darkFill, lightRestPillFill, lf),
                        cornerRadius = CornerRadius(r, r),
                    )
                },
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val t = if (useKyantDroplet) (liftSpring?.value?.coerceIn(0f, 1f) ?: 0f) else 0f
                    if (t > 0.008f) {
                        val j = jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f
                        val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                        val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                        val curH = ((barHeightPx - padPx * 2f).coerceAtLeast(1f) + growthPx * 2f * t) * jellyVert
                        val cx = (lensSpring.value + 0.5f) * slotWidthPx
                        val cy = size.height * 0.5f
                        baseLabelPunchPath.rewind()
                        baseLabelPunchPath.addRoundRect(
                            RoundRect(
                                left = cx - curW * 0.5f,
                                top = cy - curH * 0.5f,
                                right = cx + curW * 0.5f,
                                bottom = cy + curH * 0.5f,
                                cornerRadius = CornerRadius(curH * 0.5f, curH * 0.5f),
                            ),
                        )
                        clipPath(baseLabelPunchPath, clipOp = ClipOp.Difference) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        drawContent()
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { idx, label ->
                val selected = idx == safeSelectedIdx
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(slotWidth)
                        .fillMaxHeight(),
                ) {
                    BasicText(
                        text = label,
                        style = if (selected) selectedLabelStyle else unselectedLabelStyle,
                        color = ColorProducer {
                            val lf = lightFracProvider().coerceIn(0f, 1f)
                            val photoW = photoWeightProvider().coerceIn(0f, 1f)
                            val darkInactive = lerpColor(MINI_DOCK_DARK_INACTIVE_INK, darkPhotoInactiveInk, photoW)
                            if (selected) {
                                lerpColor(darkSelectedInk, lightSelectedInk, lf)
                            } else {
                                lerpColor(darkInactive, MINI_DOCK_LIGHT_INACTIVE_INK, lf)
                            }
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

internal fun resolveDiscoveryMiniDockSegmentWidths(
    categoryLabel: String,
    pageText: String,
    hasMaxPage: Boolean,
): Pair<Dp, Dp> {
    val clean = categoryLabel.trim().ifEmpty { "分类" }
    val leftW = when {
        clean.length <= 2 -> 92.dp
        clean.length == 3 -> 104.dp
        else -> 114.dp
    }
    val rightW = if (hasMaxPage && pageText.length >= 4) 130.dp else 118.dp
    return leftW to rightW
}

@Composable
internal fun DiscoveryMiniDockInnerRow(
    leftWidth: Dp,
    rightWidth: Dp,
    categoryLabel: String,
    categoryActive: Boolean,
    categoryIsRanking: Boolean,
    pageText: String,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    canJumpPage: Boolean,
    isLoading: Boolean,
    appPalette: AppPalette,
    interactive: Boolean,
    onCategoryClick: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onPageJumpClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkGlass = !appPalette.isLight
    val pillWidth = leftWidth + rightWidth + 1.dp
    val accentTint = if (appPalette.isLight) appPalette.accentText else lerpColor(appPalette.primarySoft, Color.White, 0.22f)
    // Match Main Dock's calm slate-grey ink (`#4A4D57` Light / `#E8EBF4` Dark) so Light Mini-Dock stays crisp & clean!
    val restingInk = if (appPalette.isLight) MINI_DOCK_LIGHT_INACTIVE_INK else Color(0xFFE8EBF4)
    val disabledInk = restingInk.copy(alpha = if (appPalette.isLight) 0.34f else 0.30f)
    val dividerColor = restingInk.copy(alpha = if (appPalette.isLight) 0.16f else 0.18f)
    val leftTint = if (categoryActive) accentTint else restingInk

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .width(pillWidth)
            .height(MINI_DOCK_HEIGHT)
            .padding(horizontal = 4.dp),
    ) {
        // Left: `⊞ 分类` (or active category/ranking short label, zero carets)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(leftWidth - 4.dp)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .glassPressable(
                    onClick = onCategoryClick,
                    enabled = interactive,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                )
                .padding(horizontal = 6.dp),
        ) {
            Icon(
                imageVector = if (categoryIsRanking) Icons.Rounded.LocalFireDepartment else Icons.Rounded.GridView,
                contentDescription = "分类",
                tint = leftTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = categoryLabel,
                color = leftTint,
                style = opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Right pagination cluster: `‹  1  ›` (direct prev/next + tap number to jump)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .width(rightWidth - 4.dp)
                .fillMaxHeight()
                .padding(horizontal = 2.dp, vertical = 3.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(34.dp)
                    .fillMaxHeight()
                    .glassPressable(
                        onClick = onPrevPage,
                        enabled = interactive && canGoPrev,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDarkGlass,
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "上一页",
                    tint = if (canGoPrev) restingInk else disabledInk,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .glassPressable(
                        onClick = onPageJumpClick,
                        enabled = interactive && canJumpPage,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDarkGlass,
                    ),
            ) {
                AnimatedVisibility(
                    visible = isLoading,
                    enter = expandHorizontally(
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    ) + fadeIn(tween(durationMillis = 120)),
                    exit = shrinkHorizontally(
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    ) + fadeOut(tween(durationMillis = 120)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = accentTint,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
                Text(
                    text = pageText,
                    color = if (canJumpPage) restingInk else disabledInk,
                    style = opticalCenteredButtonTextStyle(
                        13.5.sp,
                        FontWeight.SemiBold,
                    ).copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(34.dp)
                    .fillMaxHeight()
                    .glassPressable(
                        onClick = onNextPage,
                        enabled = interactive && canGoNext,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDarkGlass,
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "下一页",
                    tint = if (canGoNext) restingInk else disabledInk,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Standalone Bottom Floating Liquid Glass Segmented Mini-Dock for full-screen subpages
 * (Recent Reading, Comic Updates), sharing 1:1 144Hz `DockSpring` drag/flick inertia,
 * calibrated `44dp` Kyant0 7-band prism dispersion droplet, and Vitro Liquid Glass styling.
 */
@Composable
internal fun StandaloneFloatingSegmentedMiniDock(
    labels: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
    dotIndices: Set<Int> = emptySet(),
    slotWidth: Dp = 68.dp,
    style: ReadingStyle = com.squartor.reader.ui.glass.LocalReadingStyle.current,
) {
    if (labels.isEmpty()) return
    val density = LocalDensity.current
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isLight = palette.isLight
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val safeSelectedIdx = selectedIndex.coerceIn(0, labels.lastIndex)
    val latestSelectedIdx by rememberUpdatedState(safeSelectedIdx)
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val latestIsLight by rememberUpdatedState(isLight)

    val lensSpring = remember { DockSpring(safeSelectedIdx.toFloat()) }
    val liftSpringVal = remember { DockSpring(0f) }
    val swellSpringVal = remember { DockSpring(0f) }
    val buoyancySpringVal = remember { DockSpring(0f) }
    val stretchSpringVal = remember { DockSpring(0f) }
    val jellySpringVal = remember { DockSpring(0f) }
    val touchState = remember {
        object {
            var pointerActive: Boolean = false
            var dropping: Boolean = false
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

                lensSpring.step(dt)
                liftSpringVal.step(dt)
                swellSpringVal.step(dt)
                buoyancySpringVal.step(dt)
                stretchSpringVal.step(dt)
                jellySpringVal.step(dt)

                if (lensSpring.isActive || jellySpringVal.isActive) {
                    val v = lensSpring.velocity
                    val braking = max(0f, -lensSpring.acceleration * sign(v))
                    val jellyTarget = JELLY_STRETCH * saturate(abs(v) / JELLY_SPEED) -
                        JELLY_SQUASH * saturate(braking / JELLY_BRAKE)
                    if (abs(jellyTarget - jellySpringVal.target) > 0.001f) {
                        jellySpringVal.springTo(jellyTarget, jellySpring)
                    }
                } else if (abs(jellySpringVal.target) > 0.001f) {
                    jellySpringVal.springTo(0f, jellySpring)
                }

                if (touchState.dropping && !touchState.pointerActive && liftSpringVal.value >= LIFT_SNAP) {
                    if (abs(lensSpring.target - lensSpring.value) <= LIFT_RELEASE) {
                        touchState.dropping = false
                        liftSpringVal.springTo(0f, liftDownSpring)
                    }
                }

                val anyActive = lensSpring.isActive ||
                    liftSpringVal.isActive ||
                    swellSpringVal.isActive ||
                    buoyancySpringVal.isActive ||
                    stretchSpringVal.isActive ||
                    jellySpringVal.isActive ||
                    (touchState.dropping && liftSpringVal.value > 0.001f)
                if (anyActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopState.running = false
                    loopState.lastFrameNanos = 0L
                }
            }
        }
    }
    val ensureLoop: () -> Unit = remember {
        {
            if (!loopState.running) {
                loopState.running = true
                loopState.lastFrameNanos = 0L
                choreographer.postFrameCallback(frameCallback)
            }
        }
    }
    DisposableEffect(frameCallback) {
        lensSpring.onActive = ensureLoop
        liftSpringVal.onActive = ensureLoop
        swellSpringVal.onActive = ensureLoop
        buoyancySpringVal.onActive = ensureLoop
        stretchSpringVal.onActive = ensureLoop
        jellySpringVal.onActive = ensureLoop
        onDispose {
            choreographer.removeFrameCallback(frameCallback)
            loopState.running = false
            loopState.lastFrameNanos = 0L
            lensSpring.onActive = null
            liftSpringVal.onActive = null
            swellSpringVal.onActive = null
            buoyancySpringVal.onActive = null
            stretchSpringVal.onActive = null
            jellySpringVal.onActive = null
        }
    }
    LaunchedEffect(safeSelectedIdx, powerSave) {
        if (!touchState.pointerActive && abs(lensSpring.target - safeSelectedIdx.toFloat()) > 0.01f) {
            if (powerSave) {
                lensSpring.jumpTo(safeSelectedIdx.toFloat())
            } else {
                touchState.dropping = true
                liftSpringVal.springTo(1f, liftUpSpring)
                lensSpring.springTo(safeSelectedIdx.toFloat(), travelSpring)
            }
        }
    }

    val selectedInk = remember(palette, isLight) {
        if (isLight) {
            buildAdaptiveGlassPalette(palette, isLightSurface = true).accentText
        } else {
            lerpColor(palette.primarySoft, Color.White, 0.26f)
        }
    }
    val inactiveInk = if (isLight) MINI_DOCK_LIGHT_INACTIVE_INK else MINI_DOCK_DARK_INACTIVE_INK
    val dotColor = if (isLight) palette.primary else palette.primarySoft
    val restPillFill = remember(palette.primary, palette.primarySoft, blurLevel, isLight) {
        ios27DockRestingPillColorFor(palette = palette, blurLevel = blurLevel, isDark = !isLight, isPhotoWall = false)
    }
    val glassTint = ios27DockMilkyTintColor(palette = palette, style = style)
    val selectedLabelStyle = remember {
        TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, platformStyle = PlatformTextStyle(includeFontPadding = false))
    }
    val unselectedLabelStyle = remember {
        TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, platformStyle = PlatformTextStyle(includeFontPadding = false))
    }

    val pillWidthDp = slotWidth * labels.size + MINI_DOCK_PAD * 2
    val pillWidthPx = with(density) { pillWidthDp.toPx() }
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val padPx = with(density) { MINI_DOCK_PAD.toPx() }
    val barHeightPx = with(density) { MINI_DOCK_HEIGHT.toPx() }
    val overflowPadPx = with(density) { MINI_DOCK_OVERFLOW_PAD.toPx() }
    val growthPx = with(density) { 6.5.dp.toPx() }
    val baseInnerH = (barHeightPx - padPx * 2f).coerceAtLeast(1f)

    val useKyantDroplet = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val kyantBackdrop = rememberLayerBackdrop { drawContent() }
    val activeLabelsLayer = rememberGraphicsLayer()
    val activeLabelsCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val activeLabelsBackdrop = remember(activeLabelsLayer, activeLabelsCoordsState) {
        DockActiveIconsBackdrop(layer = activeLabelsLayer, layerCoordsState = activeLabelsCoordsState)
    }
    val activeLabelsCache = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            var dots: Set<Int> = emptySet()
            var isLightApp = false
        }
    }
    val bridgeLayerPaint = remember { Paint() }
    val dropletClipPath = remember { Path() }
    val basePunchPath = remember { Path() }
    val staticDropletHighlight = remember(isLight) {
        Highlight.Default.copy(alpha = if (isLight) 0.56f else 0.72f)
    }

    val staticBaseW = remember(density, slotWidth, growthPx) {
        (slotWidthPx + growthPx * 2f).roundToInt().coerceAtLeast(1)
    }
    val staticBaseH = remember(density, baseInnerH, growthPx) {
        (baseInnerH + growthPx * 2f).roundToInt().coerceAtLeast(1)
    }

    val outerW = pillWidthDp + MINI_DOCK_OVERFLOW_PAD * 2
    val outerH = MINI_DOCK_HEIGHT + MINI_DOCK_OVERFLOW_PAD * 2

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(outerW)
            .height(outerH),
    ) {
        // Layer A: Liquid Glass capsule + resting pill + base labels (captured into kyantBackdrop)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (useKyantDroplet) {
                        Modifier
                            .drawBehind {
                                if (liftSpringVal.value > 0.008f) {
                                    lensSpring.value
                                }
                            }
                            .layerBackdrop(kyantBackdrop)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .width(pillWidthDp)
                    .height(MINI_DOCK_HEIGHT)
                    .graphicsLayer {
                        val s = swellSpringVal.value
                        val b = buoyancySpringVal.value
                        val zScale = 1f - b * 0.028f + s * 0.018f
                        scaleX = zScale
                        scaleY = zScale
                        translationX = stretchSpringVal.value
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = backdrop,
                        tintOverride = glassTint,
                        showContrastBorder = false,
                        shadowScale = if (!powerSave && surfaceMaterial.usesOpticalRefraction) 1f else 0f,
                        showFingerHighlight = false,
                    )
                    .padding(MINI_DOCK_PAD),
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val t = liftSpringVal.value.coerceIn(0f, 1f)
                            val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                            translationX = lensSpring.value * slotWidthPx
                            scaleX = 1f + j
                            scaleY = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                            alpha = if (useKyantDroplet) (1f - t * 1.25f).coerceIn(0f, 1f) else 1f
                        }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .drawBehind {
                            val r = size.height * 0.5f
                            drawRoundRect(color = restPillFill, cornerRadius = CornerRadius(r, r))
                        },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val t = if (useKyantDroplet) liftSpringVal.value.coerceIn(0f, 1f) else 0f
                            if (t > 0.008f) {
                                val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                                val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                                val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                                val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                                val cx = (lensSpring.value + 0.5f) * slotWidthPx
                                val cy = size.height * 0.5f
                                basePunchPath.rewind()
                                basePunchPath.addRoundRect(
                                    RoundRect(
                                        left = cx - curW * 0.5f,
                                        top = cy - curH * 0.5f,
                                        right = cx + curW * 0.5f,
                                        bottom = cy + curH * 0.5f,
                                        cornerRadius = CornerRadius(curH * 0.5f, curH * 0.5f),
                                    ),
                                )
                                clipPath(basePunchPath, clipOp = ClipOp.Difference) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        },
                ) {
                    labels.forEachIndexed { idx, label ->
                        val isSel = idx == safeSelectedIdx
                        val hasDot = idx in dotIndices
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .width(slotWidth)
                                .fillMaxHeight(),
                        ) {
                            BasicText(
                                text = label,
                                style = if (isSel) selectedLabelStyle else unselectedLabelStyle,
                                color = ColorProducer { if (isSel) selectedInk else inactiveInk },
                                maxLines = 1,
                            )
                            if (hasDot) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Box(
                                    modifier = Modifier
                                        .size(4.5.dp)
                                        .background(dotColor, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Layer B: Calibrated 44dp Kyant0 7-band chromatic prism dispersion droplet
        if (useKyantDroplet) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .width(pillWidthDp)
                    .height(MINI_DOCK_HEIGHT)
                    .onGloballyPositioned { coords -> activeLabelsCoordsState.value = coords }
                    .graphicsLayer {
                        val s = swellSpringVal.value
                        val b = buoyancySpringVal.value
                        val zScale = 1f - b * 0.028f + s * 0.018f
                        scaleX = zScale
                        scaleY = zScale
                        translationX = stretchSpringVal.value
                    }
                    .drawWithContent {
                        val t = liftSpringVal.value.coerceIn(0f, 1f)
                        if (t > 0.008f) {
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 0 && hPx > 0) {
                                val sz = IntSize(wPx, hPx)
                                val needRecord = !activeLabelsCache.recorded ||
                                    activeLabelsCache.size != sz ||
                                    activeLabelsCache.dots != dotIndices ||
                                    activeLabelsCache.isLightApp != isLight
                                if (needRecord) {
                                    activeLabelsLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                                    activeLabelsLayer.record(size = sz) {
                                        this@drawWithContent.drawContent()
                                    }
                                    activeLabelsCache.recorded = true
                                    activeLabelsCache.size = sz
                                    activeLabelsCache.dots = dotIndices
                                    activeLabelsCache.isLightApp = isLight
                                }
                                val bridgeAlpha = (1f - (t - 0.16f) / 0.24f).coerceIn(0f, 1f)
                                if (bridgeAlpha > 0.005f) {
                                    val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                                    val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                                    val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                                    val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                                    val cx = padPx + (lensSpring.value + 0.5f) * slotWidthPx
                                    val cy = barHeightPx * 0.5f
                                    val bridgeRect = Rect(
                                        left = cx - curW * 0.5f,
                                        top = cy - curH * 0.5f,
                                        right = cx + curW * 0.5f,
                                        bottom = cy + curH * 0.5f,
                                    )
                                    dropletClipPath.rewind()
                                    dropletClipPath.addRoundRect(
                                        RoundRect(bridgeRect, CornerRadius(curH * 0.5f, curH * 0.5f)),
                                    )
                                    clipPath(dropletClipPath, clipOp = ClipOp.Intersect) {
                                        if (bridgeAlpha >= 0.99f) {
                                            drawLayer(activeLabelsLayer)
                                        } else {
                                            bridgeLayerPaint.alpha = bridgeAlpha
                                            drawContext.canvas.saveLayer(bridgeRect, bridgeLayerPaint)
                                            drawLayer(activeLabelsLayer)
                                            drawContext.canvas.restore()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .padding(MINI_DOCK_PAD),
            ) {
                labels.forEachIndexed { idx, label ->
                    val hasDot = idx in dotIndices
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(slotWidth)
                            .fillMaxHeight(),
                    ) {
                        BasicText(
                            text = label,
                            style = selectedLabelStyle,
                            color = ColorProducer { selectedInk },
                            maxLines = 1,
                        )
                        if (hasDot) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .background(dotColor, CircleShape),
                            )
                        }
                    }
                }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = liftSpringVal.value.coerceIn(0f, 1f)
                if (t <= 0.01f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
                val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                val cx = overflowPadPx + padPx + (lensSpring.value + 0.5f) * slotWidthPx + stretchSpringVal.value
                val cy = overflowPadPx + barHeightPx * 0.5f
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = cx - curW * 0.5f,
                    top = cy - curH * 0.5f,
                    width = curW,
                    height = curH,
                    spreadPx = 10.dp.toPx() * t.coerceAtLeast(0.30f),
                    tint = Color.Black,
                    alpha = (if (latestIsLight) 0.09f else 0.22f) * t,
                    cornerRadiusPx = curH * 0.5f,
                )
            }

            val effectiveStandaloneBackdrop = remember(kyantBackdrop, activeLabelsBackdrop, liftSpringVal) {
                object : Backdrop {
                    override val isCoordinatesDependent: Boolean = true
                    override fun DrawScope.drawBackdrop(
                        density: Density,
                        coordinates: LayoutCoordinates?,
                        layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
                    ) {
                        val t = liftSpringVal.value.coerceIn(0f, 1f)
                        if (t <= 0.008f) return
                        scale(scaleX = 1f - 0.025f * t, scaleY = 1f - 0.055f * t) {
                            with(kyantBackdrop) {
                                drawBackdrop(density, coordinates, layerBlock)
                            }
                        }
                        with(activeLabelsBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                }
            }
            val dropletEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(latestIsLight) {
                {
                    if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                        vibrancy()
                        val refractionHeightPx = 6.5.dp.toPx().coerceAtMost(size.minDimension * 0.28f)
                        val refractionAmountPx = (if (latestIsLight) 9.5.dp else 9.dp).toPx()
                        if (padding > 0f) {
                            padding = (padding - refractionHeightPx).coerceAtLeast(0f)
                        }
                        runtimeShaderEffect(
                            key = "SQuartorDockPrismLensV5",
                            shaderString = AGSL_KYANT_DOCK_PRISM_DISPERSION_SHADER,
                            uniformShaderName = "content",
                        ) {
                            setFloatUniform("size", size.width, size.height)
                            setFloatUniform("offset", -padding, -padding)
                            setFloatUniform("refractionHeight", refractionHeightPx)
                            setFloatUniform("refractionAmount", -refractionAmountPx)
                            setFloatUniform("depthEffect", if (latestIsLight) 0.72f else 0.70f)
                            setFloatUniform("chromaticAberration", if (latestIsLight) 0.86f else 0.92f)
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints.fixed(staticBaseW, staticBaseH))
                        layout(staticBaseW, staticBaseH) { placeable.placeRelative(0, 0) }
                    }
                    .drawWithContent {
                        if (liftSpringVal.value > 0.008f) {
                            drawContent()
                        }
                    }
                    .drawBackdrop(
                        backdrop = effectiveStandaloneBackdrop,
                        shape = { CircleShape },
                        effects = dropletEffects,
                        highlight = { staticDropletHighlight },
                        shadow = null,
                        innerShadow = null,
                        layerBlock = {
                            val t = liftSpringVal.value.coerceIn(0f, 1f)
                            clip = true
                            shape = CircleShape
                            if (t <= 0.008f) {
                                alpha = 0f
                            } else {
                                val j = jellySpringVal.value.coerceIn(-0.18f, 0.22f)
                                val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                                val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                                val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                                val cx = overflowPadPx + padPx + (lensSpring.value + 0.5f) * slotWidthPx + stretchSpringVal.value
                                val cy = overflowPadPx + barHeightPx * 0.5f
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = cx - curW * 0.5f
                                translationY = cy - curH * 0.5f
                                scaleX = (curW / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.24f)
                                scaleY = (curH / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.18f)
                                alpha = t
                            }
                        },
                        onDrawBackdrop = { drawBg -> drawBg() },
                        onDrawSurface = {
                            val t = liftSpringVal.value.coerceIn(0f, 1f)
                            if (t > 0.008f) {
                                val surfAlpha = (if (latestIsLight) 0.028f else 0.018f) * t
                                val r = size.minDimension * 0.5f
                                drawRoundRect(
                                    color = Color.White.copy(alpha = surfAlpha),
                                    cornerRadius = CornerRadius(r, r),
                                )
                            }
                        },
                    ),
            )
        }

        // Layer C: Horizontal scrub & tap gesture with 1:1 Main Dock VelocityTracker + DockSpring inertia
        val lastIdx = labels.lastIndex
        Box(
            modifier = Modifier
                .width(pillWidthDp)
                .height(MINI_DOCK_HEIGHT)
                .pointerInput(slotWidthPx, pillWidthPx, lastIdx) {
                    val touchSlop = viewConfiguration.touchSlop * 0.5f
                    val maxPullPx = barHeightPx * PULL_LIMIT
                    fun posToIdx(px: Float): Float =
                        ((px - padPx) / slotWidthPx - 0.5f).coerceIn(0f, lastIdx.toFloat())
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val initialIdx = latestSelectedIdx
                        val pressedIdx = posToIdx(startX).roundToInt().coerceIn(0, lastIdx)
                        val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        touchState.pointerActive = true
                        touchState.dropping = false
                        liftSpringVal.springTo(1f, liftUpSpring)
                        swellSpringVal.springTo(1f, pressSpring)
                        buoyancySpringVal.springTo(1f, pressSpring)
                        lensSpring.springTo(pressedIdx.toFloat(), pressSpring)

                        var lastX = startX
                        var lastHapticIdx = pressedIdx
                        var dragged = false
                        var yieldedVertical = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragged) {
                                if (abs(dy) > touchSlop * 1.4f && abs(dy) > abs(dx) * 1.25f) {
                                    yieldedVertical = true
                                    break
                                }
                                if (abs(dx) > touchSlop) {
                                    dragged = true
                                }
                            }
                            if (dragged) {
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                lastX = change.position.x
                                val liveIdx = posToIdx(lastX)
                                lensSpring.springTo(liveIdx, followSpring)
                                val rounded = liveIdx.roundToInt().coerceIn(0, lastIdx)
                                if (rounded != lastHapticIdx) {
                                    lastHapticIdx = rounded
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                val over = when {
                                    lastX < 0f -> lastX
                                    lastX > pillWidthPx -> lastX - pillWidthPx
                                    else -> 0f
                                }
                                val pullTarget = if (over == 0f) 0f else rubberBand(over, maxPullPx)
                                stretchSpringVal.springTo(pullTarget, trackSpring)
                            }
                        }

                        touchState.pointerActive = false
                        stretchSpringVal.springTo(0f, pressSpring)
                        swellSpringVal.springTo(0f, pressSpring)
                        buoyancySpringVal.springTo(0f, pressSpring)

                        if (yieldedVertical) {
                            touchState.dropping = true
                            lensSpring.springTo(latestSelectedIdx.toFloat(), travelSpring)
                            liftSpringVal.springTo(0f, liftDownSpring)
                            return@awaitEachGesture
                        }

                        var releaseVelocityOverride: Float? = null
                        val finalIdx = if (dragged) {
                            val vx = tracker.calculateVelocity().x
                            val velSlots = (vx / slotWidthPx).coerceIn(-12f, 12f)
                            val endPos = posToIdx(lastX)
                            val deltaFromStart = endPos - initialIdx.toFloat()
                            val lead = (velSlots * 0.16f).coerceIn(-1.25f, 1.25f)
                            var flingIdx = (endPos + lead).roundToInt().coerceIn(0, lastIdx)
                            if (flingIdx == initialIdx) {
                                if (abs(deltaFromStart) >= 0.22f && velSlots * deltaFromStart >= -0.4f) {
                                    flingIdx = (initialIdx + sign(deltaFromStart).toInt()).coerceIn(0, lastIdx)
                                } else if (abs(velSlots) >= 1.35f && velSlots * deltaFromStart >= -0.05f) {
                                    flingIdx = (initialIdx + sign(velSlots).toInt()).coerceIn(0, lastIdx)
                                }
                            }
                            releaseVelocityOverride = (velSlots * 0.65f + lensSpring.velocity * 0.35f).coerceIn(-10f, 10f)
                            flingIdx
                        } else {
                            posToIdx(lastX).roundToInt().coerceIn(0, lastIdx)
                        }

                        if (finalIdx != latestSelectedIdx) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnSelect(finalIdx)
                        } else if (!dragged) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }

                        touchState.dropping = true
                        lensSpring.springTo(finalIdx.toFloat(), travelSpring, velocityOverride = releaseVelocityOverride)
                        if (liftSpringVal.value >= LIFT_SNAP && abs(lensSpring.target - lensSpring.value) <= LIFT_RELEASE) {
                            touchState.dropping = false
                            liftSpringVal.springTo(0f, liftDownSpring)
                        }
                    }
                },
        )
    }
}
