package com.squartor.reader.ui.reader

import android.content.Context
import android.content.Intent
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp
import com.squartor.reader.data.BookSearchAndGalleryEngine
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.ReaderDictionaryEngine
import com.squartor.reader.data.ReaderTtsController
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.BookSearchHit
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.DictionaryLookupResult
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Raw [MutableState] holders for 144Hz `Aa` slider drag typography preview.
 * Held as non-delegated state refs so parent composables NEVER subscribe to per-frame drag updates;
 * only the leaf [ReaderTypographyPreviewOverlaySlot] reads `.value`.
 */
@Stable
internal class ReaderTypographyDragStates {
    val dragDraftState: MutableState<ReaderTypographyDragDraft?> = mutableStateOf(null)
    val pendingCommitDraftState: MutableState<ReaderTypographyDragDraft?> = mutableStateOf(null)
    val pendingTargetSigState: MutableState<String?> = mutableStateOf(null)
    val frozenSnapshotPageState: MutableState<ComposedPage?> = mutableStateOf(null)

    fun clearAll() {
        dragDraftState.value = null
        pendingCommitDraftState.value = null
        pendingTargetSigState.value = null
        frozenSnapshotPageState.value = null
    }
}

@Composable
internal fun rememberReaderTypographyDragStates(bookId: String): ReaderTypographyDragStates =
    remember(bookId) { ReaderTypographyDragStates() }

/**
 * Per-book interaction & overlay state holder allocated once per [bookId] so child recomposition
 * scopes (`ReaderViewportStageLayer`, `ReaderChromeMountHost`, `ReaderRecapAndSelectionOverlays`,
 * `ReaderModalPreviewOverlays`) only subscribe to the specific properties they read.
 */
@Stable
internal class ReaderInteractionState {
    var lensPreviewBaselineStyle by mutableStateOf<ReadingStyle?>(null)
    var lensModeActive by mutableStateOf(false)
    var suspendBackdropForAaDrag by mutableStateOf(false)
    var typographyPreviewActive by mutableStateOf(false)
    var chromeVisualVisible by mutableStateOf(false)

    var overlayState by mutableStateOf(ReaderOverlayState.None)
    var tocShowsBookmarks by mutableStateOf(false)
    var bookmarkPulseSeq by mutableIntStateOf(0)
    var activeImageViewer by mutableStateOf<ReaderImageViewerState?>(null)
    var isImageViewerClosing by mutableStateOf(false)
    var activeFootnote by mutableStateOf<ReaderFootnoteState?>(null)
    var footnoteMorphPresenting by mutableStateOf(false)
    var lastFootnoteAnchorRect by mutableStateOf<Rect?>(null)

    var searchQuery by mutableStateOf("")
    var searchHits by mutableStateOf<List<BookSearchHit>>(emptyList())
    var isSearching by mutableStateOf(false)
    var searchedChapters by mutableIntStateOf(0)
    var activeSearchHitIndex by mutableIntStateOf(-1)
    var searchHighlightState by mutableStateOf<ReaderSearchHighlightState?>(null)
    var searchHighlightSeq by mutableIntStateOf(0)

    var extendedMeta by mutableStateOf<BookExtendedMeta?>(null)
    var bookImages by mutableStateOf<List<BookImageItem>?>(null)
    var isLoadingBookImages by mutableStateOf(false)
    var imagePulseState by mutableStateOf<ReaderImagePulseState?>(null)
    var imagePulseSeq by mutableIntStateOf(0)

    var bookAnnotations by mutableStateOf<List<ReaderAnnotation>>(emptyList())
    var bookCharacterNotes by mutableStateOf<List<CharacterNote>>(emptyList())
    var colorSemantics by mutableStateOf<Map<Int, String>>(emptyMap())

    var activeSelectionRange by mutableStateOf<IntRange?>(null)
    var activeSelectionChapterIndex by mutableIntStateOf(-1)
    var selectionBloomOrigin by mutableStateOf<Offset?>(null)
    val selectionBloomAnim = Animatable(1f)
    var isSelectionDraggingHandle by mutableStateOf(false)
    var selectionDragAnchorChar by mutableIntStateOf(-1)
    var isSelectionDismissing by mutableStateOf(false)
    var selectionInitialMode by mutableStateOf(SelectionPanelMode.CompactBar)
    var editingAnnotation by mutableStateOf<ReaderAnnotation?>(null)
    var lastHighlightStyle by mutableStateOf(AnnotationStyle.highlight)
    var lastHighlightColorArgb by mutableIntStateOf(SquartorHighlightPalette.first().argb)
    var editingCharacterNote by mutableStateOf<CharacterNote?>(null)
    var characterPopoverRect by mutableStateOf<Rect?>(null)
    var characterPopoverNote by mutableStateOf<CharacterNote?>(null)
    var dictionaryResult by mutableStateOf<DictionaryLookupResult?>(null)
    var isLoadingDictionary by mutableStateOf(false)
    var activeQuoteCardText by mutableStateOf<String?>(null)
    var recapDismissed by mutableStateOf(false)

    val isSideOverlayOpen: Boolean
        get() = overlayState == ReaderOverlayState.Toc ||
            overlayState == ReaderOverlayState.Settings ||
            overlayState == ReaderOverlayState.PageWheel ||
            overlayState == ReaderOverlayState.Search ||
            overlayState == ReaderOverlayState.ImagesGallery ||
            overlayState == ReaderOverlayState.BookInfo ||
            overlayState == ReaderOverlayState.TtsSettings

    fun dismissSelectionImmediate() {
        activeSelectionRange = null
        activeSelectionChapterIndex = -1
        selectionBloomOrigin = null
        isSelectionDraggingHandle = false
        selectionDragAnchorChar = -1
        isSelectionDismissing = false
        editingAnnotation = null
        editingCharacterNote = null
        characterPopoverNote = null
        characterPopoverRect = null
        dictionaryResult = null
        isLoadingDictionary = false
        selectionInitialMode = SelectionPanelMode.CompactBar
    }

    fun requestDismissSelection() {
        if ((activeSelectionRange != null || characterPopoverNote != null) && !isSelectionDismissing) {
            isSelectionDismissing = true
        }
    }

    fun openImageViewer(src: String, sourceBounds: Rect?) {
        activeFootnote = null
        if (overlayState != ReaderOverlayState.None) {
            overlayState = ReaderOverlayState.None
        }
        isImageViewerClosing = false
        activeImageViewer = ReaderImageViewerState(src = src, sourceBounds = sourceBounds)
    }

    fun openGalleryImageViewer(item: BookImageItem, index: Int, sourceBounds: Rect?) {
        activeFootnote = null
        isImageViewerClosing = false
        activeImageViewer = ReaderImageViewerState(
            src = item.imageSrc,
            sourceBounds = sourceBounds,
            galleryImages = bookImages.orEmpty(),
            initialGalleryIndex = index,
        )
    }

