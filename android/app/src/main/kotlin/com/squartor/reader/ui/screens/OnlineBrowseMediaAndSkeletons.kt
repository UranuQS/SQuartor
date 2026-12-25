package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.isRobolectricRuntime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Shared damped `tanh` vertical overscroll state (`initial 0.54x` resistance, smooth spring snapback)
 * replacing Android 12+ stretch overscroll. Reading [pullPxState] / [clampedPullPx] inside
 * `graphicsLayer` or `drawBehind` blocks keeps all coupled layers in 1:1 lockstep at 0 recompositions.
 */
@Stable
internal class TanhVerticalOverscrollState(
    val pullPxState: State<Float>,
    val maxPullPx: Float,
    val nestedScrollConnection: NestedScrollConnection,
) {
    fun clampedPullPx(): Float = pullPxState.value.coerceIn(-maxPullPx * 1.15f, maxPullPx * 1.15f)
}

@Composable
internal fun rememberTanhVerticalOverscrollState(
    maxPullDp: Dp = 116.dp,
    resetKey: Any? = Unit,
): TanhVerticalOverscrollState {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(1f) }
    val rawOverscrollRef = remember(resetKey) { floatArrayOf(0f) }
    val displayPullAnim = remember(resetKey) { Animatable(0f) }
    val reboundJobRef = remember(resetKey) { arrayOfNulls<Job>(1) }

    fun launchSpringRebound(initialVelocityPx: Float = 0f, stiffness: Float = 320f, damping: Float = 0.78f) {
        rawOverscrollRef[0] = 0f
        if (abs(displayPullAnim.value) <= 0.25f && abs(initialVelocityPx) <= 10f) return
        reboundJobRef[0]?.cancel()
        reboundJobRef[0] = scope.launch {
            displayPullAnim.animateTo(
                targetValue = 0f,
                initialVelocity = initialVelocityPx,
                animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
            )
        }
    }

    val connection = remember(maxPullPx, resetKey) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val curRaw = rawOverscrollRef[0]
                if (abs(curRaw) <= 0.1f) {
                    val curDisplay = displayPullAnim.value
                    if (abs(curDisplay) > 6f && ((curDisplay > 0f && available.y < 0f) || (curDisplay < 0f && available.y > 0f))) {
                        reboundJobRef[0]?.cancel()
                        rawOverscrollRef[0] = curDisplay
                    } else if (abs(curDisplay) > 0.25f) {
                        // Tiny residual bounce when user starts scrolling normally: clear immediately without eating input
                        reboundJobRef[0]?.cancel()
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            displayPullAnim.snapTo(0f)
                        }
                        return Offset.Zero
                    } else {
                        return Offset.Zero
                    }
                }
                val activeRaw = rawOverscrollRef[0]
                val dy = available.y
                if ((activeRaw > 0f && dy < 0f) || (activeRaw < 0f && dy > 0f)) {
                    reboundJobRef[0]?.cancel()
                    val nextRaw = if (activeRaw > 0f) (activeRaw + dy).coerceAtLeast(0f) else (activeRaw + dy).coerceAtMost(0f)
                    val consumedY = nextRaw - activeRaw
                    rawOverscrollRef[0] = nextRaw
                    val damped = (maxPullPx * tanh(nextRaw / (maxPullPx * 1.85f)))
                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        displayPullAnim.snapTo(damped)
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (abs(dy) <= 0.05f) return Offset.Zero
                reboundJobRef[0]?.cancel()
                val nextRaw = (rawOverscrollRef[0] + dy).coerceIn(-maxPullPx * 6f, maxPullPx * 6f)
                rawOverscrollRef[0] = nextRaw
                val damped = (maxPullPx * tanh(nextRaw / (maxPullPx * 1.85f)))
                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    displayPullAnim.snapTo(damped)
                }
                return Offset(0f, dy)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val curPull = displayPullAnim.value
                val curRaw = rawOverscrollRef[0]
                val activePull = if (abs(curPull) > abs(curRaw)) curPull else curRaw
                if (abs(activePull) > 6f) {
                    // Only treat an intentional inward fling away from the stretched edge as inward
                    // release (280 px/s avoids tiny finger-lift tremors snapping without spring bounce).
                    val flingingInward = (activePull > 0f && available.y < -280f) ||
                        (activePull < 0f && available.y > 280f)
                    if (flingingInward) {
                        reboundJobRef[0]?.cancel()
                        rawOverscrollRef[0] = 0f
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            displayPullAnim.snapTo(0f)
                        }
                        return Velocity.Zero
                    }
                    launchSpringRebound(initialVelocityPx = 0f, stiffness = 320f, damping = 0.78f)
                    return available
                }
                if (abs(curPull) > 0.25f || abs(curRaw) > 0.25f) {
                    reboundJobRef[0]?.cancel()
                    rawOverscrollRef[0] = 0f
                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        displayPullAnim.snapTo(0f)
                    }
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (abs(displayPullAnim.value) > 0.5f || abs(rawOverscrollRef[0]) > 0.5f) {
                    if (reboundJobRef[0]?.isActive != true) {
                        launchSpringRebound(initialVelocityPx = 0f, stiffness = 320f, damping = 0.78f)
                    }
                } else if (abs(available.y) > 120f) {
                    // Ballistic boundary impact: leftover fling velocity launches a smooth elastic overshoot & spring settle!
                    val launchVel = (available.y * 0.30f).coerceIn(-maxPullPx * 16f, maxPullPx * 16f)
                    launchSpringRebound(initialVelocityPx = launchVel, stiffness = 240f, damping = 0.74f)
                }
                return available
            }
        }
    }

    return remember(displayPullAnim, maxPullPx, connection) {
        TanhVerticalOverscrollState(
            pullPxState = displayPullAnim.asState(),
            maxPullPx = maxPullPx,
            nestedScrollConnection = connection,
        )
    }
}

