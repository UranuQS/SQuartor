package com.squartor.reader.ui.glass

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import com.squartor.reader.PrebakedOuterShadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
internal fun LiquidDockActionOrb(
    palette: AppPalette,
    hidden: Boolean,
    isSlideVisible: Boolean,
    orbVisibleState: State<Boolean>,
    batchMode: Boolean,
    batchDeleteArmed: Boolean = false,
    activeAction: DockContextualAction?,
    unmountWhenOffscreen: Boolean,
    orbRevealState: State<Float>,
    actionGapDpState: State<Dp>,
    slideProgressState: State<Float>,
    feedCompactShrinkState: State<Float>? = null,
    orbCenterOffsetXPxState: State<Float>? = null,
    orbDragX: Animatable<Float, AnimationVector1D>,
    orbDragY: Animatable<Float, AnimationVector1D>,
    vitroBackdrop: GlassBackdrop?,
    dockFusionGeo: DockBatchedGlassGeometry? = null,
    appIsLight: Boolean,
    blurLevel: Float,
    darkSurfaceFracState: State<Float>,
    photoOverlayFracState: State<Float>,
    adaptiveLuminanceState: State<Float>? = null,
    adaptiveLumWeightState: State<Float>? = null,
    isDockGlassSuspended: Boolean,
    isBackgroundGlassSuspended: Boolean,
    actionInteractionSource: MutableInteractionSource,
    actionPressed: Boolean,
    actionGlass: Glass,
    staticActionGlass: Glass,
    fallbackBorderColor: Color,
    computeFusionContactProgress: Density.() -> Float,
    cachedRimStroke: Stroke,
    lightOpticalRimBrush: Brush,
    darkBaseOpticalRimBrush: Brush,
    darkPhotoOpticalRimBrush: Brush,
    rimStrokeWidthPx: Float,
    orbRingAlphaAnim: Animatable<Float, AnimationVector1D>,
    orbRingProgressAnim: Animatable<Float, AnimationVector1D>,
    showImportCompletedCheck: Boolean,
    importSpinScale: Float,
    importSpinActive: Boolean,
    importSpinAngle: Animatable<Float, AnimationVector1D>,
    onCancelImport: (() -> Unit)? = null,
    lastReportedOrbBoundsState: MutableState<Rect?>,
    performConfirmHaptic: () -> Unit,
    onBatchExit: () -> Unit,
    onOrbPressDown: () -> Unit = {},
    onOrbPressUp: () -> Unit = {},
    statsDualWallModeState: State<Boolean>? = null,
    suppressAddOrbIconState: State<Boolean>? = null,
    statsAnnotationsFaceState: State<Boolean>? = null,
    statsWallFlipTickState: State<Int>? = null,
    onStatsToggleWallFace: (() -> Unit)? = null,
    homeSearchModeState: State<Boolean>? = null,
    homeSearchActiveFaceState: State<Boolean>? = null,
    homeSearchFlipTickState: State<Int>? = null,
    onHomeToggleSearchFace: (() -> Unit)? = null,
    shelfScrollToTopModeState: State<Boolean>? = null,
    onShelfScrollToTop: (() -> Unit)? = null,
    accentPaletteProvider: (() -> AppPalette)? = null,
    zeroLayoutMode: Boolean = false,
) {
    val latestImportSpinActive = rememberUpdatedState(importSpinActive)
    val latestOnCancelImport = rememberUpdatedState(onCancelImport)
    val currentBatchMode by rememberUpdatedState(batchMode)
    val currentBatchExit by rememberUpdatedState(onBatchExit)
    val latestOnOrbPressDown by rememberUpdatedState(onOrbPressDown)
    val latestOnOrbPressUp by rememberUpdatedState(onOrbPressUp)
    val latestStatsToggleWallFace = rememberUpdatedState(onStatsToggleWallFace)
    val isStatsDualWallActive by remember(statsDualWallModeState, batchMode) {
        derivedStateOf { !batchMode && statsDualWallModeState?.value == true }
    }
    val latestStatsDualWallActive = rememberUpdatedState(isStatsDualWallActive)
    val isStatsAnnotationsFace by remember(statsAnnotationsFaceState, isStatsDualWallActive) {
        derivedStateOf { isStatsDualWallActive && statsAnnotationsFaceState?.value == true }
    }
    val latestHomeToggleSearchFace = rememberUpdatedState(onHomeToggleSearchFace)
    val isHomeSearchModeActive by remember(homeSearchModeState, batchMode) {
        derivedStateOf { !batchMode && homeSearchModeState?.value == true }
    }
    val latestHomeSearchModeActive = rememberUpdatedState(isHomeSearchModeActive)
    val isHomeSearchFaceActive by remember(homeSearchActiveFaceState, isHomeSearchModeActive) {
        derivedStateOf { isHomeSearchModeActive && homeSearchActiveFaceState?.value == true }
    }
    val latestOnShelfScrollToTop = rememberUpdatedState(onShelfScrollToTop)
    val isShelfScrollToTopActive by remember(shelfScrollToTopModeState, batchMode) {
        derivedStateOf { !batchMode && shelfScrollToTopModeState?.value == true }
    }
    val latestShelfScrollToTopActive = rememberUpdatedState(isShelfScrollToTopActive)
    val statsFlipMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { statsDualWallModeState?.value == true }) 1f else 0f)
    }
    LaunchedEffect(statsDualWallModeState) {
        snapshotFlow { statsDualWallModeState?.value == true }
            .collectLatest { isDualWall ->
                val target = if (isDualWall) 1f else 0f
                if (abs(statsFlipMorphAnim.value - target) > 0.001f) {
                    statsFlipMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                    )
                }
            }
    }
    val statsAnnotationsFaceMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { statsAnnotationsFaceState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(statsAnnotationsFaceState, isStatsDualWallActive) {
        snapshotFlow { isStatsDualWallActive && statsAnnotationsFaceState?.value == true }
            .collectLatest { isAnnotations ->
                val target = if (isAnnotations) 1f else 0f
                if (abs(statsAnnotationsFaceMorphAnim.value - target) > 0.001f) {
                    statsAnnotationsFaceMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                    )
                }
            }
    }
    val statsFlipImpulseRotation = remember { Animatable(0f) }
    val statsFlipImpulseScale = remember { Animatable(1f) }
    LaunchedEffect(statsWallFlipTickState) {
        if (statsWallFlipTickState == null) return@LaunchedEffect
        var lastTick = Snapshot.withoutReadObservation { statsWallFlipTickState.value }
        snapshotFlow { statsWallFlipTickState.value }.collect { tick ->
            if (tick != lastTick) {
                lastTick = tick
                launch {
                    statsFlipImpulseRotation.snapTo(-24f)
                    statsFlipImpulseRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.52f, stiffness = 380f),
                    )
                }
                launch {
                    statsFlipImpulseScale.snapTo(0.84f)
                    statsFlipImpulseScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                        initialVelocity = 1.4f,
                    )
                }
            }
        }
    }
    val homeSearchMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { homeSearchModeState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(homeSearchModeState, batchMode) {
        snapshotFlow { !batchMode && homeSearchModeState?.value == true }
            .collectLatest { isHomeSearch ->
                val target = if (isHomeSearch) 1f else 0f
                if (abs(homeSearchMorphAnim.value - target) > 0.001f) {
                    homeSearchMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                    )
                }
            }
    }
    val homeSearchFaceBackMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { homeSearchActiveFaceState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(homeSearchActiveFaceState, isHomeSearchModeActive) {
        snapshotFlow { isHomeSearchModeActive && homeSearchActiveFaceState?.value == true }
            .collectLatest { isBackFace ->
                val target = if (isBackFace) 1f else 0f
                if (abs(homeSearchFaceBackMorphAnim.value - target) > 0.001f) {
                    homeSearchFaceBackMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                    )
                }
            }
    }
    val homeSearchFlipImpulseRotation = remember { Animatable(0f) }
    val homeSearchFlipImpulseScale = remember { Animatable(1f) }
    LaunchedEffect(homeSearchFlipTickState) {
        if (homeSearchFlipTickState == null) return@LaunchedEffect
        var lastTick = Snapshot.withoutReadObservation { homeSearchFlipTickState.value }
        snapshotFlow { homeSearchFlipTickState.value }.collect { tick ->
            if (tick != lastTick) {
                lastTick = tick
                launch {
                    homeSearchFlipImpulseRotation.snapTo(-24f)
                    homeSearchFlipImpulseRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.52f, stiffness = 380f),
                    )
                }
                launch {
                    homeSearchFlipImpulseScale.snapTo(0.82f)
                    homeSearchFlipImpulseScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                        initialVelocity = 1.5f,
                    )
                }
            }
        }
    }
    val batchCloseMorphAnim = remember {
        Animatable(if (batchMode) 1f else 0f)
    }
    val shelfScrollToTopMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { shelfScrollToTopModeState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(shelfScrollToTopModeState, batchMode) {
        snapshotFlow { !batchMode && shelfScrollToTopModeState?.value == true }
            .collectLatest { isScrollTop ->
                val target = if (isScrollTop) 1f else 0f
                if (abs(shelfScrollToTopMorphAnim.value - target) > 0.001f) {
                    shelfScrollToTopMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                    )
                }
            }
    }
    val showAddOrbIcon by remember(suppressAddOrbIconState) {
        derivedStateOf {
            suppressAddOrbIconState?.value != true &&
                statsFlipMorphAnim.value < 0.99f &&
                homeSearchMorphAnim.value < 0.99f &&
                shelfScrollToTopMorphAnim.value < 0.99f &&
                batchCloseMorphAnim.value < 0.99f
        }
    }
    val showBatchCloseOrbIcon by remember {
        derivedStateOf { batchCloseMorphAnim.value > 0.01f }
    }
    val showSwapOrbIcon by remember {
        derivedStateOf { statsFlipMorphAnim.value > 0.01f && batchCloseMorphAnim.value < 0.99f }
    }
    val showSearchOrbIcon by remember { derivedStateOf { homeSearchMorphAnim.value > 0.01f } }
    val showScrollToTopOrbIcon by remember {
        derivedStateOf { shelfScrollToTopMorphAnim.value > 0.01f && batchCloseMorphAnim.value < 0.99f }
    }
    val actionGlassVisibleState = remember {
        derivedStateOf { orbRevealState.value.coerceIn(0f, 1f) * ORB_SIZE_DP >= 18f }
    }
    val actionGlassAttachedState = remember(unmountWhenOffscreen, hidden) {
        derivedStateOf {
            if (unmountWhenOffscreen) {
                !hidden && actionGlassVisibleState.value
            } else {
                actionGlassVisibleState.value
            }
        }
    }
    val showOrbIconState = remember {
        derivedStateOf { orbRevealState.value.coerceIn(0f, 1f) * ORB_SIZE_DP >= 28f }
    }
    val orbCoroutineScope = rememberCoroutineScope()
    val latestActionOnClick by rememberUpdatedState(activeAction?.onClick)
    val latestOrbVisibilityProvider by rememberUpdatedState(activeAction?.orbVisibilityProvider)
    val latestHideOrbProvider by rememberUpdatedState(activeAction?.hideOrbProvider)
    val latestOrbLandingTickProvider by rememberUpdatedState(activeAction?.orbLandingTickProvider)
    val staticHideOrb = activeAction?.hideOrb == true
    val popoverHidingOrbState = remember(staticHideOrb) {
        derivedStateOf {
            staticHideOrb ||
                latestHideOrbProvider?.invoke() == true ||
                (latestOrbVisibilityProvider?.invoke() ?: 1f) < 0.99f
        }
    }
    val orbHiddenFlagState = remember(staticHideOrb) {
        derivedStateOf {
            staticHideOrb || latestHideOrbProvider?.invoke() == true
        }
    }
    // Effective orb presence = reveal fade * popover handoff visibility. While the `+` popover is
    // presenting or closing, keep the underlying orb detached while both the popover's anchorContent
    // and this orb's batchCloseMorphAnim run the identical 45° `+ -> ×` rotation spring in lockstep,
    // guaranteeing zero frozen `+` hold and zero 1-frame snap on handoff.
    val effectiveOrbPresenceState = remember(batchMode, staticHideOrb) {
        derivedStateOf {
            val clamped = orbRevealState.value.coerceIn(0f, 1f)
            val revealAlpha = ((clamped - 0.08f) / 0.35f).coerceIn(0f, 1f)
            val hiddenNow = orbHiddenFlagState.value
            val presence = (latestOrbVisibilityProvider?.invoke() ?: if (hiddenNow) 0f else 1f).coerceIn(0f, 1f)
            (revealAlpha * presence).coerceIn(0f, 1f)
        }
    }
    val orbGlassHiddenState = remember(effectiveOrbPresenceState) {
        derivedStateOf { effectiveOrbPresenceState.value <= 0.01f }
    }
    LaunchedEffect(batchMode) {
        val target = if (batchMode) 1f else 0f
        if (abs(batchCloseMorphAnim.value - target) > 0.001f) {
            batchCloseMorphAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
            )
        }
    }
    val orbSlotActiveState = remember(hidden, isSlideVisible, batchMode, activeAction, orbVisibleState) {
        derivedStateOf {
            !hidden && isSlideVisible && orbVisibleState.value &&
                (batchMode || activeAction != null)
        }
    }
    val actionEnabledState = remember(orbSlotActiveState) {
        derivedStateOf {
            orbSlotActiveState.value
        }
    }

    val useLiveVitroOrb = vitroBackdrop != null && dockFusionGeo == null
    val useFusedAgslOrb = vitroBackdrop != null && dockFusionGeo != null
    val actionGlassState = rememberSafeGlassEffectState(
        interactionSource = actionInteractionSource,
        active = useLiveVitroOrb && actionGlassAttachedState.value && !orbGlassHiddenState.value,
    )
    val orbLandScale = remember { Animatable(1f) }
    val orbLandOffsetY = remember { Animatable(0f) }
    val liquidWavePhaseState = remember { mutableFloatStateOf(0f) }
    val actionPressScaleAnim = remember { Animatable(1f) }
    var orbPressDownMs by remember { mutableLongStateOf(0L) }
    val orbPressScaleJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val actionPressScaleState = actionPressScaleAnim.asState()
    val prominentLiquidColor = remember(palette, appIsLight) {
        resolveAppleSolidAccentFill(palette, !appIsLight)
    }
    val latestProminentLiquidColor by rememberUpdatedState(prominentLiquidColor)
    val orbLandingMotionHost = activeAction?.orbLandingMotionHost
    if (orbLandingMotionHost != null) {
        SideEffect {
            orbLandingMotionHost.offsetYPxProvider = { orbLandOffsetY.value }
            orbLandingMotionHost.scaleProvider = { orbLandScale.value }
        }
        DisposableEffect(orbLandingMotionHost) {
            onDispose {
                orbLandingMotionHost.offsetYPxProvider = { 0f }
                orbLandingMotionHost.scaleProvider = { 1f }
            }
        }
    }
    if (dockFusionGeo != null) {
        SideEffect {
            dockFusionGeo.orbScaleProvider = {
                (orbLandScale.value * actionPressScaleState.value).coerceIn(0.6f, 1.35f)
            }
            dockFusionGeo.orbLandOffsetYPxProvider = { orbLandOffsetY.value }
            dockFusionGeo.orbVisibleProvider = {
                actionGlassAttachedState.value &&
                    actionGlassVisibleState.value &&
                    !orbGlassHiddenState.value &&
                    effectiveOrbPresenceState.value > 0.02f
            }
            dockFusionGeo.orbLiquidProgressProvider = { orbRingProgressAnim.value.coerceIn(0f, 1f) }
            dockFusionGeo.orbLiquidPhaseProvider = { liquidWavePhaseState.floatValue }
            dockFusionGeo.orbLiquidAlphaProvider = {
                if (!currentBatchMode &&
                    !orbGlassHiddenState.value &&
                    effectiveOrbPresenceState.value > 0.02f
                ) {
                    orbRingAlphaAnim.value.coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
            dockFusionGeo.orbLiquidColorProvider = { latestProminentLiquidColor }
        }
        DisposableEffect(dockFusionGeo) {
            onDispose {
                dockFusionGeo.clearOrb()
            }
        }
    }
    val isOrbDragging by remember {
        derivedStateOf { abs(orbDragX.value) >= 1.5f || abs(orbDragY.value) >= 1.5f }
    }
    val isOrbLandBouncing by remember {
        derivedStateOf { kotlin.math.abs(orbLandScale.value - 1f) > 0.002f || abs(orbLandOffsetY.value) > 0.25f }
    }
    val popoverOrbHidden by remember(batchMode, staticHideOrb) {
        derivedStateOf {
            !batchMode &&
                (latestOrbVisibilityProvider?.invoke() ?: if (orbHiddenFlagState.value) 0f else 1f) < 0.15f
        }
    }
    val popoverOrbLanded by remember(orbSlotActiveState) {
        derivedStateOf { orbSlotActiveState.value && !popoverOrbHidden }
    }
    var popoverOrbArmed by remember { mutableStateOf(false) }

    LaunchedEffect(popoverOrbLanded, orbSlotActiveState) {
        if (!orbSlotActiveState.value) {
            popoverOrbArmed = false
            orbLandScale.snapTo(1f)
            orbLandOffsetY.snapTo(0f)
        } else if (popoverOrbLanded) {
            if (popoverOrbArmed && orbLandScale.value != 1f) {
                orbLandScale.snapTo(1f)
            }
            popoverOrbArmed = false
        } else {
            popoverOrbArmed = true
        }
    }

    val landImpactDensity = LocalDensity.current
    val liquidWaveClockActive by remember(batchMode, importSpinActive, showImportCompletedCheck) {
        derivedStateOf {
            !batchMode &&
                !orbGlassHiddenState.value &&
                effectiveOrbPresenceState.value > 0.02f &&
                (importSpinActive || showImportCompletedCheck || orbRingAlphaAnim.value > 0.005f)
        }
    }
    LaunchedEffect(liquidWaveClockActive) {
        if (!liquidWaveClockActive) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) * 1e-9f).coerceIn(0f, 0.05f)
                    val next = liquidWavePhaseState.floatValue + dt * 2.5f
                    liquidWavePhaseState.floatValue = if (next >= (kotlin.math.PI * 200.0).toFloat()) {
                        next % (kotlin.math.PI * 2.0).toFloat()
                    } else {
                        next
                    }
                }
                lastNanos = frameNanos
            }
        }
    }
    val dryImportInk = remember(appIsLight) {
        if (!appIsLight) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)
    }
    val submergedImportInk = remember(prominentLiquidColor) {
        resolveAppleSolidAccentOnInk(prominentLiquidColor)
    }
    LaunchedEffect(Unit) {
        var lastTick = Snapshot.withoutReadObservation { latestOrbLandingTickProvider?.invoke() ?: 0 }
        snapshotFlow { latestOrbLandingTickProvider?.invoke() ?: 0 }
            .collect { tick ->
                if (tick != lastTick) {
                    lastTick = tick
                    val dipVelPxPerSec = with(landImpactDensity) { 105.dp.toPx() }
                    launch {
                        orbLandScale.stop()
                        // Velocity-matched C1 compression & settle from exact 1.0f (ZERO snapTo!):
                        // runs in 0.000px lockstep with the melting modal proxy circle, smoothly
                        // cushioning 1.0 -> ~0.945 -> 1.0 with zero pause and zero ghosting.
                        orbLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.58f, stiffness = 340f),
                            initialVelocity = -2.2f,
                        )
                    }
                    launch {
                        orbLandOffsetY.stop()
                        // Velocity-matched C1 downward cushion from exact 0dp (~+3.0dp -> 0dp).
                        orbLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.60f, stiffness = 310f),
                            initialVelocity = dipVelPxPerSec,
                        )
                    }
                }
            }
    }

    LaunchedEffect(actionEnabledState) {
        snapshotFlow { actionEnabledState.value }.collect { enabled ->
            if (!enabled) {
                orbDragX.snapTo(0f)
                orbDragY.snapTo(0f)
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!zeroLayoutMode) {
            Spacer(
                modifier = Modifier.layout { measurable, _ ->
                    val clamped = orbRevealState.value.coerceIn(0f, 1f)
                    val gapPx = (actionGapDpState.value.toPx() * clamped).roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(gapPx, 0))
                    layout(gapPx, 0) {
                        placeable.placeRelative(0, 0)
                    }
                },
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .layout { measurable, _ ->
                    val orbPx = if (zeroLayoutMode) {
                        val settledHidden = !orbVisibleState.value && orbRevealState.value <= 0.01f
                        if (settledHidden) 0 else ORB_SIZE_DP.dp.roundToPx().coerceAtLeast(1)
                    } else {
                        val clamped = orbRevealState.value.coerceIn(0f, 1f)
                        (ORB_SIZE_DP.dp.toPx() * clamped).roundToInt().coerceAtLeast(0)
                    }
                    val placeable = measurable.measure(Constraints.fixed(orbPx, orbPx))
                    layout(orbPx, orbPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .graphicsLayer {
                    val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
                    val revealShiftX = if (zeroLayoutMode) {
                        val clamped = orbRevealState.value.coerceIn(0f, 1f)
                        (ORB_SIZE_DP * 0.5f).dp.toPx() * (1f - clamped)
                    } else {
                        0f
                    }
                    // Pin outer right edge flush at `end = 16.dp` and align centerY with 44dp Mini-Dock,
                    // then shift symmetrically inward during centered 44dp batch multi-select mode!
                    val compactShiftX = ((ORB_SIZE_DP - MINI_DOCK_HEIGHT.value) * 0.5f).dp.toPx() * shrinkRaw
                    val compactShiftY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f).dp.toPx() * shrinkRaw
                    val batchShiftX = orbCenterOffsetXPxState?.value ?: 0f
                    translationX = revealShiftX + compactShiftX + batchShiftX
                    translationY = compactShiftY
                }
                .onGloballyPositioned { coords ->
                    if (!currentBatchMode && orbVisibleState.value && orbRevealState.value > 0.85f) {
                        val rawRect = coords.boundsInRoot()
                        val shrinkT = feedCompactShrinkState?.value?.coerceIn(0f, 1f) ?: 0f
                        val rect = if (shrinkT > 0.01f && rawRect.width > 4f) {
                            val inset = rawRect.width * (1f - MINI_DOCK_HEIGHT.value / ORB_SIZE_DP) * 0.5f * shrinkT
                            Rect(
                                left = rawRect.left + inset,
                                top = rawRect.top + inset,
                                right = rawRect.right - inset,
                                bottom = rawRect.bottom - inset,
                            )
                        } else {
                            rawRect
                        }
                        if (rect != lastReportedOrbBoundsState.value) {
                            lastReportedOrbBoundsState.value = rect
                            activeAction?.onAnchorBoundsChanged?.invoke(rect)
                        }
                    }
                }
                .offset {
                    IntOffset(orbDragX.value.roundToInt(), orbDragY.value.roundToInt())
                }
                .pointerInput(activeAction, actionInteractionSource) {
                    val maxPullPx = 14.dp.toPx()
                    val commitRadiusPx = 42.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!actionEnabledState.value) return@awaitEachGesture
                        val pointerId = down.id
                        val isHiddenClosingTap = !currentBatchMode && orbGlassHiddenState.value
                        val startScreenX = down.position.x + orbDragX.value
                        val startScreenY = down.position.y + orbDragY.value
                        val press = PressInteraction.Press(down.position)
                        if (!isHiddenClosingTap) {
                            orbPressDownMs = android.os.SystemClock.uptimeMillis()
                            latestOnOrbPressDown()
                            orbPressScaleJobRef[0]?.cancel()
                            orbPressScaleJobRef[0] = orbCoroutineScope.launch {
                                actionPressScaleAnim.animateTo(
                                    targetValue = 1.20f,
                                    animationSpec = spring(
                                        dampingRatio = 0.625f,
                                        stiffness = 575f,
                                        visibilityThreshold = 0.001f,
                                    ),
                                )
                            }
                            actionInteractionSource.tryEmit(press)
                        }
                        var totalDx = 0f
                        var totalDy = 0f
                        var handledRelease = false

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val active = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull()
                                if (active == null || !active.pressed) {
                                    active?.consume()
                                    val lifted = active != null
                                    handledRelease = true
                                    if (!isHiddenClosingTap) {
                                        latestOnOrbPressUp()
                                        val heldMs = (android.os.SystemClock.uptimeMillis() - orbPressDownMs).coerceAtLeast(0L)
                                        orbPressScaleJobRef[0]?.cancel()
                                        orbPressScaleJobRef[0] = orbCoroutineScope.launch {
                                            if (heldMs < 110L && (currentBatchMode || !popoverHidingOrbState.value)) {
                                                val holdJob = launch {
                                                    actionPressScaleAnim.animateTo(
                                                        targetValue = 1.20f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.625f,
                                                            stiffness = 575f,
                                                            visibilityThreshold = 0.001f,
                                                        ),
                                                    )
                                                }
                                                kotlinx.coroutines.delay((110L - heldMs).coerceIn(45L, 110L))
                                                holdJob.cancel()
                                            }
                                            actionPressScaleAnim.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.375f,
                                                    stiffness = 247f,
                                                    visibilityThreshold = 0.001f,
                                                ),
                                            )
                                        }
                                        actionInteractionSource.tryEmit(
                                            if (lifted) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                                        )
                                        orbCoroutineScope.launch {
                                            orbDragX.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                        }
                                        orbCoroutineScope.launch {
                                            orbDragY.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                        }
                                    }
                                    if (lifted && hypot(totalDx, totalDy) <= commitRadiusPx) {
                                        performConfirmHaptic()
                                        if (currentBatchMode) {
                                            currentBatchExit()
                                        } else if (latestImportSpinActive.value && latestOnCancelImport.value != null) {
                                            latestOnCancelImport.value?.invoke()
                                        } else if (latestStatsDualWallActive.value && latestStatsToggleWallFace.value != null) {
                                            latestStatsToggleWallFace.value?.invoke()
                                        } else if (latestHomeSearchModeActive.value && latestHomeToggleSearchFace.value != null) {
                                            latestHomeToggleSearchFace.value?.invoke()
                                        } else if (latestShelfScrollToTopActive.value && latestOnShelfScrollToTop.value != null) {
                                            latestOnShelfScrollToTop.value?.invoke()
                                        } else {
                                            latestActionOnClick?.invoke()
                                        }
                                    }
                                    break
                                }
                                active.consume()
                                val curScreenX = active.position.x + orbDragX.value
                                val curScreenY = active.position.y + orbDragY.value
                                totalDx = curScreenX - startScreenX
                                totalDy = curScreenY - startScreenY
                                if (!isHiddenClosingTap) {
                                    val pullX = maxPullPx * tanh(totalDx * 0.34f / maxPullPx.coerceAtLeast(1f))
                                    val pullY = maxPullPx * tanh(totalDy * 0.34f / maxPullPx.coerceAtLeast(1f))
                                    orbCoroutineScope.launch {
                                        orbDragX.snapTo(pullX)
                                        orbDragY.snapTo(pullY)
                                    }
                                }
                            }
                        } finally {
                            if (!handledRelease && !isHiddenClosingTap) {
                                latestOnOrbPressUp()
                                orbPressScaleJobRef[0]?.cancel()
                                orbPressScaleJobRef[0] = orbCoroutineScope.launch {
                                    actionPressScaleAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.375f,
                                            stiffness = 247f,
                                            visibilityThreshold = 0.001f,
                                        ),
                                    )
                                }
                                actionInteractionSource.tryEmit(PressInteraction.Cancel(press))
                                orbCoroutineScope.launch {
                                    orbDragX.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                }
                                orbCoroutineScope.launch {
                                    orbDragY.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                }
                            }
                        }
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    // Keep .glassEffect measured at constant (basePx, basePx) and apply press/land bounce via
                    // drawWithContent Canvas center scale (zero LayoutCoordinates offset, zero measureAndLayout
                    // storm, and zero Vitro glassEffectContainer FBO reallocations on every `+` / `⇄` tap!).
                    .layout { measurable, constraints ->
                        val basePx = minOf(constraints.maxWidth, constraints.maxHeight).coerceAtLeast(0)
                        val placeable = measurable.measure(Constraints.fixed(basePx, basePx))
                        layout(basePx, basePx) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .drawWithContent {
                        val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
                        val compactDrawScale = if (useFusedAgslOrb) {
                            1f - 0.06f * shrinkRaw
                        } else {
                            1f + (MINI_DOCK_HEIGHT.value / ORB_SIZE_DP - 1f) * shrinkRaw
                        }
                        val landScale = (orbLandScale.value * actionPressScaleState.value * compactDrawScale).coerceIn(0.55f, 1.35f)
                        if (abs(landScale - 1f) > 0.001f) {
                            scale(scaleX = landScale, scaleY = landScale, pivot = center) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .graphicsLayer {
                        // Keep alpha = 1f when live Vitro orb is hidden so GlassNode.draw() executes
                        // arrange() -> clear(pane) via Glass.Identity instead of skipping draw() and
                        // leaving a frozen orb/plus pixel ghost in the backdrop.
                        alpha = if (orbGlassHiddenState.value && vitroBackdrop != null) 1f else effectiveOrbPresenceState.value
                        translationY = orbLandOffsetY.value
                    }
                    .drawBehind {
                        val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                        val lightFrac = 1f - darkFrac
                        if (!useFusedAgslOrb &&
                            vitroBackdrop != null &&
                            isBackgroundGlassSuspended &&
                            actionGlassVisibleState.value &&
                            !orbGlassHiddenState.value &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.width > 1f &&
                            size.height > 1f
                        ) {
                            val radius = size.minDimension * 0.5f
                            drawCircle(
                                color = resolveAdaptiveDockFallbackBg(darkFrac),
                                radius = radius,
                            )
                            drawCircle(
                                color = fallbackBorderColor,
                                radius = radius,
                                style = Stroke(width = 0.5.dp.toPx()),
                            )
                        }
                        val shadowSlideVis = (1f - (slideProgressState.value / 0.25f)).coerceIn(0f, 1f)
                        if (!useLiveVitroOrb &&
                            !useFusedAgslOrb &&
                            lightFrac > 0.01f &&
                            !isDockGlassSuspended &&
                            shadowSlideVis > 0.02f &&
                            actionGlassVisibleState.value &&
                            !orbGlassHiddenState.value &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.width > 1f &&
                            size.height > 1f &&
                            drawContext.canvas.nativeCanvas.isHardwareAccelerated
                        ) {
                            val radius = size.minDimension * 0.5f
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val pressBoost = if (actionPressed) 1f else 0f
                            val lum = adaptiveLuminanceState?.value ?: -1f
                            val orbShadowAlpha = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPillShadowAlpha(
                                baseAlpha = 0.085f + 0.04f * pressBoost,
                                luminance = lum,
                            )
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = cx - radius,
                                top = cy - radius,
                                width = radius * 2f,
                                height = radius * 2f,
                                spreadPx = 12.dp.toPx() + 2.dp.toPx() * pressBoost,
                                tint = Color.Black,
                                alpha = orbShadowAlpha * shadowSlideVis * lightFrac,
                                cornerRadiusPx = radius,
                            )
                        }
                    }
                    .then(
                        if (useFusedAgslOrb) {
                            Modifier.onGloballyPositioned { coords ->
                                dockFusionGeo.updateOrbCoords(coords)
                            }
                        } else if (actionGlassAttachedState.value) {
                            if (vitroBackdrop != null) {
                                // Use staticActionGlass (isInteractive = false) so tapping `+` / `⇄` never
                                // triggers Vitro's internal pane-bbox expansion & full Dock FBO reallocation;
                                // tactile press bounce is rendered via zero-allocation drawWithContent scale above.
                                Modifier.glassEffect(
                                    backdrop = vitroBackdrop,
                                    glass = when {
                                        orbGlassHiddenState.value || isBackgroundGlassSuspended -> Glass.Identity
                                        else -> staticActionGlass
                                    },
                                    shape = CircleShape,
                                    state = if (isOrbLandBouncing || orbGlassHiddenState.value) null else actionGlassState,
                                    interactionSource = null,
                                )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .drawBehind {
                                        drawCircle(
                                            color = resolveAdaptiveDockFallbackBg(darkSurfaceFracState.value),
                                            radius = size.minDimension * 0.5f,
                                        )
                                    }
                                    .border(width = 0.5.dp, color = fallbackBorderColor, shape = CircleShape)
                            }
                        } else {
                            Modifier
                        },
                    )
                    .vitroFingerSpotlight(
                        shape = CircleShape,
                        accentColor = palette.primary,
                        isDarkSurface = !appIsLight,
                        enabled = !useFusedAgslOrb && !orbGlassHiddenState.value && actionEnabledState.value,
                        maxRadiusDp = 56.dp,
                        intensity = 1.15f,
                    ),
            ) {
                val showFallbackImportFill = !useFusedAgslOrb &&
                    !batchMode &&
                    !orbGlassHiddenState.value &&
                    effectiveOrbPresenceState.value > 0.02f &&
                    orbRingAlphaAnim.value > 0.005f
                if ((!useFusedAgslOrb && actionGlassAttachedState.value && !orbGlassHiddenState.value && vitroBackdrop != null) ||
                    showFallbackImportFill
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                        val photoFrac = photoOverlayFracState.value.coerceIn(0f, 1f)
                        val lum = adaptiveLuminanceState?.value ?: -1f
                        val fusionT = computeFusionContactProgress().coerceIn(0f, 1f)
                        if (!useFusedAgslOrb &&
                            actionGlassAttachedState.value &&
                            !orbGlassHiddenState.value &&
                            vitroBackdrop != null &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.minDimension > 2f
                        ) {
                            val lumWeight = adaptiveLumWeightState?.value?.coerceIn(0f, 1f)
                                ?: if (lum >= 0f) 1f else 0f
                            val photoVeilWeight = maxOf(lumWeight, photoFrac)
                            val needsAdaptiveVeil = !useLiveVitroOrb || photoVeilWeight > 0.004f
                            if (needsAdaptiveVeil) {
                                val raw = resolveAdaptiveDockVeilColor(
                                    appIsLight = appIsLight,
                                    blurLevel = blurLevel,
                                    darkFrac = darkFrac,
                                    luminance = if (lumWeight > 0.004f && lum >= 0f) lum else -1f,
                                )
                                val weight = if (!useLiveVitroOrb) 1f else photoVeilWeight
                                val veilColor = raw.copy(alpha = (raw.alpha * weight).coerceIn(0f, 0.92f))
                                if (veilColor.alpha > 0.005f) {
                                    drawCircle(
                                        color = veilColor,
                                        radius = size.minDimension * 0.5f,
                                    )
                                }
                            }
                            if (!useLiveVitroOrb) {
                                val inset = rimStrokeWidthPx * 0.5f
                                val diameter = (size.minDimension - rimStrokeWidthPx).coerceAtLeast(1f)
                                val openHalfDeg = 48f * fusionT
                                val startDeg = 180f + openHalfDeg
                                val sweepDeg = (360f - openHalfDeg * 2f).coerceAtLeast(0f)
                                if (sweepDeg > 1f) {
                                    val arcTopLeft = Offset(
                                        (size.width - size.minDimension) * 0.5f + inset,
                                        (size.height - size.minDimension) * 0.5f + inset,
                                    )
                                    val arcSize = Size(diameter, diameter)
                                    drawBlendedOpticalRim(
                                        darkFrac = darkFrac,
                                        photoFrac = photoFrac,
                                        lightBrush = lightOpticalRimBrush,
                                        darkBaseBrush = darkBaseOpticalRimBrush,
                                        darkPhotoBrush = darkPhotoOpticalRimBrush,
                                    ) { brush, rimAlpha ->
                                        drawArc(
                                            brush = brush,
                                            startAngle = startDeg,
                                            sweepAngle = sweepDeg,
                                            useCenter = false,
                                            topLeft = arcTopLeft,
                                            size = arcSize,
                                            alpha = rimAlpha,
                                            style = cachedRimStroke,
                                        )
                                    }
                                }
                            }
                        }
                        val fillAlpha = orbRingAlphaAnim.value.coerceIn(0f, 1f)
                        if (!useFusedAgslOrb &&
                            !batchMode &&
                            !orbGlassHiddenState.value &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            fillAlpha > 0.005f &&
                            size.minDimension > 8f
                        ) {
                            val p = orbRingProgressAnim.value.coerceIn(0f, 1f)
                            val radius = (size.minDimension * 0.5f - 1.5.dp.toPx()).coerceAtLeast(1f)
                            val orbPrimary = (accentPaletteProvider?.invoke() ?: palette).primary
                            drawCircle(
                                color = orbPrimary.copy(alpha = (0.22f * p * fillAlpha).coerceIn(0f, 0.35f)),
                                radius = radius,
                                center = Offset(size.width * 0.5f, size.height * 0.5f),
                            )
                        }
                    }
                }
                if (useFusedAgslOrb || showOrbIconState.value) {
                    val orbIconMode = when {
                        !batchMode && showImportCompletedCheck -> DockOrbIconMode.IMPORT_COMPLETE
                        !batchMode && importSpinActive -> DockOrbIconMode.IMPORT_CANCEL
                        else -> DockOrbIconMode.ACTION
                    }
                    AnimatedContent(
                        targetState = orbIconMode,
                        // Hide icon pixels when orbGlassHiddenState == true, AND smoothly scale + fade out
                        // across orbRevealState 0.92 -> 0.56 so icons vanish before the orb shrinks tight;
                        // do NOT clip AnimatedContent itself to a tight 23.dp CircleShape (that slices the
                        // corners of rectangular/wide icons like PhotoStack inside the 58.dp orb!).
                        modifier = Modifier
                            .graphicsLayer {
                                val revealT = ((orbRevealState.value.coerceIn(0f, 1f) - 0.56f) / 0.36f).coerceIn(0f, 1f)
                                alpha = if (orbGlassHiddenState.value) 0f else revealT
                                val baseScale = if (orbIconMode == DockOrbIconMode.ACTION) importSpinScale else 1f
                                val activeScale = baseScale * (0.48f + 0.52f * revealT)
                                scaleX = activeScale
                                scaleY = activeScale
                            },
                        transitionSpec = {
                            when (targetState) {
                                DockOrbIconMode.IMPORT_COMPLETE -> {
                                    (fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing)) + scaleIn(
                                        initialScale = 0.56f,
                                        animationSpec = spring(dampingRatio = 0.60f, stiffness = 440f),
                                    )) togetherWith (fadeOut(tween(durationMillis = 140)) + scaleOut(
                                        targetScale = 0.64f,
                                        animationSpec = tween(durationMillis = 140),
                                    ))
                                }
                                DockOrbIconMode.IMPORT_CANCEL -> {
                                    (fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) + scaleIn(
                                        initialScale = 0.72f,
                                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                                    )) togetherWith (fadeOut(tween(durationMillis = 140)) + scaleOut(
                                        targetScale = 0.72f,
                                        animationSpec = tween(durationMillis = 140),
                                    ))
                                }
                                else -> {
                                    (fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) + scaleIn(
                                        initialScale = 0.72f,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                                    )) togetherWith (fadeOut(tween(durationMillis = 160)) + scaleOut(
                                        targetScale = 0.72f,
                                        animationSpec = tween(durationMillis = 160),
                                    ))
                                }
                            }
                        },
                        label = "dockOrbIconMorph",
                    ) { mode ->
                        when (mode) {
                            DockOrbIconMode.BATCH_CLOSE -> {
                                val closeTint by animateColorAsState(
                                    targetValue = if (batchDeleteArmed) palette.primary else palette.text,
                                    animationSpec = tween(durationMillis = 200),
                                    label = "dockBatchCloseOrbTint",
                                )
                                Icon(
                                    imageVector = SquartorIcons.Close,
                                    contentDescription = if (batchDeleteArmed) "取消删除" else "退出批量选择",
                                    tint = closeTint,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DockOrbIconMode.IMPORT_CANCEL -> {
                                LiquidDockVectorTintIcon(
                                    imageVector = SquartorIcons.Close,
                                    contentDescription = "取消导入",
                                    tintProvider = {
                                        val submergeT = dockSmoothstep01(0.40f, 0.58f, orbRingProgressAnim.value) *
                                            orbRingAlphaAnim.value.coerceIn(0f, 1f)
                                        lerpColor(dryImportInk, submergedImportInk, submergeT)
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DockOrbIconMode.IMPORT_COMPLETE -> {
                                LiquidDockVectorTintIcon(
                                    imageVector = SquartorIcons.Check,
                                    contentDescription = "导入完成",
                                    tintProvider = {
                                        val submergeT = dockSmoothstep01(0.40f, 0.58f, orbRingProgressAnim.value) *
                                            orbRingAlphaAnim.value.coerceIn(0f, 1f)
                                        lerpColor(dryImportInk, submergedImportInk, submergeT)
                                    },
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DockOrbIconMode.ACTION -> {
                                val displayAction = activeAction
                                if (displayAction != null || batchMode || showBatchCloseOrbIcon) {
                                    val batchCloseTint by animateColorAsState(
                                        targetValue = if (batchDeleteArmed) palette.primary else palette.text,
                                        animationSpec = tween(durationMillis = 200),
                                        label = "dockBatchCloseOrbTint",
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(23.dp),
                                    ) {
                                        if (displayAction != null && showAddOrbIcon) {
                                            LiquidDockVectorTintIcon(
                                                imageVector = displayAction.icon,
                                                contentDescription = if (isStatsDualWallActive || isHomeSearchModeActive || isShelfScrollToTopActive || batchMode) null else displayAction.contentDescription,
                                                tintProvider = {
                                                    if (latestImportSpinActive.value) {
                                                        (accentPaletteProvider?.invoke() ?: palette).primary
                                                    } else {
                                                        val df = resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value)
                                                        if (appIsLight) {
                                                            lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                        } else {
                                                            lerpColor(Color(0xFF1A1C24), Color(0xFF9EA2B0), df)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(23.dp)
                                                    .graphicsLayer {
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        val mt = maxOf(statsFlipMorphAnim.value, homeSearchMorphAnim.value).coerceIn(0f, 1f)
                                                        val st = shelfScrollToTopMorphAnim.value.coerceIn(0f, 1f)
                                                        val addAlpha = if (suppressAddOrbIconState?.value == true) {
                                                            0f
                                                        } else {
                                                            ((1f - mt * 1.45f) *
                                                                (1f - st * 1.65f) *
                                                                (1f - dockSmoothstep01(0.35f, 0.65f, bt))).coerceIn(0f, 1f)
                                                        }
                                                        alpha = addAlpha
                                                        translationY = -5.dp.toPx() * st
                                                        rotationZ = importSpinAngle.value + mt * 180f + bt * 45f - st * 45f
                                                        val dip = 1f - 0.14f * kotlin.math.sin(bt * kotlin.math.PI).toFloat()
                                                        val s = (1f - 0.26f * mt).coerceAtLeast(0.70f) *
                                                            (1f - 0.24f * st).coerceAtLeast(0.72f) * dip
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                        if (showScrollToTopOrbIcon) {
                                            LiquidDockVectorTintIcon(
                                                imageVector = SquartorIcons.ArrowUpward,
                                                contentDescription = if (isShelfScrollToTopActive) "回到顶部" else null,
                                                tintProvider = {
                                                    val df = resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value)
                                                    val effPalette = accentPaletteProvider?.invoke() ?: palette
                                                    lerpColor(
                                                        resolveAppleCrispAccentInk(effPalette, false),
                                                        resolveAppleCrispAccentInk(effPalette, true),
                                                        df,
                                                    )
                                                },
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .then(
                                                        if (isShelfScrollToTopActive) {
                                                            Modifier.semantics {
                                                                role = Role.Button
                                                                onClick {
                                                                    if (actionEnabledState.value) {
                                                                        performConfirmHaptic()
                                                                        latestOnShelfScrollToTop.value?.invoke()
                                                                        true
                                                                    } else {
                                                                        false
                                                                    }
                                                                }
                                                            }
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .graphicsLayer {
                                                        val st = shelfScrollToTopMorphAnim.value.coerceIn(0f, 1f)
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        alpha = (((st - 0.22f) / 0.78f).coerceIn(0f, 1f)) *
                                                            (1f - dockSmoothstep01(0.35f, 0.65f, bt))
                                                        translationY = 7.dp.toPx() * (1f - st)
                                                        val s = 0.72f + 0.28f * st
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                        if (showBatchCloseOrbIcon) {
                                            val closeDesc = if (batchDeleteArmed) "取消删除" else "退出批量选择"
                                            LiquidDockVectorTintIcon(
                                                imageVector = SquartorIcons.Close,
                                                contentDescription = if (batchMode) closeDesc else null,
                                                tintProvider = {
                                                    if (batchDeleteArmed) {
                                                        batchCloseTint
                                                    } else {
                                                        val df = resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value)
                                                        if (appIsLight) {
                                                            lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                        } else {
                                                            lerpColor(Color(0xFF1A1C24), Color(0xFF9EA2B0), df)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(23.dp)
                                                    .then(
                                                        if (batchMode) {
                                                            Modifier.semantics {
                                                                role = Role.Button
                                                                onClick {
                                                                    if (actionEnabledState.value) {
                                                                        performConfirmHaptic()
                                                                        currentBatchExit()
                                                                        true
                                                                    } else {
                                                                        false
                                                                    }
                                                                }
                                                            }
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .graphicsLayer {
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        if (suppressAddOrbIconState?.value == true) {
                                                            val closeVis = ((bt - 0.46f) / 0.54f).coerceIn(0f, 1f)
                                                            alpha = closeVis
                                                            val s = 0.72f + 0.28f * closeVis
                                                            scaleX = s
                                                            scaleY = s
                                                            rotationZ = (1f - closeVis) * -32f
                                                        } else {
                                                            alpha = dockSmoothstep01(0.35f, 0.65f, bt)
                                                            rotationZ = (bt - 1f) * 45f
                                                            val dip = 1f - 0.14f * kotlin.math.sin(bt * kotlin.math.PI).toFloat()
                                                            scaleX = dip
                                                            scaleY = dip
                                                        }
                                                    },
                                            )
                                        }
                                        if (showSearchOrbIcon) {
                                            val searchDesc = if (isHomeSearchFaceActive) "返回在读" else "搜索漫画"
                                            val orbTintProvider: () -> Color = {
                                                val df = resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value)
                                                if (isHomeSearchFaceActive) {
                                                    lerpColor(
                                                        resolveAppleCrispAccentInk(palette, false),
                                                        resolveAppleCrispAccentInk(palette, true),
                                                        df,
                                                    )
                                                } else if (appIsLight) {
                                                    lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                } else {
                                                    lerpColor(Color(0xFF1A1C24), palette.text, df)
                                                }
                                            }
                                            val orbSemanticsModifier = if (isHomeSearchModeActive) {
                                                Modifier.semantics {
                                                    role = Role.Button
                                                    onClick {
                                                        if (actionEnabledState.value) {
                                                            performConfirmHaptic()
                                                            latestHomeToggleSearchFace.value?.invoke()
                                                            true
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            }
                                            // Front face icon: Explore / Discover compass
                                            LiquidDockVectorTintIcon(
                                                imageVector = SquartorIcons.Explore,
                                                contentDescription = if (isHomeSearchModeActive && !isHomeSearchFaceActive) searchDesc else null,
                                                tintProvider = orbTintProvider,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .then(if (!isHomeSearchFaceActive) orbSemanticsModifier else Modifier)
                                                    .graphicsLayer {
                                                        val t = homeSearchMorphAnim.value.coerceIn(0f, 1f)
                                                        val backT = homeSearchFaceBackMorphAnim.value.coerceIn(0f, 1f)
                                                        val frontVis = ((1f - backT * 1.45f)).coerceIn(0f, 1f)
                                                        alpha = (((t - 0.30f) / 0.70f).coerceIn(0f, 1f)) * frontVis
                                                        rotationZ = -90f * (1f - t) + 75f * backT + homeSearchFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * (1f - 0.24f * backT) * homeSearchFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                            // Back face icon: Home (返回在读首页)
                                            LiquidDockVectorTintIcon(
                                                imageVector = SquartorIcons.Home,
                                                contentDescription = if (isHomeSearchModeActive && isHomeSearchFaceActive) searchDesc else null,
                                                tintProvider = orbTintProvider,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .then(if (isHomeSearchFaceActive) orbSemanticsModifier else Modifier)
                                                    .graphicsLayer {
                                                        val t = homeSearchMorphAnim.value.coerceIn(0f, 1f)
                                                        val backT = homeSearchFaceBackMorphAnim.value.coerceIn(0f, 1f)
                                                        val backVis = ((backT - 0.22f) / 0.78f).coerceIn(0f, 1f)
                                                        alpha = (((t - 0.30f) / 0.70f).coerceIn(0f, 1f)) * backVis
                                                        rotationZ = -75f * (1f - backT) + homeSearchFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * (0.76f + 0.24f * backT) * homeSearchFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                        if (showSwapOrbIcon) {
                                            val flipDesc = if (isStatsAnnotationsFace) "切换至海报墙" else "切换至标注墙"
                                            val statsOrbTintProvider: () -> Color = {
                                                val df = resolveAdaptiveInkDarkFrac(darkSurfaceFracState.value)
                                                if (statsAnnotationsFaceState?.value == true) {
                                                    lerpColor(
                                                        resolveAppleCrispAccentInk(palette, false),
                                                        resolveAppleCrispAccentInk(palette, true),
                                                        df,
                                                    )
                                                } else if (appIsLight) {
                                                    lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                } else {
                                                    lerpColor(Color(0xFF1A1C24), palette.text, df)
                                                }
                                            }
                                            val statsOrbSemanticsModifier = if (isStatsDualWallActive) {
                                                Modifier.semantics {
                                                    role = Role.Button
                                                    onClick {
                                                        if (actionEnabledState.value) {
                                                            performConfirmHaptic()
                                                            latestStatsToggleWallFace.value?.invoke()
                                                            true
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            }
                                            // Front face icon (Poster Wall -> Annotations Wall): QuoteBubble
                                            LiquidDockVectorTintIcon(
                                                imageVector = SquartorIcons.QuoteBubble,
                                                contentDescription = if (isStatsDualWallActive && !isStatsAnnotationsFace) flipDesc else null,
                                                tintProvider = statsOrbTintProvider,
                                                modifier = Modifier
                                                    .size(21.dp)
                                                    .then(if (!isStatsAnnotationsFace) statsOrbSemanticsModifier else Modifier)
                                                    .graphicsLayer {
                                                        val t = statsFlipMorphAnim.value.coerceIn(0f, 1f)
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        val swapBatchOut = (1f - (bt / 0.38f)).coerceIn(0f, 1f)
                                                        val backT = statsAnnotationsFaceMorphAnim.value.coerceIn(0f, 1f)
                                                        val frontVis = (1f - backT * 1.45f).coerceIn(0f, 1f)
                                                        alpha = ((t - 0.30f) / 0.70f).coerceIn(0f, 1f) * swapBatchOut * frontVis
                                                        rotationZ = -90f * (1f - t) + 75f * backT + (1f - swapBatchOut) * 24f + statsFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * (1f - 0.24f * (1f - swapBatchOut)) * (1f - 0.24f * backT) * statsFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                            // Back face icon (Annotations Wall -> Poster Wall): PhotoStack
                                            LiquidDockVectorTintIcon(
                                                imageVector = SquartorIcons.PhotoStack,
                                                contentDescription = if (isStatsDualWallActive && isStatsAnnotationsFace) flipDesc else null,
                                                tintProvider = statsOrbTintProvider,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .then(if (isStatsAnnotationsFace) statsOrbSemanticsModifier else Modifier)
                                                    .graphicsLayer {
                                                        val t = statsFlipMorphAnim.value.coerceIn(0f, 1f)
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        val swapBatchOut = (1f - (bt / 0.38f)).coerceIn(0f, 1f)
                                                        val backT = statsAnnotationsFaceMorphAnim.value.coerceIn(0f, 1f)
                                                        val backVis = ((backT - 0.22f) / 0.78f).coerceIn(0f, 1f)
                                                        alpha = ((t - 0.30f) / 0.70f).coerceIn(0f, 1f) * swapBatchOut * backVis
                                                        rotationZ = -75f * (1f - backT) + (1f - swapBatchOut) * 24f + statsFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * (1f - 0.24f * (1f - swapBatchOut)) * (0.76f + 0.24f * backT) * statsFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                    }
                                } else {
                                    Icon(
                                        imageVector = SquartorIcons.Close,
                                        contentDescription = "退出批量选择",
                                        tint = palette.text,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun dockSmoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}
