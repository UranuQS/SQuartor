package com.squartor.reader.ui.components

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

/**
 * Standard iOS 26 UINavigationController underlying-page horizontal parallax factor (`-33%`).
 */
internal const val IOS_PUSH_PARALLAX_RATIO = 0.33f

/**
 * Provides the live `[0f..1f]` foreground push/predictive-back presence of the enclosing
 * [PredictiveBackSubpageHost] so hoisted `z=66f` bottom Mini-Docks track `translationX`
 * in 0-frame, 0.00px lockstep during enter, exit, and Android 16 predictive swipe-back
 * with zero per-frame recomposition.
 */
internal val LocalSubpagePresenceProvider = staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * Width (`dp`) on both left and right bezels reserved strictly for Android's native system
 * edge-back gesture so in-app swipe-back never hides or conflicts with the system edge chevron.
 */
internal const val SYSTEM_EDGE_RESERVE_DP = 36f

/**
 * Maps Android 16's normalized `BackEventCompat.progress` (`0f..1f`) into a responsive physical
 * visual progress (`0f..1f`): strictly monotonic, `f(0) = 0`, `f(1) = 1`, zero overshoot.
 */
internal fun computePredictiveBackVisualProgress(rawSystemProgress: Float): Float {
    val p = rawSystemProgress.coerceIn(0f, 1f)
    val eased = 1f - (1f - p) * (1f - p)
    return (p * 0.84f + eased * 0.16f).coerceIn(0f, 1f)
}

/**
 * Critically-damped natural frequency (`rad/s`) for smoothing cross-process SystemUI Binder
 * `BackEventCompat.progress` packets across every 144Hz VSync frame (zero overshoot, >98%
 * attenuation of 60Hz/80Hz Binder quantization bursts and finger micro-tremor).
 */
internal const val PREDICTIVE_BACK_SMOOTH_OMEGA = 38f

internal data class CriticallyDampedSpringState(
    val position: Float,
    val velocity: Float,
)

/**
 * Exact analytical critically-damped spring step (`x'' + 2ωx' + ω²x = 0`) that remains
 * unconditionally stable at any refresh rate (60Hz / 90Hz / 120Hz / 144Hz) with zero overshoot.
 */
internal fun stepCriticallyDampedSpring(
    position: Float,
    velocity: Float,
    target: Float,
    dtSeconds: Float,
    omega: Float = PREDICTIVE_BACK_SMOOTH_OMEGA,
): CriticallyDampedSpringState {
    val dt = dtSeconds.coerceIn(0f, 0.035f)
    if (dt <= 0f || omega <= 0f) return CriticallyDampedSpringState(position, velocity)
    val x0 = position - target
    val e = exp(-omega * dt)
    val vPlusWx = velocity + omega * x0
    val newPos = target + (x0 + vPlusWx * dt) * e
    val newVel = (velocity - vPlusWx * omega * dt) * e
    return CriticallyDampedSpringState(position = newPos, velocity = newVel)
}

/**
 * Lock-free VSync tracker bridging noisy cross-process `PredictiveBackHandler` Binder callbacks
 * to a silky 144Hz critically-damped spring output with real release velocity carry-through.
 */
internal class PredictiveBackSpringTracker(
    initialPosition: Float,
    private val omega: Float = PREDICTIVE_BACK_SMOOTH_OMEGA,
) {
    @Volatile
    var target: Float = initialPosition
    var position: Float = initialPosition
        private set
    var velocity: Float = 0f
        private set

    fun step(dtSeconds: Float): Float {
        val next = stepCriticallyDampedSpring(
            position = position,
            velocity = velocity,
            target = target,
            dtSeconds = dtSeconds,
            omega = omega,
        )
        position = next.position
        velocity = next.velocity
        return position
    }

    fun isSettled(): Boolean = abs(position - target) < 0.00015f && abs(velocity) < 0.0015f
}

internal fun launchPredictiveBackSmoother(
    scope: CoroutineScope,
    tracker: PredictiveBackSpringTracker,
    minValue: Float = 0f,
    maxValue: Float = 1f,
    onStep: suspend (Float) -> Unit,
): Job = scope.launch {
    var lastNanos = 0L
    var lastPublished = Float.NaN
    while (true) {
        val nextValue = withFrameNanos { frameNanos ->
            val dtSec = if (lastNanos == 0L) {
                1f / 144f
            } else {
                ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.032f)
            }
            lastNanos = frameNanos
            if (tracker.isSettled()) {
                tracker.target.coerceIn(minValue, maxValue)
            } else {
                tracker.step(dtSec).coerceIn(minValue, maxValue)
            }
        }
        if (lastPublished.isNaN() || abs(nextValue - lastPublished) > 0.00008f) {
            lastPublished = nextValue
            onStep(nextValue)
        }
    }
}

