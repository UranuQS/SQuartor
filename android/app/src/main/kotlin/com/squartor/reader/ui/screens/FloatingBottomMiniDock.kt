package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DiscoveryMiniDockInnerRow
import com.squartor.reader.ui.glass.DockBatchedGlassGeometry
import com.squartor.reader.ui.glass.DockSpring
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.MINI_DOCK_DARK_INACTIVE_INK
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import com.squartor.reader.ui.glass.MINI_DOCK_LIGHT_INACTIVE_INK
import com.squartor.reader.ui.glass.MINI_DOCK_OVERFLOW_PAD
import com.squartor.reader.ui.glass.MINI_DOCK_PAD
import com.squartor.reader.ui.glass.MiniDockLiftedPrismDropletOverlay
import com.squartor.reader.ui.glass.MiniDockScrubSession
import com.squartor.reader.ui.glass.MiniDockSegmentedInnerTrack
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.glassLayerBackdrop
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.ios27DockMilkyTintColor
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.miniDockSegmentedScrubGesture
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberMiniDockBubblePhysics
import com.squartor.reader.ui.glass.rememberMiniDockDropletScratch
import com.squartor.reader.ui.glass.resolveDiscoveryMiniDockSegmentWidths
import com.squartor.reader.ui.glass.trueRefractionFusedDockGlass
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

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
    val blur = blurLevel.coerceIn(0f, 1f)
    val ease = 0.25f * blur + 0.75f * blur * blur
    if (isDark) {
        return Color(0xFF1F1E2A).copy(alpha = (0.34f + ease * 0.24f).coerceIn(0.32f, 0.56f) * 0.85f)
    }
    val baseTintA = (ease * 0.24f).coerceIn(0f, 0.26f) * 0.85f
    val combinedA = (1f - (1f - baseTintA) * (1f - MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA)).coerceIn(0f, 0.92f)
    return Color.White.copy(alpha = combinedA)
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