/**
 * Shelf-unified vertical `tanh` damped rubber-band overscroll (`maxPullDp = 100.dp`, initial 0.5x
 * resistance matching Shelf's `0.18 * tanh(x / 0.36)`, smooth spring snapback) replacing Android's stretch effect.
 */
@Composable
internal fun Modifier.applyTanhVerticalOverscroll(
    overscroll: TanhVerticalOverscrollState,
): Modifier = this
    .nestedScroll(overscroll.nestedScrollConnection)
    .graphicsLayer {
        val pull = overscroll.clampedPullPx()
        translationY = pull
        val stretchFrac = (abs(pull) / overscroll.maxPullPx).coerceIn(0f, 1.15f)
        if (stretchFrac > 0.002f) {
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (pull >= 0f) 0f else 1f)
            scaleY = 1f + 0.022f * stretchFrac
        } else {
            scaleY = 1f
        }
    }

@Composable
internal fun Modifier.shelfTanhVerticalOverscroll(
    maxPullDp: Dp = 116.dp,
): Modifier {
    val overscroll = rememberTanhVerticalOverscrollState(maxPullDp = maxPullDp)
    return applyTanhVerticalOverscroll(overscroll)
}

/**
 * Frosted shimmer cover skeleton + smooth 260ms alpha fade-in (instant 1.0f when already cached in RAM).
 * Eliminates both ugly static book icons and jarring cover pop-in flashes.
 */
/**
 * Single on-demand VSync shimmer clock shared by ALL skeleton blocks and loading covers in the
 * comic feed. Ticks ONLY while `activeCount > 0 && !isRobolectric` (0 VSync wakeups when idle,
 * 0 recompositions when counts change), eliminating 12-27 per-card `rememberInfiniteTransition`
 * coroutines and their teardown recompositions!
 */
@Stable
internal class OnlineComicShimmerClock {
    val phaseState = mutableFloatStateOf(-0.6f)
    internal val activeCountState = mutableIntStateOf(0)

    fun acquire() {
        activeCountState.intValue = (activeCountState.intValue + 1).coerceAtLeast(1)
    }

    fun release() {
        activeCountState.intValue = (activeCountState.intValue - 1).coerceAtLeast(0)
    }
}

internal val LocalOnlineComicShimmerClock = compositionLocalOf<OnlineComicShimmerClock?> { null }