/**
 * Computes the horizontal GPU translation (`px`) for the underlying page behind a pushed subpage
 * whose onscreen presence is [foregroundPresence] (`0f` = offscreen right, `1f` = fully pushed).
 */
internal fun computeUnderlyingParallaxTranslationX(
    widthPx: Float,
    foregroundPresence: Float,
): Float {
    if (widthPx <= 0f) return 0f
    val p = foregroundPresence.coerceIn(0f, 1f)
    if (p <= 0.001f) return 0f
    return -widthPx * IOS_PUSH_PARALLAX_RATIO * p
}

/**
 * Computes the subtle darkening depth scrim alpha painted over the underlying page as the pushed
 * subpage slides in or recedes during predictive back.
 */
internal fun computeUnderlyingParallaxScrimAlpha(
    foregroundPresence: Float,
    isLight: Boolean,
): Float {
    val p = foregroundPresence.coerceIn(0f, 1f)
    if (p <= 0.002f) return 0f
    val peak = if (isLight) 0.12f else 0.28f
    return (peak * p).coerceIn(0f, peak)
}

/**
 * Computes the foreground subpage horizontal translation (`px`) from [foregroundPresence]
 * (`1f` = seated at `0px`, `0f` = fully offscreen right at `+widthPx`).
 */
internal fun computeForegroundPushTranslationX(
    widthPx: Float,
    foregroundPresence: Float,
): Float {
    if (widthPx <= 0f) return 0f
    val p = foregroundPresence.coerceIn(0f, 1f)
    if (p >= 0.9995f) return 0f
    return widthPx * (1f - p)
}

/**
 * Telegram `ActionBarLayout`-inspired lock-in test for in-app mid-page horizontal right-swipe back:
 * - Strictly respects both left and right OS edge bands (`36dp` each) so native system edge-back
 *   always remains intact and never loses its system indicator.
 * - Inside the page (`36dp .. width - 36dp`), requires firm horizontal dominance
 *   (`dx >= 22dp` & `dx > 2.5 * |dy|`) so vertical scrolling never accidentally triggers swipe-back.
 */
internal fun shouldLockInSwipeBack(
    downX: Float,
    dx: Float,
    absDy: Float,
    widthPx: Float,
    density: Float,
): Boolean {
    if (widthPx <= 0f || density <= 0f || dx <= 0f) return false
    val edgeGuardPx = SYSTEM_EDGE_RESERVE_DP * density
    if (downX < edgeGuardPx || downX > widthPx - edgeGuardPx) return false
    return dx >= 22f * density && dx > absDy * 2.5f
}

/**
 * Telegram/iOS commit-vs-cancel decision on finger release:
 * - Active leftward fling (`velocityX <= -420dp/s`) always cancels even past 1/3 width.
 * - Brisk rightward fling (`velocityX >= 950dp/s` after `>= 6%` drag) commits immediately.
 * - Otherwise commits once dragged past `32%` of container width.
 */
internal fun computeSwipeBackCommitDecision(
    dragProgress: Float,
    velocityXPxPerSec: Float,
    density: Float,
): Boolean {
    val p = dragProgress.coerceIn(0f, 1f)
    val safeDensity = density.coerceAtLeast(0.5f)
    val cancelVelPx = -420f * safeDensity
    if (velocityXPxPerSec <= cancelVelPx) return false
    val commitFlingVelPx = 950f * safeDensity
    if (velocityXPxPerSec >= commitFlingVelPx && p >= 0.06f) return true
    return p >= 0.32f
}

/**
 * Reusable Telegram/iOS-grade 144Hz in-app mid-page interactive right-swipe back modifier.
 *
 * IMPORTANT: Always attach this modifier to a STATIONARY parent container (never after a
 * `translationX` `graphicsLayer`), so pointer coordinates stay in stable root space!
 *
 * - Never registers `systemGestureExclusion` and ignores touches starting inside the left/right
 *   `36dp` system edge bands, leaving native Android system edge-back 100% untouched.
 * - Pre-lock-in observes on [PointerEventPass.Main] AFTER child controls so child horizontal
 *   scrollers (`LazyRow`, `HorizontalPager`), `Slider`s, and vertical `LazyColumn`s always win
 *   when they consume a gesture.
 * - Once locked in, switches to [PointerEventPass.Initial] to consume all subsequent moves &
 *   pointer-up events at 144Hz (zero accidental child clicks on release) and computes release
 *   velocity via [VelocityTracker].
 */
