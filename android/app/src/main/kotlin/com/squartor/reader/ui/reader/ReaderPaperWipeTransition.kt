package com.squartor.reader.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReaderPalette
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal const val READER_PAPER_WIPE_DURATION_MS = 420
internal val ReaderPaperWipeEasing = CubicBezierEasing(0.28f, 0.84f, 0.32f, 1.0f)

private object SharedReaderPaperPixelCopyHandler {
    private val thread by lazy {
        HandlerThread("ReaderPaperPixelCopy").apply {
            isDaemon = true
            start()
        }
    }
    val handler: Handler by lazy { Handler(thread.looper) }
}

/**
 * Pure geometry specification for one frame of the paper-turn color wipe:
 * - Default (`fromRight = false`): left `[0, seamX]` reveals live NEW paper, right `[seamX, widthPx]` holds OLD.
 * - Right-to-left (`fromRight = true`, e.g. right-edge `日夜纸张自动联动` toggle): right `[seamX, widthPx]`
 *   reveals live NEW paper first (`seamX = widthPx * (1 - p)`), left `[0, seamX]` holds frozen OLD.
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
    fromRight: Boolean = false,
): ReaderPaperWipeVisualFrame {
    val safeW = widthPx.coerceAtLeast(0f)
    val p = progress.coerceIn(0f, 1f)
    return if (fromRight) {
        val seamX = safeW * (1f - p)
        ReaderPaperWipeVisualFrame(
            progress = p,
            seamX = seamX,
            oldRegionLeftPx = 0f,
            oldRegionWidthPx = seamX.coerceAtLeast(0f),
        )
    } else {
        val seamX = safeW * p
        ReaderPaperWipeVisualFrame(
            progress = p,
            seamX = seamX,
            oldRegionLeftPx = seamX,
            oldRegionWidthPx = (safeW - seamX).coerceAtLeast(0f),
        )
    }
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
        solidCard = lerpColor(light.solidCard, dark.solidCard, t),
        solidHairline = lerpColor(light.solidHairline, dark.solidHairline, t),
        solidOrb = lerpColor(light.solidOrb, dark.solidOrb, t),
        solidTrack = lerpColor(light.solidTrack, dark.solidTrack, t),
        solidActiveThumb = lerpColor(light.solidActiveThumb, dark.solidActiveThumb, t),
        solidSelectedFill = lerpColor(light.solidSelectedFill, dark.solidSelectedFill, t),
        solidSelectedInk = lerpColor(light.solidSelectedInk, dark.solidSelectedInk, t),
        solidSelectedMutedInk = lerpColor(light.solidSelectedMutedInk, dark.solidSelectedMutedInk, t),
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

    internal var wipeFromRight: Boolean by mutableStateOf(false)
        private set

    private val progressAnim = Animatable(1f)
    private var transitionToken: Int = 0
    private var transitionJob: Job? = null
    private var latestRequestedPaper: ReaderPalette = initialPaper
    private var reusablePixelCopyBitmap: Bitmap? = null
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
        wipeFromRight = false
        frozenOldBitmap = null
        previousPaper = target
        displayedPaper = target
        scope.launch { progressAnim.snapTo(1f) }
        releaseIdleLayer()
    }

    private suspend fun captureViaPixelCopy(): ImageBitmap? {
        if (isRobolectric) return null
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
                        SharedReaderPaperPixelCopyHandler.handler,
                    )
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    fun requestTransitionTo(
        target: ReaderPalette,
        isClosing: Boolean,
        fromRight: Boolean = false,
    ) {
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
            wipeFromRight = fromRight
            frozenOldBitmap = capturedBitmap
            isOverlayActive = true
            displayedPaper = target

            try {
                // Allow 1 frame (~7ms at 144Hz) for the live NEW page, readerBackdrop, and Aa Liquid Glass
                // sheet to commit cleanly underneath before revealing the wipe seam at locked 120/144fps.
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
                    wipeFromRight = false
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
    autoNightPaper: Boolean = false,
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
    val lastAutoNightPaperRef = remember(state) { booleanArrayOf(autoNightPaper) }
    LaunchedEffect(state, targetPaper, isClosing, autoNightPaper) {
        val toggledAutoNight = lastAutoNightPaperRef[0] != autoNightPaper
        lastAutoNightPaperRef[0] = autoNightPaper
        state.requestTransitionTo(
            target = targetPaper,
            isClosing = isClosing,
            fromRight = toggledAutoNight,
        )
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
    fromRight: Boolean = false,
) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return
    val frame = computeReaderPaperWipeVisualFrame(
        progress = progress,
        widthPx = w,
        fromRight = fromRight,
    )
    if (frame.oldRegionWidthPx <= 0.5f) return

    val dstW = w.roundToInt().coerceAtLeast(1)
    val dstH = h.roundToInt().coerceAtLeast(1)
    clipRect(
        left = frame.oldRegionLeftPx,
        top = 0f,
        right = frame.oldRegionLeftPx + frame.oldRegionWidthPx,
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
                                fromRight = state.wipeFromRight,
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
                    fromRight = state.wipeFromRight,
                )
            }
        }
    }
}
