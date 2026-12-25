package com.squartor.reader

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.reader.AudiobookHostBridge
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.sqrt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Converts a software-backed [ImageBitmap] (returned by `GraphicsLayer.toImageBitmap()`) into a
 * GPU-resident `Bitmap.Config.HARDWARE` texture off the UI thread while idle (API 28+), so Close
 * Frame 0 binds the texture with 0ms CPU->GPU upload and 0ms mipmap allocation.
 */
internal suspend fun ImageBitmap.toPreUploadedHardwareOrSelf(): ImageBitmap {
    return withContext(Dispatchers.Default) {
        runCatching {
            val src = this@toPreUploadedHardwareOrSelf.asAndroidBitmap()
            if (src.config == Bitmap.Config.HARDWARE) {
                this@toPreUploadedHardwareOrSelf
            } else {
                src.copy(Bitmap.Config.HARDWARE, false)?.asImageBitmap()
                    ?: this@toPreUploadedHardwareOrSelf
            }
        }.getOrElse { this@toPreUploadedHardwareOrSelf }
    }
}

/**
 * Lock-free process-wide user interaction & quiet-window gate fed at microsecond 0 from
 * `MainActivity.dispatchTouchEvent`. Every background GPU readback (`IdleGpuPromoteGate`),
 * off-screen tab prebake, halftone plate bake, cover decode chunk, and hidden back-face mount
 * checks this gate so the user's very first tap after cold start owns 100% of Main Thread,
 * RenderThread, and Adreno GPU with zero mid-gesture stalls.
 */
internal object AppInteractionQuietGate {
    private val isRobolectric: Boolean by lazy {
        "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)
    }
    private val pointerDown = java.util.concurrent.atomic.AtomicBoolean(false)
    private val quietUntilUptimeMs = java.util.concurrent.atomic.AtomicLong(0L)

    fun extendQuietWindowMs(durationMs: Long) {
        if (durationMs <= 0L) return
        val target = android.os.SystemClock.uptimeMillis() + durationMs
        while (true) {
            val cur = quietUntilUptimeMs.get()
            if (cur >= target) break
            if (quietUntilUptimeMs.compareAndSet(cur, target)) break
        }
    }

    fun notifyTouchEvent(ev: android.view.MotionEvent?) {
        if (ev == null) return
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN,
            android.view.MotionEvent.ACTION_POINTER_DOWN,
            -> {
                pointerDown.set(true)
                extendQuietWindowMs(850L)
                com.squartor.reader.ui.reader.MangaHardwareEnhancer.notifyUserTouchState(true)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                extendQuietWindowMs(650L)
            }
            android.view.MotionEvent.ACTION_UP,
            android.view.MotionEvent.ACTION_CANCEL,
            -> {
                pointerDown.set(false)
                extendQuietWindowMs(750L)
                com.squartor.reader.ui.reader.MangaHardwareEnhancer.notifyUserTouchState(false)
            }
        }
    }

    fun isInteractionBusy(): Boolean {
        if (isRobolectric) return false
        if (pointerDown.get()) return true
        return android.os.SystemClock.uptimeMillis() < quietUntilUptimeMs.get()
    }

    suspend fun awaitQuiet(
        pollIntervalMs: Long = 80L,
        extraReady: () -> Boolean = { true },
    ) {
        if (isRobolectric) return
        while (isInteractionBusy() || !extraReady()) {
            kotlinx.coroutines.delay(pollIntervalMs)
        }
    }

    /**
     * Suspends while [stillValid] remains true and [isInteractionBusy] is true, aborting
     * immediately the moment [stillValid] turns false (e.g. quick Back / scroll). Used before
     * off-flight `IdleGpuPromoteGate.withLockYieldingFrame` calls so promotions triggered within
     * the 750ms post-tap quiet window wait cleanly and succeed instead of silently returning null.
     */
    suspend fun awaitQuietWhile(
        pollIntervalMs: Long = 60L,
        stillValid: () -> Boolean,
    ): Boolean {
        if (isRobolectric) return stillValid()
        while (stillValid() && isInteractionBusy()) {
            kotlinx.coroutines.delay(pollIntervalMs)
        }
        return stillValid() && !isInteractionBusy()
    }

    internal fun resetForTest() {
        pointerDown.set(false)
        quietUntilUptimeMs.set(0L)
    }
}

/**
 * Process-wide idle gate serializing off-flight `GraphicsLayer.toImageBitmap()` GPU->CPU readbacks
 * across Home, Detail, Bottom PreBlur, Flip Cache, and Tabs so two captures NEVER pile onto HWUI's
 * singleton `RenderThread` simultaneously, and yielding 1 VSync after each capture so interactive
 * gestures always win the next frame immediately.
 */
internal object IdleGpuPromoteGate {
    private val mutex = Mutex()

    suspend fun <T> withLockYieldingFrame(
        stillIdle: () -> Boolean,
        block: suspend () -> T?,
    ): T? {
        if (AppInteractionQuietGate.isInteractionBusy() || !stillIdle()) return null
        return mutex.withLock {
            if (AppInteractionQuietGate.isInteractionBusy() || !stillIdle()) return@withLock null
            val res = block()
            androidx.compose.runtime.withFrameNanos { }
            res
        }
    }
}

@Stable
internal class RetiringHeroFlight(
    val flightId: Long,
    val book: BookEntry,
    val originTabIndex: Int,
    val startRect: Rect,
    val startCornerPx: Float,
    val slotKind: HeroLandingSlotKind,
    val paperBgColor: Color,
    val expandX: Animatable<Float, AnimationVector1D>,
    val expandY: Animatable<Float, AnimationVector1D>,
    val backdropDepth: Animatable<Float, AnimationVector1D>,
    val coverAlpha: Animatable<Float, AnimationVector1D>,
) {
    var animJob: Job? = null
}

private data class PendingRetiringHeroReclaim(
    val bookId: String,
    val expandX: Float,
    val expandY: Float,
    val backdropDepth: Float,
    val velX: Float,
    val velY: Float,
    val velDepth: Float,
)

/**
 * Transient jump position for annotation preview sessions: opens the reader directly at the
 * annotation's chapter/page without overwriting the book's saved progress or `已读完` state.
 */
internal data class AnnotationJumpTarget(
    val bookId: String,
    val chapterIndex: Int,
    val page: Int,
    val pageCount: Int,
    val charOffset: Int = -1,
)

internal data class CloudDownloadLaunchContext(
    val tab: Int,
    val seriesOpen: Boolean,
    val statsDetailOpen: Boolean,
    val importOpen: Boolean,
    val recentReadingOpen: Boolean,
    val comicUpdatesOpen: Boolean,
    val searchFaceOpen: Boolean,
    val annotZoomOpen: Boolean,
)

/**
 * Decides whether a cloud-only book that just finished downloading should still auto-open the Reader:
 * - Suppresses auto-open if the app left foreground, another Reader/Detail/modal/multi-select opened,
 *   or the user exited the Series sheet / switched tabs / navigated away from the originating view.
 * - For scrollable book lists (Shelf, Series sheet, Recent Reading, Comic Updates), requires the
 *   book's live attached cover rect to still intersect the visible viewport (screen & optional clip
 *   viewport such as the Series sheet) by at least 20% of its extent (capped at 24px).
 */
