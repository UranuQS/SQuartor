package com.squartor.reader.ui.screens

import android.os.Build
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.ios27DockMilkyTintColor
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.jellySpring
import com.squartor.reader.ui.glass.liftDownSpring
import com.squartor.reader.ui.glass.liftUpSpring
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
import kotlinx.coroutines.flow.first

internal const val MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA: Float = 0.28f

/**
 * Computes the exact resting glass tint of [UnifiedFloatingBottomMiniDock] on clean Light Mode pages
 * (composing base glass tint + [MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA] porcelain veil) so Glasmio `Grow`
 * popovers/panels expanding from & collapsing back into the Mini-Dock hand off with 0 brightness or
 * contrast jump. Dark Mode has zero clean-light veil and already matches bit-for-bit via `isDockAnchor`.
 */
internal fun resolveDiscoveryMiniDockAnchorTint(
    isDark: Boolean,
    blurLevel: Float,
): Color {
    if (isDark) return Color.Unspecified
    val blur = blurLevel.coerceIn(0f, 1f)
    val ease = 0.25f * blur + 0.75f * blur * blur
    val baseTintA = (ease * 0.24f).coerceIn(0f, 0.26f) * 0.85f
    val combinedA = (1f - (1f - baseTintA) * (1f - MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA)).coerceIn(0f, 0.92f)
    return Color(0xFFFAFAFC).copy(alpha = combinedA)
}

internal enum class UnifiedMiniDockMode {
    None,
    Discovery,
    Shelf,
    StatsPoster,
    StatsAnnotations,
}

/**
 * Resolves Tab 0's resting Mini-Dock mode strictly from live vertical flip progress (never the eager
 * boolean target `isSearchFaceState`), preventing a 1-frame Discovery Mini-Dock flash over ReadingNow
 * when switching from another tab into Tab 0 and immediately flipping to Discover.
 */
internal fun resolveTab0MiniDockMode(
    flipProgress: Float,
    discoveryVisible: Boolean,
): UnifiedMiniDockMode =
    if (flipProgress >= 0.5f && discoveryVisible) UnifiedMiniDockMode.Discovery else UnifiedMiniDockMode.None

private val SHELF_MINI_LABELS = listOf("在读", "未读", "全部")

private val POSTER_MINI_LABELS = listOf("周", "月", "年", "全部")

private val ANNOT_MINI_LABELS = listOf("书签", "划线", "想法")

internal val MINI_DOCK_HEIGHT = 44.dp

internal val MINI_DOCK_PAD = 4.dp

internal val MINI_DOCK_OVERFLOW_PAD = 18.dp

private val MINI_DOCK_MAX_WIDTH = 248.dp

internal val MINI_DOCK_NEXT_ORB_SIZE = 44.dp

internal val MINI_DOCK_NEXT_ORB_GAP = 8.dp

internal val MINI_DOCK_NEXT_ORB_PITCH = MINI_DOCK_NEXT_ORB_SIZE + MINI_DOCK_NEXT_ORB_GAP

private val MINI_DOCK_STAGE_WIDTH = MINI_DOCK_MAX_WIDTH + MINI_DOCK_NEXT_ORB_PITCH

internal data class MiniDockNextOrbLayout(
    val pillShiftXDp: Float,
    val orbCenterOffsetXDp: Float,
)

/**
 * Pure geometry solver keeping `[ Mini-Dock Pill ] + gap + [ Next-Page Orb ]` horizontally
 * centered at EVERY frame `orbReveal ∈ [0, 1]` (`(pillLeft + orbRight) / 2 == 0`).
 */