@Composable
internal fun rememberOnlineComicShimmerClock(
    isActiveState: State<Boolean>? = null,
): OnlineComicShimmerClock {
    val clock = remember { OnlineComicShimmerClock() }
    val isRobolectric = remember { isRobolectricRuntime() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(clock, isRobolectric, lifecycleOwner, isActiveState) {
        if (isRobolectric) return@LaunchedEffect
        snapshotFlow {
            (isActiveState?.value ?: true) && clock.activeCountState.intValue > 0
        }
            .distinctUntilChanged()
            .collectLatest { running ->
                if (!running) return@collectLatest
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    var startNanos = -1L
                    val periodNanos = 1_280_000_000L
                    while (isActive) {
                        withFrameNanos { now ->
                            if (startNanos < 0L) startNanos = now
                            val frac = ((now - startNanos) % periodNanos).toFloat() / periodNanos.toFloat()
                            clock.phaseState.floatValue = -0.6f + 2.2f * frac
                        }
                    }
                }
            }
    }
    return clock
}

@Composable
internal fun OnlineComicCoverImage(
    bitmap: Bitmap?,
    initiallyCached: Boolean,
    contentDescription: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    val bmpState = remember { mutableStateOf(bitmap) }
    if (bmpState.value !== bitmap) {
        bmpState.value = bitmap
    }
    OnlineComicCoverImage(
        bitmapState = bmpState,
        imageBitmapState = null,
        initiallyCached = initiallyCached,
        contentDescription = contentDescription,
        palette = palette,
        modifier = modifier,
    )
}

/**
 * Single-canvas zero-recomposition cover renderer: draws both the on-demand shared shimmer
 * (while `alphaAnim.value < 0.995f`) and center-cropped GPU-resident `HARDWARE` bitmap in ONE
 * `Box.drawBehind`, eliminating 12 per-card `rememberInfiniteTransition`s, `Image` LayoutNode
 * insertions, and post-fade `showShimmer` recompositions on uncached pages!
 */
/**
 * Zero-coroutine, zero-SharedFlow press-scale [MutableInteractionSource] for high-volume
 * scrollable Grid3 / List cards: allocates ZERO `MutableSharedFlow`, ZERO `Animatable`, and
 * ZERO `LaunchedEffect` coroutines while scrolling past untouched cards, lazily spinning up the
 * exact tactile spring only when a card is actually pressed!
 */
@Stable
internal class LazyPressScaleInteractionSource(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val targetScale: Float,
    private val dampingRatio: Float = 0.72f,
    private val stiffness: Float = 540f,
) : MutableInteractionSource {
    override val interactions: kotlinx.coroutines.flow.Flow<androidx.compose.foundation.interaction.Interaction> =
        kotlinx.coroutines.flow.emptyFlow()

    val scaleState = mutableFloatStateOf(1f)
    private var pressCount = 0
    private var anim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>? = null
    private var activeJob: Job? = null

    override suspend fun emit(interaction: androidx.compose.foundation.interaction.Interaction) {
        handle(interaction)
    }

    override fun tryEmit(interaction: androidx.compose.foundation.interaction.Interaction): Boolean {
        handle(interaction)
        return true
    }

    private fun handle(interaction: androidx.compose.foundation.interaction.Interaction) {
        val wasPressed = pressCount > 0
        when (interaction) {
            is androidx.compose.foundation.interaction.PressInteraction.Press -> pressCount++
            is androidx.compose.foundation.interaction.PressInteraction.Release,
            is androidx.compose.foundation.interaction.PressInteraction.Cancel,
            -> pressCount = (pressCount - 1).coerceAtLeast(0)
            else -> return
        }
        val nowPressed = pressCount > 0
        if (nowPressed == wasPressed) return
        val a = anim ?: Animatable(scaleState.floatValue).also { anim = it }
        activeJob?.cancel()
        activeJob = scope.launch {
            a.animateTo(
                targetValue = if (nowPressed) targetScale else 1f,
                animationSpec = spring(dampingRatio = dampingRatio, stiffness = stiffness),
            ) {
                scaleState.floatValue = value
            }
        }
    }
}

@Composable
internal fun rememberLazyPressScaleInteractionSource(
    vararg keys: Any?,
    targetScale: Float = 0.968f,
    dampingRatio: Float = 0.72f,
    stiffness: Float = 540f,
): LazyPressScaleInteractionSource {
    val scope = rememberCoroutineScope()
    return remember(*keys, targetScale, dampingRatio, stiffness) {
        LazyPressScaleInteractionSource(
            scope = scope,
            targetScale = targetScale,
            dampingRatio = dampingRatio,
            stiffness = stiffness,
        )
    }
}

