package com.squartor.reader.ui.screens

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.CoverAssetCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Snapshot of the previous settled wall layout kept strictly to feed zero-flash 3D card-flip,
 * `按单本 ↔ 按系列` grouping morph, and `周 / 月 / 年 / 全部` tier-zoom morph transitions.
 */
internal class PosterWallStableLayerSnapshot(
    var layout: UncroppedPosterCanvasResult,
    var unitMap: Map<String, PosterWallBookUnit>,
    var thumbs: Map<String, ImageBitmap?>,
    var labels: Map<String, PremeasuredTileLabels>,
    var panX: Float = 0f,
    var panY: Float = 0f,
    var zoom: Float = 1f,
)

/**
 * `@Stable` 144Hz camera physics, boundary spring, focus-unfold, and transition coordinator
 * for [FullUncroppedPinchCanvas]. Holds direct float states (`panX`, `panY`, `userZoom`) so
 * continuous dragging and two-finger pinch zoom mutate zero Compose subtrees per frame.
 */
@Stable
internal class StatsPosterWallPhysicsState(
    initialLayout: UncroppedPosterCanvasResult,
    initialUnitMap: Map<String, PosterWallBookUnit>,
    initialThumbs: Map<String, ImageBitmap?>,
    initialLabels: Map<String, PremeasuredTileLabels>,
    initialContextKey: String,
    initialStructuralViewKey: String = "",
) {
    // Direct float states for zero-latency, zero-coroutine-spam 144Hz dragging & continuous pinch zoom!
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var userZoom by mutableFloatStateOf(1f)

    var activeFlingJob: Job? = null
    var pinchSettleJob: Job? = null
    var focusAnimJob: Job? = null
    var transitionAnimJob: Job? = null

    // Camera Focus state (in-place wall pan + zoom unfolding the tapped book to 100% uncropped original aspect!)
    var activeFocus by mutableStateOf<CameraFocusTile?>(null)
    var isReleasingFocus by mutableStateOf(false)
    val focusProgressAnim = Animatable(0f)
    var hudResetTick by mutableIntStateOf(0)

    // Continuous single-pass GPU transition state (3D Series Card-Flip OR `按单本 ↔ 按系列` Cross-Morph!)
    var frozenTransitionLayer by mutableStateOf<FrozenWallSnapshot?>(null)
    val transitionProgressAnim = Animatable(1f)
    var handledTransitionNonce by mutableIntStateOf(0)
    var transitionFreshStart by mutableStateOf(false)

    var cameraInitialized by mutableStateOf(false)
    var hasUserMovedCamera by mutableStateOf(false)
    var lastContextKey by mutableStateOf(initialContextKey)
    var lastStructuralViewKey by mutableStateOf(initialStructuralViewKey)

    val lastStableLayerRef = PosterWallStableLayerSnapshot(
        layout = initialLayout,
        unitMap = initialUnitMap,
        thumbs = initialThumbs,
        labels = initialLabels,
    )

    /**
     * Frame-0 synchronous fit-width camera latch (zero 1-frame uncalibrated jump on first open
     * AND when returning to Tab 2 after reading stats updated off-screen within the same view).
     */
    fun syncFrame0CameraIfNeeded(
        screenW: Float,
        screenH: Float,
        layoutContextKey: String,
        restingCamera: RestingWallCamera,
        structuralViewKey: String = lastStructuralViewKey,
        hasPendingTransition: Boolean = false,
    ) {
        if (screenW <= 1f || screenH <= 1f) return
        if (!cameraInitialized) {
            cameraInitialized = true
            lastContextKey = layoutContextKey
            lastStructuralViewKey = structuralViewKey
            panX = restingCamera.panX
            panY = restingCamera.panY
            userZoom = restingCamera.zoom
            lastStableLayerRef.panX = restingCamera.panX
            lastStableLayerRef.panY = restingCamera.panY
            lastStableLayerRef.zoom = restingCamera.zoom
            return
        }
        if (frozenTransitionLayer == null &&
            !hasPendingTransition &&
            activeFocus == null &&
            structuralViewKey == lastStructuralViewKey
        ) {
            val contextChanged = layoutContextKey != lastContextKey
            val cameraDrifted = abs(panX - restingCamera.panX) > 0.5f ||
                abs(panY - restingCamera.panY) > 0.5f ||
                abs(userZoom - restingCamera.zoom) > 0.001f
            if (contextChanged || (!hasUserMovedCamera && cameraDrifted)) {
                activeFlingJob?.cancel()
                pinchSettleJob?.cancel()
                if (contextChanged) {
                    hasUserMovedCamera = false
                    lastContextKey = layoutContextKey
                }
                panX = restingCamera.panX
                panY = restingCamera.panY
                userZoom = restingCamera.zoom
                lastStableLayerRef.panX = restingCamera.panX
                lastStableLayerRef.panY = restingCamera.panY
                lastStableLayerRef.zoom = restingCamera.zoom
            }
        }
    }

    /**
     * SYNCHRONOUS composition-time transition latch (runs BEFORE Canvas draws Frame N):
     * guarantees 0.000ms Frame-0 continuity so SeriesCardFlip, GroupingMorph & TierZoomMorph NEVER flash 1 frame.
     */
    fun latchTransitionIfNeeded(
        pendingTransitionRequest: WallTransitionRequest?,
        layoutContextKey: String,
        restingCamera: RestingWallCamera,
        incomingLayout: UncroppedPosterCanvasResult,
        incomingUnitMap: Map<String, PosterWallBookUnit>,
        incomingThumbs: Map<String, ImageBitmap?>,
        incomingLabels: Map<String, PremeasuredTileLabels>,
        structuralViewKey: String = lastStructuralViewKey,
    ) {
        if (pendingTransitionRequest != null && pendingTransitionRequest.nonce != handledTransitionNonce) {
            handledTransitionNonce = pendingTransitionRequest.nonce
            frozenTransitionLayer = FrozenWallSnapshot(
                layout = lastStableLayerRef.layout,
                unitById = lastStableLayerRef.unitMap,
                thumbsByUnitId = lastStableLayerRef.thumbs,
                labelsBySourceId = lastStableLayerRef.labels,
                panX = lastStableLayerRef.panX,
                panY = lastStableLayerRef.panY,
                zoom = lastStableLayerRef.zoom,
                kind = pendingTransitionRequest.kind,
                direction = pendingTransitionRequest.direction,
                originPx = pendingTransitionRequest.originPx,
            )
            transitionFreshStart = true
            activeFlingJob?.cancel()
            pinchSettleJob?.cancel()
            focusAnimJob?.cancel()
            activeFocus = null
            hasUserMovedCamera = false
            lastContextKey = layoutContextKey
            lastStructuralViewKey = structuralViewKey
            panX = restingCamera.panX
            panY = restingCamera.panY
            userZoom = restingCamera.zoom
            // Advance all snapshot fields atomically so interrupting a running transition (`周 -> 月 -> 周`)
            // always freezes the exact live incoming layout + matching camera (0 stale layout / hybrid cam!).
            lastStableLayerRef.layout = incomingLayout
            lastStableLayerRef.unitMap = incomingUnitMap
            lastStableLayerRef.thumbs = incomingThumbs
            lastStableLayerRef.labels = incomingLabels
            lastStableLayerRef.panX = restingCamera.panX
            lastStableLayerRef.panY = restingCamera.panY
            lastStableLayerRef.zoom = restingCamera.zoom
        }
    }

    /**
     * Smoothly cross-morphs from a frozen focus-session wall layout to the newly updated reading-time
     * ranking after the user dismisses the focused book preview (prevents mid-focus tile swap/desync).
     */
    fun triggerDeferredReflowMorph(
        fromLayout: UncroppedPosterCanvasResult,
        fromUnitMap: Map<String, PosterWallBookUnit>,
        fromThumbs: Map<String, ImageBitmap?>,
        fromLabels: Map<String, PremeasuredTileLabels>,
        newContextKey: String,
        restingCamera: RestingWallCamera,
    ) {
        if (frozenTransitionLayer != null) return
        frozenTransitionLayer = FrozenWallSnapshot(
            layout = fromLayout,
            unitById = fromUnitMap,
            thumbsByUnitId = fromThumbs,
            labelsBySourceId = fromLabels,
            panX = panX,
            panY = panY,
            zoom = userZoom,
            kind = WallTransitionKind.GroupingMorph,
            direction = 1f,
            originPx = Offset.Zero,
        )
        transitionFreshStart = true
        activeFlingJob?.cancel()
        pinchSettleJob?.cancel()
        hasUserMovedCamera = false
        lastContextKey = newContextKey
        panX = restingCamera.panX
        panY = restingCamera.panY
        userZoom = restingCamera.zoom
        lastStableLayerRef.panX = restingCamera.panX
        lastStableLayerRef.panY = restingCamera.panY
        lastStableLayerRef.zoom = restingCamera.zoom
        handledTransitionNonce = if (handledTransitionNonce <= 0) 100_000 else handledTransitionNonce + 1
    }

    suspend fun runTransitionAnimation(
        scope: CoroutineScope,
        onConsumeTransitionRequest: () -> Unit,
        onCameraFocusedChanged: (Boolean) -> Unit,
    ) {
        if (handledTransitionNonce == 0) return
        val frozen = frozenTransitionLayer ?: return
        onConsumeTransitionRequest()
        focusProgressAnim.snapTo(0f)
        onCameraFocusedChanged(false)
        transitionAnimJob?.cancel()
        transitionAnimJob = scope.launch {
            transitionProgressAnim.snapTo(0f)
            transitionFreshStart = false
            val durationMs = when (frozen.kind) {
                WallTransitionKind.SeriesCardFlip -> 560
                WallTransitionKind.TierZoomMorph -> 380
                WallTransitionKind.GroupingMorph -> 360
                WallTransitionKind.None -> 1
            }
            val easing = when (frozen.kind) {
                WallTransitionKind.SeriesCardFlip -> CubicBezierEasing(0.26f, 0.06f, 0.22f, 1.0f)
                WallTransitionKind.TierZoomMorph -> CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                else -> FastOutSlowInEasing
            }
            transitionProgressAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = easing),
            )
            frozenTransitionLayer = null
        }
    }

    fun updateStableSnapshotIfIdle(
        canvasLayout: UncroppedPosterCanvasResult,
        unitById: Map<String, PosterWallBookUnit>,
        thumbsByUnitId: Map<String, ImageBitmap?>,
        tileLabelsBySourceId: Map<String, PremeasuredTileLabels>,
    ) {
        if (frozenTransitionLayer == null) {
            lastStableLayerRef.layout = canvasLayout
            lastStableLayerRef.unitMap = unitById
            lastStableLayerRef.thumbs = thumbsByUnitId
            lastStableLayerRef.labels = tileLabelsBySourceId
        }
    }

    /**
     * Computes live camera transform `(panX, panY, zoom)` — either resting pan + userZoom OR smooth
     * in-place camera zoom on [activeFocus].
     */
    fun currentCameraTransform(): Triple<Float, Float, Float> {
        val f = activeFocus
        if (f != null) {
            val t = focusProgressAnim.value.coerceIn(0f, 1f)
            val curZoom = f.startUserZoom + (f.wallTargetZoom - f.startUserZoom) * t
            val curCx = f.startScreenCx + (f.targetScreenCx - f.startScreenCx) * t
            val curCy = f.startScreenCy + (f.targetScreenCy - f.startScreenCy) * t
            val tileCx = f.tile.x + f.tile.width * 0.5f
            val tileCy = f.tile.y + f.tile.height * 0.5f
            return Triple(curCx - tileCx * curZoom, curCy - tileCy * curZoom, curZoom)
        }
        return Triple(panX, panY, userZoom.coerceAtLeast(0.08f))
    }

    /**
     * Smoothly morphs & unfolds the tapped book RIGHT INSIDE ITS LIVING GRID CELL (0px gap, 0px overlap).
     */
    fun engageCameraFocus(
        unit: PosterWallBookUnit,
        tile: UncroppedPosterTile,
        rank: Int,
        isInsideSeriesDrillDown: Boolean,
        screenW: Float,
        screenH: Float,
        topSafePx: Float,
        bottomSafePx: Float,
        opticalCenterY: Float,
        scope: CoroutineScope,
        view: View,
        onCameraFocusedChanged: (Boolean) -> Unit,
    ) {
        activeFlingJob?.cancel()
        pinchSettleJob?.cancel()

        val startPX = panX
        val startPY = panY
        val startZ = userZoom.coerceAtLeast(0.08f)
        val startW = tile.width * startZ
        val startH = tile.height * startZ
        val startScCx = (tile.x + tile.width * 0.5f) * startZ + startPX
        val startScCy = (tile.y + tile.height * 0.5f) * startZ + startPY

        val trueAspect = if (unit.leadBook.format == BookFormat.txt) {
            0.706f
        } else {
            CoverAssetCache.resolveCoverAspect(
                unit.leadBook,
                CoverAssetCache.getThumb(unit.leadBook.id),
            ).coerceIn(0.42f, 1.6f)
        }
        val maxAvailW = screenW * 0.80f
        val maxAvailH = (screenH - topSafePx - bottomSafePx).coerceAtLeast(screenH * 0.48f)
        val targetUncroppedW = min(maxAvailW, maxAvailH * trueAspect)
        val targetUncroppedH = (targetUncroppedW / trueAspect).coerceAtLeast(32f)

        // Uniform optical in-place camera zoom matching the focused tile's exact magnification:
        // Never clamp UP above `min(scaleX, scaleY)` — guaranteeing `tile * wallTargetZ <= targetUncropped`
        // on BOTH axes so the focused card always covers 100% of its slot with ZERO black moat!
        val scaleX = targetUncroppedW / tile.width.coerceAtLeast(16f)
        val scaleY = targetUncroppedH / tile.height.coerceAtLeast(16f)
        val maxTargetZ = max(12.0f, startZ * 12.0f)
        val wallTargetZ = min(scaleX, scaleY).coerceIn(0.15f, maxTargetZ)

        val focus = CameraFocusTile(
            unit = unit,
            tile = tile,
            rankInView = rank,
            isInsideSeriesDrillDown = isInsideSeriesDrillDown,
            startPanX = startPX,
            startPanY = startPY,
            startUserZoom = startZ,
            wallTargetZoom = wallTargetZ,
            startScreenCx = startScCx,
            startScreenCy = startScCy,
            startScreenW = startW,
            startScreenH = startH,
            targetScreenCx = screenW * 0.5f,
            targetScreenCy = opticalCenterY,
            targetUncroppedW = targetUncroppedW,
            targetUncroppedH = targetUncroppedH,
        )
        activeFocus = focus
        isReleasingFocus = false
        hudResetTick++
        onCameraFocusedChanged(true)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        focusAnimJob?.cancel()
        focusAnimJob = scope.launch {
            focusProgressAnim.snapTo(0f)
            focusProgressAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 360f, visibilityThreshold = 0.00025f),
            )
        }
    }

    /**
     * Seamless mid-air reversal when the user rapidly re-taps the same book while its exit spring
     * is still returning to the wall (0 snap, 0 lockout, continuous velocity/position).
     */
    fun reEngageActiveFocus(
        scope: CoroutineScope,
        view: View,
        onCameraFocusedChanged: (Boolean) -> Unit,
    ) {
        if (activeFocus == null) return
        isReleasingFocus = false
        hudResetTick++
        onCameraFocusedChanged(true)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        focusAnimJob?.cancel()
        focusAnimJob = scope.launch {
            focusProgressAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 360f, visibilityThreshold = 0.00025f),
            )
        }
    }

    /**
     * Immediately settles an in-flight exit animation back to its resting camera so a rapid tap
     * on another book or an immediate pan/pinch gesture can take over with zero lockout.
     */
    fun settleReleasingFocusImmediately(scope: CoroutineScope) {
        val f = activeFocus ?: return
        focusAnimJob?.cancel()
        panX = f.startPanX
        panY = f.startPanY
        userZoom = f.startUserZoom
        isReleasingFocus = false
        activeFocus = null
        scope.launch { focusProgressAnim.snapTo(0f) }
    }

    fun releaseCameraFocus(
        scope: CoroutineScope,
        onCameraFocusedChanged: (Boolean) -> Unit,
    ) {
        val f = activeFocus ?: return
        if (isReleasingFocus) return
        isReleasingFocus = true
        onCameraFocusedChanged(false)
        focusAnimJob?.cancel()
        focusAnimJob = scope.launch {
            focusProgressAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 460f, visibilityThreshold = 0.0005f),
            )
            if (isReleasingFocus && activeFocus === f) {
                panX = f.startPanX
                panY = f.startPanY
                userZoom = f.startUserZoom
                isReleasingFocus = false
                activeFocus = null
            }
        }
    }

    fun focusCoreUnitById(
        targetId: String,
        canvasLayout: UncroppedPosterCanvasResult,
        unitById: Map<String, PosterWallBookUnit>,
        restingCamera: RestingWallCamera,
        isInsideSeriesDrillDown: Boolean,
        screenW: Float,
        screenH: Float,
        topSafePx: Float,
        bottomSafePx: Float,
        opticalCenterY: Float,
        scope: CoroutineScope,
        view: View,
        onCameraFocusedChanged: (Boolean) -> Unit,
    ) {
        val unit = unitById[targetId] ?: return
        val coreTile = canvasLayout.macroTiles.firstOrNull { it.sourceId == targetId }?.let { mt ->
            mt.copy(
                id = mt.sourceId,
                x = canvasLayout.macroOriginX + mt.x,
                y = canvasLayout.macroOriginY + mt.y,
                isEcho = false,
            )
        } ?: return
        panX = restingCamera.panX
        panY = restingCamera.panY
        userZoom = restingCamera.zoom
        lastStableLayerRef.panX = restingCamera.panX
        lastStableLayerRef.panY = restingCamera.panY
        lastStableLayerRef.zoom = restingCamera.zoom
        engageCameraFocus(
            unit = unit,
            tile = coreTile,
            rank = coreTile.rank,
            isInsideSeriesDrillDown = isInsideSeriesDrillDown,
            screenW = screenW,
            screenH = screenH,
            topSafePx = topSafePx,
            bottomSafePx = bottomSafePx,
            opticalCenterY = opticalCenterY,
            scope = scope,
            view = view,
            onCameraFocusedChanged = onCameraFocusedChanged,
        )
    }

    /**
     * Re-calibrates camera to exact 100% screen-width fit whenever view context changes (period switch,
     * granularity, series toggle/drill-down) or when resting layout refines while untouched by the user.
     */
    suspend fun recalibrateRestingCamera(
        scope: CoroutineScope,
        layoutContextKey: String,
        restingCamera: RestingWallCamera,
        onCameraFocusedChanged: (Boolean) -> Unit,
        structuralViewKey: String = lastStructuralViewKey,
    ) {
        if (!cameraInitialized || frozenTransitionLayer != null) return
        val contextChanged = layoutContextKey != lastContextKey || structuralViewKey != lastStructuralViewKey
        if (contextChanged) {
            lastContextKey = layoutContextKey
            lastStructuralViewKey = structuralViewKey
            hasUserMovedCamera = false
        }
        if (!contextChanged && (hasUserMovedCamera || activeFocus != null)) return
        activeFlingJob?.cancel()
        pinchSettleJob?.cancel()
        if (contextChanged) {
            focusAnimJob?.cancel()
            isReleasingFocus = false
            activeFocus = null
            focusProgressAnim.snapTo(0f)
            onCameraFocusedChanged(false)
        }
        val startX = panX
        val startY = panY
        val startZ = userZoom
        val targetX = restingCamera.panX
        val targetY = restingCamera.panY
        val targetZ = restingCamera.zoom
        if (!contextChanged) {
            panX = targetX
            panY = targetY
            userZoom = targetZ
            lastStableLayerRef.panX = targetX
            lastStableLayerRef.panY = targetY
            lastStableLayerRef.zoom = targetZ
        } else {
            if (abs(startX - targetX) > 0.5f) {
                scope.launch {
                    Animatable(startX).animateTo(targetX, spring(dampingRatio = 0.84f, stiffness = 360f)) {
                        panX = value
                        lastStableLayerRef.panX = value
                    }
                }
            } else {
                panX = targetX
                lastStableLayerRef.panX = targetX
            }
            if (abs(startY - targetY) > 0.5f) {
                scope.launch {
                    Animatable(startY).animateTo(targetY, spring(dampingRatio = 0.84f, stiffness = 360f)) {
                        panY = value
                        lastStableLayerRef.panY = value
                    }
                }
            } else {
                panY = targetY
                lastStableLayerRef.panY = targetY
            }
            if (abs(startZ - targetZ) > 0.005f) {
                scope.launch {
                    Animatable(startZ).animateTo(targetZ, spring(dampingRatio = 0.84f, stiffness = 360f)) {
                        userZoom = value
                        lastStableLayerRef.zoom = value
                    }
                }
            } else {
                userZoom = targetZ
                lastStableLayerRef.zoom = targetZ
            }
        }
    }

    fun shouldShowAllModeEdgeBlur(
        canvasLayout: UncroppedPosterCanvasResult,
        screenW: Float,
        screenH: Float,
    ): Boolean = !canvasLayout.isInfiniteMode && (
        activeFocus != null ||
            frozenTransitionLayer != null ||
            userZoom < 0.999f ||
            panX > 0.5f ||
            panY > 0.5f ||
            (canvasLayout.macroWidth * userZoom + panX) < screenW - 0.5f ||
            (canvasLayout.macroHeight * userZoom + panY) < screenH - 0.5f
        )
}