internal fun computeMiniDockNextOrbLayout(
    pillWidthDp: Float,
    orbReveal: Float,
    orbSizeDp: Float = MINI_DOCK_NEXT_ORB_SIZE.value,
    orbGapDp: Float = MINI_DOCK_NEXT_ORB_GAP.value,
    orbVisualReveal: Float = orbReveal,
): MiniDockNextOrbLayout {
    val rPill = orbReveal.coerceIn(0f, 1f)
    val rOrb = orbVisualReveal.coerceIn(0f, 1f)
    val orbRadius = orbSizeDp * 0.5f
    val pitch = orbSizeDp + orbGapDp
    val pillShiftX = -pitch * 0.5f * rPill
    val pillRight = pillShiftX + pillWidthDp * 0.5f
    // Starts concentric with the pill's right semicircular cap (`pillRight - orbRadius`) at rOrb=0 and
    // buds smoothly outward to `pillRight + orbGapDp + orbRadius` at rOrb=1; when rPill == rOrb, `(pillLeft + orbRight) / 2 == 0`!
    val orbCenterX = (pillRight - orbRadius) + pitch * rOrb
    return MiniDockNextOrbLayout(
        pillShiftXDp = pillShiftX,
        orbCenterOffsetXDp = orbCenterX,
    )
}

internal val MINI_DOCK_LIGHT_INACTIVE_INK = Color(0xFF4A4D57)