@Composable
internal fun OnlineComicCoverImage(
    bitmapState: State<Bitmap?>,
    imageBitmapState: State<ImageBitmap?>? = null,
    initiallyCached: Boolean,
    contentDescription: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    // Zero-coroutine, zero-Animatable fast path for already-cached covers (95%+ of Grid3 scrolls):
    // skips Animatable, snapshotFlow, LaunchedEffect, DisposableEffect, and shimmer Brush allocations!
    // Key on `bitmapState.value` (not the `State` wrapper) so Detail cover auto-sync swaps immediately.
    val liveBmp = bitmapState.value
    val syncCachedImg = remember(initiallyCached, imageBitmapState, liveBmp) {
        if (initiallyCached) {
            imageBitmapState?.value
                ?: liveBmp?.takeIf { !it.isRecycled }?.asImageBitmap()
        } else {
            null
        }
    }
    if (syncCachedImg != null) {
        Box(
            modifier = modifier
                .semantics {
                    this.contentDescription = contentDescription
                    this.role = Role.Image
                }
                .drawBehind {
                    val img = imageBitmapState?.value ?: syncCachedImg
                    val imgW = img.width
                    val imgH = img.height
                    val dstW = size.width.roundToInt().coerceAtLeast(1)
                    val dstH = size.height.roundToInt().coerceAtLeast(1)
                    if (imgW > 0 && imgH > 0) {
                        val imgAspect = imgW.toFloat() / imgH.toFloat()
                        val dstAspect = size.width / size.height.coerceAtLeast(1f)
                        val srcX: Int
                        val srcY: Int
                        val srcW: Int
                        val srcH: Int
                        if (imgAspect > dstAspect) {
                            srcH = imgH
                            srcW = (imgH * dstAspect).roundToInt().coerceIn(1, imgW)
                            srcX = ((imgW - srcW) / 2).coerceAtLeast(0)
                            srcY = 0
                        } else {
                            srcW = imgW
                            srcH = (imgW / dstAspect).roundToInt().coerceIn(1, imgH)
                            srcX = 0
                            srcY = ((imgH - srcH) / 2).coerceAtLeast(0)
                        }
                        drawImage(
                            image = img,
                            srcOffset = IntOffset(srcX, srcY),
                            srcSize = IntSize(srcW, srcH),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(dstW, dstH),
                            alpha = 1f,
                            filterQuality = FilterQuality.Low,
                        )
                    }
                },
        )
        return
    }
    val isDark = !palette.isLight
    val isRobolectric = remember { isRobolectricRuntime() }
    val sharedClock = LocalOnlineComicShimmerClock.current
    val initialLoaded = remember(initiallyCached) {
        initiallyCached && bitmapState.value?.takeIf { !it.isRecycled } != null
    }
    var fallbackShimmerNeeded by remember(initiallyCached) { mutableStateOf(!initialLoaded && !isRobolectric) }
    val alphaAnim = remember(initiallyCached) { Animatable(if (initialLoaded) 1f else 0f) }
    val localImageBitmapState = remember {
        mutableStateOf(
            imageBitmapState?.value
                ?: bitmapState.value?.takeIf { !it.isRecycled }?.asImageBitmap(),
        )
    }
    val shimmerToken = remember(sharedClock) {
        object {
            var held = false
            fun acquire() {
                if (!held && sharedClock != null) {
                    held = true
                    sharedClock.acquire()
                }
            }
            fun release() {
                if (held && sharedClock != null) {
                    held = false
                    sharedClock.release()
                }
            }
        }
    }
    DisposableEffect(shimmerToken) {
        onDispose { shimmerToken.release() }
    }

    LaunchedEffect(bitmapState, imageBitmapState, initiallyCached, isRobolectric, shimmerToken) {
        snapshotFlow { bitmapState.value?.takeIf { !it.isRecycled } }.collectLatest { loaded ->
            if (loaded != null) {
                val img = imageBitmapState?.value ?: loaded.asImageBitmap()
                if (localImageBitmapState.value !== img) {
                    localImageBitmapState.value = img
                }
                if (initiallyCached) {
                    alphaAnim.snapTo(1f)
                    shimmerToken.release()
                    fallbackShimmerNeeded = false
                } else if (alphaAnim.value < 0.995f) {
                    shimmerToken.acquire()
                    try {
                        alphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        )
                    } finally {
                        shimmerToken.release()
                        fallbackShimmerNeeded = false
                    }
                } else {
                    shimmerToken.release()
                    fallbackShimmerNeeded = false
                }
            } else {
                localImageBitmapState.value = null
                alphaAnim.snapTo(0f)
                if (!isRobolectric) {
                    shimmerToken.acquire()
                    fallbackShimmerNeeded = true
                } else {
                    shimmerToken.release()
                    fallbackShimmerNeeded = false
                }
            }
        }
    }

    val baseColor = if (isDark) Color(0xFF1E222D) else Color(0xFFE8ECF4)
    val highlightColor = if (isDark) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.72f)
    val shimmerColors = remember(highlightColor) { listOf(Color.Transparent, highlightColor, Color.Transparent) }
    // Fallback local clock ONLY while actually loading outside ReadingNowOnlineComicSearchFace
    // (disposed immediately once cover fades in so Detail/Reader never leaks a 144Hz InfiniteTransition).
    val fallbackPhaseProvider: (() -> Float)? = if (sharedClock == null && !isRobolectric && fallbackShimmerNeeded) {
        val infinite = rememberInfiniteTransition(label = "comicCoverFallbackShimmer")
        val phase = infinite.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1280, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "comicCoverFallbackShimmerPhase",
        )
        remember(phase) { { phase.value } }
    } else {
        null
    }

    Box(
        modifier = modifier
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
            .drawWithCache {
                val span = size.width.coerceAtLeast(1f)
                val gradDx = span * 0.90f
                val gradDy = size.height * 0.45f
                val cachedShimmerBrush = Brush.linearGradient(
                    colors = shimmerColors,
                    start = Offset.Zero,
                    end = Offset(gradDx, gradDy),
                )
                // Mathematically exact bounding band where the diagonal linear gradient has alpha > 0:
                val bandMinLocalX = -(size.height * gradDy) / gradDx
                val bandMaxLocalX = gradDx + (gradDy * gradDy) / gradDx
                onDrawBehind {
                    val curAlpha = alphaAnim.value.coerceIn(0f, 1f)
                    val img = imageBitmapState?.value ?: localImageBitmapState.value
                    // Once curAlpha >= 0.995f and img != null, this branch is skipped so Compose
                    // automatically unsubscribes this node from sharedClock.phaseState reads!
                    if (img == null || curAlpha < 0.995f) {
                        drawRect(baseColor)
                        if (!isRobolectric) {
                            val phase = sharedClock?.phaseState?.floatValue ?: fallbackPhaseProvider?.invoke()
                            if (phase != null) {
                                val startX = span * phase - span * 0.45f
                                val visLeft = maxOf(-startX, bandMinLocalX)
                                val visRight = minOf(size.width - startX, bandMaxLocalX)
                                if (visRight > visLeft) {
                                    translate(left = startX) {
                                        drawRect(
                                            brush = cachedShimmerBrush,
                                            topLeft = Offset(visLeft, 0f),
                                            size = Size(visRight - visLeft, size.height),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (img != null && curAlpha > 0.002f) {
                        val imgW = img.width
                        val imgH = img.height
                        val dstW = size.width.roundToInt().coerceAtLeast(1)
                        val dstH = size.height.roundToInt().coerceAtLeast(1)
                        if (imgW > 0 && imgH > 0) {
                            val imgAspect = imgW.toFloat() / imgH.toFloat()
                            val dstAspect = size.width / size.height.coerceAtLeast(1f)
                            val srcX: Int
                            val srcY: Int
                            val srcW: Int
                            val srcH: Int
                            if (imgAspect > dstAspect) {
                                srcH = imgH
                                srcW = (imgH * dstAspect).roundToInt().coerceIn(1, imgW)
                                srcX = ((imgW - srcW) / 2).coerceAtLeast(0)
                                srcY = 0
                            } else {
                                srcW = imgW
                                srcH = (imgW / dstAspect).roundToInt().coerceIn(1, imgH)
                                srcX = 0
                                srcY = ((imgH - srcH) / 2).coerceAtLeast(0)
                            }
                            drawImage(
                                image = img,
                                srcOffset = IntOffset(srcX, srcY),
                                srcSize = IntSize(srcW, srcH),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(dstW, dstH),
                                alpha = curAlpha,
                                filterQuality = FilterQuality.Low,
                            )
                        }
                    }
                }
            },
    )
}

/**
 * Unified frosted shimmer skeleton block shared across Explore, Search, Direct-ID, and Detail loading states.
 */
@Composable
internal fun OnlineComicShimmerBlock(
    palette: AppPalette,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(10.dp),
    modifier: Modifier = Modifier,
    sharedPhaseProvider: (() -> Float)? = null,
    animate: Boolean = true,
    baseColorOverride: Color? = null,
    highlightColorOverride: Color? = null,
) {
    val isDark = !palette.isLight
    val isRobolectric = remember { isRobolectricRuntime() }
    val localClock = LocalOnlineComicShimmerClock.current
    val baseColor = baseColorOverride ?: if (isDark) Color(0xFF1E222D) else Color(0xFFE8ECF4)
    val highlightColor = highlightColorOverride ?: if (isDark) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.72f)
    val shimmerColors = remember(highlightColor) { listOf(Color.Transparent, highlightColor, Color.Transparent) }
    if (isRobolectric || !animate) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(baseColor),
        )
    } else {
        val useLocalClock = sharedPhaseProvider == null && localClock != null
        DisposableEffect(localClock, useLocalClock) {
            if (useLocalClock) {
                localClock.acquire()
                onDispose { localClock.release() }
            } else {
                onDispose { }
            }
        }
        val phaseProvider: () -> Float = sharedPhaseProvider
            ?: localClock?.let { clk -> remember(clk) { { clk.phaseState.floatValue } } }
            ?: run {
                val infinite = rememberInfiniteTransition(label = "comicShimmerBlock")
                val phaseState = infinite.animateFloat(
                    initialValue = -0.6f,
                    targetValue = 1.6f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1280, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "comicShimmerBlockPhase",
                )
                remember(phaseState) { { phaseState.value } }
            }
        Box(
            modifier = modifier
                .clip(shape)
                .drawWithCache {
                    val span = size.width.coerceAtLeast(1f)
                    val gradDx = span * 0.90f
                    val gradDy = size.height * 0.45f
                    val cachedBrush = Brush.linearGradient(
                        colors = shimmerColors,
                        start = Offset.Zero,
                        end = Offset(gradDx, gradDy),
                    )
                    val bandMinLocalX = -(size.height * gradDy) / gradDx
                    val bandMaxLocalX = gradDx + (gradDy * gradDy) / gradDx
                    onDrawBehind {
                        drawRect(baseColor)
                        val startX = span * phaseProvider() - span * 0.45f
                        val visLeft = maxOf(-startX, bandMinLocalX)
                        val visRight = minOf(size.width - startX, bandMaxLocalX)
                        if (visRight > visLeft) {
                            translate(left = startX) {
                                drawRect(
                                    brush = cachedBrush,
                                    topLeft = Offset(visLeft, 0f),
                                    size = Size(visRight - visLeft, size.height),
                                )
                            }
                        }
                    }
                },
        )
    }
}

@Composable
internal fun OnlineComicGridCardSkeleton(
    palette: AppPalette,
    coverHeightDp: Dp,
    stackHeadroomDp: Dp,
    captionHeightDp: Dp,
    rowCellHeightDp: Dp,
    sharedPhaseProvider: (() -> Float)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowCellHeightDp),
    ) {
        Spacer(modifier = Modifier.height(stackHeadroomDp))
        OnlineComicShimmerBlock(
            palette = palette,
            shape = RoundedCornerShape(10.dp),
            sharedPhaseProvider = sharedPhaseProvider,
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeightDp),
        )
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(captionHeightDp)
                .padding(top = 6.dp),
        ) {
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(11.dp),
            )
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.48f)
                    .height(9.dp),
            )
        }
    }
}