    fun handleSelectionHandleDrag(
        isStartHandle: Boolean,
        dragOffsetInPage: Offset,
        pageObj: ComposedPage?,
        horizontalMarginPx: Int,
        topMarginPx: Int,
        bodyPaint: TextPaint,
        titlePaint: TextPaint,
        view: View,
    ) {
        val curRange = activeSelectionRange
        if (curRange != null && pageObj != null) {
            if (!isSelectionDraggingHandle || selectionDragAnchorChar < 0) {
                selectionDragAnchorChar = if (isStartHandle) curRange.last else curRange.first
            }
            isSelectionDraggingHandle = true
            val anchor = selectionDragAnchorChar
            val hit = NativeStaticLayoutPager.hitTestLogicalCharOffset(
                page = pageObj,
                touchX = dragOffsetInPage.x,
                touchY = dragOffsetInPage.y,
                horizontalMarginPx = horizontalMarginPx.toFloat(),
                topMarginPx = topMarginPx.toFloat(),
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
            )
            if (hit != null) {
                val target = hit.logicalCharOffset
                val nextRange = if (target <= anchor) target..anchor else anchor..target
                if (nextRange != curRange) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    activeSelectionRange = nextRange
                }
            }
        }
    }

    fun endSelectionHandleDrag() {
        isSelectionDraggingHandle = false
        selectionDragAnchorChar = -1
    }
}

@Composable
internal fun rememberReaderInteractionState(bookId: String): ReaderInteractionState =
    remember(bookId) { ReaderInteractionState() }

/**
 * Isolated background data & overlay lifecycle effects (annotations/characters/semantics load,
 * streaming full-book search, lazy extended metadata & gallery image scan, and auto-dismiss
 * observers). Hosted in its own composable scope so typing in Search or scanning book metadata
 * never triggers recompositions of `ReaderScreen` or `ReaderViewportStageLayer`.
 */
@Composable
internal fun ReaderBookDataEffects(
    book: BookEntry,
    chapterCount: Int,
    detectedImageBook: Boolean,
    displayChapterIndex: Int,
    currentPageIndex: Int,
    interaction: ReaderInteractionState,
    loadBookAnnotations: () -> List<ReaderAnnotation>,
    loadCharacterNotes: () -> List<CharacterNote>,
    loadColorSemantics: () -> Map<Int, String>,
    onCacheBookExtendedMeta: (BookExtendedMeta) -> Unit,
) {
    val latestLoadAnnotations by rememberUpdatedState(loadBookAnnotations)
    val latestLoadCharacters by rememberUpdatedState(loadCharacterNotes)
    val latestLoadSemantics by rememberUpdatedState(loadColorSemantics)
    val latestOnCacheBookExtendedMeta by rememberUpdatedState(onCacheBookExtendedMeta)

    LaunchedEffect(book.id) {
        val loaded = withContext(Dispatchers.IO) {
            Triple(
                runCatching { latestLoadAnnotations() }.getOrDefault(emptyList()),
                runCatching { latestLoadCharacters() }.getOrDefault(emptyList()),
                runCatching { latestLoadSemantics() }.getOrDefault(emptyMap()),
            )
        }
        interaction.bookAnnotations = loaded.first
        interaction.bookCharacterNotes = loaded.second
        interaction.colorSemantics = loaded.third
    }

    LaunchedEffect(book.id, interaction.searchQuery) {
        val trimmed = interaction.searchQuery.trim()
        if (trimmed.isEmpty()) {
            interaction.searchHits = emptyList()
            interaction.isSearching = false
            interaction.searchedChapters = 0
            interaction.activeSearchHitIndex = -1
            return@LaunchedEffect
        }
        interaction.isSearching = true
        interaction.searchedChapters = 0
        interaction.activeSearchHitIndex = -1
        delay(180L)
        try {
            BookSearchAndGalleryEngine.searchBookFlow(book, trimmed).collect { streamedHits ->
                interaction.searchHits = streamedHits
                val latestCh = streamedHits.lastOrNull()?.chapterIndex ?: -1
                if (latestCh >= 0) {
                    interaction.searchedChapters = (latestCh + 1).coerceIn(interaction.searchedChapters, chapterCount)
                }
            }
            interaction.searchedChapters = chapterCount
        } finally {
            interaction.isSearching = false
        }
    }

    LaunchedEffect(book.id, interaction.overlayState == ReaderOverlayState.BookInfo) {
        if (interaction.overlayState == ReaderOverlayState.BookInfo && interaction.extendedMeta == null) {
            val loaded = withContext(Dispatchers.IO) {
                BookSearchAndGalleryEngine.extractExtendedMeta(book)
            }
            interaction.extendedMeta = loaded
            latestOnCacheBookExtendedMeta(loaded)
        }
    }

    LaunchedEffect(book.id, interaction.overlayState, detectedImageBook) {
        val needsGalleryScan = interaction.overlayState == ReaderOverlayState.ImagesGallery ||
            (interaction.overlayState == ReaderOverlayState.Toc && detectedImageBook)
        if (needsGalleryScan && interaction.bookImages == null && !interaction.isLoadingBookImages) {
            interaction.isLoadingBookImages = true
            try {
                val finalImages = withContext(Dispatchers.IO) {
                    BookSearchAndGalleryEngine.streamBookImages(book) { partial ->
                        withContext(Dispatchers.Main) {
                            interaction.bookImages = partial
                        }
                    }
                }
                interaction.bookImages = finalImages
            } finally {
                interaction.isLoadingBookImages = false
            }
        }
    }

    LaunchedEffect(interaction.overlayState) {
        if (interaction.overlayState != ReaderOverlayState.Settings && interaction.typographyPreviewActive) {
            interaction.typographyPreviewActive = false
        }
    }

    // Auto-dissolve 3-day Recap Card and dismiss selection/character popover on any page/chapter change or overlay open
    val initialRecapPageKey = remember(book.id) { displayChapterIndex to currentPageIndex }
    LaunchedEffect(displayChapterIndex, currentPageIndex, interaction.overlayState) {
        if ((displayChapterIndex to currentPageIndex) != initialRecapPageKey ||
            interaction.overlayState != ReaderOverlayState.None
        ) {
            interaction.recapDismissed = true
        }
        if (interaction.activeSelectionRange != null &&
            (interaction.activeSelectionChapterIndex != displayChapterIndex ||
                interaction.overlayState != ReaderOverlayState.None)
        ) {
            interaction.dismissSelectionImmediate()
        }
        if (interaction.overlayState != ReaderOverlayState.None) {
            interaction.characterPopoverRect = null
            interaction.characterPopoverNote = null
        }
    }
}

/**
 * Isolated recomposition host for `ReaderOverlayChromeHost` (Top bar, Bottom 2-row Liquid Glass
 * Dock, TOC, Aa Settings, Search, Images Gallery, Book Info, Page Wheel, TTS Settings & Mini Capsule).
 * Preserves display-only snapshot freezing while Chrome & TTS are hidden and stabilizes all Chrome
 * callbacks via [ReaderChromeCallbacksHolder].
 */
