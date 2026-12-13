package com.squartor.reader.ui.reader

import android.text.TextPaint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.launch
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.ios27GlassSurface
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val LocalReaderMangaMode = staticCompositionLocalOf { false }

internal fun resolveReaderImageCornerRadiusDp(isMangaMode: Boolean): Dp =
    if (isMangaMode) 0.dp else 10.dp

/**
 * 信息栏（Chrome）展开时仍允许用户直接滑动翻页或上下滚动；
 * 仅在目录/设置/搜索等模态面板、脚注弹层、划词、放大镜或关闭动画期间锁定视口滚动。
 */
internal fun allowsReaderViewportScroll(
    isClosing: Boolean,
    overlayState: ReaderOverlayState,
    isFootnoteOpen: Boolean,
    selectionLocked: Boolean,
    loupeActive: Boolean,
): Boolean = !isClosing &&
    (overlayState == ReaderOverlayState.None || overlayState == ReaderOverlayState.Chrome) &&
    !isFootnoteOpen &&
    !selectionLocked &&
    !loupeActive

internal data class ReaderScrollContentPaddingSpec(
    val horizontalDp: Dp,
    val topDp: Dp,
    val bottomDp: Dp,
)

/**
 * Pure JVM-testable scroll-mode padding contract:
 * - Manga mode uses 0.dp horizontal/top padding for 100% full-width seamless panel stitching.
 * - Prose/novel mode ALWAYS retains user page margins, top safe inset, and bottom status-bar clearance.
 */
internal fun resolveReaderScrollContentPadding(
    isMangaMode: Boolean,
    pageMarginDp: Dp,
    effectiveTopPadding: Dp,
    safeBottom: Dp,
): ReaderScrollContentPaddingSpec = if (isMangaMode) {
    ReaderScrollContentPaddingSpec(
        horizontalDp = 0.dp,
        topDp = 0.dp,
        bottomDp = safeBottom + 40.dp,
    )
} else {
    ReaderScrollContentPaddingSpec(
        horizontalDp = pageMarginDp,
        topDp = effectiveTopPadding,
        bottomDp = safeBottom + 76.dp,
    )
}

internal enum class ReaderTapAction {
    PreviousPage,
    NextPage,
    ToggleChrome,
    None,
}

/**
 * Pure JVM-testable tap zone resolver supporting LTR, user-reversed tap, and Japanese manga RTL.
 */
internal fun resolveReaderTapAction(
    tapXRatio: Float,
    tapPageTurnEnabled: Boolean,
    reverseTapPageTurn: Boolean,
    isMangaRtl: Boolean,
): ReaderTapAction {
    val ratio = tapXRatio.coerceIn(0f, 1f)
    val flipDirection = reverseTapPageTurn xor isMangaRtl
    return when {
        ratio < 0.30f -> {
            if (!tapPageTurnEnabled) ReaderTapAction.None
            else if (flipDirection) ReaderTapAction.NextPage
            else ReaderTapAction.PreviousPage
        }
        ratio > 0.70f -> {
            if (!tapPageTurnEnabled) ReaderTapAction.None
            else if (flipDirection) ReaderTapAction.PreviousPage
            else ReaderTapAction.NextPage
        }
        else -> ReaderTapAction.ToggleChrome
    }
}

/**
 * Pure JVM-testable volume-key turn resolver.
 * Volume Down always advances to the logical next page (including Japanese manga RTL mode,
 * where next-page itself flips right-to-left) unless the user explicitly enables [reverseVolumeKeyPageTurn].
 */
@Suppress("UNUSED_PARAMETER")
internal fun resolveVolumeKeyAdvancesNext(
    isVolumeUp: Boolean,
    reverseVolumeKeyPageTurn: Boolean,
    isMangaRtl: Boolean,
): Boolean = if (reverseVolumeKeyPageTurn) isVolumeUp else !isVolumeUp

