package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.CbzStreamEngine
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.MobiStreamEngine
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.readBookChapterBlocksSync
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.isRobolectricRuntime
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.convertReaderBlocksForScript
import com.squartor.reader.ui.reader.decodeReaderImageBitmap
import com.squartor.reader.ui.reader.resolveEffectiveReaderPalette
import com.squartor.reader.ui.reader.resolvePageIndexForAnchor
import com.squartor.reader.ui.reader.resolveReaderHorizontalMarginPx
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single-item adaptive-height Zoom Modal powered by the exact same iOS 26 [StatsAnnotationsZoomEngine]
 * flight & interactive dismiss physics (push/pop aspect lead-lag, grab-point pull-to-dismiss,
 * edge-swipe-back, 144Hz tracking spring, velocity-carrying arc landing, and covered-page depth
 * recession). Target height fits strictly to the clicked annotation item's actual content volume
 * (short bookmarks stay compact & centered; rich notes/quotes or manga pages expand proportionally).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsAnnotationItemZoomModal(
    visible: Boolean,
    item: StatsAnnotationWallItem?,
    sourceRectInRoot: Rect?,
    bookCoverThumb: ImageBitmap?,
    preloadedMangaThumb: ImageBitmap? = null,
    nowMillis: Long,
    @Suppress("UNUSED_PARAMETER") colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    canDelete: Boolean,
    onZoomDepthChanged: (Float) -> Unit = {},
    onOpenInReader: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    onCopyItem: (StatsAnnotationWallItem) -> Unit,
    onExportItem: (StatsAnnotationWallItem) -> Unit,
    onDeleteItem: (StatsAnnotationWallItem) -> Unit,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
    suppressCardForHeroRedirect: Boolean = false,
) {
    val retainedItemRef = remember { arrayOfNulls<StatsAnnotationWallItem>(1) }
    val retainedRectRef = remember { arrayOfNulls<Rect>(1) }
    val retainedCoverRef = remember { arrayOfNulls<ImageBitmap>(1) }
    val retainedMangaRef = remember { arrayOfNulls<ImageBitmap>(1) }
    if (item != null) {
        retainedItemRef[0] = item
        retainedCoverRef[0] = bookCoverThumb
        retainedMangaRef[0] = preloadedMangaThumb
    }
    if (sourceRectInRoot != null && !sourceRectInRoot.isEmpty) {
        retainedRectRef[0] = sourceRectInRoot
    }
    val activeItem = item ?: retainedItemRef[0] ?: return
    val activeCover = if (item != null) bookCoverThumb else retainedCoverRef[0]
    val isMangaPolaroid = activeItem.isMangaBook && activeItem.kind == StatsAnnotationItemKind.Bookmark
    val rawInitialManga = if (item != null) preloadedMangaThumb else retainedMangaRef[0]
    val initialManga = rawInitialManga ?: if (isMangaPolaroid) {
        peekCachedStatsMangaBookmarkThumb(activeItem.book.id, activeItem.chapterIndex, activeItem.pageIndex)
    } else {
        null
    }

    val resolvedMangaBitmap by produceState<ImageBitmap?>(
        initialValue = initialManga,
        activeItem.key,
        initialManga,
        isMangaPolaroid,
    ) {
        value = initialManga
        if (isMangaPolaroid && initialManga == null) {
            val resolver = resolveMangaBookmarkThumb ?: ::resolveStatsMangaBookmarkThumb
            value = resolver(activeItem.book, activeItem.chapterIndex, activeItem.pageIndex)
        }
    }

    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val latestOnZoomDepthChanged by rememberUpdatedState(onZoomDepthChanged)
    val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val latestOnDismissFinished by rememberUpdatedState(onDismissFinished)

    val flightProgress = remember { Animatable(0f) }
    val departureProgress = remember { Animatable(0f) }
    val carryX = remember { Animatable(0f) }
    val carryY = remember { Animatable(0f) }
    val deleteDissolveAnim = remember { Animatable(0f) }

    var isMounted by remember { mutableStateOf(visible) }
    var isOpeningFlight by remember { mutableStateOf(true) }
    var lastFlightItemKey by remember { mutableStateOf<String?>(null) }
    var activeDeparture by remember { mutableStateOf<Ios26ZoomDeparture?>(null) }
    var liveDragFrame by remember { mutableStateOf<Ios26ZoomFrame?>(null) }
    var liveDragProgress by remember { mutableFloatStateOf(1f) }
    var activeDragGesture by remember { mutableStateOf<Ios26DismissGesture?>(null) }
    var pendingInteractiveCommit by remember { mutableStateOf(false) }
    var isDeletingDissolve by remember { mutableStateOf(false) }
    var deleteArmed by remember { mutableStateOf(false) }

    LaunchedEffect(activeItem.key, visible) {
        deleteArmed = false
    }
    LaunchedEffect(deleteArmed) {
        if (deleteArmed) {
            delay(3200L)
            deleteArmed = false
        }
    }

    val horizontalChase = remember { Ios26SpringChase(0f) }
    var restingDragRect by remember { mutableStateOf(Rect.Zero) }
    var restingDragProgress by remember { mutableFloatStateOf(1f) }
    var dragAnchorRoot by remember { mutableStateOf(Offset.Zero) }
    var dragOriginHorizontalX by remember { mutableFloatStateOf(0f) }
    var dragTravelPx by remember { mutableFloatStateOf(0f) }
    var dragVerticalDeltaPx by remember { mutableFloatStateOf(0f) }
    var dragChaseTick by remember { mutableIntStateOf(0) }
    var activeCancelJob by remember { mutableStateOf<Job?>(null) }
    var activeFlightJob by remember { mutableStateOf<Job?>(null) }

    val passivePointerRootRef = remember { arrayOf(Offset.Zero) }
    val passiveVelocityTracker = remember { VelocityTracker() }
    val currentModalFrameRef = remember { arrayOf<Ios26ZoomFrame?>(null) }
    val currentRenderScaleRef = remember { floatArrayOf(1f) }
    val currentTargetRectRef = remember { arrayOf(Rect.Zero) }
    val currentSourceRectRef = remember { arrayOf(Rect.Zero) }

    fun publishDepth(depth: Float) {
        latestOnZoomDepthChanged(depth.coerceIn(0f, 1f))
    }

    DisposableEffect(Unit) {
        onDispose {
            latestOnZoomDepthChanged(0f)
        }
    }

    // 144Hz tracking-spring loop while interactively holding the expanded card
    LaunchedEffect(activeDragGesture) {
        if (activeDragGesture == null) return@LaunchedEffect
        var lastNanos = 0L
        while (activeDragGesture != null) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0.008f else ((frameNanos - lastNanos) * 1e-9f)
                lastNanos = frameNanos
                val gesture = activeDragGesture ?: return@withFrameNanos
                horizontalChase.step(dt)
                val (nextFrame, nextProg) = when (gesture) {
                    Ios26DismissGesture.Pan -> ios26PanDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalOffsetPx = horizontalChase.value,
                        anchor = dragAnchorRoot,
                        sourceCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP,
                        modalCornerDp = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP,
                    )
                    Ios26DismissGesture.BackSwipe -> ios26BackSwipeDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalTrackedPx = horizontalChase.value,
                        verticalDeltaPx = dragVerticalDeltaPx,
                        anchor = dragAnchorRoot,
                        sourceCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP,
                        modalCornerDp = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP,
                    )
                }
                liveDragFrame = nextFrame
                liveDragProgress = nextProg
                publishDepth(nextProg)
                dragChaseTick += 1
            }
        }
    }

    fun beginInteractiveDrag(gesture: Ios26DismissGesture, anchorInRoot: Offset) {
        if (!visible || pendingInteractiveCommit) return
        activeCancelJob?.cancel()
        activeCancelJob = null
        activeFlightJob?.cancel()
        activeFlightJob = null
        val curFrame = currentModalFrameRef[0]
        val restRect = curFrame?.rect?.takeIf { !it.isEmpty }
            ?: currentTargetRectRef[0].takeIf { !it.isEmpty }
            ?: return
        val curProg = when {
            liveDragFrame != null -> liveDragProgress
            activeDeparture != null -> {
                val dep = activeDeparture!!
                val u = departureProgress.value.coerceIn(0f, 1f)
                if (dep.toSource) dep.progress * (1f - u) else dep.progress + (1f - dep.progress) * u
            }
            else -> flightProgress.value.coerceIn(0f, 1f)
        }.coerceAtLeast(0.05f)

        activeDeparture = null
        restingDragRect = restRect
        restingDragProgress = curProg
        dragAnchorRoot = anchorInRoot
        dragOriginHorizontalX = anchorInRoot.x
        dragTravelPx = 0f
        dragVerticalDeltaPx = 0f
        horizontalChase.snapTo(0f)
        activeDragGesture = gesture
    }

    fun updateInteractivePanDelta(deltaY: Float, pointerRoot: Offset) {
        if (activeDragGesture != Ios26DismissGesture.Pan) return
        dragTravelPx = (dragTravelPx + deltaY).coerceAtLeast(0f)
        if (dragTravelPx > 0f) {
            horizontalChase.target = ios26CrossAxisOffset(pointerRoot.x - dragOriginHorizontalX, restingDragRect.width)
        } else {
            dragOriginHorizontalX = pointerRoot.x
            horizontalChase.target = 0f
        }
        val (nextFrame, nextProg) = ios26PanDismissedFrame(
            restingRect = restingDragRect,
            restingProgress = restingDragProgress,
            travelPx = dragTravelPx,
            horizontalOffsetPx = horizontalChase.value,
            anchor = dragAnchorRoot,
            sourceCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP,
            modalCornerDp = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP,
        )
        liveDragFrame = nextFrame
        liveDragProgress = nextProg
        publishDepth(nextProg)
    }

    fun updateInteractiveBackSwipe(pointerRoot: Offset) {
        if (activeDragGesture != Ios26DismissGesture.BackSwipe) return
        dragTravelPx = (pointerRoot.x - dragAnchorRoot.x).coerceAtLeast(0f)
        dragVerticalDeltaPx = pointerRoot.y - dragAnchorRoot.y
        horizontalChase.target = pointerRoot.x - dragOriginHorizontalX
        val (nextFrame, nextProg) = ios26BackSwipeDismissedFrame(
            restingRect = restingDragRect,
            restingProgress = restingDragProgress,
            travelPx = dragTravelPx,
            horizontalTrackedPx = horizontalChase.value,
            verticalDeltaPx = dragVerticalDeltaPx,
            anchor = dragAnchorRoot,
            sourceCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP,
            modalCornerDp = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP,
        )
        liveDragFrame = nextFrame
        liveDragProgress = nextProg
        publishDepth(nextProg)
    }

    fun endInteractiveDrag(velocityRoot: Offset) {
        val gesture = activeDragGesture ?: return
        activeDragGesture = null
        val heldFrame = liveDragFrame ?: currentModalFrameRef[0] ?: run {
            liveDragFrame = null
            return
        }
        val heldProgress = liveDragProgress.coerceIn(0.02f, 1f)
        val commit = when (gesture) {
            Ios26DismissGesture.Pan -> ios26ShouldCommitPan(
                travelPx = dragTravelPx,
                velocityYPxPerSec = velocityRoot.y,
                cardHeightPx = restingDragRect.height,
            )
            Ios26DismissGesture.BackSwipe -> ios26ShouldCommitBackSwipe(
                travelPx = dragTravelPx,
                velocityXPxPerSec = velocityRoot.x,
                cardWidthPx = restingDragRect.width,
            )
        }
        val releaseCarryVel = when (gesture) {
            Ios26DismissGesture.Pan -> Offset(
                x = horizontalChase.velocity.coerceIn(-1800f, 1800f),
                y = velocityRoot.y.coerceIn(-1200f, 2200f),
            )
            Ios26DismissGesture.BackSwipe -> Offset(
                x = horizontalChase.velocity.coerceIn(-1200f, 2400f),
                y = (ios26CrossAxisSlope(dragVerticalDeltaPx, restingDragRect.width) * velocityRoot.y)
                    .coerceIn(-1400f, 1400f),
            )
        }
        val departure = Ios26ZoomDeparture(
            frame = heldFrame,
            progress = heldProgress,
            toSource = commit,
            velocityPxPerSec = releaseCarryVel,
        )
        liveDragFrame = null
        activeDeparture = departure

        if (commit) {
            pendingInteractiveCommit = true
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            // Immediately drop `visible` so the scrim detaches and users can interrupt the landing
            // flight by tapping the same or another card with zero cooldown (matching Book Hero feel!).
            latestOnDismissRequest()
            val srcW = currentSourceRectRef[0].width.coerceAtLeast(1f)
            val tgtW = currentTargetRectRef[0].width.coerceAtLeast(1f)
            val remainingScale = ((heldFrame.rect.width - srcW) / tgtW).coerceAtLeast(0.05f)
            val speedWidthsPerSec = when (gesture) {
                Ios26DismissGesture.Pan -> 0f
                Ios26DismissGesture.BackSwipe -> (velocityRoot.x.coerceAtLeast(0f) / restingDragRect.width.coerceAtLeast(1f))
            }
            val rate = when (gesture) {
                Ios26DismissGesture.Pan -> 0f
                Ios26DismissGesture.BackSwipe -> Ios26ZoomSpec.SCALE_GAIN * velocityRoot.x.coerceAtLeast(0f) /
                    restingDragRect.width.coerceAtLeast(1f)
            }
            val commitSeed = ios26CommitVelocity(rate = rate, remainingScale = remainingScale)
            activeFlightJob?.cancel()
            activeFlightJob = scope.launch {
                departureProgress.snapTo(0f)
                carryX.snapTo(0f)
                carryY.snapTo(0f)
                val carryJobX = launch {
                    if (abs(releaseCarryVel.x) > 12f) {
                        carryX.animateTo(
                            targetValue = 0f,
                            animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                            initialVelocity = releaseCarryVel.x,
                        )
                    }
                }
                val carryJobY = launch {
                    if (abs(releaseCarryVel.y) > 12f) {
                        carryY.animateTo(
                            targetValue = 0f,
                            animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                            initialVelocity = releaseCarryVel.y,
                        )
                    }
                }
                departureProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = Ios26ZoomSpec.landingSpringSpec(speedWidthsPerSec),
                    initialVelocity = commitSeed,
                ) {
                    publishDepth(heldProgress * (1f - value.coerceIn(0f, 1f)))
                }
                carryJobX.cancel()
                carryJobY.cancel()
                publishDepth(0f)
                activeDeparture = null
                flightProgress.snapTo(0f)
                isMounted = false
                pendingInteractiveCommit = false
                latestOnDismissFinished()
            }
        } else {
            activeCancelJob?.cancel()
            activeCancelJob = scope.launch {
                departureProgress.snapTo(0f)
                departureProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = Ios26ZoomSpec.returnSpringSpec(),
                ) {
                    val u = value.coerceIn(0f, 1f)
                    publishDepth(heldProgress + (1f - heldProgress) * u)
                }
                activeDeparture = null
                flightProgress.snapTo(1f)
                publishDepth(1f)
            }
        }
    }

    // Programmatic open / close flight (exact iOS 26 pushSpringSpec + 100% interruptible bidirectional handoff)
    LaunchedEffect(visible, activeItem.key) {
        if (visible) {
            val switchedCard = lastFlightItemKey != null && lastFlightItemKey != activeItem.key
            val interruptedDeparture = activeDeparture
            lastFlightItemKey = activeItem.key
            isMounted = true
            isOpeningFlight = true
            pendingInteractiveCommit = false
            isDeletingDissolve = false
            deleteArmed = false
            activeDeparture = null
            liveDragFrame = null
            activeDragGesture = null
            activeCancelJob?.cancel()
            activeFlightJob?.cancel()
            deleteDissolveAnim.snapTo(0f)
            if (switchedCard) {
                flightProgress.snapTo(0f)
                publishDepth(0f)
            } else if (interruptedDeparture != null) {
                val u = departureProgress.value.coerceIn(0f, 1f)
                val liveProg = if (interruptedDeparture.toSource) {
                    interruptedDeparture.progress * (1f - u)
                } else {
                    interruptedDeparture.progress + (1f - interruptedDeparture.progress) * u
                }.coerceIn(0f, 1f)
                flightProgress.snapTo(liveProg)
                publishDepth(liveProg)
            }
            activeFlightJob = launch {
                flightProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = Ios26ZoomSpec.pushSpringSpec(),
                ) {
                    publishDepth(value)
                }
                publishDepth(1f)
            }
        } else if (isMounted && !pendingInteractiveCommit && !isDeletingDissolve) {
            isOpeningFlight = false
            deleteArmed = false
            activeDragGesture = null
            liveDragFrame = null
            activeDeparture = null
            activeCancelJob?.cancel()
            activeFlightJob?.cancel()
            activeFlightJob = launch {
                flightProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = Ios26ZoomSpec.popCloseSpringSpec(),
                ) {
                    publishDepth(value)
                }
                flightProgress.snapTo(0f)
                publishDepth(0f)
                isMounted = false
                latestOnDismissFinished()
            }
        }
    }

    fun handleDeleteButtonClick() {
        if (isDeletingDissolve) return
        if (!deleteArmed) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            deleteArmed = true
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        deleteArmed = false
        isDeletingDissolve = true
        pendingInteractiveCommit = true
        activeDragGesture = null
        liveDragFrame = null
        activeDeparture = null
        activeCancelJob?.cancel()
        activeFlightJob?.cancel()
        val startDepth = flightProgress.value.coerceIn(0f, 1f)
        val targetToDelete = activeItem
        activeFlightJob = scope.launch {
            deleteDissolveAnim.snapTo(0f)
            var deletedDispatched = false
            deleteDissolveAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            ) {
                val p = value.coerceIn(0f, 1f)
                publishDepth(startDepth * (1f - p))
                if (!deletedDispatched && p >= 0.45f) {
                    deletedDispatched = true
                    onDeleteItem(targetToDelete)
                }
            }
            if (!deletedDispatched) {
                onDeleteItem(targetToDelete)
            }
            publishDepth(0f)
            flightProgress.snapTo(0f)
            deleteDissolveAnim.snapTo(0f)
            isDeletingDissolve = false
            pendingInteractiveCommit = false
            isMounted = false
            latestOnDismissRequest()
            latestOnDismissFinished()
        }
    }

    BackHandler(enabled = visible && !isDeletingDissolve) {
        if (deleteArmed) {
            deleteArmed = false
        } else {
            onDismissRequest()
        }
    }

    if (!isMounted && !visible) return

    val cardSurface = remember(activeItem.kind, activeItem.highlightColorIndex, activeItem.isMangaBook, isDark) {
        resolveScrapbookCardSurfaceColor(item = activeItem, isDark = isDark)
    }
    val accentColor = remember(activeItem.highlightColorArgb, activeItem.highlightColorIndex, palette.primary, palette.accentText, isDark) {
        resolveScrapbookAccentColor(item = activeItem, palette = palette, isDark = isDark)
    }
    val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
    val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val subtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val hairlineColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.07f)
    val noteCalloutBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFF10131C).copy(alpha = 0.038f)
    val utilityOrbBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.055f)
    val heroSlotAlphaProvider = LocalHeroAnnotationSlotAlpha.current
    val readingStyle = LocalReadingStyle.current
    val appContext = LocalContext.current
    val isRobolectric = remember { isRobolectricRuntime() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(68f),
    ) {
        @Suppress("UNUSED_VARIABLE")
        val chaseTickRead = dragChaseTick
        val rootW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val rootH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val preloadStatusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
        val preloadCutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        val preloadSafeTopDp = maxOf(preloadStatusTop, preloadCutoutTop)
        val preloadNavBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        val preloadSafeBottomDp = maxOf(preloadNavBottom, 12.dp)
        // Use visibility-invariant system bar insets so exiting immersive Reader (status bar hidden ->
        // restored ~400ms later) never shifts the landed Zoom Modal card downward in 1 frame!
        val statusBarPx = with(density) { preloadSafeTopDp.toPx() }
        val navBarPx = with(density) { preloadNavBottom.toPx() }

        // Eager off-thread target chapter preload the moment the Zoom Modal opens so tapping
        // 「前往原文 / 前往此页」 hits ReaderPreloadCache synchronously on Frame 0 (zero blank white wait!)
        LaunchedEffect(visible, activeItem.key, rootW, rootH, readingStyle, palette, isDark) {
            if (!visible || isRobolectric || rootW < 100f || rootH < 100f) return@LaunchedEffect
            val book = activeItem.book
            if (book.format == BookFormat.pdf || book.format == BookFormat.webComic) return@LaunchedEffect
            val chCount = book.chapters.size.coerceAtLeast(1)
            val targetCh = activeItem.chapterIndex.coerceIn(0, chCount - 1)
            delay(16L)
            val effectiveStyle = readingStyle.applyOverride(book.readingOverride)
            val effectivePalette = if (effectiveStyle.themeColorSource == ThemeColorSource.bookCover) {
                val bookSeed = CoverAssetCache.getExtractedCoverColor(book)
                if (bookSeed != null) {
                    effectiveStyle.resolvePalette(isLight = !isDark, dynamicSeedColor = bookSeed)
                } else {
                    palette
                }
            } else {
                palette
            }
            val blocks = ReaderPreloadCache.getBlocks(book.id, targetCh)
                ?: withContext(Dispatchers.IO) {
                    runCatching { readBookChapterBlocksSync(book, targetCh) }.getOrNull()
                }?.also { loaded ->
                    ReaderPreloadCache.putBlocks(book.id, targetCh, loaded)
                }
                ?: return@LaunchedEffect
            val observedSignals = mapOf(targetCh to BookMangaDetector.classifyChapterBlocks(blocks))
            val detectedImageBook = BookMangaDetector.resolveRuntimeMangaMode(book, observedSignals)
            val screenWidthPx = rootW.roundToInt()
            val screenHeightPx = rootH.roundToInt()
            val horizontalMarginPx = resolveReaderHorizontalMarginPx(
                effectiveStyle.pageMargin,
                density.density,
                detectedImageBook,
            )
            val mangaVerticalInsetPx = with(density) {
                maxOf(preloadSafeTopDp + 12.dp, preloadSafeBottomDp + 24.dp, 44.dp).toPx().roundToInt()
            }
            val effectiveTopPadding = maxOf(effectiveStyle.verticalMargin.dp, preloadSafeTopDp + 54.dp)
            val topMarginPx = if (detectedImageBook) {
                mangaVerticalInsetPx
            } else {
                with(density) { effectiveTopPadding.toPx().roundToInt() }
            }
            val bottomMarginPx = if (detectedImageBook) {
                mangaVerticalInsetPx
            } else {
                with(density) {
                    maxOf(effectiveStyle.verticalMargin.dp, maxOf(48.dp, preloadSafeBottomDp + 28.dp))
                        .toPx()
                        .roundToInt()
                }
            }
            val contentWidthPx = (screenWidthPx - horizontalMarginPx * 2).coerceAtLeast(120)
            val contentHeightPx = (screenHeightPx - topMarginPx - bottomMarginPx).coerceAtLeast(180)
            val readerPaper = resolveEffectiveReaderPalette(effectiveStyle, effectivePalette)
            val textArgb = readerPaper.text.toArgb()
            val activeChineseScriptMode = if (detectedImageBook) {
                ChineseScriptConversionMode.Original
            } else {
                ChineseScriptConversionMode.fromStorageKey(effectiveStyle.chineseScriptMode)
            }
            val baseSig = ReaderPreloadCache.buildPaginationSignature(
                bookId = book.id,
                style = effectiveStyle,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx,
                textArgb = textArgb,
            )
            val paginationSig = if (activeChineseScriptMode == ChineseScriptConversionMode.Original) {
                baseSig
            } else {
                "$baseSig|${activeChineseScriptMode.storageKey}"
            }
            val cacheSig = "$paginationSig#0"
            val pages = ReaderPreloadCache.getPages(book.id, targetCh, cacheSig)
                ?: withContext(Dispatchers.Default) {
                    val rawTitle = book.chapters.getOrNull(targetCh)?.title ?: book.title
                    val convertedTitle = TraditionalSimplifiedConverter.convert(rawTitle, activeChineseScriptMode)
                    val effectiveBlocks = convertReaderBlocksForScript(blocks, activeChineseScriptMode)
                    NativeStaticLayoutPager.paginateChapter(
                        context = appContext,
                        chapterIndex = targetCh,
                        chapterTitle = convertedTitle,
                        blocks = effectiveBlocks,
                        style = effectiveStyle,
                        contentWidthPx = contentWidthPx,
                        contentHeightPx = contentHeightPx,
                        density = density.density,
                        textColorArgb = textArgb,
                    )
                }.also { computed ->
                    if (blocks.isNotEmpty()) {
                        ReaderPreloadCache.putPages(book.id, targetCh, cacheSig, computed)
                    }
                }
            val targetPageIdx = resolvePageIndexForAnchor(
                pages = pages,
                charOffset = activeItem.charOffset,
                fallbackPage = activeItem.pageIndex,
            )
            val imageSrcs = pages.getOrNull(targetPageIdx)
                ?.elements
                ?.filterIsInstance<PageElement.ImageSlice>()
                ?.map { it.imageSrc }
                ?.distinct()
                .orEmpty()
            val loadImgBytes: suspend (String) -> ByteArray? = { src ->
                when {
                    src.startsWith("sq-cbz://", ignoreCase = true) -> CbzStreamEngine.readCbzImageBytes(src)
                    src.startsWith("sq-mobi://", ignoreCase = true) -> MobiStreamEngine.readMobiImageBytes(src)
                    else -> EpubStreamEngine.readEpubImageBytes(src)
                }
            }
            if (imageSrcs.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    imageSrcs.forEach { src ->
                        if (ReaderImageCache.getBitmap(src) == null) {
                            runCatching { decodeReaderImageBitmap(src, loadImgBytes) }
                        }
                    }
                }
            }
            // In Manga scroll mode, also warm chapter N+1 so ReaderPaginationAndPrefetchHost fires Frame-0 ready
            if (detectedImageBook && !effectiveStyle.readingFlow.isPaged && targetCh + 1 < chCount) {
                val nextCh = targetCh + 1
                val nextBlocks = ReaderPreloadCache.getBlocks(book.id, nextCh)
                    ?: withContext(Dispatchers.IO) {
                        runCatching { readBookChapterBlocksSync(book, nextCh) }.getOrNull()
                    }?.also { ReaderPreloadCache.putBlocks(book.id, nextCh, it) }
                if (nextBlocks != null) {
                    val nextPages = ReaderPreloadCache.getPages(book.id, nextCh, cacheSig)
                        ?: withContext(Dispatchers.Default) {
                            val nextTitle = book.chapters.getOrNull(nextCh)?.title ?: book.title
                            NativeStaticLayoutPager.paginateChapter(
                                context = appContext,
                                chapterIndex = nextCh,
                                chapterTitle = nextTitle,
                                blocks = nextBlocks,
                                style = effectiveStyle,
                                contentWidthPx = contentWidthPx,
                                contentHeightPx = contentHeightPx,
                                density = density.density,
                                textColorArgb = textArgb,
                            )
                        }.also { computed ->
                            if (nextBlocks.isNotEmpty()) {
                                ReaderPreloadCache.putPages(book.id, nextCh, cacheSig, computed)
                            }
                        }
                    val nextImg = nextPages.firstOrNull()
                        ?.elements
                        ?.filterIsInstance<PageElement.ImageSlice>()
                        ?.firstOrNull()
                        ?.imageSrc
                    if (!nextImg.isNullOrBlank() && ReaderImageCache.getBitmap(nextImg) == null) {
                        withContext(Dispatchers.IO) {
                            runCatching { decodeReaderImageBitmap(nextImg, loadImgBytes) }
                        }
                    }
                }
            }
        }

        val mangaAspect = resolvedMangaBitmap?.let { bmp ->
            if (bmp.width > 0 && bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else null
        }
        val targetRect = remember(
            activeItem.key,
            activeItem.excerptText,
            activeItem.noteText,
            activeItem.customTitle,
            rootW,
            rootH,
            statusBarPx,
            navBarPx,
            density.density,
            density.fontScale,
            mangaAspect,
        ) {
            val fontScaleSafe = density.fontScale.coerceIn(0.85f, 1.35f)
            val rawRect = computeAdaptiveAnnotationItemModalRect(
                item = activeItem,
                rootWidthPx = rootW,
                rootHeightPx = rootH,
                statusBarPx = statusBarPx,
                navBarPx = navBarPx,
                density = density.density,
                mangaPageAspectRatio = mangaAspect,
            )
            if (isMangaPolaroid || abs(fontScaleSafe - 1f) < 0.03f) {
                rawRect
            } else {
                val safeTop = statusBarPx + Ios26ZoomSpec.FLOATING_MODAL_TOP_EXTRA_DP * density.density
                val safeBottom = rootH - navBarPx - Ios26ZoomSpec.FLOATING_MODAL_BOTTOM_EXTRA_DP * density.density
                val maxH = (safeBottom - safeTop).coerceAtLeast(168f * density.density)
                val scaledH = (rawRect.height * (1f + (fontScaleSafe - 1f) * 0.65f))
                    .coerceIn(168f * density.density, maxH)
                val top = safeTop + (maxH - scaledH) * 0.5f
                Rect(left = rawRect.left, top = top, right = rawRect.right, bottom = top + scaledH)
            }
        }
        val fallbackSource = Rect(
            left = rootW * 0.14f,
            top = rootH * 0.30f,
            right = rootW * 0.52f,
            bottom = rootH * 0.56f,
        )
        val sourceRect = retainedRectRef[0] ?: fallbackSource
        currentTargetRectRef[0] = targetRect
        currentSourceRectRef[0] = sourceRect

        val effectiveFlightProgress = if (visible && lastFlightItemKey != null && lastFlightItemKey != activeItem.key) {
            0f
        } else {
            flightProgress.value
        }
        val currentFrame: Ios26ZoomFrame = when {
            liveDragFrame != null -> liveDragFrame!!
            activeDeparture != null -> {
                val dep = activeDeparture!!
                ios26DepartureFrame(
                    u = departureProgress.value,
                    from = dep.frame,
                    toRect = if (dep.toSource) sourceRect else targetRect,
                    toCornerDp = if (dep.toSource) {
                        Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP
                    } else {
                        Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP
                    },
                    toSource = dep.toSource,
                    carryOffset = if (dep.toSource) Offset(carryX.value, carryY.value) else Offset.Zero,
                )
            }
            else -> ios26FlightFrame(
                t = effectiveFlightProgress,
                sourceRect = sourceRect,
                targetRect = targetRect,
                pushing = isOpeningFlight,
                sourceCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP,
                modalCornerDp = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP,
                verticalLead = false,
            )
        }
        currentModalFrameRef[0] = currentFrame

        val deleteP = if (isDeletingDissolve) deleteDissolveAnim.value.coerceIn(0f, 1f) else 0f
        val rawEffectiveDepth = when {
            liveDragFrame != null -> liveDragProgress
            activeDeparture != null -> {
                val dep = activeDeparture!!
                val u = departureProgress.value.coerceIn(0f, 1f)
                if (dep.toSource) dep.progress * (1f - u) else dep.progress + (1f - dep.progress) * u
            }
            else -> effectiveFlightProgress.coerceIn(0f, 1f)
        }.coerceIn(0f, 1f)
        val effectiveDepth = (rawEffectiveDepth * (1f - deleteP)).coerceIn(0f, 1f)

        val scrimAlpha = (if (isDark) Ios26ZoomSpec.DIMMING_DARK_ALPHA else Ios26ZoomSpec.DIMMING_LIGHT_ALPHA) *
            effectiveDepth
        val targetWDp = with(density) { targetRect.width.toDp() }
        val targetHDp = with(density) { targetRect.height.toDp() }
        val sourceWDp = with(density) { sourceRect.width.coerceAtLeast(32f).toDp() }
        val sourceHDp = with(density) { sourceRect.height.coerceAtLeast(32f).toDp() }
        val curW = currentFrame.rect.width.coerceAtLeast(32f)
        val curH = currentFrame.rect.height.coerceAtLeast(32f)
        val curWDp = with(density) { curW.toDp() }
        val curHDp = with(density) { curH.toDp() }
        val detailScale = (curW / targetRect.width.coerceAtLeast(1f)).coerceIn(0.22f, 1.15f)
        val sourceScale = (curW / sourceRect.width.coerceAtLeast(1f)).coerceIn(0.45f, 3.0f)
        val isInteractiveHoldOrReturn = liveDragFrame != null ||
            (activeDeparture != null && !activeDeparture!!.toSource)
        val interactiveLandingU = activeDeparture?.takeIf { it.toSource }?.let { departureProgress.value }
        currentRenderScaleRef[0] = detailScale

        val cornerDp = currentFrame.cornerDp.coerceAtLeast(4f).dp
        val cardShape = AppleContinuousRoundedCornerShape(cornerDp)
        val shadowFade = ios26ShadowFade(
            currentWidthPx = curW,
            sourceWidthPx = sourceRect.width,
            targetWidthPx = targetRect.width,
        )
        val mangaMorphT = when {
            isInteractiveHoldOrReturn -> 1f
            interactiveLandingU != null -> 1f - zoomSmoothstep01(0.05f, 0.75f, interactiveLandingU)
            else -> effectiveFlightProgress.coerceIn(0f, 1f)
        }
        val cardInteractive = visible && !isDeletingDissolve

        // Dimming scrim: ONLY attach pointer-consuming clickable while open (`visible && !isDeletingDissolve`)
        // so closing flights pass 100% of taps straight through to Bento cards underneath (instant interrupt!).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .then(
                    if (visible && activeDragGesture == null && !isDeletingDissolve) {
                        Modifier
                            .semantics {
                                contentDescription = "关闭书籍标注卡片"
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (deleteArmed) {
                                        deleteArmed = false
                                    } else {
                                        onDismissRequest()
                                    }
                                },
                            )
                    } else {
                        Modifier
                    },
                ),
        )

        val scrollState = rememberScrollState()
        val bodyNestedScroll = remember(scrollState) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (activeDragGesture == Ios26DismissGesture.Pan && available.y < 0f && dragTravelPx > 0f) {
                        updateInteractivePanDelta(available.y * currentRenderScaleRef[0], passivePointerRootRef[0])
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y > 0f && scrollState.value == 0) {
                        val rootDy = available.y * currentRenderScaleRef[0]
                        if (activeDragGesture == null) {
                            beginInteractiveDrag(Ios26DismissGesture.Pan, passivePointerRootRef[0])
                        }
                        if (activeDragGesture == Ios26DismissGesture.Pan) {
                            updateInteractivePanDelta(rootDy, passivePointerRootRef[0])
                            return Offset(0f, available.y)
                        }
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (activeDragGesture == Ios26DismissGesture.Pan) {
                        val passiveVel = runCatching { passiveVelocityTracker.calculateVelocity() }
                            .getOrDefault(Velocity.Zero)
                        val vy = if (abs(passiveVel.y) > 1f) passiveVel.y else available.y * currentRenderScaleRef[0]
                        endInteractiveDrag(Offset(passiveVel.x, vy))
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        // Centered Content-Fitted Floating Modal Card (sub-pixel GPU translation for 144Hz zero-step glide)
        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .graphicsLayer {
                    translationX = currentFrame.rect.left + currentFrame.overshootOffset.x
                    translationY = currentFrame.rect.top + currentFrame.overshootOffset.y -
                        if (deleteP > 0.001f) 10.dp.toPx() * deleteP else 0f
                    val dissolveAlpha = 1f - deleteP
                    alpha = if (suppressCardForHeroRedirect) 0f else heroSlotAlphaProvider(activeItem.key) * dissolveAlpha
                    if (deleteP > 0.001f) {
                        val ds = 1f - 0.14f * deleteP
                        scaleX = ds * currentFrame.overshootScaleX
                        scaleY = ds * currentFrame.overshootScaleY
                    } else {
                        scaleX = currentFrame.overshootScaleX
                        scaleY = currentFrame.overshootScaleY
                    }
                }
                .size(width = curWDp, height = curHDp)
                .drawBehind {
                    val restAlpha = if (!isDark) 0.068f else 0f
                    val elevAlpha = if (isDark) 0.50f else 0.20f
                    val curShadowAlpha = lerp(restAlpha, elevAlpha, shadowFade) * (1f - deleteP)
                    if (curShadowAlpha > 0.005f) {
                        val curSpreadDp = lerp(11f, 16f + 14f * effectiveDepth, shadowFade)
                        val curTint = lerpColor(Color(0xFF0F1423), Color(0xFF060810), shadowFade)
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = curSpreadDp.dp.toPx(),
                            tint = curTint,
                            alpha = curShadowAlpha,
                            cornerRadiusPx = cornerDp.toPx(),
                        )
                    }
                }
                .clip(cardShape)
                .background(cardSurface)
                // Detach ALL pointer/click modifiers immediately while closing (`!cardInteractive`) so
                // tapping the closing card or any sibling Bento card passes straight through with 0ms cooldown!
                .then(
                    if (cardInteractive) {
                        Modifier
                            .pointerInput(visible) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val frameTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                                    val downRoot = frameTopLeft + down.position
                                    passivePointerRootRef[0] = downRoot
                                    passiveVelocityTracker.resetTracking()
                                    passiveVelocityTracker.addPosition(down.uptimeMillis, downRoot)
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                        if (change == null || !change.pressed) {
                                            if (activeDragGesture == Ios26DismissGesture.Pan) {
                                                val vel = runCatching { passiveVelocityTracker.calculateVelocity() }
                                                    .getOrDefault(Velocity.Zero)
                                                endInteractiveDrag(Offset(vel.x, vel.y))
                                            }
                                            break
                                        }
                                        val liveTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                                        val curRoot = liveTopLeft + change.position
                                        passivePointerRootRef[0] = curRoot
                                        passiveVelocityTracker.addPosition(change.uptimeMillis, curRoot)
                                        if (activeDragGesture == Ios26DismissGesture.Pan) {
                                            horizontalChase.target = ios26CrossAxisOffset(
                                                curRoot.x - dragOriginHorizontalX,
                                                restingDragRect.width,
                                            )
                                        }
                                    }
                                }
                            }
                            .pointerInput(visible, touchSlop, rootW) {
                                val edgeReservePx = com.squartor.reader.ui.components.SYSTEM_EDGE_RESERVE_DP.dp.toPx()
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                                    val startRoot = startTopLeft + down.position
                                    val inSystemEdge = startRoot.x < edgeReservePx || startRoot.x > (rootW - edgeReservePx)
                                    val tracker = VelocityTracker()
                                    tracker.addPosition(down.uptimeMillis, startRoot)
                                    var accX = 0f
                                    var accY = 0f
                                    var lockedGesture: Ios26DismissGesture? = null
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            if (lockedGesture != null) {
                                                val vel = runCatching { tracker.calculateVelocity() }
                                                    .getOrDefault(Velocity.Zero)
                                                endInteractiveDrag(Offset(vel.x, vel.y))
                                            }
                                            break
                                        }
                                        val deltaRoot = change.positionChange()
                                        val liveTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                                        val curRoot = liveTopLeft + change.position
                                        tracker.addPosition(change.uptimeMillis, curRoot)
                                        if (lockedGesture == null) {
                                            accX += deltaRoot.x
                                            accY += deltaRoot.y
                                            if (!inSystemEdge && accX > touchSlop && accX > abs(accY) * 1.15f) {
                                                lockedGesture = Ios26DismissGesture.BackSwipe
                                                beginInteractiveDrag(Ios26DismissGesture.BackSwipe, startRoot)
                                                change.consume()
                                                updateInteractiveBackSwipe(curRoot)
                                            } else if (accY > touchSlop && accY >= abs(accX) && scrollState.value == 0) {
                                                lockedGesture = Ios26DismissGesture.Pan
                                                beginInteractiveDrag(Ios26DismissGesture.Pan, startRoot)
                                                change.consume()
                                                updateInteractivePanDelta(accY - touchSlop, curRoot)
                                            }
                                        } else {
                                            change.consume()
                                            when (lockedGesture) {
                                                Ios26DismissGesture.Pan -> updateInteractivePanDelta(deltaRoot.y, curRoot)
                                                Ios26DismissGesture.BackSwipe -> updateInteractiveBackSwipe(curRoot)
                                            }
                                        }
                                    }
                                }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            )
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(cardSurface),
            ) {
                if (isMangaPolaroid) {
                    val pageNum = resolveMangaBookmarkDisplayPageNumber(activeItem)
                    val relTime = formatWallRelativeTime(activeItem.createdAtMillis, nowMillis)
                    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFECEEF3)
                    val mangaCardAspect = resolvedMangaBitmap?.let { bmp ->
                        if (bmp.width > 0 && bmp.height > 0) {
                            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.64f, 1.25f)
                        } else {
                            0.74f
                        }
                    } ?: 0.74f
                    val sourceCaptionHDp = (
                        sourceHDp.value - 6f - ((sourceWDp.value - 12f).coerceAtLeast(32f) / mangaCardAspect)
                        ).coerceIn(28f, 46f)
                    val expandedFooterHDp = 116f

                    if (isInteractiveHoldOrReturn) {
                        // Rigid grab-point scaled settled modal during active pull-to-dismiss / back-swipe
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .size(width = targetWDp, height = targetHDp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = detailScale
                                    scaleY = detailScale
                                },
                        ) {
                            Column(
                                verticalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(start = 10.dp, top = 10.dp, end = 10.dp)
                                        .clip(AppleContinuousRoundedCornerShape(18.dp))
                                        .background(if (resolvedMangaBitmap != null) cardSurface else placeholderBg),
                                ) {
                                    if (resolvedMangaBitmap != null) {
                                        Image(
                                            bitmap = resolvedMangaBitmap!!,
                                            contentDescription = "${activeItem.bookTitle} 第 $pageNum 页",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        StatsMangaRealPageImage(
                                            pageThumb = null,
                                            bookTitle = activeItem.bookTitle,
                                            pageNumber = pageNum,
                                            secondaryText = secondaryText,
                                        )
                                    }
                                }
                                StatsMangaExpandedFooter(
                                    bookTitle = activeItem.bookTitle,
                                    pageNum = pageNum,
                                    relTime = relTime,
                                    canDelete = canDelete,
                                    deleteArmed = deleteArmed,
                                    palette = palette,
                                    isDark = isDark,
                                    utilityOrbBg = utilityOrbBg,
                                    primaryText = primaryText,
                                    subtleText = subtleText,
                                    onPrimaryClick = {
                                        deleteArmed = false
                                        onOpenInReader(activeItem, currentModalFrameRef[0]?.rect, resolvedMangaBitmap)
                                    },
                                    onExportClick = {
                                        deleteArmed = false
                                        onExportItem(activeItem)
                                    },
                                    onDeleteClick = ::handleDeleteButtonClick,
                                    interactive = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(expandedFooterHDp.dp),
                                )
                            }
                        }
                    } else {
                        // True one-shot single-image morph: zero clipping, zero ghosting, zero blank frame!
                        val imgPadDp = lerp(6f, 10f, mangaMorphT).dp
                        val artCornerDp = lerp(13f, 18f, mangaMorphT).dp
                        val bottomSlotHDp = lerp(sourceCaptionHDp, expandedFooterHDp, mangaMorphT).dp
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(start = imgPadDp, top = imgPadDp, end = imgPadDp)
                                    .clip(AppleContinuousRoundedCornerShape(artCornerDp))
                                    .background(if (resolvedMangaBitmap != null) cardSurface else placeholderBg)
                                    .then(
                                        if (cardInteractive) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onOpenInReader(activeItem, currentModalFrameRef[0]?.rect, resolvedMangaBitmap)
                                                },
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                if (resolvedMangaBitmap != null) {
                                    Image(
                                        bitmap = resolvedMangaBitmap!!,
                                        contentDescription = "${activeItem.bookTitle} 第 $pageNum 页",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    StatsMangaRealPageImage(
                                        pageThumb = null,
                                        bookTitle = activeItem.bookTitle,
                                        pageNumber = pageNum,
                                        secondaryText = secondaryText,
                                    )
                                }
                            }
                            val mangaCaptionAlpha = 1f - zoomSmoothstep01(0.06f, 0.24f, mangaMorphT)
                            val mangaFooterAlpha = zoomSmoothstep01(0.30f, 0.68f, mangaMorphT)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(bottomSlotHDp),
                            ) {
                                if (mangaCaptionAlpha > 0.004f) {
                                    Box(
                                        modifier = Modifier
                                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                            .width(sourceWDp)
                                            .graphicsLayer {
                                                transformOrigin = TransformOrigin(0f, 0f)
                                                scaleX = sourceScale
                                                scaleY = sourceScale
                                                alpha = mangaCaptionAlpha
                                            },
                                    ) {
                                        Text(
                                            text = "${activeItem.bookTitle} · P$pageNum",
                                            color = primaryText.copy(alpha = if (isDark) 0.84f else 0.82f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 11.dp, vertical = 9.dp),
                                        )
                                    }
                                }
                                if (mangaFooterAlpha > 0.004f) {
                                    StatsMangaExpandedFooter(
                                        bookTitle = activeItem.bookTitle,
                                        pageNum = pageNum,
                                        relTime = relTime,
                                        canDelete = canDelete,
                                        deleteArmed = deleteArmed,
                                        palette = palette,
                                        isDark = isDark,
                                        utilityOrbBg = utilityOrbBg,
                                        primaryText = primaryText,
                                        subtleText = subtleText,
                                        onPrimaryClick = {
                                            deleteArmed = false
                                            onOpenInReader(activeItem, currentModalFrameRef[0]?.rect, resolvedMangaBitmap)
                                        },
                                        onExportClick = {
                                            deleteArmed = false
                                            onExportItem(activeItem)
                                        },
                                        onDeleteClick = ::handleDeleteButtonClick,
                                        interactive = cardInteractive,
                                        modifier = Modifier
                                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                            .width(targetWDp)
                                            .height(expandedFooterHDp.dp)
                                            .graphicsLayer {
                                                transformOrigin = TransformOrigin(0f, 0f)
                                                scaleX = detailScale
                                                scaleY = detailScale
                                                alpha = mangaFooterAlpha
                                            },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Text Bento Card: TRUE single-entity one-shot morph (zero double-text cross-fade,
                    // zero whole-card blurry scaling — exact same accent bar, quote, mini cover, and book
                    // title stay 100% solid opaque while metadata & action bar unfold smoothly underneath!)
                    if (isInteractiveHoldOrReturn) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .size(width = targetWDp, height = targetHDp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = detailScale
                                    scaleY = detailScale
                                },
                        ) {
                            StatsAnnotationOneShotTextContent(
                                item = activeItem,
                                bookCoverThumb = activeCover,
                                nowMillis = nowMillis,
                                palette = palette,
                                isDark = isDark,
                                accentColor = accentColor,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                subtleText = subtleText,
                                hairlineColor = hairlineColor,
                                noteCalloutBg = noteCalloutBg,
                                utilityOrbBg = utilityOrbBg,
                                canDelete = canDelete,
                                deleteArmed = false,
                                morphT = 1f,
                                sourceWidthDp = sourceWDp,
                                targetWidthDp = targetWDp,
                                targetHeightDp = targetHDp,
                                scrollState = scrollState,
                                nestedScrollConnection = bodyNestedScroll,
                                interactive = false,
                                onQuoteClick = {},
                                onPrimaryClick = {},
                                onCopyClick = {},
                                onDeleteClick = {},
                            )
                        }
                    } else {
                        StatsAnnotationOneShotTextContent(
                            item = activeItem,
                            bookCoverThumb = activeCover,
                            nowMillis = nowMillis,
                            palette = palette,
                            isDark = isDark,
                            accentColor = accentColor,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            subtleText = subtleText,
                            hairlineColor = hairlineColor,
                            noteCalloutBg = noteCalloutBg,
                            utilityOrbBg = utilityOrbBg,
                            canDelete = canDelete,
                            deleteArmed = deleteArmed,
                            morphT = mangaMorphT,
                            sourceWidthDp = sourceWDp,
                            targetWidthDp = targetWDp,
                            targetHeightDp = targetHDp,
                            scrollState = scrollState,
                            nestedScrollConnection = bodyNestedScroll,
                            interactive = cardInteractive,
                            onQuoteClick = {
                                deleteArmed = false
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenInReader(activeItem, currentModalFrameRef[0]?.rect, null)
                            },
                            onPrimaryClick = {
                                deleteArmed = false
                                onOpenInReader(activeItem, currentModalFrameRef[0]?.rect, null)
                            },
                            onCopyClick = {
                                deleteArmed = false
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCopyItem(activeItem)
                            },
                            onDeleteClick = ::handleDeleteButtonClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsMangaExpandedFooter(
    bookTitle: String,
    pageNum: Int,
    relTime: String,
    canDelete: Boolean,
    deleteArmed: Boolean = false,
    palette: AppPalette,
    isDark: Boolean,
    utilityOrbBg: Color,
    primaryText: Color,
    subtleText: Color,
    onPrimaryClick: () -> Unit,
    onExportClick: () -> Unit,
    onDeleteClick: () -> Unit,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Text(
            text = bookTitle,
            color = primaryText,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "第 $pageNum 页 · $relTime",
            color = subtleText,
            fontSize = 12.5.sp,
            maxLines = 1,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
        Spacer(modifier = Modifier.height(10.dp))
        StatsAnnotationItemActionFooter(
            primaryLabel = "前往此页",
            showCopy = false,
            showShare = true,
            canDelete = canDelete,
            deleteArmed = deleteArmed,
            palette = palette,
            isDark = isDark,
            utilityOrbBg = utilityOrbBg,
            primaryText = primaryText,
            interactive = interactive,
            onPrimaryClick = onPrimaryClick,
            onCopyClick = {},
            onExportClick = onExportClick,
            onDeleteClick = onDeleteClick,
        )
    }
}

@Composable
private fun StatsAnnotationItemActionFooter(
    primaryLabel: String,
    showCopy: Boolean,
    showShare: Boolean = true,
    canDelete: Boolean,
    deleteArmed: Boolean = false,
    palette: AppPalette,
    isDark: Boolean,
    utilityOrbBg: Color,
    primaryText: Color,
    interactive: Boolean = true,
    onPrimaryClick: () -> Unit,
    onCopyClick: () -> Unit,
    onExportClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val primaryFill = palette.primary
    val primaryInk = Color.White
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .height(40.dp)
                .then(
                    if (interactive) {
                        Modifier.glassPressable(
                            onClick = onPrimaryClick,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = true,
                            contentDescription = primaryLabel,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(CircleShape)
                .background(primaryFill)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = primaryLabel,
                color = primaryInk,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Icon(
                imageVector = SquartorIcons.ArrowForward,
                contentDescription = null,
                tint = primaryInk,
                modifier = Modifier.size(15.dp),
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        if (showCopy) {
            StatsItemUtilityOrbButton(
                icon = SquartorIcons.ContentCopy,
                contentDescription = "复制摘录",
                bg = utilityOrbBg,
                tint = primaryText.copy(alpha = 0.80f),
                isDark = isDark,
                interactive = interactive,
                onClick = onCopyClick,
            )
        }
        if (showShare) {
            StatsItemUtilityOrbButton(
                icon = SquartorIcons.Share,
                contentDescription = "导出 Markdown",
                bg = utilityOrbBg,
                tint = primaryText.copy(alpha = 0.80f),
                isDark = isDark,
                interactive = interactive,
                onClick = onExportClick,
            )
        }
        if (canDelete) {
            StatsItemDeleteButton(
                armed = deleteArmed,
                bg = utilityOrbBg,
                isDark = isDark,
                interactive = interactive,
                onClick = onDeleteClick,
            )
        }
    }
}

@Composable
private fun StatsItemDeleteButton(
    armed: Boolean,
    bg: Color,
    isDark: Boolean,
    interactive: Boolean = true,
    onClick: () -> Unit,
) {
    val dangerRed = Color(0xFFFF453A)
    val fill by animateColorAsState(
        targetValue = if (armed) dangerRed else bg,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "statsAnnotDeleteFill",
    )
    val ink by animateColorAsState(
        targetValue = if (armed) Color.White else dangerRed.copy(alpha = if (isDark) 0.92f else 0.86f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "statsAnnotDeleteInk",
    )
    val desc = if (armed) "确认删除标注" else "删除标注"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(38.dp)
            .widthIn(min = 38.dp)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f))
            .then(
                if (interactive) {
                    Modifier.glassPressable(
                        onClick = onClick,
                        shape = CircleShape,
                        tier = if (armed) GlassPressTier.CapsuleItem else GlassPressTier.Orb,
                        isDarkSurface = if (armed) true else isDark,
                        contentDescription = desc,
                    )
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(fill)
            .padding(horizontal = if (armed) 12.dp else 0.dp),
    ) {
        Icon(
            imageVector = SquartorIcons.DeleteOutline,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(17.dp),
        )
        if (armed) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "确认删除",
                color = ink,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }
    }
}

@Composable
private fun StatsItemUtilityOrbButton(
    icon: ImageVector,
    contentDescription: String,
    bg: Color,
    tint: Color,
    isDark: Boolean,
    interactive: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .then(
                if (interactive) {
                    Modifier.glassPressable(
                        onClick = onClick,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        isDarkSurface = isDark,
                        contentDescription = contentDescription,
                    )
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(bg)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * Single-entity one-shot text card <-> expanded modal layout (`morphT in 0f..1f`):
 * - At `morphT == 0f`: pixel-identical to [StatsAnnotationScrapbookTextBody] (14dp pad, 3dp accent bar,
 *   14.5/15sp constant crisp ink, 17x23dp mini cover + 12sp book title at bottom, zero extra controls).
 * - Across `morphT: 0f -> 1f`: THE EXACT SAME accent bar, excerpt/thought text, mini cover, and book
 *   title remain 100% solid opaque (`alpha = 1f`, constant font size -> zero double-text cross-fade,
 *   zero blurry whole-card scale, zero CJK font-atlas thrash!), smoothly gliding while metadata and
 *   the bottom action bar unfold cleanly underneath.
 */
private fun estimateAnnotationWrapChanges(
    item: StatsAnnotationWallItem,
    sourceInnerWDp: Float,
    targetInnerWDp: Float,
): Boolean {
    if (targetInnerWDp - sourceInnerWDp < 14f) return false
    val safeSrc = (sourceInnerWDp - 16f).coerceAtLeast(64f)
    val safeTgt = (targetInnerWDp - 16f).coerceAtLeast(80f)
    return when (item.kind) {
        StatsAnnotationItemKind.Highlight -> {
            val txt = item.excerptText.ifBlank { item.chapterTitle }
            estimateWrappedEditorialLineCount(txt, safeSrc - 10f, 14.5f) > 1 &&
                estimateWrappedEditorialLineCount(txt, safeSrc, 14.5f) !=
                estimateWrappedEditorialLineCount(txt, safeTgt, 14.5f)
        }
        StatsAnnotationItemKind.Note -> {
            val note = item.noteText.orEmpty().ifBlank { item.excerptText }
            val ex = item.excerptText
            (ex.isNotBlank() && estimateWrappedEditorialLineCount(ex, safeSrc - 10f, 12.5f) > 1) ||
                estimateWrappedEditorialLineCount(note, safeSrc - 10f, 15f) > 1 ||
                estimateWrappedEditorialLineCount(note, (targetInnerWDp - 24f).coerceAtLeast(64f), 15f) > 1
        }
        StatsAnnotationItemKind.Bookmark -> {
            val title = item.customTitle?.takeIf { it.isNotBlank() }
                ?: item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
            estimateWrappedEditorialLineCount(title, sourceInnerWDp - 8f, 14.5f) > 1 ||
                (item.excerptText.isNotBlank() && estimateWrappedEditorialLineCount(item.excerptText, sourceInnerWDp - 8f, 13f) > 1)
        }
    }
}

@Composable
private fun StatsAnnotationQuoteBodyBlock(
    item: StatsAnnotationWallItem,
    accentColor: Color,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    noteCalloutBg: Color,
    morphT: Float,
    expandedStyle: Boolean,
    interactive: Boolean,
    onQuoteClick: () -> Unit,
    modifier: Modifier = Modifier,
    showAccentBar: Boolean = true,
    onAccentBarHeightMeasured: ((Int) -> Unit)? = null,
    reserveCalloutEndLayout: Boolean = false,
) {
    val t = morphT.coerceIn(0f, 1f)
    // Exact 1:1 linear phase lock with `ios26FlightFrame(t)` so `cardTop(t) + innerY(t)` traces a
    // strictly monotonic screen-space line with zero mid-flight up-down-up bobbing!
    val styleT = t
    val calloutAlpha = styleT
    Column(modifier = modifier) {
        when (item.kind) {
            StatsAnnotationItemKind.Note -> {
                if (item.excerptText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .then(
                                if (interactive) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onQuoteClick,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        // Constant 3dp bar + 8dp spacer: 0px horizontal drift between Bento and Modal!
                        if (showAccentBar) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = if (isDark) 0.72f else 0.62f)),
                            )
                        } else {
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = item.excerptText,
                            color = secondaryText,
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                            maxLines = if (expandedStyle) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { layout -> onAccentBarHeightMeasured?.invoke(layout.size.height) },
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                val hasExcerpt = item.excerptText.isNotBlank()
                val noteTopGapDp = if (hasExcerpt) 1f else 0f
                val noteTranslateYDp = if (hasExcerpt) 9f else 8f
                val noteBottomReserveDp = if (hasExcerpt) 17.dp else 16.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (calloutAlpha > 0.002f) {
                                val reservePx = noteBottomReserveDp.toPx()
                                val textBodyH = (size.height - reservePx).coerceAtLeast(0f)
                                val topOffPx = lerp(0f, noteTopGapDp, calloutAlpha).dp.toPx()
                                val bgHeight = textBodyH + lerp(0f, 16f, calloutAlpha).dp.toPx()
                                val cornerPx = lerp(0f, 14f, calloutAlpha).dp.toPx()
                                drawRoundRect(
                                    color = noteCalloutBg.copy(alpha = noteCalloutBg.alpha * calloutAlpha),
                                    topLeft = Offset(0f, topOffPx),
                                    size = Size(size.width, bgHeight),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                )
                            }
                        },
                ) {
                    Text(
                        text = item.noteText.orEmpty().ifBlank { item.excerptText },
                        color = primaryText,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (expandedStyle) Int.MAX_VALUE else 5,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier
                            .padding(
                                end = if (reserveCalloutEndLayout) 24.dp else 0.dp,
                                bottom = noteBottomReserveDp,
                            )
                            .graphicsLayer {
                                translationX = lerp(0f, 12f, calloutAlpha).dp.toPx()
                                translationY = lerp(0f, noteTranslateYDp, calloutAlpha).dp.toPx()
                            },
                    )
                }
            }

            StatsAnnotationItemKind.Highlight -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .then(
                            if (interactive) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onQuoteClick,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // Constant 3dp bar + 9dp spacer: exact 0.00px horizontal lock with Bento card!
                    if (showAccentBar) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = if (isDark) 0.88f else 0.82f)),
                        )
                    } else {
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Spacer(modifier = Modifier.width(9.dp))
                    Text(
                        text = item.excerptText.ifBlank { item.chapterTitle },
                        color = primaryText,
                        fontSize = 14.5.sp,
                        lineHeight = 21.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = if (expandedStyle) Int.MAX_VALUE else 6,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { layout -> onAccentBarHeightMeasured?.invoke(layout.size.height) },
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            StatsAnnotationItemKind.Bookmark -> {
                val chapterText = item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
                val titleLine = item.customTitle?.takeIf { it.isNotBlank() } ?: chapterText
                Text(
                    text = titleLine,
                    color = primaryText,
                    fontSize = 14.5.sp,
                    lineHeight = 20.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (expandedStyle) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    modifier = if (interactive) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onQuoteClick,
                        )
                    } else {
                        Modifier
                    },
                )
                if (item.excerptText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.excerptText,
                        color = secondaryText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        maxLines = if (expandedStyle) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = if (interactive) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onQuoteClick,
                            )
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsAnnotationOneShotTextContent(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    accentColor: Color,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    hairlineColor: Color,
    noteCalloutBg: Color,
    utilityOrbBg: Color,
    canDelete: Boolean,
    deleteArmed: Boolean = false,
    morphT: Float,
    sourceWidthDp: Dp,
    targetWidthDp: Dp,
    targetHeightDp: Dp,
    scrollState: ScrollState?,
    nestedScrollConnection: NestedScrollConnection?,
    interactive: Boolean,
    onQuoteClick: () -> Unit,
    onPrimaryClick: () -> Unit,
    onCopyClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val t = morphT.coerceIn(0f, 1f)
    // Exact 1:1 linear phase lock with `ios26FlightFrame(t)` (zero up-down-up screen-Y bobbing!)
    // and clear `actionAlpha` start (`t >= 0.68f`) so the action bar never collides with book row.
    val styleT = t
    val metaAlpha = zoomSmoothstep01(0.52f, 0.90f, t)
    val actionAlpha = zoomSmoothstep01(0.68f, 0.96f, t)
    val padH = lerp(14f, 18f, styleT).dp
    val relTime = formatWallRelativeTime(item.createdAtMillis, nowMillis)
    val chapterText = item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
    val kindLabel = when (item.kind) {
        StatsAnnotationItemKind.Bookmark -> "书签"
        StatsAnnotationItemKind.Highlight -> "划线"
        StatsAnnotationItemKind.Note -> "想法"
    }

    val sourceInnerWDp = (sourceWidthDp.value - 28f).coerceAtLeast(80f)
    val targetInnerWDp = (targetWidthDp.value - 36f).coerceAtLeast(120f)
    val needsReflowSwap = remember(item.key, item.excerptText, item.noteText, item.customTitle, sourceInnerWDp, targetInnerWDp) {
        estimateAnnotationWrapChanges(item, sourceInnerWDp, targetInnerWDp)
    }

    // Reserve bottom space using the CONSTANT settled target height (NEVER mid-flight curHeightDp!),
    // so short/medium note callouts are never sliced to 56dp mid-open and kicked downward at landing!
    val maxScrollBodyHDp = (targetHeightDp.value - 16f - 12f - 35f - 67f - 16f).coerceAtLeast(56f).dp
    val scrollModifier = if (scrollState != null && nestedScrollConnection != null) {
        if (interactive) {
            Modifier
                .heightIn(max = maxScrollBodyHDp)
                .nestedScroll(nestedScrollConnection)
                .verticalScroll(scrollState, enabled = t > 0.88f)
        } else {
            Modifier.heightIn(max = maxScrollBodyHDp)
        }
    } else {
        Modifier
    }

    // Overlapping sum-to-1 crossfade (`src + tgt == 1f`) starts once the expanding card has enough
    // width (`t = 0.46..0.78`) so the wide settled 1-line text never right-clips against the card edge!
    val wrapSwapT = zoomSmoothstep01(0.46f, 0.78f, t)
    val sourceWrapAlpha = 1f - wrapSwapT
    val targetWrapAlpha = wrapSwapT
    val hoistPersistentAccentBar = needsReflowSwap && (
        item.kind == StatsAnnotationItemKind.Highlight ||
            (item.kind == StatsAnnotationItemKind.Note && item.excerptText.isNotBlank())
        )
    val srcBarHPxState = remember(item.key) { mutableIntStateOf(0) }
    val tgtBarHPxState = remember(item.key) { mutableIntStateOf(0) }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Top-anchored editorial unit (quote/note + book attribution): strictly decoupled from
            // bottom action bar with constant layout padding + pure sub-pixel GPU float transforms!
            Layout(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp),
                content = {
                    if (needsReflowSwap) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer { alpha = sourceWrapAlpha },
                        ) {
                            StatsAnnotationQuoteBodyBlock(
                                item = item,
                                accentColor = accentColor,
                                isDark = isDark,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                noteCalloutBg = noteCalloutBg,
                                morphT = 0f,
                                expandedStyle = false,
                                interactive = false,
                                onQuoteClick = {},
                                showAccentBar = !hoistPersistentAccentBar,
                                onAccentBarHeightMeasured = if (hoistPersistentAccentBar) {
                                    { srcBarHPxState.intValue = it }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .then(scrollModifier)
                                .graphicsLayer { alpha = targetWrapAlpha },
                        ) {
                            StatsAnnotationQuoteBodyBlock(
                                item = item,
                                accentColor = accentColor,
                                isDark = isDark,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                noteCalloutBg = noteCalloutBg,
                                morphT = t,
                                expandedStyle = true,
                                interactive = interactive,
                                onQuoteClick = onQuoteClick,
                                showAccentBar = !hoistPersistentAccentBar,
                                reserveCalloutEndLayout = true,
                                onAccentBarHeightMeasured = if (hoistPersistentAccentBar) {
                                    { tgtBarHPxState.intValue = it }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(scrollModifier),
                        ) {
                            StatsAnnotationQuoteBodyBlock(
                                item = item,
                                accentColor = accentColor,
                                isDark = isDark,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                noteCalloutBg = noteCalloutBg,
                                morphT = t,
                                expandedStyle = t > 0.08f,
                                interactive = interactive,
                                onQuoteClick = onQuoteClick,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    // Single persistent Book Cover + Title (`alpha = 1f` constant): GPU-scaled cover +
                    // TopStart sub-pixel float translation eliminates ±1px CenterStart integer rounding jitter!
                    Box(
                        contentAlignment = Alignment.TopStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(35.dp),
                    ) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = lerp(17f / 26f, 1f, styleT)
                                scaleY = lerp(23f / 35f, 1f, styleT)
                            },
                        ) {
                            StatsScrapbookBookMiniCover(
                                bookCoverThumb = bookCoverThumb,
                                bookTitle = item.bookTitle,
                                isDark = isDark,
                                width = 26.dp,
                                height = 35.dp,
                                cornerRadius = 5.5.dp,
                            )
                        }
                        Layout(
                            modifier = Modifier.fillMaxSize(),
                            content = {
                                Text(
                                    text = item.bookTitle,
                                    color = lerpColor(subtleText, primaryText, styleT),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                if (metaAlpha > 0.005f) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.5.dp)
                                                .clip(CircleShape)
                                                .background(accentColor),
                                        )
                                        Text(
                                            text = "$kindLabel · $chapterText · $relTime",
                                            color = subtleText,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        )
                                    }
                                }
                            },
                        ) { measurables, constraints ->
                            val startX = (17.dp.roundToPx() + 6.dp.roundToPx()).toFloat()
                            val endX = 36.dp.toPx()
                            val curX = lerp(startX, endX, styleT)
                            val availW = (constraints.maxWidth - curX.roundToInt()).coerceAtLeast(1)
                            val childConstraints = Constraints(
                                minWidth = 0,
                                maxWidth = availW,
                                minHeight = 0,
                                maxHeight = constraints.maxHeight,
                            )
                            val titlePlaceable = measurables[0].measure(childConstraints)
                            val metaPlaceable = measurables.getOrNull(1)?.measure(childConstraints)
                            val startY = Alignment.CenterVertically.align(
                                size = titlePlaceable.height,
                                space = 23.dp.roundToPx(),
                            ).toFloat()
                            val endY = 1.5.dp.toPx()
                            val curY = lerp(startY, endY, styleT)
                            val metaY = 19.5.dp.toPx()
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                titlePlaceable.placeRelativeWithLayer(0, 0) {
                                    translationX = curX
                                    translationY = curY
                                }
                                metaPlaceable?.placeRelativeWithLayer(0, 0) {
                                    translationX = curX
                                    translationY = metaY
                                    alpha = metaAlpha
                                }
                            }
                        }
                    }

                    // Single persistent solid 3dp vertical accent bar during line-reflow transitions:
                    // smoothly telescopes from 2-line height -> 1-line height in one continuous shot!
                    if (hoistPersistentAccentBar) {
                        val barAlpha = if (item.kind == StatsAnnotationItemKind.Highlight) {
                            if (isDark) 0.88f else 0.82f
                        } else {
                            if (isDark) 0.72f else 0.62f
                        }
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = barAlpha)),
                        )
                    }
                },
            ) { measurables, constraints ->
                val gapStartPx = 12.dp.toPx()
                val gapEndPx = 12.dp.toPx()
                val padShiftXPx = lerp(0f, 4f, styleT).dp.toPx()
                val padShiftYPx = lerp(0f, 2f, styleT).dp.toPx()
                val innerMaxW = (constraints.maxWidth - (padShiftXPx * 2f).roundToInt()).coerceAtLeast(1)
                val innerConstraints = constraints.copy(minWidth = 0, maxWidth = innerMaxW, minHeight = 0)
                val noteExtraEndPx = if (item.kind == StatsAnnotationItemKind.Note) {
                    (if (item.excerptText.isNotBlank()) 17f else 16f).dp.toPx()
                } else {
                    0f
                }
                if (needsReflowSwap && measurables.size >= 3) {
                    // Measure BOTH source & target wrap variants at their EXACT constant settled inner widths
                    // (NOT clamped to mid-flight `constraints.maxWidth`!) so text NEVER re-wraps mid-flight
                    // and `bookY` NEVER kicks vertically by ±21dp on line-count changes!
                    val srcFixedW = sourceInnerWDp.dp.roundToPx().coerceAtLeast(1)
                    val tgtFixedW = targetInnerWDp.dp.roundToPx().coerceAtLeast(1)
                    val srcPlaceable = measurables[0].measure(
                        Constraints(minWidth = srcFixedW, maxWidth = srcFixedW, minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    val tgtPlaceable = measurables[1].measure(
                        Constraints(minWidth = tgtFixedW, maxWidth = tgtFixedW, minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    val bookPlaceable = measurables[2].measure(
                        innerConstraints.copy(minWidth = innerMaxW),
                    )
                    val barPlaceable = if (hoistPersistentAccentBar && measurables.size >= 4) {
                        val fallbackSrcH = if (item.kind == StatsAnnotationItemKind.Highlight) {
                            srcPlaceable.height
                        } else {
                            18.5.dp.roundToPx()
                        }
                        val fallbackTgtH = if (item.kind == StatsAnnotationItemKind.Highlight) {
                            tgtPlaceable.height
                        } else {
                            fallbackSrcH
                        }
                        val srcBarH = srcBarHPxState.intValue.takeIf { it > 0 } ?: fallbackSrcH
                        val tgtBarH = tgtBarHPxState.intValue.takeIf { it > 0 } ?: fallbackTgtH
                        val curBarH = lerp(srcBarH.toFloat(), tgtBarH.toFloat(), styleT)
                            .roundToInt()
                            .coerceAtLeast(1)
                        measurables[3].measure(Constraints.fixed(3.dp.roundToPx().coerceAtLeast(1), curBarH))
                    } else {
                        null
                    }
                    // Both src & tgt unconditionally include constant noteExtraEndPx at the bottom of Note.
                    val srcBookY = (srcPlaceable.height.toFloat() - noteExtraEndPx) + gapStartPx
                    val tgtBookY = tgtPlaceable.height.toFloat() + gapEndPx
                    val bookYFloat = lerp(srcBookY, tgtBookY, styleT)
                    val totalH = maxOf(
                        srcPlaceable.height,
                        tgtPlaceable.height,
                        (bookYFloat + bookPlaceable.height).roundToInt(),
                    ) + padShiftYPx.roundToInt()
                    layout(constraints.maxWidth, totalH) {
                        if (sourceWrapAlpha > 0.004f) {
                            srcPlaceable.placeRelativeWithLayer(0, 0) {
                                translationX = padShiftXPx
                                translationY = padShiftYPx
                            }
                        }
                        if (targetWrapAlpha > 0.004f) {
                            tgtPlaceable.placeRelativeWithLayer(0, 0) {
                                translationX = padShiftXPx
                                translationY = padShiftYPx
                            }
                        }
                        barPlaceable?.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx
                        }
                        bookPlaceable.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx + bookYFloat
                        }
                    }
                } else {
                    val bodyPlaceable = measurables[0].measure(innerConstraints)
                    val bookPlaceable = measurables[1].measure(
                        innerConstraints.copy(minWidth = innerMaxW),
                    )
                    val gapPx = lerp(gapStartPx, gapEndPx, styleT)
                    val baseBodyH = bodyPlaceable.height.toFloat() - noteExtraEndPx
                    val curNoteExtraPx = lerp(0f, noteExtraEndPx, styleT)
                    val bookYFloat = baseBodyH + curNoteExtraPx + gapPx
                    val totalH = maxOf(
                        bodyPlaceable.height,
                        (bookYFloat + bookPlaceable.height).roundToInt(),
                    ) + padShiftYPx.roundToInt()
                    layout(constraints.maxWidth, totalH) {
                        bodyPlaceable.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx
                        }
                        bookPlaceable.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx + bookYFloat
                        }
                    }
                }
            }

            // Bottom-anchored natural-height Action Footer: ZERO `.height()` slicing, ZERO pushing above!
            if (actionAlpha > 0.004f) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = padH, end = padH, bottom = 16.dp)
                        .graphicsLayer {
                            alpha = actionAlpha
                            val s = lerp(0.96f, 1f, actionAlpha)
                            scaleX = s
                            scaleY = s
                            translationY = lerp(5.dp.toPx(), 0f, actionAlpha)
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(hairlineColor),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    StatsAnnotationItemActionFooter(
                        primaryLabel = "前往原文",
                        showCopy = true,
                        showShare = false,
                        canDelete = canDelete,
                        deleteArmed = deleteArmed,
                        palette = palette,
                        isDark = isDark,
                        utilityOrbBg = utilityOrbBg,
                        primaryText = primaryText,
                        interactive = interactive,
                        onPrimaryClick = onPrimaryClick,
                        onCopyClick = onCopyClick,
                        onExportClick = {},
                        onDeleteClick = onDeleteClick,
                    )
                }
            }
        }
    }
}