internal fun shouldAutoOpenHydratedCloudBook(
    origin: CloudDownloadLaunchContext,
    current: CloudDownloadLaunchContext,
    isAppForegroundResumed: Boolean,
    hasActiveReaderOrRetained: Boolean,
    hasActiveDetailOverlay: Boolean,
    isSelectionModeActive: Boolean,
    isSettingsSubPageOpen: Boolean,
    liveBookRect: Rect?,
    clipViewportRect: Rect?,
    screenWidthPx: Float,
    screenHeightPx: Float,
): Boolean {
    if (!isAppForegroundResumed ||
        hasActiveReaderOrRetained ||
        hasActiveDetailOverlay ||
        isSelectionModeActive ||
        isSettingsSubPageOpen
    ) {
        return false
    }
    if (origin != current) return false

    val requiresLiveViewportVisibility = origin.tab == 1 ||
        origin.recentReadingOpen ||
        origin.comicUpdatesOpen
    if (!requiresLiveViewportVisibility) return true

    val rect = liveBookRect?.takeIf { it.width >= 8f && it.height >= 8f } ?: return false
    if (screenWidthPx <= 0f || screenHeightPx <= 0f) return false

    val screenRect = Rect(0f, 0f, screenWidthPx, screenHeightPx)
    val effectiveViewport = if (clipViewportRect != null && clipViewportRect.width >= 8f && clipViewportRect.height >= 8f) {
        val left = maxOf(screenRect.left, clipViewportRect.left)
        val top = maxOf(screenRect.top, clipViewportRect.top)
        val right = minOf(screenRect.right, clipViewportRect.right)
        val bottom = minOf(screenRect.bottom, clipViewportRect.bottom)
        if (right <= left || bottom <= top) return false
        Rect(left, top, right, bottom)
    } else {
        screenRect
    }

    val overlapW = minOf(rect.right, effectiveViewport.right) - maxOf(rect.left, effectiveViewport.left)
    val overlapH = minOf(rect.bottom, effectiveViewport.bottom) - maxOf(rect.top, effectiveViewport.top)
    val minVisibleW = minOf(rect.width * 0.2f, 64f).coerceAtLeast(1f)
    val minVisibleH = minOf(rect.height * 0.2f, 64f).coerceAtLeast(1f)
    return overlapW >= minVisibleW && overlapH >= minVisibleH
}

/**
 * Centralized Reader lifecycle, Hero 3-axis spring flight, Shelf-series double-back retargeting,
 * parallel retiring Hero flight pool, and Audiobook host bridge state holder.
 */
@Stable
internal class MainReaderHeroState(
    val activeReaderBookIdState: MutableState<String?>,
    val retainedReaderBookIdState: MutableState<String?>,
    val launchSourceRectState: MutableState<Rect?>,
    val launchSlotKindState: MutableState<HeroLandingSlotKind>,
    val launchAnnotationSpecState: MutableState<AnnotationHeroCardSpec?>,
    val launchAnnotationJumpTargetState: MutableState<AnnotationJumpTarget?>,
    val launchedChapterOverrideState: MutableState<Pair<String, Int>?>,
    val openSessionNonceState: MutableIntState,
    val parentDetailLaunchId: MutableLongState,
    val launchOriginTabState: MutableIntState,
    val launchRestingSlotAlphaState: MutableFloatState,
    val retiringHeroFlights: SnapshotStateList<RetiringHeroFlight>,
    val shelfBookBoundsResolverState: MutableState<((String) -> Rect?)?>,
    val shelfIsGrid3State: MutableState<Boolean>,
    val shelfClosingAlphaResolverState: MutableState<((String) -> Float)?>,
    val shelfSlotRestingAlphaResolverState: MutableState<((String) -> Float)?>,
    val shelfClipBoundsResolverState: MutableState<((String) -> Rect?)?>,
    val shelfSeriesLeadBookResolverState: MutableState<((String) -> BookEntry?)?>,
    val launchedFromSeriesSheetState: MutableState<Boolean>,
    val launchedFromAnnotationZoomState: MutableState<Boolean>,
    val launchAnnotationWallSourceRectState: MutableState<Rect?>,
    val heroExpandX: Animatable<Float, AnimationVector1D>,
    val heroExpandY: Animatable<Float, AnimationVector1D>,
    val heroBackdropDepth: Animatable<Float, AnimationVector1D>,
    val readerContentReveal: Animatable<Float, AnimationVector1D>,
    val doubleBackRetargetAnim: Animatable<Float, AnimationVector1D>,
    val heroOffscreenCloseAlpha: Animatable<Float, AnimationVector1D>,
    val readerExpandSettledState: MutableState<Boolean>,
    val readerFirstContentReadyState: MutableState<Boolean>,
    val heroMountReaderState: MutableState<Boolean>,
    val suppressCloseHeroOnceState: MutableState<Boolean>,
    val isFadeClosingToDetailState: MutableState<Boolean>,
    val readerActiveState: State<Boolean>,
    val heroSlotAlphaProvider: (String) -> Float,
    val heroAnnotationSlotAlphaProvider: (String) -> Float,
    val registerPendingAnnotationHeroSpec: (AnnotationHeroCardSpec?) -> Unit,
    val stableOpenBookFromTracker: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    val stableOpenBook: (BookEntry) -> Unit,
    val stableOpenAnnotation: (BookEntry, Int, Int, Rect?) -> Unit,
    val audiobookSourceCapsuleAlphaState: MutableFloatState,
    val audiobookExpandProgressState: MutableFloatState,
    val audiobookAnchorCoverBoundsState: MutableState<Rect?>,
    val activeReaderBackdropState: MutableState<GlassBackdrop?>,
    val activeReaderPaperDarkState: MutableState<Boolean>,
    val audiobookHostBridge: AudiobookHostBridge,
)

