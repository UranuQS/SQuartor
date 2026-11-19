package com.squartor.reader.ui.reader

import android.app.Activity
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.computeWeightedReadingProgress
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PagerWindowSlot(
    val chapterIndex: Int,
    val pageIndexInChapter: Int,
    val pageCountInChapter: Int,
    val page: ComposedPage?,
    val isPlaceholder: Boolean = false,
)

internal data class PagerWindowState(
    val centerChapterIndex: Int,
    val prevCount: Int,
    val currCount: Int,
    val nextCount: Int,
    val prevPlaceholder: Boolean,
    val currPlaceholder: Boolean,
    val nextPlaceholder: Boolean,
    val initialWindowIndex: Int,
    val slots: List<PagerWindowSlot>,
) {
    fun hasSameWindowTopology(other: PagerWindowState): Boolean {
        return centerChapterIndex == other.centerChapterIndex &&
            prevCount == other.prevCount &&
            currCount == other.currCount &&
            nextCount == other.nextCount &&
            prevPlaceholder == other.prevPlaceholder &&
            currPlaceholder == other.currPlaceholder &&
            nextPlaceholder == other.nextPlaceholder &&
            slots.size == other.slots.size
    }
}

internal sealed interface ScrollStreamItem {
    val key: String
    val chapterIndex: Int
    val pageIndexInChapter: Int
    val pageCountInChapter: Int

    data class ChapterDivider(
        override val chapterIndex: Int,
        val chapterTitle: String,
        override val pageCountInChapter: Int,
    ) : ScrollStreamItem {
        override val key: String = "scroll-div-$chapterIndex"
        override val pageIndexInChapter: Int = 0
    }

    data class PageBlock(
        override val chapterIndex: Int,
        override val pageIndexInChapter: Int,
        override val pageCountInChapter: Int,
        val page: ComposedPage,
        val naturalHeightPx: Int,
    ) : ScrollStreamItem {
        override val key: String = "scroll-ch-$chapterIndex-p-$pageIndexInChapter"
    }
}

internal enum class ReaderOverlayState {
    None,
    Chrome,
    Toc,
    Settings,
}

internal data class ReaderImageViewerState(
    val src: String,
    val sourceBounds: Rect?,
)

internal data class ReaderGlassColors(
    val dark: Boolean,
    val panelSurface: Color,
    val innerCard: Color,
    val pill: Color,
    val pillSelected: Color,
    val text: Color,
    val muted: Color,
    val subtle: Color,
    val line: Color,
    val scrim: Color,
) {
    companion object {
        fun from(appPalette: AppPalette, readerPaper: ReaderPalette): ReaderGlassColors {
            val isDark = readerPaper.background.luminance() < 0.5f
            return if (isDark) {
                ReaderGlassColors(
                    dark = true,
                    panelSurface = Color(0xFF1A1B22).copy(alpha = 0.72f),
                    innerCard = Color.White.copy(alpha = 0.075f),
                    pill = Color.White.copy(alpha = 0.11f),
                    pillSelected = Color.White.copy(alpha = 0.20f),
                    text = Color(0xFFF5F5F7),
                    muted = Color(0xFFAEAEB6),
                    subtle = Color(0xFF83838D),
                    line = Color.White.copy(alpha = 0.14f),
                    scrim = Color.Black.copy(alpha = 0.28f),
                )
            } else {
                ReaderGlassColors(
                    dark = false,
                    panelSurface = Color(0xFFF8F8FC).copy(alpha = 0.72f),
                    innerCard = Color.White.copy(alpha = 0.36f),
                    pill = Color.Black.copy(alpha = 0.055f),
                    pillSelected = Color.White.copy(alpha = 0.86f),
                    text = Color(0xFF1D1D1F),
                    muted = Color(0xFF5C5C64),
                    subtle = Color(0xFF8C8C94),
                    line = Color.Black.copy(alpha = 0.09f),
                    scrim = Color.Black.copy(alpha = 0.14f),
                )
            }
        }
    }
}

internal data class ReaderPaginationMetrics(
    val readerPaper: ReaderPalette,
    val effectiveTopPadding: Dp,
    val horizontalMarginPx: Int,
    val topMarginPx: Int,
    val bottomMarginPx: Int,
    val contentWidthPx: Int,
    val contentHeightPx: Int,
    val textArgb: Int,
    val signature: String,
)

internal fun resolveEffectiveReaderPalette(
    style: ReadingStyle,
    palette: AppPalette,
): ReaderPalette {
    return if (style.readerBackground == ReaderBackgroundId.theme) {
        resolveThemeReaderPalette(palette)
    } else {
        val base = style.readerPalette
        if (style.autoNightPaper && !palette.isLight &&
            (base.id == ReaderBackgroundId.paper || base.id == ReaderBackgroundId.green)
        ) {
            readerPalettes[ReaderBackgroundId.warm]!!
        } else {
            base
        }
    }
}