private val MINI_DOCK_MAX_WIDTH = 260.dp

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
    backdrop: GlassSceneBackdrop?,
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
    discoveryRightLabelOverride: String? = null,
    discoveryRightActive: Boolean = false,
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
    shelfTrailingLabel: String? = null,
    shelfMaxBookCount: Int = 0,
    shelfPetReactionKey: Any? = null,
    shelfPetRelocationEpoch: Int = 0,
    shelfStraddleDeltaYPx: Float = 0f,
    shelfStraddleTopInRootPx: Float = 0f,
    shelfFlightEpoch: Int = 0,
    shelfFlightToBottom: Boolean = true,
    shelfFlyingToStraddle: Boolean = false,
    onShelfFlightToStraddleSettled: () -> Unit = {},
    onShelfFlightActiveChanged: (Boolean) -> Unit = {},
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
    val homeSearchFlipHost = LocalHomeSearchFlipHost.current
    // Persist consumed shelf relocation epoch across UnifiedMiniDockMode.Shelf mount/unmount cycles
    // so tab switches never replay or invent a vertical relocation fling.
    // Start at 0 so the very first shelf waterfall <-> collapsed switch (when UnifiedFloatingBottomMiniDock
    // mounts for the first time) is NEVER skipped as "already consumed", while cold-starting on any shelf has epoch 0.
    val consumedShelfRelocationEpochRef = remember { intArrayOf(0) }
    val consumedShelfFlightEpochState = remember { mutableIntStateOf(0) }
    val shelfRelocationOffsetY = remember { Animatable(0f) }
    val shelfHandoffAlpha = remember { Animatable(1f) }
    val shelfHandoffInProgressRef = remember { booleanArrayOf(false) }
    val shelfHandoffHiddenState = remember { mutableStateOf(false) }
    val restingBottomPillTopInRootRef = remember { floatArrayOf(0f) }
    val latestOnShelfFlightToStraddleSettled by rememberUpdatedState(onShelfFlightToStraddleSettled)
    val latestOnShelfFlightActiveChanged by rememberUpdatedState(onShelfFlightActiveChanged)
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
    val hasMaxPage = discoveryRightLabelOverride == null && discoveryMaxPage != null && discoveryMaxPage > 1
    val pageText = discoveryRightLabelOverride?.takeIf { it.isNotBlank() }
        ?: if (hasMaxPage) "$discoveryPage/$discoveryMaxPage 页" else "第 $discoveryPage 页"
    val (targetDiscLeftW, targetDiscRightW) = resolveDiscoveryMiniDockSegmentWidths(
        categoryLabel = cleanCatLabel,
        pageText = pageText,
        hasMaxPage = hasMaxPage || discoveryRightLabelOverride != null,
    )
    val animDiscLeftW by animateDpAsState(
        targetValue = targetDiscLeftW,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "unifiedMiniDockDiscLeftW",
    )
    val animDiscRightW by animateDpAsState(
        targetValue = targetDiscRightW,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "unifiedMiniDockDiscRightW",
    )
    val discoveryWidthDp = (animDiscLeftW + animDiscRightW + 1.dp).coerceAtMost(MINI_DOCK_MAX_WIDTH)

    val hasShelfTrailing = !shelfTrailingLabel.isNullOrBlank()
    val shelfSlotWidthDp = if (hasShelfTrailing) 58.dp else 64.dp
    val shelfTrailingSlotWidthDp = if (shelfMaxBookCount >= 1000) 66.dp else 60.dp
    val shelfSegTrackWidthDp = shelfSlotWidthDp * SHELF_MINI_LABELS.size + MINI_DOCK_PAD * 2
    val shelfPillWidthDp = if (hasShelfTrailing) {
        (shelfSegTrackWidthDp + 6.dp + shelfTrailingSlotWidthDp).coerceAtMost(MINI_DOCK_MAX_WIDTH)
    } else {
        shelfSegTrackWidthDp
    }

    fun widthDpForMode(mode: UnifiedMiniDockMode): Float = when (mode) {
        UnifiedMiniDockMode.Discovery -> discoveryWidthDp.value
        UnifiedMiniDockMode.Shelf -> shelfPillWidthDp.value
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

    val globallySuppressedState = remember(hideDockState, showStatsDetailState, showImportPageState, selectedTabState, homeSearchFlipHost) {
        derivedStateOf {
            val isSingleSearchDrill = selectedTabState.value == 0 &&
                homeSearchFlipHost?.isSearchFaceState?.value == true &&
                homeSearchFlipHost.isSingleSearchDrillDownState.value &&
                !homeSearchFlipHost.showRecentReadingPageState.value &&
                !homeSearchFlipHost.showComicUpdatesPageState.value
            val effectiveHideDock = hideDockState.value && !isSingleSearchDrill
            effectiveHideDock ||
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

    LaunchedEffect(homeSearchFlipHost) {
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
                if (wasToNone && discoverActive && fp > 0.06f) {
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
    LaunchedEffect(homeSearchFlipHost) {
        snapshotFlow {
            latestDiscoveryVisible to (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f)
        }.collectLatest { (vis, fp) ->
            if (!vis) {
                tab0DiscoveryReadyAnim.snapTo(0f)
            } else if (selectedTabState.value == 0 && fp > 0.08f && tab0DiscoveryReadyAnim.value < 0.99f) {
                tab0DiscoveryReadyAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                )
            } else {
                tab0DiscoveryReadyAnim.snapTo(1f)
            }
        }
    }

    LaunchedEffect(statsAdaptiveChrome, homeSearchFlipHost) {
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
            val isShelfFlightPendingOrActive =
                shelfFlightEpoch > consumedShelfFlightEpochState.intValue ||
                    abs(shelfRelocationOffsetY.value) > 0.5f ||
                    shelfFlyingToStraddle
            if (show) {
                if (shelfHandoffHiddenState.value) {
                    shelfHandoffHiddenState.value = false
                }
                if (isShelfFlightPendingOrActive && mode == UnifiedMiniDockMode.Shelf) {
                    internalRevealAnim.snapTo(1f)
                } else {
                    internalRevealAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 480f,
                            visibilityThreshold = 0.002f,
                        ),
                    )
                }
            } else {
                if (shelfHandoffInProgressRef[0]) {
                    return@collectLatest
                }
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

    // Continuous vertical flight between Shelf mid-screen straddle and bottom floating Mini-Dock (12dp above Main Dock):
    // MainAppShell temporarily bakes full-screen rootPreBlur while tab1MiniDockFlightActive == true so the glass
    // capsule never loses its refracted backdrop when gliding across the middle of the screen.
    LaunchedEffect(shelfFlightEpoch) {
        if (shelfFlightEpoch <= consumedShelfFlightEpochState.intValue) return@LaunchedEffect
        consumedShelfFlightEpochState.intValue = shelfFlightEpoch
        shelfHandoffHiddenState.value = false
        val exactStartDeltaY = if (restingBottomPillTopInRootRef[0] > 0f && shelfStraddleTopInRootPx > 0f) {
            (shelfStraddleTopInRootPx - restingBottomPillTopInRootRef[0]).coerceAtMost(0f)
        } else {
            shelfStraddleDeltaYPx.coerceAtMost(0f)
        }
        if (exactStartDeltaY >= -2f || isTabPagerTransitioningState.value || selectedTabState.value != 1) {
            shelfHandoffAlpha.snapTo(1f)
            shelfRelocationOffsetY.snapTo(0f)
            if (!shelfFlightToBottom) {
                Snapshot.withMutableSnapshot {
                    latestOnShelfFlightToStraddleSettled()
                    shelfHandoffHiddenState.value = true
                }
            }
            latestOnShelfFlightActiveChanged(false)
            return@LaunchedEffect
        }
        latestOnShelfFlightActiveChanged(true)
        try {
            if (shelfFlightToBottom) {
                shelfHandoffAlpha.snapTo(1f)
                internalRevealAnim.snapTo(1f)
                shelfRelocationOffsetY.snapTo(exactStartDeltaY)
                shelfRelocationOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = 420f,
                        visibilityThreshold = 0.5f,
                    ),
                )
                shelfRelocationOffsetY.snapTo(0f)
            } else {
                // Upward flight is owned directly by ShelfStraddlingStickyFilterPill: hide bottom dock immediately.
                shelfHandoffHiddenState.value = true
                latestOnShelfFlightToStraddleSettled()
                internalRevealAnim.snapTo(0f)
                shelfRelocationOffsetY.snapTo(0f)
                shelfHandoffAlpha.snapTo(1f)
            }
        } finally {
            latestOnShelfFlightActiveChanged(false)
        }
    }
    LaunchedEffect(selectedTabState.value, isTabPagerTransitioningState.value) {
        if (selectedTabState.value != 1 || isTabPagerTransitioningState.value) {
            shelfHandoffHiddenState.value = false
            if (abs(shelfRelocationOffsetY.value) > 0.5f) {
                shelfRelocationOffsetY.snapTo(0f)
            }
            if (shelfHandoffAlpha.value < 0.999f) {
                shelfHandoffAlpha.snapTo(1f)
            }
            if (shelfFlyingToStraddle) {
                latestOnShelfFlightToStraddleSettled()
            }
            latestOnShelfFlightActiveChanged(false)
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
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = if (shouldDropToBottom) 400f else 540f,
            visibilityThreshold = 0.002f,
        ),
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
    val posterLightFracAnim = remember {
        val initLight = Snapshot.withoutReadObservation { posterBotIsLightState?.value } ?: false
        Animatable(if (initLight) 1f else 0f)
    }
    LaunchedEffect(posterBotIsLightState) {
        if (posterBotIsLightState == null) return@LaunchedEffect
        snapshotFlow { posterBotIsLightState.value }
            .distinctUntilChanged()
            .collectLatest { isLight ->
                val target = if (isLight) 1f else 0f
                if (abs(posterLightFracAnim.value - target) > 0.001f) {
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
    val allModeLenses = remember(shelfLens, posterLens, annotLens) {
        listOf(shelfLens, posterLens, annotLens)
    }
    val activeTouchModeRef = remember { arrayOfNulls<UnifiedMiniDockMode>(1) }
    val physics = rememberMiniDockBubblePhysics(
        extraLensSprings = allModeLenses,
        resolveDrivingLens = {
            when (activeTouchModeRef[0]) {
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
        },
    )

    LaunchedEffect(shelfIdx) {
        physics.syncSelectionToLens(
            lens = shelfLens,
            targetIdx = shelfIdx,
            instant = settledModeState.value != UnifiedMiniDockMode.Shelf,
            onStartTravel = { activeTouchModeRef[0] = UnifiedMiniDockMode.Shelf },
        )
    }
    LaunchedEffect(posterIdx) {
        physics.syncSelectionToLens(
            lens = posterLens,
            targetIdx = posterIdx,
            instant = settledModeState.value != UnifiedMiniDockMode.StatsPoster,
            onStartTravel = { activeTouchModeRef[0] = UnifiedMiniDockMode.StatsPoster },
        )
    }
    LaunchedEffect(annotIdx) {
        physics.syncSelectionToLens(
            lens = annotLens,
            targetIdx = annotIdx,
            instant = settledModeState.value != UnifiedMiniDockMode.StatsAnnotations,
            onStartTravel = { activeTouchModeRef[0] = UnifiedMiniDockMode.StatsAnnotations },
        )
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
    val agslHolder = dockPreBlurredHolder
    val isolatedFallbackBackdrop = rememberIsolatedVitroBackdrop(if (agslHolder != null) null else backdrop)

    val nextOrbRevealAnim = remember { Animatable(0f) }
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
    LaunchedEffect(showNextOrbTarget, discoveryPopoverHiddenState.value, isTabPagerTransitioningState.value) {
        // Freeze pill shift & orb position while a Discovery popover is open/collapsing so the popover
        // always lands cleanly on `fullMiniDockRect` while `( › )` stays continuously alive in place
        // (0 vanish flash on open, 0 delayed re-bud on close).
        if (discoveryPopoverHiddenState.value && !isTabPagerTransitioningState.value) {
            return@LaunchedEffect
        }
        val target = if (showNextOrbTarget) 1f else 0f
        if (isTabPagerTransitioningState.value) {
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
    fun evalNextOrbReveal(): Float =
        if (settledModeState.value == UnifiedMiniDockMode.Discovery &&
            !isTabPagerTransitioningState.value &&
            !globallySuppressedState.value
        ) {
            nextOrbRevealAnim.value.coerceIn(0f, 1f)
        } else {
            0f
        }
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
        targetValue = if (nextOrbPressed) 1.10f else 1f,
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
                nextOrbRevealAnim.value > 0.005f
        }
    }

    val miniDockGlassGeo = remember { DockBatchedGlassGeometry() }
    SideEffect {
        miniDockGlassGeo.centerZeroLayoutPill = true
        miniDockGlassGeo.zeroLayoutOrbFullRadiusDp = MINI_DOCK_NEXT_ORB_SIZE.value * 0.5f
        miniDockGlassGeo.zeroLayoutOrbFollowPillRightEdge = true
        miniDockGlassGeo.orbVisibleProvider = { evalNextOrbReveal() > 0.01f }
        miniDockGlassGeo.zeroLayoutOrbRevealProvider = { evalNextOrbReveal() }
        miniDockGlassGeo.zeroLayoutOrbGapPxProvider = { with(density) { MINI_DOCK_NEXT_ORB_GAP.toPx() } }
        miniDockGlassGeo.orbScaleProvider = { nextOrbPressScale }
        miniDockGlassGeo.zeroLayoutPillWidthPxProvider = { with(density) { evalLiveWidthDp().dp.toPx() } }
        miniDockGlassGeo.zeroLayoutStretchPxProvider = { physics.stretchSpring.value + evalDiscoveryPillShiftXPx() }
    }

    // Match LiquidNavigationDock 1:1: always record miniDockKyantBackdrop with Auto compositing so HWUI never
    // wipes the RenderNode across width transitions, and composite active labels into the SAME 7-band prism pass!
    val dropletScratch = rememberMiniDockDropletScratch()

    LaunchedEffect(isTabPagerTransitioningState.value) {
        if (isTabPagerTransitioningState.value) {
            activeTouchModeRef[0] = null
            physics.resetAll()
        }
    }

    val padPx = with(density) { MINI_DOCK_PAD.toPx() }
    val barHeightPx = with(density) { MINI_DOCK_HEIGHT.toPx() }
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
        UnifiedMiniDockMode.Shelf -> shelfSlotWidthDp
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

    fun evalEffectiveDarkFrac(): Float {
        val cleanDark = if (appPalette.isLight) 0f else 1f
        val photoW = evalPhotoWallWeight()
        if (photoW <= 0.003f) return cleanDark
        val posterDark = (1f - posterLightFracAnim.value).coerceIn(0f, 1f)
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

    val stageBoxHeightDp = MINI_DOCK_HEIGHT + MINI_DOCK_OVERFLOW_PAD * 2
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .padding(bottom = miniDockOuterBottomPad)
            .offset {
                val dropY = (dropDistancePx * dropProgressState.value).roundToInt()
                val animatedRelocY = shelfRelocationOffsetY.value
                val consumedEpoch = consumedShelfFlightEpochState.intValue
                val pendingDownwardStartY = if (
                    shelfFlightEpoch > consumedEpoch &&
                    shelfFlightToBottom &&
                    !isTabPagerTransitioningState.value &&
                    selectedTabState.value == 1
                ) {
                    if (restingBottomPillTopInRootRef[0] > 0f && shelfStraddleTopInRootPx > 0f) {
                        (shelfStraddleTopInRootPx - restingBottomPillTopInRootRef[0]).coerceAtMost(0f)
                    } else {
                        shelfStraddleDeltaYPx.coerceAtMost(0f)
                    }
                } else {
                    animatedRelocY
                }
                val relocY = if (curSettledMode == UnifiedMiniDockMode.Shelf || shelfFlyingToStraddle || shelfHandoffInProgressRef[0]) {
                    pendingDownwardStartY.roundToInt()
                } else {
                    0
                }
                IntOffset(0, dropY + relocY)
            }
            .width(MINI_DOCK_STAGE_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2)
            .height(stageBoxHeightDp + INK_PET_TOP_HEADROOM_DP)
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
                val hideForUpwardTakeover = shelfHandoffHiddenState.value ||
                    (shelfFlightEpoch > consumedShelfFlightEpochState.intValue && !shelfFlightToBottom)
                if (hideForUpwardTakeover) return@drawWithContent
                val p = evalLiveRise()
                val revealAlpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot = true)
                val dropP = dropProgressState.value
                if (revealAlpha <= 0.004f || (settledModeState.value == UnifiedMiniDockMode.None && dropP > 0.02f && !isTabPagerTransitioningState.value)) {
                    return@drawWithContent
                }
                // Clip cleanly at Main Dock's top rim during rise/retract; disable clip when intentionally dropped to Main Dock bottom or flying vertically
                val isVerticallyRelocating = abs(shelfRelocationOffsetY.value) > 0.5f ||
                    shelfFlyingToStraddle ||
                    shelfHandoffInProgressRef[0] ||
                    shelfFlightEpoch > consumedShelfFlightEpochState.intValue
                if (!shouldDropToBottom && dropP < 0.02f && !isVerticallyRelocating) {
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
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = evalLiveRise()
                    val revealAlpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot = true)
                    translationY = (1f - p) * riseOffsetPx
                    val riseScale = 0.80f + 0.20f * p.coerceIn(0f, 1.06f)
                    scaleX = riseScale
                    scaleY = riseScale
                    val hideForUpwardTakeover = shelfHandoffHiddenState.value ||
                        (shelfFlightEpoch > consumedShelfFlightEpochState.intValue && !shelfFlightToBottom)
                    alpha = if (hideForUpwardTakeover) 0f else (revealAlpha * shelfHandoffAlpha.value).coerceIn(0f, 1f)
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(MINI_DOCK_STAGE_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2)
                    .height(stageBoxHeightDp),
            ) {
            // Layer A: Single Persistent Liquid Glass Shell + Continuous Cross-Morphing Slot Content
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (physics.liftSpring.value > 0.008f) {
                            activeSegLens.value
                        }
                    }
                    .glassLayerBackdrop(dropletScratch.kyantBackdrop),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(MINI_DOCK_STAGE_WIDTH)
                        .height(MINI_DOCK_HEIGHT)
                        .onGloballyPositioned { coords ->
                            pillContainerCoordsRef[0] = coords
                            miniDockGlassGeo.updatePillCoords(coords)
                            if (coords.isAttached && evalLiveRise() >= 0.98f &&
                                abs(shelfRelocationOffsetY.value) <= 0.5f &&
                                !shelfFlyingToStraddle &&
                                !shelfHandoffInProgressRef[0] &&
                                shelfFlightEpoch <= consumedShelfFlightEpochState.intValue
                            ) {
                                val appliedDropY = dropDistancePx * dropProgressState.value
                                val restingTop = coords.boundsInRoot().top - appliedDropY
                                if (restingTop > 0f) {
                                    restingBottomPillTopInRootRef[0] = restingTop
                                }
                            }
                            if (settledModeState.value == UnifiedMiniDockMode.Discovery && !isTabPagerTransitioningState.value) {
                                publishDiscoveryAnchorIfReady()
                            }
                        },
                ) {
                    if (agslHolder != null) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .trueRefractionFusedDockGlass(
                                    geometry = miniDockGlassGeo,
                                    holder = agslHolder,
                                    fusionSpacing = 6.dp,
                                    appIsLight = appPalette.isLight,
                                    blurLevel = blurLevel,
                                    darkSurfaceFracProvider = { evalEffectiveDarkFrac() },
                                    buoyancyProvider = { physics.buoyancySpring.value - physics.swellSpring.value * 0.6f },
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
                                            Color.White.copy(alpha = (MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA * cleanW).coerceIn(0f, 0.30f))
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
                                            Color.White.copy(alpha = 0.94f),
                                            Color(0xFF1F1E2A).copy(alpha = 0.92f),
                                            df,
                                        )
                                    },
                                    fallbackBorderColor = fallbackBorderColor,
                                    suspended = false,
                                    shadowScaleProvider = { 1f },
                                    pillVisibleProvider = { evalDiscoveryPopoverVis() > 0.5f },
                                ),
                        )
                    }
                    // Fallback single-capsule glass when pre-blurred AGSL backdrop is unavailable (e.g., Robolectric)
                    if (agslHolder == null) {
                        val fallbackWidthDp = evalLiveWidthDp().dp
                        val fallbackTint = ios27DockMilkyTintColor(palette = appPalette, style = style)
                        Box(
                            modifier = Modifier
                                .width(fallbackWidthDp)
                                .height(MINI_DOCK_HEIGHT)
                                .graphicsLayer {
                                    val s = physics.swellSpring.value
                                    val b = physics.buoyancySpring.value
                                    val zScale = 1f - b * 0.028f + s * 0.018f
                                    scaleX = zScale
                                    scaleY = zScale
                                    translationX = physics.stretchSpring.value + evalDiscoveryPillShiftXPx()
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
                                    shadowScale = 1f,
                                    showFingerHighlight = false,
                                ),
                        )
                        if (mountNextOrbState.value) {
                            Box(
                                modifier = Modifier
                                    .size(MINI_DOCK_NEXT_ORB_SIZE)
                                    .graphicsLayer {
                                        val r = evalNextOrbReveal()
                                        val orbLayout = computeMiniDockNextOrbLayout(
                                            pillWidthDp = evalLiveWidthDp(),
                                            orbReveal = r,
                                        )
                                        translationX = orbLayout.orbCenterOffsetXDp.dp.toPx()
                                        val sc = (0.72f + 0.28f * r) * nextOrbPressScale
                                        scaleX = sc
                                        scaleY = sc
                                        alpha = smoothStep(((r - 0.18f) / 0.55f).coerceIn(0f, 1f))
                                    }
                                    .ios27GlassSurface(
                                        shape = CircleShape,
                                        palette = appPalette,
                                        style = style,
                                        variant = Ios27GlassVariant.Chrome,
                                        backdrop = isolatedFallbackBackdrop,
                                        tintOverride = fallbackTint,
                                        showContrastBorder = false,
                                        shadowScale = 1f,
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
                                val s = physics.swellSpring.value
                                val b = physics.buoyancySpring.value
                                val zScale = 1f - b * 0.028f + s * 0.018f
                                val curW = (evalLiveWidthDp().dp.toPx() * zScale).coerceIn(2f, size.width)
                                val curH = (size.height * zScale).coerceIn(2f, size.height)
                                val cx = size.width * 0.5f + physics.stretchSpring.value + evalDiscoveryPillShiftXPx()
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
                                    canJumpPage = discoveryRightLabelOverride != null || discoveryPage > 1 || discoveryHasNext || hasMaxPage,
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

                            @Composable
                            fun MountedSegmentedTrack(
                                mode: UnifiedMiniDockMode,
                                labels: List<String>,
                                selectedIndex: Int,
                                slotWidth: Dp,
                                lensSpring: DockSpring,
                                photoWeightProvider: () -> Float,
                            ) {
                                val isPrimary = primaryMode == mode && !isTabPagerTransitioningState.value
                                MiniDockSegmentedInnerTrack(
                                    labels = labels,
                                    selectedIndex = selectedIndex,
                                    slotWidth = slotWidth,
                                    lensSpring = lensSpring,
                                    liftSpring = if (activeSegmentedMode == mode) physics.liftSpring else null,
                                    jellySpring = if (activeSegmentedMode == mode) physics.jellySpring else null,
                                    useKyantDroplet = activeSegmentedMode == mode,
                                    growthPx = growthPx,
                                    barHeightPx = barHeightPx,
                                    padPx = padPx,
                                    selectedLabelStyle = selectedLabelStyle,
                                    unselectedLabelStyle = unselectedLabelStyle,
                                    restPillFillProvider = {
                                        val lf = evalEffectiveLightFrac().coerceIn(0f, 1f)
                                        val photoW = photoWeightProvider().coerceIn(0f, 1f)
                                        lerpColor(
                                            lerpColor(darkBaseRestPillFill, darkPhotoRestPillFill, photoW),
                                            lightRestPillFill,
                                            lf,
                                        )
                                    },
                                    selectedInkProvider = {
                                        lerpColor(darkSelectedInk, lightSelectedInk, evalEffectiveLightFrac().coerceIn(0f, 1f))
                                    },
                                    inactiveInkProvider = {
                                        val lf = evalEffectiveLightFrac().coerceIn(0f, 1f)
                                        val photoW = photoWeightProvider().coerceIn(0f, 1f)
                                        lerpColor(
                                            lerpColor(MINI_DOCK_DARK_INACTIVE_INK, darkPhotoInactiveInk, photoW),
                                            MINI_DOCK_LIGHT_INACTIVE_INK,
                                            lf,
                                        )
                                    },
                                    modifier = Modifier
                                        .then(if (!isPrimary) Modifier.clearAndSetSemantics {} else Modifier)
                                        .graphicsLayer {
                                            val (a, dxDp) = evalModeVisual(mode)
                                            val s = physics.swellSpring.value
                                            val b = physics.buoyancySpring.value
                                            val zScale = if (isPrimary) 1f - b * 0.028f + s * 0.018f else 1f
                                            alpha = a
                                            translationX = dxDp.dp.toPx() + if (isPrimary) physics.stretchSpring.value else 0f
                                            scaleX = zScale
                                            scaleY = zScale
                                        },
                                )
                            }

                            if (UnifiedMiniDockMode.Shelf in mounted) {
                                if (hasShelfTrailing) {
                                    val isPrimary = primaryMode == UnifiedMiniDockMode.Shelf && !isTabPagerTransitioningState.value
                                    val trailingStyle = remember {
                                        TextStyle(
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        )
                                    }
                                    val dividerColor = if (appPalette.isLight) {
                                        Color.Black.copy(alpha = 0.18f)
                                    } else {
                                        Color.White.copy(alpha = 0.22f)
                                    }
                                    val trailingInk = if (appPalette.isLight) {
                                        MINI_DOCK_LIGHT_INACTIVE_INK
                                    } else {
                                        Color.White.copy(alpha = 0.72f)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .then(if (!isPrimary) Modifier.clearAndSetSemantics {} else Modifier)
                                            .graphicsLayer {
                                                val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.Shelf)
                                                val s = physics.swellSpring.value
                                                val b = physics.buoyancySpring.value
                                                val zScale = if (isPrimary) 1f - b * 0.028f + s * 0.018f else 1f
                                                alpha = a
                                                translationX = dxDp.dp.toPx() + if (isPrimary) physics.stretchSpring.value else 0f
                                                scaleX = zScale
                                                scaleY = zScale
                                            }
                                            .width(shelfPillWidthDp)
                                            .height(MINI_DOCK_HEIGHT)
                                            .padding(MINI_DOCK_PAD),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            MiniDockSegmentedInnerTrack(
                                                labels = SHELF_MINI_LABELS,
                                                selectedIndex = shelfIdx,
                                                slotWidth = shelfSlotWidthDp,
                                                lensSpring = shelfLens,
                                                liftSpring = if (activeSegmentedMode == UnifiedMiniDockMode.Shelf) physics.liftSpring else null,
                                                jellySpring = if (activeSegmentedMode == UnifiedMiniDockMode.Shelf) physics.jellySpring else null,
                                                useKyantDroplet = activeSegmentedMode == UnifiedMiniDockMode.Shelf,
                                                growthPx = growthPx,
                                                barHeightPx = barHeightPx,
                                                padPx = padPx,
                                                selectedLabelStyle = selectedLabelStyle,
                                                unselectedLabelStyle = unselectedLabelStyle,
                                                restPillFillProvider = {
                                                    val lf = evalEffectiveLightFrac().coerceIn(0f, 1f)
                                                    lerpColor(darkBaseRestPillFill, lightRestPillFill, lf)
                                                },
                                                selectedInkProvider = {
                                                    lerpColor(Color.White, lightSelectedInk, evalEffectiveLightFrac().coerceIn(0f, 1f))
                                                },
                                                inactiveInkProvider = {
                                                    val lf = evalEffectiveLightFrac().coerceIn(0f, 1f)
                                                    lerpColor(Color.White.copy(alpha = 0.72f), MINI_DOCK_LIGHT_INACTIVE_INK, lf)
                                                },
                                                includeOuterPadding = false,
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(14.dp)
                                                    .background(dividerColor),
                                            )
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .width(shelfTrailingSlotWidthDp)
                                                    .fillMaxHeight(),
                                            ) {
                                                BasicText(
                                                    text = shelfTrailingLabel.orEmpty(),
                                                    style = trailingStyle,
                                                    color = ColorProducer { trailingInk },
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Clip,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    MountedSegmentedTrack(
                                        mode = UnifiedMiniDockMode.Shelf,
                                        labels = SHELF_MINI_LABELS,
                                        selectedIndex = shelfIdx,
                                        slotWidth = shelfSlotWidthDp,
                                        lensSpring = shelfLens,
                                        photoWeightProvider = { 0f },
                                    )
                                }
                            }

                            if (UnifiedMiniDockMode.StatsPoster in mounted) {
                                MountedSegmentedTrack(
                                    mode = UnifiedMiniDockMode.StatsPoster,
                                    labels = POSTER_MINI_LABELS,
                                    selectedIndex = posterIdx,
                                    slotWidth = 54.dp,
                                    lensSpring = posterLens,
                                    photoWeightProvider = { evalPhotoWallWeight() },
                                )
                            }

                            if (UnifiedMiniDockMode.StatsAnnotations in mounted) {
                                MountedSegmentedTrack(
                                    mode = UnifiedMiniDockMode.StatsAnnotations,
                                    labels = ANNOT_MINI_LABELS,
                                    selectedIndex = annotIdx,
                                    slotWidth = 64.dp,
                                    lensSpring = annotLens,
                                    photoWeightProvider = { 0f },
                                )
                            }
                        }
                    }

                    // Unified Right Floating Next-Page Glass Orb (`( › )`) emerging on the last vertical snap page
                    // while shifting `[ Mini-Dock ] + 8dp + [ › ]` cleanly left so the entire row stays dead-centered!
                    // Stays continuously alive in place across Discovery popover open/close (zero open vanish / close lag).
                    if (mountNextOrbState.value) {
                        MiniDockNextPageOrbButton(
                            isLightApp = appPalette.isLight,
                            enabled = showNextOrbTarget && discoveryHasNext && !discoveryLoading && !discoveryPopoverHiddenState.value,
                            isLoading = discoveryLoading,
                            interactionSource = nextOrbInteraction,
                            revealProvider = ::evalNextOrbReveal,
                            pillWidthDpProvider = ::evalLiveWidthDp,
                            pressScaleProvider = { nextOrbPressScale },
                            canInvokeProvider = {
                                evalNextOrbReveal() > 0.45f &&
                                    evalDiscoveryPopoverVis() > 0.5f &&
                                    discoveryHasNext &&
                                    !discoveryLoading
                            },
                            onNextPage = onDiscoveryNextPage,
                        )
                    }
                }
            }

            // Layer B: 1:1 Main-Dock-Parity Lifted 7-Band Prism Chromatic Droplet + Live Active Labels Pass
            if (activeSegmentedMode != null && activeSegLabels.isNotEmpty()) {
                key(activeSegmentedMode) {
                    val segPillWidthDp = if (activeSegmentedMode == UnifiedMiniDockMode.Shelf) {
                        shelfPillWidthDp
                    } else {
                        activeSegSlotWidthDp * activeSegLabels.size + MINI_DOCK_PAD * 2
                    }
                    val segBoxLeftOffsetPx = with(density) {
                        ((MINI_DOCK_STAGE_WIDTH + MINI_DOCK_OVERFLOW_PAD * 2 - segPillWidthDp) * 0.5f).toPx()
                    }
                    MiniDockLiftedPrismDropletOverlay(
                        labels = activeSegLabels,
                        slotWidthDp = activeSegSlotWidthDp,
                        activeRowWidthDp = segPillWidthDp,
                        leftOriginPx = segBoxLeftOffsetPx,
                        lensSpring = activeSegLens,
                        physics = physics,
                        scratch = dropletScratch,
                        selectedLabelStyle = selectedLabelStyle,
                        selectedInkProvider = {
                            lerpColor(darkSelectedInk, lightSelectedInk, evalEffectiveLightFrac())
                        },
                        isLightApp = appPalette.isLight,
                        darkFracProvider = { evalEffectiveDarkFrac() },
                        recordKeyProvider = {
                            val lightBucket = (evalEffectiveLightFrac() * 20f).roundToInt().toLong()
                            (activeSegmentedMode.ordinal.toLong() shl 16) or
                                ((lightBucket and 0xFFL) shl 1) or
                                (if (appPalette.isLight) 1L else 0L)
                        },
                        shadowSpreadDp = 11.dp,
                    )
                }
            }

            // Layer C: Horizontal-only Scrub & Tap Gesture with 1:1 Main Dock VelocityTracker + DockSpring inertia
            if (activeSegmentedMode != null && activeSegLabels.isNotEmpty() && !isTabPagerTransitioningState.value) {
                val segTrackWidthDp = activeSegSlotWidthDp * activeSegLabels.size + MINI_DOCK_PAD * 2
                val fullActivePillWidthDp = if (activeSegmentedMode == UnifiedMiniDockMode.Shelf) {
                    shelfPillWidthDp
                } else {
                    segTrackWidthDp
                }
                val gestureShiftXDp = -(fullActivePillWidthDp - segTrackWidthDp) * 0.5f
                val segPillWidthPx = with(density) { segTrackWidthDp.toPx() }
                val lastIdx = activeSegLabels.lastIndex
                Box(
                    modifier = Modifier
                        .offset(x = gestureShiftXDp)
                        .width(segTrackWidthDp)
                        .height(MINI_DOCK_HEIGHT)
                        .miniDockSegmentedScrubGesture(
                            key = activeSegmentedMode,
                            slotWidthPx = activeSegSlotWidthPx,
                            trackWidthPx = segPillWidthPx,
                            lastIdx = lastIdx,
                            padPx = padPx,
                            barHeightPx = barHeightPx,
                            physics = physics,
                            view = view,
                            canStartProvider = { evalLiveRise() >= 0.5f },
                            selectedIndexProvider = { latestActiveSegIdx },
                            resolveSessionOnDown = {
                                val modeAtDown = latestActiveSegMode
                                val lens = when (modeAtDown) {
                                    UnifiedMiniDockMode.Shelf -> shelfLens
                                    UnifiedMiniDockMode.StatsPoster -> posterLens
                                    UnifiedMiniDockMode.StatsAnnotations -> annotLens
                                    else -> null
                                }
                                if (modeAtDown != null && lens != null) {
                                    activeTouchModeRef[0] = modeAtDown
                                    MiniDockScrubSession(lens) { idx ->
                                        when (modeAtDown) {
                                            UnifiedMiniDockMode.Shelf -> latestOnShelfSelect(idx)
                                            UnifiedMiniDockMode.StatsPoster -> {
                                                StatsGranularity.entries.getOrNull(idx)?.let { latestOnPosterSelect(it) }
                                            }
                                            UnifiedMiniDockMode.StatsAnnotations -> latestOnAnnotSelect(idx)
                                            UnifiedMiniDockMode.None, UnifiedMiniDockMode.Discovery -> Unit
                                        }
                                    }
                                } else {
                                    null
                                }
                            },
                            allowIndexOverdrag = true,
                            commitOnHover = true,
                            swellOnDown = false,
                            verticalYieldMultiplier = 1.0f,
                        ),
                )
            }
            }

            // Shelf bottom Mini-Dock Ink Pet: perched upright on the real Liquid Glass top bezel above `N 本`,
            // living in the same root chrome layer above MainListBottomScrollEdgeFadeHost.
            if (UnifiedMiniDockMode.Shelf in mountedModesState.value) {
                val isShelfPrimary = curSettledMode == UnifiedMiniDockMode.Shelf && !isTabPagerTransitioningState.value
                val petOffsetXDp = (shelfPillWidthDp * 0.5f - 44.dp).coerceAtLeast(48.dp)
                val lastShelfPetReactionKeyRef = remember { arrayOf<Any?>(shelfPetReactionKey) }
                if (shelfPetReactionKey != null) {
                    lastShelfPetReactionKeyRef[0] = shelfPetReactionKey
                }
                val stablePetReactionKey = lastShelfPetReactionKeyRef[0] ?: shelfIdx
                ShelfMiniDockInkPet(
                    isLight = appPalette.isLight,
                    isVisible = isShelfPrimary && evalLiveRise() > 0.35f,
                    touchEnabled = isShelfPrimary && evalLiveRise() >= 0.5f,
                    reactionKey = stablePetReactionKey,
                    selectedTabIndex = shelfIdx,
                    tabCount = SHELF_MINI_LABELS.size,
                    scrollYPxProvider = { 0f },
                    hanging = false,
                    relocationEpoch = shelfPetRelocationEpoch,
                    consumedRelocationEpochRef = consumedShelfRelocationEpochRef,
                    relocationMovingDown = shelfFlightToBottom,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = petOffsetXDp, y = 3.12.dp)
                        .graphicsLayer {
                            val (a, dxDp) = evalModeVisual(UnifiedMiniDockMode.Shelf)
                            alpha = a
                            translationX = dxDp.dp.toPx() + if (isShelfPrimary) physics.stretchSpring.value else 0f
                        },
                )
            }
        }
    }
}