@Composable
internal fun BoxScope.ReaderChromeMountHost(
    book: BookEntry,
    style: ReadingStyle,
    globalStyle: ReadingStyle,
    baseEffectiveStyle: ReadingStyle,
    bookOverride: BookReadingOverride?,
    importedFonts: List<ImportedFont>,
    palette: AppPalette,
    effectiveGlassPalette: AppPalette,
    readerPaper: ReaderPalette,
    glass: ReaderGlassColors,
    isPaperDark: Boolean,
    chromeDarkFraction: Float = if (isPaperDark) 1f else 0f,
    readerBackdrop: GlassSceneBackdrop,
    readerRootCoordsHolder: Array<LayoutCoordinates?>,
    safeTop: Dp,
    dockBottomDp: Dp,
    maxWidth: Dp,
    maxHeight: Dp,
    screenWidthPx: Int,
    topMarginPx: Int,
    contentHeightPx: Int,
    density: Float,
    textArgb: Int,
    footnoteAccentArgb: Int,
    immersiveReady: Boolean,
    totalReadSeconds: Long,
    view: View,
    contentState: ReaderBookContentState,
    pagination: ReaderPaginationRuntime,
    interaction: ReaderInteractionState,
    typographyDragStates: ReaderTypographyDragStates,
    ttsState: TtsPlaybackState,
    audiobookHost: AudiobookHostBridge?,
    localTtsController: ReaderTtsController?,
    audiobookPlayerExpanded: Boolean,
    audiobookSourceCapsuleAlphaState: State<Float>?,
    loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    onBack: () -> Unit,
    onToggleCurrentPageBookmark: () -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onRenameBookmark: (String, String?) -> Unit,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onImportFontClick: (() -> Unit)?,
    onEnableBookOverride: (() -> Unit)?,
    onUpdateBookOverride: (((BookReadingOverride) -> BookReadingOverride) -> Unit)?,
    onResetBookOverride: (() -> Unit)?,
    onPromoteBookOverrideToGlobal: (() -> Unit)?,
    onJumpToSearchHit: (BookSearchHit, Int, Boolean) -> Unit,
    onStepSearchHit: (Int) -> Unit,
    onLocateImageInText: (BookImageItem) -> Unit,
    onUpdateBookRatingAndFavorite: (Float?, Boolean?) -> Unit,
    onOpenSeries: (() -> Unit)?,
    onEditBookInfo: (() -> Unit)?,
    onRestartReading: (() -> Unit)? = null,
    onShareExcerpt: () -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    hasExportAnnotationsMarkdown: Boolean,
    onExportMarkdownShare: () -> Unit,
    onStartOrToggleTts: () -> Unit,
    onOpenListenFromStrip: (Rect?) -> Unit,
    onCycleTtsSpeed: () -> Unit,
    fixedLayoutState: FixedLayoutReaderState? = null,
    pdfReaderState: PdfReaderState? = null,
) {
    // Truly lazy Reader Chrome mount: defer the entire 1,000-line HUD/Dock/Sheets tree until the user
    // actually taps to reveal Chrome OR TTS/Audiobook is active (eliminating the 24.8ms post-Hero-settle
    // composition stall while keeping full spring slide-in animation via MutableTransitionState!).
    val chromeNeededNow = interaction.overlayState != ReaderOverlayState.None ||
        ttsState.active ||
        audiobookPlayerExpanded
    var chromeMounted by remember(book.id) { mutableStateOf(chromeNeededNow) }
    if (!chromeMounted && chromeNeededNow) {
        chromeMounted = true
    }
    if (!chromeMounted) {
        return
    }

    val detectedImageBook = contentState.detectedImageBook
    val activeChineseScriptMode = contentState.activeChineseScriptMode

    // Freeze display-only chapter/page/progress/read-time/progress-only BookEntry churn while HUD & TTS
    // are completely hidden, and stabilize all Chrome callbacks via a single SideEffect-updated holder so
    // fullscreen page flips, stats ticks, and 144Hz scrolling trigger ZERO recompositions of ReaderOverlayChromeHost!
    val latestAudiobookPlayerExpanded = rememberUpdatedState(audiobookPlayerExpanded)
    val audiobookSourceCapsuleAlphaProvider = remember(audiobookSourceCapsuleAlphaState) {
        {
            audiobookSourceCapsuleAlphaState?.value ?: if (latestAudiobookPlayerExpanded.value) 0f else 1f
        }
    }
    val chromeLiveSyncActive = interaction.overlayState != ReaderOverlayState.None ||
        interaction.chromeVisualVisible ||
        ttsState.active ||
        audiobookPlayerExpanded
    val chromeDisplaySnapshot = remember(book.id) {
        val initChPages = pagination.chapterPagesMap[pagination.displayChapterIndex]
        val initHasBookmark = if (book.bookmarks.isEmpty()) {
            false
        } else {
            findBookmarkMatchingPage(
                bookmarks = book.bookmarks,
                chapterIndex = pagination.displayChapterIndex,
                pageIndex = pagination.currentPageIndex,
                page = initChPages?.getOrNull(pagination.currentPageIndex),
                chapterPages = initChPages,
            ) != null
        }
        ReaderChromeDisplaySnapshot(
            book = book,
            displayChapterIndex = pagination.displayChapterIndex,
            displayChapterTitle = pagination.displayChapterTitle,
            currentPageIndex = pagination.currentPageIndex,
            pageCount = pagination.pageCount,
            overallProgress = pagination.overallProgress,
            hasBookmarkHere = initHasBookmark,
            returnToPositionLabel = pagination.returnToPositionLabel,
            totalReadSeconds = totalReadSeconds,
        )
    }
    val bookMetadataChangedForChrome = chromeDisplaySnapshot.book.id != book.id ||
        chromeDisplaySnapshot.book.bookmarks != book.bookmarks ||
        chromeDisplaySnapshot.book.readingOverride != book.readingOverride ||
        chromeDisplaySnapshot.book.title != book.title ||
        chromeDisplaySnapshot.book.rating != book.rating ||
        chromeDisplaySnapshot.book.isFavorite != book.isFavorite ||
        chromeDisplaySnapshot.book.chapters !== book.chapters
    if (chromeLiveSyncActive || bookMetadataChangedForChrome) {
        chromeDisplaySnapshot.book = book
    }
    if (chromeLiveSyncActive) {
        if (pdfReaderState != null) {
            val pdfPg = pdfReaderState.currentPageIndex
            chromeDisplaySnapshot.displayChapterIndex = pdfPg
            chromeDisplaySnapshot.displayChapterTitle = pdfReaderState.displayPageTitle
            chromeDisplaySnapshot.currentPageIndex = pdfPg
            chromeDisplaySnapshot.pageCount = pdfReaderState.totalPages
            chromeDisplaySnapshot.overallProgress = pdfReaderState.overallProgress
            chromeDisplaySnapshot.hasBookmarkHere = book.bookmarks.any { it.chapterIndex == pdfPg }
            chromeDisplaySnapshot.returnToPositionLabel = null
            chromeDisplaySnapshot.totalReadSeconds = totalReadSeconds
        } else if (fixedLayoutState != null) {
            val (fxlCh, fxlPgInCh, _) = fixedLayoutState.mappedChapterTuple
            chromeDisplaySnapshot.displayChapterIndex = fxlCh
            chromeDisplaySnapshot.displayChapterTitle = fixedLayoutState.displayPageTitle
            chromeDisplaySnapshot.currentPageIndex = fixedLayoutState.currentSpineIndex
            chromeDisplaySnapshot.pageCount = fixedLayoutState.totalPages
            chromeDisplaySnapshot.overallProgress = fixedLayoutState.overallProgress
            chromeDisplaySnapshot.hasBookmarkHere = book.bookmarks.any { it.chapterIndex == fxlCh && it.page == fxlPgInCh }
            chromeDisplaySnapshot.returnToPositionLabel = null
            chromeDisplaySnapshot.totalReadSeconds = totalReadSeconds
        } else {
            val chPages = pagination.chapterPagesMap[pagination.displayChapterIndex]
            val hasBookmarkNow = if (book.bookmarks.isEmpty()) {
                false
            } else {
                findBookmarkMatchingPage(
                    bookmarks = book.bookmarks,
                    chapterIndex = pagination.displayChapterIndex,
                    pageIndex = pagination.currentPageIndex,
                    page = chPages?.getOrNull(pagination.currentPageIndex),
                    chapterPages = chPages,
                ) != null
            }
            chromeDisplaySnapshot.displayChapterIndex = pagination.displayChapterIndex
            chromeDisplaySnapshot.displayChapterTitle = pagination.displayChapterTitle
            chromeDisplaySnapshot.currentPageIndex = pagination.currentPageIndex
            chromeDisplaySnapshot.pageCount = pagination.pageCount
            chromeDisplaySnapshot.overallProgress = pagination.overallProgress
            chromeDisplaySnapshot.hasBookmarkHere = hasBookmarkNow
            chromeDisplaySnapshot.returnToPositionLabel = pagination.returnToPositionLabel
            chromeDisplaySnapshot.totalReadSeconds = totalReadSeconds
        }
    }

    val chromeCallbacks = remember { ReaderChromeCallbacksHolder() }
    SideEffect {
        chromeCallbacks.onOverlayStateChange = { interaction.overlayState = it }
        chromeCallbacks.onTocShowsBookmarksChange = { interaction.tocShowsBookmarks = it }
        chromeCallbacks.onToggleCurrentPageBookmark = { onToggleCurrentPageBookmark() }
        chromeCallbacks.onRequestExternalJump = { ch, pg ->
            if (pdfReaderState != null) {
                pdfReaderState.jumpToPage(ch, animated = false)
            } else if (fixedLayoutState != null) {
                fixedLayoutState.jumpToChapter(ch, pg)
            } else {
                pagination.recordJumpOriginIfNeeded()
                contentState.requestExternalJump(ch, pg)
            }
        }
        chromeCallbacks.onSelectBookmark = { bm ->
            if (pdfReaderState != null) {
                pdfReaderState.jumpToPage(bm.chapterIndex, animated = false)
            } else if (fixedLayoutState != null) {
                fixedLayoutState.jumpToChapter(bm.chapterIndex, bm.page)
            } else {
                pagination.jumpToBookmark(bm)
            }
        }
        chromeCallbacks.onResetBookOverride = onResetBookOverride?.let { resetCb ->
            {
                typographyDragStates.clearAll()
                resetCb()
            }
        }
        chromeCallbacks.onPromoteBookOverrideToGlobal = onPromoteBookOverrideToGlobal?.let { promoteCb ->
            {
                typographyDragStates.clearAll()
                promoteCb()
            }
        }
        chromeCallbacks.onTypographyPreviewActiveChange = { interaction.typographyPreviewActive = it }
        chromeCallbacks.onTypographyDragDraftChanged = { draft ->
            if (draft != null) {
                if (typographyDragStates.frozenSnapshotPageState.value == null) {
                    typographyDragStates.frozenSnapshotPageState.value = pagination.currentActivePageObj
                }
                typographyDragStates.pendingCommitDraftState.value = null
                typographyDragStates.pendingTargetSigState.value = null
                typographyDragStates.dragDraftState.value = draft
            } else {
                typographyDragStates.dragDraftState.value = null
                if (typographyDragStates.pendingCommitDraftState.value == null) {
                    typographyDragStates.frozenSnapshotPageState.value = null
                }
            }
        }
        chromeCallbacks.onTypographyDragCommit = { committedDraft ->
            val committedStyle = committedDraft.snappedToCommittedStyle(baseEffectiveStyle)
            val committedHPadPx = resolveReaderHorizontalMarginPx(
                pageMarginDp = committedStyle.pageMargin.coerceIn(0f, 52f),
                density = density,
                isMangaMode = detectedImageBook,
            )
            val committedContentWidthPx = (screenWidthPx - committedHPadPx * 2).coerceAtLeast(120)
            val expectedRawBaseSig = ReaderPreloadCache.buildPaginationSignature(
                bookId = book.id,
                style = committedStyle,
                topMarginPx = topMarginPx,
                contentWidthPx = committedContentWidthPx,
                contentHeightPx = contentHeightPx,
                textArgb = textArgb,
            )
            val expectedBaseSig = if (activeChineseScriptMode == ChineseScriptConversionMode.Original) {
                expectedRawBaseSig
            } else {
                "$expectedRawBaseSig|${activeChineseScriptMode.storageKey}"
            }
            val expectedTargetSig = "$expectedBaseSig#${pagination.currentChapterImgVer}#$footnoteAccentArgb"
            if (typographyDragStates.frozenSnapshotPageState.value == null) {
                typographyDragStates.frozenSnapshotPageState.value = pagination.currentActivePageObj
            }
            typographyDragStates.dragDraftState.value = null
            typographyDragStates.pendingTargetSigState.value = expectedTargetSig
            typographyDragStates.pendingCommitDraftState.value = committedDraft
        }
        chromeCallbacks.onOverlayVisualVisibleChanged = { interaction.chromeVisualVisible = it }
        chromeCallbacks.onLensModeChanged = { interaction.lensModeActive = it }
        chromeCallbacks.onSettingsBackdropSuspendChanged = { interaction.suspendBackdropForAaDrag = it }
        chromeCallbacks.onLensPreviewBaselineChanged = { interaction.lensPreviewBaselineStyle = it }
        chromeCallbacks.onSearchQueryChange = { interaction.searchQuery = it }
        chromeCallbacks.onSelectSearchHit = { hit, idx -> onJumpToSearchHit(hit, idx, true) }
        chromeCallbacks.onStepSearchHit = { onStepSearchHit(it) }
        chromeCallbacks.resolveChapterThumbSrc = { chIdx ->
            if (pdfReaderState != null) {
                com.squartor.reader.data.PdfStreamEngine.buildThumbUri(book.id, book.sourcePath, chIdx)
            } else {
                val existing = contentState.chapterBlocksMap[chIdx] ?: ReaderPreloadCache.getBlocks(book.id, chIdx)
                val blocks = existing ?: withContext(Dispatchers.IO) {
                    loadChapterBlocks(book, chIdx).also { loaded ->
                        if (!com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(loaded)) {
                            ReaderPreloadCache.putBlocks(book.id, chIdx, loaded)
                        }
                    }
                }
                blocks.firstNotNullOfOrNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                }
            }
        }
        chromeCallbacks.onOpenGalleryImage = { item, idx, bounds -> interaction.openGalleryImageViewer(item, idx, bounds) }
        chromeCallbacks.onLocateImageInText = { onLocateImageInText(it) }
        chromeCallbacks.onReturnToPreviousPosition = contentState.previousJumpOrigin?.let { origin ->
            {
                contentState.previousJumpOrigin = null
                contentState.requestExternalJump(origin.first, origin.second)
            }
        }
        chromeCallbacks.onPageWheelJumpToPage = { targetPg ->
            if (pdfReaderState != null) {
                pdfReaderState.jumpToPage(targetPg, animated = false)
            } else if (fixedLayoutState != null) {
                fixedLayoutState.jumpToSpinePage(targetPg, animated = false)
            } else {
                pagination.recordJumpOriginIfNeeded()
                contentState.requestExternalJump(pagination.displayChapterIndex, targetPg)
            }
        }
        chromeCallbacks.onPageWheelSelectChapter = { chIdx ->
            if (pdfReaderState != null) {
                pdfReaderState.jumpToPage(chIdx, animated = false)
            } else if (fixedLayoutState != null) {
                fixedLayoutState.jumpToChapter(chIdx, 0)
            } else {
                pagination.recordJumpOriginIfNeeded()
                contentState.requestExternalJump(chIdx, 0)
            }
        }
        chromeCallbacks.onShareExcerpt = { onShareExcerpt() }
        chromeCallbacks.onSelectAnnotation = { ann ->
            pagination.requestAnchorJump(
                targetChapter = ann.chapterIndex,
                targetCharOffset = ann.startCharOffset,
                fallbackPage = 0,
                recordOrigin = true,
            )
        }
        chromeCallbacks.onDeleteAnnotation = { onDeleteAnnotation(it) }
        chromeCallbacks.onExportMarkdown = if (hasExportAnnotationsMarkdown) {
            { onExportMarkdownShare() }
        } else {
            null
        }
        chromeCallbacks.onStartOrToggleTts = { onStartOrToggleTts() }
        chromeCallbacks.onOpenListenFromStrip = { stripRect -> onOpenListenFromStrip(stripRect) }
        chromeCallbacks.onCycleTtsSpeed = { onCycleTtsSpeed() }
        chromeCallbacks.onSetTtsSpeechRate = { rate ->
            if (audiobookHost != null) audiobookHost.onSetSpeechRate(rate) else localTtsController?.setSpeechRate(rate)
        }
        chromeCallbacks.onSetTtsSleepTimer = { mins, chEnd ->
            if (audiobookHost != null) audiobookHost.onSetSleepTimer(mins, chEnd) else localTtsController?.setSleepTimer(mins, chEnd)
        }
        chromeCallbacks.onSelectTtsVoice = { v ->
            if (audiobookHost != null) audiobookHost.onSelectVoice(v) else localTtsController?.selectVoice(v)
        }
        chromeCallbacks.onSetTtsFollowHighlight = { enabled ->
            if (audiobookHost != null) audiobookHost.onSetFollowHighlight(enabled) else localTtsController?.setFollowHighlight(enabled)
        }
        chromeCallbacks.onStopTts = {
            contentState.pendingTtsAutoChapter = null
            if (audiobookHost != null) audiobookHost.onStop() else localTtsController?.stop()
        }
    }

    val stableChromeOnOverlayStateChange = remember(chromeCallbacks) { { s: ReaderOverlayState -> chromeCallbacks.onOverlayStateChange(s) } }
    val stableChromeOnTocShowsBookmarksChange = remember(chromeCallbacks) { { v: Boolean -> chromeCallbacks.onTocShowsBookmarksChange(v) } }
    val stableChromeOnToggleBookmark = remember(chromeCallbacks) { { chromeCallbacks.onToggleCurrentPageBookmark() } }
    val stableChromeOnRequestExternalJump = remember(chromeCallbacks) { { ch: Int, pg: Int -> chromeCallbacks.onRequestExternalJump(ch, pg) } }
    val stableChromeOnSelectBookmark = remember(chromeCallbacks) { { bm: BookBookmark -> chromeCallbacks.onSelectBookmark(bm) } }
    val hasResetOverride = onResetBookOverride != null
    val stableChromeOnResetOverride = remember(hasResetOverride, chromeCallbacks) {
        if (hasResetOverride) ({ chromeCallbacks.onResetBookOverride?.invoke() ?: Unit }) else null
    }
    val hasPromoteOverride = onPromoteBookOverrideToGlobal != null
    val stableChromeOnPromoteOverride = remember(hasPromoteOverride, chromeCallbacks) {
        if (hasPromoteOverride) ({ chromeCallbacks.onPromoteBookOverrideToGlobal?.invoke() ?: Unit }) else null
    }
    val stableChromeOnTypographyPreviewChange = remember(chromeCallbacks) { { v: Boolean -> chromeCallbacks.onTypographyPreviewActiveChange(v) } }
    val stableChromeOnTypographyDraftChanged = remember(chromeCallbacks) { { d: ReaderTypographyDragDraft? -> chromeCallbacks.onTypographyDragDraftChanged(d) } }
    val stableChromeOnTypographyDragCommit = remember(chromeCallbacks) { { d: ReaderTypographyDragDraft -> chromeCallbacks.onTypographyDragCommit(d) } }
    val stableChromeOnOverlayVisChanged = remember(chromeCallbacks) { { v: Boolean -> chromeCallbacks.onOverlayVisualVisibleChanged(v) } }
    val stableChromeOnLensModeChanged = remember(chromeCallbacks) { { v: Boolean -> chromeCallbacks.onLensModeChanged(v) } }
    val stableChromeOnSettingsBackdropSuspend = remember(chromeCallbacks) { { v: Boolean -> chromeCallbacks.onSettingsBackdropSuspendChanged(v) } }
    val stableChromeOnLensBaselineChanged = remember(chromeCallbacks) { { s: ReadingStyle? -> chromeCallbacks.onLensPreviewBaselineChanged(s) } }
    val stableChromeOnSearchQueryChange = remember(chromeCallbacks) { { q: String -> chromeCallbacks.onSearchQueryChange(q) } }
    val stableChromeOnSelectSearchHit = remember(chromeCallbacks) { { hit: BookSearchHit, idx: Int -> chromeCallbacks.onSelectSearchHit(hit, idx) } }
    val stableChromeOnStepSearchHit = remember(chromeCallbacks) { { delta: Int -> chromeCallbacks.onStepSearchHit(delta) } }
    val stableChromeResolveChapterThumbSrc: suspend (Int) -> String? = remember(chromeCallbacks) {
        { chIdx: Int -> chromeCallbacks.resolveChapterThumbSrc(chIdx) }
    }
    val stableChromeOnOpenGalleryImage = remember(chromeCallbacks) { { item: BookImageItem, idx: Int, rect: Rect? -> chromeCallbacks.onOpenGalleryImage(item, idx, rect) } }
    val stableChromeOnLocateImage = remember(chromeCallbacks) { { item: BookImageItem -> chromeCallbacks.onLocateImageInText(item) } }
    val hasChromeReturnOrigin = chromeDisplaySnapshot.returnToPositionLabel != null
    val stableChromeOnReturnPrev = remember(hasChromeReturnOrigin, chromeCallbacks) {
        if (hasChromeReturnOrigin) ({ chromeCallbacks.onReturnToPreviousPosition?.invoke() ?: Unit }) else null
    }
    val stableChromeOnPageWheelJump = remember(chromeCallbacks) { { pg: Int -> chromeCallbacks.onPageWheelJumpToPage(pg) } }
    val stableChromeOnPageWheelChapter = remember(chromeCallbacks) { { ch: Int -> chromeCallbacks.onPageWheelSelectChapter(ch) } }
    val stableChromeOnShareExcerpt = remember(chromeCallbacks) { { chromeCallbacks.onShareExcerpt() } }
    val stableChromeOnSelectAnnotation = remember(chromeCallbacks) { { ann: ReaderAnnotation -> chromeCallbacks.onSelectAnnotation(ann) } }
    val stableChromeOnDeleteAnnotation = remember(chromeCallbacks) { { id: String -> chromeCallbacks.onDeleteAnnotation(id) } }
    val stableChromeOnExportMarkdown = remember(hasExportAnnotationsMarkdown, chromeCallbacks) {
        if (hasExportAnnotationsMarkdown) ({ chromeCallbacks.onExportMarkdown?.invoke() ?: Unit }) else null
    }
    val stableChromeOnStartOrToggleTts = remember(chromeCallbacks) { { chromeCallbacks.onStartOrToggleTts() } }
    val stableChromeOnOpenListenFromStrip = remember(chromeCallbacks) { { rect: Rect? -> chromeCallbacks.onOpenListenFromStrip(rect) } }
    val stableChromeOnCycleTtsSpeed = remember(chromeCallbacks) { { chromeCallbacks.onCycleTtsSpeed() } }
    val stableChromeOnSetTtsRate = remember(chromeCallbacks) { { rate: Float -> chromeCallbacks.onSetTtsSpeechRate(rate) } }
    val stableChromeOnSetTtsSleep = remember(chromeCallbacks) { { mins: Int?, chEnd: Boolean -> chromeCallbacks.onSetTtsSleepTimer(mins, chEnd) } }
    val stableChromeOnSelectTtsVoice = remember(chromeCallbacks) { { v: String? -> chromeCallbacks.onSelectTtsVoice(v) } }
    val stableChromeOnSetTtsFollow = remember(chromeCallbacks) { { en: Boolean -> chromeCallbacks.onSetTtsFollowHighlight(en) } }
    val stableChromeOnStopTts = remember(chromeCallbacks) { { chromeCallbacks.onStopTts() } }
    val currentBookImages = interaction.bookImages
    val stableBookImages = remember(currentBookImages) { currentBookImages.orEmpty() }

    ReaderOverlayChromeHost(
        book = chromeDisplaySnapshot.book,
        style = style,
        globalStyle = globalStyle,
        committedEffectiveStyle = baseEffectiveStyle,
        bookOverride = bookOverride,
        importedFonts = importedFonts,
        palette = palette,
        effectiveGlassPalette = effectiveGlassPalette,
        readerPaper = readerPaper,
        glass = glass,
        isPaperDark = isPaperDark,
        chromeDarkFraction = chromeDarkFraction,
        readerBackdrop = readerBackdrop,
        readerRootCoordsHolder = readerRootCoordsHolder,
        safeTop = safeTop,
        dockBottomDp = dockBottomDp,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        chapterCount = contentState.chapterCount,
        chapterPagesMap = pagination.chapterPagesMap,
        displayChapterIndex = chromeDisplaySnapshot.displayChapterIndex,
        displayChapterTitle = chromeDisplaySnapshot.displayChapterTitle,
        currentPageIndex = chromeDisplaySnapshot.currentPageIndex,
        pageCount = chromeDisplaySnapshot.pageCount,
        overallProgress = chromeDisplaySnapshot.overallProgress,
        hasBookmarkHere = chromeDisplaySnapshot.hasBookmarkHere,
        overlayState = interaction.overlayState,
        onOverlayStateChange = stableChromeOnOverlayStateChange,
        isSideOverlayOpen = interaction.isSideOverlayOpen,
        bookmarkPulseSeq = interaction.bookmarkPulseSeq,
        tocShowsBookmarks = interaction.tocShowsBookmarks,
        onTocShowsBookmarksChange = stableChromeOnTocShowsBookmarksChange,
        view = view,
        onBack = onBack,
        onToggleCurrentPageBookmark = stableChromeOnToggleBookmark,
        onRequestExternalJump = stableChromeOnRequestExternalJump,
        onSelectBookmark = stableChromeOnSelectBookmark,
        onRemoveBookmark = onRemoveBookmark,
        onRenameBookmark = onRenameBookmark,
        onUpdateStyle = onUpdateStyle,
        onImportFontClick = onImportFontClick,
        onEnableBookOverride = onEnableBookOverride,
        onUpdateBookOverride = onUpdateBookOverride,
        onResetBookOverride = stableChromeOnResetOverride,
        onPromoteBookOverrideToGlobal = stableChromeOnPromoteOverride,
        isTypographyPreviewActive = interaction.typographyPreviewActive,
        onTypographyPreviewActiveChange = stableChromeOnTypographyPreviewChange,
        onTypographyDragDraftChanged = stableChromeOnTypographyDraftChanged,
        onTypographyDragCommit = stableChromeOnTypographyDragCommit,
        onOverlayVisualVisibleChanged = stableChromeOnOverlayVisChanged,
        onLensModeChanged = stableChromeOnLensModeChanged,
        onSettingsBackdropSuspendChanged = stableChromeOnSettingsBackdropSuspend,
        onLensPreviewBaselineChanged = stableChromeOnLensBaselineChanged,
        totalReadSeconds = chromeDisplaySnapshot.totalReadSeconds,
        extendedMeta = interaction.extendedMeta,
        searchQuery = interaction.searchQuery,
        onSearchQueryChange = stableChromeOnSearchQueryChange,
        searchHits = interaction.searchHits,
        isSearching = interaction.isSearching,
        searchedChapters = interaction.searchedChapters,
        activeSearchHitIndex = interaction.activeSearchHitIndex,
        onSelectSearchHit = stableChromeOnSelectSearchHit,
        onStepSearchHit = stableChromeOnStepSearchHit,
        bookImages = stableBookImages,
        isLoadingBookImages = interaction.isLoadingBookImages,
        isMangaMode = detectedImageBook || pdfReaderState != null,
        resolveChapterThumbSrc = stableChromeResolveChapterThumbSrc,
        onOpenGalleryImage = stableChromeOnOpenGalleryImage,
        onLocateImageInText = stableChromeOnLocateImage,
        returnToPositionLabel = chromeDisplaySnapshot.returnToPositionLabel,
        onReturnToPreviousPosition = stableChromeOnReturnPrev,
        onPageWheelJumpToPage = stableChromeOnPageWheelJump,
        onPageWheelSelectChapter = stableChromeOnPageWheelChapter,
        onUpdateBookRatingAndFavorite = onUpdateBookRatingAndFavorite,
        onOpenSeries = onOpenSeries,
        onEditBookInfo = onEditBookInfo,
        onRestartReading = if (onRestartReading != null) {
            {
                onRestartReading()
                interaction.overlayState = ReaderOverlayState.None
                if (pdfReaderState != null) {
                    pdfReaderState.jumpToPage(0, animated = false)
                } else if (fixedLayoutState != null) {
                    fixedLayoutState.jumpToChapter(0, 0)
                } else {
                    contentState.previousJumpOrigin = null
                    contentState.requestExternalJump(0, 0)
                }
            }
        } else {
            null
        },
        onShareExcerpt = stableChromeOnShareExcerpt,
        annotations = interaction.bookAnnotations,
        colorSemantics = interaction.colorSemantics,
        onSelectAnnotation = stableChromeOnSelectAnnotation,
        onDeleteAnnotation = stableChromeOnDeleteAnnotation,
        onExportMarkdown = stableChromeOnExportMarkdown,
        ttsState = ttsState,
        audiobookPlayerExpanded = audiobookPlayerExpanded,
        audiobookSourceCapsuleAlphaProvider = audiobookSourceCapsuleAlphaProvider,
        onStartOrToggleTts = stableChromeOnStartOrToggleTts,
        onOpenListenFromStrip = stableChromeOnOpenListenFromStrip,
        onCycleTtsSpeed = stableChromeOnCycleTtsSpeed,
        onSetTtsSpeechRate = stableChromeOnSetTtsRate,
        onSetTtsSleepTimer = stableChromeOnSetTtsSleep,
        onSelectTtsVoice = stableChromeOnSelectTtsVoice,
        onSetTtsFollowHighlight = stableChromeOnSetTtsFollow,
        onStopTts = stableChromeOnStopTts,
    )
}