internal fun computeReaderPaginationMetrics(
    bookId: String,
    style: ReadingStyle,
    palette: AppPalette,
    screenWidthPx: Int,
    screenHeightPx: Int,
    density: Float,
    safeTopDp: Dp,
    safeBottomDp: Dp,
): ReaderPaginationMetrics {
    val readerPaper = resolveEffectiveReaderPalette(style, palette)
    val effectiveTopPadding = maxOf(style.verticalMargin.dp, safeTopDp + 54.dp)
    val horizontalMarginPx = (style.pageMargin * density).roundToInt()
    val topMarginPx = (effectiveTopPadding.value * density).roundToInt()
    val bottomMarginPx = (maxOf(style.verticalMargin.dp, maxOf(48.dp, safeBottomDp + 28.dp)).value * density).roundToInt()
    val contentWidthPx = (screenWidthPx - horizontalMarginPx * 2).coerceAtLeast(120)
    val contentHeightPx = (screenHeightPx - topMarginPx - bottomMarginPx).coerceAtLeast(180)
    val textArgb = readerPaper.text.toArgb()
    val signature = ReaderPreloadCache.buildPaginationSignature(
        bookId = bookId,
        style = style,
        topMarginPx = topMarginPx,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        textArgb = textArgb,
    )
    return ReaderPaginationMetrics(
        readerPaper = readerPaper,
        effectiveTopPadding = effectiveTopPadding,
        horizontalMarginPx = horizontalMarginPx,
        topMarginPx = topMarginPx,
        bottomMarginPx = bottomMarginPx,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        textArgb = textArgb,
        signature = signature,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(
    book: BookEntry,
    style: ReadingStyle,
    palette: AppPalette,
    loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    loadImageBytes: suspend (String) -> ByteArray?,
    onProgressChanged: (chapterIndex: Int, page: Int, pageCount: Int, progress: Double) -> Unit,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onToggleBookmark: (BookBookmark) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
    onBack: () -> Unit,
    immersiveReady: Boolean = true,
    manageSystemBars: Boolean = true,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()

    // Enter sticky immersive mode after hero settle so statusBar insets animation never stutters Book Open Hero,
    // and restore status bars as soon as exit begins rather than colliding with Shelf/Dock settle on dispose.
    val view = LocalView.current
    var didHideSystemBars by remember(view) { mutableStateOf(false) }
    LaunchedEffect(view, immersiveReady, manageSystemBars) {
        if (!manageSystemBars) return@LaunchedEffect
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (immersiveReady && !didHideSystemBars) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
            didHideSystemBars = true
        } else if (!immersiveReady && didHideSystemBars) {
            controller.show(WindowInsetsCompat.Type.statusBars())
            didHideSystemBars = false
        }
    }
    DisposableEffect(view, manageSystemBars) {
        onDispose {
            if (manageSystemBars && didHideSystemBars) {
                val window = (view.context as? Activity)?.window
                val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
                controller?.show(WindowInsetsCompat.Type.statusBars())
                didHideSystemBars = false
            }
        }
    }

    val readerPaper = remember(style.readerBackground, style.autoNightPaper, palette) {
        resolveEffectiveReaderPalette(style, palette)
    }

    val isPaperDark = remember(readerPaper) { readerPaper.background.luminance() < 0.5f }
    val glass = remember(palette, readerPaper) {
        ReaderGlassColors.from(palette, readerPaper)
    }
    val effectiveGlassPalette = remember(palette, style, isPaperDark) {
        if (palette.isLight == !isPaperDark) palette else style.resolvePalette(isLight = !isPaperDark)
    }
    val readerBackdrop = rememberGlassBackdrop()
    val kyantReaderBackdrop = rememberLayerBackdrop()

    val chapterCount = book.chapters.size.coerceAtLeast(1)
    var currentChapterIndex by rememberSaveable(book.id) {
        mutableIntStateOf(book.currentChapterIndex.coerceIn(0, chapterCount - 1))
    }
    var pendingTargetPage by rememberSaveable(book.id) {
        mutableIntStateOf(book.currentPage.coerceAtLeast(0))
    }
    var anchorChapterIndex by rememberSaveable(book.id) {
        mutableIntStateOf(book.currentChapterIndex.coerceIn(0, chapterCount - 1))
    }
    var anchorCharOffset by rememberSaveable(book.id) {
        mutableIntStateOf(-1)
    }
    var pendingReflowTarget by remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var previousJumpPosition by remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }

    var externalJumpEpoch by remember(book.id) { mutableIntStateOf(1) }
    var handledJumpEpoch by remember(book.id) { mutableIntStateOf(0) }
    var handledScrollJumpEpoch by remember(book.id) { mutableIntStateOf(0) }

    fun requestExternalJump(targetChapter: Int, targetPage: Int) {
        val clamped = targetChapter.coerceIn(0, chapterCount - 1)
        currentChapterIndex = clamped
        pendingTargetPage = targetPage.coerceAtLeast(0)
        anchorChapterIndex = clamped
        anchorCharOffset = -1
        pendingReflowTarget = null
        externalJumpEpoch += 1
    }

    var overlayState by remember { mutableStateOf(ReaderOverlayState.None) }
    var tocShowsBookmarks by remember { mutableStateOf(false) }
    var bookmarkPulseSeq by remember { mutableIntStateOf(0) }
    var activeImageViewer by remember { mutableStateOf<ReaderImageViewerState?>(null) }
    var isImageViewerClosing by remember { mutableStateOf(false) }
    val readerRootCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun openImageViewer(src: String, sourceBounds: Rect?) {
        if (overlayState != ReaderOverlayState.None) {
            overlayState = ReaderOverlayState.None
        }
        isImageViewerClosing = false
        activeImageViewer = ReaderImageViewerState(src = src, sourceBounds = sourceBounds)
    }

    val chapterBlocksMap = remember(book.id) {
        mutableStateMapOf<Int, List<ReaderBlockItem>>().apply {
            ReaderPreloadCache.getBlocks(book.id, currentChapterIndex)?.let { put(currentChapterIndex, it) }
        }
    }
    val chapterImageVersions = remember(book.id) { mutableStateMapOf<Int, Int>() }

    fun notifyImageDecoded(src: String) {
        chapterBlocksMap.forEach { (chIdx, blocks) ->
            val hasImg = blocks.any { b ->
                b.imageSrc == src || (b.kind.equals("image", ignoreCase = true) && b.text == src)
            }
            if (hasImg) {
                chapterImageVersions[chIdx] = (chapterImageVersions[chIdx] ?: 0) + 1
            }
        }
    }

    // Preload current chapter and adjacent chapters + prune distant chapters to bound memory
    LaunchedEffect(book.id, currentChapterIndex) {
        val distantBlockKeys = chapterBlocksMap.keys.filter { abs(it - currentChapterIndex) > 5 }
        distantBlockKeys.forEach { chapterBlocksMap.remove(it) }

        if (!chapterBlocksMap.containsKey(currentChapterIndex)) {
            val loaded = ReaderPreloadCache.getBlocks(book.id, currentChapterIndex)
                ?: withContext(Dispatchers.IO) {
                    loadChapterBlocks(book, currentChapterIndex)
                }.also {
                    ReaderPreloadCache.putBlocks(book.id, currentChapterIndex, it)
                }
            chapterBlocksMap[currentChapterIndex] = loaded
        }
        val adjIndices = listOf(currentChapterIndex + 1, currentChapterIndex - 1)
            .filter { it in 0 until chapterCount && !chapterBlocksMap.containsKey(it) }
        if (adjIndices.isNotEmpty()) {
            launch(Dispatchers.IO) {
                delay(900L)
                for (adj in adjIndices) {
                    val adjBlocks = ReaderPreloadCache.getBlocks(book.id, adj)
                        ?: loadChapterBlocks(book, adj).also {
                            ReaderPreloadCache.putBlocks(book.id, adj, it)
                        }
                    withContext(Dispatchers.Main) {
                        chapterBlocksMap[adj] = adjBlocks
                    }
                }
            }
        }
    }

    // Bottom status bar clock (HH:mm)
    var clockText by remember {
        mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            delay(15_000L)
        }
    }

    BackHandler(enabled = activeImageViewer != null || overlayState != ReaderOverlayState.None) {
        when {
            activeImageViewer != null -> isImageViewerClosing = true
            overlayState == ReaderOverlayState.Toc || overlayState == ReaderOverlayState.Settings -> {
                overlayState = ReaderOverlayState.Chrome
            }
            overlayState == ReaderOverlayState.Chrome -> {
                overlayState = ReaderOverlayState.None
            }
            else -> onBack()
        }
    }

    val currentChapterTitle = book.chapters.getOrNull(currentChapterIndex)?.title ?: book.title
    val currentBlocks = chapterBlocksMap[currentChapterIndex] ?: emptyList()

    // Pre-decode image blocks in the current chapter so aspect ratios and cover pages are ready immediately
    LaunchedEffect(currentBlocks) {
        val imageSrcs = currentBlocks.mapNotNull { b ->
            b.imageSrc?.takeIf { it.isNotBlank() } ?: if (b.kind.equals("image", ignoreCase = true)) b.text else null
        }
        if (imageSrcs.isNotEmpty()) {
            // Defer off-page pre-decoding past the Hero open and rapid Double-Back window (~700ms)
            // and cap eager chapter decodes so rapid book switching never triggers big-heap GC spikes.
            delay(700L)
            val newlyDecoded = ArrayList<String>()
            withContext(Dispatchers.IO) {
                for (src in imageSrcs.take(2)) {
                    ensureActive()
                    if (ReaderImageCache.getBitmap(src) == null) {
                        val decoded = decodeReaderImageBitmap(src, loadImageBytes)
                        if (decoded != null) newlyDecoded.add(src)
                    }
                }
            }
            newlyDecoded.forEach { src -> notifyImageDecoded(src) }
        }
    }

    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val safeTop = maxOf(statusBarTop, cutoutTop)
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val safeBottom = maxOf(navBarBottom, 12.dp)
    val effectiveTopPadding = maxOf(style.verticalMargin.dp, safeTop + 54.dp)
    val mainDockBottomDp = (navBarBottom.value * 0.65f + 16f).coerceIn(24f, 32f).dp
    // Align bottom edge identically with Main Dock on gesture nav while preserving clearance above 3-button bars
    val dockBottomDp = if (navBarBottom > 34.dp) navBarBottom + 10.dp else mainDockBottomDp

    val readerWindowSize = LocalWindowInfo.current.containerSize
    var readerBoxWidthPx by remember { mutableIntStateOf(readerWindowSize.width.coerceAtLeast(1)) }
    var readerBoxHeightPx by remember { mutableIntStateOf(readerWindowSize.height.coerceAtLeast(1)) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerPaper.background)
            .onSizeChanged { sz ->
                if (sz.width > 0 && readerBoxWidthPx != sz.width) {
                    readerBoxWidthPx = sz.width
                }
                if (sz.height > 0 && readerBoxHeightPx != sz.height) {
                    readerBoxHeightPx = sz.height
                }
            }
            .onGloballyPositioned { readerRootCoordsHolder[0] = it },
    ) {
        val rootDensity = LocalDensity.current
        val maxWidth = with(rootDensity) { readerBoxWidthPx.toDp() }
        val maxHeight = with(rootDensity) { readerBoxHeightPx.toDp() }
        val screenWidthPx = readerBoxWidthPx
        val screenHeightPx = readerBoxHeightPx
        val horizontalMarginPx = (style.pageMargin * density).roundToInt()
        val topMarginPx = with(LocalDensity.current) { effectiveTopPadding.toPx().roundToInt() }
        val bottomMarginPx = with(LocalDensity.current) {
            maxOf(style.verticalMargin.dp, maxOf(48.dp, safeBottom + 28.dp)).toPx().roundToInt()
        }

        val contentWidthPx = (screenWidthPx - horizontalMarginPx * 2).coerceAtLeast(120)
        val contentHeightPx = (screenHeightPx - topMarginPx - bottomMarginPx).coerceAtLeast(180)
        val textArgb = readerPaper.text.toArgb()
        val paragraphSpacingPx = (style.paragraphSpacing.coerceIn(0f, 30f) * density).roundToInt()
        val bodyPaint = remember(style, density, textArgb) {
            NativeStaticLayoutPager.createBodyPaint(context, style, density, textArgb)
        }
        val titlePaint = remember(style, density, textArgb) {
            NativeStaticLayoutPager.createTitlePaint(context, style, density, textArgb)
        }

        val paginationSignature = remember(
            book.id,
            style.fontSize,
            style.fontWeightValue,
            style.lineHeight,
            style.paragraphSpacing,
            style.letterSpacing,
            style.pageMargin,
            style.verticalMargin,
            topMarginPx,
            style.firstLineIndent,
            style.dimJapaneseText,
            style.fontPath,
            contentWidthPx,
            contentHeightPx,
            textArgb,
        ) {
            ReaderPreloadCache.buildPaginationSignature(
                bookId = book.id,
                style = style,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx,
                textArgb = textArgb,
            )
        }

        // Persist paginated pages across style/image reflows so visible pages never flash to spinner
        val initialChapterImgVer = chapterImageVersions[currentChapterIndex] ?: 0
        val initialTargetSignature = "$paginationSignature#$initialChapterImgVer"
        val chapterPagesMap = remember(book.id) {
            mutableStateMapOf<Int, List<ComposedPage>>().apply {
                ReaderPreloadCache.getPages(book.id, currentChapterIndex, initialTargetSignature)?.let {
                    put(currentChapterIndex, it)
                }
            }
        }
        val chapterPaginatedSigMap = remember(book.id) {
            mutableStateMapOf<Int, String>().apply {
                if (chapterPagesMap.containsKey(currentChapterIndex)) {
                    put(currentChapterIndex, initialTargetSignature)
                }
            }
        }
        val currentChapterImgVer = chapterImageVersions[currentChapterIndex] ?: 0
        val currentTargetSignature = "$paginationSignature#$currentChapterImgVer"
        val currentBlocksLoaded = chapterBlocksMap.containsKey(currentChapterIndex)

        val prevChapterImgVer = chapterImageVersions[currentChapterIndex - 1] ?: 0
        val nextChapterImgVer = chapterImageVersions[currentChapterIndex + 1] ?: 0

        LaunchedEffect(
            book.id,
            currentChapterIndex,
            currentBlocksLoaded,
            currentBlocks,
            currentTargetSignature,
            prevChapterImgVer,
            nextChapterImgVer,
        ) {
            val distantPageKeys = chapterPagesMap.keys.filter { abs(it - currentChapterIndex) > 4 }
            distantPageKeys.forEach { key ->
                chapterPagesMap.remove(key)
                chapterPaginatedSigMap.remove(key)
            }

            if (currentBlocksLoaded && chapterPaginatedSigMap[currentChapterIndex] != currentTargetSignature) {
                val hadPagesBefore = chapterPagesMap.containsKey(currentChapterIndex)
                val isReflow = hadPagesBefore && anchorChapterIndex == currentChapterIndex && anchorCharOffset >= 0
                val pages = ReaderPreloadCache.getPages(book.id, currentChapterIndex, currentTargetSignature)
                    ?: withContext(Dispatchers.Default) {
                        NativeStaticLayoutPager.paginateChapter(
                            context = context,
                            chapterIndex = currentChapterIndex,
                            chapterTitle = currentChapterTitle,
                            blocks = currentBlocks,
                            style = style,
                            contentWidthPx = contentWidthPx,
                            contentHeightPx = contentHeightPx,
                            density = density,
                            textColorArgb = textArgb,
                        )
                    }.also { computed ->
                        if (currentChapterImgVer == 0) {
                            ReaderPreloadCache.putPages(book.id, currentChapterIndex, currentTargetSignature, computed)
                        }
                    }
                if (isReflow) {
                    val anchoredPage = NativeStaticLayoutPager.findPageIndexForCharOffset(pages, anchorCharOffset)
                    pendingTargetPage = anchoredPage
                    pendingReflowTarget = currentChapterIndex to anchoredPage
                }
                chapterPagesMap[currentChapterIndex] = pages
                chapterPaginatedSigMap[currentChapterIndex] = currentTargetSignature
            }

            val uncachedAdj = listOf(currentChapterIndex + 1, currentChapterIndex - 1).filter { adj ->
                adj in 0 until chapterCount &&
                    chapterPaginatedSigMap[adj] != "$paginationSignature#${chapterImageVersions[adj] ?: 0}"
            }
            if (uncachedAdj.isNotEmpty()) {
                launch(Dispatchers.Default) {
                    // 错峰让出 Hero 打开动画与当前章首帧预算，再串行预排下一章与上一章
                    delay(260L)
                    for (adj in uncachedAdj) {
                        val adjImgVer = chapterImageVersions[adj] ?: 0
                        val adjTargetSig = "$paginationSignature#$adjImgVer"
                        val existingBlocks = withContext(Dispatchers.Main) { chapterBlocksMap[adj] }
                        val adjBlocks = existingBlocks ?: withContext(Dispatchers.IO) {
                            loadChapterBlocks(book, adj)
                        }.also { loaded ->
                            withContext(Dispatchers.Main) {
                                chapterBlocksMap[adj] = loaded
                            }
                        }
                        val adjTitle = book.chapters.getOrNull(adj)?.title ?: book.title
                        val adjPages = NativeStaticLayoutPager.paginateChapter(
                            context = context,
                            chapterIndex = adj,
                            chapterTitle = adjTitle,
                            blocks = adjBlocks,
                            style = style,
                            contentWidthPx = contentWidthPx,
                            contentHeightPx = contentHeightPx,
                            density = density,
                            textColorArgb = textArgb,
                        )
                        withContext(Dispatchers.Main) {
                            chapterPagesMap[adj] = adjPages
                            chapterPaginatedSigMap[adj] = adjTargetSig
                        }
                    }
                }
            }
        }

        val composedPages = chapterPagesMap[currentChapterIndex] ?: emptyList()
        val prevChapterPages = if (currentChapterIndex > 0) chapterPagesMap[currentChapterIndex - 1] else null
        val nextChapterPages = if (currentChapterIndex < chapterCount - 1) chapterPagesMap[currentChapterIndex + 1] else null

        fun buildPagerWindow(centerChapter: Int, targetPageInCenter: Int): PagerWindowState {
            val currPages = chapterPagesMap[centerChapter]
            val prevLoaded = if (centerChapter > 0) chapterPagesMap[centerChapter - 1] else null
            val nextLoaded = if (centerChapter < chapterCount - 1) chapterPagesMap[centerChapter + 1] else null

            val slots = ArrayList<PagerWindowSlot>()
            var prevCount = 0
            var prevPlaceholder = false
            if (centerChapter > 0) {
                if (!prevLoaded.isNullOrEmpty()) {
                    prevLoaded.forEachIndexed { idx, p ->
                        slots.add(PagerWindowSlot(centerChapter - 1, idx, prevLoaded.size, p, isPlaceholder = false))
                    }
                    prevCount = prevLoaded.size
                } else {
                    // Always reserve a placeholder slot when centerChapter > 0 so backward swipe never deadlocks
                    slots.add(PagerWindowSlot(centerChapter - 1, 99999, 1, null, isPlaceholder = true))
                    prevCount = 1
                    prevPlaceholder = true
                }
            }

            var currCount = 0
            var currPlaceholder = false
            val clampedInCenter: Int
            if (!currPages.isNullOrEmpty()) {
                currPages.forEachIndexed { idx, p ->
                    slots.add(PagerWindowSlot(centerChapter, idx, currPages.size, p, isPlaceholder = false))
                }
                currCount = currPages.size
                clampedInCenter = when {
                    targetPageInCenter >= 99999 -> currPages.size - 1
                    else -> targetPageInCenter.coerceIn(0, currPages.size - 1)
                }
            } else {
                slots.add(PagerWindowSlot(centerChapter, targetPageInCenter.coerceAtLeast(0), 1, null, isPlaceholder = true))
                currCount = 1
                currPlaceholder = true
                clampedInCenter = 0
            }

            var nextCount = 0
            var nextPlaceholder = false
            if (centerChapter < chapterCount - 1) {
                if (!nextLoaded.isNullOrEmpty()) {
                    nextLoaded.forEachIndexed { idx, p ->
                        slots.add(PagerWindowSlot(centerChapter + 1, idx, nextLoaded.size, p, isPlaceholder = false))
                    }
                    nextCount = nextLoaded.size
                } else {
                    slots.add(PagerWindowSlot(centerChapter + 1, 0, 1, null, isPlaceholder = true))
                    nextCount = 1
                    nextPlaceholder = true
                }
            }

            val initialWindowIdx = (prevCount + clampedInCenter).coerceIn(0, (slots.size - 1).coerceAtLeast(0))
            return PagerWindowState(
                centerChapterIndex = centerChapter,
                prevCount = prevCount,
                currCount = currCount,
                nextCount = nextCount,
                prevPlaceholder = prevPlaceholder,
                currPlaceholder = currPlaceholder,
                nextPlaceholder = nextPlaceholder,
                initialWindowIndex = initialWindowIdx,
                slots = slots,
            )
        }

        // Decouple PagerState from layout/window rebuilds so PagerState is NEVER destroyed mid-book
        var pagerWindowState by remember(book.id) {
            mutableStateOf(buildPagerWindow(currentChapterIndex, pendingTargetPage))
        }
        val windowStateRef = remember(book.id) { mutableStateOf(pagerWindowState) }
        windowStateRef.value = pagerWindowState

        val pagerState = remember(book.id) {
            PagerState(
                currentPage = windowStateRef.value.initialWindowIndex,
                currentPageOffsetFraction = 0f,
                pageCount = { windowStateRef.value.slots.size.coerceAtLeast(1) },
            )
        }
        val scrollListState = rememberLazyListState()

        // Single unified state machine for Paged mode window synchronization (eliminates race conditions & page-0 bounce)
        LaunchedEffect(
            currentChapterIndex,
            pendingTargetPage,
            externalJumpEpoch,
            pendingReflowTarget,
            composedPages,
            prevChapterPages,
            nextChapterPages,
            pagerState.currentPage,
            pagerState.isScrollInProgress,
            style.readingFlow,
        ) {
            if (!style.readingFlow.isPaged || pagerState.isScrollInProgress) return@LaunchedEffect

            // 1. Explicit external jump (TOC, Bookmark, Seekbar, initial open, mode switch)
            if (handledJumpEpoch != externalJumpEpoch) {
                val nextWindow = buildPagerWindow(currentChapterIndex, pendingTargetPage)
                pagerWindowState = nextWindow
                windowStateRef.value = nextWindow
                if (pagerState.currentPage != nextWindow.initialWindowIndex ||
                    abs(pagerState.currentPageOffsetFraction) > 0.001f
                ) {
                    pagerState.scrollToPage(nextWindow.initialWindowIndex, 0f)
                }
                if (!nextWindow.currPlaceholder) {
                    handledJumpEpoch = externalJumpEpoch
                    pendingReflowTarget = null
                    val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                    if (resolvedSlot != null) {
                        pendingTargetPage = resolvedSlot.pageIndexInChapter
                    }
                }
                return@LaunchedEffect
            }

            // 2. Style/image reflow completed for current chapter: snap straight to anchored page
            val reflowTarget = pendingReflowTarget
            if (reflowTarget != null && reflowTarget.first == currentChapterIndex && composedPages.isNotEmpty()) {
                val targetPage = reflowTarget.second.coerceIn(0, composedPages.size - 1)
                val nextWindow = buildPagerWindow(currentChapterIndex, targetPage)
                pagerWindowState = nextWindow
                windowStateRef.value = nextWindow
                if (pagerState.currentPage != nextWindow.initialWindowIndex ||
                    abs(pagerState.currentPageOffsetFraction) > 0.001f
                ) {
                    pagerState.scrollToPage(nextWindow.initialWindowIndex, 0f)
                }
                val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                if (resolvedSlot != null && !resolvedSlot.isPlaceholder) {
                    pendingTargetPage = resolvedSlot.pageIndexInChapter
                }
                pendingReflowTarget = null
                return@LaunchedEffect
            }

            val currentSlot = pagerWindowState.slots.getOrNull(pagerState.currentPage)

            // 3. User swiped across chapter boundary and settled
            if (currentSlot != null && currentSlot.chapterIndex != pagerWindowState.centerChapterIndex) {
                val newCenter = currentSlot.chapterIndex.coerceIn(0, chapterCount - 1)
                val targetPage = currentSlot.pageIndexInChapter
                currentChapterIndex = newCenter
                pendingTargetPage = targetPage
                val nextWindow = buildPagerWindow(newCenter, targetPage)
                pagerWindowState = nextWindow
                windowStateRef.value = nextWindow
                pagerState.scrollToPage(nextWindow.initialWindowIndex, 0f)
                if (nextWindow.currPlaceholder) {
                    externalJumpEpoch += 1
                } else {
                    val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                    if (resolvedSlot != null) {
                        pendingTargetPage = resolvedSlot.pageIndexInChapter
                    }
                }
                return@LaunchedEffect
            }

            // 4. Same center chapter: update window if curr/prev/next finished paginating or style resized pages
            val targetInCurr = when {
                currentSlot == null || currentSlot.isPlaceholder -> pendingTargetPage
                composedPages.isNotEmpty() && currentSlot.pageCountInChapter != composedPages.size -> {
                    if (anchorChapterIndex == currentChapterIndex && anchorCharOffset >= 0) {
                        NativeStaticLayoutPager.findPageIndexForCharOffset(composedPages, anchorCharOffset)
                    } else {
                        val ratio = if (currentSlot.pageCountInChapter <= 1) {
                            0f
                        } else {
                            currentSlot.pageIndexInChapter.toFloat() / (currentSlot.pageCountInChapter - 1).toFloat()
                        }
                        (ratio * (composedPages.size - 1).coerceAtLeast(0)).roundToInt()
                    }
                }
                else -> currentSlot.pageIndexInChapter
            }

            val candidateWindow = buildPagerWindow(currentChapterIndex, targetInCurr)
            if (!candidateWindow.hasSameWindowTopology(pagerWindowState) ||
                candidateWindow.slots !== pagerWindowState.slots &&
                candidateWindow.slots.getOrNull(candidateWindow.initialWindowIndex)?.page !==
                pagerWindowState.slots.getOrNull(pagerState.currentPage)?.page
            ) {
                pagerWindowState = candidateWindow
                windowStateRef.value = candidateWindow
                if (pagerState.currentPage != candidateWindow.initialWindowIndex ||
                    abs(pagerState.currentPageOffsetFraction) > 0.001f
                ) {
                    pagerState.scrollToPage(candidateWindow.initialWindowIndex, 0f)
                }
                val resolvedSlot = candidateWindow.slots.getOrNull(candidateWindow.initialWindowIndex)
                if (resolvedSlot != null && !resolvedSlot.isPlaceholder) {
                    pendingTargetPage = resolvedSlot.pageIndexInChapter
                }
            } else if (currentSlot != null && !currentSlot.isPlaceholder) {
                pendingTargetPage = currentSlot.pageIndexInChapter
            }
        }

        // Continuous 3-chapter stream for ReadingFlowMode.scroll ([center-1, center, center+1])
        val scrollStreamItems = remember(
            currentChapterIndex,
            composedPages,
            prevChapterPages,
            nextChapterPages,
            contentHeightPx,
            paragraphSpacingPx,
            book.chapters,
        ) {
            val out = ArrayList<ScrollStreamItem>()
            fun appendChapterToStream(chIdx: Int, pages: List<ComposedPage>) {
                if (pages.isEmpty()) return
                if (chIdx > 0) {
                    val chTitle = book.chapters.getOrNull(chIdx)?.title ?: "第 ${chIdx + 1} 章"
                    out.add(
                        ScrollStreamItem.ChapterDivider(
                            chapterIndex = chIdx,
                            chapterTitle = chTitle,
                            pageCountInChapter = pages.size,
                        )
                    )
                }
                pages.forEachIndexed { pIdx, p ->
                    val maxBottom = p.elements.maxOfOrNull { it.yOffset + it.height } ?: contentHeightPx.toFloat()
                    val naturalPx = (maxBottom.roundToInt() + paragraphSpacingPx)
                        .coerceIn((64f * density).roundToInt(), contentHeightPx)
                    out.add(
                        ScrollStreamItem.PageBlock(
                            chapterIndex = chIdx,
                            pageIndexInChapter = pIdx,
                            pageCountInChapter = pages.size,
                            page = p,
                            naturalHeightPx = naturalPx,
                        )
                    )
                }
            }
            if (currentChapterIndex > 0 && !prevChapterPages.isNullOrEmpty() && composedPages.isNotEmpty()) {
                appendChapterToStream(currentChapterIndex - 1, prevChapterPages)
            }
            if (composedPages.isNotEmpty()) {
                appendChapterToStream(currentChapterIndex, composedPages)
            }
            if (currentChapterIndex < chapterCount - 1 && !nextChapterPages.isNullOrEmpty() && composedPages.isNotEmpty()) {
                appendChapterToStream(currentChapterIndex + 1, nextChapterPages)
            }
            out
        }

        var scrollAnchorKey by remember(book.id) { mutableStateOf<String?>(null) }
        var scrollAnchorOffset by remember(book.id) { mutableIntStateOf(0) }
        var appliedScrollStream by remember(book.id) { mutableStateOf<List<ScrollStreamItem>>(emptyList()) }

        // Maintain seamless scroll position across 3-chapter stream updates & handle explicit jumps / reflow in Scroll mode
        LaunchedEffect(
            style.readingFlow,
            scrollStreamItems,
            externalJumpEpoch,
            pendingReflowTarget,
            scrollListState.isScrollInProgress,
        ) {
            if (style.readingFlow.isPaged || scrollStreamItems.isEmpty()) return@LaunchedEffect

            if (handledScrollJumpEpoch != externalJumpEpoch) {
                val currCount = composedPages.size
                if (currCount > 0) {
                    val resolvedPage = if (pendingTargetPage >= 99999) {
                        currCount - 1
                    } else {
                        pendingTargetPage.coerceIn(0, currCount - 1)
                    }
                    val targetKey = "scroll-ch-$currentChapterIndex-p-$resolvedPage"
                    val targetIdx = scrollStreamItems.indexOfFirst { it.key == targetKey }
                    if (targetIdx >= 0) {
                        scrollListState.scrollToItem(targetIdx, 0)
                        scrollAnchorKey = targetKey
                        scrollAnchorOffset = 0
                        pendingTargetPage = resolvedPage
                        handledScrollJumpEpoch = externalJumpEpoch
                        pendingReflowTarget = null
                        appliedScrollStream = scrollStreamItems
                    }
                }
                return@LaunchedEffect
            }

            val reflowTarget = pendingReflowTarget
            if (reflowTarget != null && reflowTarget.first == currentChapterIndex && composedPages.isNotEmpty()) {
                val resolvedPage = reflowTarget.second.coerceIn(0, composedPages.size - 1)
                val targetKey = "scroll-ch-$currentChapterIndex-p-$resolvedPage"
                val targetIdx = scrollStreamItems.indexOfFirst { it.key == targetKey }
                if (targetIdx >= 0) {
                    scrollListState.scrollToItem(targetIdx, 0)
                    scrollAnchorKey = targetKey
                    scrollAnchorOffset = 0
                    pendingTargetPage = resolvedPage
                    pendingReflowTarget = null
                    appliedScrollStream = scrollStreamItems
                    return@LaunchedEffect
                }
            }

            // Compensate scroll index if prevChapter prepended items while idle (before scroll observer runs)
            if (appliedScrollStream !== scrollStreamItems && !scrollListState.isScrollInProgress) {
                val savedKey = scrollAnchorKey
                if (savedKey != null) {
                    val visibleKey = scrollStreamItems.getOrNull(scrollListState.firstVisibleItemIndex)?.key
                    if (visibleKey != savedKey) {
                        val newIdx = scrollStreamItems.indexOfFirst { it.key == savedKey }
                        if (newIdx >= 0) {
                            scrollListState.scrollToItem(newIdx, scrollAnchorOffset)
                        }
                    }
                }
                appliedScrollStream = scrollStreamItems
            }

            // Re-center 3-chapter scroll stream when user scrolls into prev/next chapter and settles
            if (!scrollListState.isScrollInProgress && appliedScrollStream === scrollStreamItems) {
                val visibleItem = scrollStreamItems.getOrNull(scrollListState.firstVisibleItemIndex)
                if (visibleItem != null) {
                    scrollAnchorKey = visibleItem.key
                    scrollAnchorOffset = scrollListState.firstVisibleItemScrollOffset
                    pendingTargetPage = visibleItem.pageIndexInChapter
                    if (visibleItem.chapterIndex != currentChapterIndex) {
                        currentChapterIndex = visibleItem.chapterIndex
                    }
                }
            }
        }

        // Keep anchor updated live during settled user scroll so prepends never hijack savedKey
        val visibleScrollItem by remember(scrollStreamItems) {
            derivedStateOf {
                scrollStreamItems.getOrNull(scrollListState.firstVisibleItemIndex)
            }
        }
        LaunchedEffect(scrollListState.firstVisibleItemIndex, scrollListState.firstVisibleItemScrollOffset) {
            if (!style.readingFlow.isPaged &&
                appliedScrollStream === scrollStreamItems &&
                handledScrollJumpEpoch == externalJumpEpoch &&
                pendingReflowTarget == null
            ) {
                val item = scrollStreamItems.getOrNull(scrollListState.firstVisibleItemIndex)
                if (item != null) {
                    scrollAnchorKey = item.key
                    scrollAnchorOffset = scrollListState.firstVisibleItemScrollOffset
                }
            }
        }

        // Sync target position cleanly when switching ReadingFlowMode (cover / slide / curl / scroll)
        var previousFlowIsPaged by remember { mutableStateOf(style.readingFlow.isPaged) }
        LaunchedEffect(style.readingFlow) {
            if (style.readingFlow.isPaged && abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                pagerState.scrollToPage(pagerState.currentPage, 0f)
            }
            if (previousFlowIsPaged != style.readingFlow.isPaged) {
                previousFlowIsPaged = style.readingFlow.isPaged
                val slot = pagerWindowState.slots.getOrNull(pagerState.currentPage)
                val activeCh = if (!style.readingFlow.isPaged) {
                    slot?.chapterIndex ?: currentChapterIndex
                } else {
                    visibleScrollItem?.chapterIndex ?: currentChapterIndex
                }.coerceIn(0, chapterCount - 1)
                val chPages = chapterPagesMap[activeCh]
                val activePage = if (!chPages.isNullOrEmpty() && anchorChapterIndex == activeCh && anchorCharOffset >= 0) {
                    NativeStaticLayoutPager.findPageIndexForCharOffset(chPages, anchorCharOffset)
                } else if (!style.readingFlow.isPaged) {
                    slot?.takeIf { !it.isPlaceholder }?.pageIndexInChapter ?: pendingTargetPage
                } else {
                    visibleScrollItem?.pageIndexInChapter ?: pendingTargetPage
                }
                currentChapterIndex = activeCh
                pendingTargetPage = activePage.coerceAtLeast(0)
                externalJumpEpoch += 1
            }
        }

        val activePagerSlot = pagerWindowState.slots.getOrNull(pagerState.currentPage)
        val displayChapterIndex = if (style.readingFlow.isPaged) {
            activePagerSlot?.chapterIndex ?: currentChapterIndex
        } else {
            visibleScrollItem?.chapterIndex ?: currentChapterIndex
        }
        val pageCount = if (style.readingFlow.isPaged) {
            if (activePagerSlot != null && !activePagerSlot.isPlaceholder) {
                activePagerSlot.pageCountInChapter.coerceAtLeast(1)
            } else {
                composedPages.size.coerceAtLeast(1)
            }
        } else {
            (visibleScrollItem?.pageCountInChapter ?: composedPages.size).coerceAtLeast(1)
        }
        val currentPageIndex = if (style.readingFlow.isPaged) {
            val rawPage = if (activePagerSlot != null && !activePagerSlot.isPlaceholder) {
                activePagerSlot.pageIndexInChapter
            } else {
                pendingTargetPage
            }
            rawPage.coerceIn(0, pageCount - 1)
        } else {
            (visibleScrollItem?.pageIndexInChapter ?: pendingTargetPage).coerceIn(0, pageCount - 1)
        }

        val displayChapterTitle = book.chapters.getOrNull(displayChapterIndex)?.title ?: book.title

        val isScrollAtBookEnd by remember(style.readingFlow.isPaged, chapterCount, scrollStreamItems) {
            derivedStateOf {
                !style.readingFlow.isPaged &&
                    chapterCount > 0 &&
                    scrollStreamItems.isNotEmpty() &&
                    scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1 &&
                    !scrollListState.canScrollForward
            }
        }

        val overallProgress = remember(
            displayChapterIndex,
            currentPageIndex,
            pageCount,
            chapterCount,
            isScrollAtBookEnd,
            book.chapters,
        ) {
            computeOverallReaderProgress(
                displayChapterIndex = displayChapterIndex,
                currentPageIndex = currentPageIndex,
                pageCount = pageCount,
                chapterCount = chapterCount,
                isScrollAtBookEnd = isScrollAtBookEnd,
                chapters = book.chapters,
            )
        }

        // Capture true reading character offset whenever settled and layout matches current style
        LaunchedEffect(
            displayChapterIndex,
            currentPageIndex,
            composedPages,
            pagerState.isScrollInProgress,
            scrollListState.isScrollInProgress,
            handledJumpEpoch,
            handledScrollJumpEpoch,
            externalJumpEpoch,
            pendingReflowTarget,
            currentTargetSignature,
            style.readingFlow.isPaged,
        ) {
            val settled = if (style.readingFlow.isPaged) {
                !pagerState.isScrollInProgress && handledJumpEpoch == externalJumpEpoch
            } else {
                !scrollListState.isScrollInProgress && handledScrollJumpEpoch == externalJumpEpoch
            }
            val upToDate = chapterPaginatedSigMap[displayChapterIndex]?.startsWith(paginationSignature) == true
            if (settled && upToDate && pendingReflowTarget == null) {
                val pageObj = if (style.readingFlow.isPaged) {
                    activePagerSlot?.takeIf { !it.isPlaceholder }?.page
                } else {
                    (visibleScrollItem as? ScrollStreamItem.PageBlock)?.page
                } ?: chapterPagesMap[displayChapterIndex]?.getOrNull(currentPageIndex)
                if (pageObj != null) {
                    anchorChapterIndex = displayChapterIndex
                    anchorCharOffset = pageObj.startCharOffset
                }
            }
        }

        // Report reading progress in real time
        LaunchedEffect(displayChapterIndex, currentPageIndex, pageCount, composedPages.size, overallProgress) {
            if (composedPages.isNotEmpty()) {
                onProgressChanged(displayChapterIndex, currentPageIndex, pageCount, overallProgress)
            }
        }

        var programmaticTurnCount by remember(book.id) { mutableIntStateOf(0) }
        var activeTurnTargetSlot by remember(book.id) { mutableIntStateOf(-1) }

        fun goToPreviousPageOrChapter() {
            if (style.readingFlow.isPaged) {
                val baseSlot = if (programmaticTurnCount > 0 && activeTurnTargetSlot >= 0) {
                    activeTurnTargetSlot
                } else {
                    pagerState.currentPage
                }
                val prevSlot = baseSlot - 1
                if (prevSlot >= 0) {
                    activeTurnTargetSlot = prevSlot
                    scope.launch {
                        programmaticTurnCount += 1
                        try {
                            pagerState.animateScrollToPage(
                                page = prevSlot,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 460f,
                                ),
                            )
                        } finally {
                            programmaticTurnCount = (programmaticTurnCount - 1).coerceAtLeast(0)
                            if (programmaticTurnCount == 0) activeTurnTargetSlot = -1
                        }
                    }
                } else if (currentChapterIndex > 0) {
                    requestExternalJump(currentChapterIndex - 1, 99999)
                }
            } else {
                scope.launch {
                    val stepPx = contentHeightPx * 0.84f
                    if (scrollListState.canScrollBackward) {
                        programmaticTurnCount += 1
                        try {
                            scrollListState.animateScrollBy(
                                value = -stepPx,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 420f,
                                ),
                            )
                        } finally {
                            programmaticTurnCount = (programmaticTurnCount - 1).coerceAtLeast(0)
                        }
                    } else if (currentChapterIndex > 0) {
                        requestExternalJump(currentChapterIndex - 1, 99999)
                    }
                }
            }
        }

        fun goToNextPageOrChapter() {
            if (style.readingFlow.isPaged) {
                val totalWindowSlots = pagerWindowState.slots.size
                val baseSlot = if (programmaticTurnCount > 0 && activeTurnTargetSlot >= 0) {
                    activeTurnTargetSlot
                } else {
                    pagerState.currentPage
                }
                val nextSlot = baseSlot + 1
                if (nextSlot < totalWindowSlots) {
                    activeTurnTargetSlot = nextSlot
                    scope.launch {
                        programmaticTurnCount += 1
                        try {
                            pagerState.animateScrollToPage(
                                page = nextSlot,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 460f,
                                ),
                            )
                        } finally {
                            programmaticTurnCount = (programmaticTurnCount - 1).coerceAtLeast(0)
                            if (programmaticTurnCount == 0) activeTurnTargetSlot = -1
                        }
                    }
                } else if (currentChapterIndex < chapterCount - 1) {
                    requestExternalJump(currentChapterIndex + 1, 0)
                }
            } else {
                scope.launch {
                    val stepPx = contentHeightPx * 0.84f
                    if (scrollListState.canScrollForward) {
                        programmaticTurnCount += 1
                        try {
                            scrollListState.animateScrollBy(
                                value = stepPx,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 420f,
                                ),
                            )
                        } finally {
                            programmaticTurnCount = (programmaticTurnCount - 1).coerceAtLeast(0)
                        }
                    } else if (currentChapterIndex < chapterCount - 1) {
                        requestExternalJump(currentChapterIndex + 1, 0)
                    }
                }
            }
        }

        fun toggleCurrentPageBookmark() {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            bookmarkPulseSeq += 1
            val currentPageObj = if (style.readingFlow.isPaged) {
                activePagerSlot?.page ?: composedPages.getOrNull(currentPageIndex)
            } else {
                (visibleScrollItem as? ScrollStreamItem.PageBlock)?.page ?: composedPages.getOrNull(currentPageIndex)
            }
            val existingBookmark = book.bookmarks.firstOrNull {
                it.chapterIndex == displayChapterIndex && it.page == currentPageIndex
            }
            if (existingBookmark != null) {
                onRemoveBookmark(existingBookmark.id)
            } else {
                val bm = BookBookmark(
                    id = "${book.id}_${displayChapterIndex}_$currentPageIndex",
                    chapterIndex = displayChapterIndex,
                    page = currentPageIndex,
                    pageCount = pageCount,
                    progress = overallProgress,
                    createdAtMillis = System.currentTimeMillis(),
                    snippet = currentPageObj?.plainSnippet ?: displayChapterTitle,
                )
                onToggleBookmark(bm)
            }
        }

        val isSideOverlayOpen = overlayState == ReaderOverlayState.Toc || overlayState == ReaderOverlayState.Settings

        // Track whether scroll list or pager was mid-fling at touch down so stopping a scroll doesn't pop Chrome
        var wasScrollingOnDown by remember { mutableStateOf(false) }

        // Keep a single persistent readerBackdrop bound to the live reader canvas (unless Power Save disables blur)
        // so rapidly toggling 正文 <-> 设置 <-> 目录 <-> 正文 never detaches BackdropNode.coordinates.

        val latestReverseTapPageTurn by rememberUpdatedState(style.reverseTapPageTurn)

        fun dispatchReaderTapLocalX(localX: Float) {
            if (activeImageViewer != null) return
            if (overlayState != ReaderOverlayState.None) {
                overlayState = ReaderOverlayState.None
                return
            }
            if (wasScrollingOnDown) {
                wasScrollingOnDown = false
                return
            }
            val w = screenWidthPx.toFloat().coerceAtLeast(1f)
            val ratio = (localX / w).coerceIn(0f, 1f)
            when {
                ratio < 0.30f -> {
                    if (latestReverseTapPageTurn) goToNextPageOrChapter()
                    else goToPreviousPageOrChapter()
                }
                ratio > 0.70f -> {
                    if (latestReverseTapPageTurn) goToPreviousPageOrChapter()
                    else goToNextPageOrChapter()
                }
                else -> {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    overlayState = ReaderOverlayState.Chrome
                }
            }
        }

        fun dispatchReaderTapRootX(rootX: Float) {
            val rootLeft = readerRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot()?.x ?: 0f
            dispatchReaderTapLocalX(rootX - rootLeft)
        }

        // Update via SideEffect + holder arrays so Kotlin FunctionReference.equals() never pins stale closures
        val tapLocalXHolder = remember { arrayOf<(Float) -> Unit>({}) }
        val tapRootXHolder = remember { arrayOf<(Float) -> Unit>({}) }
        val stableTapRootX = remember<(Float) -> Unit> { { rootX -> tapRootXHolder[0](rootX) } }
        SideEffect {
            tapLocalXHolder[0] = ::dispatchReaderTapLocalX
            tapRootXHolder[0] = ::dispatchReaderTapRootX
        }

        val powerSaveActive = LocalPowerSaveMode.current
        var readerBackdropArmed by remember(book.id) {
            mutableStateOf(overlayState != ReaderOverlayState.None)
        }
        if (overlayState != ReaderOverlayState.None && !readerBackdropArmed) {
            readerBackdropArmed = true
        }
        val activeReaderBackdrop = if (!powerSaveActive && readerBackdropArmed) readerBackdrop else null
        val activeKyantReaderBackdrop = if (!powerSaveActive && readerBackdropArmed) kyantReaderBackdrop else null

        CompositionLocalProvider(
            LocalGlassDarkTheme provides isPaperDark,
            LocalVitroBackdrop provides activeReaderBackdrop,
            LocalKyantBackdrop provides activeKyantReaderBackdrop,
            LocalReadingStyle provides style,
        ) {
        // 1. Reader Canvas + Footer Layer (attaches persistent readerBackdrop once Chrome/overlay opens so initial reader launch & quick double-back avoid fullscreen blur overhead)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (activeReaderBackdrop != null) {
                        Modifier
                            .glassBackdrop(activeReaderBackdrop)
                            .then(
                                if (activeKyantReaderBackdrop != null) {
                                    Modifier.layerBackdrop(activeKyantReaderBackdrop)
                                } else {
                                    Modifier
                                },
                            )
                            .background(readerPaper.background)
                    } else {
                        Modifier.background(readerPaper.background)
                    },
                )
                .pointerInput(style.readingFlow) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        wasScrollingOnDown = if (style.readingFlow.isPaged) {
                            pagerState.isScrollInProgress && programmaticTurnCount == 0
                        } else {
                            scrollListState.isScrollInProgress && programmaticTurnCount == 0
                        }
                    }
                }
                .pointerInput(style.readingFlow, style.reverseTapPageTurn) {
                    detectTapGestures(
                        onTap = { offset -> tapLocalXHolder[0](offset.x) },
                    )
                },
        ) {
            ReaderPageViewport(
                book = book,
                style = style,
                readerPaper = readerPaper,
                currentChapterIndex = currentChapterIndex,
                chapterCount = chapterCount,
                composedPages = composedPages,
                immersiveReady = immersiveReady,
                overlayState = overlayState,
                pagerState = pagerState,
                pagerWindowState = pagerWindowState,
                scrollListState = scrollListState,
                scrollStreamItems = scrollStreamItems,
                density = density,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                effectiveTopPadding = effectiveTopPadding,
                safeBottom = safeBottom,
                loadImageBytes = loadImageBytes,
                onImageDecoded = ::notifyImageDecoded,
                hiddenImageSrc = activeImageViewer?.src,
                onImageTapRootX = stableTapRootX,
                onImageLongPress = ::openImageViewer,
            )

            // 2. Minimalist Apple Books-inspired bottom typographic margin footer
            var holdFooterForSheetClose by remember { mutableStateOf(false) }
            LaunchedEffect(isSideOverlayOpen) {
                if (isSideOverlayOpen) {
                    holdFooterForSheetClose = true
                } else if (holdFooterForSheetClose) {
                    delay(190L)
                    holdFooterForSheetClose = false
                }
            }
            val footerAlphaState = animateFloatAsState(
                targetValue = if (overlayState == ReaderOverlayState.None && !holdFooterForSheetClose) 1f else 0f,
                animationSpec = tween(durationMillis = 180),
                label = "footerAlpha",
            )
            val footerVisible by remember {
                derivedStateOf { footerAlphaState.value > 0.01f }
            }
            val scrollFooterBackdrop = !style.readingFlow.isPaged
            val scrollFooterBgBrush = remember(scrollFooterBackdrop, readerPaper.background) {
                if (scrollFooterBackdrop) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            readerPaper.background.copy(alpha = 0.88f),
                            readerPaper.background,
                        ),
                    )
                } else {
                    null
                }
            }
            if (footerVisible) {
                val isBookmarked = book.bookmarks.any {
                    it.chapterIndex == displayChapterIndex && it.page == currentPageIndex
                }
                ReaderPaperFooter(
                    clockText = clockText,
                    isPaperDark = isPaperDark,
                    currentPage = currentPageIndex + 1,
                    pageCount = pageCount.coerceAtLeast(1),
                    currentChapter = displayChapterIndex + 1,
                    chapterCount = chapterCount.coerceAtLeast(1),
                    isBookmarked = isBookmarked,
                    readerPaper = readerPaper,
                    accentColor = effectiveGlassPalette.accentText,
                    horizontalPadding = maxOf(style.pageMargin.dp, 20.dp),
                    bottomPadding = maxOf(navBarBottom, 10.dp),
                    topFadePadding = if (scrollFooterBackdrop) 12.dp else 0.dp,
                    scrollFadeBrush = scrollFooterBgBrush,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = footerAlphaState.value },
                )
            }
        }

        ReaderOverlayChromeHost(
            book = book,
            style = style,
            palette = palette,
            effectiveGlassPalette = effectiveGlassPalette,
            glass = glass,
            isPaperDark = isPaperDark,
            readerBackdrop = readerBackdrop,
            readerRootCoordsHolder = readerRootCoordsHolder,
            safeTop = safeTop,
            dockBottomDp = dockBottomDp,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            chapterCount = chapterCount,
            chapterPagesMap = chapterPagesMap,
            displayChapterIndex = displayChapterIndex,
            displayChapterTitle = displayChapterTitle,
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            overallProgress = overallProgress,
            overlayState = overlayState,
            onOverlayStateChange = { overlayState = it },
            isSideOverlayOpen = isSideOverlayOpen,
            bookmarkPulseSeq = bookmarkPulseSeq,
            tocShowsBookmarks = tocShowsBookmarks,
            onTocShowsBookmarksChange = { tocShowsBookmarks = it },
            previousJumpPosition = previousJumpPosition,
            onPreviousJumpPositionChange = { previousJumpPosition = it },
            view = view,
            onBack = onBack,
            onToggleCurrentPageBookmark = ::toggleCurrentPageBookmark,
            onRequestExternalJump = ::requestExternalJump,
            onRemoveBookmark = onRemoveBookmark,
            onUpdateStyle = onUpdateStyle,
        )

        // 8. Smooth shared-bounds fullscreen zoomable image viewer
        activeImageViewer?.let { viewerState ->
            FullscreenReaderImageViewer(
                viewerState = viewerState,
                isClosing = isImageViewerClosing,
                containerRootCoordsHolder = readerRootCoordsHolder,
                safeTop = safeTop,
                safeBottom = safeBottom,
                style = style,
                palette = effectiveGlassPalette,
                loadImageBytes = loadImageBytes,
                onSaveToGallery = onSaveImageToGallery,
                onRequestClose = { isImageViewerClosing = true },
                onDismissed = {
                    activeImageViewer = null
                    isImageViewerClosing = false
                },
            )
        }
        }
    }
}

internal fun computeOverallReaderProgress(
    displayChapterIndex: Int,
    currentPageIndex: Int,
    pageCount: Int,
    chapterCount: Int,
    isScrollAtBookEnd: Boolean = false,
    chapters: List<ReaderChapter> = emptyList(),
): Double {
    return computeWeightedReadingProgress(
        chapters = chapters,
        chapterCountFallback = chapterCount,
        chapterIndex = displayChapterIndex,
        page = currentPageIndex,
        pageCount = pageCount,
        isScrollAtBookEnd = isScrollAtBookEnd,
    )
}
