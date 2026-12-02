package com.squartor.reader.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal const val READER_PAPER_WIPE_DURATION_MS = 420
internal const val READER_GLASS_THEME_TRANSITION_MS = 340

internal val ReaderPaperWipeEasing = CubicBezierEasing(0.28f, 0.84f, 0.32f, 1.0f)

/**
 * Pure geometry specification for one frame of the left-to-right paper-turn color wipe:
 * - Left region `[0, seamX]` reveals the live NEW paper palette & text.
 * - Right region `[seamX, widthPx]` retains the pixel-frozen OLD page snapshot.
 * - No synthetic shadow bar or rim stripe is drawn; the natural color contrast between
 *   the new and old pages serves cleanly as the moving page-turn boundary.
 */
internal data class ReaderPaperWipeVisualFrame(
    val progress: Float,
    val seamX: Float,
    val oldRegionLeftPx: Float,
    val oldRegionWidthPx: Float,
)

internal fun shouldTriggerReaderPaperWipe(
    current: ReaderPalette,
    target: ReaderPalette,
): Boolean = current.background != target.background || current.text != target.text

internal fun computeReaderPaperWipeVisualFrame(
    progress: Float,
    widthPx: Float,
): ReaderPaperWipeVisualFrame {
    val safeW = widthPx.coerceAtLeast(0f)
    val p = progress.coerceIn(0f, 1f)
    val seamX = safeW * p
    return ReaderPaperWipeVisualFrame(
        progress = p,
        seamX = seamX,
        oldRegionLeftPx = seamX,
        oldRegionWidthPx = (safeW - seamX).coerceAtLeast(0f),
    )
}

internal fun lerpReaderGlassColors(
    light: ReaderGlassColors,
    dark: ReaderGlassColors,
    darkFraction: Float,
): ReaderGlassColors {
    val t = darkFraction.coerceIn(0f, 1f)
    if (t <= 0.001f) return light
    if (t >= 0.999f) return dark
    return ReaderGlassColors(
        dark = t >= 0.5f,
        panelSurface = lerpColor(light.panelSurface, dark.panelSurface, t),
        innerCard = lerpColor(light.innerCard, dark.innerCard, t),
        pill = lerpColor(light.pill, dark.pill, t),
        pillSelected = lerpColor(light.pillSelected, dark.pillSelected, t),
        text = lerpColor(light.text, dark.text, t),
        muted = lerpColor(light.muted, dark.muted, t),
        subtle = lerpColor(light.subtle, dark.subtle, t),
        line = lerpColor(light.line, dark.line, t),
        scrim = lerpColor(light.scrim, dark.scrim, t),
    )
}

internal fun lerpReaderAppPalette(
    light: AppPalette,
    dark: AppPalette,
    darkFraction: Float,
): AppPalette {
    val t = darkFraction.coerceIn(0f, 1f)
    if (t <= 0.001f) return light
    if (t >= 0.999f) return dark
    val base = if (t >= 0.5f) dark else light
    return AppPalette(
        id = base.id,
        label = base.label,
        background = lerpColor(light.background, dark.background, t),
        surface = lerpColor(light.surface, dark.surface, t),
        card = lerpColor(light.card, dark.card, t),
        cardAlt = lerpColor(light.cardAlt, dark.cardAlt, t),
        line = lerpColor(light.line, dark.line, t),
        primary = lerpColor(light.primary, dark.primary, t),
        primarySoft = lerpColor(light.primarySoft, dark.primarySoft, t),
        text = lerpColor(light.text, dark.text, t),
        muted = lerpColor(light.muted, dark.muted, t),
        subtle = lerpColor(light.subtle, dark.subtle, t),
        blueMuted = lerpColor(light.blueMuted, dark.blueMuted, t),
    )
}

/**
 * Smoothly animates [ReaderGlassColors] and [AppPalette] between light and dark paper chrome
 * using a single 0..1 float driver so sheet surfaces, pills, and typography transition in lockstep
 * with the underlying left-to-right paper wipe while keeping idle/same-polarity switches zero-cost.
 */