internal data class ReaderSearchHighlightState(
    val chapterIndex: Int,
    val charOffset: Int,
    val matchLength: Int,
    val matchText: String,
    val triggerSeq: Int,
)

internal data class ReaderImagePulseState(
    val imageSrc: String,
    val triggerSeq: Int,
)

/**
 * Paper-embedded woven V-notch silk bookmark ribbon (`14×26dp`, accent color @ 90%).
 * Rendered strictly inside each paper page container so it moves and curls physically
 * with the page in Slide, Cover, Scroll, and Curl modes.
 *
 * Motion contract:
 * - Adding bookmark on active page: spring drop from top paper edge (`dampingRatio = 0.55f, stiffness = 420f`)
 *   paired with a subtle 2° pendulum settle.
 * - Removing bookmark on active page: smooth 160ms retract back above top paper edge.
 * - Navigating to an already-bookmarked page: snaps settled at `1f` with zero spurious replay.
 */
@Composable
internal fun PaperRibbonBookmark(
    isBookmarked: Boolean,
    accentColor: Color,
    isPaperDark: Boolean,
    animateToken: Int,
    isActiveSlot: Boolean = true,
    isActiveSlotProvider: (() -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val ribbonWidth = 14.dp
    val ribbonHeight = 26.dp
    val ribbonHeightPx = with(density) { ribbonHeight.toPx() }
    val progress = remember { Animatable(if (isBookmarked) 1f else 0f) }
    val swayDeg = remember { Animatable(0f) }
    var lastBookmarked by remember { mutableStateOf(isBookmarked) }
    var lastToken by remember { mutableIntStateOf(animateToken) }
    val latestIsActiveSlotProvider by rememberUpdatedState(isActiveSlotProvider)

    LaunchedEffect(isBookmarked, animateToken) {
        val activeNow = latestIsActiveSlotProvider?.invoke() ?: isActiveSlot
        val stateChanged = isBookmarked != lastBookmarked
        val tokenChanged = animateToken != lastToken
        lastBookmarked = isBookmarked
        lastToken = animateToken
        if (stateChanged && activeNow && tokenChanged) {
            if (isBookmarked) {
                progress.snapTo(0f)
                swayDeg.snapTo(-2.2f)
                launch {
                    swayDeg.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.38f, stiffness = 260f),
                    )
                }
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                )
            } else {
                swayDeg.snapTo(0f)
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                )
            }
        } else {
            swayDeg.snapTo(0f)
            val target = if (isBookmarked) 1f else 0f
            if (abs(progress.value - target) > 0.001f) {
                progress.snapTo(target)
            }
        }
    }

    val p = progress.value
    if (p <= 0.004f) return

    val topDarkened = remember(accentColor) { lerpColor(accentColor, Color.Black, 0.16f).copy(alpha = 0.90f) }
    val midFill = remember(accentColor) { accentColor.copy(alpha = 0.92f) }
    val bottomFill = remember(accentColor) { lerpColor(accentColor, Color.Black, 0.06f).copy(alpha = 0.88f) }
    val sheenColor = remember(isPaperDark) { Color.White.copy(alpha = if (isPaperDark) 0.14f else 0.22f) }
    val shadowColor = remember(isPaperDark) { Color.Black.copy(alpha = if (isPaperDark) 0.34f else 0.14f) }
    val ribbonPath = remember { Path() }
    val shadowPath = remember { Path() }

    Box(
        modifier = modifier
            .size(width = ribbonWidth, height = ribbonHeight)
            .graphicsLayer {
                translationY = -(1f - p) * ribbonHeightPx
                rotationZ = swayDeg.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                alpha = (p * 2.2f).coerceIn(0f, 1f)
            }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val notchDepth = 5.5.dp.toPx().coerceAtMost(h * 0.32f)
                val shadowShiftX = 1.1.dp.toPx()
                val shadowShiftY = 1.4.dp.toPx()

                fun buildSwallowtail(path: Path, dx: Float, dy: Float) {
                    path.rewind()
                    path.moveTo(dx, dy)
                    path.lineTo(w + dx, dy)
                    path.lineTo(w + dx, h + dy)
                    path.lineTo(w * 0.5f + dx, (h - notchDepth) + dy)
                    path.lineTo(dx, h + dy)
                    path.close()
                }

                buildSwallowtail(shadowPath, shadowShiftX, shadowShiftY)
                buildSwallowtail(ribbonPath, 0f, 0f)

                val fillBrush = Brush.verticalGradient(
                    0.0f to topDarkened,
                    0.24f to midFill,
                    1.0f to bottomFill,
                )
                val sheenBrush = Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.45f to sheenColor,
                    1.0f to Color.Transparent,
                    startX = w * 0.18f,
                    endX = w * 0.56f,
                )
                val sheenTopLeft = Offset(w * 0.18f, 0f)
                val sheenSize = Size(w * 0.38f, h - notchDepth * 0.65f)

                onDrawBehind {
                    drawPath(path = shadowPath, color = shadowColor)
                    drawPath(path = ribbonPath, brush = fillBrush)
                    drawRect(
                        brush = sheenBrush,
                        topLeft = sheenTopLeft,
                        size = sheenSize,
                    )
                }
            },
    )
}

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
            LaunchedEffect(pagesReady, immersiveReady) {
                if (!immersiveReady) {
                    // Hero 展开期由外层 readerContentReveal 统一驱动溶出，跳过内部 90ms 二次淡入，
                    // 杜绝冷开分页就绪首帧把半透明空白页冻进 readerTransitionFreezeLayer。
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
            val contentRevealAlpha = if (!immersiveReady) 1f else contentRevealAlphaState.value

            if (!pagesReady) {
                if (showLoadingSpinner) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = readerPaper.text.copy(alpha = 0.7f), strokeWidth = 2.4.dp)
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
                val isPagedViewport = style.readingFlow.isPaged
                if (isPagedViewport) {
                val useCurlStage = style.readingFlow == ReadingFlowMode.curl &&
                    mangaSpreadSlots.isEmpty()
                if (useCurlStage && curlController != null) {
                    ReaderCurlPageStage(
                        curlController = curlController,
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
                        ttsHighlightRange = ttsHighlightRange,
                        ttsHighlightChapterIndex = resolvedTtsChapter,
                        onTapAnnotation = onTapAnnotation,
                        onTapCharacterNote = onTapCharacterNote,
                        onLongPressText = onLongPressText,
                        onDragSelectionHandle = onDragSelectionHandle,
                        onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                    )
                } else {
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
                                CircularProgressIndicator(
                                    color = readerPaper.muted.copy(alpha = 0.45f),
                                    strokeWidth = 2.dp,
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
            } else if (!isMangaMode && style.verticalWriting) {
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
                val lastStreamChapter = scrollStreamItems.lastOrNull()?.chapterIndex ?: currentChapterIndex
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
                val elasticPullAnim = remember(bookId, currentChapterIndex) { Animatable(0f) }
                var rawPullAccum by remember(bookId, currentChapterIndex) { mutableFloatStateOf(0f) }
                var thresholdHapticFired by remember(bookId, currentChapterIndex) { mutableStateOf(false) }

                val latestHasNext by rememberUpdatedState(hasNextChapter)
                val latestHasPrev by rememberUpdatedState(hasPrevChapter)
                val latestOnStepChapter by rememberUpdatedState(onRequestStepChapter)

                fun dampPull(raw: Float): Float {
                    val sign = if (raw >= 0f) 1f else -1f
                    val mag = abs(raw)
                    return sign * maxPullPx * (1f - exp(-mag / (maxPullPx * 1.45f)))
                }

                val chapterBoundaryNestedScroll = remember(
                    bookId,
                    currentChapterIndex,
                    isWebComic,
                    maxPullPx,
                    triggerPullPx,
                ) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (!isWebComic || source != NestedScrollSource.UserInput) return Offset.Zero
                            // Unwind active upward bottom pull when user drags back down
                            if (rawPullAccum > 0f && available.y > 0f) {
                                val consumeY = minOf(available.y, rawPullAccum)
                                rawPullAccum = (rawPullAccum - consumeY).coerceAtLeast(0f)
                                val damped = dampPull(rawPullAccum)
                                if (abs(damped) < triggerPullPx * 0.85f) thresholdHapticFired = false
                                pullScope.launch { elasticPullAnim.snapTo(damped) }
                                return Offset(0f, consumeY)
                            }
                            // Unwind active downward top pull when user drags back up
                            if (rawPullAccum < 0f && available.y < 0f) {
                                val consumeY = maxOf(available.y, rawPullAccum)
                                rawPullAccum = (rawPullAccum - consumeY).coerceAtMost(0f)
                                val damped = dampPull(rawPullAccum)
                                if (abs(damped) < triggerPullPx * 0.85f) thresholdHapticFired = false
                                pullScope.launch { elasticPullAnim.snapTo(damped) }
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
                            // Pulling UP past bottom of last page -> Next Chapter
                            if (available.y < -0.5f && latestHasNext && !scrollListState.canScrollForward) {
                                rawPullAccum = (rawPullAccum + (-available.y)).coerceAtLeast(0f)
                                val damped = dampPull(rawPullAccum)
                                if (damped >= triggerPullPx && !thresholdHapticFired) {
                                    thresholdHapticFired = true
                                    pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                pullScope.launch { elasticPullAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            // Pulling DOWN past top of first page -> Prev Chapter
                            if (available.y > 0.5f && latestHasPrev && !scrollListState.canScrollBackward) {
                                rawPullAccum = (rawPullAccum - available.y).coerceAtMost(0f)
                                val damped = dampPull(rawPullAccum)
                                if (abs(damped) >= triggerPullPx && !thresholdHapticFired) {
                                    thresholdHapticFired = true
                                    pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                pullScope.launch { elasticPullAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (!isWebComic || rawPullAccum == 0f) return Velocity.Zero
                            val damped = elasticPullAnim.value
                            val shouldGoNext = damped >= triggerPullPx && latestHasNext
                            val shouldGoPrev = damped <= -triggerPullPx && latestHasPrev
                            rawPullAccum = 0f
                            thresholdHapticFired = false
                            if (shouldGoNext) {
                                pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                // Smoothly fade/settle current chapter while handing off to next chapter (ZERO harsh snapTo(0) teleport!)
                                pullScope.launch {
                                    elasticPullAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
                                    )
                                }
                                latestOnStepChapter?.invoke(1)
                            } else if (shouldGoPrev) {
                                pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                pullScope.launch {
                                    elasticPullAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
                                    )
                                }
                                latestOnStepChapter?.invoke(-1)
                            } else {
                                elasticPullAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                )
                            }
                            return Velocity(0f, available.y)
                        }
                    }
                }

                val chapterTransitionAlpha = remember { Animatable(1f) }
                val chapterTransitionSlideY = remember { Animatable(0f) }
                var lastAnimatedChapterIdx by remember { mutableIntStateOf(currentChapterIndex) }
                val chapterSlidePx = with(LocalDensity.current) { 36.dp.toPx() }
                LaunchedEffect(currentChapterIndex, isWebComic) {
                    if (isWebComic && currentChapterIndex != lastAnimatedChapterIdx) {
                        val dir = if (currentChapterIndex > lastAnimatedChapterIdx) 1f else -1f
                        lastAnimatedChapterIdx = currentChapterIndex
                        chapterTransitionAlpha.snapTo(0f)
                        chapterTransitionSlideY.snapTo(dir * chapterSlidePx)
                        launch {
                            chapterTransitionAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                            )
                        }
                        launch {
                            chapterTransitionSlideY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                            )
                        }
                    } else {
                        lastAnimatedChapterIdx = currentChapterIndex
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isWebComic && onRequestStepChapter != null) Modifier.nestedScroll(chapterBoundaryNestedScroll) else Modifier),
                ) {
                LazyColumn(
                    state = scrollListState,
                    // 信息栏展开时仍允许继续滚动阅读；目录/设置等浮层面板、选择文字、放大镜、脚注、关闭动画期间锁定。
                    userScrollEnabled = allowsViewportScroll,
                    contentPadding = PaddingValues(
                        start = scrollContentPadding.horizontalDp,
                        top = scrollContentPadding.topDp,
                        end = scrollContentPadding.horizontalDp,
                        bottom = if (isMangaMode && !isAtScrollBookEnd && !hasNextChapter) 0.dp else scrollContentPadding.bottomDp,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isWebComic) {
                                alpha = chapterTransitionAlpha.value
                                translationY = -elasticPullAnim.value + chapterTransitionSlideY.value
                            }
                        },
                ) {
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

                    if (hasNextChapter) {
                        item(key = "webcomic-next-chapter-footer-$currentChapterIndex") {
                            val pullVal = elasticPullAnim.value.coerceAtLeast(0f)
                            val pullFrac = (pullVal / triggerPullPx).coerceIn(0f, 1f)
                            val ready = pullVal >= triggerPullPx
                            val targetBg = if (ready) {
                                lerpColor(
                                    if (isPaperDark) Color(0xFF161C28) else Color(0xFFF3F6FC),
                                    bookmarkAccentColor,
                                    if (isPaperDark) 0.34f else 0.18f,
                                ).copy(alpha = 0.88f)
                            } else {
                                if (isPaperDark) Color(0xFF181C26).copy(alpha = 0.82f) else Color(0xFFF6F7FB).copy(alpha = 0.90f)
                            }
                            val targetBorder = if (ready) {
                                bookmarkAccentColor.copy(alpha = 0.78f)
                            } else {
                                if (isPaperDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.14f)
                            }
                            val targetText = if (ready) {
                                if (isPaperDark) lerpColor(bookmarkAccentColor, Color.White, 0.32f) else bookmarkAccentColor
                            } else {
                                if (isPaperDark) Color(0xFFF1F4FA) else Color(0xFF1B1F2A)
                            }
                            val pillBg by animateColorAsState(
                                targetValue = targetBg,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                label = "nextChapPillBg",
                            )
                            val pillBorder by animateColorAsState(
                                targetValue = targetBorder,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                label = "nextChapPillBorder",
                            )
                            val pillTextColor by animateColorAsState(
                                targetValue = targetText,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                label = "nextChapPillText",
                            )
                            val pillScale by animateFloatAsState(
                                targetValue = if (ready) 1.045f else (1f + pullFrac * 0.02f),
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                label = "nextChapPillScale",
                            )
                            val arrowRotation by animateFloatAsState(
                                targetValue = if (ready) 180f else 0f,
                                animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                                label = "nextChapArrowRot",
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 24.dp, bottom = 36.dp, start = 24.dp, end = 24.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = pillScale
                                            scaleY = pillScale
                                        }
                                        // NEVER sample LocalVitroBackdrop inside a glassBackdrop-recorded Reader canvas:
                                        // drawing an ancestor backdrop inside itself creates a RenderNode cycle (SIGSEGV stack overflow)!
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .drawBehind {
                                            if (pullFrac > 0.01f && !ready) {
                                                drawRect(
                                                    color = bookmarkAccentColor.copy(alpha = if (isPaperDark) 0.24f else 0.14f),
                                                    size = Size(size.width * pullFrac, size.height),
                                                )
                                            }
                                        }
                                        .border(0.95.dp, pillBorder, CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            pullView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onRequestStepChapter?.invoke(1)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = null,
                                        tint = pillTextColor,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .graphicsLayer { rotationZ = arrowRotation },
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    AnimatedContent(
                                        targetState = ready,
                                        transitionSpec = {
                                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                                slideInVertically(tween(180, easing = FastOutSlowInEasing)) { if (targetState) it / 3 else -it / 3 })
                                                .togetherWith(
                                                    fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                                        slideOutVertically(tween(130, easing = FastOutSlowInEasing)) { if (targetState) -it / 3 else it / 3 },
                                                )
                                        },
                                        label = "nextChapPillLabel",
                                    ) { isReady ->
                                        Text(
                                            text = if (isReady) {
                                                "松开进入下一章 · $nextChapterTitle"
                                            } else {
                                                "继续上拉进入下一章 · $nextChapterTitle"
                                            },
                                            color = pillTextColor,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isReady) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    } else if (isAtScrollBookEnd) {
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

                // Smooth elastic Pull-to-Prev floating indicator revealed as first page stretches downward
                // (Bottom Next-Chapter uses ONLY the single inline pill above — ZERO duplicate stacked pills!)
                if (isWebComic && onRequestStepChapter != null && hasPrevChapter) {
                    val pullVal = elasticPullAnim.value
                    if (pullVal < -6f) {
                        val frac = (abs(pullVal) / triggerPullPx).coerceIn(0f, 1f)
                        val ready = abs(pullVal) >= triggerPullPx
                        val indicatorTint by animateColorAsState(
                            targetValue = if (ready) {
                                if (isPaperDark) lerpColor(bookmarkAccentColor, Color.White, 0.32f) else bookmarkAccentColor
                            } else {
                                if (isPaperDark) Color(0xFFF1F4FA) else Color(0xFF1B1F2A)
                            },
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "prevChapTint",
                        )
                        val indicatorBg by animateColorAsState(
                            targetValue = if (ready) {
                                lerpColor(
                                    if (isPaperDark) Color(0xFF161C28) else Color(0xFFF3F6FC),
                                    bookmarkAccentColor,
                                    if (isPaperDark) 0.34f else 0.18f,
                                ).copy(alpha = 0.88f)
                            } else {
                                if (isPaperDark) Color(0xFF181C26).copy(alpha = 0.84f) else Color(0xFFF6F7FB).copy(alpha = 0.90f)
                            },
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "prevChapBg",
                        )
                        val indicatorBorder by animateColorAsState(
                            targetValue = if (ready) {
                                bookmarkAccentColor.copy(alpha = 0.78f)
                            } else {
                                if (isPaperDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.14f)
                            },
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "prevChapBorder",
                        )
                        val arrowRot by animateFloatAsState(
                            targetValue = if (ready) 180f else 0f,
                            animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                            label = "prevChapArrowRot",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = maxOf(effectiveTopPadding + 14.dp, 28.dp), start = 24.dp, end = 24.dp)
                                .graphicsLayer {
                                    alpha = frac
                                    val s = 0.92f + 0.08f * frac
                                    scaleX = s
                                    scaleY = s
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    // NEVER sample LocalVitroBackdrop inside a glassBackdrop-recorded Reader canvas
                                    // (prevents libhwui RenderNode::prepareTreeImpl infinite recursion SIGSEGV).
                                    .clip(CircleShape)
                                    .background(indicatorBg)
                                    .drawBehind {
                                        if (frac > 0.01f && !ready) {
                                            drawRect(
                                                color = bookmarkAccentColor.copy(alpha = if (isPaperDark) 0.24f else 0.14f),
                                                size = Size(size.width * frac, size.height),
                                            )
                                        }
                                    }
                                    .border(
                                        width = 0.95.dp,
                                        color = indicatorBorder,
                                        shape = CircleShape,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = indicatorTint,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .graphicsLayer { rotationZ = arrowRot },
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                AnimatedContent(
                                    targetState = ready,
                                    transitionSpec = {
                                        fadeIn(tween(180)) togetherWith fadeOut(tween(130))
                                    },
                                    label = "prevChapLabel",
                                ) { isReady ->
                                    Text(
                                        text = if (isReady) "松开返回上一章 · $prevChapterTitle" else "继续下拉 · $prevChapterTitle",
                                        color = indicatorTint,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
