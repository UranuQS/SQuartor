package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.AppleProgressiveBlurSpec
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Route A Floating Apple Books / App Store Today One-Shot Zoom Modal driven 1:1 by native iOS 26
 * `UIZoomTransition` & `ZoomDismissPhysics.ios26`:
 * - **Floating Card with Bokeh Breathing Margins**: Centered card over the real Gaussian-blurred
 *   colorful Bento wall (`DIMMING_DARK_ALPHA = 0.58f`), `22.dp` Apple continuous squircle corners.
 * - **True One-Shot Editorial Open / Close**: Outer Bento portrait cover glides smoothly into a crisp
 *   standing `104x148dp` portrait cover on the left over a luminous Prism-Cloud (`棱镜光云`) poster header,
 *   while the single caption glides smoothly right beside it (ZERO magnification, ZERO side wings,
 *   ZERO white-to-black cliff, ZERO double-text ghosting!).
 * - **Interactive Pull-to-Dismiss & Back-Swipe**: Holding and dragging shrinks the entire floating modal
 *   uniformly around the finger grab-point (`ZoomDismissPhysics.ios26`) with 144Hz tracking-spring
 *   horizontal rubber-band and velocity-carrying arc landing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsAnnotationBookZoomModal(
    visible: Boolean,
    group: StatsAnnotationBookGroup?,
    sourceRectInRoot: Rect?,
    bookCoverThumb: ImageBitmap?,
    initialHeroTheme: TodayHeroCardTheme? = null,
    nowMillis: Long,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float = { 1f },
    onZoomDepthChanged: (Float) -> Unit = {},
    onClickItem: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
    onExportBookMarkdown: (StatsAnnotationBookGroup) -> Unit,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val retainedGroupRef = remember { arrayOfNulls<StatsAnnotationBookGroup>(1) }
    val retainedRectRef = remember { arrayOfNulls<Rect>(1) }
    val retainedCoverRef = remember { arrayOfNulls<ImageBitmap>(1) }
    val retainedHeroThemeRef = remember { arrayOfNulls<TodayHeroCardTheme>(1) }
    if (group != null) {
        retainedGroupRef[0] = group
        retainedCoverRef[0] = bookCoverThumb
        retainedHeroThemeRef[0] = initialHeroTheme
    }
    if (sourceRectInRoot != null && !sourceRectInRoot.isEmpty) {
        retainedRectRef[0] = sourceRectInRoot
    }
    val activeGroup = group ?: retainedGroupRef[0] ?: return
    val baseHeroThumb = if (group != null) bookCoverThumb else retainedCoverRef[0]
    val lockedHeroTheme = if (group != null) initialHeroTheme else retainedHeroThemeRef[0]

    // Both novel AND manga books use their crisp book cover for the Hero stage (never bookmark page)
    val resolvedHeroBitmap by produceState<ImageBitmap?>(
        initialValue = baseHeroThumb,
        activeGroup.book.id,
        activeGroup.book.coverPath,
        baseHeroThumb,
    ) {
        value = baseHeroThumb
        val path = activeGroup.book.coverPath
        if (!path.isNullOrBlank()) {
            val hd = withContext(Dispatchers.IO) {
                runCatching { decodeHdCoverBitmap(path, maxDimPx = 960) }.getOrNull()
            }
            if (hd != null && (baseHeroThumb == null || hd.width > baseHeroThumb.width)) {
                value = hd
            }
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

    var isMounted by remember { mutableStateOf(visible) }
    var isOpeningFlight by remember { mutableStateOf(true) }
    var isHeaderScrolledOut by remember { mutableStateOf(false) }
    var activeDeparture by remember { mutableStateOf<Ios26ZoomDeparture?>(null) }
    var liveDragFrame by remember { mutableStateOf<Ios26ZoomFrame?>(null) }
    var liveDragProgress by remember { mutableFloatStateOf(1f) }
    var activeDragGesture by remember { mutableStateOf<Ios26DismissGesture?>(null) }
    var pendingInteractiveCommit by remember { mutableStateOf(false) }

    val horizontalChase = remember { Ios26SpringChase(0f) }
    var restingDragRect by remember { mutableStateOf(Rect.Zero) }
    var restingDragProgress by remember { mutableFloatStateOf(1f) }
    var dragAnchorRoot by remember { mutableStateOf(Offset.Zero) }
    var dragOriginHorizontalX by remember { mutableFloatStateOf(0f) }
    var dragTravelPx by remember { mutableFloatStateOf(0f) }
    var dragVerticalDeltaPx by remember { mutableFloatStateOf(0f) }
    var dragCrossRawPx by remember { mutableFloatStateOf(0f) }
    var dragChaseTick by remember { mutableIntStateOf(0) }
    var activeCancelJob by remember { mutableStateOf<Job?>(null) }
    var activeFlightJob by remember { mutableStateOf<Job?>(null) }

    val passivePointerRootRef = remember { arrayOf(Offset.Zero) }
    val passiveDownRootRef = remember { arrayOf(Offset.Zero) }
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

    // 144Hz tracking-spring loop active strictly while a finger holds the card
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
                    )
                    Ios26DismissGesture.BackSwipe -> ios26BackSwipeDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalTrackedPx = horizontalChase.value,
                        verticalDeltaPx = dragVerticalDeltaPx,
                        anchor = dragAnchorRoot,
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
        dragCrossRawPx = 0f
        horizontalChase.snapTo(0f)
        activeDragGesture = gesture
    }

    fun updateInteractivePanDelta(deltaY: Float, pointerRoot: Offset) {
        if (activeDragGesture != Ios26DismissGesture.Pan) return
        dragTravelPx = (dragTravelPx + deltaY).coerceAtLeast(0f)
        if (dragTravelPx > 0f) {
            dragCrossRawPx = pointerRoot.x - dragOriginHorizontalX
            horizontalChase.target = ios26CrossAxisOffset(dragCrossRawPx, restingDragRect.width)
        } else {
            dragOriginHorizontalX = pointerRoot.x
            dragCrossRawPx = 0f
            horizontalChase.target = 0f
        }
        val (nextFrame, nextProg) = ios26PanDismissedFrame(
            restingRect = restingDragRect,
            restingProgress = restingDragProgress,
            travelPx = dragTravelPx,
            horizontalOffsetPx = horizontalChase.value,
            anchor = dragAnchorRoot,
        )
        liveDragFrame = nextFrame
        liveDragProgress = nextProg
        publishDepth(nextProg)
    }

    fun updateInteractiveBackSwipe(pointerRoot: Offset) {
        if (activeDragGesture != Ios26DismissGesture.BackSwipe) return
        val dx = (pointerRoot.x - dragAnchorRoot.x).coerceAtLeast(0f)
        val dy = pointerRoot.y - dragAnchorRoot.y
        dragTravelPx = dx
        dragVerticalDeltaPx = dy
        horizontalChase.target = pointerRoot.x - dragOriginHorizontalX
        val (nextFrame, nextProg) = ios26BackSwipeDismissedFrame(
            restingRect = restingDragRect,
            restingProgress = restingDragProgress,
            travelPx = dragTravelPx,
            horizontalTrackedPx = horizontalChase.value,
            verticalDeltaPx = dragVerticalDeltaPx,
            anchor = dragAnchorRoot,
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
                            initialVelocity = releaseCarryVel.x,
                            animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                        )
                    }
                }
                val carryJobY = launch {
                    if (abs(releaseCarryVel.y) > 12f) {
                        carryY.animateTo(
                            targetValue = 0f,
                            initialVelocity = releaseCarryVel.y,
                            animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                        )
                    }
                }
                departureProgress.animateTo(
                    targetValue = 1f,
                    initialVelocity = commitSeed,
                    animationSpec = Ios26ZoomSpec.landingSpringSpec(speedWidthsPerSec),
                ) {
                    val depth = (departure.progress * (1f - value.coerceIn(0f, 1f))).coerceIn(0f, 1f)
                    publishDepth(depth)
                }
                carryJobX.join()
                carryJobY.join()
                flightProgress.snapTo(0f)
                activeDeparture = null
                pendingInteractiveCommit = false
                publishDepth(0f)
                isMounted = false
                latestOnDismissFinished()
            }
            latestOnDismissRequest()
        } else {
            activeCancelJob?.cancel()
            activeCancelJob = scope.launch {
                departureProgress.snapTo(0f)
                carryX.snapTo(0f)
                carryY.snapTo(0f)
                val returnRate = when (gesture) {
                    Ios26DismissGesture.Pan -> Ios26ZoomSpec.SCALE_GAIN * (-velocityRoot.y).coerceAtLeast(0f) /
                        restingDragRect.height.coerceAtLeast(1f)
                    Ios26DismissGesture.BackSwipe -> Ios26ZoomSpec.SCALE_GAIN * (-velocityRoot.x).coerceAtLeast(0f) /
                        restingDragRect.width.coerceAtLeast(1f)
                }
                val seed = ios26CommitVelocity(rate = returnRate, remainingScale = 1f)
                departureProgress.animateTo(
                    targetValue = 1f,
                    initialVelocity = seed,
                    animationSpec = Ios26ZoomSpec.returnSpringSpec(),
                ) {
                    val depth = (departure.progress + (1f - departure.progress) * value.coerceIn(0f, 1f))
                        .coerceIn(0f, 1f)
                    publishDepth(depth)
                }
                flightProgress.snapTo(1f)
                activeDeparture = null
                publishDepth(1f)
            }
        }
    }

    var lastFlightBookId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible, activeGroup.book.id) {
        if (visible) {
            val switchedCard = lastFlightBookId != null && lastFlightBookId != activeGroup.book.id
            val interruptedDeparture = activeDeparture
            lastFlightBookId = activeGroup.book.id
            activeCancelJob?.cancel()
            activeFlightJob?.cancel()
            pendingInteractiveCommit = false
            activeDragGesture = null
            liveDragFrame = null
            activeDeparture = null
            isHeaderScrolledOut = false
            isMounted = true
            isOpeningFlight = true
            carryX.snapTo(0f)
            carryY.snapTo(0f)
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
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = Ios26ZoomSpec.pushSpringSpec(),
            ) { publishDepth(value) }
            publishDepth(1f)
        } else if (isMounted && !pendingInteractiveCommit) {
            activeCancelJob?.cancel()
            activeDragGesture = null
            liveDragFrame = null
            activeDeparture = null
            isOpeningFlight = false
            carryX.snapTo(0f)
            carryY.snapTo(0f)
            flightProgress.animateTo(
                targetValue = 0f,
                animationSpec = Ios26ZoomSpec.pushSpringSpec(),
            ) { publishDepth(value) }
            publishDepth(0f)
            isMounted = false
            latestOnDismissFinished()
        }
    }

    if (!visible && !isMounted && flightProgress.value <= 0.002f && activeDeparture == null) return

    BackHandler(enabled = visible) {
        onDismissRequest()
    }

    val bodySurface = remember(activeGroup.book.id, activeGroup.isMangaBookmarkOnly, palette.primary, isDark) {
        resolveAnnotationTodayCardSurface(
            book = activeGroup.book,
            isMangaBookmarkOnly = activeGroup.isMangaBookmarkOnly,
            palette = palette,
            isDark = isDark,
        )
    }
    val heroTheme = lockedHeroTheme ?: remember(
        activeGroup.book.id,
        resolvedHeroBitmap,
        palette.primary,
        isDark,
    ) {
        resolveTodayCardHeroTheme(
            book = activeGroup.book,
            coverThumb = resolvedHeroBitmap,
            palette = palette,
            isDarkAppTheme = isDark,
        )
    }
    val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
    val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val subtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val hairlineColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.07f)
    val noteCalloutBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color(0xFFF3F4F8)
    val modalOrbPreBlurBundle = com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle(
        readingStyle = com.squartor.reader.ui.glass.LocalReadingStyle.current,
        isLight = !isDark,
    )
    val modalOrbBackdrop = modalOrbPreBlurBundle.effectiveBackdrop
    val orbIconColor by animateColorAsState(
        targetValue = if (!isDark && isHeaderScrolledOut) Color(0xFF14161F) else Color.White,
        animationSpec = tween(durationMillis = 180),
        label = "editorialModalOrbIconTint",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(68f),
    ) {
        @Suppress("UNUSED_VARIABLE")
        val chaseTickRead = dragChaseTick
        val rootW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val rootH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // Use visibility-invariant system bar insets so exiting immersive Reader never shifts the modal!
        val statusBarPx = maxOf(
            WindowInsets.statusBarsIgnoringVisibility.getTop(density),
            WindowInsets.displayCutout.getTop(density),
        ).toFloat()
        val navBarPx = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toFloat()

        val targetRect = computeFloatingTodayModalRect(
            rootWidthPx = rootW,
            rootHeightPx = rootH,
            statusBarPx = statusBarPx,
            navBarPx = navBarPx,
            density = density.density,
        )
        val fallbackSource = Rect(
            left = rootW * 0.14f,
            top = rootH * 0.25f,
            right = rootW * 0.86f,
            bottom = rootH * 0.56f,
        )
        val sourceRect = retainedRectRef[0] ?: fallbackSource
        currentTargetRectRef[0] = targetRect
        currentSourceRectRef[0] = sourceRect

        val isInteractiveScalePhase = liveDragFrame != null || activeDeparture != null
        val currentFrame: Ios26ZoomFrame = when {
            liveDragFrame != null -> liveDragFrame!!
            activeDeparture != null -> {
                val dep = activeDeparture!!
                ios26DepartureFrame(
                    u = departureProgress.value,
                    from = dep.frame,
                    toRect = if (dep.toSource) sourceRect else targetRect,
                    toCornerDp = if (dep.toSource) {
                        Ios26ZoomSpec.BENTO_CARD_CORNER_DP
                    } else {
                        Ios26ZoomSpec.FLOATING_MODAL_CORNER_DP
                    },
                    toSource = dep.toSource,
                    carryOffset = if (dep.toSource) Offset(carryX.value, carryY.value) else Offset.Zero,
                )
            }
            else -> ios26FlightFrame(
                t = flightProgress.value,
                sourceRect = sourceRect,
                targetRect = targetRect,
                pushing = isOpeningFlight,
                verticalLead = false,
            )
        }
        currentModalFrameRef[0] = currentFrame

        val effectiveDepth = when {
            liveDragFrame != null -> liveDragProgress
            activeDeparture != null -> {
                val dep = activeDeparture!!
                val u = departureProgress.value.coerceIn(0f, 1f)
                if (dep.toSource) dep.progress * (1f - u) else dep.progress + (1f - dep.progress) * u
            }
            else -> flightProgress.value.coerceIn(0f, 1f)
        }.coerceIn(0f, 1f)

        val scrimAlpha = (if (isDark) Ios26ZoomSpec.DIMMING_DARK_ALPHA else Ios26ZoomSpec.DIMMING_LIGHT_ALPHA) *
            effectiveDepth
        val targetWDp = with(density) { targetRect.width.toDp() }
        val targetHDp = with(density) { targetRect.height.toDp() }
        val sourceWDp = with(density) { sourceRect.width.toDp().value }.coerceIn(110f, targetWDp.value).dp
        val sourceHDp = with(density) { sourceRect.height.toDp().value }.coerceIn(216f, 252f).dp

        val curW = currentFrame.rect.width.coerceAtLeast(32f)
        val curH = currentFrame.rect.height.coerceAtLeast(32f)
        val curWDp = with(density) { curW.toDp() }
        val curHDp = with(density) { curH.toDp() }

        // During non-interactive one-shot open/close (`!isInteractiveScalePhase`), renderScale == 1.000f
        // and headerMorphT == flightProgress (actual cover & caption glide seamlessly into Route A header!).
        // During interactive pull-to-dismiss / back-swipe, headerMorphT locks at 1f and the entire settled
        // floating modal scales rigidly around the finger grab-point (`ZoomDismissPhysics.ios26`).
        val renderScale = if (isInteractiveScalePhase) {
            (curW / targetRect.width.coerceAtLeast(1f)).coerceIn(0.22f, 1.15f)
        } else {
            1f
        }
        val headerMorphT = if (isInteractiveScalePhase) 1f else flightProgress.value.coerceIn(0f, 1f)
        currentRenderScaleRef[0] = renderScale

        val cornerDp = currentFrame.cornerDp.coerceAtLeast(2f).dp
        val cardShape = AppleContinuousRoundedCornerShape(cornerDp)
        val shadowFade = ios26ShadowFade(
            currentWidthPx = curW,
            sourceWidthPx = sourceRect.width,
            targetWidthPx = targetRect.width,
        )
        val orbAlpha = ((effectiveDepth - 0.34f) / 0.34f).coerceIn(0f, 1f)
        val bodyContentAlpha = if (isInteractiveScalePhase) {
            (1f - currentFrame.sourceOpacity * 0.85f).coerceIn(0f, 1f)
        } else {
            ((effectiveDepth - 0.16f) / 0.32f).coerceIn(0f, 1f)
        }

        // Light dimming scrim preserving blurred colorful cover bokeh around all 4 floating card margins
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = visible && activeDragGesture == null,
                    onClick = onDismissRequest,
                ),
        )

        // Centered Floating Apple Editorial Modal Card
        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .offset {
                    IntOffset(
                        currentFrame.rect.left.roundToInt(),
                        currentFrame.rect.top.roundToInt(),
                    )
                }
                .size(width = curWDp, height = curHDp)
                .drawBehind {
                    if (shadowFade > 0.01f) {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = (16f + 14f * effectiveDepth).dp.toPx(),
                            tint = Color(0xFF060810),
                            alpha = (if (isDark) 0.48f else 0.22f) * shadowFade,
                            cornerRadiusPx = cornerDp.toPx(),
                        )
                    }
                }
                .graphicsLayer {
                    shape = cardShape
                    clip = true
                }
                .background(bodySurface)
                .pointerInput(visible) {
                    if (!visible) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val frameTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                        val downRoot = frameTopLeft + down.position
                        passiveDownRootRef[0] = downRoot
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
                                dragCrossRawPx = curRoot.x - dragOriginHorizontalX
                                horizontalChase.target = ios26CrossAxisOffset(dragCrossRawPx, restingDragRect.width)
                            }
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            val edgeReservePx = with(density) { com.squartor.reader.ui.components.SYSTEM_EDGE_RESERVE_DP.dp.toPx() }
            val heroDragModifier = Modifier.pointerInput(visible, touchSlop, rootW, edgeReservePx) {
                if (!visible) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                    val startScale = currentRenderScaleRef[0]
                    val startRoot = startTopLeft + down.position * startScale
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
                        val liveScale = currentRenderScaleRef[0]
                        val deltaLocal = change.positionChange()
                        val deltaRoot = deltaLocal * liveScale
                        val liveTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                        val curRoot = liveTopLeft + change.position * liveScale
                        tracker.addPosition(change.uptimeMillis, curRoot)
                        if (lockedGesture == null) {
                            accX += deltaRoot.x
                            accY += deltaRoot.y
                            if (accY > touchSlop && accY >= abs(accX)) {
                                lockedGesture = Ios26DismissGesture.Pan
                                beginInteractiveDrag(Ios26DismissGesture.Pan, startRoot)
                                change.consume()
                                updateInteractivePanDelta(accY - touchSlop, curRoot)
                            } else if (!inSystemEdge && accX > touchSlop && accX > abs(accY) * 1.15f) {
                                lockedGesture = Ios26DismissGesture.BackSwipe
                                beginInteractiveDrag(Ios26DismissGesture.BackSwipe, startRoot)
                                change.consume()
                                updateInteractiveBackSwipe(curRoot)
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

            val onBodyOverscrollDelta: (Float) -> Unit = { deltaY ->
                val rootDeltaY = deltaY * currentRenderScaleRef[0]
                if (activeDragGesture == null && rootDeltaY > 0f) {
                    beginInteractiveDrag(Ios26DismissGesture.Pan, passivePointerRootRef[0])
                }
                if (activeDragGesture == Ios26DismissGesture.Pan) {
                    updateInteractivePanDelta(rootDeltaY, passivePointerRootRef[0])
                }
            }
            val onBodyOverscrollFling: (Float) -> Unit = { velY ->
                if (activeDragGesture == Ios26DismissGesture.Pan) {
                    val passiveVel = runCatching { passiveVelocityTracker.calculateVelocity() }
                        .getOrDefault(Velocity.Zero)
                    val fallbackVelY = velY * currentRenderScaleRef[0]
                    val effectiveVelY = if (abs(passiveVel.y) > 1f) passiveVel.y else fallbackVelY
                    endInteractiveDrag(Offset(passiveVel.x, effectiveVelY))
                }
            }
            val isPanActiveNow = { activeDragGesture == Ios26DismissGesture.Pan && dragTravelPx > 0f }

            val stageModifier = if (isInteractiveScalePhase) {
                Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(width = targetWDp, height = targetHDp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = renderScale
                        scaleY = renderScale
                    }
            } else {
                Modifier.fillMaxSize()
            }

            Box(modifier = stageModifier) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .subpageGlassSceneBackdrop(
                            bundle = modalOrbPreBlurBundle,
                            topOnly = true,
                            topOnlyFraction = 0.24f,
                            useHeroPatchFreeze = false,
                        )
                        .background(bodySurface),
                ) {
                    if (activeGroup.isMangaBookmarkOnly) {
                        StatsFloatingMangaBookBody(
                            group = activeGroup,
                            bookCoverBitmap = resolvedHeroBitmap,
                            heroTheme = heroTheme,
                            sourceWDp = sourceWDp,
                            sourceHDp = sourceHDp,
                            bodyFixedWidthDp = targetWDp,
                            headerMorphT = headerMorphT,
                            heroDragModifier = heroDragModifier,
                            bodySurface = bodySurface,
                            bodyContentAlpha = bodyContentAlpha,
                            nowMillis = nowMillis,
                            palette = palette,
                            isDark = isDark,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            subtleText = subtleText,
                            resolveMangaBookmarkThumb = resolveMangaBookmarkThumb,
                            activeActionItemKey = activeActionItemKey,
                            slotAlphaProvider = slotAlphaProvider,
                            isPanActiveProvider = isPanActiveNow,
                            panTravelProvider = { dragTravelPx },
                            onHeaderScrolledOutChanged = { isHeaderScrolledOut = it },
                            onOverscrollDelta = onBodyOverscrollDelta,
                            onOverscrollFling = onBodyOverscrollFling,
                            onClickItem = onClickItem,
                            onLongPressItem = onLongPressItem,
                        )
                    } else {
                        StatsFloatingNovelBookBody(
                            group = activeGroup,
                            bookCoverThumb = resolvedHeroBitmap,
                            heroTheme = heroTheme,
                            sourceWDp = sourceWDp,
                            sourceHDp = sourceHDp,
                            bodyFixedWidthDp = targetWDp,
                            headerMorphT = headerMorphT,
                            heroDragModifier = heroDragModifier,
                            bodySurface = bodySurface,
                            bodyContentAlpha = bodyContentAlpha,
                            nowMillis = nowMillis,
                            colorSemantics = colorSemantics,
                            palette = palette,
                            isDark = isDark,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            subtleText = subtleText,
                            hairlineColor = hairlineColor,
                            noteCalloutBg = noteCalloutBg,
                            activeActionItemKey = activeActionItemKey,
                            slotAlphaProvider = slotAlphaProvider,
                            isPanActiveProvider = isPanActiveNow,
                            panTravelProvider = { dragTravelPx },
                            onHeaderScrolledOutChanged = { isHeaderScrolledOut = it },
                            onOverscrollDelta = onBodyOverscrollDelta,
                            onOverscrollFling = onBodyOverscrollFling,
                            onClickItem = { item, rect -> onClickItem(item, rect, null) },
                            onLongPressItem = onLongPressItem,
                        )
                    }
                }

                // Concentric top-right Liquid Glass Orbs: [ Share Markdown ] + [ × Close ]
                com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur(modalOrbPreBlurBundle) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp)
                        .graphicsLayer { alpha = orbAlpha },
                ) {
                    LiquidGlassOrb(
                        onTap = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExportBookMarkdown(activeGroup)
                        },
                        palette = palette,
                        size = 34.dp,
                        backdrop = modalOrbBackdrop,
                        contentDescription = "导出本书 Markdown",
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Share,
                            contentDescription = null,
                            tint = orbIconColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    LiquidGlassOrb(
                        onTap = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismissRequest()
                        },
                        palette = palette,
                        size = 34.dp,
                        backdrop = modalOrbBackdrop,
                        contentDescription = "关闭书籍标注卡片",
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Close,
                            contentDescription = null,
                            tint = orbIconColor,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                }
            }

            // Source cross-fade ONLY during interactive drag-release landing OR when closing after scrolling
            // past the editorial header (normal open/close at scroll top is 100% single-layer one-shot!).
            val landingCrossFadeAlpha = when {
                isInteractiveScalePhase && activeDeparture?.toSource == true -> currentFrame.sourceOpacity
                !isInteractiveScalePhase && !isOpeningFlight && isHeaderScrolledOut -> currentFrame.sourceOpacity
                else -> 0f
            }
            if (landingCrossFadeAlpha > 0.004f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = landingCrossFadeAlpha },
                ) {
                    StatsTodayNovelHeroArtworkAndGradient(
                        bookTitle = activeGroup.bookTitle,
                        coverBitmap = resolvedHeroBitmap,
                        heroTheme = heroTheme,
                        blurSpec = AppleProgressiveBlurSpec.BentoCard,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (activeGroup.isMangaBookmarkOnly) {
                        StatsTodayMangaHeroCollapsedCaption(
                            group = activeGroup,
                            nowMillis = nowMillis,
                            palette = palette,
                            isDark = isDark,
                            heroTheme = heroTheme,
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    } else {
                        StatsTodayNovelHeroCollapsedCaption(
                            group = activeGroup,
                            colorSemantics = colorSemantics,
                            palette = palette,
                            isDark = isDark,
                            heroTheme = heroTheme,
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    }
                }
            }
        }
    }
}