@Composable
internal fun OnlineComicListRowSkeleton(
    cardHeight: Dp,
    rowVerticalPad: Dp,
    showDivider: Boolean,
    dividerStartIndentDp: Dp,
    dividerColor: Color,
    palette: AppPalette,
    sharedPhaseProvider: (() -> Float)? = null,
) {
    val coverHeight = (cardHeight - rowVerticalPad * 2).coerceAtLeast(112.dp)
    val coverWidth = (coverHeight.value * 0.67f).dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = rowVerticalPad),
        ) {
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(12.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier.size(width = coverWidth, height = coverHeight),
            )
            Spacer(modifier = Modifier.width(20.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(coverHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OnlineComicShimmerBlock(
                        palette = palette,
                        shape = RoundedCornerShape(4.dp),
                        sharedPhaseProvider = sharedPhaseProvider,
                        modifier = Modifier
                            .fillMaxWidth(0.35f)
                            .height(11.dp),
                    )
                    OnlineComicShimmerBlock(
                        palette = palette,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .height(18.dp),
                    )
                    OnlineComicShimmerBlock(
                        palette = palette,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.60f)
                            .height(11.dp),
                    )
                }
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.40f)
                        .height(10.dp),
                )
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = dividerStartIndentDp)
                    .height(0.5.dp)
                    .background(dividerColor),
            )
        }
    }
}