/**
 * 1:1 pixel-matched Hero flight proxy rendered inside [HeroAnnotationCardMorphLayer] when launching
 * Reader from [StatsAnnotationItemZoomModal] (`前往原文` / `前往此页`), eliminating any Frame-0 layout
 * mutation on open or snap-back pop on close. Outer paper fill is provided by `HeroBackdropPaperFillLeaf`
 * so the neutral card surface smoothly dissolves directly into Reader paper with zero inner seam.
 */
@Composable
internal fun StatsAnnotationItemHeroProxyCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    preloadedMangaThumb: ImageBitmap?,
    nowMillis: Long,
    @Suppress("UNUSED_PARAMETER") colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    canDelete: Boolean,
    morphT: Float = 1f,
    sourceWidthDp: Dp? = null,
    sourceHeightDp: Dp? = null,
    targetWidthDp: Dp? = null,
    targetHeightDp: Dp? = null,
) {
    val cardSurface = remember(item.kind, item.highlightColorIndex, item.isMangaBook, isDark) {
        resolveScrapbookCardSurfaceColor(item = item, isDark = isDark)
    }
    val accentColor = remember(item.highlightColorArgb, item.highlightColorIndex, palette.primary, palette.accentText, isDark) {
        resolveScrapbookAccentColor(item = item, palette = palette, isDark = isDark)
    }
    val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
    val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val subtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val hairlineColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.07f)
    val noteCalloutBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFF10131C).copy(alpha = 0.038f)
    val utilityOrbBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.055f)
    val isMangaPolaroid = item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark
    val clampedMorphT = morphT.coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(cardSurface),
    ) {
        val effSourceWDp = sourceWidthDp ?: maxWidth
        val effSourceHDp = sourceHeightDp ?: maxHeight
        val effTargetWDp = targetWidthDp ?: maxWidth
        val effTargetHDp = targetHeightDp ?: maxHeight
        if (isMangaPolaroid) {
            val pageNum = resolveMangaBookmarkDisplayPageNumber(item)
            val relTime = formatWallRelativeTime(item.createdAtMillis, nowMillis)
            val placeholderBg = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFECEEF3)
            val mangaCardAspect = preloadedMangaThumb?.let { bmp ->
                if (bmp.width > 0 && bmp.height > 0) {
                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.64f, 1.25f)
                } else {
                    0.74f
                }
            } ?: 0.74f
            val sourceCaptionHDp = (
                effSourceHDp.value - 6f - ((effSourceWDp.value - 12f).coerceAtLeast(32f) / mangaCardAspect)
                ).coerceIn(28f, 46f)
            val expandedFooterHDp = 116f
            val imgPadDp = lerp(6f, 10f, clampedMorphT).dp
            val artCornerDp = lerp(13f, 18f, clampedMorphT).dp
            val bottomSlotHDp = lerp(sourceCaptionHDp, expandedFooterHDp, clampedMorphT).dp
            val mangaCaptionAlpha = 1f - zoomSmoothstep01(0.06f, 0.24f, clampedMorphT)
            val mangaFooterAlpha = zoomSmoothstep01(0.30f, 0.68f, clampedMorphT)
            val sourceScale = (maxWidth.value / effSourceWDp.value.coerceAtLeast(1f)).coerceIn(0.45f, 3.0f)
            val detailScale = (maxWidth.value / effTargetWDp.value.coerceAtLeast(1f)).coerceIn(0.22f, 1.15f)

            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = imgPadDp, top = imgPadDp, end = imgPadDp)
                        .clip(AppleContinuousRoundedCornerShape(artCornerDp))
                        .background(if (preloadedMangaThumb != null) cardSurface else placeholderBg),
                ) {
                    if (preloadedMangaThumb != null) {
                        Image(
                            bitmap = preloadedMangaThumb,
                            contentDescription = "${item.bookTitle} 第 $pageNum 页",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        StatsMangaRealPageImage(
                            pageThumb = null,
                            bookTitle = item.bookTitle,
                            pageNumber = pageNum,
                            secondaryText = secondaryText,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bottomSlotHDp),
                ) {
                    if (mangaCaptionAlpha > 0.004f) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .width(effSourceWDp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = sourceScale
                                    scaleY = sourceScale
                                    alpha = mangaCaptionAlpha
                                },
                        ) {
                            Text(
                                text = "${item.bookTitle} · P$pageNum",
                                color = primaryText.copy(alpha = if (isDark) 0.84f else 0.82f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                            )
                        }
                    }
                    if (mangaFooterAlpha > 0.004f) {
                        StatsMangaExpandedFooter(
                            bookTitle = item.bookTitle,
                            pageNum = pageNum,
                            relTime = relTime,
                            canDelete = canDelete,
                            palette = palette,
                            isDark = isDark,
                            utilityOrbBg = utilityOrbBg,
                            primaryText = primaryText,
                            subtleText = subtleText,
                            onPrimaryClick = {},
                            onExportClick = {},
                            onDeleteClick = {},
                            interactive = false,
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .width(effTargetWDp)
                                .height(expandedFooterHDp.dp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = detailScale
                                    scaleY = detailScale
                                    alpha = mangaFooterAlpha
                                },
                        )
                    }
                }
            }
        } else {
            StatsAnnotationOneShotTextContent(
                item = item,
                bookCoverThumb = bookCoverThumb,
                nowMillis = nowMillis,
                palette = palette,
                isDark = isDark,
                accentColor = accentColor,
                primaryText = primaryText,
                secondaryText = secondaryText,
                subtleText = subtleText,
                hairlineColor = hairlineColor,
                noteCalloutBg = noteCalloutBg,
                utilityOrbBg = utilityOrbBg,
                canDelete = canDelete,
                morphT = clampedMorphT,
                sourceWidthDp = effSourceWDp,
                targetWidthDp = effTargetWDp,
                targetHeightDp = effTargetHDp,
                scrollState = null,
                nestedScrollConnection = null,
                interactive = false,
                onQuoteClick = {},
                onPrimaryClick = {},
                onCopyClick = {},
                onDeleteClick = {},
            )
        }
    }
}