@Composable
private fun MiniDockNextPageOrbButton(
    isLightApp: Boolean,
    enabled: Boolean,
    isLoading: Boolean,
    interactionSource: MutableInteractionSource,
    revealProvider: () -> Float,
    pillWidthDpProvider: () -> Float,
    pressScaleProvider: () -> Float,
    canInvokeProvider: () -> Boolean,
    onNextPage: () -> Unit,
) {
    val latestCanInvoke by rememberUpdatedState(canInvokeProvider)
    val latestOnNextPage by rememberUpdatedState(onNextPage)
    val orbIconTint = if (isLightApp) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset {
                val r = revealProvider()
                val orbLayout = computeMiniDockNextOrbLayout(
                    pillWidthDp = pillWidthDpProvider(),
                    orbReveal = r,
                )
                IntOffset(orbLayout.orbCenterOffsetXDp.dp.toPx().roundToInt(), 0)
            }
            .size(MINI_DOCK_NEXT_ORB_SIZE)
            .graphicsLayer {
                val r = revealProvider()
                val sc = (0.60f + 0.40f * smoothStep(((r - 0.18f) / 0.82f).coerceIn(0f, 1f))) * pressScaleProvider()
                scaleX = sc
                scaleY = sc
                alpha = smoothStep(((r - 0.28f) / 0.52f).coerceIn(0f, 1f))
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "下一页",
                onClick = {
                    if (latestCanInvoke()) {
                        latestOnNextPage()
                    }
                },
            ),
    ) {
        if (isLoading) {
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