internal val MINI_DOCK_DARK_INACTIVE_INK = Color(0xFF8C909E)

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
    discoveryShowNextOrb: Boolean = false,
    discoveryLoading: Boolean,
    discoveryCategoryLabel: String,
    discoveryCategoryActive: Boolean,
    discoveryCategoryIsRanking: Boolean,
    discoveryLeftVisProvider: () -> Float,
    discoveryCenterVisProvider: () -> Float,
    onDiscoveryLeftPlaced: (Rect) -> Unit,
    onDiscoveryCenterPlaced: (Rect) -> Unit,
    onDiscoveryFullPillPlaced: ((Rect) -> Unit)? = null,
    onDiscoveryForegroundPortalChanged: ((com.squartor.reader.ui.glass.PopoverAnchorPortal?) -> Unit)? = null,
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
    val latestOnFullPillPlaced by rememberUpdatedState(onDiscoveryFullPillPlaced)
    val latestOnForegroundPortalChanged by rememberUpdatedState(onDiscoveryForegroundPortalChanged)

    // Discovery dynamic width (P2 mirrored single-trigger `[ ⊞ 分类 | 第 1 页 ⇅ ]`, smoothly animated when label changes)
    val cleanCatLabel = discoveryCategoryLabel.trim().ifEmpty { "分类" }
    val hasMaxPage = discoveryMaxPage != null && discoveryMaxPage > 1
    val pageText = if (hasMaxPage) "$discoveryPage/$discoveryMaxPage 页" else "第 $discoveryPage 页"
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

    fun isTab2OnPhotoWallAtRest(): Boolean {
        val hasPoster = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: true
        if (!hasPoster) return false
        val fp = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
            ?: if (statsAdaptiveChrome?.wallFaceState?.value == StatsWallFace.AnnotationsWall) 1f else 0f
        return !com.squartor.reader.ui.glass.isDualFaceBackChromeActive(fp)
    }

    fun resolveModeForTab(tab: Int): UnifiedMiniDockMode = when (tab) {
        0 -> resolveTab0MiniDockMode(
            flipProgress = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f,
            discoveryVisible = latestDiscoveryVisible,
        )
        1 -> if (!latestBatchActive && latestShelfVisible) UnifiedMiniDockMode.Shelf else UnifiedMiniDockMode.None
        2 -> {
            // Keep Tab 2 Mini-Dock permanently on `周 | 月 | 年 | 全部` across both PosterWall and AnnotationsWall
            // (zero width morph / zero cross-slide during T1 flip; hides cleanly only while searching annotations or camera-focused).
            val fp = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                ?: if (statsAdaptiveChrome?.wallFaceState?.value == StatsWallFace.AnnotationsWall) 1f else 0f
            val isAnnotFace = com.squartor.reader.ui.glass.isDualFaceBackChromeActive(fp)
            if (isAnnotFace) {
                if (latestAnnotVisible) UnifiedMiniDockMode.StatsPoster else UnifiedMiniDockMode.None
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
            var frozenTransActive: Boolean = false
            var frozenTransFromTab: Int = -1
            var frozenTransToTab: Int = -1
            var frozenTransFromMode: UnifiedMiniDockMode = UnifiedMiniDockMode.None
            var frozenTransToMode: UnifiedMiniDockMode = UnifiedMiniDockMode.None
        }
    }
    // Smooth emergence guards when a horizontal tab switch overlaps a vertical Tab 0 Discover flip OR
    // when Discover's `tab0MiniDockVisible` flips `false -> true` partway through a cold flip,
    // guaranteeing the Discovery Mini-Dock NEVER teleports/flashes in over 1 frame!
    val tab0OverlapRevealAnim = remember { Animatable(1f) }
    val tab0DiscoveryReadyAnim = remember { Animatable(if (Snapshot.withoutReadObservation { latestDiscoveryVisible }) 1f else 0f) }

    fun resolveFrozenTabTransModes(fromTab: Int, toTab: Int): Pair<UnifiedMiniDockMode, UnifiedMiniDockMode> {
        if (!externalHandoffState.frozenTransActive ||
            externalHandoffState.frozenTransFromTab != fromTab ||
            externalHandoffState.frozenTransToTab != toTab
        ) {
            externalHandoffState.frozenTransActive = true
            externalHandoffState.frozenTransFromTab = fromTab
            externalHandoffState.frozenTransToTab = toTab
            externalHandoffState.frozenTransFromMode = resolveModeForTab(fromTab)
            externalHandoffState.frozenTransToMode = resolveModeForTab(toTab)
        }
        return externalHandoffState.frozenTransFromMode to externalHandoffState.frozenTransToMode
    }

    LaunchedEffect(powerSave, homeSearchFlipHost) {
        var wasTrans = false
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            val tab = selectedTabState.value
            val fp = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            val isOpenTarget = homeSearchFlipHost?.isSearchFaceState?.value == true
            Triple(isTrans, tab == 0 && (isOpenTarget || fp > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW), fp)
        }.collectLatest { (isTrans, discoverActive, fp) ->
            if (isTrans) {
                wasTrans = true
                return@collectLatest
            }
            val wasToNone = externalHandoffState.frozenTransToMode == UnifiedMiniDockMode.None
            externalHandoffState.frozenTransActive = false
            if (wasTrans) {
                wasTrans = false
                if (!powerSave && wasToNone && discoverActive && fp > 0.06f) {
                    // Horizontal tab switch (whose target mode was ReadingNow front `None`) just finished
                    // while a newly triggered Discover sheet is already partially up:
                    // rise smoothly from 0 -> 1 over 220ms instead of snapping straight to current `fp`!
                    // When `frozenTransToMode` was ALREADY `Discovery` (Tab 1/2/3 -> already-open Discover),
                    // the Mini-Dock was already visible at 1f throughout the tab slide -> NEVER drop to 0!
                    tab0OverlapRevealAnim.snapTo(0f)
                    tab0OverlapRevealAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    )
                    return@collectLatest
                }
            }
            if (tab0OverlapRevealAnim.value < 0.999f) {
                tab0OverlapRevealAnim.snapTo(1f)
            }
        }
    }
    LaunchedEffect(powerSave, homeSearchFlipHost) {
        snapshotFlow {
            latestDiscoveryVisible to (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f)
        }.collectLatest { (vis, fp) ->
            if (!vis) {
                tab0DiscoveryReadyAnim.snapTo(0f)
            } else if (!powerSave && selectedTabState.value == 0 && fp > 0.08f && tab0DiscoveryReadyAnim.value < 0.99f) {
                tab0DiscoveryReadyAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                )
            } else {
                tab0DiscoveryReadyAnim.snapTo(1f)
            }
        }
    }

    LaunchedEffect(powerSave, statsAdaptiveChrome, homeSearchFlipHost) {
        var prevDrivenExternally = false
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            val homeFp = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            val homeTargetOpen = homeSearchFlipHost?.isSearchFaceState?.value == true
            val isHomeFlipping = !isTrans &&
                selectedTabState.value == 0 &&
                homeSearchFlipHost != null && (
                    homeFp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH ||
                        (homeTargetOpen && homeFp <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW) ||
                        (!homeTargetOpen && homeFp >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH)
                    )
            val statsFp = statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
            val isStatsFlipping = !isTrans &&
                selectedTabState.value == 2 &&
                statsAdaptiveChrome != null &&
                statsFp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
            val isDriven = isTrans || isHomeFlipping || isStatsFlipping
            val showTarget = when {
                globallySuppressedState.value -> false
                isTrans -> resolveModeForTab(transitionToTabState.value) != UnifiedMiniDockMode.None
                isHomeFlipping -> homeFp >= 0.50f && latestDiscoveryVisible
                isStatsFlipping -> if (statsFp >= 0.50f) {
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
            val (fromMode, toMode) = resolveFrozenTabTransModes(fromTab, toTab)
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
            val targetOpen = homeSearchFlipHost.isSearchFaceState.value
            val pendingOpenFrame0 = targetOpen && fp <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
            val pendingCloseFrame0 = !targetOpen && fp >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
            if (pendingOpenFrame0) {
                externalHandoffState.wasExternallyDriven = true
                return 0f
            }
            if (pendingCloseFrame0) {
                externalHandoffState.wasExternallyDriven = true
                return if (latestDiscoveryVisible) {
                    (tab0OverlapRevealAnim.value * tab0DiscoveryReadyAnim.value).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
            if (fp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                externalHandoffState.wasExternallyDriven = true
                // Smooth full-stroke rise out from behind Main Dock (avoids late tail pop-in and mid-transition jump).
                val baseRise = if (fp >= 0.04f) {
                    smoothStep(((fp - 0.04f) / 0.88f).coerceIn(0f, 1f))
                } else {
                    0f
                }
                return (baseRise * tab0OverlapRevealAnim.value * tab0DiscoveryReadyAnim.value).coerceIn(0f, 1f)
            }
            if (fp >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH && latestDiscoveryVisible) {
                val smoothMod = (tab0OverlapRevealAnim.value * tab0DiscoveryReadyAnim.value).coerceIn(0f, 1f)
                if (smoothMod < 0.999f) {
                    return smoothMod
                }
            }
        }
        if (tab == 2 && statsAdaptiveChrome != null) {
            val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            if (fp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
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
                val (fromMode, toMode) = resolveFrozenTabTransModes(fromTab, toTab)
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
                if (fp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                    return 224f
                }
            }
            if (selectedTabState.value == 0 && homeSearchFlipHost != null) {
                val fp = homeSearchFlipHost.flipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW && latestDiscoveryVisible) {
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
                val tab2Photo = isTab2OnPhotoWallAtRest()
                val fromIsPoster = fromTab == 2 && resolveModeForTab(2) == UnifiedMiniDockMode.StatsPoster && tab2Photo
                val toIsPoster = toTab == 2 && resolveModeForTab(2) == UnifiedMiniDockMode.StatsPoster && tab2Photo
                return lerp(if (fromIsPoster) 1f else 0f, if (toIsPoster) 1f else 0f, s)
            }
            if (selectedTabState.value == 2 && statsAdaptiveChrome != null) {
                val hasPoster = statsAdaptiveChrome.hasPosterWallContentState.value
                val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                    return if (hasPoster) (1f - smoothStep(fp)).coerceIn(0f, 1f) else 0f
                }
            }
        }
        val restMode = settledModeState.value.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode
        return if (restMode == UnifiedMiniDockMode.StatsPoster && selectedTabState.value == 2 && isTab2OnPhotoWallAtRest()) {
            1f
        } else {
            0f
        }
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
                val (fromMode, toMode) = resolveFrozenTabTransModes(fromTab, toTab)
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
                if (fp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                    return if (mode == UnifiedMiniDockMode.StatsPoster) 1f to 0f else 0f to 0f
                }
            }
            if (selectedTabState.value == 0 && homeSearchFlipHost != null) {
                val fp = homeSearchFlipHost.flipProgressState.floatValue.coerceIn(0f, 1f)
                if (fp > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW && latestDiscoveryVisible) {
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
                val (fm, tm) = resolveFrozenTabTransModes(transitionFromTabState.value, transitionToTabState.value)
                if (fm != UnifiedMiniDockMode.None) active.add(fm)
                if (tm != UnifiedMiniDockMode.None) active.add(tm)
            } else {
                val tab = selectedTabState.value
                val restMode = settledModeState.value.takeIf { it != UnifiedMiniDockMode.None } ?: lastNonNoneMode
                if (tab == 2 && statsAdaptiveChrome != null) {
                    val fp = statsAdaptiveChrome.wallFlipProgressState.floatValue
                    if (fp in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                        if (!latestPosterCameraFocused || latestAnnotVisible) {
                            active.add(UnifiedMiniDockMode.StatsPoster)
                        }
                    } else if (restMode != UnifiedMiniDockMode.None) {
                        active.add(restMode)
                    }
                } else if (tab == 0 && homeSearchFlipHost != null &&
                    homeSearchFlipHost.flipProgressState.floatValue > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW &&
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

    val isActiveNowState = remember(settledModeState, isTabPagerTransitioningState, internalRevealAnim, homeSearchFlipHost) {
        derivedStateOf {
            settledModeState.value != UnifiedMiniDockMode.None ||
                isTabPagerTransitioningState.value ||
                internalRevealAnim.value > 0.005f ||
                (selectedTabState.value == 0 && (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f) > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW) ||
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

    val nextOrbRevealAnim = remember { Animatable(0f) }
    val nextOrbPopoverBudAnim = remember { Animatable(1f) }
    val discoveryPopoverHiddenState = remember(settledModeState, isTabPagerTransitioningState) {
        derivedStateOf {
            settledModeState.value == UnifiedMiniDockMode.Discovery &&
                !isTabPagerTransitioningState.value &&
                minOf(discoveryLeftVisProvider(), discoveryCenterVisProvider()).coerceIn(0f, 1f) < 0.5f
        }
    }
    val showNextOrbTarget = settledModeState.value == UnifiedMiniDockMode.Discovery &&
        !isTabPagerTransitioningState.value &&
        !globallySuppressedState.value &&
        discoveryShowNextOrb &&
        discoveryHasNext
    LaunchedEffect(showNextOrbTarget, discoveryPopoverHiddenState.value, powerSave, isTabPagerTransitioningState.value) {
        // Freeze pill shift while a Discovery popover is open/collapsing so the popover always
        // lands back onto the exact resting `fullMiniDockRect` without horizontal drift.
        if (discoveryPopoverHiddenState.value && !isTabPagerTransitioningState.value) {
            return@LaunchedEffect
        }
        val target = if (showNextOrbTarget) 1f else 0f
        if (powerSave || isTabPagerTransitioningState.value) {
            nextOrbRevealAnim.snapTo(target)
        } else if (abs(nextOrbRevealAnim.value - target) > 0.002f) {
            nextOrbRevealAnim.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 420f,
                    visibilityThreshold = 0.002f,
                ),
            )
        }
    }
    LaunchedEffect(discoveryPopoverHiddenState.value, showNextOrbTarget, powerSave) {
        if (discoveryPopoverHiddenState.value) {
            // Keep orb tucked inside pill while popover owns the anchor so close handoff has 0 orb flash!
            nextOrbPopoverBudAnim.snapTo(0f)
        } else if (showNextOrbTarget) {
            if (powerSave || nextOrbRevealAnim.value <= 0.5f) {
                nextOrbPopoverBudAnim.snapTo(1f)
            } else if (nextOrbPopoverBudAnim.value < 0.998f) {
                // Smoothly liquid-bud the `( › )` orb right back out of the pill's right cap after popover settle!
                nextOrbPopoverBudAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = 400f,
                        visibilityThreshold = 0.002f,
                    ),
                )
            }
        } else {
            // User switched page inside popover: keep orb hidden while pill glides back to center, then re-arm.
            if (nextOrbRevealAnim.value > 0.01f) {
                snapshotFlow { nextOrbRevealAnim.value <= 0.01f }.first { it }
            }
            nextOrbPopoverBudAnim.snapTo(1f)
        }
    }
    fun evalNextOrbReveal(): Float =
        if (settledModeState.value == UnifiedMiniDockMode.Discovery &&
            !isTabPagerTransitioningState.value &&
            !globallySuppressedState.value
        ) {
            nextOrbRevealAnim.value.coerceIn(0f, 1f)
        } else {
            0f
        }
    fun evalNextOrbVisualReveal(): Float =
        (evalNextOrbReveal() * nextOrbPopoverBudAnim.value.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    fun evalDiscoveryPillShiftXPx(): Float {
        val r = evalNextOrbReveal()
        if (r <= 0.0005f) return 0f
        return with(density) {
            computeMiniDockNextOrbLayout(
                pillWidthDp = evalLiveWidthDp(),
                orbReveal = r,
            ).pillShiftXDp.dp.toPx()
        }
    }
    val nextOrbInteraction = remember { MutableInteractionSource() }
    val nextOrbPressed by nextOrbInteraction.collectIsPressedAsState()
    val nextOrbPressScale by animateFloatAsState(
        targetValue = if (nextOrbPressed && !powerSave) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 480f),
        label = "miniDockNextOrbPressScale",
    )
    // Coarse mount flag: flips ONLY on start/settle so the 144Hz orb spring causes 0 recompositions!
    val mountNextOrbState = remember(
        settledModeState,
        isTabPagerTransitioningState,
        globallySuppressedState,
    ) {
        derivedStateOf {
            settledModeState.value == UnifiedMiniDockMode.Discovery &&
                !isTabPagerTransitioningState.value &&
                !globallySuppressedState.value &&
                (nextOrbRevealAnim.value * nextOrbPopoverBudAnim.value) > 0.005f
        }
    }

    val miniDockGlassGeo = remember { DockBatchedGlassGeometry() }
    SideEffect {
        miniDockGlassGeo.centerZeroLayoutPill = true
        miniDockGlassGeo.zeroLayoutOrbFullRadiusDp = MINI_DOCK_NEXT_ORB_SIZE.value * 0.5f
        miniDockGlassGeo.zeroLayoutOrbFollowPillRightEdge = true
        miniDockGlassGeo.orbVisibleProvider = { evalNextOrbVisualReveal() > 0.01f }
        miniDockGlassGeo.zeroLayoutOrbRevealProvider = { evalNextOrbVisualReveal() }
        miniDockGlassGeo.zeroLayoutOrbGapPxProvider = { with(density) { MINI_DOCK_NEXT_ORB_GAP.toPx() } }
        miniDockGlassGeo.orbScaleProvider = { nextOrbPressScale }
        miniDockGlassGeo.zeroLayoutPillWidthPxProvider = { with(density) { evalLiveWidthDp().dp.toPx() } }
        miniDockGlassGeo.zeroLayoutStretchPxProvider = { stretchSpringVal.value + evalDiscoveryPillShiftXPx() }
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
    val discoveryFgLayer = rememberGraphicsLayer()
    val discoveryFgCropRef = remember { arrayOf(Rect.Zero) }
    val discoveryFgPortal = remember(discoveryFgLayer) {
        com.squartor.reader.ui.glass.PopoverAnchorPortal(
            layer = discoveryFgLayer,
            cropRectProvider = { discoveryFgCropRef[0] },
        )
    }
    SideEffect {
        latestOnForegroundPortalChanged?.invoke(discoveryFgPortal)
    }
    DisposableEffect(discoveryFgPortal) {
        onDispose {
            latestOnForegroundPortalChanged?.invoke(null)
        }
    }

    fun evalDiscoveryPopoverVis(): Float =
        if (settledModeState.value == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
            minOf(discoveryLeftVisProvider(), discoveryCenterVisProvider()).coerceIn(0f, 1f)
        } else {
            1f
        }

    fun publishDiscoveryAnchorIfReady() {
        val coords = pillContainerCoordsRef[0]?.takeIf { it.isAttached } ?: return
        if (settledModeState.value != UnifiedMiniDockMode.Discovery || isTabPagerTransitioningState.value) return
        val fullRect = coords.boundsInRoot()
        if (fullRect.isEmpty) return
        val liveW = with(density) { discoveryWidthDp.toPx() }.coerceAtMost(fullRect.width)
        val shiftX = evalDiscoveryPillShiftXPx()
        val insetX = (fullRect.width - liveW) * 0.5f + shiftX
        val pillLeft = fullRect.left + insetX
        val pillRight = pillLeft + liveW
        val fullPillRect = Rect(
            left = pillLeft,
            top = fullRect.top,
            right = pillRight,
            bottom = fullRect.bottom,
        )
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
        latestOnFullPillPlaced?.invoke(fullPillRect)
        latestOnLeftPlaced(leftAnchorRect)
        latestOnCenterPlaced(pageAnchorRect)
    }
    LaunchedEffect(curSettledMode, discoveryWidthDp, isTabPagerTransitioningState.value, showNextOrbTarget) {
        if (curSettledMode == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
            publishDiscoveryAnchorIfReady()
        }
    }
    LaunchedEffect(curSettledMode) {
        if (curSettledMode != UnifiedMiniDockMode.Discovery) return@LaunchedEffect
        snapshotFlow { nextOrbRevealAnim.value }
            .collect {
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
            .width(MINI_DOCK_STAGE_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2)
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
                    translationY = (1f - p) * riseOffsetPx
                    val riseScale = 0.80f + 0.20f * p.coerceIn(0f, 1.06f)
                    scaleX = riseScale
                    scaleY = riseScale
                    alpha = revealAlpha.coerceIn(0f, 1f)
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
                        .width(MINI_DOCK_STAGE_WIDTH)
                        .height(MINI_DOCK_HEIGHT)
                        .onGloballyPositioned { coords ->
                            pillContainerCoordsRef[0] = coords
                            miniDockGlassGeo.updatePillCoords(coords)
                            if (settledModeState.value == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
                                publishDiscoveryAnchorIfReady()
                            }
                        },
                ) {
                    if (agslHolder != null) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    alpha = evalDiscoveryPopoverVis()
                                }
                                .trueRefractionFusedDockGlass(
                                    geometry = miniDockGlassGeo,
                                    holder = agslHolder,
                                    fusionSpacing = 6.dp,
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
                                            Color(0xFFFAFAFC).copy(alpha = (MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA * cleanW).coerceIn(0f, 0.30f))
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
                                ),
                        )
                    }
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
                                    translationX = stretchSpringVal.value + evalDiscoveryPillShiftXPx()
                                    alpha = evalDiscoveryPopoverVis()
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
                        if (mountNextOrbState.value) {
                            Box(
                                modifier = Modifier
                                    .size(MINI_DOCK_NEXT_ORB_SIZE)
                                    .graphicsLayer {
                                        val rPill = evalNextOrbReveal()
                                        val rOrb = evalNextOrbVisualReveal()
                                        val orbLayout = computeMiniDockNextOrbLayout(
                                            pillWidthDp = evalLiveWidthDp(),
                                            orbReveal = rPill,
                                            orbVisualReveal = rOrb,
                                        )
                                        translationX = orbLayout.orbCenterOffsetXDp.dp.toPx()
                                        val sc = (0.72f + 0.28f * rOrb) * nextOrbPressScale
                                        scaleX = sc
                                        scaleY = sc
                                        alpha = smoothStep(((rOrb - 0.18f) / 0.55f).coerceIn(0f, 1f)) * evalDiscoveryPopoverVis()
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
                                val cx = size.width * 0.5f + stretchSpringVal.value + evalDiscoveryPillShiftXPx()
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
                                        .offset {
                                            IntOffset(evalDiscoveryPillShiftXPx().roundToInt(), 0)
                                        }
                                        .graphicsLayer {
                                            val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.Discovery)
                                            alpha = a
                                            translationX = dxDp.dp.toPx()
                                        }
                                        .drawWithContent {
                                            if (size.width > 1f && size.height > 1f) {
                                                val recW = kotlin.math.ceil(size.width).toInt().coerceAtLeast(1)
                                                val recH = kotlin.math.ceil(size.height).toInt().coerceAtLeast(1)
                                                discoveryFgCropRef[0] = Rect(0f, 0f, size.width, size.height)
                                                discoveryFgLayer.record(size = IntSize(recW, recH)) {
                                                    this@drawWithContent.drawContent()
                                                }
                                                discoveryFgPortal.markUpdated()
                                            }
                                            if (evalDiscoveryPopoverVis() > 0.005f) {
                                                drawLayer(discoveryFgLayer)
                                            }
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

                    // Unified Right Floating Next-Page Glass Orb (`( › )`) emerging on the last vertical snap page
                    // while shifting `[ Mini-Dock ] + 8dp + [ › ]` cleanly left so the entire row stays dead-centered!
                    if (mountNextOrbState.value) {
                        val orbIconTint = if (appPalette.isLight) Color(0xFF1F232C) else Color(0xFFF2F4FA)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                // `.offset` MUST precede `.size` so the 44dp hit-test bounds shift with the orb!
                                .offset {
                                    val rPill = evalNextOrbReveal()
                                    val rOrb = evalNextOrbVisualReveal()
                                    val orbLayout = computeMiniDockNextOrbLayout(
                                        pillWidthDp = evalLiveWidthDp(),
                                        orbReveal = rPill,
                                        orbVisualReveal = rOrb,
                                    )
                                    IntOffset(orbLayout.orbCenterOffsetXDp.dp.toPx().roundToInt(), 0)
                                }
                                .size(MINI_DOCK_NEXT_ORB_SIZE)
                                .graphicsLayer {
                                    val r = evalNextOrbVisualReveal()
                                    val sc = (0.60f + 0.40f * smoothStep(((r - 0.18f) / 0.82f).coerceIn(0f, 1f))) * nextOrbPressScale
                                    scaleX = sc
                                    scaleY = sc
                                    alpha = smoothStep(((r - 0.28f) / 0.52f).coerceIn(0f, 1f)) * evalDiscoveryPopoverVis()
                                }
                                .clickable(
                                    interactionSource = nextOrbInteraction,
                                    indication = null,
                                    enabled = showNextOrbTarget && discoveryHasNext && !discoveryLoading,
                                    role = Role.Button,
                                    onClickLabel = "下一页",
                                    onClick = {
                                        if (evalNextOrbVisualReveal() > 0.45f && evalDiscoveryPopoverVis() > 0.5f && discoveryHasNext && !discoveryLoading) {
                                            onDiscoveryNextPage()
                                        }
                                    },
                                ),
                        ) {
                            if (discoveryLoading) {
                                CircularProgressIndicator(
                                    color = orbIconTint.copy(alpha = 0.82f),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "下一页",
                                    tint = orbIconTint,
                                    modifier = Modifier.size(22.dp),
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
                    ((MINI_DOCK_STAGE_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2 - segPillWidthDp) * 0.5f).toPx()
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