/**
 * Isolated recomposition host for Layer 7.5 ("Previously On" 3-day Recap Floating Card) and
 * Layer 7.8 (Liquid-Glass Droplet-Neck Text Selection, Highlights, Notes & Offline Dictionary).
 */
@Composable
internal fun BoxScope.ReaderRecapAndSelectionOverlays(
    book: BookEntry,
    context: Context,
    view: View,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    effectiveGlassPalette: AppPalette,
    glass: ReaderGlassColors,
    activeReaderBackdrop: GlassSceneBackdrop?,
    immersiveReady: Boolean,
    showRecapCard: Boolean,
    daysSinceLastRead: Int,
    detectedImageBook: Boolean,
    safeTop: Dp,
    safeBottom: Dp,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    pagination: ReaderPaginationRuntime,
    interaction: ReaderInteractionState,
    onSaveOrUpdateAnnotation: (IntRange, String, AnnotationStyle, Int, String?, Boolean) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onUpdateColorSemantic: (Int, String) -> Unit,
    onSaveOrUpdateCharacter: (String, String, Int) -> Unit,
    onDeleteCharacter: (String) -> Unit,
    onStartTtsFromOffset: (Int, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentActivePageObj = pagination.currentActivePageObj

    // 7.5 "Previously On" 3-Day Recap Floating Card (dissolves cleanly on any page turn or tap)
    // Retain both snippet and annotations in non-state holders so fade-out never blinks/shrinks
    // AND normal reading never pays text extraction/sorting or mutates MutableState in composition.
    val cachedRecapSnippetRef = remember(book.id) { arrayOf("") }
    val recapLastSnippet = if (showRecapCard) {
        remember(book.id, book.bookmarks, currentActivePageObj) {
            (book.bookmarks.maxByOrNull { it.createdAtMillis }?.snippet?.takeIf { it.isNotBlank() }
                ?: BookSearchAndGalleryEngine.extractCleanBookmarkSentence(extractPagePlainText(currentActivePageObj)))
                .also { cachedRecapSnippetRef[0] = it }
        }
    } else {
        cachedRecapSnippetRef[0]
    }
    val cachedRecapAnnotationsRef = remember(book.id) { arrayOf<List<ReaderAnnotation>>(emptyList()) }
    val recentRecapAnnotations = if (showRecapCard) {
        remember(book.id, interaction.bookAnnotations) {
            interaction.bookAnnotations.sortedByDescending { it.updatedAtMillis }.take(3)
                .also { cachedRecapAnnotationsRef[0] = it }
        }
    } else {
        cachedRecapAnnotationsRef[0]
    }
    ReaderRecapFloatingCard(
        visible = showRecapCard &&
            immersiveReady &&
            interaction.overlayState == ReaderOverlayState.None &&
            interaction.activeSelectionRange == null &&
            interaction.characterPopoverNote == null &&
            interaction.activeImageViewer == null &&
            interaction.activeQuoteCardText == null,
        daysAway = daysSinceLastRead,
        lastPassageSnippet = recapLastSnippet,
        recentAnnotations = recentRecapAnnotations,
        palette = effectiveGlassPalette,
        style = style,
        glass = glass,
        backdrop = activeReaderBackdrop,
        safeTop = safeTop,
        onDismiss = { interaction.recapDismissed = true },
        modifier = Modifier.align(Alignment.TopCenter),
    )

    // 7.8 Organic Liquid-Glass Droplet-Neck Text Selection & Offline Dictionary Overlay
    val activeSelRange = interaction.activeSelectionRange
    val activeCharNote = interaction.characterPopoverNote
    val activeCharRect = interaction.characterPopoverRect
    val activePageForSel = currentActivePageObj
    val resolvedSelectionRects: List<Rect> = remember(
        activeSelRange,
        activePageForSel,
        activeCharRect,
        horizontalMarginPx,
        topMarginPx,
        bodyPaint,
        titlePaint,
    ) {
        when {
            activeSelRange != null && activePageForSel != null -> {
                NativeStaticLayoutPager.resolveCharRangeRects(
                    page = activePageForSel,
                    startOffset = activeSelRange.first,
                    endOffset = activeSelRange.last + 1,
                    horizontalMarginPx = horizontalMarginPx.toFloat(),
                    topMarginPx = topMarginPx.toFloat(),
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                )
            }
            activeCharRect != null -> listOf(activeCharRect)
            else -> emptyList()
        }
    }
    val resolvedSelectedText: String = remember(activeSelRange, activePageForSel, activeCharNote, interaction.editingAnnotation) {
        when {
            activeSelRange != null && activePageForSel != null -> {
                NativeStaticLayoutPager.extractTextForLogicalRange(
                    page = activePageForSel,
                    startOffset = activeSelRange.first,
                    endOffset = activeSelRange.last + 1,
                ).ifBlank { interaction.editingAnnotation?.quoteText.orEmpty() }
            }
            activeCharNote != null -> activeCharNote.name
            else -> ""
        }
    }
    if ((activeSelRange != null || activeCharNote != null) && resolvedSelectionRects.isNotEmpty() && resolvedSelectedText.isNotBlank()) {
        val resolvedExistingAnnotation = interaction.editingAnnotation ?: activeSelRange?.let { range ->
            interaction.bookAnnotations.firstOrNull { ann ->
                ann.chapterIndex == pagination.displayChapterIndex &&
                    ann.startCharOffset == range.first &&
                    ann.endCharOffset == range.last + 1
            }
        }
        ReaderSelectionToolbarOverlay(
            book = book,
            selectedText = resolvedSelectedText,
            selectionRects = resolvedSelectionRects,
            existingAnnotation = resolvedExistingAnnotation,
            lastHighlightStyle = interaction.lastHighlightStyle,
            lastHighlightColorArgb = interaction.lastHighlightColorArgb,
            existingCharacterNote = activeCharNote ?: interaction.editingCharacterNote ?: interaction.bookCharacterNotes.firstOrNull {
                it.name.equals(resolvedSelectedText.trim(), ignoreCase = true)
            },
            colorSemantics = interaction.colorSemantics,
            isDraggingHandle = interaction.isSelectionDraggingHandle,
            isDismissing = interaction.isSelectionDismissing,
            initialMode = interaction.selectionInitialMode,
            dictionaryResult = interaction.dictionaryResult,
            isLoadingDictionary = interaction.isLoadingDictionary,
            palette = effectiveGlassPalette,
            readerPaper = readerPaper,
            style = style,
            glass = glass,
            backdrop = activeReaderBackdrop,
            safeTop = safeTop,
            safeBottom = safeBottom,
            onRequestDictionaryLookup = { lookupWord ->
                scope.launch {
                    interaction.isLoadingDictionary = true
                    try {
                        interaction.dictionaryResult = ReaderDictionaryEngine.lookup(
                            context = context,
                            book = book,
                            word = lookupWord,
                            characterNotes = interaction.bookCharacterNotes,
                        )
                    } finally {
                        interaction.isLoadingDictionary = false
                    }
                }
            },
            onApplyHighlight = { annStyle, colorArgb ->
                interaction.lastHighlightStyle = annStyle
                interaction.lastHighlightColorArgb = colorArgb
                val range = activeSelRange ?: return@ReaderSelectionToolbarOverlay
                onSaveOrUpdateAnnotation(
                    range,
                    resolvedSelectedText,
                    annStyle,
                    colorArgb,
                    null,
                    true,
                )
            },
            onSaveNote = { noteText, annStyle, colorArgb ->
                interaction.lastHighlightStyle = annStyle
                interaction.lastHighlightColorArgb = colorArgb
                val range = activeSelRange ?: return@ReaderSelectionToolbarOverlay
                onSaveOrUpdateAnnotation(
                    range,
                    resolvedSelectedText,
                    annStyle,
                    colorArgb,
                    noteText,
                    false,
                )
            },
            onDeleteAnnotation = onDeleteAnnotation,
            onUpdateColorSemantic = { colorArgb, label ->
                interaction.colorSemantics = interaction.colorSemantics + (colorArgb to label)
                onUpdateColorSemantic(colorArgb, label)
            },
            onSaveCharacterNote = onSaveOrUpdateCharacter,
            onDeleteCharacterNote = onDeleteCharacter,
            onReadFromHere = {
                if (detectedImageBook) return@ReaderSelectionToolbarOverlay
                val startOff = activeSelRange?.first ?: currentActivePageObj?.startCharOffset ?: 0
                onStartTtsFromOffset(pagination.displayChapterIndex, startOff.coerceAtLeast(0))
            },
            onSearchInBook = { queryWord ->
                interaction.searchQuery = queryWord
                interaction.overlayState = ReaderOverlayState.Search
            },
            onOpenQuoteCard = { quote ->
                interaction.activeQuoteCardText = quote
            },
            onShareText = { text ->
                runCatching {
                    val payload = "「$text」\n\n——《${book.title}》${if (book.author.isNotBlank()) " · ${book.author}" else ""}"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, payload)
                    }
                    context.startActivity(Intent.createChooser(intent, "分享文本"))
                }
            },
            onDragSelectionHandle = { isStartHandle, dragOffsetInPage ->
                interaction.handleSelectionHandleDrag(
                    isStartHandle = isStartHandle,
                    dragOffsetInPage = dragOffsetInPage,
                    pageObj = currentActivePageObj,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    view = view,
                )
            },
            onDragSelectionHandleEnd = {
                interaction.endSelectionHandleDrag()
            },
            onDismissRequest = {
                if (activeSelRange != null) {
                    interaction.requestDismissSelection()
                } else {
                    interaction.isSelectionDismissing = true
                }
            },
            onDismissed = {
                interaction.dismissSelectionImmediate()
                interaction.characterPopoverNote = null
                interaction.characterPopoverRect = null
            },
        )
    }
}

