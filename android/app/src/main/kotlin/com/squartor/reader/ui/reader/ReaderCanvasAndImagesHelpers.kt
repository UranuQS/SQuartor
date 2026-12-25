package com.squartor.reader.ui.reader

import android.text.TextPaint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun ReaderPageViewport(
    bookId: String,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    currentChapterIndex: Int,
    chapterCount: Int,
    composedPages: List<ComposedPage>,
    immersiveReady: Boolean,
    isClosing: Boolean = false,
    overlayState: ReaderOverlayState,
    isFootnoteOpen: Boolean = false,
    pagerState: PagerState,
    pagerWindowState: PagerWindowState,
    liveChapterPageLookup: ((Int) -> ComposedPage?)? = null,
    curlController: ReaderCurlController? = null,
    scrollListState: LazyListState,
    scrollStreamItems: List<ScrollStreamItem>,
    directMangaScrollItemLookup: ((Int) -> ScrollStreamItem)? = null,
    density: Float,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    footnoteAccentArgb: Int = NativeStaticLayoutPager.DEFAULT_FOOTNOTE_ACCENT_ARGB,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    effectiveTopPadding: Dp,
    safeBottom: Dp,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    hiddenFootnoteRect: Rect? = null,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    curlFooterConfig: CurlFooterConfig? = null,
    bookmarkedPageKeys: Set<Long> = emptySet(),
    bookmarkAccentColor: Color = Color(0xFF4C8BF5),
    bookmarkAnimateToken: Int = 0,
    searchHighlight: ReaderSearchHighlightState? = null,
    imagePulse: ReaderImagePulseState? = null,
    pageAnnotations: List<ReaderAnnotation> = emptyList(),
    pageCharacterNotes: List<CharacterNote> = emptyList(),
    activeSelectionRange: IntRange? = null,
    activeSelectionChapterIndex: Int = -1,
    selectionBloomProgress: Float = 1f,
    selectionBloomOrigin: Offset? = null,
    isSelectionDismissing: Boolean = false,
    ttsHighlightRange: IntRange? = null,
    ttsHighlightChapterIndex: Int = -1,
    onTapAnnotation: ((ReaderAnnotation, Rect) -> Unit)? = null,
    onTapCharacterNote: ((CharacterNote, Rect) -> Unit)? = null,
    onLongPressText: ((CharHitResult, Offset) -> Unit)? = null,
    onDragSelectionHandle: ((isStartHandle: Boolean, dragOffsetInPage: Offset) -> Unit)? = null,
    onDragSelectionHandleEnd: (() -> Unit)? = null,
    isMangaMode: Boolean = LocalReaderMangaMode.current,
    mangaLoupeState: MangaLoupeState? = null,
    readerRootCoordsHolder: Array<LayoutCoordinates?>? = null,
    isMangaRtl: Boolean = false,
    mangaSpreadSlots: List<MangaSpreadSlot> = emptyList(),
    isWebComic: Boolean = false,
    chapterTitles: List<String> = emptyList(),
    onRequestStepChapter: ((Int) -> Unit)? = null,
    mangaScrollOverlayState: ReaderMangaScrollOverlayState? = null,
) {
            val isPaperDark = readerPaper.background.luminance() < 0.5f
            val resolvedSelectionChapter = if (activeSelectionChapterIndex >= 0) activeSelectionChapterIndex else currentChapterIndex
            val resolvedTtsChapter = if (ttsHighlightChapterIndex >= 0) ttsHighlightChapterIndex else currentChapterIndex
            val selectionLocked = activeSelectionRange != null
            val loupeActive = mangaLoupeState?.isActive == true
            val allowsViewportScroll = allowsReaderViewportScroll(
                isClosing = isClosing,
                overlayState = overlayState,
                isFootnoteOpen = isFootnoteOpen,
                selectionLocked = selectionLocked,
                loupeActive = loupeActive,
            )
            val isLoupeAllowed = isMangaMode &&
                style.mangaLoupeEnabled &&
                overlayState == ReaderOverlayState.None &&
                !isClosing &&
                !isFootnoteOpen
            val ribbonEndPadding = maxOf(style.pageMargin.dp, 20.dp)
            val pagesReady = composedPages.isNotEmpty()
            // Physical vertical deck-swap transition for WebComic scroll chapter stepping:
            // Captures a 1-shot GPU GraphicsLayer of the outgoing chapter right on pull release,
            // holds it seamlessly across any brief async chapter load (!pagesReady -> 0 blank dark flash!),
            // then glides outgoing chapter out along pull momentum while incoming chapter glides in smoothly.
            val outgoingChapterLayer = rememberGraphicsLayer()
            val outgoingChapterRecorded = remember(bookId) { booleanArrayOf(false) }
            var captureOutgoingOnNextDraw by remember(bookId) { mutableStateOf(false) }
            var outgoingTransitionActive by remember(bookId) { mutableStateOf(false) }
            var outgoingTransitionDir by remember(bookId) { mutableFloatStateOf(0f) }
            var outgoingSourceChapter by remember(bookId) { mutableIntStateOf(-1) }
            val outgoingTransitionProgress = remember(bookId) { Animatable(1f) }
            DisposableEffect(bookId, outgoingChapterLayer) {
                onDispose {
                    outgoingChapterRecorded[0] = false
                    outgoingChapterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
            LaunchedEffect(outgoingTransitionActive, currentChapterIndex, pagesReady, isWebComic, style.readingFlow.isPaged) {
                if (!outgoingTransitionActive) return@LaunchedEffect
                if (!isWebComic || style.readingFlow.isPaged) {
                    outgoingTransitionActive = false
                    outgoingChapterRecorded[0] = false
                    outgoingTransitionProgress.snapTo(1f)
                    outgoingChapterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    return@LaunchedEffect
                }
                if (currentChapterIndex != outgoingSourceChapter && pagesReady) {
                    // Allow 1 VSync frame for `scrollListState.scrollToItem` to settle onto page 0 / last page
                    withFrameNanos { }
                    outgoingTransitionProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    )
                    outgoingTransitionActive = false
                    outgoingChapterRecorded[0] = false
                    outgoingChapterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                } else {
                    // Safety timeout in case network chapter load fails or is cancelled
                    delay(1500L)
                    if (outgoingTransitionActive) {
                        outgoingTransitionProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        )
                        outgoingTransitionActive = false
                        outgoingChapterRecorded[0] = false
                        outgoingChapterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                }
            }
            var showLoadingSpinner by remember(bookId, currentChapterIndex) { mutableStateOf(false) }
            LaunchedEffect(pagesReady, bookId, currentChapterIndex) {
                if (pagesReady) {
                    showLoadingSpinner = false
                } else {
                    delay(360L)
                    showLoadingSpinner = true
                }
            }
            val initiallyReady = remember(bookId) { pagesReady }
            val contentRevealAlphaState = remember(bookId) {
                Animatable(if (initiallyReady || !immersiveReady) 1f else 0f)
            }
            LaunchedEffect(pagesReady, immersiveReady, outgoingTransitionActive) {
                if (!immersiveReady || outgoingTransitionActive) {
                    // Hero 展开期由外层 readerContentReveal 统一驱动溶出；WebComic 滚动切章期由
                    // outgoingTransitionProgress 统一驱动双层滑动溶出，避免叠加内部 90ms 淡入。
                    if (contentRevealAlphaState.value < 0.999f) {
                        contentRevealAlphaState.snapTo(1f)
                    }
                } else if (pagesReady && contentRevealAlphaState.value < 0.999f) {
                    contentRevealAlphaState.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
                    )
                } else if (!pagesReady && contentRevealAlphaState.value != 0f) {
                    contentRevealAlphaState.snapTo(0f)
                }
            }
            val contentRevealAlpha = if (!immersiveReady || outgoingTransitionActive) 1f else contentRevealAlphaState.value

            // Smooth cross-dissolve when toggling Horizontal <-> Vertical text writing:
            // Holds the settled outgoing ComposedPage during async repagination (0 snap / 0 blank flash),
            // then dissolves smoothly over 260ms once the target-orientation ComposedPage is mounted underneath.
            val targetVerticalText = !isMangaMode && style.verticalWriting
            val useCurlStageForOrientation = style.readingFlow == ReadingFlowMode.curl &&
                mangaSpreadSlots.isEmpty() &&
                curlController != null
            val currentVisibleOrientationPage: ComposedPage? = if (style.readingFlow.isPaged) {
                val activeSlotIdx = if (useCurlStageForOrientation) {
                    curlController.currentSlot
                } else {
                    pagerState.currentPage
                }
                pagerWindowState.slots.getOrNull(activeSlotIdx)?.page ?: composedPages.firstOrNull()
            } else {
                (scrollStreamItems.getOrNull(scrollListState.firstVisibleItemIndex) as? ScrollStreamItem.PageBlock)?.page
                    ?: composedPages.firstOrNull()
            }
            fun pageMatchesVerticalOrientation(page: ComposedPage?, wantVertical: Boolean): Boolean {
                if (page == null) return false
                var hasText = false
                for (el in page.elements) {
                    if (el is PageElement.TextSlice) {
                        hasText = true
                        if ((el.verticalData != null) == wantVertical) return true
                    }
                }
                return !hasText
            }
            val lastSettledOrientationSnapRef = remember(bookId) {
                arrayOfNulls<Pair<ComposedPage, ReadingStyle>>(1)
            }
            var orientationCrossfadeSnap by remember(bookId) {
                mutableStateOf<Pair<ComposedPage, ReadingStyle>?>(null)
            }
            val orientationCrossfadeAlpha = remember(bookId) { Animatable(0f) }
            val lastAppliedVerticalRef = remember(bookId) { booleanArrayOf(targetVerticalText) }
            val latestVisiblePageForOrientation = rememberUpdatedState(currentVisibleOrientationPage)
            val latestStyleForOrientation = rememberUpdatedState(style)
            if (orientationCrossfadeSnap == null &&
                currentVisibleOrientationPage != null &&
                pageMatchesVerticalOrientation(currentVisibleOrientationPage, targetVerticalText)
            ) {
                lastSettledOrientationSnapRef[0] = currentVisibleOrientationPage to style
            }
            LaunchedEffect(bookId, targetVerticalText) {
                if (lastAppliedVerticalRef[0] == targetVerticalText) return@LaunchedEffect
                val leavingVertical = lastAppliedVerticalRef[0]
                lastAppliedVerticalRef[0] = targetVerticalText
                val liveLeaving = latestVisiblePageForOrientation.value
                val outgoing = when {
                    liveLeaving != null && pageMatchesVerticalOrientation(liveLeaving, leavingVertical) ->
                        liveLeaving to latestStyleForOrientation.value.copy(verticalWriting = leavingVertical)
                    else -> orientationCrossfadeSnap ?: lastSettledOrientationSnapRef[0]
                }
                if (outgoing == null) return@LaunchedEffect
                orientationCrossfadeSnap = outgoing
                orientationCrossfadeAlpha.snapTo(1f)
                withTimeoutOrNull(260L) {
                    snapshotFlow {
                        pageMatchesVerticalOrientation(latestVisiblePageForOrientation.value, targetVerticalText)
                    }.first { it }
                }
                // Wait 1 VSync so the target-orientation page is rasterized underneath before dissolving out
                withFrameNanos { }
                orientationCrossfadeAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                )
                orientationCrossfadeSnap = null
            }

            Box(modifier = Modifier.fillMaxSize()) {
            if (!pagesReady) {
                if (showLoadingSpinner && !outgoingTransitionActive) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidGlassActivityIndicator(color = readerPaper.text.copy(alpha = 0.7f))
                    }
                }
            } else {
                var neighborPrewarmReady by remember(bookId) { mutableStateOf(false) }
                LaunchedEffect(bookId, immersiveReady, isClosing) {
                    if (!neighborPrewarmReady && immersiveReady && !isClosing) {
                        delay(120L)
                        neighborPrewarmReady = true
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (contentRevealAlpha < 0.999f) {
                                Modifier.graphicsLayer {
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    alpha = contentRevealAlpha
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                val useCurlStage = style.readingFlow == ReadingFlowMode.curl &&
                    mangaSpreadSlots.isEmpty() &&
                    curlController != null
                val viewportModeKey = when {
                    !style.readingFlow.isPaged -> 2
                    useCurlStage -> 1
                    else -> 0
                }
                AnimatedContent(
                    targetState = viewportModeKey,
                    transitionSpec = {
                        fadeIn(
                            animationSpec = tween(
                                durationMillis = 240,
                                delayMillis = 50,
                                easing = FastOutSlowInEasing,
                            ),
                        ) togetherWith fadeOut(
                            animationSpec = tween(
                                durationMillis = 190,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    },
                    label = "readerFlowModeCrossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { modeKey ->
                when (modeKey) {
                1 -> {
                val activeCurl = curlController
                if (activeCurl != null) {
                    ReaderCurlPageStage(
                        curlController = activeCurl,
                        overlayActive = !allowsViewportScroll,
                        isRtl = isMangaRtl,
                        pagerState = pagerState,
                        pagerWindowState = pagerWindowState,
                        liveChapterPageLookup = liveChapterPageLookup,
                        chapterCount = chapterCount,
                        style = style,
                        readerPaper = readerPaper,
                        bodyPaint = bodyPaint,
                        titlePaint = titlePaint,
                        footnoteAccentArgb = footnoteAccentArgb,
                        horizontalMarginPx = horizontalMarginPx,
                        topMarginPx = topMarginPx,
                        contentWidthPx = contentWidthPx,
                        loadImageBytes = loadImageBytes,
                        onImageDecoded = onImageDecoded,
                        hiddenImageSrc = hiddenImageSrc,
                        hiddenFootnoteRect = hiddenFootnoteRect,
                        onImageTapRootX = onImageTapRootX,
                        onImageLongPress = onImageLongPress,
                        footerConfig = curlFooterConfig,
                        bookmarkAnimateToken = bookmarkAnimateToken,
                        searchHighlight = searchHighlight,
                        imagePulse = imagePulse,
                        highlightAccentColor = bookmarkAccentColor,
                        pageAnnotations = pageAnnotations,
                        pageCharacterNotes = pageCharacterNotes,
                        activeSelectionRange = activeSelectionRange,
                        activeSelectionChapterIndex = resolvedSelectionChapter,
                        selectionBloomProgress = selectionBloomProgress,
                        selectionBloomOrigin = selectionBloomOrigin,
                        isSelectionDismissing = isSelectionDismissing,
                        ttsHighlightRange = ttsHighlightRange,
                        ttsHighlightChapterIndex = resolvedTtsChapter,
                        onTapAnnotation = onTapAnnotation,
                        onTapCharacterNote = onTapCharacterNote,
                        onLongPressText = onLongPressText,
                        onDragSelectionHandle = onDragSelectionHandle,
                        onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                    )
                }
                }
                0 -> {
                val coverShadowBrush = remember {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.26f),
                            Color.Black.copy(alpha = 0.09f),
                            Color.Transparent,
                        ),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                val coverShadowBrushRtl = remember {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.09f),
                            Color.Black.copy(alpha = 0.26f),
                        ),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = isMangaRtl,
                    beyondViewportPageCount = if (neighborPrewarmReady) 1 else 0,
                    userScrollEnabled = allowsViewportScroll,
                    modifier = Modifier.fillMaxSize(),
                ) { windowIdx ->
                    val slot = pagerWindowState.slots.getOrNull(windowIdx)
                    val spreadSlot = if (isMangaMode && pagerWindowState.isDirectChapterStream) {
                        mangaSpreadSlots.getOrNull(windowIdx)
                    } else {
                        null
                    }
                    val page = slot?.page ?: if (pagerWindowState.isDirectChapterStream) {
                        val chIdx = spreadSlot?.primaryPageIndex ?: slot?.chapterIndex ?: windowIdx
                        liveChapterPageLookup?.invoke(chIdx)
                    } else {
                        null
                    }
                    // 将翻页偏移读取完全推迟至 graphicsLayer / drawWithContent 阶段，翻页全程零重组、零画刷分配
                    val staticPageZ = (10000 - windowIdx).toFloat()

                    val pageTurnModifier = when (style.readingFlow) {
                        ReadingFlowMode.cover -> {
                            val coverSign = if (isMangaRtl) -1f else 1f
                            Modifier
                                .zIndex(staticPageZ)
                                .graphicsLayer {
                                    val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                        .coerceIn(-1f, 1f)
                                    // Pure translation avoids fractional scale changes on vector text layers,
                                    // eliminating per-frame glyph atlas re-rasterization while preserving cover depth shadow.
                                    translationX = if (pageOffset < 0f) pageOffset * size.width * coverSign else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                }
                                .background(readerPaper.background)
                        }

                        ReadingFlowMode.slide -> Modifier.background(readerPaper.background)

                        ReadingFlowMode.curl, ReadingFlowMode.scroll -> Modifier.background(readerPaper.background)
                    }

                    val pageOverlayModifier = when (style.readingFlow) {
                        ReadingFlowMode.cover -> Modifier.drawBehind {
                            val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                            if (pageOffset < -0.002f && pageOffset > -0.998f) {
                                val turnProgress = (1f + pageOffset).coerceIn(0f, 1f)
                                val fadeFactor = (1f - turnProgress * 0.25f).coerceIn(0.2f, 1f)
                                val shadowW = (34f * density).coerceAtLeast(16f)
                                drawRect(
                                    color = Color.Black.copy(alpha = 0.13f * (-pageOffset)),
                                )
                                if (!isMangaRtl) {
                                    val upperRightX = (size.width * (-pageOffset)).coerceIn(0f, size.width)
                                    val shadowEnd = (upperRightX + shadowW).coerceAtMost(size.width)
                                    if (shadowEnd > upperRightX) {
                                        val visibleRatio = ((shadowEnd - upperRightX) / shadowW).coerceIn(0f, 1f)
                                        withTransform({
                                            translate(left = upperRightX, top = 0f)
                                            scale(scaleX = shadowW, scaleY = 1f, pivot = Offset.Zero)
                                        }) {
                                            drawRect(
                                                brush = coverShadowBrush,
                                                topLeft = Offset.Zero,
                                                size = Size(visibleRatio, size.height),
                                                alpha = fadeFactor,
                                            )
                                        }
                                    }
                                } else {
                                    val upperLeftEdgeX = (size.width * (1f + pageOffset)).coerceIn(0f, size.width)
                                    val shadowStart = (upperLeftEdgeX - shadowW).coerceAtLeast(0f)
                                    if (upperLeftEdgeX > shadowStart) {
                                        val visibleRatio = ((upperLeftEdgeX - shadowStart) / shadowW).coerceIn(0f, 1f)
                                        withTransform({
                                            translate(left = shadowStart, top = 0f)
                                            scale(scaleX = shadowW, scaleY = 1f, pivot = Offset.Zero)
                                        }) {
                                            drawRect(
                                                brush = coverShadowBrushRtl,
                                                topLeft = Offset(1f - visibleRatio, 0f),
                                                size = Size(visibleRatio, size.height),
                                                alpha = fadeFactor,
                                            )
                                        }
                                    }
                                }
                            } else if (pageOffset > 0.002f && pageOffset < 0.998f) {
                                val edgeW = (1.2f * density).coerceAtLeast(1f)
                                drawRect(
                                    color = readerPaper.text.copy(alpha = 0.12f),
                                    topLeft = Offset(if (isMangaRtl) 0f else (size.width - edgeW).coerceAtLeast(0f), 0f),
                                    size = Size(edgeW, size.height),
                                )
                            }
                        }

                        ReadingFlowMode.slide, ReadingFlowMode.curl, ReadingFlowMode.scroll -> null
                    }

                    Box(modifier = pageTurnModifier.fillMaxSize()) {
                        if (spreadSlot != null && spreadSlot.isPaired) {
                            val leftPage = liveChapterPageLookup?.invoke(spreadSlot.leftPageIndex!!)
                            val rightPage = liveChapterPageLookup?.invoke(spreadSlot.rightPageIndex!!)
                            MangaDualPageSpreadView(
                                leftPage = leftPage,
                                rightPage = rightPage,
                                style = style,
                                mutedColor = readerPaper.muted,
                                topMarginPx = topMarginPx,
                                loadImageBytes = loadImageBytes,
                                onImageDecoded = onImageDecoded,
                                hiddenImageSrc = hiddenImageSrc,
                                onImageTapRootX = onImageTapRootX,
                                onImageLongPress = onImageLongPress,
                                mangaLoupeState = mangaLoupeState,
                                readerRootCoordsHolder = readerRootCoordsHolder,
                                isLoupeAllowed = isLoupeAllowed,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (page != null) {
                            StaticLayoutPageCanvas(
                                page = page,
                                style = style,
                                bodyPaint = bodyPaint,
                                titlePaint = titlePaint,
                                mutedColor = readerPaper.muted,
                                footnoteAccentArgb = footnoteAccentArgb,
                                horizontalMarginPx = horizontalMarginPx,
                                topMarginPx = topMarginPx,
                                contentWidthPx = contentWidthPx,
                                loadImageBytes = loadImageBytes,
                                onImageDecoded = onImageDecoded,
                                hiddenImageSrc = hiddenImageSrc,
                                hiddenFootnoteCenter = if (hiddenFootnoteRect != null && windowIdx == pagerState.currentPage) hiddenFootnoteRect.center else null,
                                onImageTapRootX = onImageTapRootX,
                                onImageLongPress = onImageLongPress,
                                cacheTextLayer = true,
                                searchHighlight = searchHighlight,
                                imagePulse = imagePulse,
                                highlightAccentColor = bookmarkAccentColor,
                                isPaperDark = isPaperDark,
                                pageAnnotations = pageAnnotations,
                                pageCharacterNotes = pageCharacterNotes,
                                activeSelectionRange = if (activeSelectionRange != null && windowIdx == pagerState.currentPage) activeSelectionRange else null,
                                activeSelectionChapterIndex = resolvedSelectionChapter,
                                selectionBloomProgress = selectionBloomProgress,
                                selectionBloomOrigin = selectionBloomOrigin,
                                isSelectionDismissing = isSelectionDismissing,
                                ttsHighlightRange = ttsHighlightRange,
                                ttsHighlightChapterIndex = resolvedTtsChapter,
                                onTapAnnotation = onTapAnnotation,
                                onTapCharacterNote = onTapCharacterNote,
                                onLongPressText = onLongPressText,
                                onDragSelectionHandle = onDragSelectionHandle,
                                onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                                isMangaMode = isMangaMode,
                                isScrollPage = false,
                                mangaLoupeState = mangaLoupeState,
                                readerRootCoordsHolder = readerRootCoordsHolder,
                                isLoupeAllowed = isLoupeAllowed,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                LiquidGlassActivityIndicator(
                                    color = readerPaper.muted.copy(alpha = 0.45f),
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        if (slot != null && !slot.isPlaceholder) {
                            val slotBookmarked = if (spreadSlot != null) {
                                spreadSlot.pageIndices.any { chIdx ->
                                    CurlFooterConfig.bookmarkKey(chIdx, 0) in bookmarkedPageKeys
                                }
                            } else {
                                CurlFooterConfig.bookmarkKey(
                                    slot.chapterIndex,
                                    slot.pageIndexInChapter,
                                ) in bookmarkedPageKeys
                            }
                            PaperRibbonBookmark(
                                isBookmarked = slotBookmarked,
                                accentColor = bookmarkAccentColor,
                                isPaperDark = isPaperDark,
                                animateToken = bookmarkAnimateToken,
                                isActiveSlotProvider = { windowIdx == pagerState.currentPage },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = ribbonEndPadding),
                            )
                        }
                        if (pageOverlayModifier != null) {
                            Box(modifier = Modifier.fillMaxSize().then(pageOverlayModifier))
                        }
                    }
                }
                }
                else -> {
                if (!isMangaMode && style.verticalWriting) {
                // 文字竖排连续滚动模式：从右向左无缝横向卷轴流
                val scrollContentPadding = resolveReaderScrollContentPadding(
                    isMangaMode = false,
                    pageMarginDp = style.pageMargin.dp,
                    effectiveTopPadding = effectiveTopPadding,
                    safeBottom = safeBottom,
                )
                val lastStreamChapter = scrollStreamItems.lastOrNull()?.chapterIndex ?: currentChapterIndex
                val isAtScrollBookEnd = lastStreamChapter >= chapterCount - 1
                val composeDensity = LocalDensity.current
                val verticalColGapPx = with(composeDensity) { (style.fontSize * 0.65f).dp.toPx().coerceAtLeast(10f) }
                LazyRow(
                    state = scrollListState,
                    reverseLayout = true,
                    userScrollEnabled = allowsViewportScroll,
                    contentPadding = PaddingValues(
                        start = scrollContentPadding.horizontalDp,
                        end = scrollContentPadding.horizontalDp,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = scrollStreamItems,
                        key = { it.key },
                        contentType = { item ->
                            when (item) {
                                is ScrollStreamItem.ChapterDivider -> "v-divider"
                                is ScrollStreamItem.PageBlock -> "v-page"
                                is ScrollStreamItem.MangaPlaceholder -> "v-placeholder"
                            }
                        },
                    ) { item ->
                        when (item) {
                            is ScrollStreamItem.MangaPlaceholder -> {
                                Box(modifier = Modifier.fillMaxHeight().width(0.dp))
                            }

                            is ScrollStreamItem.ChapterDivider -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(
                                            start = 18.dp,
                                            end = 18.dp,
                                            top = scrollContentPadding.topDp,
                                            bottom = scrollContentPadding.bottomDp,
                                        ),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .width(0.6.dp)
                                            .background(readerPaper.text.copy(alpha = 0.14f)),
                                    )
                                    Text(
                                        text = "第\n${item.chapterIndex + 1}\n章",
                                        color = readerPaper.muted.copy(alpha = 0.70f),
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .width(0.6.dp)
                                            .background(readerPaper.text.copy(alpha = 0.14f)),
                                    )
                                }
                            }

                            is ScrollStreamItem.PageBlock -> {
                                val hasImage = item.page.elements.any { it is PageElement.ImageSlice }
                                val verticalData = item.page.elements.firstNotNullOfOrNull { (it as? PageElement.TextSlice)?.verticalData }
                                val trimLeftPx = if (!hasImage && verticalData != null && verticalData.columns.isNotEmpty()) {
                                    val minColX = verticalData.columns.minOf { it.x }
                                    (minColX - verticalColGapPx).coerceAtLeast(0f)
                                } else {
                                    0f
                                }
                                val minDisplayWidthPx = (contentWidthPx * 0.22f).coerceAtLeast(verticalColGapPx * 3f)
                                val displayWidthPx = (contentWidthPx.toFloat() - trimLeftPx)
                                    .coerceIn(minDisplayWidthPx, contentWidthPx.toFloat().coerceAtLeast(minDisplayWidthPx))
                                val blockBookmarked = CurlFooterConfig.bookmarkKey(
                                    item.chapterIndex,
                                    item.pageIndexInChapter,
                                ) in bookmarkedPageKeys
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(with(composeDensity) { displayWidthPx.toDp() }),
                                ) {
                                    StaticLayoutPageCanvas(
                                        page = item.page,
                                        style = style,
                                        bodyPaint = bodyPaint,
                                        titlePaint = titlePaint,
                                        mutedColor = readerPaper.muted,
                                        footnoteAccentArgb = footnoteAccentArgb,
                                        horizontalMarginPx = (-trimLeftPx).toInt(),
                                        topMarginPx = topMarginPx,
                                        contentWidthPx = contentWidthPx,
                                        loadImageBytes = loadImageBytes,
                                        onImageDecoded = onImageDecoded,
                                        hiddenImageSrc = hiddenImageSrc,
                                        hiddenFootnoteCenter = null,
                                        onImageTapRootX = onImageTapRootX,
                                        onImageLongPress = onImageLongPress,
                                        cacheTextLayer = true,
                                        searchHighlight = searchHighlight,
                                        imagePulse = imagePulse,
                                        highlightAccentColor = bookmarkAccentColor,
                                        isPaperDark = isPaperDark,
                                        pageAnnotations = pageAnnotations,
                                        pageCharacterNotes = pageCharacterNotes,
                                        activeSelectionRange = activeSelectionRange,
                                        activeSelectionChapterIndex = resolvedSelectionChapter,
                                        selectionBloomProgress = selectionBloomProgress,
                                        selectionBloomOrigin = selectionBloomOrigin,
                                        isSelectionDismissing = isSelectionDismissing,
                                        ttsHighlightRange = ttsHighlightRange,
                                        ttsHighlightChapterIndex = resolvedTtsChapter,
                                        onTapAnnotation = onTapAnnotation,
                                        onTapCharacterNote = onTapCharacterNote,
                                        onLongPressText = onLongPressText,
                                        onDragSelectionHandle = onDragSelectionHandle,
                                        onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                                        isMangaMode = false,
                                        isScrollPage = true,
                                        mangaLoupeState = mangaLoupeState,
                                        readerRootCoordsHolder = readerRootCoordsHolder,
                                        isLoupeAllowed = isLoupeAllowed,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    PaperRibbonBookmark(
                                        isBookmarked = blockBookmarked,
                                        accentColor = bookmarkAccentColor,
                                        isPaperDark = isPaperDark,
                                        animateToken = bookmarkAnimateToken,
                                        isActiveSlot = true,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(end = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (isAtScrollBookEnd) {
                        item(key = "book-vertical-scroll-end-marker") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(horizontal = 28.dp),
                            ) {
                                Text(
                                    text = "｜\n全\n书\n完\n｜",
                                    color = readerPaper.muted.copy(alpha = 0.65f),
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            } else {
                // 滚动模式 (Seamless continuous Vertical Scroll stream + Elastic Pull-to-Next/Prev Chapter for Online Comics)
                val scrollContentPadding = resolveReaderScrollContentPadding(
                    isMangaMode = isMangaMode,
                    pageMarginDp = style.pageMargin.dp,
                    effectiveTopPadding = effectiveTopPadding,
                    safeBottom = safeBottom,
                )
                val lastStreamChapter = if (directMangaScrollItemLookup != null) {
                    (chapterCount - 1).coerceAtLeast(0)
                } else {
                    scrollStreamItems.lastOrNull()?.chapterIndex ?: currentChapterIndex
                }
                val isAtScrollBookEnd = lastStreamChapter >= chapterCount - 1
                val hasNextChapter = isWebComic && onRequestStepChapter != null && currentChapterIndex < chapterCount - 1
                val hasPrevChapter = isWebComic && onRequestStepChapter != null && currentChapterIndex > 0
                val nextChapterTitle = chapterTitles.getOrNull(currentChapterIndex + 1)?.ifBlank { "第 ${currentChapterIndex + 2} 话" }
                    ?: "第 ${currentChapterIndex + 2} 话"
                val prevChapterTitle = chapterTitles.getOrNull(currentChapterIndex - 1)?.ifBlank { "第 $currentChapterIndex 话" }
                    ?: "第 $currentChapterIndex 话"

                val pullScope = rememberCoroutineScope()
                val pullView = LocalView.current
                val pullDensity = LocalDensity.current
                val maxPullPx = with(pullDensity) { 108.dp.toPx() }
                val triggerPullPx = with(pullDensity) { 64.dp.toPx() }
                // Signed damped overscroll: >0 means pulling UP at bottom (next chapter), <0 means pulling DOWN at top (prev chapter)
                val elasticPullAnim = remember(bookId) { Animatable(0f) }
                val chapterTransitionSlideY = remember(bookId) { Animatable(0f) }
                var activePullAnimJob by remember(bookId) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                var activeChapterSlideJob by remember(bookId) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                var rawPullAccum by remember(bookId) { mutableFloatStateOf(0f) }
                var thresholdHapticFired by remember(bookId) { mutableStateOf(false) }
                var pendingStepSourceChapter by remember(bookId) { mutableIntStateOf(-1) }

                val latestHasNext by rememberUpdatedState(hasNextChapter)
                val latestHasPrev by rememberUpdatedState(hasPrevChapter)
                val latestCurrentChapter by rememberUpdatedState(currentChapterIndex)
                val latestOnStepChapter by rememberUpdatedState(onRequestStepChapter)
                val latestOverlayState by rememberUpdatedState(mangaScrollOverlayState)

                fun publishPullPx(value: Float) {
                    latestOverlayState?.elasticPullPxState?.floatValue = value
                }

                fun snapPullClean(damped: Float) {
                    publishPullPx(damped)
                    activePullAnimJob?.cancel()
                    activePullAnimJob = pullScope.launch {
                        elasticPullAnim.snapTo(damped)
                    }
                }

                fun cancelInFlightChapterSlide() {
                    if (activeChapterSlideJob != null || abs(chapterTransitionSlideY.value) > 0.1f) {
                        activeChapterSlideJob?.cancel()
                        activeChapterSlideJob = pullScope.launch {
                            chapterTransitionSlideY.snapTo(0f)
                        }
                    }
                    if (outgoingTransitionActive && currentChapterIndex != outgoingSourceChapter) {
                        outgoingTransitionActive = false
                        outgoingChapterRecorded[0] = false
                        outgoingChapterLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        pullScope.launch { outgoingTransitionProgress.snapTo(1f) }
                    }
                }

                fun triggerPhysicalChapterStep(delta: Int) {
                    val srcChapter = latestCurrentChapter
                    pendingStepSourceChapter = srcChapter
                    pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    outgoingSourceChapter = srcChapter
                    outgoingTransitionDir = delta.toFloat()
                    outgoingChapterRecorded[0] = false
                    captureOutgoingOnNextDraw = true
                    activePullAnimJob?.cancel()
                    activePullAnimJob = pullScope.launch {
                        // Wait 1 draw pass so `drawWithContent` records the live outgoing chapter at its pulled offset
                        withFrameNanos { }
                        if (outgoingChapterRecorded[0]) {
                            outgoingTransitionProgress.snapTo(0f)
                            outgoingTransitionActive = true
                        }
                        publishPullPx(0f)
                        elasticPullAnim.snapTo(0f)
                        latestOnStepChapter?.invoke(delta)
                    }
                }

                SideEffect {
                    mangaScrollOverlayState?.let { overlay ->
                        overlay.triggerPullPxState.floatValue = triggerPullPx
                        overlay.hasNextChapterState.value = hasNextChapter
                        overlay.hasPrevChapterState.value = hasPrevChapter
                        overlay.nextChapterTitleState.value = nextChapterTitle
                        overlay.prevChapterTitleState.value = prevChapterTitle
                    }
                }
                DisposableEffect(bookId, mangaScrollOverlayState) {
                    onDispose {
                        mangaScrollOverlayState?.let { overlay ->
                            overlay.elasticPullPxState.floatValue = 0f
                            overlay.hasNextChapterState.value = false
                            overlay.hasPrevChapterState.value = false
                        }
                    }
                }
                LaunchedEffect(pendingStepSourceChapter) {
                    if (pendingStepSourceChapter >= 0) {
                        delay(900L)
                        pendingStepSourceChapter = -1
                    }
                }

                fun dampPull(raw: Float): Float {
                    val sign = if (raw >= 0f) 1f else -1f
                    val mag = abs(raw)
                    return sign * maxPullPx * (1f - exp(-mag / (maxPullPx * 1.45f)))
                }

                val chapterBoundaryNestedScroll = remember(
                    bookId,
                    isWebComic,
                    maxPullPx,
                    triggerPullPx,
                ) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (!isWebComic || source != NestedScrollSource.UserInput) return Offset.Zero
                            if (pendingStepSourceChapter == latestCurrentChapter) return Offset.Zero
                            // Unwind active upward bottom pull when user drags back down
                            if (rawPullAccum > 0f && available.y > 0f) {
                                val consumeY = minOf(available.y, rawPullAccum)
                                rawPullAccum = (rawPullAccum - consumeY).coerceAtLeast(0f)
                                val damped = dampPull(rawPullAccum)
                                if (abs(damped) < triggerPullPx * 0.85f) thresholdHapticFired = false
                                snapPullClean(damped)
                                return Offset(0f, consumeY)
                            }
                            // Unwind active downward top pull when user drags back up
                            if (rawPullAccum < 0f && available.y < 0f) {
                                val consumeY = maxOf(available.y, rawPullAccum)
                                rawPullAccum = (rawPullAccum - consumeY).coerceAtMost(0f)
                                val damped = dampPull(rawPullAccum)
                                if (abs(damped) < triggerPullPx * 0.85f) thresholdHapticFired = false
                                snapPullClean(damped)
                                return Offset(0f, consumeY)
                            }
                            return Offset.Zero
                        }

                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource,
                        ): Offset {
                            if (!isWebComic || source != NestedScrollSource.UserInput) return Offset.Zero
                            if (pendingStepSourceChapter == latestCurrentChapter) return Offset.Zero
                            // Pulling UP past bottom of last page -> Next Chapter
                            if (available.y < -0.5f && latestHasNext && !scrollListState.canScrollForward) {
                                cancelInFlightChapterSlide()
                                rawPullAccum = (rawPullAccum + (-available.y)).coerceAtLeast(0f)
                                val damped = dampPull(rawPullAccum)
                                if (damped >= triggerPullPx && !thresholdHapticFired) {
                                    thresholdHapticFired = true
                                    pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                snapPullClean(damped)
                                return Offset(0f, available.y)
                            }
                            // Pulling DOWN past top of first page -> Prev Chapter
                            if (available.y > 0.5f && latestHasPrev && !scrollListState.canScrollBackward) {
                                cancelInFlightChapterSlide()
                                rawPullAccum = (rawPullAccum - available.y).coerceAtMost(0f)
                                val damped = dampPull(rawPullAccum)
                                if (abs(damped) >= triggerPullPx && !thresholdHapticFired) {
                                    thresholdHapticFired = true
                                    pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                snapPullClean(damped)
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (!isWebComic || rawPullAccum == 0f) return Velocity.Zero
                            val damped = dampPull(rawPullAccum)
                            val canStep = pendingStepSourceChapter != latestCurrentChapter
                            val shouldGoNext = canStep && damped >= triggerPullPx && latestHasNext
                            val shouldGoPrev = canStep && damped <= -triggerPullPx && latestHasPrev
                            rawPullAccum = 0f
                            thresholdHapticFired = false
                            if (shouldGoNext) {
                                triggerPhysicalChapterStep(1)
                            } else if (shouldGoPrev) {
                                triggerPhysicalChapterStep(-1)
                            } else {
                                activePullAnimJob?.cancel()
                                activePullAnimJob = pullScope.launch {
                                    elasticPullAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                    ) {
                                        publishPullPx(value)
                                    }
                                }
                            }
                            return Velocity(0f, available.y)
                        }
                    }
                }

                var lastAnimatedChapterIdx by remember(bookId) { mutableIntStateOf(currentChapterIndex) }
                val chapterSlidePx = with(LocalDensity.current) { 20.dp.toPx() }
                LaunchedEffect(currentChapterIndex, isWebComic) {
                    if (isWebComic && currentChapterIndex != lastAnimatedChapterIdx) {
                        val dir = if (currentChapterIndex > lastAnimatedChapterIdx) 1f else -1f
                        lastAnimatedChapterIdx = currentChapterIndex
                        pendingStepSourceChapter = -1
                        rawPullAccum = 0f
                        thresholdHapticFired = false
                        activePullAnimJob?.cancel()
                        publishPullPx(0f)
                        elasticPullAnim.snapTo(0f)
                        activeChapterSlideJob?.cancel()
                        if (!outgoingTransitionActive) {
                            chapterTransitionSlideY.snapTo(dir * chapterSlidePx)
                            activeChapterSlideJob = launch {
                                chapterTransitionSlideY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 440f),
                                )
                            }
                        } else {
                            chapterTransitionSlideY.snapTo(0f)
                        }
                    } else {
                        lastAnimatedChapterIdx = currentChapterIndex
                        pendingStepSourceChapter = -1
                    }
                }

                val overscrollOverride = if (isWebComic && onRequestStepChapter != null) {
                    null
                } else {
                    LocalOverscrollFactory.current
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isWebComic && onRequestStepChapter != null) Modifier.nestedScroll(chapterBoundaryNestedScroll) else Modifier)
                        .drawWithContent {
                            if (captureOutgoingOnNextDraw && isWebComic && size.width > 1f && size.height > 1f) {
                                val wPx = size.width.roundToInt().coerceAtLeast(1)
                                val hPx = size.height.roundToInt().coerceAtLeast(1)
                                outgoingChapterLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                outgoingChapterLayer.clip = true
                                outgoingChapterLayer.record(size = IntSize(wPx, hPx)) {
                                    this@drawWithContent.drawContent()
                                }
                                outgoingChapterRecorded[0] = true
                                captureOutgoingOnNextDraw = false
                            }
                            drawContent()
                        },
                ) {
                CompositionLocalProvider(LocalOverscrollFactory provides overscrollOverride) {
                LazyColumn(
                    state = scrollListState,
                    // 信息栏展开时仍允许继续滚动阅读；目录/设置等浮层面板、选择文字、放大镜、脚注、关闭动画期间锁定。
                    userScrollEnabled = allowsViewportScroll,
                    contentPadding = PaddingValues(
                        start = scrollContentPadding.horizontalDp,
                        top = scrollContentPadding.topDp,
                        end = scrollContentPadding.horizontalDp,
                        bottom = if (isMangaMode && !isAtScrollBookEnd) 0.dp else scrollContentPadding.bottomDp,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isWebComic) {
                                if (outgoingTransitionActive) {
                                    val p = outgoingTransitionProgress.value.coerceIn(0f, 1f)
                                    val readyToReveal = currentChapterIndex != outgoingSourceChapter
                                    if (!readyToReveal) {
                                        alpha = 0f
                                        translationY = 0f
                                    } else {
                                        val inT = (p / 0.72f).coerceIn(0f, 1f)
                                        alpha = inT * inT * (3f - 2f * inT)
                                        translationY = outgoingTransitionDir * size.height * 0.24f * (1f - p)
                                    }
                                } else {
                                    alpha = 1f
                                    translationY = -elasticPullAnim.value + chapterTransitionSlideY.value
                                }
                            }
                        },
                ) {
                    val renderScrollItem: @Composable (ScrollStreamItem) -> Unit = { item ->
                        when (item) {
                            is ScrollStreamItem.MangaPlaceholder -> {
                                if (item.naturalHeightPx > 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(with(LocalDensity.current) { item.naturalHeightPx.toDp() }),
                                    )
                                } else {
                                    Box(modifier = Modifier.fillMaxWidth().height(0.dp))
                                }
                            }

                            is ScrollStreamItem.ChapterDivider -> {
                                if (!isMangaMode) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 28.dp, bottom = 20.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(0.6.dp)
                                                .background(readerPaper.text.copy(alpha = 0.12f)),
                                        )
                                        Text(
                                            text = "第 ${item.chapterIndex + 1} 章",
                                            color = readerPaper.muted.copy(alpha = 0.68f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(0.6.dp)
                                                .background(readerPaper.text.copy(alpha = 0.12f)),
                                        )
                                    }
                                }
                            }

                            is ScrollStreamItem.PageBlock -> {
                                val scrollHiddenCenter = hiddenFootnoteRect?.let { rect ->
                                    val info = scrollListState.layoutInfo
                                    val vis = info.visibleItemsInfo.firstOrNull { it.key == item.key }
                                    if (vis != null) {
                                        val itemTopY = vis.offset.toFloat() - info.viewportStartOffset.toFloat()
                                        Offset(
                                            x = rect.center.x - horizontalMarginPx.toFloat(),
                                            y = rect.center.y - itemTopY,
                                        )
                                    } else {
                                        null
                                    }
                                }
                                val blockBookmarked = CurlFooterConfig.bookmarkKey(
                                    item.chapterIndex,
                                    item.pageIndexInChapter,
                                ) in bookmarkedPageKeys
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(with(LocalDensity.current) { item.naturalHeightPx.toDp() }),
                                ) {
                                    StaticLayoutPageCanvas(
                                        page = item.page,
                                        style = style,
                                        bodyPaint = bodyPaint,
                                        titlePaint = titlePaint,
                                        mutedColor = readerPaper.muted,
                                        footnoteAccentArgb = footnoteAccentArgb,
                                        horizontalMarginPx = 0,
                                        topMarginPx = 0,
                                        contentWidthPx = contentWidthPx,
                                        loadImageBytes = loadImageBytes,
                                        onImageDecoded = onImageDecoded,
                                        hiddenImageSrc = hiddenImageSrc,
                                        hiddenFootnoteCenter = scrollHiddenCenter,
                                        onImageTapRootX = onImageTapRootX,
                                        onImageLongPress = onImageLongPress,
                                        cacheTextLayer = true,
                                        searchHighlight = searchHighlight,
                                        imagePulse = imagePulse,
                                        highlightAccentColor = bookmarkAccentColor,
                                        isPaperDark = isPaperDark,
                                        pageAnnotations = pageAnnotations,
                                        pageCharacterNotes = pageCharacterNotes,
                                        activeSelectionRange = activeSelectionRange,
                                        activeSelectionChapterIndex = resolvedSelectionChapter,
                                        selectionBloomProgress = selectionBloomProgress,
                                        selectionBloomOrigin = selectionBloomOrigin,
                                        isSelectionDismissing = isSelectionDismissing,
                                        ttsHighlightRange = ttsHighlightRange,
                                        ttsHighlightChapterIndex = resolvedTtsChapter,
                                        onTapAnnotation = onTapAnnotation,
                                        onTapCharacterNote = onTapCharacterNote,
                                        onLongPressText = onLongPressText,
                                        onDragSelectionHandle = onDragSelectionHandle,
                                        onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                                        isMangaMode = isMangaMode,
                                        isScrollPage = true,
                                        mangaLoupeState = mangaLoupeState,
                                        readerRootCoordsHolder = readerRootCoordsHolder,
                                        isLoupeAllowed = isLoupeAllowed,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    PaperRibbonBookmark(
                                        isBookmarked = blockBookmarked,
                                        accentColor = bookmarkAccentColor,
                                        isPaperDark = isPaperDark,
                                        animateToken = bookmarkAnimateToken,
                                        isActiveSlot = true,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(end = if (isMangaMode) 20.dp else 0.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (directMangaScrollItemLookup != null) {
                        items(
                            count = chapterCount,
                            key = { ch -> "scroll-ch-$ch-p-0" },
                            contentType = { "direct-manga-slot" },
                        ) { ch ->
                            renderScrollItem(directMangaScrollItemLookup(ch))
                        }
                    } else {
                        items(
                            items = scrollStreamItems,
                            key = { it.key },
                            contentType = { item ->
                                when (item) {
                                    is ScrollStreamItem.ChapterDivider -> "divider"
                                    is ScrollStreamItem.PageBlock -> "page"
                                    is ScrollStreamItem.MangaPlaceholder -> "manga-placeholder"
                                }
                            },
                        ) { item ->
                            renderScrollItem(item)
                        }
                    }

                    if (!hasNextChapter && isAtScrollBookEnd) {
                        item(key = "book-scroll-end-marker") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                            ) {
                                Text(
                                    text = "— 全书完 —",
                                    color = readerPaper.muted.copy(alpha = 0.65f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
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
                }
            }
            }
            val activeOrientationSnap = orientationCrossfadeSnap
            if (activeOrientationSnap != null && orientationCrossfadeAlpha.value > 0.002f) {
                val (snapPage, snapStyle) = activeOrientationSnap
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = orientationCrossfadeAlpha.value.coerceIn(0f, 1f)
                        }
                        .background(readerPaper.background),
                ) {
                    StaticLayoutPageCanvas(
                        page = snapPage,
                        style = snapStyle,
                        bodyPaint = bodyPaint,
                        titlePaint = titlePaint,
                        mutedColor = readerPaper.muted,
                        footnoteAccentArgb = footnoteAccentArgb,
                        horizontalMarginPx = horizontalMarginPx,
                        topMarginPx = topMarginPx,
                        contentWidthPx = contentWidthPx,
                        loadImageBytes = loadImageBytes,
                        onImageDecoded = onImageDecoded,
                        hiddenImageSrc = hiddenImageSrc,
                        hiddenFootnoteCenter = null,
                        onImageTapRootX = {},
                        onImageLongPress = { _, _ -> },
                        cacheTextLayer = true,
                        searchHighlight = searchHighlight,
                        imagePulse = null,
                        highlightAccentColor = bookmarkAccentColor,
                        isPaperDark = isPaperDark,
                        pageAnnotations = pageAnnotations,
                        pageCharacterNotes = pageCharacterNotes,
                        activeSelectionRange = null,
                        activeSelectionChapterIndex = -1,
                        selectionBloomProgress = 0f,
                        selectionBloomOrigin = null,
                        isSelectionDismissing = false,
                        ttsHighlightRange = null,
                        ttsHighlightChapterIndex = -1,
                        onTapAnnotation = null,
                        onTapCharacterNote = null,
                        onLongPressText = null,
                        onDragSelectionHandle = null,
                        onDragSelectionHandleEnd = null,
                        isMangaMode = isMangaMode,
                        isScrollPage = false,
                        mangaLoupeState = null,
                        readerRootCoordsHolder = readerRootCoordsHolder,
                        isLoupeAllowed = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (isWebComic && !style.readingFlow.isPaged && outgoingTransitionActive && outgoingChapterRecorded[0]) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = outgoingTransitionProgress.value.coerceIn(0f, 1f)
                            val outT = ((p - 0.06f) / 0.78f).coerceIn(0f, 1f)
                            val outAlpha = 1f - outT * outT * (3f - 2f * outT)
                            val outScale = 1f - 0.04f * p
                            alpha = outAlpha
                            scaleX = outScale
                            scaleY = outScale
                            translationY = -outgoingTransitionDir * size.height * 0.32f * p
                        }
                        .drawBehind {
                            drawLayer(outgoingChapterLayer)
                        },
                )
            }
            }
}