internal fun Modifier.interactiveSwipeBack(
    enabled: Boolean,
    canStartPredicate: () -> Boolean = { true },
    onDragStart: () -> Unit,
    onDragProgress: (Float) -> Unit,
    onDragEnd: (commit: Boolean, velocityXPxPerSec: Float, widthPx: Float) -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val density = LocalDensity.current.density
    val latestEnabled by rememberUpdatedState(enabled)
    val latestCanStart by rememberUpdatedState(canStartPredicate)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragProgress by rememberUpdatedState(onDragProgress)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    this.pointerInput(density) {
            awaitEachGesture {
                // Observe ACTION_DOWN on Main pass (NOT Initial!) with requireUnconsumed = false:
                // clickable cards/rows legitimately consume Press on Main pass, which does NOT mean
                // they claim horizontal drags. Observing Press on Main guarantees the subsequent
                // while-loop only inspects real Move/Release events (never re-reading consumed Press!).
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Main,
                )
                if (!latestEnabled || !latestCanStart()) return@awaitEachGesture
                val widthPx = size.width.toFloat()
                if (widthPx <= 1f) return@awaitEachGesture
                val downPos = down.position
                val pointerId = down.id
                val edgeGuardPx = SYSTEM_EDGE_RESERVE_DP * density
                if (downPos.x < edgeGuardPx || downPos.x > widthPx - edgeGuardPx) return@awaitEachGesture

                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(down.uptimeMillis, downPos)

                var locked = false
                var ended = false
                var anchorX = downPos.x
                var lastProgress = 0f

                try {
                    // Phase 1: Observe subsequent Move events on Main pass AFTER child controls:
                    // - clickable/Button does NOT consume Move -> change.isConsumed == false.
                    // - vertical LazyColumn does NOT consume horizontal Move -> change.isConsumed == false.
                    // - horizontal Slider / LazyRow / HorizontalPager DOES consume horizontal Move -> yield!
                    // - vertical LazyColumn past vertical touchSlop DOES consume Move -> yield!
                    while (!locked) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: return@awaitEachGesture
                        if (!change.pressed) return@awaitEachGesture
                        if (event.type == PointerEventType.Press) continue
                        if (change.isConsumed) return@awaitEachGesture
                        val dx = change.position.x - downPos.x
                        val absDy = abs(change.position.y - downPos.y)
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (dx < -10f * density || (absDy > 22f * density && absDy > dx)) {
                            return@awaitEachGesture
                        }
                        if (!latestEnabled || !latestCanStart()) return@awaitEachGesture
                        if (shouldLockInSwipeBack(downPos.x, dx, absDy, widthPx, density)) {
                            locked = true
                            val lockThresholdPx = 22f * density
                            anchorX = (downPos.x + lockThresholdPx).coerceAtMost(change.position.x)
                            change.consume()
                            latestOnDragStart()
                            val initialP = ((change.position.x - anchorX).coerceAtLeast(0f) / widthPx).coerceIn(0f, 1f)
                            lastProgress = initialP
                            latestOnDragProgress(initialP)
                        }
                    }

                    // Phase 2: Locked-in 144Hz tracking on Initial pass — consumes moves & up so
                    // child clickable rows/buttons never fire stale clicks on swipe release.
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null) {
                            ended = true
                            latestOnDragEnd(false, 0f, widthPx)
                            break
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        if (!change.pressed) {
                            val velX = velocityTracker.calculateVelocity().x
                            val commit = computeSwipeBackCommitDecision(
                                dragProgress = lastProgress,
                                velocityXPxPerSec = velX,
                                density = density,
                            )
                            ended = true
                            latestOnDragEnd(commit, velX, widthPx)
                            break
                        }
                        val dragDx = (change.position.x - anchorX).coerceAtLeast(0f)
                        val p = (dragDx / widthPx).coerceIn(0f, 1f)
                        lastProgress = p
                        latestOnDragProgress(p)
                    }
                } finally {
                    if (locked && !ended) {
                        latestOnDragEnd(false, 0f, widthPx)
                    }
                }
            }
        }
}

/**
 * Full-screen iOS 26 horizontal push subpage host with dual-engine interactive back:
 * 1. Native Android 14+ `PredictiveBackHandler` (driven via SystemUI Binder `onBackProgressed`
 *    on Android 15+ alongside `MainActivity.syncPredictiveBackWindowFrame`), rendering iOS
 *    horizontal push + `-33%` underlying parallax on both left and right system screen edges.
 * 2. In-app 144Hz mid-page right-swipe back reserving both `36dp` system edge zones untouched.
 */