/**
 * Isolated recomposition host for topmost modal preview overlays:
 * - Layer 7.9: Quote Card bitmap generator preview (`ReaderQuoteCardPreviewOverlay`)
 * - Layer 8: EPUB Footnote Liquid Glass popup (`ReaderFootnoteGlassPopup`)
 * - Layer 9: Fullscreen shared-bounds zoomable image viewer (`FullscreenReaderImageViewer`)
 */
@Composable
internal fun BoxScope.ReaderModalPreviewOverlays(
    book: BookEntry,
    displayChapterTitle: String,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    effectiveGlassPalette: AppPalette,
    glass: ReaderGlassColors,
    isPaperDark: Boolean,
    footnoteAccentArgb: Int,
    readerBackdrop: GlassSceneBackdrop,
    activeReaderBackdrop: GlassSceneBackdrop?,
    readerRootCoordsHolder: Array<LayoutCoordinates?>,
    safeTop: Dp,
    safeBottom: Dp,
    view: View,
    interaction: ReaderInteractionState,
    loadImageBytes: suspend (String) -> ByteArray?,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
    onLocateImageInText: (BookImageItem) -> Unit,
) {
    // 7.9 Quote Card Bitmap Generator Preview Overlay
    interaction.activeQuoteCardText?.let { quote ->
        ReaderQuoteCardPreviewOverlay(
            book = book,
            quoteText = quote,
            chapterTitle = displayChapterTitle,
            style = style,
            readerPaper = readerPaper,
            palette = effectiveGlassPalette,
            glass = glass,
            backdrop = activeReaderBackdrop,
            onSaveToGallery = onSaveImageToGallery,
            onDismiss = { interaction.activeQuoteCardText = null },
        )
    }

    // 8. EPUB Footnote / Annotation Liquid Glass popup (#7)
    if (interaction.activeFootnote != null || interaction.footnoteMorphPresenting) {
        ReaderFootnoteGlassPopup(
            footnote = interaction.activeFootnote,
            style = style,
            effectiveGlassPalette = effectiveGlassPalette,
            glass = glass,
            isPaperDark = isPaperDark,
            footnoteAccentArgb = footnoteAccentArgb,
            readerBackdrop = readerBackdrop,
            view = view,
            onPresentingChanged = { presenting ->
                interaction.footnoteMorphPresenting = presenting
                if (!presenting && interaction.activeFootnote == null) {
                    interaction.lastFootnoteAnchorRect = null
                }
            },
            onDismiss = { interaction.activeFootnote = null },
        )
    }

    // 9. Smooth shared-bounds fullscreen zoomable image viewer (with gallery pager & locate-in-text)
    interaction.activeImageViewer?.let { viewerState ->
        FullscreenReaderImageViewer(
            viewerState = viewerState,
            isClosing = interaction.isImageViewerClosing,
            containerRootCoordsHolder = readerRootCoordsHolder,
            safeTop = safeTop,
            safeBottom = safeBottom,
            style = style,
            palette = effectiveGlassPalette,
            loadImageBytes = loadImageBytes,
            onSaveToGallery = onSaveImageToGallery,
            onRequestClose = { interaction.isImageViewerClosing = true },
            onDismissed = {
                interaction.activeImageViewer = null
                interaction.isImageViewerClosing = false
            },
            galleryImages = viewerState.galleryImages,
            initialGalleryIndex = viewerState.initialGalleryIndex,
            onLocateInText = if (viewerState.galleryImages.isNotEmpty()) {
                { onLocateImageInText(it) }
            } else {
                null
            },
        )
    }
}