/**
 * Unified 144Hz zero-allocation pointer gesture stage (Tap + Infinite 2D Pan + Bounded Overscroll +
 * Pure Continuous Focal-Point-Locked 2-Finger Pinch Zoom + Inertia Fling + Focus Dismiss/Dispatch).
 */
internal fun Modifier.statsPosterWallGestures(
    physics: StatsPosterWallPhysicsState,
    screenW: Float,
    screenH: Float,
    topSafePx: Float,
    bottomSafePx: Float,
    opticalCenterY: Float,
    scope: CoroutineScope,
    view: View,
    latestLayoutState: State<UncroppedPosterCanvasResult>,
    latestRestingCameraState: State<RestingWallCamera>,
    latestUnitByIdState: State<Map<String, PosterWallBookUnit>>,
    latestGroupBySeriesState: State<Boolean>,
    latestInsideSeriesState: State<Boolean>,
    latestSeriesSubsState: State<Map<String, List<PosterWallBookUnit>>>,
    latestOnSeriesFlipState: State<(String?, Offset) -> Unit>,
    latestOnCameraFocusedChangedState: State<(Boolean) -> Unit>,
): Modifier = pointerInput(screenW, screenH) {
    val slop = viewConfiguration.touchSlop

    awaitEachGesture {
        val firstDown = awaitFirstDown(requireUnconsumed = true)
        if (physics.frozenTransitionLayer != null) return@awaitEachGesture
        physics.activeFlingJob?.cancel()
        physics.pinchSettleJob?.cancel()

        var isPanning = false
        var isPinching = false
        var didPinchThisGesture = false
        var gestureCancelled = false
        var prevCentroid = firstDown.position
        var prevPinchDist = 0f
        var cumulativePinch = 1f
        var rawPanX = physics.panX
        var rawPanY = physics.panY
        val downPos = firstDown.position
        val downTime = firstDown.uptimeMillis
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)

        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.any { it.isConsumed }) {
                gestureCancelled = true
                break
            }
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                if (event.changes.none { it.changedToUp() }) {
                    gestureCancelled = true
                }
                break
            }

            if (pressed.size >= 2) {
                val p0 = pressed[0].position
                val p1 = pressed[1].position
                val dist = hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(1f)
                val cx = (p0.x + p1.x) * 0.5f
                val cy = (p0.y + p1.y) * 0.5f
                val centroid = Offset(cx, cy)

                if (!isPinching) {
                    isPinching = true
                    didPinchThisGesture = true
                    isPanning = false
                    prevPinchDist = dist
                    prevCentroid = centroid
                    cumulativePinch = 1f
                } else {
                    val ratio = (dist / prevPinchDist).coerceIn(0.55f, 1.80f)
                    prevPinchDist = dist
                    cumulativePinch = (cumulativePinch * ratio).coerceIn(0.30f, 3.5f)

                    if (physics.activeFocus != null) {
                        if (physics.isReleasingFocus) {
                            physics.settleReleasingFocusImmediately(scope)
                        } else if (cumulativePinch <= 0.84f) {
                            physics.releaseCameraFocus(scope, latestOnCameraFocusedChangedState.value)
                            cumulativePinch = 1f
                        }
                    } else {
                        // Pure continuous focal-point-locked pinch zoom (never jumps 周/月/年/全部!)
                        physics.hasUserMovedCamera = true
                        val isInf = latestLayoutState.value.isInfiniteMode
                        val restZ = latestRestingCameraState.value.zoom.coerceAtLeast(0.12f)
                        val minStableZ = if (isInf) min(0.42f, restZ * 0.45f) else 1.0f
                        val minElasticZ = if (isInf) min(0.34f, minStableZ * 0.80f) else 0.86f
                        val maxStableZ = max(2.60f, restZ * 2.60f)
                        val maxElasticZ = max(3.05f, maxStableZ * 1.18f)
                        val oldZ = physics.userZoom.coerceAtLeast(0.08f)
                        val newZ = (oldZ * ratio).coerceIn(minElasticZ, maxElasticZ)
                        val scaleFactor = newZ / oldZ
                        val nextPX = cx + (physics.panX - prevCentroid.x) * scaleFactor
                        val nextPY = cy + (physics.panY - prevCentroid.y) * scaleFactor
                        physics.userZoom = newZ
                        physics.panX = nextPX
                        physics.panY = nextPY
                        rawPanX = nextPX
                        rawPanY = nextPY
                        physics.lastStableLayerRef.panX = nextPX
                        physics.lastStableLayerRef.panY = nextPY
                        physics.lastStableLayerRef.zoom = newZ
                    }
                    prevCentroid = centroid
                }
                pressed.forEach { it.consume() }
            } else {
                if (isPinching) {
                    isPinching = false
                    prevCentroid = pressed[0].position
                    rawPanX = physics.panX
                    rawPanY = physics.panY
                    continue
                }
                val change = pressed[0]
                val pos = change.position
                val totalDist = hypot(pos.x - downPos.x, pos.y - downPos.y)
                if (!isPanning && totalDist > slop) {
                    if (physics.activeFocus != null) {
                        if (physics.isReleasingFocus) {
                            physics.settleReleasingFocusImmediately(scope)
                            isPanning = true
                            prevCentroid = pos
                            rawPanX = physics.panX
                            rawPanY = physics.panY
                        } else {
                            physics.releaseCameraFocus(scope, latestOnCameraFocusedChangedState.value)
                            isPanning = true
                            change.consume()
                            break
                        }
                    } else {
                        isPanning = true
                        prevCentroid = pos
                        rawPanX = physics.panX
                        rawPanY = physics.panY
                    }
                }
                if (isPanning) {
                    physics.hasUserMovedCamera = true
                    val dx = pos.x - prevCentroid.x
                    val dy = pos.y - prevCentroid.y
                    prevCentroid = pos
                    velocityTracker.addPosition(change.uptimeMillis, pos)

                    val layoutNow = latestLayoutState.value
                    val zNow = physics.userZoom.coerceAtLeast(0.08f)
                    rawPanX += dx
                    rawPanY += dy
                    if (layoutNow.isInfiniteMode) {
                        physics.panX = rawPanX
                        physics.panY = rawPanY
                        physics.lastStableLayerRef.panX = rawPanX
                        physics.lastStableLayerRef.panY = rawPanY
                    } else if (zNow > 1.01f) {
                        val minX = screenW * (1f - zNow)
                        val minY = screenH * (1f - zNow)
                        val clampedX = if (rawPanX < minX) {
                            minX + (rawPanX - minX) * 0.25f
                        } else if (rawPanX > 0f) {
                            rawPanX * 0.25f
                        } else {
                            rawPanX
                        }
                        val clampedY = if (rawPanY < minY) {
                            minY + (rawPanY - minY) * 0.25f
                        } else if (rawPanY > 0f) {
                            rawPanY * 0.25f
                        } else {
                            rawPanY
                        }
                        physics.panX = clampedX
                        physics.panY = clampedY
                        physics.lastStableLayerRef.panX = clampedX
                        physics.lastStableLayerRef.panY = clampedY
                    } else {
                        physics.panX = rawPanX * 0.20f
                        physics.panY = rawPanY * 0.20f
                    }
                    change.consume()
                }
            }
        }

        // Gesture ended: spring zoom & bounded pan smoothly back inside comfortable range if overshot
        if (physics.activeFocus == null) {
            val layoutNow = latestLayoutState.value
            val restZ = latestRestingCameraState.value.zoom.coerceAtLeast(0.12f)
            val minStableZ = if (layoutNow.isInfiniteMode) min(0.42f, restZ * 0.45f) else 1.0f
            val maxStableZ = max(2.60f, restZ * 2.60f)
            val curZ = physics.userZoom
            val clampedZ = curZ.coerceIn(minStableZ, maxStableZ)
            if (abs(curZ - clampedZ) > 0.002f) {
                val startZ = curZ
                val startPX = physics.panX
                val startPY = physics.panY
                val targetPX = if (!layoutNow.isInfiniteMode && clampedZ <= 1.005f) {
                    0f
                } else {
                    val ratioZ = clampedZ / startZ.coerceAtLeast(0.08f)
                    val anchoredX = screenW * 0.5f + (startPX - screenW * 0.5f) * ratioZ
                    if (layoutNow.isInfiniteMode) anchoredX else anchoredX.coerceIn(screenW * (1f - clampedZ), 0f)
                }
                val targetPY = if (!layoutNow.isInfiniteMode && clampedZ <= 1.005f) {
                    0f
                } else {
                    val ratioZ = clampedZ / startZ.coerceAtLeast(0.08f)
                    val anchoredY = screenH * 0.5f + (startPY - screenH * 0.5f) * ratioZ
                    if (layoutNow.isInfiniteMode) anchoredY else anchoredY.coerceIn(screenH * (1f - clampedZ), 0f)
                }
                physics.pinchSettleJob?.cancel()
                physics.pinchSettleJob = scope.launch {
                    launch {
                        Animatable(startZ).animateTo(clampedZ, spring(dampingRatio = 0.80f, stiffness = 380f)) {
                            physics.userZoom = value
                            physics.lastStableLayerRef.zoom = value
                        }
                    }
                    launch {
                        Animatable(startPX).animateTo(targetPX, spring(dampingRatio = 0.80f, stiffness = 380f)) {
                            physics.panX = value
                            physics.lastStableLayerRef.panX = value
                        }
                    }
                    launch {
                        Animatable(startPY).animateTo(targetPY, spring(dampingRatio = 0.80f, stiffness = 380f)) {
                            physics.panY = value
                            physics.lastStableLayerRef.panY = value
                        }
                    }
                }
            } else if (isPanning && !didPinchThisGesture) {
                val vel = velocityTracker.calculateVelocity()
                val decay = exponentialDecay<Float>(frictionMultiplier = 2.0f)
                physics.activeFlingJob = scope.launch {
                    if (layoutNow.isInfiniteMode) {
                        launch {
                            if (abs(vel.x) > 80f) {
                                Animatable(physics.panX).animateDecay(vel.x, decay) {
                                    physics.panX = value
                                    physics.lastStableLayerRef.panX = value
                                }
                            }
                        }
                        launch {
                            if (abs(vel.y) > 80f) {
                                Animatable(physics.panY).animateDecay(vel.y, decay) {
                                    physics.panY = value
                                    physics.lastStableLayerRef.panY = value
                                }
                            }
                        }
                    } else {
                        val zNow = physics.userZoom.coerceAtLeast(1f)
                        val minX = screenW * (1f - zNow)
                        val minY = screenH * (1f - zNow)
                        val targetX = physics.panX.coerceIn(minX, 0f)
                        val targetY = physics.panY.coerceIn(minY, 0f)
                        launch {
                            if (physics.panX < minX || physics.panX > 0f) {
                                Animatable(physics.panX).animateTo(
                                    targetX,
                                    spring(dampingRatio = 0.82f, stiffness = 380f),
                                ) {
                                    physics.panX = value
                                    physics.lastStableLayerRef.panX = value
                                }
                            } else if (abs(vel.x) > 80f && zNow > 1.01f) {
                                Animatable(physics.panX).apply { updateBounds(minX, 0f) }.animateDecay(vel.x, decay) {
                                    physics.panX = value
                                    physics.lastStableLayerRef.panX = value
                                }
                            }
                        }
                        launch {
                            if (physics.panY < minY || physics.panY > 0f) {
                                Animatable(physics.panY).animateTo(
                                    targetY,
                                    spring(dampingRatio = 0.82f, stiffness = 380f),
                                ) {
                                    physics.panY = value
                                    physics.lastStableLayerRef.panY = value
                                }
                            } else if (abs(vel.y) > 80f && zNow > 1.01f) {
                                Animatable(physics.panY).apply { updateBounds(minY, 0f) }.animateDecay(vel.y, decay) {
                                    physics.panY = value
                                    physics.lastStableLayerRef.panY = value
                                }
                            }
                        }
                    }
                }
            } else if (!layoutNow.isInfiniteMode) {
                val zNow = physics.userZoom.coerceAtLeast(1f)
                val minX = screenW * (1f - zNow)
                val minY = screenH * (1f - zNow)
                val targetX = physics.panX.coerceIn(minX, 0f)
                val targetY = physics.panY.coerceIn(minY, 0f)
                if (abs(physics.panX - targetX) > 0.5f || abs(physics.panY - targetY) > 0.5f) {
                    physics.pinchSettleJob = scope.launch {
                        launch {
                            Animatable(physics.panX).animateTo(
                                targetX,
                                spring(dampingRatio = 0.82f, stiffness = 380f),
                            ) {
                                physics.panX = value
                                physics.lastStableLayerRef.panX = value
                            }
                        }
                        launch {
                            Animatable(physics.panY).animateTo(
                                targetY,
                                spring(dampingRatio = 0.82f, stiffness = 380f),
                            ) {
                                physics.panY = value
                                physics.lastStableLayerRef.panY = value
                            }
                        }
                    }
                }
            }
        }

        if (!gestureCancelled && !isPanning && !didPinchThisGesture && (SystemClock.uptimeMillis() - downTime) < 420L) {
            val focusedNow = physics.activeFocus
            if (focusedNow != null && !physics.isReleasingFocus) {
                // Any unconsumed tap (outside the cover OR directly on the cover artwork away from
                // the `继续阅读` / `×` buttons) immediately toggles focus off — enables rapid enter/exit!
                physics.releaseCameraFocus(scope, latestOnCameraFocusedChangedState.value)
            } else {
                // Resting OR mid-exit (`isReleasingFocus == true`): immediately respond to the new tap!
                if (focusedNow != null && physics.isReleasingFocus) {
                    val liveRect = computeFocusedLiveRect(focusedNow, physics.focusProgressAnim.value)
                    if (downPos.x in liveRect.left..liveRect.right && downPos.y in liveRect.top..liveRect.bottom) {
                        // Rapid re-tap on the same closing book -> buttery mid-air reversal back to focus!
                        physics.reEngageActiveFocus(scope, view, latestOnCameraFocusedChangedState.value)
                        return@awaitEachGesture
                    }
                    // Tapped a different book mid-exit -> settle camera back to resting & open new book immediately!
                    physics.settleReleasingFocusImmediately(scope)
                }
                val (curPanX, curPanY, curZoom) = physics.currentCameraTransform()
                val hitTile = hitTestPosterWallTileAt(
                    screenPos = downPos,
                    screenW = screenW,
                    screenH = screenH,
                    layout = latestLayoutState.value,
                    camPanX = curPanX,
                    camPanY = curPanY,
                    camZoom = curZoom,
                )
                if (hitTile != null) {
                    val unit = latestUnitByIdState.value[hitTile.sourceId]
                    if (unit != null) {
                        val seriesSubs = if (latestGroupBySeriesState.value && !latestInsideSeriesState.value) {
                            latestSeriesSubsState.value[unit.id]
                        } else {
                            null
                        }
                        if (seriesSubs != null && seriesSubs.size > 1) {
                            latestOnSeriesFlipState.value(unit.id, downPos)
                        } else {
                            physics.engageCameraFocus(
                                unit = unit,
                                tile = hitTile,
                                rank = hitTile.rank,
                                isInsideSeriesDrillDown = latestInsideSeriesState.value,
                                screenW = screenW,
                                screenH = screenH,
                                topSafePx = topSafePx,
                                bottomSafePx = bottomSafePx,
                                opticalCenterY = opticalCenterY,
                                scope = scope,
                                view = view,
                                onCameraFocusedChanged = latestOnCameraFocusedChangedState.value,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated 3-Zone Independent iOS 26 Adaptive Luminance Sampler (Top Bar / Mini-Dock / Main Dock):
 * throttled every 110ms during active pan/zoom AND always evaluates the trailing settled rest frame.
 */
@Composable
internal fun StatsPosterWallZoneLuminanceEffect(
    physics: StatsPosterWallPhysicsState,
    canvasLayout: UncroppedPosterCanvasResult,
    unitById: Map<String, PosterWallBookUnit>,
    coverTick: Int,
    density: Density,
    screenW: Float,
    screenH: Float,
    topInset: Dp,
    mainDockBottomDp: Dp,
    miniDockBottomDp: Dp,
    latestOnLuminanceState: State<(topLum: Float, miniDockLum: Float, mainDockLum: Float) -> Unit>,
) {
    val topZoneTopPx = with(density) { (topInset + 10.dp).toPx() }
    val topZoneBottomPx = with(density) { (topInset + 54.dp).toPx() }
    val chromeInsetXPx = with(density) { 20.dp.toPx() }
    val miniDockWidthPx = with(density) { 224.dp.toPx() }
    val miniDockBottomPx = (screenH - with(density) { miniDockBottomDp.toPx() }).coerceIn(0f, screenH)
    val miniDockTopPx = (miniDockBottomPx - with(density) { 44.dp.toPx() }).coerceAtLeast(0f)
    val miniDockLeftPx = ((screenW - miniDockWidthPx) * 0.5f).coerceAtLeast(0f)
    val miniDockRightPx = (miniDockLeftPx + miniDockWidthPx).coerceAtMost(screenW)
    val mainDockBottomPx = (screenH - with(density) { mainDockBottomDp.toPx() }).coerceIn(0f, screenH)
    val mainDockTopPx = (mainDockBottomPx - with(density) { 62.dp.toPx() }).coerceAtLeast(0f)

    LaunchedEffect(canvasLayout, unitById, coverTick, screenW, screenH, topZoneTopPx, miniDockTopPx, mainDockTopPx) {
        val lookup: (String, Float, Float, Float, Float) -> Float = { id, u0, v0, u1, v1 ->
            val u = unitById[id]
            if (u == null) {
                0.06f
            } else {
                CoverAssetCache.getCoverZoneLuminance(
                    book = u.leadBook,
                    u0 = u0,
                    v0 = v0,
                    u1 = u1,
                    v1 = v1,
                    fallbackColor = u.spineColor,
                )
            }
        }
        fun evaluateZones(px: Float, py: Float, uz: Float) {
            val safeZ = uz.coerceAtLeast(0.08f)
            if (physics.frozenTransitionLayer == null && physics.activeFocus == null) {
                physics.lastStableLayerRef.panX = px
                physics.lastStableLayerRef.panY = py
                physics.lastStableLayerRef.zoom = safeZ
            }
            val curVisible = UncroppedPosterCanvasLayout.visibleTilesAt(
                result = canvasLayout,
                panX = px / safeZ,
                panY = py / safeZ,
                viewportWidth = screenW / safeZ,
                viewportHeight = screenH / safeZ,
                marginPx = 0f,
            )
            val topLum = UncroppedPosterCanvasLayout.computeViewportZoneLuminance(
                tiles = curVisible,
                panX = px,
                panY = py,
                zoneLeft = chromeInsetXPx,
                zoneTop = topZoneTopPx,
                zoneRight = (screenW - chromeInsetXPx).coerceAtLeast(chromeInsetXPx + 1f),
                zoneBottom = topZoneBottomPx,
                canvasBaseLuminance = 0.06f,
                tileLuminanceLookup = lookup,
                zoom = safeZ,
            )
            val miniDockLum = UncroppedPosterCanvasLayout.computeViewportZoneLuminance(
                tiles = curVisible,
                panX = px,
                panY = py,
                zoneLeft = miniDockLeftPx,
                zoneTop = miniDockTopPx,
                zoneRight = miniDockRightPx.coerceAtLeast(miniDockLeftPx + 1f),
                zoneBottom = miniDockBottomPx.coerceAtLeast(miniDockTopPx + 1f),
                canvasBaseLuminance = 0.06f,
                tileLuminanceLookup = lookup,
                zoom = safeZ,
            )
            val mainDockLum = UncroppedPosterCanvasLayout.computeViewportZoneLuminance(
                tiles = curVisible,
                panX = px,
                panY = py,
                zoneLeft = chromeInsetXPx,
                zoneTop = mainDockTopPx,
                zoneRight = (screenW - chromeInsetXPx).coerceAtLeast(chromeInsetXPx + 1f),
                zoneBottom = mainDockBottomPx.coerceAtLeast(mainDockTopPx + 1f),
                canvasBaseLuminance = 0.06f,
                tileLuminanceLookup = lookup,
                zoom = safeZ,
            )
            latestOnLuminanceState.value(topLum, miniDockLum, mainDockLum)
        }
        // Evaluate target wall immediately on layout/data change (e.g. SeriesCardFlip / TierZoomMorph)
        // so StatsScreen's smooth luminance interpolator glides in sync with the 3D flip instead of snapping!
        var lastEvalMs = 0L
        snapshotFlow {
            Triple(physics.panX, physics.panY, physics.userZoom)
        }.collectLatest { (px, py, uz) ->
            val now = SystemClock.uptimeMillis()
            val elapsed = now - lastEvalMs
            if (lastEvalMs != 0L && elapsed < 110L) {
                delay(110L - elapsed)
            }
            lastEvalMs = SystemClock.uptimeMillis()
            evaluateZones(px, py, uz)
        }
    }
}