@Composable
internal fun PredictiveBackSubpageHost(
    visible: Boolean,
    backEnabled: Boolean = visible,
    isLight: Boolean,
    onDismiss: () -> Unit,
    onPresenceChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enterStiffness: Float = 380f,
    enterDampingRatio: Float = 0.88f,
    exitStiffness: Float = 420f,
    absorbBackDuringExit: Boolean = true,
    keepBackGuardWhileVisible: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestVisibleState = rememberUpdatedState(visible)
    val latestVisible by latestVisibleState
    val latestBackEnabledState = rememberUpdatedState(backEnabled)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnPresenceChanged by rememberUpdatedState(onPresenceChanged)

    val presenceAnim = remember { Animatable(if (visible) 1f else 0f) }
    var mounted by remember { mutableStateOf(visible) }
    var transitionJob by remember { mutableStateOf<Job?>(null) }
    var predictiveGestureActive by remember { mutableStateOf(false) }
    var committedExitVelocity by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(presenceAnim) {
        snapshotFlow { presenceAnim.value.coerceIn(0f, 1f) }.collect { p ->
            latestOnPresenceChanged(p)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            transitionJob?.cancel()
            latestOnPresenceChanged(0f)
        }
    }

    var openSettled by remember { mutableStateOf(visible && presenceAnim.value >= 0.985f) }
    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            committedExitVelocity = 0f
            if (!predictiveGestureActive && presenceAnim.value < 0.999f) {
                openSettled = presenceAnim.value >= 0.985f
                transitionJob?.cancel()
                transitionJob = scope.launch {
                    presenceAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = enterDampingRatio,
                            stiffness = enterStiffness,
                            visibilityThreshold = 0.001f,
                        ),
                    )
                    if (latestVisible) {
                        openSettled = true
                    }
                }
            } else {
                openSettled = true
            }
        } else if (mounted) {
            openSettled = false
            val exitVel = committedExitVelocity
            committedExitVelocity = 0f
            predictiveGestureActive = false
            transitionJob?.cancel()
            transitionJob = scope.launch {
                if (presenceAnim.value > 0.001f) {
                    presenceAnim.animateTo(
                        targetValue = 0f,
                        initialVelocity = exitVel,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = exitStiffness,
                            visibilityThreshold = 0.001f,
                        ),
                    )
                } else {
                    presenceAnim.snapTo(0f)
                }
                if (!latestVisible) {
                    mounted = false
                    latestOnPresenceChanged(0f)
                }
            }
        } else {
            openSettled = false
            committedExitVelocity = 0f
            predictiveGestureActive = false
            latestOnPresenceChanged(0f)
        }
    }

    // Synchronous SideEffect-backed safety net registered BEFORE PredictiveBackHandler (lower LIFO
    // priority in OnBackPressedDispatcher). Whenever PredictiveBackHandler is enabled, it wins and
    // drives full Android 15+ live predictive-back push + parallax. Meanwhile this guard keeps
    // WindowManager's OnBackInvokedCallback continuously registered across:
    // 1. Frame-0 open (before PredictiveBackHandler's async LaunchedEffect enables),
    // 2. Child modal / L3 dismiss handoffs (while parent backEnabled flips false -> true),
    // 3. Visible exit spring flight (absorbBackDuringExit = true, presence > 4%) to prevent
    //    rapid double-swipes from leaking to Back-to-Home and exiting the app.
    val isVisiblyExiting by remember {
        derivedStateOf {
            !latestVisibleState.value && mounted && presenceAnim.value > 0.04f
        }
    }
    BackHandler(
        enabled = (visible && keepBackGuardWhileVisible) ||
            (absorbBackDuringExit && isVisiblyExiting),
    ) {
        if (latestVisibleState.value && latestBackEnabledState.value) {
            latestOnDismiss()
        }
    }

    PredictiveBackHandler(enabled = visible && backEnabled) { progress: Flow<BackEventCompat> ->
        var receivedEvent = false
        var allowInteractiveDrag: Boolean? = null
        var hasDragged = false
        var tracker: PredictiveBackSpringTracker? = null
        var smoothJob: Job? = null
        try {
            progress.collect { backEvent ->
                if (allowInteractiveDrag == null) {
                    // Ignore predictive-back drag while the enter animation is still in flight so
                    // half-opened subpages never snap to 99% before reversing.
                    allowInteractiveDrag = presenceAnim.value >= 0.985f
                }
                if (allowInteractiveDrag != true) return@collect
                if (!receivedEvent) {
                    receivedEvent = true
                    predictiveGestureActive = true
                    transitionJob?.cancel()
                    transitionJob = null
                    val t = PredictiveBackSpringTracker(presenceAnim.value)
                    tracker = t
                    smoothJob = launchPredictiveBackSmoother(scope = scope, tracker = t) { smoothed ->
                        presenceAnim.snapTo(smoothed)
                    }
                }
                if (backEvent.progress > 0.001f) {
                    hasDragged = true
                }
                val visualBack = computePredictiveBackVisualProgress(backEvent.progress)
                tracker?.target = (1f - visualBack).coerceIn(0f, 1f)
            }
            smoothJob?.cancel()
            smoothJob = null
            committedExitVelocity = if (hasDragged) {
                (tracker?.velocity ?: -2.2f).coerceIn(-6.5f, -1.6f)
            } else {
                0f
            }
            predictiveGestureActive = false
            latestOnDismiss()
        } catch (e: CancellationException) {
            smoothJob?.cancel()
            smoothJob = null
            predictiveGestureActive = false
            if (receivedEvent && latestVisible) {
                transitionJob?.cancel()
                val releaseVel = (tracker?.velocity ?: 0f).coerceIn(-2.0f, 6.0f)
                transitionJob = scope.launch {
                    presenceAnim.animateTo(
                        targetValue = 1f,
                        initialVelocity = releaseVel,
                        animationSpec = spring(
                            dampingRatio = 0.86f,
                            stiffness = 460f,
                            visibilityThreshold = 0.001f,
                        ),
                    )
                }
            }
            throw e
        } finally {
            smoothJob?.cancel()
        }
    }

    if (!mounted) return

    val density = LocalDensity.current
    val shadowWidthDp = 18.dp
    val shadowWidthPx = with(density) { shadowWidthDp.toPx() }
    val edgeShadowBrush = remember(isLight) {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = if (isLight) 0.11f else 0.34f),
            ),
        )
    }

    // Stationary outer Box hosts interactiveSwipeBack so pointer coords stay strictly in root space.
    Box(
        modifier = modifier
            .fillMaxSize()
            .interactiveSwipeBack(
                enabled = visible && backEnabled && openSettled,
                onDragStart = {
                    predictiveGestureActive = true
                    transitionJob?.cancel()
                    transitionJob = null
                },
                onDragProgress = { dragP ->
                    val nextP = (1f - dragP).coerceIn(0f, 1f)
                    latestOnPresenceChanged(nextP)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        presenceAnim.snapTo(nextP)
                    }
                },
                onDragEnd = { commit, velXPxPerSec, widthPx ->
                    predictiveGestureActive = false
                    if (commit) {
                        val safeW = widthPx.coerceAtLeast(320f)
                        val normVel = -(velXPxPerSec / safeW).coerceIn(0.8f, 6.5f)
                        committedExitVelocity = normVel
                        latestOnDismiss()
                    } else if (latestVisible) {
                        transitionJob?.cancel()
                        transitionJob = scope.launch {
                            presenceAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.86f,
                                    stiffness = 460f,
                                    visibilityThreshold = 0.001f,
                                ),
                            )
                        }
                    }
                },
            ),
    ) {
        // Translated foreground + left-edge drop shadow sharing exact `size.width`
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = presenceAnim.value.coerceIn(0f, 1f)
                    translationX = computeForegroundPushTranslationX(size.width, p)
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(shadowWidthDp)
                    .graphicsLayer {
                        val p = presenceAnim.value.coerceIn(0f, 1f)
                        translationX = -shadowWidthPx
                        alpha = if (p > 0.01f && p < 0.992f) {
                            (1f - (1f - p) * 0.55f).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    }
                    .background(edgeShadowBrush),
            )

            val presenceProvider = remember(presenceAnim) {
                { presenceAnim.value.coerceIn(0f, 1f) }
            }
            CompositionLocalProvider(LocalSubpagePresenceProvider provides presenceProvider) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!visible) {
                                Modifier.pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(
                                            requireUnconsumed = false,
                                            pass = PointerEventPass.Initial,
                                        )
                                        down.consume()
                                        do {
                                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                                            ev.changes.forEach { it.consume() }
                                        } while (ev.changes.any { it.pressed })
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                    content = content,
                )
            }
        }
    }
}
