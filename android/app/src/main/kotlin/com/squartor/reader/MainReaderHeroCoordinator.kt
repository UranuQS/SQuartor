package com.squartor.reader

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.reader.AudiobookHostBridge
import com.squartor.reader.ui.reader.AudiobookMorphOriginStyle
import com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.roundToInt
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Converts a software-backed [ImageBitmap] (returned by `GraphicsLayer.toImageBitmap()`) into a
 * GPU-resident `Bitmap.Config.HARDWARE` texture off the UI thread while idle (API 28+), so Close
 * Frame 0 binds the texture with 0ms CPU->GPU upload and 0ms mipmap allocation.
 */
internal suspend fun ImageBitmap.toPreUploadedHardwareOrSelf(): ImageBitmap {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return this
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
    val launchOriginTabState: MutableIntState,
    val retiringHeroFlights: SnapshotStateList<RetiringHeroFlight>,
    val shelfBookBoundsResolverState: MutableState<((String) -> Rect?)?>,
    val shelfIsGrid3State: MutableState<Boolean>,
    val shelfClosingAlphaResolverState: MutableState<((String) -> Float)?>,
    val shelfClipBoundsResolverState: MutableState<((String) -> Rect?)?>,
    val shelfSeriesLeadBookResolverState: MutableState<((String) -> BookEntry?)?>,
    val launchedFromSeriesSheetState: MutableState<Boolean>,
    val heroExpandX: Animatable<Float, AnimationVector1D>,
    val heroExpandY: Animatable<Float, AnimationVector1D>,
    val heroBackdropDepth: Animatable<Float, AnimationVector1D>,
    val readerContentReveal: Animatable<Float, AnimationVector1D>,
    val doubleBackRetargetAnim: Animatable<Float, AnimationVector1D>,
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
    val pendingAnnotationSpecRef = remember { arrayOfNulls<AnnotationHeroCardSpec>(1) }
    val launchOriginTabState = remember { mutableIntStateOf(chromeState.selectedTabState.intValue) }
    val suppressCloseHeroOnceState = remember { mutableStateOf(false) }
    val isFadeClosingToDetailState = remember { mutableStateOf(false) }
    val retiringHeroFlights = remember { mutableStateListOf<RetiringHeroFlight>() }
    val retiringFlightIdSeq = remember { longArrayOf(0L) }
    val coordinatorScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestBooks by rememberUpdatedState(books)
    val latestStyle by rememberUpdatedState(style)
    val shelfBookBoundsResolverState = remember { mutableStateOf<((String) -> Rect?)?>(null) }
    val shelfIsGrid3State = remember { mutableStateOf(false) }
    val shelfClosingAlphaResolverState = remember { mutableStateOf<((String) -> Float)?>(null) }
    val shelfClipBoundsResolverState = remember { mutableStateOf<((String) -> Rect?)?>(null) }
    val shelfSeriesLeadBookResolverState = remember { mutableStateOf<((String) -> BookEntry?)?>(null) }
    val launchedFromSeriesSheetState = remember { mutableStateOf(false) }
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
    val readerExpandSettledState = remember { mutableStateOf(initialHasActiveBook) }
    val readerFirstContentReadyState = remember { mutableStateOf(initialHasActiveBook) }
    val heroMountReaderState = remember { mutableStateOf(initialHasActiveBook) }
    val lastAnimatedReaderBookIdRef = remember {
        arrayOf(androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { activeReaderBookIdState.value })
    }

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
        val effectiveStyle = latestStyle.applyOverride(book.readingOverride)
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
                                visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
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
                                visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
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
            val isReopeningSameClosingBook = lastAnimatedReaderBookIdRef[0] == currentActiveReaderBookId &&
                (heroExpandX.value > 0.002f || heroExpandY.value > 0.002f)
            lastAnimatedReaderBookIdRef[0] = currentActiveReaderBookId
            retainedReaderBookIdState.value = currentActiveReaderBookId
            readerExpandSettledState.value = false
            readerFirstContentReadyState.value = false
            heroMountReaderState.value = false
            doubleBackRetargetAnim.snapTo(0f)
            if (!isReopeningSameClosingBook) {
                heroExpandX.snapTo(0f)
                heroExpandY.snapTo(0f)
                heroBackdropDepth.snapTo(0f)
            }
            val validLaunchRect = launchSourceRectState.value?.takeIf { it.width >= 8f && it.height >= 8f }
            val hasHeroCover = validLaunchRect != null
            if (hasHeroCover) {
                readerContentReveal.snapTo(0f)
                coroutineScope {
                    launch {
                        heroExpandX.animateTo(
                            targetValue = 1f,
                            initialVelocity = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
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
                            initialVelocity = HeroMotionSpec.OPEN_Y_INITIAL_VELOCITY,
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
                            initialVelocity = HeroMotionSpec.OPEN_BACKDROP_INITIAL_VELOCITY,
                            animationSpec = spring(
                                dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                stiffness = HeroMotionSpec.OPEN_BACKDROP_STIFFNESS,
                                visibilityThreshold = HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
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
                readerExpandSettledState.value = true
            } else {
                readerContentReveal.snapTo(0f)
                coroutineScope {
                    launch {
                        heroExpandX.animateTo(
                            targetValue = 1f,
                            initialVelocity = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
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
                            initialVelocity = HeroMotionSpec.OPEN_Y_INITIAL_VELOCITY,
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
                            initialVelocity = HeroMotionSpec.OPEN_BACKDROP_INITIAL_VELOCITY,
                            animationSpec = spring(
                                dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                stiffness = HeroMotionSpec.OPEN_BACKDROP_STIFFNESS,
                                visibilityThreshold = HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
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
                readerExpandSettledState.value = true
                if (readerContentReveal.value < 1f) {
                    readerContentReveal.snapTo(1f)
                }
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
                selectedTabState.intValue == 1 &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                !isOnlineComicDetailOpen
            ) {
                shelfBookBoundsResolverState.value?.invoke(closingId)?.takeIf { it.width >= 8f && it.height >= 8f }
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
                    launchedFromSeriesSheetState.value && selectedTabState.intValue == 1 && !shelfSeriesSheetOpenState.value
                }.distinctUntilChanged()
                // 非系列书关书途中用户又展开了系列弹窗：不再对飞行中的 Hero 硬 snapTo(0)（封面凭空消失），
                // 而是复用系列加速收口弹簧（保持速度连续）让 Hero 尽快平滑归槽；仅加速弹簧，不触发 doubleBackRetargetAnim。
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
                    coroutineScope {
                        var retargetTriggered = false
                        val retargetJob = launch {
                            doubleBackFlow.first { it }
                            retargetTriggered = true
                            doubleBackRetargetAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.92f,
                                    stiffness = 760f,
                                    visibilityThreshold = 0.002f,
                                ),
                            )
                        }
                        coroutineScope {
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
                            val closeAxisThreshold = if (launchSlotKindState.value == HeroLandingSlotKind.AnnotationCard ||
                                launchSlotKindState.value == HeroLandingSlotKind.ShelfGrid3 ||
                                launchSlotKindState.value == HeroLandingSlotKind.ShelfList
                            ) {
                                0.0012f
                            } else {
                                HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD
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
                        if (!retargetTriggered) {
                            retargetJob.cancel()
                        }
                    }
                } else {
                    readerContentReveal.snapTo(0f)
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
            readerFirstContentReadyState.value = false
            heroMountReaderState.value = false
            doubleBackRetargetAnim.snapTo(0f)
        }
        }
    }

    fun handoffExistingPrimaryIfInterrupting(nextBookId: String) {
        val prevId = retainedReaderBookIdState.value
        if (prevId != null && prevId != nextBookId) {
            val liveRect = if (launchOriginTabState.intValue == 1 && selectedTabState.intValue == 1) {
                shelfBookBoundsResolverState.value?.invoke(prevId)?.takeIf { it.width >= 8f && it.height >= 8f }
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
            val rx = retiring.expandX.value
            val ry = retiring.expandY.value
            val rd = retiring.backdropDepth.value
            coordinatorScope.launch {
                heroExpandX.snapTo(rx)
                heroExpandY.snapTo(ry)
                heroBackdropDepth.snapTo(rd)
            }
            lastAnimatedReaderBookIdRef[0] = nextBookId
        }
    }

    fun openBookFromTracker(
        book: BookEntry,
        sourceRect: Rect?,
        slotKind: HeroLandingSlotKind = HeroLandingSlotKind.Other,
        previewOnly: Boolean = false,
        annotationJumpTarget: AnnotationJumpTarget? = null,
    ) {
        handoffExistingPrimaryIfInterrupting(book.id)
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
        handoffExistingPrimaryIfInterrupting(book.id)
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
        chromeState.dismissOverlaysForBookOpen()
        viewModel.openBook(book, previewOnly = previewOnly)
    }

    // 阅读器开启时仅在前台 RESUMED 且 90s 内有交互时按单调时钟精准记账；暂停/锁屏/退出均立即冲刷剩余秒数并写入会话日志
    // 使用 snapshotFlow 监听 activeReaderBookIdState，彻底避免开书/关书触发 SQuartorRootApp 整树重组！
    val readingTimerLifecycleOwner = LocalLifecycleOwner.current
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
            val suppressRetiringHide = chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0]
            val detailHost = chromeState.homeSearchFlipHost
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
            launchOriginTabState = launchOriginTabState,
            retiringHeroFlights = retiringHeroFlights,
            shelfBookBoundsResolverState = shelfBookBoundsResolverState,
            shelfIsGrid3State = shelfIsGrid3State,
            shelfClosingAlphaResolverState = shelfClosingAlphaResolverState,
            shelfClipBoundsResolverState = shelfClipBoundsResolverState,
            shelfSeriesLeadBookResolverState = shelfSeriesLeadBookResolverState,
            launchedFromSeriesSheetState = launchedFromSeriesSheetState,
            heroExpandX = heroExpandX,
            heroExpandY = heroExpandY,
            heroBackdropDepth = heroBackdropDepth,
            readerContentReveal = readerContentReveal,
            doubleBackRetargetAnim = doubleBackRetargetAnim,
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

/**
 * Unified full-app Hero freeze + 1/4-res 3-level lazy-baked blur pyramid (outer container) and
 * SeriesModal / ThemeReveal offscreen freeze cache (inner container).
 * Preserves exact GraphicsLayer recording boundaries: `innerFrozenContent` sits inside the inner
 * freeze Box (rootBackdrop + 4-Tab stage), while `chromeAndSubpagesContent` (`MainSubpagesAndDockLayer`)
 * sits inside the outer Hero blur pyramid so Top Chrome, Dock, and SeriesModal blur cohesively together!
 */
@Composable
internal fun MainHeroUnifiedBlurFreezeContainer(
    heroState: MainReaderHeroState,
    chromeState: MainChromeAndDockState,
    palette: AppPalette,
    isLight: Boolean,
    isPowerSave: Boolean,
    rootDensity: Density,
    displayTabBooks: List<BookEntry>,
    readerFullyOpaque: Boolean,
    readerFullyOpaqueState: State<Boolean>? = null,
    isThemeRevealing: Boolean,
    settledDisplayTabState: MutableIntState,
    isTabPagerTransitioningState: State<Boolean>,
    innerFrozenContent: @Composable BoxScope.() -> Unit,
    chromeAndSubpagesContent: @Composable BoxScope.() -> Unit,
) {
    val themeRevealCacheLayer = rememberGraphicsLayer()
    val themeRevealCacheState = remember {
        object {
            var recorded = false
            var recordedLight: Boolean? = null
            var recordedSize = IntSize.Zero
        }
    }
    val heroUnifiedSharpLayer = rememberGraphicsLayer()
    val heroUnifiedSharpQuarterLayer = rememberGraphicsLayer()
    val heroBlurScratchL1 = rememberGraphicsLayer()
    val heroBlurScratchL2 = rememberGraphicsLayer()
    val heroBlurScratchL3 = rememberGraphicsLayer()
    val heroUnifiedBlurL1Layer = rememberGraphicsLayer()
    val heroUnifiedBlurL2Layer = rememberGraphicsLayer()
    val heroUnifiedBlurL3Layer = rememberGraphicsLayer()
    val heroUnifiedFreezeState = remember {
        object {
            var recorded = false
            var bakedQuarter = false
            var bakedL1 = false
            var bakedL2 = false
            var bakedL3 = false
            var bookId: String? = null
            var recordedWithRetiring: Boolean = false
            var seriesOpen: Boolean = false
            var isLight: Boolean = false
            var washSeedValue: ULong = 0UL
            var tab: Int = 0
            var size: IntSize = IntSize.Zero
            var dsWidth: Int = 1
            var dsHeight: Int = 1
            var bakeGen: Int = 0
            var l1Bitmap: ImageBitmap? = null
            var l2Bitmap: ImageBitmap? = null
            var l3Bitmap: ImageBitmap? = null
            val recordedGenState = mutableIntStateOf(0)

            fun clearBitmaps() {
                l1Bitmap = null
                l2Bitmap = null
                l3Bitmap = null
            }
        }
    }
    val heroLayoutDirection = LocalLayoutDirection.current
    val heroBlurPyramidEffects = remember(rootDensity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radiiDp = floatArrayOf(3.5f, 10f, HeroMotionSpec.BACKDROP_MAX_BLUR_DP)
            Array<androidx.compose.ui.graphics.RenderEffect>(3) { i ->
                val dsRadiusPx = (with(rootDensity) { radiiDp[i].dp.toPx() } / 4f).coerceAtLeast(0.5f)
                android.graphics.RenderEffect.createBlurEffect(
                    dsRadiusPx,
                    dsRadiusPx,
                    android.graphics.Shader.TileMode.CLAMP,
                ).asComposeRenderEffect()
            }
        } else {
            null
        }
    }
    val foregroundOpaqueForIdleBakeState = remember(heroState, chromeState, readerFullyOpaqueState) {
        derivedStateOf {
            val readerOpaque = readerFullyOpaqueState?.value ?: false
            val hasOpenDetail = chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
            val detailOpaque = hasOpenDetail &&
                chromeState.homeSearchFlipHost.detailHeroBackdropDepthState.floatValue >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            val heroBookOpaque = heroState.activeReaderBookIdState.value != null &&
                heroState.retainedReaderBookIdState.value != null &&
                heroState.launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true &&
                heroState.heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                heroState.heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            readerOpaque || detailOpaque || heroBookOpaque
        }
    }
    // Strictly idle-only GPU pyramid pre-bake AFTER foreground Detail/Reader is 100% opaque & settled:
    // Keeps every pyramid level purely GPU-resident in `Offscreen` `GraphicsLayer`s (ZERO `toImageBitmap()`
    // synchronous GPU->CPU readbacks, ZERO sRGB/premultiplied-alpha darkening mismatch on Android 16 HWUI,
    // and ZERO post-reading dark->bright waterfall snap when returning to Home!).
    LaunchedEffect(
        heroUnifiedFreezeState,
        heroBlurPyramidEffects,
        isPowerSave,
        isThemeRevealing,
        rootDensity,
        heroLayoutDirection,
    ) {
        if (isPowerSave || isThemeRevealing) return@LaunchedEffect
        val effects = heroBlurPyramidEffects ?: return@LaunchedEffect
        snapshotFlow {
            foregroundOpaqueForIdleBakeState.value to heroUnifiedFreezeState.recordedGenState.intValue
        }.collectLatest { (opaque, _) ->
            if (!opaque || !heroUnifiedFreezeState.recorded) {
                return@collectLatest
            }
            val targetGen = heroUnifiedFreezeState.bakeGen
            if (heroUnifiedFreezeState.bakedQuarter &&
                heroUnifiedFreezeState.bakedL3 &&
                heroUnifiedFreezeState.bakedL2 &&
                heroUnifiedFreezeState.bakedL1
            ) {
                return@collectLatest
            }
            delay(360L)
            if (!foregroundOpaqueForIdleBakeState.value ||
                !heroUnifiedFreezeState.recorded ||
                heroUnifiedFreezeState.bakeGen != targetGen
            ) {
                return@collectLatest
            }
            val fullW = heroUnifiedFreezeState.size.width.coerceAtLeast(1)
            val fullH = heroUnifiedFreezeState.size.height.coerceAtLeast(1)
            val dsSize = IntSize(heroUnifiedFreezeState.dsWidth, heroUnifiedFreezeState.dsHeight)
            if (!heroUnifiedFreezeState.bakedQuarter) {
                val sx = dsSize.width.toFloat() / fullW.toFloat()
                val sy = dsSize.height.toFloat() / fullH.toFloat()
                heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                heroUnifiedSharpQuarterLayer.clip = true
                heroUnifiedSharpQuarterLayer.renderEffect = null
                heroUnifiedSharpQuarterLayer.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = dsSize) {
                    drawRect(color = palette.background)
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        drawLayer(heroUnifiedSharpLayer)
                    }
                }
                heroUnifiedFreezeState.bakedQuarter = true
                androidx.compose.runtime.withFrameNanos { }
            }
            fun prebakeGpuLevel(
                scratch: GraphicsLayer,
                layer: GraphicsLayer,
                effect: androidx.compose.ui.graphics.RenderEffect,
            ) {
                scratch.compositingStrategy = LayerCompositingStrategy.Auto
                scratch.clip = true
                scratch.renderEffect = effect
                scratch.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = dsSize) {
                    drawLayer(heroUnifiedSharpQuarterLayer)
                }
                layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                layer.clip = true
                layer.renderEffect = null
                layer.alpha = 1f
                layer.record(density = rootDensity, layoutDirection = heroLayoutDirection, size = dsSize) {
                    drawLayer(scratch)
                }
            }
            if (!heroUnifiedFreezeState.bakedL3 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL3, heroUnifiedBlurL3Layer, effects[2])
                heroUnifiedFreezeState.bakedL3 = true
                androidx.compose.runtime.withFrameNanos { }
            }
            if (!heroUnifiedFreezeState.bakedL2 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL2, heroUnifiedBlurL2Layer, effects[1])
                heroUnifiedFreezeState.bakedL2 = true
                androidx.compose.runtime.withFrameNanos { }
            }
            if (!heroUnifiedFreezeState.bakedL1 &&
                foregroundOpaqueForIdleBakeState.value &&
                heroUnifiedFreezeState.recorded &&
                heroUnifiedFreezeState.bakeGen == targetGen
            ) {
                prebakeGpuLevel(heroBlurScratchL1, heroUnifiedBlurL1Layer, effects[0])
                heroUnifiedFreezeState.bakedL1 = true
            }
        }
    }
    val heroBgFreezeLayer = rememberGraphicsLayer()
    val heroBgFreezeState = remember {
        object {
            var recorded = false
            var bookId: String? = null
            var seriesOpen: Boolean = false
            var booksIdentity: Int = 0
            var isLight: Boolean = false
            var tab: Int = 0
            var size: IntSize = IntSize.Zero
        }
    }
    val hostView = LocalView.current
    val screenCornerRadiusPx = remember(hostView, rootDensity) {
        val fallbackPx = with(rootDensity) { 36.dp.toPx() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val topLeft = hostView.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius
            if (topLeft != null && topLeft > 8) topLeft.toFloat() else fallbackPx
        } else {
            fallbackPx
        }
    }
    val sinkClipCache = remember {
        object {
            val path = androidx.compose.ui.graphics.Path()
            var w = -1f
            var h = -1f
            var r = -1f
            fun obtain(width: Float, height: Float, radius: Float): androidx.compose.ui.graphics.Path {
                if (w != width || h != height || kotlin.math.abs(r - radius) > 0.5f) {
                    path.rewind()
                    path.addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = 0f,
                            top = 0f,
                            right = width,
                            bottom = height,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                        ),
                    )
                    w = width
                    h = height
                    r = radius
                }
                return path
            }
        }
    }

    // 统一全应用冻结 + 1/4 分辨率 3 级预烘焙微金字塔（0 逐帧高斯重算，仅 GPU 纹理 alpha 叠画）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val currentBookId = heroState.retainedReaderBookIdState.value
                val isClosingNow = heroState.activeReaderBookIdState.value == null
                val retiringList = heroState.retiringHeroFlights
                val curTab = settledDisplayTabState.intValue
                val isTabSlidingNow = isTabPagerTransitioningState.value
                var retiringMaxDepth = 0f
                var hasRetiringOnCurTab = false
                for (i in retiringList.indices) {
                    val f = retiringList[i]
                    if (f.originTabIndex == curTab) {
                        hasRetiringOnCurTab = true
                        val d = f.backdropDepth.value.coerceIn(0f, 1f)
                        if (d > retiringMaxDepth) retiringMaxDepth = d
                    }
                }
                val hasActiveRetiringDepth = !isTabSlidingNow && hasRetiringOnCurTab
                val hasOpenDetail = chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                    chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
                val primaryDetailDepth = if (hasOpenDetail) {
                    chromeState.homeSearchFlipHost.detailHeroBackdropDepthState.floatValue.coerceIn(0f, 1f)
                } else {
                    0f
                }
                var retiringDetailMaxDepth = 0f
                val retiringDetailList = chromeState.homeSearchFlipHost.retiringDetailFlights
                for (i in retiringDetailList.indices) {
                    val d = retiringDetailList[i].progress.value.coerceIn(0f, 1f)
                    if (d > retiringDetailMaxDepth) retiringDetailMaxDepth = d
                }
                val detailBackdropDepth = maxOf(primaryDetailDepth, retiringDetailMaxDepth)
                val hasActiveDetailDepth = detailBackdropDepth > 0.002f
                val isDetailObscuredNow = hasOpenDetail &&
                    primaryDetailDepth >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    !isThemeRevealing
                val isHeroObscuredNow = heroState.activeReaderBookIdState.value != null &&
                    currentBookId != null &&
                    !isThemeRevealing &&
                    heroState.launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true &&
                    heroState.heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    heroState.heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                val isReaderOpaqueNow = readerFullyOpaqueState?.value ?: readerFullyOpaque
                if (isReaderOpaqueNow || isHeroObscuredNow || isDetailObscuredNow) {
                    // Retain the already-baked sharp + 1/4-res 3-level blur pyramid while Reader or
                    // Online Comic Detail is opaque so Frame 0 of Close reuses warm GPU textures with
                    // 0ms live re-record & 0ms Gaussian blur bake!
                    return@drawWithContent
                }
                if ((currentBookId != null || hasActiveRetiringDepth || hasActiveDetailDepth) && !isThemeRevealing && !isTabSlidingNow) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val seriesOpenNow = chromeState.shelfSeriesSheetOpenState.value
                    val isDoubleBackSeriesCollapsing = currentBookId != null &&
                        isClosingNow &&
                        heroState.launchedFromSeriesSheetState.value &&
                        !seriesOpenNow
                    val primaryDepth = if (currentBookId != null) {
                        ((heroState.heroExpandX.value + heroState.heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val tAvg = maxOf(primaryDepth, retiringMaxDepth, detailBackdropDepth).coerceIn(0f, 1f)
                    // Fast double-back Series collapse: bypass per-frame full-screen sharp re-record +
                    // dual Gaussian blur re-bakes so the collapsing Series Modal & accelerating Hero run at 144fps!
                    val bypassFreeze = isDoubleBackSeriesCollapsing ||
                        (tAvg <= 0.004f && (heroBlurPyramidEffects == null || isPowerSave))
                    if (wPx > 0 && hPx > 0 && !bypassFreeze) {
                        val sizeInt = IntSize(wPx, hPx)
                        val dsW = (wPx / 4).coerceAtLeast(1)
                        val dsH = (hPx / 4).coerceAtLeast(1)
                        val curWashSeedValue = palette.primary.value
                        // Preserve Online Detail's already-warm backdrop freeze while Reader opens over
                        // an opaque Detail page, so returning Reader -> Detail -> Online Feed reuses the
                        // warm Online Feed textures with 0ms re-record instead of spiking 27.7ms on exit!
                        val activeDetailFreezeChSuffix = if (hasOpenDetail && currentBookId != null) {
                            val chIdx = chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value[currentBookId]
                                ?: heroState.launchedChapterOverrideState.value
                                    ?.takeIf { it.first == currentBookId }
                                    ?.second
                                ?: -1
                            if (chIdx >= 0) ":ch=$chIdx" else ""
                        } else {
                            ""
                        }
                        val activeHeroFreezeKey = when {
                            hasOpenDetail && primaryDetailDepth >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD -> {
                                val detailId = chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value?.launchId
                                    ?: chromeState.homeSearchFlipHost.activeDetailLaunchIdState.longValue
                                "detail:$detailId$activeDetailFreezeChSuffix"
                            }
                            currentBookId != null -> "book:$currentBookId:${heroState.openSessionNonceState.intValue}"
                            hasOpenDetail -> {
                                val detailId = chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value?.launchId
                                    ?: chromeState.homeSearchFlipHost.activeDetailLaunchIdState.longValue
                                "detail:$detailId$activeDetailFreezeChSuffix"
                            }
                            else -> heroUnifiedFreezeState.bookId
                        }
                        val hasAnyRetiringNow = retiringList.isNotEmpty() || retiringDetailList.isNotEmpty()
                        val canReuse = heroUnifiedFreezeState.recorded &&
                            heroUnifiedFreezeState.bookId == activeHeroFreezeKey &&
                            heroUnifiedFreezeState.seriesOpen == seriesOpenNow &&
                            heroUnifiedFreezeState.isLight == isLight &&
                            heroUnifiedFreezeState.washSeedValue == curWashSeedValue &&
                            heroUnifiedFreezeState.tab == curTab &&
                            heroUnifiedFreezeState.size == sizeInt
                        val effects = heroBlurPyramidEffects
                        if (!canReuse) {
                            heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            heroUnifiedSharpLayer.renderEffect = null
                            // Keep retiring book/detail resting covers visible (`alpha = 1f`) inside the
                            // frozen snapshot so switching Book A -> Book B NEVER leaves a black hole for A!
                            chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = true
                            try {
                                heroUnifiedSharpLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                            } finally {
                                chromeState.homeSearchFlipHost.suppressRetiringHideDuringFreezeRef[0] = false
                            }
                            heroUnifiedFreezeState.bakedQuarter = false
                            heroUnifiedFreezeState.bakedL1 = false
                            heroUnifiedFreezeState.bakedL2 = false
                            heroUnifiedFreezeState.bakedL3 = false
                            heroUnifiedFreezeState.clearBitmaps()
                            heroUnifiedFreezeState.bakeGen++
                            if (effects == null || isPowerSave) {
                                heroUnifiedBlurL1Layer.renderEffect = null
                                heroUnifiedBlurL2Layer.renderEffect = null
                                heroUnifiedBlurL3Layer.renderEffect = null
                            }
                            heroUnifiedFreezeState.recorded = true
                            heroUnifiedFreezeState.bookId = activeHeroFreezeKey
                            heroUnifiedFreezeState.recordedWithRetiring = hasAnyRetiringNow
                            heroUnifiedFreezeState.seriesOpen = seriesOpenNow
                            heroUnifiedFreezeState.isLight = isLight
                            heroUnifiedFreezeState.washSeedValue = curWashSeedValue
                            heroUnifiedFreezeState.tab = curTab
                            heroUnifiedFreezeState.size = sizeInt
                            heroUnifiedFreezeState.dsWidth = dsW
                            heroUnifiedFreezeState.dsHeight = dsH
                            heroUnifiedFreezeState.recordedGenState.intValue++
                        }
                        if (effects != null && !isPowerSave && tAvg > 0.004f) {
                            val dsSizeNow = IntSize(heroUnifiedFreezeState.dsWidth, heroUnifiedFreezeState.dsHeight)
                            if (!heroUnifiedFreezeState.bakedQuarter) {
                                val sxInit = dsSizeNow.width.toFloat() / wPx.toFloat()
                                val syInit = dsSizeNow.height.toFloat() / hPx.toFloat()
                                heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                heroUnifiedSharpQuarterLayer.clip = true
                                heroUnifiedSharpQuarterLayer.renderEffect = null
                                heroUnifiedSharpQuarterLayer.record(size = dsSizeNow) {
                                    drawRect(color = palette.background)
                                    scale(scaleX = sxInit, scaleY = syInit, pivot = Offset.Zero) {
                                        drawLayer(heroUnifiedSharpLayer)
                                    }
                                }
                                heroUnifiedFreezeState.bakedQuarter = true
                            }
                            fun bakeLevel(
                                scratch: GraphicsLayer,
                                layer: GraphicsLayer,
                                effect: androidx.compose.ui.graphics.RenderEffect,
                            ) {
                                // Each pyramid level owns its own dedicated Auto scratch layer so baking
                                // L2/L3 NEVER mutates or invalidates L1/L2's recorded DisplayList, and
                                // samples the pre-downsampled 270x600 quarter layer (16x less GPU bandwidth!).
                                scratch.compositingStrategy = LayerCompositingStrategy.Auto
                                scratch.clip = true
                                scratch.renderEffect = effect
                                scratch.record(size = dsSizeNow) {
                                    drawLayer(heroUnifiedSharpQuarterLayer)
                                }
                                layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                layer.clip = true
                                layer.renderEffect = null
                                layer.alpha = 1f
                                layer.record(size = dsSizeNow) {
                                    drawLayer(scratch)
                                }
                            }
                            // 懒烘焙模糊金字塔：首帧 (tAvg <= 0.004f) 仅录 sharp 层；
                            // 关书首帧 (tAvg >= 0.90f) L3 已接近 100% 不透明，先只烘焙 L3，待 tAvg 落入 0.90f 下再错峰烘焙 L2，
                            // 避免关书首帧同帧录制 sharp + 双级高斯模糊 (L2+L3) 造成掉帧尖峰！
                            val needL1 = tAvg < 0.72f
                            val needL2 = tAvg in 0.14f..0.90f
                            val needL3 = tAvg >= 0.45f
                            // Cap lazy pyramid bakes to at most ONE Gaussian level per frame, AND
                            // never stack L1 Gaussian blur onto the same VSync that just recorded
                            // the full 1080x2400 sharp + 270x600 quarter textures on an opening Hero!
                            var bakedLevelThisFrame = !canReuse && tAvg < 0.18f
                            if (needL3 && !heroUnifiedFreezeState.bakedL3 && tAvg >= 0.52f) {
                                bakeLevel(heroBlurScratchL3, heroUnifiedBlurL3Layer, effects[2])
                                heroUnifiedFreezeState.bakedL3 = true
                                bakedLevelThisFrame = true
                            }
                            if (!bakedLevelThisFrame && needL1 && !heroUnifiedFreezeState.bakedL1) {
                                bakeLevel(heroBlurScratchL1, heroUnifiedBlurL1Layer, effects[0])
                                heroUnifiedFreezeState.bakedL1 = true
                                bakedLevelThisFrame = true
                            }
                            if (!bakedLevelThisFrame && needL2 && !heroUnifiedFreezeState.bakedL2) {
                                bakeLevel(heroBlurScratchL2, heroUnifiedBlurL2Layer, effects[1])
                                heroUnifiedFreezeState.bakedL2 = true
                                bakedLevelThisFrame = true
                            }
                            if (!bakedLevelThisFrame && needL3 && !heroUnifiedFreezeState.bakedL3) {
                                bakeLevel(heroBlurScratchL3, heroUnifiedBlurL3Layer, effects[2])
                                heroUnifiedFreezeState.bakedL3 = true
                            }
                            val upX = wPx.toFloat() / heroUnifiedFreezeState.dsWidth.toFloat()
                            val upY = hPx.toFloat() / heroUnifiedFreezeState.dsHeight.toFloat()
                            fun smooth01(v: Float): Float {
                                val c = v.coerceIn(0f, 1f)
                                return c * c * (3f - 2f * c)
                            }
                            // App-launch depth sink-in: background UI smoothly recedes inward (~5.5%) with
                            // matching physical screen rounded corners (zero sharp 90-degree corners!).
                            val sinkDepth = smooth01(tAvg)
                            val sinkScale = 1f - 0.055f * sinkDepth
                            val sinkPivot = Offset(size.width * 0.5f, size.height * 0.5f)
                            val sinkCornerPx = (screenCornerRadiusPx * smooth01((tAvg / 0.30f).coerceIn(0f, 1f)))
                                .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                            drawRect(
                                color = if (isLight) {
                                    lerpColor(palette.background, Color(0xFF141820), 0.12f * sinkDepth)
                                } else {
                                    Color.Black
                                },
                            )
                            scale(scaleX = sinkScale, scaleY = sinkScale, pivot = sinkPivot) {
                                val l1BmpNow = heroUnifiedFreezeState.l1Bitmap
                                val l2BmpNow = heroUnifiedFreezeState.l2Bitmap
                                val l3BmpNow = heroUnifiedFreezeState.l3Bitmap
                                val drawBlurredLayers: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                                    when {
                                        tAvg < 0.18f -> {
                                            val u = smooth01((tAvg - 0.004f) / 0.176f)
                                            drawLayer(heroUnifiedSharpLayer)
                                            if (l1BmpNow != null) {
                                                drawImage(
                                                    image = l1BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = u,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else if (heroUnifiedFreezeState.bakedL1) {
                                                heroUnifiedBlurL1Layer.alpha = u
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroUnifiedBlurL1Layer)
                                                }
                                            }
                                        }
                                        tAvg < 0.52f -> {
                                            val u = smooth01((tAvg - 0.18f) / 0.34f)
                                            if (l1BmpNow != null) {
                                                drawImage(
                                                    image = l1BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = 1f,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else {
                                                heroUnifiedBlurL1Layer.alpha = 1f
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroUnifiedBlurL1Layer)
                                                }
                                            }
                                            if (l2BmpNow != null) {
                                                drawImage(
                                                    image = l2BmpNow,
                                                    dstSize = sizeInt,
                                                    alpha = u,
                                                    filterQuality = FilterQuality.Low,
                                                )
                                            } else {
                                                heroUnifiedBlurL2Layer.alpha = u
                                                scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                    drawLayer(heroUnifiedBlurL2Layer)
                                                }
                                            }
                                        }
                                        else -> {
                                            val u = smooth01((tAvg - 0.52f) / 0.48f)
                                            // Above u >= 0.90 (tAvg >= 0.88), L3 is already effectively opaque:
                                            // skip drawing L2 underneath to save a full 1080x2400 upscaled GPU pass!
                                            if ((l2BmpNow != null || heroUnifiedFreezeState.bakedL2) && u < 0.90f) {
                                                if (l2BmpNow != null) {
                                                    drawImage(
                                                        image = l2BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = 1f,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroUnifiedBlurL2Layer.alpha = 1f
                                                    scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                        drawLayer(heroUnifiedBlurL2Layer)
                                                    }
                                                }
                                                if (l3BmpNow != null) {
                                                    drawImage(
                                                        image = l3BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = u,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroUnifiedBlurL3Layer.alpha = u
                                                    scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                        drawLayer(heroUnifiedBlurL3Layer)
                                                    }
                                                }
                                            } else {
                                                if (l3BmpNow != null) {
                                                    drawImage(
                                                        image = l3BmpNow,
                                                        dstSize = sizeInt,
                                                        alpha = 1f,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else {
                                                    heroUnifiedBlurL3Layer.alpha = 1f
                                                    scale(scaleX = upX, scaleY = upY, pivot = Offset.Zero) {
                                                        drawLayer(heroUnifiedBlurL3Layer)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (sinkCornerPx > 1f) {
                                    clipPath(
                                        sinkClipCache.obtain(size.width, size.height, sinkCornerPx),
                                    ) {
                                        drawBlurredLayers()
                                    }
                                } else {
                                    drawBlurredLayers()
                                }
                            }
                            val depthScrimAlpha = (if (isLight) 0.045f else 0.08f) * sinkDepth
                            if (depthScrimAlpha > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = depthScrimAlpha))
                            }
                        } else {
                            val sinkDepth = tAvg.coerceIn(0f, 1f)
                            if (sinkDepth > 0.004f) {
                                val sinkScale = 1f - 0.055f * sinkDepth
                                val sinkCornerPx = (screenCornerRadiusPx * (sinkDepth / 0.30f).coerceIn(0f, 1f))
                                    .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                                drawRect(
                                    color = if (isLight) {
                                        lerpColor(palette.background, Color(0xFF141820), 0.12f * sinkDepth)
                                    } else {
                                        Color.Black
                                    },
                                )
                                scale(
                                    scaleX = sinkScale,
                                    scaleY = sinkScale,
                                    pivot = Offset(size.width * 0.5f, size.height * 0.5f),
                                ) {
                                    if (sinkCornerPx > 1f) {
                                        clipPath(
                                            sinkClipCache.obtain(size.width, size.height, sinkCornerPx),
                                        ) {
                                            drawLayer(heroUnifiedSharpLayer)
                                        }
                                    } else {
                                        drawLayer(heroUnifiedSharpLayer)
                                    }
                                }
                            } else {
                                drawLayer(heroUnifiedSharpLayer)
                            }
                        }
                        return@drawWithContent
                    }
                }
                if (heroUnifiedFreezeState.recorded) {
                    heroUnifiedFreezeState.recorded = false
                    heroUnifiedFreezeState.bookId = null
                    heroUnifiedFreezeState.recordedWithRetiring = false
                    heroUnifiedFreezeState.bakedL1 = false
                    heroUnifiedFreezeState.bakedL2 = false
                    heroUnifiedFreezeState.bakedL3 = false
                    heroUnifiedFreezeState.clearBitmaps()
                    heroUnifiedFreezeState.bakeGen++
                    heroUnifiedSharpLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    heroUnifiedSharpQuarterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    for (sc in arrayOf(heroBlurScratchL1, heroBlurScratchL2, heroBlurScratchL3)) {
                        sc.renderEffect = null
                        sc.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    for (lvl in arrayOf(heroUnifiedBlurL1Layer, heroUnifiedBlurL2Layer, heroUnifiedBlurL3Layer)) {
                        lvl.renderEffect = null
                        lvl.alpha = 1f
                        lvl.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                }
                drawContent()
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (isThemeRevealing) {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sizeInt = IntSize(wPx, hPx)
                            val canReuse = themeRevealCacheState.recorded &&
                                themeRevealCacheState.recordedLight == isLight &&
                                themeRevealCacheState.recordedSize == sizeInt
                            if (!canReuse) {
                                themeRevealCacheLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                themeRevealCacheLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                                themeRevealCacheState.recorded = true
                                themeRevealCacheState.recordedLight = isLight
                                themeRevealCacheState.recordedSize = sizeInt
                            }
                            drawLayer(themeRevealCacheLayer)
                            return@drawWithContent
                        }
                    } else if (themeRevealCacheState.recorded) {
                        themeRevealCacheState.recorded = false
                        themeRevealCacheLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    val currentBookId = heroState.retainedReaderBookIdState.value
                    val isDoubleBackSeriesCollapsing = currentBookId != null &&
                        heroState.activeReaderBookIdState.value == null &&
                        heroState.launchedFromSeriesSheetState.value &&
                        !chromeState.shelfSeriesSheetOpenState.value
                    val isSeriesFreezeActive = (chromeState.shelfSeriesSheetRenderedState.value || isDoubleBackSeriesCollapsing) &&
                        chromeState.selectedTabState.intValue == 1 &&
                        !isTabPagerTransitioningState.value
                    val isFolderImportFreezeActive = chromeState.folderImportPresentingState.value &&
                        !isTabPagerTransitioningState.value
                    // 系列弹窗与文件夹导入弹窗均驻留于 MainSubpagesAndDockLayer（位于本层之外、外层 heroUnifiedSharpLayer 之内）：
                    // 弹窗展开/浏览/收拢全程冻结底层 99 本书架/在读页为单张 Offscreen 纹理，避免 60~100 帧弹窗形变期反复重绘底层页面。
                    val shouldFreezeForHero = (isSeriesFreezeActive || isFolderImportFreezeActive) && !isThemeRevealing
                    if (shouldFreezeForHero) {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sizeInt = IntSize(wPx, hPx)
                            val seriesOpenNow = chromeState.shelfSeriesSheetOpenState.value
                            val booksId = System.identityHashCode(displayTabBooks)
                            val curTab = settledDisplayTabState.intValue
                            val booksMatch = heroBgFreezeState.booksIdentity == booksId ||
                                (currentBookId != null && heroState.launchedFromSeriesSheetState.value)
                            val canReuse = heroBgFreezeState.recorded &&
                                heroBgFreezeState.bookId == null &&
                                heroBgFreezeState.seriesOpen == seriesOpenNow &&
                                booksMatch &&
                                heroBgFreezeState.isLight == isLight &&
                                heroBgFreezeState.tab == curTab &&
                                heroBgFreezeState.size == sizeInt
                            if (!canReuse) {
                                heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                heroBgFreezeLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                                heroBgFreezeState.recorded = true
                                heroBgFreezeState.bookId = null
                                heroBgFreezeState.seriesOpen = seriesOpenNow
                                heroBgFreezeState.booksIdentity = booksId
                                heroBgFreezeState.isLight = isLight
                                heroBgFreezeState.tab = curTab
                                heroBgFreezeState.size = sizeInt
                            }
                            drawLayer(heroBgFreezeLayer)
                            return@drawWithContent
                        }
                    }
                    if (heroBgFreezeState.recorded) {
                        heroBgFreezeState.recorded = false
                        heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    drawContent()
                },
        ) {
            innerFrozenContent()
        }
        chromeAndSubpagesContent()
    }
}

/**
 * Mounts `MainReaderPrewarmEffects` and `MainReaderHeroOverlay` cleanly in one dedicated host.
 */
@Composable
internal fun MainReaderHeroOverlayHost(
    viewModel: AppViewModel,
    heroState: MainReaderHeroState,
    chromeState: MainChromeAndDockState,
    tabCoord: TabTransitionCoordinator,
    books: List<BookEntry>,
    style: ReadingStyle,
    glassReadingStyle: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    dynamicSeed: Color?,
    rootDensity: Density,
    context: Context,
    isRobolectric: Boolean,
    readyForInitialPrewarm: Boolean,
    ambientHeroBook: BookEntry?,
    isThemeRevealingState: State<Boolean>,
    isTabPagerTransitioningState: State<Boolean>,
    resolveRootSizePx: () -> Pair<Float, Float>,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
    onPickFontFile: () -> Unit,
) {
    val retainedId = heroState.retainedReaderBookIdState.value
    val openSessionNonce = heroState.openSessionNonceState.intValue
    val annotationJumpTarget = heroState.launchAnnotationJumpTargetState.value
    val chapterOverride = heroState.launchedChapterOverrideState.value
    val transientOnlineBook by viewModel.transientOnlineBook.collectAsState()
    val recentTransientBooks by viewModel.recentTransientBooks.collectAsState()
    val displayedReaderBook = remember(books, transientOnlineBook, recentTransientBooks, retainedId, openSessionNonce, annotationJumpTarget, chapterOverride) {
        val rawBase = retainedId?.let { id ->
            books.firstOrNull { it.id == id }
                ?: transientOnlineBook?.takeIf { it.id == id }
                ?: recentTransientBooks.firstOrNull { it.id == id }
        } ?: return@remember null
        val pendingPatch = viewModel.peekPendingBookProgress(rawBase.id)
        val base = if (pendingPatch != null) {
            viewModel.applyProgressPatch(rawBase, pendingPatch)
        } else {
            rawBase
        }
        if (annotationJumpTarget != null && annotationJumpTarget.bookId == base.id) {
            base.copy(
                currentChapterIndex = annotationJumpTarget.chapterIndex,
                currentPage = annotationJumpTarget.page,
                pageCount = annotationJumpTarget.pageCount,
            )
        } else if (chapterOverride != null && chapterOverride.first == base.id) {
            val targetCh = chapterOverride.second.coerceIn(0, (base.chapters.size - 1).coerceAtLeast(0))
            base.copy(
                currentChapterIndex = targetCh,
                currentPage = if (base.currentChapterIndex == targetCh) base.currentPage else 0,
            )
        } else {
            base
        }
    }
    val displayedReaderBookState = rememberUpdatedState(displayedReaderBook)

    MainReaderPrewarmEffects(
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        books = books,
        style = style,
        isLight = isLight,
        dynamicSeed = dynamicSeed,
        palette = palette,
        resolveRootSizePx = resolveRootSizePx,
        rootDensity = rootDensity,
        context = context,
        isRobolectric = isRobolectric,
        readyForInitialPrewarm = readyForInitialPrewarm,
        ambientHeroBook = ambientHeroBook,
        glassReadingStyle = glassReadingStyle,
        isThemeRevealingState = isThemeRevealingState,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
    )

    RetiringHeroFlightOverlayLayer(
        retiringFlights = heroState.retiringHeroFlights,
        tabCoord = tabCoord,
        palette = palette,
        resolveRootSizePx = resolveRootSizePx,
        rootDensity = rootDensity,
        isLight = isLight,
    )

    MainReaderHeroOverlay(
        viewModel = viewModel,
        style = style,
        palette = palette,
        isLight = isLight,
        dynamicSeed = dynamicSeed,
        rootDensity = rootDensity,
        resolveRootSizePx = resolveRootSizePx,
        displayedReaderBookState = displayedReaderBookState,
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
        launchSourceRectState = heroState.launchSourceRectState,
        launchSlotKindState = heroState.launchSlotKindState,
        launchAnnotationSpecState = heroState.launchAnnotationSpecState,
        launchAnnotationJumpTargetState = heroState.launchAnnotationJumpTargetState,
        launchedChapterOverrideState = heroState.launchedChapterOverrideState,
        launchOriginTabState = heroState.launchOriginTabState,
        tabCoord = tabCoord,
        launchedFromSeriesSheetState = heroState.launchedFromSeriesSheetState,
        selectedTabState = chromeState.selectedTabState,
        showStatsDetailState = chromeState.showStatsDetailState,
        showImportPageState = chromeState.showImportPageState,
        shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
        shelfDismissSeriesRef = chromeState.shelfDismissSeriesRef,
        shelfBookBoundsResolverState = heroState.shelfBookBoundsResolverState,
        shelfClosingAlphaResolverState = heroState.shelfClosingAlphaResolverState,
        shelfClipBoundsResolverState = heroState.shelfClipBoundsResolverState,
        shelfSeriesLeadBookResolverState = heroState.shelfSeriesLeadBookResolverState,
        shelfIsGrid3State = heroState.shelfIsGrid3State,
        heroExpandX = heroState.heroExpandX,
        heroExpandY = heroState.heroExpandY,
        readerContentReveal = heroState.readerContentReveal,
        readerExpandSettledState = heroState.readerExpandSettledState,
        heroMountReaderState = heroState.heroMountReaderState,
        readerFirstContentReadyState = heroState.readerFirstContentReadyState,
        doubleBackRetargetAnim = heroState.doubleBackRetargetAnim,
        onSaveImageToGallery = onSaveImageToGallery,
        onImportFontClick = onPickFontFile,
        isFadeClosingToDetailState = heroState.isFadeClosingToDetailState,
        openSessionNonce = heroState.openSessionNonceState.intValue,
        isOnlineComicDetailOpenProvider = {
            chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
        },
    )
}

/**
 * Isolated recomposition host for the full-screen Apple Music Liquid Glass Audiobook Player:
 * collects `audiobookState`, `audiobookPlayerExpanded`, and `audiobookMorphAnchorRect` locally
 * so TTS ticks & open/close morphs never recompose `SQuartorRootApp` or the 4 Tab screens!
 */
@Composable
internal fun MainAudiobookFullScreenHost(
    viewModel: AppViewModel,
    activeBook: BookEntry?,
    activeBookState: State<BookEntry?>? = null,
    heroState: MainReaderHeroState,
    palette: AppPalette,
    activeRootGlassBackdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
) {
    val resolvedActiveBook = activeBookState?.value ?: activeBook
    val audiobookState by viewModel.audiobookState.collectAsState()
    val audiobookPlayerExpanded by viewModel.audiobookPlayerExpanded.collectAsState()
    val audiobookMorphAnchorRect by viewModel.audiobookMorphAnchorRect.collectAsState()
    val isReaderOrigin = resolvedActiveBook != null || heroState.retainedReaderBookIdState.value != null

    AudiobookPlayerFullScreenOverlay(
        visible = audiobookPlayerExpanded && audiobookState.active,
        state = audiobookState,
        fallbackBook = resolvedActiveBook,
        palette = palette,
        anchorBoundsInRoot = audiobookMorphAnchorRect,
        onCollapseMorphFinished = viewModel::onAudiobookCollapseMorphFinished,
        onMinimize = viewModel::minimizeAudiobookPlayer,
        onStopAndClose = viewModel::stopAudiobook,
        onTogglePlayPause = { viewModel.audiobookManager.togglePlayPause() },
        onSkipSentence = { viewModel.audiobookManager.skipSentence(it) },
        onSkipChapter = { viewModel.audiobookManager.skipChapter(it) },
        onSeekSentence = { viewModel.audiobookManager.seekToSentence(it) },
        onSetSpeechRate = viewModel::setAudiobookSpeechRate,
        onSetSleepTimer = { mins, chEnd -> viewModel.audiobookManager.setSleepTimer(mins, chEnd) },
        onSelectVoice = viewModel::selectAudiobookVoice,
        onSetFollowHighlight = viewModel::setAudiobookFollowHighlight,
        sourceCapsuleAlphaState = heroState.audiobookSourceCapsuleAlphaState,
        backdrop = if (isReaderOrigin) heroState.activeReaderBackdropState.value else activeRootGlassBackdrop,
        originStyle = if (isReaderOrigin) AudiobookMorphOriginStyle.ReaderStrip else AudiobookMorphOriginStyle.HomeMiniBar,
        originIsLight = if (isReaderOrigin) !heroState.activeReaderPaperDarkState.value else palette.isLight,
        anchorCoverBoundsInRoot = heroState.audiobookAnchorCoverBoundsState.value,
        expandProgressState = heroState.audiobookExpandProgressState,
        modifier = modifier,
    )
}
