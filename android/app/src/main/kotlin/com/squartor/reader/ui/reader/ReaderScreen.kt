package com.squartor.reader.ui.reader

import com.squartor.reader.IdleGpuPromoteGate
import com.squartor.reader.toPreUploadedHardwareOrSelf
import android.app.Activity
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.squartor.reader.data.BookSearchAndGalleryEngine
import com.squartor.reader.data.EpubFixedLayoutMetadata
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.ReaderTtsController
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.BookSearchHit
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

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
    onFirstContentReady: () -> Unit = {},
    immersiveReady: Boolean = true,
    isClosing: Boolean = false,
    suspendLoading: Boolean = false,
    manageSystemBars: Boolean = true,
    heroHiddenCoverSrc: String? = null,
    onHeroCoverTargetChanged: (imageSrc: String?, targetRect: Rect?) -> Unit = { _, _ -> },
    importedFonts: List<ImportedFont> = emptyList(),
    onImportFontClick: (() -> Unit)? = null,
    onEnableBookOverride: ((ReadingStyle?) -> Unit)? = null,
    onUpdateBookOverride: (((BookReadingOverride) -> BookReadingOverride) -> Unit)? = null,
    onResetBookOverride: (() -> Unit)? = null,
    onPromoteBookOverrideToGlobal: (() -> Unit)? = null,
    totalReadSeconds: Long = 0L,
    onUpdateBookRatingAndFavorite: (Float?, Boolean?) -> Unit = { _, _ -> },
    onCacheBookExtendedMeta: (BookExtendedMeta) -> Unit = {},
    onRenameBookmark: (String, String?) -> Unit = { _, _ -> },
    onAddBookmark: ((chapterIndex: Int, page: Int, pageCount: Int, progress: Double, snippet: String, charOffset: Int, fingerprint: String) -> Unit)? = null,
    onEditBookInfo: (() -> Unit)? = null,
    onUpdateBookMeta: ((bookId: String, title: String, author: String, coverFile: java.io.File?) -> Unit)? = null,
    onOpenSeries: (() -> Unit)? = null,
    loadBookAnnotations: () -> List<ReaderAnnotation> = { emptyList() },
    onUpsertAnnotation: (ReaderAnnotation) -> Unit = {},
    onDeleteAnnotation: (String) -> Unit = {},
    loadCharacterNotes: () -> List<CharacterNote> = { emptyList() },
    onUpsertCharacterNote: (CharacterNote) -> Unit = {},
    onDeleteCharacterNote: (String) -> Unit = {},
    loadColorSemantics: () -> Map<Int, String> = { emptyMap() },
    onUpdateColorSemantic: (Int, String) -> Unit = { _, _ -> },
    onExportAnnotationsMarkdown: (() -> String)? = null,
    onRestartReading: (() -> Unit)? = null,
    initialAnchorCharOffset: Int = -1,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val readerFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current

    // Silently refresh online novel / comic TOC in the background upon entering Reader so
    // opening directly from Shelf/Home always picks up newly released chapters (e.g. ch 54 -> 59).
    LaunchedEffect(book.id, immersiveReady) {
        if (!immersiveReady) return@LaunchedEffect
        val novelMeta = book.remoteNovelMeta
        val comicMeta = book.remoteComicMeta
        if (novelMeta != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val novelRepo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
                    val fallbackSummary = com.squartor.reader.novel.OnlineNovelSummary(
                        sourceUrl = novelMeta.sourceUrl,
                        sourceName = novelMeta.sourceName,
                        bookUrl = novelMeta.bookUrl,
                        title = book.title,
                        author = book.author,
                        coverUrl = novelMeta.coverUrl,
                        intro = novelMeta.description,
                        tags = novelMeta.tags,
                        lastChapter = novelMeta.lastChapter,
                    )
                    val loaded = novelRepo.loadNovelDetails(
                        sourceUrl = novelMeta.sourceUrl,
                        bookUrl = novelMeta.bookUrl,
                        fallbackSummary = fallbackSummary,
                        forceRefresh = true,
                    )
                    readerFlipHost?.onSyncLoadedNovelDetails?.invoke(loaded)
                }
            }
        } else if (comicMeta != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val comicRepo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(context)
                    val loaded = comicRepo.loadComicDetails(comicMeta.sourceKey, comicMeta.comicId)
                    readerFlipHost?.onSyncLoadedComicDetails?.invoke(loaded)
                }
            }
        }
    }

    val globalStyle = style
    val bookOverride = book.readingOverride
    val isStaticMangaMedia = remember(book.id, book.format, book.chapters, book.pureTextCharCount) {
        book.format == com.squartor.reader.model.BookFormat.pdf ||
            com.squartor.reader.data.BookMangaDetector.isMangaBook(book)
    }
    var runtimeMangaMedia by remember(book.id) { mutableStateOf(isStaticMangaMedia) }
    val effectiveIsMangaMedia = isStaticMangaMedia || runtimeMangaMedia
    // Option A (Session Global Baseline Rollback): capture global default when opening this book
    // so tweaking layout (e.g. Scroll mode) BEFORE enabling「独立版式」saves the tweaked settings
    // as this book's override and restores global default cleanly to its pre-session value.
    var sessionGlobalBaseline by remember(book.id) { mutableStateOf(globalStyle) }
    LaunchedEffect(book.id, bookOverride != null, globalStyle) {
        if (bookOverride != null) {
            sessionGlobalBaseline = globalStyle
        }
    }
    val baseEffectiveStyle = remember(globalStyle, bookOverride, effectiveIsMangaMedia) {
        globalStyle.effectiveStyleForMedia(isManga = effectiveIsMangaMedia, override = bookOverride)
    }
    val interaction = rememberReaderInteractionState(book.id)
    val typographyDragStates = rememberReaderTypographyDragStates(book.id)
    // Local effective style (global + per-book override + temporary 「按住对比原样」 baseline preview)
    val style = interaction.lensPreviewBaselineStyle ?: baseEffectiveStyle

    // Abort any queued/running ArtCNN GPU work immediately on reader exit or preset switch,
    // and hold a quiet window on entry / overlay transitions / preset switches so Liquid Glass
    // HUD capsules, Aa sheets, and segmented pills animate at uncontested 144Hz.
    DisposableEffect(book.id) {
        MangaHardwareEnhancer.extendQuietWindowMs(900L)
        onDispose {
            MangaHardwareEnhancer.cancelAllPending()
        }
    }
    LaunchedEffect(book.id, immersiveReady) {
        if (immersiveReady) {
            MangaHardwareEnhancer.extendQuietWindowMs(850L)
        }
    }
    LaunchedEffect(isClosing) {
        if (isClosing) {
            MangaHardwareEnhancer.cancelAllPending()
        }
    }
    LaunchedEffect(globalStyle.mangaEnhancePreset) {
        MangaHardwareEnhancer.cancelAllPending(quietWindowMs = 600L)
    }
    LaunchedEffect(interaction.overlayState) {
        MangaHardwareEnhancer.extendQuietWindowMs(480L)
    }

    // Respect globalStyle.keepScreenOn while actively reading (cleared automatically on close/dispose)
    DisposableEffect(view, globalStyle.keepScreenOn, isClosing) {
        val keepOn = globalStyle.keepScreenOn && !isClosing
        val window = (view.context as? Activity)?.window
        if (keepOn) {
            view.keepScreenOn = true
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            view.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            view.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Enter sticky immersive mode after hero settle so statusBar insets animation never stutters Book Open Hero,
    // and restore status bars as soon as exit begins rather than colliding with Shelf/Dock settle on dispose.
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

    val targetReaderPaper = remember(style.readerBackground, style.autoNightPaper, palette) {
        resolveEffectiveReaderPalette(style, palette)
    }
    val paperWipeState = rememberReaderPaperWipeState(
        bookKey = book.id,
        targetPaper = targetReaderPaper,
        isClosing = isClosing,
        autoNightPaper = style.autoNightPaper,
    )
    val readerPaper = paperWipeState.displayedPaper
    val isPaperDark = remember(readerPaper) { readerPaper.background.luminance() < 0.5f }
    val pageAccentPalette = remember(
        palette,
        style.appTheme,
        style.themeColorSource,
        style.customThemeColorValue,
        isPaperDark,
    ) {
        if (palette.isLight == !isPaperDark) palette else style.resolvePalette(isLight = !isPaperDark)
    }
    // Unified root-level wipe: both the page AND the floating Liquid Glass Aa sheet / Dock flip
    // atomically ONCE behind the pixel-frozen OLD full-screen snapshot, then sweep smoothly left-to-right
    // together in pure GPU draw phase (0 recompositions, 0 Vitro AGSL re-blurs during the 420ms sweep!).
    val glass = remember(palette, readerPaper, style.readerOverlayOpacity) {
        ReaderGlassColors.from(palette, readerPaper, style.readerOverlayOpacity)
    }
    val effectiveGlassPalette = pageAccentPalette
    val isChromeDark = isPaperDark
    val chromeDarkFraction = if (isChromeDark) 1f else 0f
    val footnoteAccentArgb = remember(pageAccentPalette, isPaperDark) {
        if (isPaperDark) {
            lerpColor(pageAccentPalette.primarySoft, Color.White, 0.22f).toArgb()
        } else {
            pageAccentPalette.accentText.toArgb()
        }
    }
    val readerBackdrop = rememberGlassSceneBackdrop()
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(350L)
        com.squartor.reader.ui.glass.prewarmPopoverAgslShader()
    }
    val readerRootCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var showEditBookMetaSheet by remember(book.id) { mutableStateOf(false) }

    // 检测 EPUB 3 固定版式（pre-paginated 图文/课本/画册），保留原书底图+内嵌字体+绝对坐标排版；
    // 优先命中后台预热的 `fixedLayoutCache`（0 次主线程 File.exists / ZIP / Jsoup），仅未命中时回落同步检查。
    val prewarmedLocalFixedLayoutMeta = remember(book.id, book.sourcePath, book.bookDir) {
        if (book.format == BookFormat.epub && book.sourcePath.isNotBlank() && !book.sourcePath.startsWith("content://")) {
            EpubStreamEngine.getCachedFixedLayoutMetadata(book.sourcePath, book.bookDir)
        } else {
            null
        }
    }
    val epubArchiveSource = remember(book.id, book.sourcePath, book.sourceUri, book.bookDir, book.storageMode, prewarmedLocalFixedLayoutMeta) {
        val localSourceExists = prewarmedLocalFixedLayoutMeta != null || (
            book.sourcePath.isNotBlank() &&
                !book.sourcePath.startsWith("content://") &&
                java.io.File(book.sourcePath).exists()
            )
        if (localSourceExists) {
            book.sourcePath
        } else {
            book.sourceUri?.takeIf { it.isNotBlank() } ?: book.sourcePath
        }
    }
    val initialFixedLayoutMeta = remember(book.id, epubArchiveSource, book.bookDir, prewarmedLocalFixedLayoutMeta) {
        if (book.format != BookFormat.epub) {
            null
        } else {
            prewarmedLocalFixedLayoutMeta
                ?: EpubStreamEngine.getCachedFixedLayoutMetadata(epubArchiveSource, book.bookDir)
                ?: if (epubArchiveSource.isNotBlank() && !epubArchiveSource.startsWith("content://")) {
                    EpubStreamEngine.inspectFixedLayout(epubArchiveSource, book.bookDir)
                } else {
                    null
                }
        }
    }
    val fixedLayoutMeta by produceState<EpubFixedLayoutMetadata?>(
        initialValue = initialFixedLayoutMeta,
        book.id,
        epubArchiveSource,
        book.bookDir,
    ) {
        if (book.format != BookFormat.epub) {
            value = null
            return@produceState
        }
        if (initialFixedLayoutMeta != null) {
            value = initialFixedLayoutMeta
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            EpubStreamEngine.inspectFixedLayout(epubArchiveSource, book.bookDir)
        }
    }
    val activeFixedLayoutMeta = fixedLayoutMeta?.takeIf { it.isFixedLayout && it.spineEntryHrefs.isNotEmpty() }
    val isFixedLayoutBook = activeFixedLayoutMeta != null
    val isPdfBook = book.format == BookFormat.pdf
    val isCustomPageBook = isFixedLayoutBook || isPdfBook

    val contentState = rememberReaderBookContentState(
        book = book,
        style = style,
        suspendLoading = suspendLoading || isCustomPageBook,
        loadChapterBlocks = loadChapterBlocks,
        loadImageBytes = loadImageBytes,
        initialAnchorCharOffset = initialAnchorCharOffset,
    )
    val chapterCount = contentState.chapterCount
    val detectedImageBook = contentState.detectedImageBook

    val pdfReaderState = if (isPdfBook) {
        rememberPdfReaderState(
            book = book,
            style = style,
            onProgressChanged = onProgressChanged,
        )
    } else {
        null
    }
    val isMangaUiMode = detectedImageBook || isPdfBook
    LaunchedEffect(book.id, isMangaUiMode) {
        if (runtimeMangaMedia != isMangaUiMode) {
            runtimeMangaMedia = isMangaUiMode
        }
    }
    val fixedLayoutState = if (activeFixedLayoutMeta != null) {
        rememberFixedLayoutReaderState(
            book = book,
            epubArchiveSource = epubArchiveSource,
            meta = activeFixedLayoutMeta,
            style = style,
            onProgressChanged = onProgressChanged,
        )
    } else {
        null
    }

    // App-wide Audiobook player bridge (falls back cleanly to local ReaderTtsController in standalone tests)
    val audiobookHost = LocalAudiobookHost.current
    val ttsSentenceAdvancedHolder = remember { arrayOf<(Int, Int, Int) -> Unit>({ _, _, _ -> }) }
    val ttsChapterFinishedHolder = remember { arrayOf<(Int) -> Unit>({}) }
    val localTtsController = remember(book.id, audiobookHost == null) {
        if (audiobookHost == null) {
            ReaderTtsController(
                context = context,
                onSentenceAdvanced = { chIdx, startOff, endOff ->
                    ttsSentenceAdvancedHolder[0](chIdx, startOff, endOff)
                },
                onChapterFinished = { chIdx ->
                    ttsChapterFinishedHolder[0](chIdx)
                },
            )
        } else {
            null
        }
    }
    DisposableEffect(book.id, localTtsController) {
        onDispose {
            localTtsController?.release()
        }
    }
    val globalAudiobookState = audiobookHost?.stateFlow?.collectAsState()?.value
    val localTtsState = localTtsController?.state?.collectAsState()?.value
    val ttsState = remember(globalAudiobookState, localTtsState, book.id) {
        globalAudiobookState?.toTtsPlaybackStateFor(book.id) ?: localTtsState ?: TtsPlaybackState()
    }

    // Bottom status bar clock (HH:mm) — lifecycle-aware and sleeps to exact minute boundary (0 background wakeups)
    val readerClockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val readerClockLifecycleOwner = LocalLifecycleOwner.current
    var clockText by remember {
        mutableStateOf(LocalTime.now().format(readerClockFormatter))
    }
    LaunchedEffect(readerClockLifecycleOwner, readerClockFormatter) {
        readerClockLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = LocalTime.now()
                clockText = now.format(readerClockFormatter)
                val millisToNextMinute = ((60 - now.second) * 1000L - now.nano / 1_000_000L + 50L)
                    .coerceIn(1_000L, 61_000L)
                delay(millisToNextMinute)
            }
        }
    }

    BackHandler(
        enabled = interaction.activeQuoteCardText != null ||
            interaction.activeImageViewer != null ||
            interaction.activeSelectionRange != null ||
            interaction.characterPopoverNote != null ||
            interaction.activeFootnote != null ||
            interaction.overlayState != ReaderOverlayState.None,
    ) {
        when {
            interaction.activeQuoteCardText != null -> interaction.activeQuoteCardText = null
            interaction.activeImageViewer != null -> interaction.isImageViewerClosing = true
            interaction.activeSelectionRange != null || interaction.characterPopoverNote != null -> interaction.requestDismissSelection()
            interaction.activeFootnote != null -> interaction.activeFootnote = null
            interaction.overlayState == ReaderOverlayState.Settings && interaction.typographyPreviewActive -> {
                interaction.typographyPreviewActive = false
            }
            interaction.isSideOverlayOpen -> {
                interaction.overlayState = ReaderOverlayState.Chrome
            }
            interaction.overlayState == ReaderOverlayState.Chrome -> {
                interaction.overlayState = ReaderOverlayState.None
            }
            else -> onBack()
        }
    }

    val mangaLoupeState = rememberMangaLoupeState()
    LaunchedEffect(
        contentState.currentChapterIndex,
        pdfReaderState?.currentPageIndex,
        interaction.overlayState,
        isClosing,
        style.mangaLoupeEnabled,
        isMangaUiMode,
    ) {
        if (!isMangaUiMode || !style.mangaLoupeEnabled || isClosing || interaction.overlayState != ReaderOverlayState.None) {
            mangaLoupeState.dismiss()
        }
    }

    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val safeTop = maxOf(statusBarTop, cutoutTop)
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val safeBottom = maxOf(navBarBottom, 12.dp)
    val effectiveTopPadding = maxOf(style.verticalMargin.dp, safeTop + 54.dp)
    val mainDockBottomDp = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBarBottom)
    // Align bottom edge identically with Main Dock on gesture nav while preserving clearance above 3-button bars
    val dockBottomDp = if (navBarBottom > 34.dp) navBarBottom + 10.dp else mainDockBottomDp

    val readerWindowSize = LocalWindowInfo.current.containerSize
    var readerBoxWidthPx by remember { mutableIntStateOf(readerWindowSize.width.coerceAtLeast(1)) }
    var readerBoxHeightPx by remember { mutableIntStateOf(readerWindowSize.height.coerceAtLeast(1)) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(book.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val anyDown = event.changes.any { it.pressed }
                        MangaHardwareEnhancer.notifyUserTouchState(anyDown)
                    }
                }
            }
            .readerPaperWipeStage(paperWipeState)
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
        val horizontalMarginPx = resolveReaderHorizontalMarginPx(style.pageMargin, density, detectedImageBook)
        val mangaVerticalInsetPx = with(rootDensity) {
            maxOf(safeTop + 12.dp, safeBottom + 24.dp, 44.dp).toPx().roundToInt()
        }
        val topMarginPx = if (detectedImageBook) {
            mangaVerticalInsetPx
        } else {
            with(rootDensity) { effectiveTopPadding.toPx().roundToInt() }
        }
        val bottomMarginPx = if (detectedImageBook) {
            mangaVerticalInsetPx
        } else {
            with(rootDensity) {
                maxOf(style.verticalMargin.dp, maxOf(48.dp, safeBottom + 28.dp)).toPx().roundToInt()
            }
        }

        val contentWidthPx = (screenWidthPx - horizontalMarginPx * 2).coerceAtLeast(120)
        val contentHeightPx = (screenHeightPx - topMarginPx - bottomMarginPx).coerceAtLeast(180)
        val textArgb = readerPaper.text.toArgb()
        // Defer background chapter re-pagination until the 420ms paper wipe finishes so StaticLayout
        // allocation & GC never contend with GPU sweep frames (bodyPaint/titlePaint update immediately).
        var paginationTextArgb by remember(book.id) { mutableIntStateOf(textArgb) }
        LaunchedEffect(textArgb, paperWipeState.isTransitionActive) {
            if (!paperWipeState.isTransitionActive && paginationTextArgb != textArgb) {
                paginationTextArgb = textArgb
            }
        }
        val paragraphSpacingPx = (style.paragraphSpacing.coerceIn(0f, 30f) * density).roundToInt()
        val bodyPaint = remember(
            style.fontSize,
            style.fontWeightValue,
            style.fontName,
            style.fontPath,
            style.letterSpacing,
            density,
            textArgb,
        ) {
            NativeStaticLayoutPager.createBodyPaint(context, style, density, textArgb)
        }
        val titlePaint = remember(
            style.fontSize,
            style.fontWeightValue,
            style.fontName,
            style.fontPath,
            style.letterSpacing,
            density,
            textArgb,
        ) {
            NativeStaticLayoutPager.createTitlePaint(context, style, density, textArgb)
        }

        val pagination = rememberReaderPaginationPipeline(
            book = book,
            style = style,
            context = context,
            scope = scope,
            contentState = contentState,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            topMarginPx = topMarginPx,
            contentWidthPx = contentWidthPx,
            contentHeightPx = contentHeightPx,
            paragraphSpacingPx = paragraphSpacingPx,
            density = density,
            textArgb = paginationTextArgb,
            footnoteAccentArgb = footnoteAccentArgb,
            immersiveReady = immersiveReady,
            isClosing = isClosing,
            suspendLoading = suspendLoading || isCustomPageBook,
            bypassForCustomViewport = isCustomPageBook,
            localTtsController = localTtsController,
            loadChapterBlocks = loadChapterBlocks,
            loadImageBytes = loadImageBytes,
            onFirstContentReady = { if (!isCustomPageBook) onFirstContentReady() },
            onProgressChanged = { ch, pg, cnt, prog ->
                if (!isCustomPageBook) {
                    onProgressChanged(ch, pg, cnt, prog)
                }
            },
        )

        ReaderBookDataEffects(
            book = book,
            chapterCount = chapterCount,
            detectedImageBook = detectedImageBook,
            displayChapterIndex = pagination.displayChapterIndex,
            currentPageIndex = pagination.currentPageIndex,
            interaction = interaction,
            loadBookAnnotations = loadBookAnnotations,
            loadCharacterNotes = loadCharacterNotes,
            loadColorSemantics = loadColorSemantics,
            onCacheBookExtendedMeta = onCacheBookExtendedMeta,
        )

        // Yield 100% of Adreno GPU to 144Hz HWUI while scrolling/flinging, showing HUD overlays
        // (including `Aa` Settings unless the user actively toggles `mangaEnhancePreset` inside it
        // for a live preview), or closing; resume cleanly after settle.
        var settingsEntryEnhancePreset by remember(book.id) { mutableStateOf<String?>(null) }
        var settingsEnhancePreviewArmed by remember(book.id) { mutableStateOf(false) }
        LaunchedEffect(book.id, interaction.overlayState, style.mangaEnhancePreset) {
            if (interaction.overlayState == ReaderOverlayState.Settings) {
                if (settingsEntryEnhancePreset == null) {
                    settingsEntryEnhancePreset = style.mangaEnhancePreset
                    settingsEnhancePreviewArmed = false
                } else if (style.mangaEnhancePreset != settingsEntryEnhancePreset) {
                    settingsEnhancePreviewArmed = true
                }
            } else {
                settingsEntryEnhancePreset = null
                settingsEnhancePreviewArmed = false
            }
        }
        LaunchedEffect(book.id, pdfReaderState, fixedLayoutState, isClosing, immersiveReady) {
            snapshotFlow {
                val mainBusy = pagination.scrollListState.isScrollInProgress ||
                    (!pagination.useCurlStage && pagination.pagerState.isScrollInProgress)
                val pdfBusy = pdfReaderState != null &&
                    (pdfReaderState.scrollListState.isScrollInProgress || pdfReaderState.pagerState.isScrollInProgress)
                val fxlBusy = fixedLayoutState != null &&
                    (fixedLayoutState.scrollListState.isScrollInProgress || fixedLayoutState.pagerState.isScrollInProgress)
                val overlayBusy = interaction.overlayState != ReaderOverlayState.None &&
                    !(interaction.overlayState == ReaderOverlayState.Settings && settingsEnhancePreviewArmed)
                mainBusy || pdfBusy || fxlBusy || overlayBusy || isClosing || !immersiveReady
            }.distinctUntilChanged().collectLatest { busy ->
                if (busy) {
                    MangaHardwareEnhancer.setInteractionPaused(true)
                } else {
                    delay(320L)
                    MangaHardwareEnhancer.setInteractionPaused(false)
                }
            }
        }

        // Hero cover target reporting for shared-bounds book open/close transitions
        val latestOnHeroCoverTargetChanged by rememberUpdatedState(onHeroCoverTargetChanged)
        val scrollAtTop by remember(style.readingFlow.isPaged) {
            derivedStateOf {
                style.readingFlow.isPaged ||
                    (pagination.scrollListState.firstVisibleItemIndex == 0 &&
                        pagination.scrollListState.firstVisibleItemScrollOffset == 0)
            }
        }
        val currentCoverCheckPage = pagination.chapterPagesMap[pagination.displayChapterIndex]
            ?.getOrNull(pagination.currentPageIndex)
        val currentCoverImgVer = contentState.chapterImageVersions[pagination.displayChapterIndex] ?: 0
        val bookThumbFallbackAspect = remember(book.id, book.coverPath, CoverAssetCache.versionTick) {
            val thumb = CoverAssetCache.getThumb(book.id)
            CoverAssetCache.resolveCoverAspect(book, thumb)
        }
        val currentResolvedCoverTarget = remember(
            book.id,
            pagination.displayChapterIndex,
            pagination.currentPageIndex,
            currentCoverCheckPage,
            currentCoverImgVer,
            horizontalMarginPx,
            topMarginPx,
            contentWidthPx,
            contentHeightPx,
            scrollAtTop,
            interaction.activeImageViewer,
            bookThumbFallbackAspect,
        ) {
            resolveSingleCoverTargetOnPage(
                chapterIndex = pagination.displayChapterIndex,
                pageIndex = pagination.currentPageIndex,
                page = currentCoverCheckPage,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx,
                fallbackCoverAspect = bookThumbFallbackAspect,
                allowScrollCheck = scrollAtTop && interaction.activeImageViewer == null,
                isMangaScrollMode = detectedImageBook && !style.readingFlow.isPaged,
                screenWidthPx = screenWidthPx,
            )
        }
        val lastReportedHeroCoverRef = remember(book.id) { arrayOfNulls<Pair<String?, Rect?>>(1) }
        SideEffect {
            if (!isCustomPageBook && currentCoverCheckPage != null) {
                val pair = currentResolvedCoverTarget?.imageSrc to currentResolvedCoverTarget?.rect
                if (lastReportedHeroCoverRef[0] != pair) {
                    lastReportedHeroCoverRef[0] = pair
                    latestOnHeroCoverTargetChanged(pair.first, pair.second)
                }
            }
        }
        LaunchedEffect(isCustomPageBook, currentResolvedCoverTarget, currentCoverCheckPage != null) {
            if (!isCustomPageBook && currentCoverCheckPage != null) {
                val pair = currentResolvedCoverTarget?.imageSrc to currentResolvedCoverTarget?.rect
                if (lastReportedHeroCoverRef[0] != pair) {
                    lastReportedHeroCoverRef[0] = pair
                    latestOnHeroCoverTargetChanged(pair.first, pair.second)
                }
            }
        }

        // High-level reader actions (Search jump, Image locate, Share, Bookmark, Audiobook/TTS, Annotations)
        fun jumpToSearchHit(hit: BookSearchHit, index: Int, closeOverlay: Boolean) {
            interaction.activeSearchHitIndex = index
            interaction.searchHighlightSeq += 1
            interaction.searchHighlightState = ReaderSearchHighlightState(
                chapterIndex = hit.chapterIndex,
                charOffset = hit.charOffset,
                matchLength = hit.matchLength,
                matchText = hit.matchText,
                triggerSeq = interaction.searchHighlightSeq,
            )
            pagination.requestAnchorJump(
                targetChapter = hit.chapterIndex,
                targetCharOffset = hit.charOffset,
                fallbackPage = 0,
                recordOrigin = true,
            )
            if (closeOverlay) {
                interaction.overlayState = ReaderOverlayState.None
            }
        }

        fun stepSearchHit(delta: Int) {
            val hits = interaction.searchHits
            if (hits.isEmpty()) return
            val base = if (interaction.activeSearchHitIndex in hits.indices) {
                interaction.activeSearchHitIndex
            } else if (delta >= 0) {
                -1
            } else {
                0
            }
            val nextIdx = (base + delta + hits.size) % hits.size
            jumpToSearchHit(hits[nextIdx], nextIdx, closeOverlay = false)
        }

        fun locateImageInText(item: BookImageItem) {
            interaction.activeImageViewer = null
            interaction.isImageViewerClosing = false
            interaction.overlayState = ReaderOverlayState.None
            interaction.imagePulseSeq += 1
            interaction.imagePulseState = ReaderImagePulseState(
                imageSrc = item.imageSrc,
                triggerSeq = interaction.imagePulseSeq,
            )
            pagination.requestAnchorJump(
                targetChapter = item.chapterIndex,
                targetCharOffset = item.estimatedCharOffset,
                fallbackPage = 0,
                targetImageSrc = item.imageSrc,
                recordOrigin = true,
            )
        }

        fun shareCurrentExcerpt() {
            val cleanSentence = BookSearchAndGalleryEngine.extractCleanBookmarkSentence(
                extractPagePlainText(pagination.currentActivePageObj),
            )
            val shareText = buildString {
                if (cleanSentence.isNotBlank()) {
                    append("「").append(cleanSentence).append("」\n\n")
                }
                append("——《").append(book.title).append("》")
                if (book.author.isNotBlank()) {
                    append(" · ").append(book.author)
                }
            }
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(intent, "分享书摘"))
            }
        }

        fun toggleCurrentPageBookmark() {
            if (pdfReaderState != null) {
                val pgIdx = pdfReaderState.currentPageIndex
                val existing = book.bookmarks.firstOrNull { it.chapterIndex == pgIdx }
                interaction.bookmarkPulseSeq += 1
                if (existing != null) {
                    onRemoveBookmark(existing.id)
                } else {
                    val snippet = pdfReaderState.displayPageTitle
                    if (onAddBookmark != null) {
                        onAddBookmark(pgIdx, 0, 1, pdfReaderState.overallProgress, snippet, 0, "")
                    } else {
                        onToggleBookmark(
                            BookBookmark(
                                id = "${book.id}_pdf_$pgIdx",
                                chapterIndex = pgIdx,
                                page = 0,
                                pageCount = 1,
                                progress = pdfReaderState.overallProgress,
                                createdAtMillis = System.currentTimeMillis(),
                                snippet = snippet,
                            ),
                        )
                    }
                }
                return
            }
            if (fixedLayoutState != null) {
                val (fxlCh, fxlPgInCh, fxlPagesInCh) = fixedLayoutState.mappedChapterTuple
                val existing = book.bookmarks.firstOrNull { it.chapterIndex == fxlCh && it.page == fxlPgInCh }
                interaction.bookmarkPulseSeq += 1
                if (existing != null) {
                    onRemoveBookmark(existing.id)
                } else {
                    val snippet = fixedLayoutState.displayPageTitle
                    if (onAddBookmark != null) {
                        onAddBookmark(fxlCh, fxlPgInCh, fxlPagesInCh, fixedLayoutState.overallProgress, snippet, 0, "")
                    } else {
                        onToggleBookmark(
                            BookBookmark(
                                id = "${book.id}_${fxlCh}_fxl_${fixedLayoutState.currentSpineIndex}",
                                chapterIndex = fxlCh,
                                page = fxlPgInCh,
                                pageCount = fxlPagesInCh,
                                progress = fixedLayoutState.overallProgress,
                                createdAtMillis = System.currentTimeMillis(),
                                snippet = snippet,
                            ),
                        )
                    }
                }
                return
            }
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            interaction.bookmarkPulseSeq += 1
            val currentPageObj = pagination.currentActivePageObj
            val existingBookmark = findBookmarkMatchingPage(
                bookmarks = book.bookmarks,
                chapterIndex = pagination.displayChapterIndex,
                pageIndex = pagination.currentPageIndex,
                page = currentPageObj,
                chapterPages = pagination.chapterPagesMap[pagination.displayChapterIndex],
            )
            if (existingBookmark != null) {
                onRemoveBookmark(existingBookmark.id)
            } else {
                val pagePlainText = extractPagePlainText(currentPageObj)
                val cleanSnippet = BookSearchAndGalleryEngine.extractCleanBookmarkSentence(pagePlainText)
                    .ifBlank { pagination.displayChapterTitle }
                val fingerprint = BookSearchAndGalleryEngine.extractAnchorFingerprint(pagePlainText)
                val firstTextSlice = currentPageObj?.elements
                    ?.filterIsInstance<PageElement.TextSlice>()
                    ?.firstOrNull()
                val resolvedCharOffset = if (
                    currentPageObj != null &&
                    firstTextSlice != null &&
                    currentPageObj.endCharOffset > currentPageObj.startCharOffset
                ) {
                    firstTextSlice.startCharOffset.coerceAtLeast(0)
                } else {
                    -1
                }
                if (onAddBookmark != null) {
                    onAddBookmark(
                        pagination.displayChapterIndex,
                        pagination.currentPageIndex,
                        pagination.pageCount,
                        pagination.overallProgress,
                        cleanSnippet,
                        resolvedCharOffset,
                        fingerprint,
                    )
                } else {
                    val anchorKey = if (resolvedCharOffset > 0) "$resolvedCharOffset" else "p${pagination.currentPageIndex}"
                    val bm = BookBookmark(
                        id = "${book.id}_${pagination.displayChapterIndex}_$anchorKey",
                        chapterIndex = pagination.displayChapterIndex,
                        page = pagination.currentPageIndex,
                        pageCount = pagination.pageCount,
                        progress = pagination.overallProgress,
                        createdAtMillis = System.currentTimeMillis(),
                        snippet = cleanSnippet,
                        charOffset = resolvedCharOffset,
                        fingerprint = fingerprint,
                    )
                    onToggleBookmark(bm)
                }
            }
        }

        fun startTtsFromOffset(targetChapter: Int, startCharOffset: Int) {
            if (!com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED || detectedImageBook) return
            val pages = pagination.chapterPagesMap[targetChapter].orEmpty()
            val chapterText = if (pages.isNotEmpty()) buildLogicalChapterTextForTts(pages) else null
            if (audiobookHost != null) {
                audiobookHost.onPrepareSessionInPlace(book, targetChapter, startCharOffset, chapterText, true)
                return
            }
            if (!chapterText.isNullOrBlank()) {
                localTtsController?.startChapter(targetChapter, chapterText, startCharOffset)
            } else {
                contentState.pendingTtsAutoChapter = targetChapter
                contentState.requestExternalJump(targetChapter, 0)
            }
        }

        fun openListenPageFromStrip(@Suppress("UNUSED_PARAMETER") anchorBoundsInRoot: Rect?) {
            if (!com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED || detectedImageBook) return
            val pages = pagination.chapterPagesMap[pagination.displayChapterIndex].orEmpty()
            val chapterText = if (pages.isNotEmpty()) buildLogicalChapterTextForTts(pages) else null
            val startOff = pagination.currentActivePageObj?.startCharOffset?.coerceAtLeast(0) ?: 0
            if (audiobookHost != null) {
                audiobookHost.onPrepareSessionInPlace(
                    book,
                    pagination.displayChapterIndex,
                    startOff,
                    chapterText,
                    false,
                )
                return
            }
            if (ttsState.active) {
                localTtsController?.togglePlayPause()
            } else {
                startTtsFromOffset(pagination.displayChapterIndex, startOff)
            }
        }

        fun startOrToggleTts() {
            if (!com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED || detectedImageBook) return
            if (audiobookHost != null) {
                if (ttsState.active) {
                    audiobookHost.onTogglePlayPause()
                } else {
                    val startOff = pagination.currentActivePageObj?.startCharOffset?.coerceAtLeast(0) ?: 0
                    startTtsFromOffset(pagination.displayChapterIndex, startOff)
                }
                return
            }
            if (ttsState.active) {
                localTtsController?.togglePlayPause()
            } else {
                val startOff = pagination.currentActivePageObj?.startCharOffset?.coerceAtLeast(0) ?: 0
                startTtsFromOffset(pagination.displayChapterIndex, startOff)
            }
        }

        fun cycleTtsSpeed() {
            if (audiobookHost != null) {
                audiobookHost.onCycleSpeed()
                return
            }
            val presets = listOf(0.8f, 1.0f, 1.2f, 1.5f, 2.0f)
            val cur = ttsState.speechRate
            val next = presets.firstOrNull { it > cur + 0.05f } ?: presets.first()
            localTtsController?.setSpeechRate(next)
        }

        fun exportAnnotationsMarkdownShare() {
            val md = onExportAnnotationsMarkdown?.invoke()?.takeIf { it.isNotBlank() } ?: return
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "《${book.title}》书摘笔记")
                    putExtra(Intent.EXTRA_TEXT, md)
                }
                context.startActivity(Intent.createChooser(intent, "导出 Markdown 书摘"))
            }
        }

        var lastTtsSyncedPageKey by remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }

        fun syncPageToTtsOffset(chIdx: Int, startOff: Int) {
            if (!ttsState.active || !ttsState.followHighlight || startOff < 0) return
            if (isClosing || interaction.activeSelectionRange != null || interaction.characterPopoverNote != null) return
            val allowAutoTurnOverlay = interaction.overlayState == ReaderOverlayState.None ||
                interaction.overlayState == ReaderOverlayState.Chrome ||
                interaction.overlayState == ReaderOverlayState.TtsSettings
            if (!allowAutoTurnOverlay) return

            if (chIdx == pagination.displayChapterIndex && pagination.composedPages.isNotEmpty()) {
                val targetPage = NativeStaticLayoutPager.findPageIndexForCharOffset(pagination.composedPages, startOff)
                if (targetPage != pagination.currentPageIndex) {
                    val targetKey = chIdx to targetPage
                    if (lastTtsSyncedPageKey == targetKey) return
                    lastTtsSyncedPageKey = targetKey
                    if (targetPage == pagination.currentPageIndex + 1 && style.readingFlow.isPaged) {
                        pagination.goToNextPageOrChapter(0.78f)
                    } else {
                        contentState.requestExternalJump(chIdx, targetPage)
                    }
                } else {
                    lastTtsSyncedPageKey = chIdx to targetPage
                }
            } else if (chIdx in 0 until chapterCount && chIdx != pagination.displayChapterIndex && ttsState.isPlaying) {
                val targetKey = chIdx to -1
                if (lastTtsSyncedPageKey == targetKey) return
                lastTtsSyncedPageKey = targetKey
                pagination.requestAnchorJump(
                    targetChapter = chIdx,
                    targetCharOffset = startOff,
                    fallbackPage = 0,
                    recordOrigin = false,
                )
            }
        }

        // Reactive TTS page-follow sync: ensures page turns stay locked to spoken sentence even when HUD is open
        LaunchedEffect(
            ttsState.active,
            ttsState.isPlaying,
            ttsState.followHighlight,
            ttsState.chapterIndex,
            ttsState.activeStartCharOffset,
            pagination.composedPages,
            pagination.displayChapterIndex,
            pagination.currentPageIndex,
            interaction.overlayState,
        ) {
            if (!ttsState.active) {
                lastTtsSyncedPageKey = null
                return@LaunchedEffect
            }
            syncPageToTtsOffset(ttsState.chapterIndex, ttsState.activeStartCharOffset)
        }

        SideEffect {
            ttsSentenceAdvancedHolder[0] = { chIdx, startOff, _ ->
                syncPageToTtsOffset(chIdx, startOff)
            }
            ttsChapterFinishedHolder[0] = { finishedChIdx ->
                if (ttsState.sleepAtChapterEnd) {
                    localTtsController?.stop()
                } else if (finishedChIdx + 1 < chapterCount) {
                    val nextCh = finishedChIdx + 1
                    val nextPages = pagination.chapterPagesMap[nextCh]
                    lastTtsSyncedPageKey = null
                    contentState.requestExternalJump(nextCh, 0)
                    if (!nextPages.isNullOrEmpty()) {
                        val txt = buildLogicalChapterTextForTts(nextPages)
                        if (txt.isNotBlank()) {
                            localTtsController?.startChapter(nextCh, txt, 0)
                        }
                    } else {
                        contentState.pendingTtsAutoChapter = nextCh
                    }
                } else {
                    localTtsController?.stop()
                }
            }
        }

        fun saveOrUpdateAnnotation(
            range: IntRange,
            quote: String,
            annStyle: AnnotationStyle,
            colorArgb: Int,
            noteText: String? = null,
            preserveExistingNote: Boolean = true,
        ) {
            val now = System.currentTimeMillis()
            val existing = interaction.editingAnnotation ?: interaction.bookAnnotations.firstOrNull {
                it.chapterIndex == pagination.displayChapterIndex &&
                    it.startCharOffset == range.first &&
                    it.endCharOffset == range.last + 1
            }
            val resolvedNote = if (noteText != null) {
                noteText.ifBlank { null }
            } else if (preserveExistingNote) {
                existing?.noteText
            } else {
                null
            }
            val updated = ReaderAnnotation(
                id = existing?.id ?: UUID.randomUUID().toString(),
                bookId = book.id,
                chapterIndex = pagination.displayChapterIndex,
                startCharOffset = range.first,
                endCharOffset = (range.last + 1).coerceAtLeast(range.first + 1),
                quoteText = quote.trim(),
                style = annStyle,
                colorArgb = colorArgb,
                noteText = resolvedNote,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
            interaction.bookAnnotations = interaction.bookAnnotations.filterNot { it.id == updated.id } + updated
            interaction.editingAnnotation = updated
            onUpsertAnnotation(updated)
        }

        fun deleteAnnotationById(id: String) {
            interaction.bookAnnotations = interaction.bookAnnotations.filterNot { it.id == id }
            if (interaction.editingAnnotation?.id == id) interaction.editingAnnotation = null
            onDeleteAnnotation(id)
        }

        fun saveOrUpdateCharacter(name: String, note: String, colorArgb: Int) {
            val existing = interaction.editingCharacterNote ?: interaction.bookCharacterNotes.firstOrNull {
                it.name.equals(name, ignoreCase = true)
            }
            val updated = CharacterNote(
                id = existing?.id ?: UUID.randomUUID().toString(),
                bookId = book.id,
                name = name,
                note = note,
                colorArgb = colorArgb,
                createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
            )
            interaction.bookCharacterNotes = interaction.bookCharacterNotes.filterNot { it.id == updated.id } + updated
            interaction.editingCharacterNote = updated
            onUpsertCharacterNote(updated)
        }

        fun deleteCharacterById(id: String) {
            interaction.bookCharacterNotes = interaction.bookCharacterNotes.filterNot { it.id == id }
            if (interaction.editingCharacterNote?.id == id) interaction.editingCharacterNote = null
            onDeleteCharacterNote(id)
        }

        // Persistent backdrop & Offscreen FBO management + synchronous publishing to AudiobookHostBridge
        val audiobookPlayerExpanded = audiobookHost?.expandedFlow?.collectAsState()?.value == true
        val audiobookSourceCapsuleAlphaState = audiobookHost?.sourceCapsuleAlphaState
        val audiobookMorphing by remember(audiobookSourceCapsuleAlphaState, audiobookPlayerExpanded) {
            derivedStateOf {
                audiobookPlayerExpanded || (audiobookSourceCapsuleAlphaState?.value ?: 1f) < 0.995f
            }
        }
        val pauseReaderBackdropForAaDrag = interaction.suspendBackdropForAaDrag &&
            interaction.overlayState == ReaderOverlayState.Settings &&
            interaction.activeFootnote == null &&
            !interaction.footnoteMorphPresenting &&
            interaction.activeSelectionRange == null &&
            interaction.characterPopoverNote == null &&
            !ttsState.active &&
            !audiobookMorphing &&
            interaction.activeQuoteCardText == null
        val hasMiddleReaderGlassOverlay = interaction.overlayState != ReaderOverlayState.None ||
            interaction.activeFootnote != null ||
            interaction.footnoteMorphPresenting ||
            interaction.activeSelectionRange != null ||
            interaction.characterPopoverNote != null ||
            ttsState.active ||
            audiobookMorphing ||
            interaction.activeQuoteCardText != null
        val mangaScrollOverlayState = remember(book.id) { ReaderMangaScrollOverlayState() }
        val hasMangaScrollCornerGlass = !isCustomPageBook &&
            contentState.detectedImageBook &&
            !style.readingFlow.isPaged &&
            interaction.overlayState == ReaderOverlayState.None &&
            !isClosing
        val hasChapterPullGlass by remember(
            mangaScrollOverlayState,
            isCustomPageBook,
            book.format,
            style.readingFlow.isPaged,
            isClosing,
        ) {
            derivedStateOf {
                !isCustomPageBook &&
                    !isClosing &&
                    book.format == com.squartor.reader.model.BookFormat.webComic &&
                    !style.readingFlow.isPaged &&
                    kotlin.math.abs(mangaScrollOverlayState.elasticPullPxState.floatValue) > 2f
            }
        }
        var flowCrossfadeActive by remember(book.id) { mutableStateOf(false) }
        val flowInitRef = remember(book.id) { booleanArrayOf(false) }
        LaunchedEffect(style.readingFlow, style.verticalWriting) {
            if (!flowInitRef[0]) {
                flowInitRef[0] = true
            } else {
                flowCrossfadeActive = true
                delay(380L)
                flowCrossfadeActive = false
            }
        }
        val hasActiveReaderGlassOverlay = (hasMiddleReaderGlassOverlay ||
            interaction.chromeVisualVisible ||
            hasMangaScrollCornerGlass ||
            hasChapterPullGlass) && !pauseReaderBackdropForAaDrag
        // Keep .glassBackdrop(readerBackdrop) permanently mounted after first HUD/overlay activation
        // while realtime backdrop is enabled; hiding HUD only switches compositingStrategy back to Auto
        // to release FBO VRAM, eliminating Vitro coordinate/shader desync on 2nd/Nth HUD re-open.
        var readerBackdropEverActivated by remember(readerBackdrop) { mutableStateOf(false) }
        if (hasActiveReaderGlassOverlay && !readerBackdropEverActivated) {
            readerBackdropEverActivated = true
        }
        val persistentReaderBackdrop = if (
            (!isClosing || hasActiveReaderGlassOverlay) &&
            (readerBackdropEverActivated || hasActiveReaderGlassOverlay)
        ) {
            readerBackdrop
        } else {
            null
        }
        val activeReaderBackdrop = if (
            persistentReaderBackdrop != null &&
            hasActiveReaderGlassOverlay
        ) {
            persistentReaderBackdrop
        } else {
            null
        }
        val readerBackdropLayer = remember(readerBackdrop) {
            com.squartor.reader.extractVitroBackdropLayer(readerBackdrop)
        }
        val readerPageKyantBackdrop = com.squartor.reader.ui.glass.rememberGlassSceneLayerBackdropAdapter(
            sourceBackdrop = persistentReaderBackdrop,
            sourceCoordsProvider = { readerRootCoordsHolder[0] },
            fallbackBackgroundColor = readerPaper.background,
        )
        val labReaderPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale
        val readerPreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
            blurLevel = style.glassBlurLevel,
            liquidPreBlurScale = labReaderPreBlurScale,
        )
        val readerPreBlurFullResDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
            blurLevel = style.glassBlurLevel,
        )
        val labDeferReaderHudInit = com.squartor.reader.ui.glass.RenderPerfLabState.deferReaderHudInitUntilSettled
        var readerHudMountReady by remember(book.id) {
            mutableStateOf(!labDeferReaderHudInit || immersiveReady)
        }
        if (!readerHudMountReady &&
            (!labDeferReaderHudInit ||
                immersiveReady ||
                interaction.chromeVisualVisible ||
                hasActiveReaderGlassOverlay)
        ) {
            readerHudMountReady = true
        }
        val useReaderSharedPreBlur = readerHudMountReady &&
            readerPreBlurScale > 0f &&
            readerPreBlurFullResDp > 0.01f
        val readerPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
            enabled = useReaderSharedPreBlur,
        )
        val effectiveReaderGlassBackdrop = when {
            activeReaderBackdrop == null -> null
            useReaderSharedPreBlur && readerPreBlur.backdrop != null -> readerPreBlur.backdrop
            else -> activeReaderBackdrop
        }
        val effectiveReaderChromeBackdrop = if (useReaderSharedPreBlur && readerPreBlur.backdrop != null) {
            readerPreBlur.backdrop
        } else {
            readerBackdrop
        }
        val readerPreBlurredLayers = remember(useReaderSharedPreBlur, readerPreBlur) {
            if (useReaderSharedPreBlur && readerPreBlur.backdrop != null) {
                listOf(readerPreBlur.outputLayer)
            } else {
                emptyList()
            }
        }
        val readerPreBlurredHolders = remember(useReaderSharedPreBlur, readerPreBlur) {
            if (useReaderSharedPreBlur && readerPreBlur.backdrop != null) {
                listOf(readerPreBlur)
            } else {
                emptyList()
            }
        }
        val readerComposeDensity = androidx.compose.ui.platform.LocalDensity.current
        val readerLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        // Strictly idle-only HardwareBitmap promotion for static-page Reader pre-blur backdrop:
        // once Chrome/Sheets settle over a static page, sever Android 16 HWUI's per-frame BlurEffect
        // cascade so TOC/Aa morphing sheets & HUD run with 0 background Gaussian blur flushes!
        LaunchedEffect(
            useReaderSharedPreBlur,
            hasActiveReaderGlassOverlay,
            readerPreBlur.bakedLayerBakeTickState.intValue,
            immersiveReady,
            isClosing,
            flowCrossfadeActive,
        ) {
            if (!useReaderSharedPreBlur ||
                !hasActiveReaderGlassOverlay ||
                !immersiveReady ||
                isClosing ||
                flowCrossfadeActive ||
                readerPreBlur.bakedLayerHardwarePromoted
            ) {
                return@LaunchedEffect
            }
            delay(100L)
            fun stillIdleForReaderPreBlurPromote(): Boolean {
                val pageStatic = if (pdfReaderState != null) {
                    !pdfReaderState.pagerState.isScrollInProgress &&
                        !pdfReaderState.scrollListState.isScrollInProgress &&
                        !pdfReaderState.curlController.isCurling &&
                        pdfReaderState.zoomScale <= 1.02f
                } else if (fixedLayoutState != null) {
                    !fixedLayoutState.pagerState.isScrollInProgress &&
                        !fixedLayoutState.scrollListState.isScrollInProgress &&
                        !fixedLayoutState.curlController.isCurling
                } else {
                    !pagination.pagerState.isScrollInProgress &&
                        !pagination.scrollListState.isScrollInProgress &&
                        kotlin.math.abs(mangaScrollOverlayState.elasticPullPxState.floatValue) <= 2f
                }
                return hasActiveReaderGlassOverlay &&
                    immersiveReady &&
                    !isClosing &&
                    !flowCrossfadeActive &&
                    pageStatic &&
                    !readerPreBlur.bakedLayerHardwarePromoted
            }
            if (!com.squartor.reader.AppInteractionQuietGate.awaitQuietWhile(
                    stillValid = ::stillIdleForReaderPreBlurPromote,
                )
            ) {
                return@LaunchedEffect
            }
            IdleGpuPromoteGate.withLockYieldingFrame(
                stillIdle = ::stillIdleForReaderPreBlurPromote,
            ) {
                readerPreBlur.promoteBakedLayerToHardwareBitmap(
                    density = readerComposeDensity,
                    layoutDirection = readerLayoutDirection,
                ) { captured ->
                    captured.toPreUploadedHardwareOrSelf()
                }
            }
        }
        LaunchedEffect(hasActiveReaderGlassOverlay, useReaderSharedPreBlur) {
            if (!useReaderSharedPreBlur) {
                readerPreBlur.releaseOffscreen()
            } else if (!hasActiveReaderGlassOverlay) {
                delay(240L)
                readerPreBlur.releaseOffscreen()
            }
        }
        // Cache static reader page in an Offscreen texture while glass HUD/sheets or full-screen Audiobook morph are active so
        // Vitro controls & morphing shells sample the cached FBO instead of replaying StaticLayout 8x/frame.
        // Also publish effectiveReaderGlassBackdrop & isPaperDark synchronously to AudiobookHostBridge for live glass morph refraction.
        SideEffect {
            val layer = readerBackdropLayer
            if (layer != null) {
                val targetStrategy = if (activeReaderBackdrop != null && hasActiveReaderGlassOverlay) {
                    androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                } else {
                    androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                }
                if (layer.compositingStrategy != targetStrategy) {
                    layer.compositingStrategy = targetStrategy
                }
            }
            audiobookHost?.activeReaderBackdropState?.let { state ->
                if (state.value !== effectiveReaderGlassBackdrop) {
                    state.value = effectiveReaderGlassBackdrop
                }
            }
            audiobookHost?.activeReaderPaperDarkState?.let { state ->
                if (state.value != isPaperDark) {
                    state.value = isPaperDark
                }
            }
        }
        DisposableEffect(readerBackdropLayer, readerPreBlur, audiobookHost) {
            onDispose {
                readerPreBlur.releaseOffscreen()
                readerBackdropLayer?.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                audiobookHost?.activeReaderBackdropState?.value = null
            }
        }

        ReaderVolumeKeyBridgeEffect(
            style = style,
            isClosing = isClosing,
            isMangaRtlActive = if (isPdfBook) style.mangaRtlEnabled else pagination.isMangaRtlActive,
            mangaLoupeState = mangaLoupeState,
            interaction = interaction,
            pagination = pagination,
            fixedLayoutState = fixedLayoutState,
            pdfReaderState = pdfReaderState,
        )

        // 仅纳入真正会改变阅读底图画面的排版字段；排除 readerOverlayOpacity / tapToTurnPage / volumeKeyTurnPage /
        // mangaRtlEnabled / mangaEnhancePreset 等设置（28dp 磨砂背板下 1×/2× 线稿超分不可分辨），切换超分与拖动滑块均 0 次全屏高斯重烘焙！
        val readerPageVisualStyleSig = run {
            var h = style.fontSize.toBits().toLong()
            h = h * 31L + style.fontWeightValue.toLong()
            h = h * 31L + style.lineHeight.toBits().toLong()
            h = h * 31L + style.fontName.hashCode().toLong()
            h = h * 31L + (style.fontPath?.hashCode()?.toLong() ?: 0L)
            h = h * 31L + style.readingFlow.ordinal.toLong()
            h = h * 31L + style.pageMargin.toBits().toLong()
            h = h * 31L + style.verticalMargin.toBits().toLong()
            h = h * 31L + style.chineseScriptMode.hashCode().toLong()
            h = h * 31L + (if (style.verticalWriting) 1L else 0L)
            h = h * 31L + style.paragraphSpacing.toBits().toLong()
            h = h * 31L + style.letterSpacing.toBits().toLong()
            h
        }
        val readerGlassReadingStyle = remember(style) { style.toChromeGlassStyle() }
        val readerStaticPageSig = (((((book.id.hashCode().toLong() * 31L +
            (pdfReaderState?.currentPageIndex ?: fixedLayoutState?.displayChapterIndex ?: pagination.displayChapterIndex).toLong()) * 31L +
            (pdfReaderState?.currentPageIndex ?: fixedLayoutState?.currentSpineIndex ?: pagination.currentPageIndex).toLong()) * 31L +
            (if (isPaperDark) 1L else 0L)) * 31L +
            readerPaper.background.toArgb().toLong()) * 31L +
            readerPageVisualStyleSig) * 31L +
            (if (isCustomPageBook) 1L else 0L)

        val liveOverlayOpacityState = remember { androidx.compose.runtime.mutableFloatStateOf(Float.NaN) }
        CompositionLocalProvider(
            LocalGlassSurfaceDark provides isChromeDark,
            LocalVitroBackdrop provides effectiveReaderGlassBackdrop,
            com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides readerPreBlurredLayers,
            com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides readerPreBlurredHolders,
            LocalKyantBackdrop provides null,
            com.squartor.reader.ui.glass.LocalReaderPageKyantBackdrop provides readerPageKyantBackdrop,
            LocalReadingStyle provides readerGlassReadingStyle,
            LocalReaderMangaMode provides isMangaUiMode,
            LocalReaderFixedPageMode provides isFixedLayoutBook,
            LocalSuspendMangaEnhanceShader provides (!immersiveReady || isClosing),
            LocalLiveReaderOverlayOpacityState provides liveOverlayOpacityState,
        ) {
            if (pdfReaderState != null) {
                PdfReaderStageLayer(
                    book = book,
                    style = style,
                    readerPaper = readerPaper,
                    effectiveGlassPalette = pageAccentPalette,
                    isPaperDark = isPaperDark,
                    activeReaderBackdrop = persistentReaderBackdrop,
                    paperWipeState = null,
                    immersiveReady = immersiveReady,
                    isClosing = isClosing,
                    heroHiddenCoverSrc = heroHiddenCoverSrc,
                    onHeroCoverTargetChanged = latestOnHeroCoverTargetChanged,
                    clockText = clockText,
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = screenHeightPx,
                    navBarBottom = navBarBottom,
                    safeTop = safeTop,
                    safeBottom = safeBottom,
                    view = view,
                    interaction = interaction,
                    pdfState = pdfReaderState,
                    mangaLoupeState = mangaLoupeState,
                    readerRootCoordsHolder = readerRootCoordsHolder,
                    onFirstContentReady = onFirstContentReady,
                    onPostBackdropDraw = if (useReaderSharedPreBlur && hasActiveReaderGlassOverlay && persistentReaderBackdrop != null) {
                        { scope ->
                            with(scope) {
                                val readerPageStatic = !pdfReaderState.pagerState.isScrollInProgress &&
                                    !pdfReaderState.scrollListState.isScrollInProgress &&
                                    !pdfReaderState.curlController.isCurling &&
                                    pdfReaderState.zoomScale <= 1.02f &&
                                    immersiveReady &&
                                    !isClosing
                                if (hasMiddleReaderGlassOverlay || interaction.chromeVisualVisible) {
                                    readerPreBlur.bakeFrom(
                                        drawScope = this,
                                        sourceBackdrop = persistentReaderBackdrop,
                                        fullResBlurPx = readerPreBlurFullResDp.dp.toPx(),
                                        downsampleScale = readerPreBlurScale,
                                        sourceCoords = readerRootCoordsHolder[0],
                                        minBakeIntervalMs = if (readerPageStatic) 60_000L else 28L,
                                        contentSignature = if (readerPageStatic) readerStaticPageSig else Long.MIN_VALUE,
                                    )
                                } else {
                                    readerPreBlur.bakeDualBands(
                                        drawScope = this,
                                        sourceBackdrop = persistentReaderBackdrop,
                                        fullResBlurPx = readerPreBlurFullResDp.dp.toPx(),
                                        downsampleScale = readerPreBlurScale,
                                        topBandPx = 148.dp.toPx(),
                                        bottomBandPx = 196.dp.toPx(),
                                        sourceCoords = readerRootCoordsHolder[0],
                                        minBakeIntervalMs = if (readerPageStatic) 60_000L else 28L,
                                        heroPatchSignature = if (readerPageStatic) readerStaticPageSig else Long.MIN_VALUE,
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    },
                )
            } else if (fixedLayoutState != null) {
                FixedLayoutEpubStageLayer(
                    book = book,
                    style = style,
                    readerPaper = readerPaper,
                    effectiveGlassPalette = pageAccentPalette,
                    isPaperDark = isPaperDark,
                    activeReaderBackdrop = persistentReaderBackdrop,
                    paperWipeState = null,
                    immersiveReady = immersiveReady,
                    isClosing = isClosing,
                    heroHiddenCoverSrc = heroHiddenCoverSrc,
                    onHeroCoverTargetChanged = latestOnHeroCoverTargetChanged,
                    clockText = clockText,
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = screenHeightPx,
                    navBarBottom = navBarBottom,
                    safeTop = safeTop,
                    safeBottom = safeBottom,
                    density = density,
                    view = view,
                    interaction = interaction,
                    fxlState = fixedLayoutState,
                    onFirstContentReady = onFirstContentReady,
                    onPostBackdropDraw = if (useReaderSharedPreBlur && hasActiveReaderGlassOverlay && persistentReaderBackdrop != null) {
                        { scope ->
                            with(scope) {
                                val readerPageStatic = !fixedLayoutState.pagerState.isScrollInProgress &&
                                    !fixedLayoutState.scrollListState.isScrollInProgress &&
                                    !fixedLayoutState.curlController.isCurling
                                if (hasMiddleReaderGlassOverlay || interaction.chromeVisualVisible) {
                                    readerPreBlur.bakeFrom(
                                        drawScope = this,
                                        sourceBackdrop = persistentReaderBackdrop,
                                        fullResBlurPx = readerPreBlurFullResDp.dp.toPx(),
                                        downsampleScale = readerPreBlurScale,
                                        sourceCoords = readerRootCoordsHolder[0],
                                        minBakeIntervalMs = if (readerPageStatic) 60_000L else 28L,
                                        contentSignature = if (readerPageStatic) readerStaticPageSig else Long.MIN_VALUE,
                                    )
                                } else {
                                    readerPreBlur.bakeDualBands(
                                        drawScope = this,
                                        sourceBackdrop = persistentReaderBackdrop,
                                        fullResBlurPx = readerPreBlurFullResDp.dp.toPx(),
                                        downsampleScale = readerPreBlurScale,
                                        topBandPx = 148.dp.toPx(),
                                        bottomBandPx = 196.dp.toPx(),
                                        sourceCoords = readerRootCoordsHolder[0],
                                        minBakeIntervalMs = if (readerPageStatic) 60_000L else 28L,
                                        heroPatchSignature = if (readerPageStatic) readerStaticPageSig else Long.MIN_VALUE,
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    },
                )
            } else {
                // Layers 1, 1.3, 1.5, 2: Main reading viewport, gesture dispatch, Aa drag preview, Lens anchor & Paper footer
                ReaderViewportStageLayer(
                    book = book,
                    style = style,
                    readerPaper = readerPaper,
                    effectiveGlassPalette = pageAccentPalette,
                    isPaperDark = isPaperDark,
                    activeReaderBackdrop = persistentReaderBackdrop,
                    paperWipeState = null,
                    immersiveReady = immersiveReady,
                    isClosing = isClosing,
                    clockText = clockText,
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = screenHeightPx,
                    navBarBottom = navBarBottom,
                    safeBottom = safeBottom,
                    effectiveTopPadding = effectiveTopPadding,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    bottomMarginPx = bottomMarginPx,
                    contentWidthPx = contentWidthPx,
                    contentHeightPx = contentHeightPx,
                    density = density,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    footnoteAccentArgb = footnoteAccentArgb,
                    heroHiddenCoverSrc = heroHiddenCoverSrc,
                    contentState = contentState,
                    pagination = pagination,
                    interaction = interaction,
                    typographyDragStates = typographyDragStates,
                    mangaLoupeState = mangaLoupeState,
                    ttsState = ttsState,
                    readerRootCoordsHolder = readerRootCoordsHolder,
                    view = view,
                    loadImageBytes = loadImageBytes,
                    mangaScrollOverlayState = mangaScrollOverlayState,
                    onPostBackdropDraw = if (useReaderSharedPreBlur && hasActiveReaderGlassOverlay && persistentReaderBackdrop != null) {
                        { scope ->
                            with(scope) {
                                val pullActiveNow = kotlin.math.abs(mangaScrollOverlayState.elasticPullPxState.floatValue) > 2f
                                val readerPageStatic = !pagination.pagerState.isScrollInProgress &&
                                    !pagination.scrollListState.isScrollInProgress &&
                                    !pullActiveNow &&
                                    !flowCrossfadeActive
                                if (hasMiddleReaderGlassOverlay || interaction.chromeVisualVisible) {
                                    readerPreBlur.bakeFrom(
                                        drawScope = this,
                                        sourceBackdrop = persistentReaderBackdrop,
                                        fullResBlurPx = readerPreBlurFullResDp.dp.toPx(),
                                        downsampleScale = readerPreBlurScale,
                                        sourceCoords = readerRootCoordsHolder[0],
                                        minBakeIntervalMs = if (flowCrossfadeActive) 16L else if (readerPageStatic) 60_000L else 16L,
                                        contentSignature = if (readerPageStatic) readerStaticPageSig else Long.MIN_VALUE,
                                    )
                                } else {
                                    val isFooterOnlyGlass = !interaction.chromeVisualVisible
                                    readerPreBlur.bakeDualBands(
                                        drawScope = this,
                                        sourceBackdrop = persistentReaderBackdrop,
                                        fullResBlurPx = readerPreBlurFullResDp.dp.toPx(),
                                        downsampleScale = readerPreBlurScale,
                                        topBandPx = if (isFooterOnlyGlass) {
                                            if (pullActiveNow) 196.dp.toPx() else 8.dp.toPx()
                                        } else {
                                            148.dp.toPx()
                                        },
                                        bottomBandPx = if (isFooterOnlyGlass) {
                                            if (pullActiveNow) 176.dp.toPx() else 56.dp.toPx()
                                        } else {
                                            196.dp.toPx()
                                        },
                                        sourceCoords = readerRootCoordsHolder[0],
                                        minBakeIntervalMs = if (readerPageStatic) 60_000L else 16L,
                                        heroPatchSignature = if (readerPageStatic) readerStaticPageSig else Long.MIN_VALUE,
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    },
                )
            }

            // Layer 1.9: Liquid Glass Manga Magnifier Loupe Overlay (tracks long-press drag above finger)
            if (isMangaUiMode && style.mangaLoupeEnabled) {
                MangaLoupeLensOverlay(
                    state = mangaLoupeState,
                    paperBackground = readerPaper.background,
                    isDarkSurface = isPaperDark,
                    accentColor = pageAccentPalette.accentText,
                    topSafeInset = safeTop,
                )
            }

            // Layers 3-7: Chrome HUD, 2-row Liquid Glass Dock, TOC, Aa Settings, Search, Gallery, BookInfo, TTS Mini Capsule
            if (readerHudMountReady) {
                ReaderChromeMountHost(
                    book = book,
                    style = style,
                    globalStyle = globalStyle,
                    baseEffectiveStyle = baseEffectiveStyle,
                    bookOverride = bookOverride,
                    importedFonts = importedFonts,
                    palette = palette,
                    effectiveGlassPalette = effectiveGlassPalette,
                    readerPaper = readerPaper,
                    glass = glass,
                    isPaperDark = isChromeDark,
                    chromeDarkFraction = chromeDarkFraction,
                    readerBackdrop = effectiveReaderChromeBackdrop,
                    readerRootCoordsHolder = readerRootCoordsHolder,
                    safeTop = safeTop,
                    dockBottomDp = dockBottomDp,
                    maxWidth = maxWidth,
                    maxHeight = maxHeight,
                    screenWidthPx = screenWidthPx,
                    topMarginPx = topMarginPx,
                    contentHeightPx = contentHeightPx,
                    density = density,
                    textArgb = textArgb,
                    footnoteAccentArgb = footnoteAccentArgb,
                    immersiveReady = immersiveReady,
                    totalReadSeconds = totalReadSeconds,
                    view = view,
                    contentState = contentState,
                    pagination = pagination,
                    interaction = interaction,
                    typographyDragStates = typographyDragStates,
                    ttsState = ttsState,
                    audiobookHost = audiobookHost,
                    localTtsController = localTtsController,
                    audiobookPlayerExpanded = audiobookPlayerExpanded,
                    audiobookSourceCapsuleAlphaState = audiobookSourceCapsuleAlphaState,
                    loadChapterBlocks = loadChapterBlocks,
                    onBack = onBack,
                    onToggleCurrentPageBookmark = { toggleCurrentPageBookmark() },
                    onRemoveBookmark = onRemoveBookmark,
                    onRenameBookmark = onRenameBookmark,
                    onUpdateStyle = onUpdateStyle,
                    onImportFontClick = onImportFontClick,
                    onEnableBookOverride = onEnableBookOverride?.let { cb ->
                        { cb(sessionGlobalBaseline) }
                    },
                    onUpdateBookOverride = onUpdateBookOverride,
                    onResetBookOverride = onResetBookOverride?.let { cb ->
                        {
                            sessionGlobalBaseline = globalStyle
                            cb()
                        }
                    },
                    onPromoteBookOverrideToGlobal = onPromoteBookOverrideToGlobal?.let { cb ->
                        {
                            sessionGlobalBaseline = globalStyle.applyOverrideForMedia(
                                override = bookOverride,
                                isManga = isMangaUiMode,
                            )
                            cb()
                        }
                    },
                    onJumpToSearchHit = { hit, idx, close -> jumpToSearchHit(hit, idx, close) },
                    onStepSearchHit = { delta -> stepSearchHit(delta) },
                    onLocateImageInText = { item -> locateImageInText(item) },
                    onUpdateBookRatingAndFavorite = onUpdateBookRatingAndFavorite,
                    onOpenSeries = onOpenSeries,
                    onEditBookInfo = onEditBookInfo ?: if (onUpdateBookMeta != null) ({ showEditBookMetaSheet = true }) else null,
                    onRestartReading = onRestartReading,
                    onShareExcerpt = { shareCurrentExcerpt() },
                    onDeleteAnnotation = { id -> deleteAnnotationById(id) },
                    hasExportAnnotationsMarkdown = onExportAnnotationsMarkdown != null,
                    onExportMarkdownShare = { exportAnnotationsMarkdownShare() },
                    onStartOrToggleTts = { startOrToggleTts() },
                    onOpenListenFromStrip = { rect -> openListenPageFromStrip(rect) },
                    onCycleTtsSpeed = { cycleTtsSpeed() },
                    fixedLayoutState = fixedLayoutState,
                    pdfReaderState = pdfReaderState,
                )
            }

            // Layer 7.8: Text Selection / Highlights / Offline Dictionary
            ReaderRecapAndSelectionOverlays(
                book = book,
                context = context,
                view = view,
                style = style,
                readerPaper = readerPaper,
                effectiveGlassPalette = effectiveGlassPalette,
                glass = glass,
                activeReaderBackdrop = activeReaderBackdrop,
                detectedImageBook = detectedImageBook,
                safeTop = safeTop,
                safeBottom = safeBottom,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
                pagination = pagination,
                interaction = interaction,
                onSaveOrUpdateAnnotation = { range, quote, annStyle, colorArgb, noteText, preserveExistingNote ->
                    saveOrUpdateAnnotation(range, quote, annStyle, colorArgb, noteText, preserveExistingNote)
                },
                onDeleteAnnotation = { id -> deleteAnnotationById(id) },
                onUpdateColorSemantic = onUpdateColorSemantic,
                onSaveOrUpdateCharacter = { name, note, colorArgb -> saveOrUpdateCharacter(name, note, colorArgb) },
                onDeleteCharacter = { id -> deleteCharacterById(id) },
                onStartTtsFromOffset = { ch, off -> startTtsFromOffset(ch, off) },
            )

            // Layers 7.9, 8 & 9: Quote Card Preview, EPUB Footnote Popup & Fullscreen Shared-Bounds Image Viewer
            ReaderModalPreviewOverlays(
                book = book,
                displayChapterTitle = pagination.displayChapterTitle,
                style = style,
                readerPaper = readerPaper,
                effectiveGlassPalette = effectiveGlassPalette,
                glass = glass,
                isPaperDark = isPaperDark,
                footnoteAccentArgb = footnoteAccentArgb,
                readerBackdrop = readerBackdrop,
                activeReaderBackdrop = activeReaderBackdrop,
                readerRootCoordsHolder = readerRootCoordsHolder,
                safeTop = safeTop,
                safeBottom = safeBottom,
                view = view,
                interaction = interaction,
                loadImageBytes = loadImageBytes,
                onSaveImageToGallery = onSaveImageToGallery,
                onLocateImageInText = { item -> locateImageInText(item) },
            )

            // Unified Apple iOS 26 Book Metadata Edit Bottom Sheet (triggered from Reader Book Info top-right pencil)
            // Pass backdrop = null so the sheet sits smoothly over ReaderBookInfoSheet without punching through to the underlying page
            com.squartor.reader.ui.screens.BookMetaEditBottomSheet(
                visible = showEditBookMetaSheet,
                book = book,
                palette = effectiveGlassPalette,
                backdrop = null,
                zIndex = 92f,
                onDismiss = { showEditBookMetaSheet = false },
                onSave = { id, title, author, coverFile ->
                    onUpdateBookMeta?.invoke(id, title, author, coverFile)
                    showEditBookMetaSheet = false
                },
            )
        }
    }
}