@Composable
internal fun rememberAnimatedReaderChromeTheme(
    appPalette: AppPalette,
    style: ReadingStyle,
    targetPaper: ReaderPalette,
    overlayOpacity: Float,
): AnimatedReaderChromeTheme {
    val targetDark = remember(targetPaper) { targetPaper.background.luminance() < 0.5f }
    val darkFraction by animateFloatAsState(
        targetValue = if (targetDark) 1f else 0f,
        animationSpec = tween(
            durationMillis = READER_GLASS_THEME_TRANSITION_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "readerGlassDarkFraction",
    )
    val lightPaperRef = remember(targetPaper, targetDark) {
        if (!targetDark) targetPaper else ReaderPalette(
            id = targetPaper.id,
            label = targetPaper.label,
            background = Color.White,
            text = Color.Black,
            muted = Color.Gray,
        )
    }
    val darkPaperRef = remember(targetPaper, targetDark) {
        if (targetDark) targetPaper else ReaderPalette(
            id = targetPaper.id,
            label = targetPaper.label,
            background = Color.Black,
            text = Color.White,
            muted = Color.Gray,
        )
    }
    val lightGlass = remember(appPalette, lightPaperRef, overlayOpacity) {
        ReaderGlassColors.from(appPalette, lightPaperRef, overlayOpacity)
    }
    val darkGlass = remember(appPalette, darkPaperRef, overlayOpacity) {
        ReaderGlassColors.from(appPalette, darkPaperRef, overlayOpacity)
    }
    val lightAppPalette = remember(appPalette, style) {
        if (appPalette.isLight) appPalette else style.resolvePalette(isLight = true)
    }
    val darkAppPalette = remember(appPalette, style) {
        if (!appPalette.isLight) appPalette else style.resolvePalette(isLight = false)
    }
    val glass = remember(lightGlass, darkGlass, darkFraction) {
        lerpReaderGlassColors(lightGlass, darkGlass, darkFraction)
    }
    val effectivePalette = remember(lightAppPalette, darkAppPalette, darkFraction) {
        lerpReaderAppPalette(lightAppPalette, darkAppPalette, darkFraction)
    }
    return AnimatedReaderChromeTheme(
        glass = glass,
        effectiveGlassPalette = effectivePalette,
        isChromeDark = darkFraction >= 0.5f,
        darkFraction = darkFraction,
    )
}

@Stable
internal data class AnimatedReaderChromeTheme(
    val glass: ReaderGlassColors,
    val effectiveGlassPalette: AppPalette,
    val isChromeDark: Boolean,
    val darkFraction: Float,
)

/**
 * Zero-flash, pixel-frozen left-to-right paper-wipe controller.
 *
 * Why pixel-freezing (`captureLayer.toImageBitmap()`) is mandatory:
 * Child nodes inside the reader viewport (`HorizontalPager` slots, `ReaderPageCanvas`'s
 * `textLayer`) own independent HWUI `RenderNode`s. Retaining only a recorded `GraphicsLayer`
 * would reference those live child `RenderNode`s and mutate to the NEW paper color the moment
 * [displayedPaper] flips. Rasterizing `captureLayer.toImageBitmap()` BEFORE flipping
 * [displayedPaper] guarantees an immutable pixel snapshot of the OLD page (or mid-wipe
 * composite on rapid taps), so `[0, seamX]` cleanly reveals the live NEW page while
 * `[seamX, width]` holds the exact OLD page until swept away.
 */
@Stable
internal class ReaderPaperWipeState(
    initialPaper: ReaderPalette,
    internal val captureLayer: GraphicsLayer,
    private val hostView: View?,
    private val scope: CoroutineScope,
) {
    var displayedPaper: ReaderPalette by mutableStateOf(initialPaper)
        private set

    var previousPaper: ReaderPalette by mutableStateOf(initialPaper)
        private set

    internal var pendingCaptureSignal: CompletableDeferred<Unit>? by mutableStateOf(null)
        private set

    internal var captureRequestSeq: Int by mutableIntStateOf(0)
        private set

    internal var frozenOldBitmap: ImageBitmap? by mutableStateOf(null)
        private set

    internal var isOverlayActive: Boolean by mutableStateOf(false)
        private set

    private val progressAnim = Animatable(1f)
    private var transitionToken: Int = 0
    private var transitionJob: Job? = null
    private var latestRequestedPaper: ReaderPalette = initialPaper
    private var reusablePixelCopyBitmap: Bitmap? = null
    private val pixelCopyHandler = Handler(Looper.getMainLooper())
    private val isRobolectric: Boolean = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

    val wipeProgress: Float
        get() = progressAnim.value

    val isTransitionActive: Boolean
        get() = pendingCaptureSignal != null || isOverlayActive

    /**
     * Discrete midpoint handoff for floating Liquid Glass chrome (`derivedStateOf` boolean).
     */
    val isPastChromeHandoff: Boolean by derivedStateOf {
        !isOverlayActive || progressAnim.value >= 0.42f
    }

    val chromePaper: ReaderPalette
        get() = if (isPastChromeHandoff) displayedPaper else previousPaper

    fun snapImmediately(target: ReaderPalette) {
        transitionJob?.cancel()
        transitionJob = null
        transitionToken += 1
        latestRequestedPaper = target
        pendingCaptureSignal?.complete(Unit)
        pendingCaptureSignal = null
        isOverlayActive = false
        frozenOldBitmap = null
        previousPaper = target
        displayedPaper = target
        scope.launch { progressAnim.snapTo(1f) }
        releaseIdleLayer()
    }

    private suspend fun captureViaPixelCopy(): ImageBitmap? {
        if (isRobolectric || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val view = hostView ?: return null
        val window = (view.context as? Activity)?.window ?: return null
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0 || !view.isAttachedToWindow) return null

        val reusable = reusablePixelCopyBitmap?.takeIf {
            !it.isRecycled && it.width == w && it.height == h
        } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            reusablePixelCopyBitmap = it
        }
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        val srcRect = AndroidRect(loc[0], loc[1], loc[0] + w, loc[1] + h)
        return withTimeoutOrNull(90L) {
            suspendCancellableCoroutine { cont ->
                try {
                    PixelCopy.request(
                        window,
                        srcRect,
                        reusable,
                        { copyResult ->
                            if (!cont.isActive) return@request
                            if (copyResult == PixelCopy.SUCCESS) {
                                reusable.prepareToDraw()
                                cont.resume(reusable.asImageBitmap())
                            } else {
                                cont.resume(null)
                            }
                        },
                        pixelCopyHandler,
                    )
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    fun requestTransitionTo(target: ReaderPalette, isClosing: Boolean) {
        if (isClosing) {
            if (displayedPaper != target || isTransitionActive) {
                snapImmediately(target)
            }
            return
        }
        if (latestRequestedPaper == target && (displayedPaper == target || isTransitionActive)) {
            return
        }
        latestRequestedPaper = target

        if (!shouldTriggerReaderPaperWipe(displayedPaper, target) && !isOverlayActive) {
            previousPaper = target
            displayedPaper = target
            return
        }

        // Cancel any in-flight sweep so Frame 0 freezes the exact current visual (old page or mid-wipe composite)
        transitionJob?.cancel()
        pendingCaptureSignal?.complete(Unit)
        val myToken = ++transitionToken

        transitionJob = scope.launch {
            // Fast path on API 26+: zero-ImageReader, zero-extra-draw async PixelCopy into reusable Bitmap (~3-5ms!)
            var capturedBitmap = captureViaPixelCopy()
            if (transitionToken != myToken) return@launch

            if (capturedBitmap == null) {
                val signal = CompletableDeferred<Unit>()
                pendingCaptureSignal = signal
                captureRequestSeq += 1

                val drewSnapshot = withTimeoutOrNull(110L) {
                    signal.await()
                    true
                } ?: false
                if (transitionToken != myToken) return@launch
                pendingCaptureSignal = null

                capturedBitmap = if (drewSnapshot) {
                    runCatching { captureLayer.toImageBitmap() }.getOrNull()
                } else {
                    null
                }
                if (transitionToken != myToken) return@launch
            }

            if (capturedBitmap == null) {
                previousPaper = target
                displayedPaper = target
                frozenOldBitmap = null
                isOverlayActive = false
                progressAnim.snapTo(1f)
                releaseIdleLayer()
                return@launch
            }

            // Commit frozen OLD pixel bitmap FIRST, then flip live viewport to NEW paper color
            val prevChromePaper = chromePaper
            progressAnim.snapTo(0f)
            previousPaper = prevChromePaper
            frozenOldBitmap = capturedBitmap
            isOverlayActive = true
            displayedPaper = target

            try {
                // Allow 2 frames (~14ms at 144Hz) for the live NEW page, readerBackdrop, and Aa Liquid Glass
                // sheet to compose & render cleanly underneath before revealing x > 0 at locked 120/144fps.
                withFrameNanos { }
                if (transitionToken != myToken) return@launch
                withFrameNanos { }
                if (transitionToken != myToken) return@launch

                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = READER_PAPER_WIPE_DURATION_MS,
                        easing = ReaderPaperWipeEasing,
                    ),
                )
            } finally {
                if (transitionToken == myToken) {
                    previousPaper = target
                    isOverlayActive = false
                    frozenOldBitmap = null
                    releaseIdleLayer()
                }
            }
        }
    }

    internal fun releaseIdleLayer() {
        captureLayer.compositingStrategy = LayerCompositingStrategy.Auto
    }

    internal fun disposeResources() {
        releaseIdleLayer()
        reusablePixelCopyBitmap = null
    }
}

@Composable
internal fun rememberReaderPaperWipeState(
    bookKey: String,
    targetPaper: ReaderPalette,
    isClosing: Boolean,
): ReaderPaperWipeState {
    val scope = rememberCoroutineScope()
    val hostView = LocalView.current
    val captureLayer = rememberGraphicsLayer()
    val state = remember(bookKey, captureLayer, hostView) {
        ReaderPaperWipeState(
            initialPaper = targetPaper,
            captureLayer = captureLayer,
            hostView = hostView,
            scope = scope,
        )
    }
    LaunchedEffect(state, targetPaper, isClosing) {
        state.requestTransitionTo(target = targetPaper, isClosing = isClosing)
    }
    DisposableEffect(state) {
        onDispose {
            state.disposeResources()
        }
    }
    return state
}

internal fun DrawScope.drawReaderPaperWipeOverlay(
    frozenOldBitmap: ImageBitmap,
    progress: Float,
) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return
    val frame = computeReaderPaperWipeVisualFrame(
        progress = progress,
        widthPx = w,
    )
    if (frame.oldRegionWidthPx <= 0.5f) return

    val dstW = w.roundToInt().coerceAtLeast(1)
    val dstH = h.roundToInt().coerceAtLeast(1)
    clipRect(
        left = frame.seamX,
        top = 0f,
        right = w,
        bottom = h,
    ) {
        drawImage(
            image = frozenOldBitmap,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(frozenOldBitmap.width, frozenOldBitmap.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(dstW, dstH),
        )
    }
}

/**
 * Wraps the reader page stage (INSIDE `.glassBackdrop(activeReaderBackdrop)`) so paper color
 * changes execute a zero-flash left-to-right page-uncover wipe that also refracts live through
 * the floating Liquid Glass 「阅读版式」 sheet and bottom dock.
 */
internal fun Modifier.readerPaperWipeStage(
    state: ReaderPaperWipeState?,
): Modifier {
    if (state == null) return this
    return this.drawWithContent {
        // Observe captureRequestSeq so every new capture request schedules a draw pass immediately
        @Suppress("UNUSED_VARIABLE")
        val seq = state.captureRequestSeq
        val captureSignal = state.pendingCaptureSignal
        if (captureSignal != null && !captureSignal.isCompleted) {
            val wPx = size.width.roundToInt()
            val hPx = size.height.roundToInt()
            if (wPx > 0 && hPx > 0) {
                val activeBmp = if (state.isOverlayActive) state.frozenOldBitmap else null
                val activeProgress = state.wipeProgress
                val recorded = runCatching {
                    state.captureLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                    state.captureLayer.record(size = IntSize(wPx, hPx)) {
                        this@drawWithContent.drawContent()
                        if (activeBmp != null && activeProgress < 0.999f) {
                            drawReaderPaperWipeOverlay(
                                frozenOldBitmap = activeBmp,
                                progress = activeProgress,
                            )
                        }
                    }
                    true
                }.getOrDefault(false)
                if (recorded) {
                    drawLayer(state.captureLayer)
                    captureSignal.complete(Unit)
                    return@drawWithContent
                }
            }
            // Fallback when size is empty or headless recording fails
            drawContent()
            captureSignal.complete(Unit)
            return@drawWithContent
        }

        // Normal live NEW page draw
        drawContent()

        val oldBmp = state.frozenOldBitmap
        if (state.isOverlayActive && oldBmp != null) {
            val progress = state.wipeProgress
            if (progress < 0.999f) {
                drawReaderPaperWipeOverlay(
                    frozenOldBitmap = oldBmp,
                    progress = progress,
                )
            }
        }
    }
}