@Composable
internal fun OnlineNovelTextOnlyRowSkeleton(
    showDivider: Boolean,
    dividerColor: Color,
    palette: AppPalette,
    sharedPhaseProvider: (() -> Float)? = null,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 15.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.28f)
                    .height(11.dp),
            )
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(6.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(18.dp),
            )
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(11.dp),
            )
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.58f)
                    .height(11.dp),
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(dividerColor),
            )
        }
    }
}

@Composable
internal fun OnlineComicDirectIdSkeleton(
    cardHeight: Dp,
    rowVerticalPad: Dp,
    palette: AppPalette,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OnlineComicShimmerBlock(
            palette = palette,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .padding(top = 6.dp, bottom = 4.dp)
                .width(68.dp)
                .height(12.dp),
        )
        OnlineComicListRowSkeleton(
            cardHeight = cardHeight,
            rowVerticalPad = rowVerticalPad,
            showDivider = false,
            dividerStartIndentDp = 0.dp,
            dividerColor = Color.Transparent,
            palette = palette,
        )
    }
}

@Composable
internal fun OnlineComicSearchPendingSourceSkeletonSection(
    sourceName: String,
    palette: AppPalette,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
        ) {
            if (sourceName.isNotBlank()) {
                Text(
                    text = sourceName.displayAppZh(),
                    color = palette.text.copy(alpha = 0.72f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = CircleShape,
                    modifier = Modifier
                        .width(28.dp)
                        .height(13.dp),
                )
            } else {
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .width(96.dp)
                        .height(17.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            userScrollEnabled = false,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            repeat(4) { idx ->
                item(key = "pending_skel_card_$idx") {
                    Column(modifier = Modifier.width(104.dp)) {
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(146.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(12.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Scheme B Borderless Translucent Stacked-Deck last-slot cover-shaped "下一页" card:
 * - Strictly 1:1 cover geometry, `10.dp` corner radius & `34.dp` caption baseline as [OnlineComicGridCard];
 * - Two razor-clean stacked back layers strictly confined INSIDE `stackHeadroomDp` (never overlapping inside the cover!);
 * - Borderless frosted translucency + subtle radial accent halo + clean circular `›` pill (NO duplicate text inside card!).
 */
@Composable
internal fun OnlineComicNextPageDeckCard(
    nextPageNumber: Int,
    isLoading: Boolean,
    palette: AppPalette,
    coverHeightDp: Dp,
    stackHeadroomDp: Dp,
    captionHeightDp: Dp,
    rowCellHeightDp: Dp,
    onClick: () -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val cardShape = remember { RoundedCornerShape(10.dp) }
    val cardBg = if (isLight) Color(0xFFF2F2F7) else Color(0xFF1C1D24)
    val iconTint = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, isDark)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.50f else 0.54f)

    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "nextPageDeckPressScale",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowCellHeightDp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Spacer(modifier = Modifier.height(stackHeadroomDp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeightDp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(cardShape)
                .background(cardBg),
        ) {
            if (isLoading) {
                LiquidGlassActivityIndicator(
                    color = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    imageVector = SquartorIcons.ChevronRight,
                    contentDescription = "下一页",
                    tint = iconTint,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(captionHeightDp)
                .padding(top = 6.dp),
        ) {
            Text(
                text = "下一页",
                color = iconTint,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                maxLines = 1,
            )
            Text(
                text = "第 $nextPageNumber 页",
                color = mutedText,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                style = TextStyle(
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
            )
        }
    }
}