@Composable
internal fun rememberMainReaderHeroCoordinator(
    viewModel: AppViewModel,
    view: View,
    books: List<BookEntry>,
    style: ReadingStyle,
    isLight: Boolean,
    chromeState: MainChromeAndDockState,
): MainReaderHeroState {
    val activeReaderBookIdState = rememberSaveable { mutableStateOf<String?>(null) }
    val retainedReaderBookIdState = rememberSaveable { mutableStateOf<String?>(null) }

    val launchSourceRectState = remember { mutableStateOf<Rect?>(null) }
    val launchSlotKindState = remember { mutableStateOf(HeroLandingSlotKind.Other) }
    val launchAnnotationSpecState = remember { mutableStateOf<AnnotationHeroCardSpec?>(null) }
    val launchAnnotationJumpTargetState = remember { mutableStateOf<AnnotationJumpTarget?>(null) }
    val launchedChapterOverrideState = remember { mutableStateOf<Pair<String, Int>?>(null) }
    val openSessionNonceState = remember { mutableIntStateOf(0) }
    val parentDetailLaunchId = remember { mutableLongStateOf(0L) }
    val pendingAnnotationSpecRef = remember { arrayOfNulls<AnnotationHeroCardSpec>(1) }
    val launchOriginTabState = remember { mutableIntStateOf(chromeState.selectedTabState.intValue) }
    val launchRestingSlotAlphaState = remember { mutableFloatStateOf(1f) }
    val suppressCloseHeroOnceState = remember { mutableStateOf(false) }
    val isFadeClosingToDetailState = remember { mutableStateOf(false) }
    val retiringHeroFlights = remember { mutableStateListOf<RetiringHeroFlight>() }
    val retiringFlightIdSeq = remember { longArrayOf(0L) }
    val coordinatorScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val coordinatorHostView = androidx.compose.ui.platform.LocalView.current
    val coordinatorLifecycleOwner = LocalLifecycleOwner.current
    val latestBooks by rememberUpdatedState(books)
    val latestStyle by rememberUpdatedState(style)
    val shelfBookBoundsResolverState = remember { mutableStateOf<((String) -> Rect?)?>(null) }
    val shelfIsGrid3State = remember { mutableStateOf(false) }
    val shelfClosingAlphaResolverState = remember { mutableStateOf<((String) -> Float)?>(null) }
    val shelfSlotRestingAlphaResolverState = remember { mutableStateOf<((String) -> Float)?>(null) }
    val shelfClipBoundsResolverState = remember { mutableStateOf<((String) -> Rect?)?>(null) }
    val shelfSeriesLeadBookResolverState = remember { mutableStateOf<((String) -> BookEntry?)?>(null) }
    val launchedFromSeriesSheetState = remember { mutableStateOf(false) }
    val launchedFromAnnotationZoomState = remember { mutableStateOf(false) }
    val launchAnnotationWallSourceRectState = remember { mutableStateOf<Rect?>(null) }
    val lastTrackedBookIdRef = remember { arrayOf<String?>(null) }
    val lastTrackedTimeMsRef = remember { longArrayOf(0L) }

    val initialHasActiveBook = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
        activeReaderBookIdState.value != null
    }
    val heroExpandX = remember { Animatable(if (initialHasActiveBook) 1f else 0f) }
    val heroExpandY = remember { Animatable(if (initialHasActiveBook) 1f else 0f) }
    val heroBackdropDepth = remember { Animatable(if (initialHasActiveBook) 1f else 0f) }
    val readerContentReveal = remember { Animatable(if (initialHasActiveBook) 1f else 0f) }
    val doubleBackRetargetAnim = remember { Animatable(0f) }
    val heroOffscreenCloseAlpha = remember { Animatable(1f) }
    val readerExpandSettledState = remember { mutableStateOf(initialHasActiveBook) }
    val readerFirstContentReadyState = remember { mutableStateOf(initialHasActiveBook) }
    val heroMountReaderState = remember { mutableStateOf(initialHasActiveBook) }
    val lastAnimatedReaderBookIdRef = remember {
        arrayOf(androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { activeReaderBookIdState.value })
    }
    val pendingRetiringReclaimRef = remember { arrayOfNulls<PendingRetiringHeroReclaim>(1) }

    val selectedTabState = chromeState.selectedTabState
    val showStatsDetailState = chromeState.showStatsDetailState
    val showImportPageState = chromeState.showImportPageState
    val shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState

    fun spawnRetiringHeroFlight(
        closingBookId: String,
        sourceRect: Rect?,
        slotKind: HeroLandingSlotKind,
        originTab: Int,
        initialX: Float,
        initialY: Float,
        initialDepth: Float,
    ): Boolean {
        val validRect = sourceRect?.takeIf { it.width >= 8f && it.height >= 8f } ?: return false
        if (initialX <= HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD &&
            initialY <= HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD &&
            initialDepth <= HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD
        ) {
            return false
        }
        val book = latestBooks.firstOrNull { it.id == closingBookId }
            ?: viewModel.transientOnlineBook.value?.takeIf { it.id == closingBookId }
            ?: viewModel.recentTransientBooks.value.firstOrNull { it.id == closingBookId }
            ?: return false
        // Cancel any pre-existing retiring flight for the same book so a book never flies twice.
        val dupIter = retiringHeroFlights.iterator()
        while (dupIter.hasNext()) {
            val existing = dupIter.next()
            if (existing.book.id == closingBookId) {
                existing.animJob?.cancel()
                dupIter.remove()
            }
        }
        val bookIsManga = book.format == com.squartor.reader.model.BookFormat.pdf ||
            com.squartor.reader.data.BookMangaDetector.isMangaBook(book)
        val effectiveStyle = latestStyle.effectiveStyleForMedia(
            isManga = bookIsManga,
            override = book.readingOverride,
        )
        val paperBgColor = if (effectiveStyle.readerBackground == ReaderBackgroundId.theme) {
            resolveThemeReaderPalette(effectiveStyle.resolvePalette(isLight = isLight)).background
        } else {
            val base = effectiveStyle.readerPalette
            if (effectiveStyle.autoNightPaper && !isLight) {
                when (base.id) {
                    ReaderBackgroundId.paper -> readerPalettes[ReaderBackgroundId.warm]?.background ?: base.background
                    ReaderBackgroundId.green -> readerPalettes[ReaderBackgroundId.black]?.background ?: base.background
                    else -> base.background
                }
            } else {
                base.background
            }
        }
        val startCornerPx = HeroMotionSpec.resolveHeroStartCornerPx(slotKind, validRect, density)
        val flightId = ++retiringFlightIdSeq[0]
        val flight = RetiringHeroFlight(
            flightId = flightId,
            book = book,
            originTabIndex = originTab,
            startRect = validRect,
            startCornerPx = startCornerPx,
            slotKind = slotKind,
            paperBgColor = paperBgColor,
            expandX = Animatable(initialX.coerceIn(0f, 1f)),
            expandY = Animatable(initialY.coerceIn(0f, 1f)),
            backdropDepth = Animatable(initialDepth.coerceIn(0f, 1f)),
            coverAlpha = Animatable(1f),
        )
        val evicted = HeroMotionSpec.addWithMaxCap(
            list = retiringHeroFlights,
            item = flight,
            maxCap = HeroMotionSpec.MAX_RETIRING_HERO_FLIGHTS,
        )
        for (old in evicted) {
            old.animJob?.cancel()
        }
        flight.animJob = coordinatorScope.launch {
            try {
                coroutineScope {
                    launch {
                        flight.expandX.animateTo(
                            targetValue = 0f,
                            initialVelocity = HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY,
                            animationSpec = spring(
                                dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                                visibilityThreshold = HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
                    launch {
                        flight.expandY.animateTo(
                            targetValue = 0f,
                            initialVelocity = HeroMotionSpec.CLOSE_Y_INITIAL_VELOCITY,
                            animationSpec = spring(
                                dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                stiffness = HeroMotionSpec.CLOSE_Y_STIFFNESS,
                                visibilityThreshold = HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
                    launch {
                        flight.backdropDepth.animateTo(
                            targetValue = 0f,
                            initialVelocity = HeroMotionSpec.CLOSE_BACKDROP_INITIAL_VELOCITY,
                            animationSpec = spring(
                                dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                stiffness = HeroMotionSpec.CLOSE_BACKDROP_STIFFNESS,
                                visibilityThreshold = HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
                }
            } finally {
                retiringHeroFlights.remove(flight)
            }
        }
        return true
    }

    LaunchedEffect(activeReaderBookIdState) {
        snapshotFlow { activeReaderBookIdState.value }.collectLatest { currentActiveReaderBookId ->
        if (currentActiveReaderBookId != null) {
            val reclaimed = pendingRetiringReclaimRef[0]?.takeIf { it.bookId == currentActiveReaderBookId }
            pendingRetiringReclaimRef[0] = null
            val isReopeningSameClosingBook = reclaimed == null &&
                lastAnimatedReaderBookIdRef[0] == currentActiveReaderBookId &&
                (heroExpandX.value > 0.002f || heroExpandY.value > 0.002f)
            lastAnimatedReaderBookIdRef[0] = currentActiveReaderBookId
            retainedReaderBookIdState.value = currentActiveReaderBookId
            readerExpandSettledState.value = false
            readerFirstContentReadyState.value = false
            heroMountReaderState.value = false
            doubleBackRetargetAnim.snapTo(0f)
            heroOffscreenCloseAlpha.snapTo(1f)
            if (reclaimed != null) {
                heroExpandX.snapTo(reclaimed.expandX)
                heroExpandY.snapTo(reclaimed.expandY)
                heroBackdropDepth.snapTo(reclaimed.backdropDepth)
            } else if (!isReopeningSameClosingBook) {
                heroExpandX.snapTo(0f)
                heroExpandY.snapTo(0f)
                heroBackdropDepth.snapTo(0f)
            }
            val openVelX = if (reclaimed != null) maxOf(reclaimed.velX, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY) else HeroMotionSpec.OPEN_X_INITIAL_VELOCITY
            val openVelY = if (reclaimed != null) maxOf(reclaimed.velY, HeroMotionSpec.OPEN_Y_INITIAL_VELOCITY) else HeroMotionSpec.OPEN_Y_INITIAL_VELOCITY
            val openVelDepth = if (reclaimed != null) maxOf(reclaimed.velDepth, HeroMotionSpec.OPEN_BACKDROP_INITIAL_VELOCITY) else HeroMotionSpec.OPEN_BACKDROP_INITIAL_VELOCITY
            val validLaunchRect = launchSourceRectState.value?.takeIf { it.width >= 8f && it.height >= 8f }
            val hasHeroCover = validLaunchRect != null
            if (!hasHeroCover) {
                heroMountReaderState.value = true
                readerContentReveal.snapTo(1f)
            } else {
                readerContentReveal.snapTo(0f)
            }
            coroutineScope {
                launch {
                    heroExpandX.animateTo(
                        targetValue = 1f,
                        initialVelocity = openVelX,
                        animationSpec = spring(
                            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                            stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                        ),
                    )
                }
                launch {
                    heroExpandY.animateTo(
                        targetValue = 1f,
                        initialVelocity = openVelY,
                        animationSpec = spring(
                            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                            stiffness = HeroMotionSpec.OPEN_Y_STIFFNESS,
                            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                        ),
                    )
                }
                launch {
                    heroBackdropDepth.animateTo(
                        targetValue = 1f,
                        initialVelocity = openVelDepth,
                        animationSpec = spring(
                            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                            stiffness = HeroMotionSpec.OPEN_BACKDROP_STIFFNESS,
                            visibilityThreshold = HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD,
                        ),
                    )
                }
                if (hasHeroCover) {
                    launch {
                        delay(HeroMotionSpec.OPEN_MOUNT_READER_DELAY_MS)
                        heroMountReaderState.value = true
                    }
                    launch {
                        delay(HeroMotionSpec.REVEAL_BURST_HOLD_MS)
                        withTimeoutOrNull(HeroMotionSpec.REVEAL_READY_TIMEOUT_MS) {
                            snapshotFlow { readerFirstContentReadyState.value }.first { it }
                        }
                        readerContentReveal.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = HeroMotionSpec.REVEAL_FADE_DURATION_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    }
                }
            }
            readerExpandSettledState.value = true
            if (!hasHeroCover && readerContentReveal.value < 1f) {
                readerContentReveal.snapTo(1f)
            }
        } else {
            readerExpandSettledState.value = false
            if (suppressCloseHeroOnceState.value) {
                // Tag Search launched from z=88f Reader Detail overlay: Detail overlay itself performs the single
                // smooth fade-out on top, so snap Reader cleanly off underneath with ZERO double-fade bleed-through!
                suppressCloseHeroOnceState.value = false
                isFadeClosingToDetailState.value = false
                readerContentReveal.snapTo(0f)
                heroExpandX.snapTo(0f)
                heroExpandY.snapTo(0f)
                heroBackdropDepth.snapTo(0f)
                retainedReaderBookIdState.value = null
                launchSourceRectState.value = null
                launchSlotKindState.value = HeroLandingSlotKind.Other
                launchAnnotationSpecState.value = null
                launchAnnotationJumpTargetState.value = null
                launchedChapterOverrideState.value = null
                pendingAnnotationSpecRef[0] = null
                launchedFromSeriesSheetState.value = false
                launchedFromAnnotationZoomState.value = false
                launchAnnotationWallSourceRectState.value = null
                readerFirstContentReadyState.value = false
                heroMountReaderState.value = false
                doubleBackRetargetAnim.snapTo(0f)
                return@collectLatest
            }
            val closingId = retainedReaderBookIdState.value
            val isComicChapterTileLaunch = launchSlotKindState.value == HeroLandingSlotKind.AnnotationCard &&
                launchAnnotationSpecState.value?.key?.startsWith("comic_chapter_") == true
            if (isComicChapterTileLaunch && closingId != null) {
                // Plan 1: Dynamically retarget comic chapter-tile close animation to the user's current
                // chapter tile (e.g. entered ch 96, exited ch 106). Always check live pendingBookPatches
                // and launchedChapterOverrideState BEFORE stale latestBooks so quick open+exit or in-reader
                // TOC jumps resolve the exact live chapter pill instead of dropping the close morph!
                val pendingChIdx = viewModel.peekPendingBookProgress(closingId)?.chapterIndex
                    ?: chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value[closingId]
                val overrideChIdx = launchedChapterOverrideState.value?.takeIf { it.first == closingId }?.second
                val closingBook = latestBooks.firstOrNull { it.id == closingId }
                    ?: viewModel.transientOnlineBook.value?.takeIf { it.id == closingId }
                    ?: chromeState.homeSearchFlipHost.recentTransientBooksState.value.firstOrNull { it.id == closingId }
                val closingChIdx = pendingChIdx ?: overrideChIdx ?: closingBook?.currentChapterIndex ?: -1
                if (closingChIdx >= 0) {
                    val curOverlay = chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value
                    if (curOverlay[closingId] != closingChIdx) {
                        chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value =
                            curOverlay + (closingId to closingChIdx)
                    }
                }
                val retarget = chromeState.homeSearchFlipHost.resolveLiveDetailChapterCloseTarget
                    ?.invoke(closingId, closingChIdx)
                if (retarget != null) {
                    launchSourceRectState.value = retarget.first
                    launchAnnotationSpecState.value = retarget.second
                } else {
                    val launchedSameChapter = closingChIdx >= 0 &&
                        launchAnnotationSpecState.value?.key?.endsWith("_$closingChIdx") == true &&
                        launchSourceRectState.value != null
                    if (!launchedSameChapter) {
                        isFadeClosingToDetailState.value = true
                        launchSourceRectState.value = null
                        launchSlotKindState.value = HeroLandingSlotKind.Other
                        launchAnnotationSpecState.value = null
                    }
                }
            }
            val isOnlineComicDetailOpen =
                chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                    chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
            val liveClosingRect = if (
                closingId != null &&
                chromeState.homeSearchFlipHost.isScrollableBookListActive(selectedTabState.intValue) &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                !isOnlineComicDetailOpen
            ) {
                chromeState.homeSearchFlipHost.resolveActiveBookBounds(
                    bookId = closingId,
                    selectedTab = selectedTabState.intValue,
                    fallbackShelfResolver = shelfBookBoundsResolverState.value,
                )
            } else {
                null
            }
            if (liveClosingRect != null) {
                launchSourceRectState.value = liveClosingRect
            }
            val validClosingRect = (liveClosingRect ?: launchSourceRectState.value)?.takeIf { it.width >= 8f && it.height >= 8f }
            val hasHeroCover = !isFadeClosingToDetailState.value && validClosingRect != null && closingId != null
            if (heroExpandX.value > 0.002f || heroExpandY.value > 0.002f || heroBackdropDepth.value > 0.002f) {
                val acceleratedSeriesClose = launchedFromSeriesSheetState.value &&
                    selectedTabState.intValue == 1 &&
                    !shelfSeriesSheetOpenState.value
                val doubleBackFlow = snapshotFlow {
                    (launchedFromSeriesSheetState.value && selectedTabState.intValue == 1 && !shelfSeriesSheetOpenState.value) ||
                        (launchedFromAnnotationZoomState.value && !chromeState.sharedTopChromeHost.tab2AnnotationsZoomOpen)
                }.distinctUntilChanged()
                // 非系列书关书途中用户又展开了系列弹窗：不再对飞行中的 Hero 硬 snapTo(0)（封面凭空消失），
                // 而是复用系列加速收口弹簧（保持速度连续）让 Hero 尽快平滑归槽；仅加速弹簧，不触发 doubleBackRetargetAnim。
                // 标注二连返回不套用书架高刚度加速，而是复用 Ios26ZoomSpec.popCloseSpringSpec 保持与正常缩回一致的手感曲线。
                val fastCloseFlow = snapshotFlow {
                    (launchedFromSeriesSheetState.value && selectedTabState.intValue == 1 && !shelfSeriesSheetOpenState.value) ||
                        (!launchedFromSeriesSheetState.value && shelfSeriesSheetOpenState.value)
                }.distinctUntilChanged()
                suspend fun runTrackedCloseSpring(
                    anim: Animatable<Float, *>,
                    normalStiffness: Float,
                    normalInitialVel: Float,
                    threshold: Float,
                ) {
                    val done = CompletableDeferred<Unit>()
                    coroutineScope {
                        val watcher = launch {
                            fastCloseFlow.collectLatest { fast ->
                                if (anim.value > 0.0005f) {
                                    val targetStiff = if (fast) HeroMotionSpec.SERIES_ACCEL_CLOSE_STIFFNESS else normalStiffness
                                    val safeMinVel = -(sqrt(targetStiff) * anim.value.coerceIn(0f, 1f))
                                    val carried = anim.velocity
                                    val startVel = if (carried < -0.5f) {
                                        carried.coerceAtLeast(safeMinVel)
                                    } else {
                                        minOf(0f, maxOf(normalInitialVel, safeMinVel * 0.95f))
                                    }
                                    anim.animateTo(
                                        targetValue = 0f,
                                        initialVelocity = startVel,
                                        animationSpec = spring(
                                            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                            stiffness = targetStiff,
                                            visibilityThreshold = threshold,
                                        ),
                                    )
                                }
                                done.complete(Unit)
                            }
                        }
                        done.await()
                        watcher.cancel()
                    }
                }
                if (isFadeClosingToDetailState.value) {
                    coroutineScope {
                        launch {
                            if (readerContentReveal.value > 0.01f) {
                                readerContentReveal.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                                )
                            } else {
                                readerContentReveal.snapTo(0f)
                            }
                        }
                        launch {
                            heroBackdropDepth.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                    heroExpandX.snapTo(0f)
                    heroExpandY.snapTo(0f)
                    isFadeClosingToDetailState.value = false
                } else if (hasHeroCover) {
                    var cancelledSettledSeriesTail = false
                    var handoffShelfEarly = false
                    var handoffShelfOffscreen = false
                    val trackShelfScrollHandoff = chromeState.homeSearchFlipHost.isScrollableBookListActive(selectedTabState.intValue) &&
                        !launchedFromSeriesSheetState.value &&
                        !launchedFromAnnotationZoomState.value &&
                        !isOnlineComicDetailOpen &&
                        !showStatsDetailState.value &&
                        !showImportPageState.value
                    coroutineScope {
                        var retargetTriggered = false
                        var springsJob: Job? = null
                        val retargetJob = launch {
                            doubleBackFlow.first { it }
                            // Skip Series double-back retargeting AND immediately finish landing when
                            // the closing Reader Hero has already visually landed inside its Bento tile
                            // (sub-pixel settle tail <= 0.04f) so closing ShelfSeriesModal never yanks
                            // a settled sibling volume across the screen or morphs it into a duplicate Vol 1.
                            if (!launchedFromAnnotationZoomState.value &&
                                heroExpandX.value <= 0.04f &&
                                heroExpandY.value <= 0.04f &&
                                heroBackdropDepth.value <= 0.08f
                            ) {
                                cancelledSettledSeriesTail = true
                                springsJob?.cancel()
                                return@launch
                            }
                            retargetTriggered = true
                            val retargetSpec = if (launchedFromAnnotationZoomState.value) {
                                com.squartor.reader.ui.screens.Ios26ZoomSpec.popCloseSpringSpec()
                            } else {
                                spring(
                                    dampingRatio = 0.92f,
                                    stiffness = 760f,
                                    visibilityThreshold = 0.002f,
                                )
                            }
                            doubleBackRetargetAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = retargetSpec,
                            )
                        }
                        springsJob = launch {
                            launch {
                                if (readerContentReveal.value > 0.01f) {
                                    if (!acceleratedSeriesClose && HeroMotionSpec.CLOSE_REVEAL_DELAY_MS > 0L) {
                                        delay(HeroMotionSpec.CLOSE_REVEAL_DELAY_MS)
                                    }
                                    readerContentReveal.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(
                                            durationMillis = if (acceleratedSeriesClose) 70 else HeroMotionSpec.CLOSE_REVEAL_FADE_DURATION_MS,
                                            easing = FastOutSlowInEasing,
                                        ),
                                    )
                                } else {
                                    readerContentReveal.snapTo(0f)
                                }
                            }
                            // Tight sub-pixel landing threshold (0.0005f <= ~1.0px) for normal covers;
                            // Stats focused card already fills ~80% width, so hand off at 0.006f (~1-2px)
                            // matching OnlineComicDetailPage instead of lingering ~200ms in an invisible tail.
                            val closeAxisThreshold = if (launchSlotKindState.value == HeroLandingSlotKind.StatsPosterTile) {
                                0.006f
                            } else {
                                0.0005f
                            }
                            launch {
                                runTrackedCloseSpring(
                                    heroExpandX,
                                    HeroMotionSpec.CLOSE_X_STIFFNESS,
                                    HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY,
                                    closeAxisThreshold,
                                )
                            }
                            launch {
                                runTrackedCloseSpring(
                                    heroExpandY,
                                    HeroMotionSpec.CLOSE_Y_STIFFNESS,
                                    HeroMotionSpec.CLOSE_Y_INITIAL_VELOCITY,
                                    closeAxisThreshold,
                                )
                            }
                            launch {
                                runTrackedCloseSpring(
                                    heroBackdropDepth,
                                    HeroMotionSpec.CLOSE_BACKDROP_STIFFNESS,
                                    HeroMotionSpec.CLOSE_BACKDROP_INITIAL_VELOCITY,
                                    HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD,
                                )
                            }
                        }
                        val shelfScrollWatcher = if (trackShelfScrollHandoff) {
                            launch {
                                val screenH = view.height.toFloat().takeIf { it > 0f }
                                    ?: (844f * density.density)
                                val initLive = chromeState.homeSearchFlipHost.resolveActiveBookBounds(
                                    bookId = closingId,
                                    selectedTab = selectedTabState.intValue,
                                    fallbackShelfResolver = shelfBookBoundsResolverState.value,
                                )
                                val closeAnchor = initLive ?: validClosingRect
                                var sawLiveShelfRect = initLive != null
                                while (springsJob.isActive) {
                                    androidx.compose.runtime.withFrameNanos { }
                                    val liveNow = chromeState.homeSearchFlipHost.resolveActiveBookBounds(
                                        bookId = closingId,
                                        selectedTab = selectedTabState.intValue,
                                        fallbackShelfResolver = shelfBookBoundsResolverState.value,
                                    )
                                    if (liveNow != null) {
                                        sawLiveShelfRect = true
                                    }
                                    val rectMoved = liveNow != null && (
                                        kotlin.math.abs(liveNow.top - closeAnchor.top) > 2f ||
                                            kotlin.math.abs(liveNow.left - closeAnchor.left) > 2f
                                        )
                                    val pMax = maxOf(heroExpandX.value, heroExpandY.value)
                                    if (rectMoved && pMax <= 0.08f) {
                                        handoffShelfEarly = true
                                        springsJob.cancel()
                                        break
                                    }
                                    val liveOffscreen = liveNow == null ||
                                        liveNow.bottom <= 0f ||
                                        liveNow.top >= screenH
                                    if (sawLiveShelfRect && liveOffscreen) {
                                        handoffShelfOffscreen = true
                                        springsJob.cancel()
                                        break
                                    }
                                }
                            }
                        } else {
                            null
                        }
                        val statsFocusExitWatcher = if (
                            launchSlotKindState.value == HeroLandingSlotKind.StatsPosterTile &&
                            !isOnlineComicDetailOpen &&
                            !launchedFromAnnotationZoomState.value &&
                            !launchedFromSeriesSheetState.value &&
                            chromeState.sharedTopChromeHost.tab2CameraFocused
                        ) {
                            launch {
                                snapshotFlow { chromeState.sharedTopChromeHost.tab2CameraFocused }
                                    .first { !it }
                                val pMax = maxOf(heroExpandX.value, heroExpandY.value)
                                if (pMax <= 0.14f) {
                                    handoffShelfEarly = true
                                } else {
                                    handoffShelfOffscreen = true
                                }
                                springsJob.cancel()
                            }
                        } else {
                            null
                        }
                        springsJob.join()
                        shelfScrollWatcher?.cancel()
                        statsFocusExitWatcher?.cancel()
                        if (!retargetTriggered) {
                            retargetJob.cancel()
                        }
                    }
                    if (handoffShelfOffscreen) {
                        coroutineScope {
                            launch {
                                heroOffscreenCloseAlpha.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing),
                                )
                            }
                            launch {
                                heroBackdropDepth.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing),
                                )
                            }
                        }
                    }
                    if (cancelledSettledSeriesTail || handoffShelfEarly || handoffShelfOffscreen) {
                        readerContentReveal.snapTo(0f)
                        heroExpandX.snapTo(0f)
                        heroExpandY.snapTo(0f)
                        heroBackdropDepth.snapTo(0f)
                    }
                } else {
                    if (!isOnlineComicDetailOpen) {
                        readerContentReveal.snapTo(0f)
                    }
                    coroutineScope {
                        launch {
                            runTrackedCloseSpring(
                                heroExpandX,
                                HeroMotionSpec.CLOSE_X_STIFFNESS,
                                HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY,
                                HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                            )
                        }
                        launch {
                            runTrackedCloseSpring(
                                heroExpandY,
                                HeroMotionSpec.CLOSE_Y_STIFFNESS,
                                HeroMotionSpec.CLOSE_Y_INITIAL_VELOCITY,
                                HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                            )
                        }
                        launch {
                            runTrackedCloseSpring(
                                heroBackdropDepth,
                                HeroMotionSpec.CLOSE_BACKDROP_STIFFNESS,
                                HeroMotionSpec.CLOSE_BACKDROP_INITIAL_VELOCITY,
                                HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD,
                            )
                        }
                    }
                    readerContentReveal.snapTo(0f)
                }
            } else {
                readerContentReveal.snapTo(0f)
                heroExpandX.snapTo(0f)
                heroExpandY.snapTo(0f)
                heroBackdropDepth.snapTo(0f)
            }
            retainedReaderBookIdState.value = null
            launchSourceRectState.value = null
            launchSlotKindState.value = HeroLandingSlotKind.Other
            launchAnnotationSpecState.value = null
            launchAnnotationJumpTargetState.value = null
            launchedChapterOverrideState.value = null
            pendingAnnotationSpecRef[0] = null
            launchedFromSeriesSheetState.value = false
            launchedFromAnnotationZoomState.value = false
            launchAnnotationWallSourceRectState.value = null
            readerFirstContentReadyState.value = false
            heroMountReaderState.value = false
            doubleBackRetargetAnim.snapTo(0f)
            heroOffscreenCloseAlpha.snapTo(1f)
        }
        }
    }

    fun handoffExistingPrimaryIfInterrupting(nextBookId: String) {
        // Keep the origin through the entire close. A new detail can open before the
        // retained reader has landed, even when it is a new launch of the same book.
        val host = chromeState.homeSearchFlipHost
        parentDetailLaunchId.longValue =
            if (host.detailPageOverlayContentState.value != null) host.activeDetailLaunchIdState.longValue else 0L
        val prevId = retainedReaderBookIdState.value
        if (prevId != null && prevId != nextBookId) {
            val liveRect = if (chromeState.homeSearchFlipHost.isScrollableBookListActive(selectedTabState.intValue)) {
                chromeState.homeSearchFlipHost.resolveActiveBookBounds(
                    bookId = prevId,
                    selectedTab = selectedTabState.intValue,
                    fallbackShelfResolver = shelfBookBoundsResolverState.value,
                )
            } else {
                null
            }
            spawnRetiringHeroFlight(
                closingBookId = prevId,
                sourceRect = liveRect ?: launchSourceRectState.value,
                slotKind = launchSlotKindState.value,
                originTab = launchOriginTabState.intValue,
                initialX = heroExpandX.value,
                initialY = heroExpandY.value,
                initialDepth = heroBackdropDepth.value,
            )
        }
        // If the newly opened book was itself retiring mid-flight, capture its live progress and remove it
        // from the retiring pool so it reverses smoothly from mid-air with zero duplicate cover.
        val matchingIdx = retiringHeroFlights.indexOfFirst { it.book.id == nextBookId }
        if (matchingIdx >= 0) {
            val retiring = retiringHeroFlights.removeAt(matchingIdx)
            retiring.animJob?.cancel()
            pendingRetiringReclaimRef[0] = PendingRetiringHeroReclaim(
                bookId = nextBookId,
                expandX = retiring.expandX.value.coerceIn(0f, 1f),
                expandY = retiring.expandY.value.coerceIn(0f, 1f),
                backdropDepth = retiring.backdropDepth.value.coerceIn(0f, 1f),
                velX = retiring.expandX.velocity,
                velY = retiring.expandY.velocity,
                velDepth = retiring.backdropDepth.velocity,
            )
            lastAnimatedReaderBookIdRef[0] = nextBookId
        } else {
            pendingRetiringReclaimRef[0] = null
        }
    }

    fun captureCloudDownloadLaunchContext(): CloudDownloadLaunchContext {
        val detailHost = chromeState.homeSearchFlipHost
        return CloudDownloadLaunchContext(
            tab = selectedTabState.intValue,
            seriesOpen = selectedTabState.intValue == 1 && shelfSeriesSheetOpenState.value,
            statsDetailOpen = showStatsDetailState.value,
            importOpen = showImportPageState.value,
            recentReadingOpen = detailHost.showRecentReadingPageState.value,
            comicUpdatesOpen = detailHost.showComicUpdatesPageState.value,
            searchFaceOpen = detailHost.isSearchFaceState.value,
            annotZoomOpen = chromeState.sharedTopChromeHost.tab2AnnotationsZoomOpen,
        )
    }

    fun resolveCloudDownloadAutoOpenRect(
        bookId: String,
        origin: CloudDownloadLaunchContext,
        fallbackRect: Rect?,
    ): Pair<Boolean, Rect?> {
        val detailHost = chromeState.homeSearchFlipHost
        val current = captureCloudDownloadLaunchContext()
        val liveRect = detailHost.resolveLiveVisibleBookBounds(
            bookId = bookId,
            selectedTab = current.tab,
        )
        val clipRect = if (current.tab == 1 && current.seriesOpen) {
            shelfClipBoundsResolverState.value?.invoke(bookId)
        } else {
            null
        }
        val screenW = coordinatorHostView.width.toFloat().takeIf { it > 0f } ?: (390f * density.density)
        val screenH = coordinatorHostView.height.toFloat().takeIf { it > 0f } ?: (844f * density.density)
        val shouldOpen = shouldAutoOpenHydratedCloudBook(
            origin = origin,
            current = current,
            isAppForegroundResumed = coordinatorLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
            hasActiveReaderOrRetained = activeReaderBookIdState.value != null || retainedReaderBookIdState.value != null,
            hasActiveDetailOverlay = detailHost.detailPageOverlayContentState.value != null ||
                detailHost.standaloneDetailLaunchState.value != null,
            isSelectionModeActive = chromeState.shelfSelectionModeState.value,
            isSettingsSubPageOpen = chromeState.settingsSubPageOpenState.value,
            liveBookRect = liveRect,
            clipViewportRect = clipRect,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
        )
        return shouldOpen to (liveRect ?: fallbackRect)
    }

    fun openBookFromTracker(
        book: BookEntry,
        sourceRect: Rect?,
        slotKind: HeroLandingSlotKind = HeroLandingSlotKind.Other,
        previewOnly: Boolean = false,
        annotationJumpTarget: AnnotationJumpTarget? = null,
    ) {
        val latestBook = viewModel.books.value.firstOrNull { it.id == book.id } ?: book
        if (latestBook.isCloudOnly) {
            val launchOrigin = captureCloudDownloadLaunchContext()
            viewModel.downloadCloudBookAndOpen(latestBook.id) { hydrated ->
                val (shouldOpen, freshSourceRect) = resolveCloudDownloadAutoOpenRect(
                    bookId = hydrated.id,
                    origin = launchOrigin,
                    fallbackRect = sourceRect,
                )
                if (!shouldOpen) return@downloadCloudBookAndOpen
                openBookFromTracker(
                    book = hydrated,
                    sourceRect = freshSourceRect,
                    slotKind = slotKind,
                    previewOnly = previewOnly,
                    annotationJumpTarget = annotationJumpTarget,
                )
            }
            return
        }
        handoffExistingPrimaryIfInterrupting(latestBook.id)
        retainedReaderBookIdState.value = book.id
        activeReaderBookIdState.value = book.id
        launchSourceRectState.value = sourceRect
        val pendingSpec = pendingAnnotationSpecRef[0]
        val effectiveSlotKind = if (slotKind == HeroLandingSlotKind.AnnotationCard || (pendingSpec != null && sourceRect != null)) {
            HeroLandingSlotKind.AnnotationCard
        } else {
            slotKind
        }
        launchSlotKindState.value = effectiveSlotKind
        launchAnnotationSpecState.value = if (effectiveSlotKind == HeroLandingSlotKind.AnnotationCard) {
            pendingSpec
        } else {
            pendingAnnotationSpecRef[0] = null
            null
        }
        launchAnnotationJumpTargetState.value = annotationJumpTarget
        launchedChapterOverrideState.value = if (book.format == com.squartor.reader.model.BookFormat.webComic) {
            book.id to book.currentChapterIndex
        } else {
            null
        }
        openSessionNonceState.intValue += 1
        launchOriginTabState.intValue = selectedTabState.intValue
        launchedFromSeriesSheetState.value = selectedTabState.intValue == 1 && shelfSeriesSheetOpenState.value
        val isAnnotZoomLaunch = effectiveSlotKind == HeroLandingSlotKind.AnnotationCard &&
            chromeState.sharedTopChromeHost.tab2AnnotationsZoomOpen
        launchedFromAnnotationZoomState.value = isAnnotZoomLaunch
        launchAnnotationWallSourceRectState.value = if (isAnnotZoomLaunch) {
            chromeState.sharedTopChromeHost.tab2AnnotationsZoomWallSourceRectState.value
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        } else {
            null
        }
        launchRestingSlotAlphaState.floatValue = if (
            selectedTabState.intValue == 1 &&
            !shelfSeriesSheetOpenState.value &&
            (effectiveSlotKind == HeroLandingSlotKind.ShelfGrid3 || effectiveSlotKind == HeroLandingSlotKind.ShelfList)
        ) {
            (shelfSlotRestingAlphaResolverState.value?.invoke(book.id) ?: 1f).coerceIn(0.4f, 1f)
        } else {
            1f
        }
        lastTrackedBookIdRef[0] = book.id
        lastTrackedTimeMsRef[0] = SystemClock.uptimeMillis()
        chromeState.dismissOverlaysForBookOpen()
        viewModel.openBook(book, previewOnly = previewOnly)
    }

    fun openBook(
        book: BookEntry,
        previewOnly: Boolean = false,
        annotationJumpTarget: AnnotationJumpTarget? = null,
    ) {
        val latestBook = viewModel.books.value.firstOrNull { it.id == book.id } ?: book
        if (latestBook.isCloudOnly) {
            val launchOrigin = captureCloudDownloadLaunchContext()
            viewModel.downloadCloudBookAndOpen(latestBook.id) { hydrated ->
                val (shouldOpen, _) = resolveCloudDownloadAutoOpenRect(
                    bookId = hydrated.id,
                    origin = launchOrigin,
                    fallbackRect = null,
                )
                if (!shouldOpen) return@downloadCloudBookAndOpen
                openBook(
                    book = hydrated,
                    previewOnly = previewOnly,
                    annotationJumpTarget = annotationJumpTarget,
                )
            }
            return
        }
        handoffExistingPrimaryIfInterrupting(latestBook.id)
        val now = SystemClock.uptimeMillis()
        val recentlyTracked = lastTrackedBookIdRef[0] == book.id && (now - lastTrackedTimeMsRef[0]) in 0L..150L
        if (!recentlyTracked) {
            launchSourceRectState.value = null
            launchSlotKindState.value = HeroLandingSlotKind.Other
            launchAnnotationSpecState.value = null
            pendingAnnotationSpecRef[0] = null
        }
        launchAnnotationJumpTargetState.value = annotationJumpTarget
        launchedChapterOverrideState.value = if (book.format == com.squartor.reader.model.BookFormat.webComic) {
            book.id to book.currentChapterIndex
        } else {
            null
        }
        openSessionNonceState.intValue += 1
        retainedReaderBookIdState.value = book.id
        activeReaderBookIdState.value = book.id
        launchOriginTabState.intValue = selectedTabState.intValue
        launchedFromSeriesSheetState.value = selectedTabState.intValue == 1 && shelfSeriesSheetOpenState.value
        launchedFromAnnotationZoomState.value = false
        launchAnnotationWallSourceRectState.value = null
        if (!recentlyTracked) {
            launchRestingSlotAlphaState.floatValue = 1f
        }
        chromeState.dismissOverlaysForBookOpen()
        viewModel.openBook(book, previewOnly = previewOnly)
    }

    // 阅读器开启时仅在前台 RESUMED 且 90s 内有交互时按单调时钟精准记账；暂停/锁屏/退出均立即冲刷剩余秒数并写入会话日志
    // 使用 snapshotFlow 监听 activeReaderBookIdState，彻底避免开书/关书触发 SQuartorRootApp 整树重组！
    val readingTimerLifecycleOwner = coordinatorLifecycleOwner
    LaunchedEffect(activeReaderBookIdState, readingTimerLifecycleOwner) {
        snapshotFlow { activeReaderBookIdState.value }.distinctUntilChanged().collectLatest { bookId ->
            if (bookId == null) return@collectLatest
            viewModel.notifyReaderUserActivity()
            readingTimerLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.notifyReaderUserActivity()
                viewModel.beginActiveReadingSession(bookId)
                try {
                    while (true) {
                        delay(1000L)
                        viewModel.tickActiveReadingSession()
                    }
                } finally {
                    withContext(NonCancellable) {
                        viewModel.flushActiveReadingSessionIfAny(endSession = true)
                    }
                }
            }
        }
    }

    // 阅读时屏幕常亮（遵循设置项「阅读时屏幕常亮」，零根重组）
    LaunchedEffect(view, activeReaderBookIdState, style.keepScreenOn) {
        snapshotFlow { activeReaderBookIdState.value != null && style.keepScreenOn }
            .distinctUntilChanged()
            .collect { shouldKeepOn ->
                view.keepScreenOn = shouldKeepOn
            }
    }
    DisposableEffect(view) {
        onDispose {
            view.keepScreenOn = false
        }
    }

    val readerActiveState = remember {
        derivedStateOf { activeReaderBookIdState.value != null || retainedReaderBookIdState.value != null }
    }
    val readerOnlyHeroSlotAlphaProvider = remember {
        { bookId: String ->
            val currentRetainedId = retainedReaderBookIdState.value
            val hasLaunchRect = launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true
            val isCoverHeroFlight = launchSlotKindState.value != HeroLandingSlotKind.AnnotationCard &&
                !isFadeClosingToDetailState.value
            val hiddenByPrimary = currentRetainedId != null &&
                bookId == currentRetainedId &&
                hasLaunchRect &&
                isCoverHeroFlight
            val suppressRetiringHide = chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0]
            val hiddenByRetiring = !suppressRetiringHide && retiringHeroFlights.any {
                it.book.id == bookId && it.slotKind != HeroLandingSlotKind.AnnotationCard
            }
            if (hiddenByPrimary || hiddenByRetiring) 0f else 1f
        }
    }
    chromeState.homeSearchFlipHost.readerOnlyHeroSlotAlphaProvider = readerOnlyHeroSlotAlphaProvider
    val heroSlotAlphaProvider = remember {
        { bookId: String ->
            val detailHost = chromeState.homeSearchFlipHost
            val suppressRetiringHide = detailHost.suppressRetiringHideDuringFreezeRef[0]
            val hasActiveDetailOverlay = detailHost.detailPageOverlayContentState.value != null ||
                detailHost.standaloneDetailLaunchState.value != null
            val hiddenByDetailHero = (hasActiveDetailOverlay && detailHost.detailHeroBookIdState.value == bookId) ||
                (!suppressRetiringHide && detailHost.retiringDetailFlights.any { it.sourceBookId == bookId })
            when {
                readerOnlyHeroSlotAlphaProvider(bookId) < 0.5f -> 0f
                // Never fade the resting cover in during the close landing tail: the flying cover is still
                // approaching its origin there, so any non-zero alpha produces a visible double cover.
                // `detailHeroBookIdState` is released only after the flight reaches its exact resting rect.
                hiddenByDetailHero -> 0f
                else -> 1f
            }
        }
    }
    val heroAnnotationSlotAlphaProvider = remember {
        { annotationKey: String ->
            val spec = launchAnnotationSpecState.value
            val hasRetained = retainedReaderBookIdState.value != null
            val hasLaunchRect = launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true
            if (hasRetained && hasLaunchRect && spec != null && spec.key == annotationKey) 0f else 1f
        }
    }
    val registerPendingAnnotationHeroSpec = remember {
        { spec: AnnotationHeroCardSpec? ->
            pendingAnnotationSpecRef[0] = spec
        }
    }

    val currentOpenBookFromTracker by rememberUpdatedState { book: BookEntry, sourceRect: Rect?, slotKind: HeroLandingSlotKind ->
        openBookFromTracker(book, sourceRect, slotKind)
    }
    val stableOpenBookFromTracker = remember {
        { book: BookEntry, sourceRect: Rect?, slotKind: HeroLandingSlotKind ->
            currentOpenBookFromTracker(book, sourceRect, slotKind)
        }
    }
    val currentOpenBook by rememberUpdatedState { book: BookEntry -> openBook(book) }
    val stableOpenBook = remember {
        { book: BookEntry -> currentOpenBook(book) }
    }
    val currentOpenAnnotation by rememberUpdatedState { book: BookEntry, chapterIndex: Int, charOffset: Int, sourceRect: Rect? ->
        val safeChapterIndex = if (book.chapters.isEmpty()) 0 else chapterIndex.coerceIn(0, book.chapters.lastIndex)
        val matchingBookmark = book.bookmarks.firstOrNull {
            it.chapterIndex == safeChapterIndex && (charOffset < 0 || it.charOffset == charOffset)
        }
        val resolvedPageCount = if (matchingBookmark != null) {
            matchingBookmark.pageCount.coerceAtLeast(1)
        } else {
            book.chapters.getOrNull(safeChapterIndex)?.cachedPageCount?.takeIf { it > 0 }
                ?: if (safeChapterIndex == book.currentChapterIndex) book.pageCount.coerceAtLeast(1) else 1
        }
        val resolvedPage = when {
            matchingBookmark != null -> matchingBookmark.page.coerceIn(0, resolvedPageCount - 1)
            charOffset > 0 && resolvedPageCount > 1 -> {
                val chWords = book.chapters.getOrNull(safeChapterIndex)?.wordCount?.takeIf { it > 0 } ?: 0
                if (chWords > 0) {
                    ((charOffset.toDouble() / chWords.toDouble()) * resolvedPageCount).toInt()
                        .coerceIn(0, resolvedPageCount - 1)
                } else {
                    0
                }
            }
            else -> 0
        }
        // 标注临时预览模式：仅定位到该标注位置，不覆写书架保存的阅读进度、lastReadAtMillis 或已读完状态
        val jumpTarget = AnnotationJumpTarget(
            bookId = book.id,
            chapterIndex = safeChapterIndex,
            page = resolvedPage,
            pageCount = resolvedPageCount,
            charOffset = charOffset,
        )
        val targetBook = book.copy(
            currentChapterIndex = safeChapterIndex,
            currentPage = resolvedPage,
            pageCount = resolvedPageCount,
        )
        if (sourceRect != null && sourceRect.width >= 8f && sourceRect.height >= 8f) {
            openBookFromTracker(
                book = targetBook,
                sourceRect = sourceRect,
                slotKind = HeroLandingSlotKind.AnnotationCard,
                previewOnly = true,
                annotationJumpTarget = jumpTarget,
            )
        } else {
            openBook(
                book = targetBook,
                previewOnly = true,
                annotationJumpTarget = jumpTarget,
            )
        }
    }
    val stableOpenAnnotation = remember {
        { book: BookEntry, chapterIndex: Int, charOffset: Int, sourceRect: Rect? ->
            currentOpenAnnotation(book, chapterIndex, charOffset, sourceRect)
        }
    }

    val audiobookSourceCapsuleAlphaState = remember { mutableFloatStateOf(1f) }
    val audiobookExpandProgressState = remember { mutableFloatStateOf(0f) }
    val audiobookAnchorCoverBoundsState = remember { mutableStateOf<Rect?>(null) }
    val activeReaderBackdropState = remember { mutableStateOf<GlassBackdrop?>(null) }
    val activeReaderPaperDarkState = remember { mutableStateOf(!isLight) }
    val audiobookHostBridge = remember(
        viewModel,
        audiobookSourceCapsuleAlphaState,
        audiobookExpandProgressState,
        audiobookAnchorCoverBoundsState,
        activeReaderBackdropState,
        activeReaderPaperDarkState,
    ) {
        AudiobookHostBridge(
            stateFlow = viewModel.audiobookState,
            expandedFlow = viewModel.audiobookPlayerExpanded,
            onStartAndOpenPlayer = { book, chIdx, startOff, preloadedText ->
                viewModel.startBookAudiobookAndOpenPlayer(
                    book = book,
                    chapterIndex = chIdx,
                    startCharOffset = startOff,
                    preloadedLogicalText = preloadedText,
                    autoPlay = true,
                )
            },
            onOpenPlayerWithoutAutoPlay = { book, chIdx, startOff, preloadedText, anchorRect ->
                viewModel.openBookAudiobookPlayer(
                    book = book,
                    chapterIndex = chIdx,
                    startCharOffset = startOff,
                    preloadedLogicalText = preloadedText,
                    anchorBoundsInRoot = anchorRect,
                )
            },
            onPrepareSessionInPlace = { book, chIdx, startOff, preloadedText, autoPlay ->
                viewModel.prepareBookAudiobookInPlace(
                    book = book,
                    chapterIndex = chIdx,
                    startCharOffset = startOff,
                    preloadedLogicalText = preloadedText,
                    autoPlay = autoPlay,
                )
            },
            onOpenPlayer = { viewModel.openAudiobookPlayer(null) },
            onOpenPlayerFromAnchor = { anchorRect -> viewModel.openAudiobookPlayer(anchorRect) },
            onTogglePlayPause = { viewModel.audiobookManager.togglePlayPause() },
            onSkipSentence = { delta -> viewModel.audiobookManager.skipSentence(delta) },
            onCycleSpeed = viewModel::cycleAudiobookSpeechRate,
            onSetSpeechRate = viewModel::setAudiobookSpeechRate,
            onSetSleepTimer = { mins, chEnd -> viewModel.audiobookManager.setSleepTimer(mins, chEnd) },
            onSelectVoice = viewModel::selectAudiobookVoice,
            onSetFollowHighlight = viewModel::setAudiobookFollowHighlight,
            onStop = viewModel::stopAudiobook,
            onIdleSheetClosed = viewModel::onAudiobookCollapseMorphFinished,
            sourceCapsuleAlphaState = audiobookSourceCapsuleAlphaState,
            activeReaderBackdropState = activeReaderBackdropState,
            activeReaderPaperDarkState = activeReaderPaperDarkState,
            expandProgressState = audiobookExpandProgressState,
            anchorCoverBoundsState = audiobookAnchorCoverBoundsState,
        )
    }

    return remember(
        activeReaderBookIdState,
        retainedReaderBookIdState,
        heroExpandX,
        heroExpandY,
        heroBackdropDepth,
        readerContentReveal,
        doubleBackRetargetAnim,
        audiobookHostBridge,
    ) {
        MainReaderHeroState(
            activeReaderBookIdState = activeReaderBookIdState,
            retainedReaderBookIdState = retainedReaderBookIdState,
            launchSourceRectState = launchSourceRectState,
            launchSlotKindState = launchSlotKindState,
            launchAnnotationSpecState = launchAnnotationSpecState,
            launchAnnotationJumpTargetState = launchAnnotationJumpTargetState,
            launchedChapterOverrideState = launchedChapterOverrideState,
            openSessionNonceState = openSessionNonceState,
            parentDetailLaunchId = parentDetailLaunchId,
            launchOriginTabState = launchOriginTabState,
            launchRestingSlotAlphaState = launchRestingSlotAlphaState,
            retiringHeroFlights = retiringHeroFlights,
            shelfBookBoundsResolverState = shelfBookBoundsResolverState,
            shelfIsGrid3State = shelfIsGrid3State,
            shelfClosingAlphaResolverState = shelfClosingAlphaResolverState,
            shelfSlotRestingAlphaResolverState = shelfSlotRestingAlphaResolverState,
            shelfClipBoundsResolverState = shelfClipBoundsResolverState,
            shelfSeriesLeadBookResolverState = shelfSeriesLeadBookResolverState,
            launchedFromSeriesSheetState = launchedFromSeriesSheetState,
            launchedFromAnnotationZoomState = launchedFromAnnotationZoomState,
            launchAnnotationWallSourceRectState = launchAnnotationWallSourceRectState,
            heroExpandX = heroExpandX,
            heroExpandY = heroExpandY,
            heroBackdropDepth = heroBackdropDepth,
            readerContentReveal = readerContentReveal,
            doubleBackRetargetAnim = doubleBackRetargetAnim,
            heroOffscreenCloseAlpha = heroOffscreenCloseAlpha,
            readerExpandSettledState = readerExpandSettledState,
            readerFirstContentReadyState = readerFirstContentReadyState,
            heroMountReaderState = heroMountReaderState,
            suppressCloseHeroOnceState = suppressCloseHeroOnceState,
            isFadeClosingToDetailState = isFadeClosingToDetailState,
            readerActiveState = readerActiveState,
            heroSlotAlphaProvider = heroSlotAlphaProvider,
            heroAnnotationSlotAlphaProvider = heroAnnotationSlotAlphaProvider,
            registerPendingAnnotationHeroSpec = registerPendingAnnotationHeroSpec,
            stableOpenBookFromTracker = stableOpenBookFromTracker,
            stableOpenBook = stableOpenBook,
            stableOpenAnnotation = stableOpenAnnotation,
            audiobookSourceCapsuleAlphaState = audiobookSourceCapsuleAlphaState,
            audiobookExpandProgressState = audiobookExpandProgressState,
            audiobookAnchorCoverBoundsState = audiobookAnchorCoverBoundsState,
            activeReaderBackdropState = activeReaderBackdropState,
            activeReaderPaperDarkState = activeReaderPaperDarkState,
            audiobookHostBridge = audiobookHostBridge,
        )
    }
}
