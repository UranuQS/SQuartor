package com.squartor.reader

import android.view.RoundedCorner
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.heroSeriesModalEdgeBlurFade
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.screens.CoverBitmapCache
import com.squartor.reader.ui.screens.ShelfBookGlowBitmapCache
import com.squartor.reader.ui.screens.resolveCoverShelfAccent
import com.squartor.reader.ui.state.AppViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private class HeroReaderSessionCallbacks(
    val loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    val loadImageBytes: suspend (String) -> ByteArray?,
    val onProgressChanged: (Int, Int, Int, Double) -> Unit,
    val onToggleBookmark: (BookBookmark) -> Unit,
    val onRemoveBookmark: (String) -> Unit,
    val onBack: () -> Unit,
    val onFirstContentReady: () -> Unit,
    val onEnableBookOverride: (ReadingStyle?) -> Unit,
    val onUpdateBookOverride: ((BookReadingOverride) -> BookReadingOverride) -> Unit,
    val onResetBookOverride: () -> Unit,
    val onPromoteBookOverrideToGlobal: () -> Unit,
    val onUpdateBookRatingAndFavorite: (Float?, Boolean?) -> Unit,
    val onCacheBookExtendedMeta: (BookExtendedMeta) -> Unit,
    val onRenameBookmark: (String, String?) -> Unit,
    val onAddBookmark: (Int, Int, Int, Double, String, Int, String) -> Unit,
    val loadBookAnnotations: () -> List<ReaderAnnotation>,
    val onUpsertAnnotation: (ReaderAnnotation) -> Unit,
    val onDeleteAnnotation: (String) -> Unit,
    val loadCharacterNotes: () -> List<CharacterNote>,
    val onUpsertCharacterNote: (CharacterNote) -> Unit,
    val onDeleteCharacterNote: (String) -> Unit,
    val loadColorSemantics: () -> Map<Int, String>,
    val onUpdateColorSemantic: (Int, String) -> Unit,
    val onExportAnnotationsMarkdown: () -> String,
    val onRestartReading: () -> Unit,
)

@Composable
private fun rememberHeroReaderSessionCallbacks(
    readerBook: BookEntry,
    viewModel: AppViewModel,
    activeReaderBookIdState: MutableState<String?>,
    readerFirstContentReadyState: MutableState<Boolean>,
    launchAnnotationJumpTargetState: MutableState<AnnotationJumpTarget?>? = null,
    launchedChapterOverrideState: MutableState<Pair<String, Int>?>? = null,
): HeroReaderSessionCallbacks {
    val bookId = readerBook.id
    val latestReaderBook by rememberUpdatedState(readerBook)
    val loadChapterBlocks = remember {
        suspend { targetBook: BookEntry, chIdx: Int ->
            withContext(Dispatchers.IO) {
                readBookChapterBlocksSync(targetBook, chIdx)
            }
        }
    }
    val loadImageBytes = remember {
        suspend { src: String ->
            withContext(Dispatchers.IO) {
                when {
                    src.startsWith("sq-cbz://", ignoreCase = true) -> {
                        com.squartor.reader.data.CbzStreamEngine.readCbzImageBytes(src)
                    }
                    src.startsWith("sq-webcomic://", ignoreCase = true) -> {
                        com.squartor.reader.comic.WebComicStreamEngine.readWebComicImageBytes(src)
                    }
                    src.startsWith("sq-mobi://", ignoreCase = true) -> {
                        com.squartor.reader.data.MobiStreamEngine.readMobiImageBytes(src)
                    }
                    src.startsWith("sq-pdf-thumb://", ignoreCase = true) ||
                        src.startsWith("sq-pdf://", ignoreCase = true) -> {
                        com.squartor.reader.data.PdfStreamEngine.renderPageJpegBytesForUri(src)
                    }
                    else -> EpubStreamEngine.readEpubImageBytes(src)
                }
            }
        }
    }
    return remember(bookId, viewModel, activeReaderBookIdState, readerFirstContentReadyState, launchAnnotationJumpTargetState, launchedChapterOverrideState) {
        HeroReaderSessionCallbacks(
            loadChapterBlocks = loadChapterBlocks,
            loadImageBytes = loadImageBytes,
            onProgressChanged = { chIdx, page, pageCount, prog ->
                val isPreview = launchAnnotationJumpTargetState?.value?.bookId == bookId
                if (!isPreview) {
                    if (launchedChapterOverrideState?.value?.first == bookId &&
                        launchedChapterOverrideState.value?.second != chIdx
                    ) {
                        launchedChapterOverrideState.value = bookId to chIdx
                    }
                    viewModel.updateBookProgress(
                        bookId = bookId,
                        chapterIndex = chIdx,
                        page = page,
                        pageCount = pageCount,
                        progress = prog,
                    )
                }
            },
            onToggleBookmark = { bm ->
                val cur = latestReaderBook
                val existing = cur.bookmarks.firstOrNull {
                    it.id == bm.id || (it.chapterIndex == bm.chapterIndex && it.page == bm.page)
                }
                if (existing != null) {
                    viewModel.removeBookmark(cur.id, existing.id)
                } else {
                    viewModel.addBookmark(cur.id, bm)
                }
            },
            onRemoveBookmark = { bmId -> viewModel.removeBookmark(bookId, bmId) },
            onBack = {
                viewModel.closeActiveBook(bookId)
                activeReaderBookIdState.value = null
            },
            onFirstContentReady = { readerFirstContentReadyState.value = true },
            onEnableBookOverride = { baseline -> viewModel.enableBookLayoutOverride(bookId, baseline) },
            onUpdateBookOverride = { transform -> viewModel.updateBookLayoutOverride(bookId, transform) },
            onResetBookOverride = { viewModel.resetBookLayoutOverrideToGlobal(bookId) },
            onPromoteBookOverrideToGlobal = { viewModel.promoteBookLayoutOverrideToGlobal(bookId) },
            onUpdateBookRatingAndFavorite = { rating, isFavorite ->
                viewModel.updateBookRatingAndFavorite(bookId, rating, isFavorite)
            },
            onCacheBookExtendedMeta = { meta -> viewModel.cacheBookExtendedMeta(bookId, meta) },
            onRenameBookmark = { bmId, customTitle -> viewModel.renameBookmark(bookId, bmId, customTitle) },
            onAddBookmark = { chapterIndex, page, pageCount, progress, snippet, charOffset, fingerprint ->
                viewModel.addBookmark(
                    bookId,
                    chapterIndex,
                    page,
                    pageCount,
                    progress,
                    snippet,
                    charOffset,
                    fingerprint,
                )
            },
            loadBookAnnotations = { viewModel.loadBookAnnotations(bookId) },
            onUpsertAnnotation = { ann -> viewModel.upsertBookAnnotation(ann) },
            onDeleteAnnotation = { annId -> viewModel.deleteBookAnnotation(bookId, annId) },
            loadCharacterNotes = { viewModel.loadCharacterNotes(bookId) },
            onUpsertCharacterNote = { note -> viewModel.upsertCharacterNote(note) },
            onDeleteCharacterNote = { noteId -> viewModel.deleteCharacterNote(bookId, noteId) },
            loadColorSemantics = { viewModel.loadColorSemantics() },
            onUpdateColorSemantic = { colorArgb, label -> viewModel.updateColorSemantic(colorArgb, label) },
            onExportAnnotationsMarkdown = { viewModel.exportBookAnnotationsMarkdown(bookId) },
            onRestartReading = {
                if (launchAnnotationJumpTargetState?.value?.bookId == bookId) {
                    launchAnnotationJumpTargetState.value = null
                }
                viewModel.restartReadingBook(bookId)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainReaderHeroOverlay(
    viewModel: AppViewModel,
    style: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    dynamicSeed: Color?,
    rootDensity: Density,
    resolveRootSizePx: () -> Pair<Float, Float>,
    displayedReaderBookState: State<BookEntry?>,
    activeReaderBookIdState: MutableState<String?>,
    retainedReaderBookIdState: State<String?>,
    launchSourceRectState: State<Rect?>,
    launchSlotKindState: State<HeroLandingSlotKind>,
    launchAnnotationSpecState: State<AnnotationHeroCardSpec?>? = null,
    launchAnnotationJumpTargetState: MutableState<AnnotationJumpTarget?>? = null,
    launchedChapterOverrideState: MutableState<Pair<String, Int>?>? = null,
    launchOriginTabState: IntState,
    launchRestingSlotAlphaState: FloatState = remember { mutableFloatStateOf(1f) },
    tabCoord: TabTransitionCoordinator,
    launchedFromSeriesSheetState: State<Boolean>,
    launchedFromAnnotationZoomState: State<Boolean> = remember { mutableStateOf(false) },
    launchAnnotationWallSourceRectState: State<Rect?> = remember { mutableStateOf(null) },
    annotZoomOpenState: State<Boolean> = remember { mutableStateOf(false) },
    selectedTabState: IntState,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    shelfSeriesSheetOpenState: State<Boolean>,
    shelfSeriesSheetRenderedState: State<Boolean> = remember { mutableStateOf(false) },
    shelfDismissSeriesRef: Array<(() -> Unit)?>,
    shelfBookBoundsResolverState: State<((String) -> Rect?)?>,
    shelfClosingAlphaResolverState: State<((String) -> Float)?>,
    shelfSlotRestingAlphaResolverState: State<((String) -> Float)?> = remember { mutableStateOf(null) },
    shelfClipBoundsResolverState: State<((String) -> Rect?)?>,
    shelfSeriesLeadBookResolverState: State<((String) -> BookEntry?)?>,
    shelfIsGrid3State: State<Boolean>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    readerContentReveal: Animatable<Float, AnimationVector1D>,
    readerExpandSettledState: State<Boolean>,
    heroMountReaderState: State<Boolean>,
    readerFirstContentReadyState: MutableState<Boolean>,
    doubleBackRetargetAnim: Animatable<Float, AnimationVector1D>,
    heroOffscreenCloseAlpha: Animatable<Float, AnimationVector1D> = remember { Animatable(1f) },
    onSaveImageToGallery: (ByteArray, String) -> Unit,
    onImportFontClick: () -> Unit = {},
    isFadeClosingToDetailState: State<Boolean> = remember { mutableStateOf(false) },
    openSessionNonce: Int = 0,
    isOnlineComicDetailOpenProvider: () -> Boolean = { false },
) {
    // 桌面级分轴弹性 Hero 过渡：开书快起手一镜到底直达物理 R 角全屏（正文就绪后再溶出封面），关书同源 3D 阴影丝滑归槽
    val readerBook = remember(
        displayedReaderBookState.value?.id,
        displayedReaderBookState.value?.currentChapterIndex,
        displayedReaderBookState.value?.bookmarks,
        displayedReaderBookState.value?.title,
        displayedReaderBookState.value?.chapters?.size,
        displayedReaderBookState.value?.sourcePath,
        displayedReaderBookState.value?.sourceUri,
        displayedReaderBookState.value?.readingOverride,
        displayedReaderBookState.value?.rating,
        displayedReaderBookState.value?.isFavorite,
        displayedReaderBookState.value?.synopsis,
        displayedReaderBookState.value?.publisher,
        displayedReaderBookState.value?.publishDate,
        displayedReaderBookState.value?.language,
        displayedReaderBookState.value?.tags,
        displayedReaderBookState.value?.pureTextCharCount,
        displayedReaderBookState.value?.finishedAtMillis,
        displayedReaderBookState.value?.readingResetAtMillis,
        launchAnnotationJumpTargetState?.value,
    ) {
        displayedReaderBookState.value
    } ?: return

    val importedFonts by viewModel.fonts.collectAsState()
    val readingStats by viewModel.readingStats.collectAsState()
    val missingSourceBookId by viewModel.missingSourceBookId.collectAsState()
    val sourceRecoveryInProgress by viewModel.sourceRecoveryInProgress.collectAsState()
    val hasAllFilesAccess by AppViewModel.hasAllFilesAccessFlow.collectAsState()
    val isMissingSourceForReader = missingSourceBookId == readerBook.id
    var retainedMissingSourceDuringClose by remember(readerBook.id) { mutableStateOf(false) }
    if (isMissingSourceForReader) {
        retainedMissingSourceDuringClose = true
    } else if (activeReaderBookIdState.value == readerBook.id) {
        retainedMissingSourceDuringClose = false
    }
    val showMissingSourceInsideHero = isMissingSourceForReader ||
        (activeReaderBookIdState.value == null && retainedMissingSourceDuringClose)
    val suspendReaderLoading = showMissingSourceInsideHero || sourceRecoveryInProgress
    LaunchedEffect(readerBook.id, isMissingSourceForReader) {
        if (isMissingSourceForReader) {
            readerFirstContentReadyState.value = true
        }
    }
    // 进程重建或刚从系统设置开启「所有文件访问权限」回来时，立刻对当前打开的书再触发一次自动找回
    LaunchedEffect(readerBook.id, activeReaderBookIdState.value, hasAllFilesAccess) {
        if (activeReaderBookIdState.value == readerBook.id) {
            viewModel.checkBookSourceOnOpen(readerBook.id)
        }
    }
    val totalReadSeconds = remember(readingStats, readerBook.id) {
        viewModel.readingSecondsForBook(readerBook.id)
    }
    val effectiveReaderStyle = remember(style, readerBook.id, readerBook.format, readerBook.readingOverride) {
        val isManga = readerBook.format == com.squartor.reader.model.BookFormat.pdf ||
            com.squartor.reader.data.BookMangaDetector.isMangaBook(readerBook)
        style.effectiveStyleForMedia(isManga = isManga, override = readerBook.readingOverride)
    }
    val callbacks = rememberHeroReaderSessionCallbacks(
        readerBook = readerBook,
        viewModel = viewModel,
        activeReaderBookIdState = activeReaderBookIdState,
        readerFirstContentReadyState = readerFirstContentReadyState,
        launchAnnotationJumpTargetState = launchAnnotationJumpTargetState,
        launchedChapterOverrideState = launchedChapterOverrideState,
    )
    val (screenW, screenH) = resolveRootSizePx()
    val homeFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    var doubleBackClosingDetail by remember(retainedReaderBookIdState.value) { mutableStateOf(false) }
    val doubleBackDetailFadeAlpha by animateFloatAsState(
        targetValue = if (doubleBackClosingDetail) 0f else 1f,
        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
        label = "doubleBackDetailReaderFade",
    )
    val canForwardDoubleBackToSeries = activeReaderBookIdState.value == null &&
        launchedFromSeriesSheetState.value &&
        selectedTabState.intValue == 1 &&
        shelfSeriesSheetOpenState.value
    val canForwardDoubleBackToDetail = activeReaderBookIdState.value == null &&
        homeFlipHost != null &&
        homeFlipHost.detailPageOverlayContentState.value != null &&
        homeFlipHost.detailPageBackEnabledState.value
    val predictiveBackScope = rememberCoroutineScope()
    PredictiveBackHandler(
        enabled = activeReaderBookIdState.value != null ||
            canForwardDoubleBackToSeries ||
            canForwardDoubleBackToDetail,
    ) { progress: Flow<BackEventCompat> ->
        var receivedIosPushDrag = false
        var allowInteractiveDrag: Boolean? = null
        var tracker: com.squartor.reader.ui.components.PredictiveBackSpringTracker? = null
        var smoothJob: kotlinx.coroutines.Job? = null
        try {
            progress.collect { backEvent ->
                val curActiveId = activeReaderBookIdState.value
                val lr = launchSourceRectState.value
                val isIosPushNow = curActiveId != null &&
                    (lr == null || lr.width < 8f || lr.height < 8f) &&
                    launchSlotKindState.value != HeroLandingSlotKind.AnnotationCard &&
                    isOnlineComicDetailOpenProvider()
                if (allowInteractiveDrag == null) {
                    // Never hijack an in-flight enter animation with predictive-back snapTo(0.99f).
                    allowInteractiveDrag = isIosPushNow && heroExpandX.value >= 0.985f && heroExpandY.value >= 0.985f
                }
                if (allowInteractiveDrag == true && isIosPushNow) {
                    if (!receivedIosPushDrag) {
                        receivedIosPushDrag = true
                        val t = com.squartor.reader.ui.components.PredictiveBackSpringTracker(heroExpandX.value)
                        tracker = t
                        smoothJob = com.squartor.reader.ui.components.launchPredictiveBackSmoother(
                            scope = predictiveBackScope,
                            tracker = t,
                        ) { smoothed ->
                            heroExpandX.snapTo(smoothed)
                            heroExpandY.snapTo(smoothed)
                        }
                    }
                    val visualBack = com.squartor.reader.ui.components.computePredictiveBackVisualProgress(backEvent.progress)
                    tracker?.target = (1f - visualBack).coerceIn(0f, 1f)
                }
            }
            smoothJob?.cancel()
            smoothJob = null
            val currentActiveId = activeReaderBookIdState.value
            if (currentActiveId != null) {
                viewModel.closeActiveBook(currentActiveId)
                activeReaderBookIdState.value = null
            } else if (canForwardDoubleBackToSeries) {
                shelfDismissSeriesRef[0]?.invoke()
            } else if (canForwardDoubleBackToDetail) {
                doubleBackClosingDetail = true
                homeFlipHost.detailPageDismissRequestState.value?.invoke()
            }
        } catch (e: CancellationException) {
            smoothJob?.cancel()
            smoothJob = null
            if (receivedIosPushDrag && activeReaderBookIdState.value != null) {
                val releaseVel = (tracker?.velocity ?: 0f).coerceIn(-2.0f, 6.0f)
                predictiveBackScope.launch {
                    launch {
                        heroExpandX.animateTo(
                            targetValue = 1f,
                            initialVelocity = releaseVel,
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = 460f,
                                visibilityThreshold = HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
                    launch {
                        heroExpandY.animateTo(
                            targetValue = 1f,
                            initialVelocity = releaseVel,
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = 460f,
                                visibilityThreshold = HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
                }
            }
            throw e
        } finally {
            smoothJob?.cancel()
        }
    }

    val renderReaderWithMissingOverlay: @Composable (
        readerPalette: AppPalette,
        immersiveReady: Boolean,
        isClosing: Boolean,
        manageSystemBars: Boolean,
        heroHiddenCoverSrc: String?,
        onHeroCoverTargetChanged: ((String?, Rect?) -> Unit)?,
        initialAnchorCharOffset: Int,
    ) -> Unit = { readerPalette, immersiveReady, isClosing, manageSystemBars, heroHiddenCoverSrc, onHeroCoverTargetChanged, initialAnchorCharOffset ->
        androidx.compose.runtime.key(readerBook.id, openSessionNonce) {
            ReaderScreen(
                book = readerBook,
                style = style,
                palette = readerPalette,
                loadChapterBlocks = callbacks.loadChapterBlocks,
                loadImageBytes = callbacks.loadImageBytes,
                onProgressChanged = callbacks.onProgressChanged,
                onUpdateStyle = viewModel::updateStyle,
                onToggleBookmark = callbacks.onToggleBookmark,
                onRemoveBookmark = callbacks.onRemoveBookmark,
                onSaveImageToGallery = onSaveImageToGallery,
                onBack = callbacks.onBack,
                onFirstContentReady = callbacks.onFirstContentReady,
                immersiveReady = immersiveReady,
                isClosing = isClosing,
                suspendLoading = suspendReaderLoading,
                manageSystemBars = manageSystemBars,
                heroHiddenCoverSrc = heroHiddenCoverSrc,
                onHeroCoverTargetChanged = onHeroCoverTargetChanged ?: { _, _ -> },
                importedFonts = importedFonts,
                onImportFontClick = onImportFontClick,
                onEnableBookOverride = callbacks.onEnableBookOverride,
                onUpdateBookOverride = callbacks.onUpdateBookOverride,
                onResetBookOverride = callbacks.onResetBookOverride,
                onPromoteBookOverrideToGlobal = callbacks.onPromoteBookOverrideToGlobal,
                totalReadSeconds = totalReadSeconds,
                onUpdateBookRatingAndFavorite = callbacks.onUpdateBookRatingAndFavorite,
                onCacheBookExtendedMeta = callbacks.onCacheBookExtendedMeta,
                onRenameBookmark = callbacks.onRenameBookmark,
                onAddBookmark = callbacks.onAddBookmark,
                onUpdateBookMeta = viewModel::updateBookMeta,
                loadBookAnnotations = callbacks.loadBookAnnotations,
                onUpsertAnnotation = callbacks.onUpsertAnnotation,
                onDeleteAnnotation = callbacks.onDeleteAnnotation,
                loadCharacterNotes = callbacks.loadCharacterNotes,
                onUpsertCharacterNote = callbacks.onUpsertCharacterNote,
                onDeleteCharacterNote = callbacks.onDeleteCharacterNote,
                loadColorSemantics = callbacks.loadColorSemantics,
                onUpdateColorSemantic = callbacks.onUpdateColorSemantic,
                onExportAnnotationsMarkdown = callbacks.onExportAnnotationsMarkdown,
                onRestartReading = callbacks.onRestartReading,
                initialAnchorCharOffset = initialAnchorCharOffset,
            )
        }
        if (showMissingSourceInsideHero) {
            MissingBookSourceOverlay(
                viewModel = viewModel,
                book = readerBook,
                palette = readerPalette,
                isActiveReader = activeReaderBookIdState.value == readerBook.id,
                onExitReader = {
                    val currentActiveId = activeReaderBookIdState.value
                    if (currentActiveId != null) {
                        viewModel.closeActiveBook(currentActiveId)
                        activeReaderBookIdState.value = null
                    }
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (activeReaderBookIdState.value == null) {
                    val originTab = launchOriginTabState.intValue
                    val isSliding = tabCoord.isTransitioningState.value && tabCoord.isSlidingState.value
                    translationX = HeroMotionSpec.computeRetiringTabSlideOffsetPx(
                        originTabIndex = originTab,
                        isTransitioning = isSliding,
                        fromTab = tabCoord.fromTabState.value,
                        toTab = tabCoord.toTabState.value,
                        progress = tabCoord.progress.value,
                        screenWidthPx = screenW,
                    )
                    val settledOnOtherTab = !tabCoord.isTransitioningState.value &&
                        tabCoord.settledTabState.intValue != originTab
                    val offscreenFade = heroOffscreenCloseAlpha.value.coerceIn(0f, 1f)
                    alpha = if (settledOnOtherTab) 0f else (doubleBackDetailFadeAlpha * offscreenFade)
                } else {
                    translationX = 0f
                    alpha = 1f
                }
            },
    ) {
        val srcRect = launchSourceRectState.value?.takeIf { r ->
            r.width >= 8f && r.height >= 8f &&
                r.bottom > screenH * 0.04f && r.top < screenH * 0.96f &&
                r.right > screenW * 0.04f && r.left < screenW * 0.96f
        }?.let { r ->
            Rect(
                left = r.left.coerceIn(-screenW * 0.2f, screenW * 0.95f),
                top = r.top.coerceIn(-screenH * 0.2f, screenH * 0.95f),
                right = r.right.coerceIn(r.left + 8f, screenW * 1.2f),
                bottom = r.bottom.coerceIn(r.top + 8f, screenH * 1.2f),
            )
        }
        val startRect = srcRect ?: Rect(
            left = screenW * 0.18f,
            top = screenH * 0.18f,
            right = screenW * 0.82f,
            bottom = screenH * 0.82f,
        )
        val startCornerDp = with(rootDensity) {
            if (srcRect != null) {
                when (launchSlotKindState.value) {
                    HeroLandingSlotKind.ShelfGrid3,
                    HeroLandingSlotKind.RecentReadingGrid,
                    HeroLandingSlotKind.ReadingNowRecent -> 10.dp
                    HeroLandingSlotKind.RecentReadingList,
                    HeroLandingSlotKind.UpdatesList -> 8.dp
                    HeroLandingSlotKind.ShelfList,
                    HeroLandingSlotKind.SeriesList -> 12.dp
                    HeroLandingSlotKind.SeriesGrid -> if (srcRect.width.toDp().value >= 145f) 12.dp else 10.dp
                    HeroLandingSlotKind.ReadingNowHero -> 13.dp
                    HeroLandingSlotKind.ComicDetailCover -> 16.dp
                    HeroLandingSlotKind.StatsPosterTile -> 0.dp
                    HeroLandingSlotKind.AnnotationCard -> launchAnnotationSpecState?.value?.cornerDp ?: 18.dp
                    HeroLandingSlotKind.Other -> {
                        val wDp = srcRect.width.toDp().value
                        (wDp * 0.112f).coerceIn(7f, 13f).dp
                    }
                }
            } else {
                32.dp
            }
        }
        val startCornerPx = with(rootDensity) { startCornerDp.toPx() }
        val heroView = LocalView.current
        val fallbackDeviceCornerPx = with(rootDensity) { 34.dp.toPx() }
        val minDeviceCornerPx = with(rootDensity) { 16.dp.toPx() }
        val maxDeviceCornerPx = with(rootDensity) { 54.dp.toPx() }
        val deviceCornerPx = remember(heroView, screenW, screenH) {
            val insets = heroView.rootWindowInsets
            val tl = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f
            val tr = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius?.toFloat() ?: 0f
            val br = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius?.toFloat() ?: 0f
            val measured = maxOf(tl, tr, br)
            if (measured >= 8f) measured.coerceIn(minDeviceCornerPx, maxDeviceCornerPx) else fallbackDeviceCornerPx
        }
        val homeFlipHostForClose = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
        val lastKnownShelfRectRef = remember(readerBook.id, startRect) { arrayOf(startRect) }
        val resolveLiveStartRect: () -> Rect = {
            val closingId = retainedReaderBookIdState.value
            val scrollableListActive = homeFlipHostForClose?.isScrollableBookListActive(selectedTabState.intValue)
                ?: (selectedTabState.intValue == 1)
            if (
                activeReaderBookIdState.value == null &&
                closingId != null &&
                launchedFromAnnotationZoomState.value &&
                !annotZoomOpenState.value
            ) {
                val wallRect = launchAnnotationWallSourceRectState.value
                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                if (wallRect != null) {
                    lerpHeroRect(startRect, wallRect, doubleBackRetargetAnim.value.coerceIn(0f, 1f))
                } else {
                    startRect
                }
            } else if (
                activeReaderBookIdState.value == null &&
                closingId != null &&
                scrollableListActive &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                !isOnlineComicDetailOpenProvider()
            ) {
                val targetRect = if (homeFlipHostForClose != null) {
                    homeFlipHostForClose.resolveActiveBookBounds(
                        bookId = closingId,
                        selectedTab = selectedTabState.intValue,
                        fallbackShelfResolver = shelfBookBoundsResolverState.value,
                    )
                } else {
                    shelfBookBoundsResolverState.value?.invoke(closingId)
                        ?.takeIf { it.width >= 8f && it.height >= 8f }
                }
                if (targetRect != null) {
                    lastKnownShelfRectRef[0] = targetRect
                }
                if (launchedFromSeriesSheetState.value && !shelfSeriesSheetOpenState.value) {
                    if (targetRect != null) {
                        lerpHeroRect(startRect, targetRect, doubleBackRetargetAnim.value)
                    } else {
                        lastKnownShelfRectRef[0]
                    }
                } else {
                    // Hold the last live scrolled Shelf/Recent/Updates rect when the row scrolls off-screen
                    // so the closing cover fades cleanly at the viewport edge instead of teleporting back!
                    targetRect ?: lastKnownShelfRectRef[0]
                }
            } else {
                startRect
            }
        }
        val shelfStackCornerPx = with(rootDensity) {
            (if (shelfIsGrid3State.value) 10.dp else 12.dp).toPx()
        }
        val annotationWallCornerPx = with(rootDensity) {
            (launchAnnotationSpecState?.value?.doubleBackWallCornerDp ?: 18.dp).toPx()
        }
        val resolveEffectiveStartCornerPx: () -> Float = {
            if (
                activeReaderBookIdState.value == null &&
                launchedFromAnnotationZoomState.value &&
                !annotZoomOpenState.value
            ) {
                heroFlightLerpFloat(startCornerPx, annotationWallCornerPx, doubleBackRetargetAnim.value.coerceIn(0f, 1f))
            } else if (
                activeReaderBookIdState.value == null &&
                launchedFromSeriesSheetState.value &&
                !shelfSeriesSheetOpenState.value
            ) {
                heroFlightLerpFloat(startCornerPx, shelfStackCornerPx, doubleBackRetargetAnim.value.coerceIn(0f, 1f))
            } else {
                startCornerPx
            }
        }
        val baseScale = (startRect.width / screenW).coerceIn(0.28f, 0.94f)
        val dynamicBoundsShape = remember(startRect, screenW, screenH, startCornerPx, shelfStackCornerPx, deviceCornerPx) {
            HeroDynamicReaderBoundsShape(
                startRectProvider = resolveLiveStartRect,
                screenW = screenW,
                screenH = screenH,
                startCornerPxProvider = resolveEffectiveStartCornerPx,
                endCornerPx = deviceCornerPx,
                xProgressProvider = { heroExpandX.value },
                yProgressProvider = { heroExpandY.value },
            )
        }

        val heroContext = androidx.compose.ui.platform.LocalContext.current
        val coverThumb = remember(
            readerBook.id,
            readerBook.coverPath,
            launchSlotKindState.value,
            CoverAssetCache.versionTick,
            palette,
            style.convertAppTraditionalToSimplified,
        ) {
            val baseThumb = if (launchSlotKindState.value == HeroLandingSlotKind.StatsPosterTile) {
                val realStatsThumb = if (readerBook.format != com.squartor.reader.model.BookFormat.txt) {
                    CoverAssetCache.getRawCoverBitmap(readerBook.id)?.takeIf { !it.isRecycled }?.asImageBitmap()
                        ?: CoverAssetCache.getThumb(readerBook.id)
                        ?: readerBook.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
                } else {
                    null
                }
                realStatsThumb ?: com.squartor.reader.ui.screens.StatsTypographicCoverCache.getOrCreate(
                    book = readerBook,
                    palette = palette,
                    convertToSimplified = style.convertAppTraditionalToSimplified,
                )
            } else {
                CoverAssetCache.getThumb(readerBook.id)
                    ?: readerBook.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
            }
            baseThumb ?: readerBook.remoteComicMeta?.let { meta ->
                com.squartor.reader.comic.VeneraSourceRepository.getInstance(heroContext)
                    .getCachedCoverBitmap(meta.sourceKey, meta.coverUrl)
                    ?.asImageBitmap()
                    ?.also { img ->
                        readerBook.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.put(it, img) }
                    }
            }
        }
        val readerUsesBookCoverTheme = style.themeColorSource == ThemeColorSource.bookCover
        val readerCoverVersionTick = if (readerUsesBookCoverTheme) CoverAssetCache.versionTick else 0
        val readerBookThemeSeed = remember(
            readerBook.id,
            readerBook.coverPath,
            readerCoverVersionTick,
            readerUsesBookCoverTheme,
            dynamicSeed,
        ) {
            if (!readerUsesBookCoverTheme) {
                null
            } else {
                CoverAssetCache.getExtractedCoverColor(readerBook)
                    ?: dynamicSeed
                    ?: AppThemeId.wallpaper.seedColor
            }
        }
        val targetReaderThemePalette = remember(
            style,
            isLight,
            readerUsesBookCoverTheme,
            readerBookThemeSeed,
            palette,
        ) {
            if (!readerUsesBookCoverTheme || readerBookThemeSeed == null) {
                palette
            } else {
                style.resolvePalette(isLight = isLight, dynamicSeedColor = readerBookThemeSeed)
            }
        }
        val targetReaderPaperBg = remember(
            effectiveReaderStyle.readerBackground,
            effectiveReaderStyle.autoNightPaper,
            targetReaderThemePalette,
        ) {
            if (effectiveReaderStyle.readerBackground == ReaderBackgroundId.theme) {
                resolveThemeReaderPalette(targetReaderThemePalette).background
            } else {
                val base = effectiveReaderStyle.readerPalette
                if (effectiveReaderStyle.autoNightPaper && !targetReaderThemePalette.isLight) {
                    when (base.id) {
                        ReaderBackgroundId.paper -> readerPalettes[ReaderBackgroundId.warm]?.background ?: base.background
                        ReaderBackgroundId.green -> readerPalettes[ReaderBackgroundId.black]?.background ?: base.background
                        else -> base.background
                    }
                } else {
                    base.background
                }
            }
        }
        val readerPaperBgState = animateColorAsState(
            targetValue = targetReaderPaperBg,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "readerPaperBgMorph",
        )

        val hasHeroCoverOverlay = srcRect != null
        if (hasHeroCoverOverlay) {
            // 桌面级分轴直开/收拢 morph：封面保持完整原比例，EPUB 封面页 1:1 像素级直飞页内图框，正文页以纸面托底干净溶出
            val coverAspect = remember(readerBook.id, readerBook.coverPath, coverThumb) {
                if (coverThumb != null || !readerBook.coverPath.isNullOrBlank()) {
                    CoverAssetCache.resolveCoverAspectCachedOnly(readerBook, coverThumb)
                } else {
                    (startRect.width / startRect.height.coerceAtLeast(1f)).coerceIn(0.55f, 0.85f)
                }
            }
            val fitW = screenW.coerceAtLeast(1f)
            val fitH = (fitW / coverAspect).coerceAtLeast(1f)
            val fitWidthDp = with(rootDensity) { fitW.roundToInt().coerceAtLeast(1).toDp() }
            val fitHeightDp = with(rootDensity) { fitH.roundToInt().coerceAtLeast(1).toDp() }
            val resolveCloseSeriesStackFade: () -> Float = {
                val closingId = retainedReaderBookIdState.value
                if (
                    activeReaderBookIdState.value == null &&
                    launchedFromSeriesSheetState.value &&
                    closingId != null &&
                    selectedTabState.intValue == 1 &&
                    !shelfSeriesSheetOpenState.value
                ) {
                    shelfClosingAlphaResolverState.value?.invoke(closingId)?.coerceIn(0f, 1f) ?: 1f
                } else {
                    1f
                }
            }

            val isClosingNow = activeReaderBookIdState.value == null
            val seamlessState = rememberHeroSeamlessCoverFlightState(
                readerBook = readerBook,
                screenW = screenW,
                screenH = screenH,
                rootDensity = rootDensity,
                coverAspect = coverAspect,
                effectiveReaderStyle = effectiveReaderStyle,
                targetReaderThemePalette = targetReaderThemePalette,
                isClosingNow = isClosingNow,
                readerExpandSettledState = readerExpandSettledState,
                readerFirstContentReadyState = readerFirstContentReadyState,
            )
            val isAnnotationCardLaunch = launchSlotKindState.value == HeroLandingSlotKind.AnnotationCard
            val annotationHeroSpec = if (isAnnotationCardLaunch) launchAnnotationSpecState?.value else null
            val resolveIsSeamlessActive: () -> Boolean = {
                !isAnnotationCardLaunch &&
                    !showMissingSourceInsideHero &&
                    seamlessState.isSeamlessActive(isOpen = activeReaderBookIdState.value != null)
            }
            val resolveLiveCoverBitmap = {
                seamlessState.resolveLiveCoverBitmap(isOpen = activeReaderBookIdState.value != null)
            }

            var mountedReaderForSession by remember(readerBook.id) {
                mutableStateOf(
                    activeReaderBookIdState.value != null &&
                        (heroMountReaderState.value || readerExpandSettledState.value || readerContentReveal.value > 0.001f),
                )
            }
            if (activeReaderBookIdState.value != null &&
                (heroMountReaderState.value || readerExpandSettledState.value || readerContentReveal.value > 0.001f)
            ) {
                mountedReaderForSession = true
            }

            // Capture the pre-close reveal fraction on the exact frame closing begins so non-seamless
            // close text dissolution (`0.88 -> 0.48`) isn't clipped prematurely by the 115ms reveal tween,
            // while still staying 0 if a cold open was cancelled before content ever became ready.
            var wasClosingForReveal by remember(readerBook.id) { mutableStateOf(isClosingNow) }
            var closeEntryReveal by remember(readerBook.id) { mutableFloatStateOf(1f) }
            if (isClosingNow && !wasClosingForReveal) {
                closeEntryReveal = readerContentReveal.value.coerceIn(0f, 1f)
                wasClosingForReveal = true
            } else if (!isClosingNow && wasClosingForReveal) {
                wasClosingForReveal = false
                closeEntryReveal = 1f
            }

            // 关书期阅读器延后卸载：仅吸收触摸；正文已溶出(或 seamless 且 liveCoverBitmap 就绪)且 Hero 飞过一半后，
            // 再在下一帧卸载 ReaderScreen 并释放 freeze layer，避免“关书首帧同帧 dispose + 全屏离屏层释放”的尖峰。
            var readerClosingUnmounted by remember(readerBook.id) { mutableStateOf(false) }
            LaunchedEffect(readerBook.id, isClosingNow) {
                if (!isClosingNow) {
                    readerClosingUnmounted = false
                    return@LaunchedEffect
                }
                snapshotFlow {
                    val tAvgNow = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                    if (resolveIsSeamlessActive()) {
                        (resolveLiveCoverBitmap() != null || readerContentReveal.value <= 0.02f) && tAvgNow < 0.55f
                    } else if (isAnnotationCardLaunch && annotationHeroSpec != null) {
                        // 正文在 0.86->0.30 与标注卡 (0.66->0.22) 平滑交叠，0.26 后安全卸载阅读器交由冻结标注卡落槽
                        tAvgNow <= 0.26f
                    } else if (isAnnotationCardLaunch) {
                        tAvgNow <= 0.03f
                    } else {
                        tAvgNow <= NON_SEAMLESS_CLOSE_TEXT_FADE_END - 0.02f
                    }
                }.first { it }
                withFrameNanos { }
                readerClosingUnmounted = true
            }

            val readerImmersiveReady by remember(activeReaderBookIdState.value) {
                derivedStateOf {
                    activeReaderBookIdState.value != null &&
                        readerExpandSettledState.value &&
                        readerContentReveal.value >= 0.99f
                }
            }

            val resolveHeroCoverAlpha: () -> Float = {
                if (isAnnotationCardLaunch || isFadeClosingToDetailState.value) {
                    0f
                } else {
                    val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                    val tAvgNow = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                    if (resolveIsSeamlessActive()) {
                        if (activeReaderBookIdState.value != null) {
                            if (seamlessState.seamlessOverlayDismissed) 0f else 1f
                        } else if (resolveLiveCoverBitmap() != null || !mountedReaderForSession) {
                            1f
                        } else {
                            1f - heroFlightSmoothstep01(revealT)
                        }
                    } else if (activeReaderBookIdState.value != null) {
                        if (readerBook.format == com.squartor.reader.model.BookFormat.webComic) {
                            // Cold random online comic without prefetched Page 1: gracefully dissolve the small
                            // low-res thumbnail during the first half of expansion (`tAvg = 0.08..0.44`) into clean
                            // Reader paper + frosted skeleton — NEVER blowing up a 200px cover to 1080px blurry!
                            (1f - heroFlightSmoothstep01(((tAvgNow - 0.08f) / 0.36f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
                        } else if (coverThumb == null && resolveLiveCoverBitmap() == null) {
                            // Coverless book (TypographicCoverPlaceholder): fill the expanding card edge-to-edge
                            // while reader paper reaches full opacity (`tAvg = 0.00..0.12`), then dissolve smoothly
                            // into solid reader paper (`tAvg = 0.12..0.42`) instead of lingering as a floating
                            // blank grey placeholder box while async chapters load.
                            (1f - heroFlightSmoothstep01(((tAvgNow - 0.12f) / 0.30f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
                        } else {
                            computeNonSeamlessLoadingAwareCoverAlpha(
                                closing = false,
                                tAvg = tAvgNow,
                                revealT = revealT,
                            )
                        }
                    } else {
                        if (mountedReaderForSession) {
                            computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = tAvgNow)
                        } else {
                            1f
                        }
                    }
                }
            }
            val resolveHeroCoverCompositeAlpha: () -> Float = {
                val baseAlpha = resolveHeroCoverAlpha() * resolveCloseSeriesStackFade()
                val siblingDoubleBackWhileSeriesRendered = activeReaderBookIdState.value == null &&
                    launchedFromSeriesSheetState.value &&
                    !shelfSeriesSheetOpenState.value &&
                    shelfSeriesSheetRenderedState.value &&
                    shelfSeriesLeadBookResolverState.value?.invoke(readerBook.id)?.id
                        ?.let { leadId -> leadId != readerBook.id } == true
                if (siblingDoubleBackWhileSeriesRendered) {
                    val tuckFade = 1f - heroFlightSmoothstep01((doubleBackRetargetAnim.value - 0.35f) / 0.50f)
                    baseAlpha * tuckFade
                } else {
                    baseAlpha
                }
            }

            val seriesClipCornerPx = with(rootDensity) { 28.dp.toPx() }
            val seriesClipPath = remember { Path() }
            val cachedSeriesClipRectState = remember(readerBook.id) { arrayOfNulls<Rect>(1) }
            val cachedSeriesClipOpenKey = remember(readerBook.id) { arrayOfNulls<Boolean>(1) }
            val resolveHeroSeriesClipRect: () -> Rect? = {
                val bookIdForClip = activeReaderBookIdState.value ?: retainedReaderBookIdState.value
                if (
                    launchedFromSeriesSheetState.value &&
                    shelfSeriesSheetOpenState.value &&
                    bookIdForClip != null &&
                    selectedTabState.intValue == 1 &&
                    !showStatsDetailState.value &&
                    !showImportPageState.value
                ) {
                    val tAvgClip = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                    if (tAvgClip < 0.35f) {
                        val isOpeningPhase = activeReaderBookIdState.value != null
                        val cached = cachedSeriesClipRectState[0]
                        if (cached != null && cachedSeriesClipOpenKey[0] == isOpeningPhase) {
                            cached
                        } else {
                            val resolved = shelfClipBoundsResolverState.value?.invoke(bookIdForClip)
                                ?.takeIf { it.width >= 20f && it.height >= 20f }
                            if (resolved != null) {
                                cachedSeriesClipRectState[0] = resolved
                                cachedSeriesClipOpenKey[0] = isOpeningPhase
                            }
                            resolved
                        }
                    } else {
                        null
                    }
                } else {
                    cachedSeriesClipRectState[0] = null
                    cachedSeriesClipOpenKey[0] = null
                    null
                }
            }

            val isDoubleBackSeriesClosing = activeReaderBookIdState.value == null &&
                launchedFromSeriesSheetState.value &&
                !shelfSeriesSheetOpenState.value
            val effectiveLandingSlotKind = if (isDoubleBackSeriesClosing) {
                if (shelfIsGrid3State.value) HeroLandingSlotKind.ShelfGrid3 else HeroLandingSlotKind.ShelfList
            } else {
                launchSlotKindState.value
            }
            // Only crossfade a sibling volume into `doubleBackLeadBook` (Vol 1) when the Series modal
            // has already unmounted (`!shelfSeriesSheetRenderedState.value`). While `ShelfSeriesModal`
            // is still rendered, its `[child 3]` one-shot layer already flies the real Vol 1 continuously
            // into the Shelf stack — crossfading a sibling volume into a second Vol 1 on z=70f creates a duplicate cover!
            val doubleBackLeadBook = if (isDoubleBackSeriesClosing && !shelfSeriesSheetRenderedState.value) {
                shelfSeriesLeadBookResolverState.value?.invoke(readerBook.id)
            } else {
                null
            }
            val effectiveLandingBook = doubleBackLeadBook ?: readerBook

            val isMangaTargetBook = readerBook.format == com.squartor.reader.model.BookFormat.webComic ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(readerBook)
            val liveSeamlessTargetRect = seamlessState.liveCoverTargetRect
            val isFullBleedTopMangaTarget = isMangaTargetBook &&
                liveSeamlessTargetRect != null &&
                liveSeamlessTargetRect.top <= 4f &&
                liveSeamlessTargetRect.width >= screenW * 0.98f
            val targetCoverCornerPx = when {
                isFullBleedTopMangaTarget -> deviceCornerPx
                isMangaTargetBook -> 0f
                else -> with(rootDensity) { 10.dp.toPx() }
            }
            val showcaseCornerPx = with(rootDensity) { 12.dp.toPx() }
            val frameGeometry = remember(readerBook.id, fitW, fitH, startRect, startCornerPx, deviceCornerPx) {
                HeroFrameGeometry()
            }
            val resolveCoverBoxState: (FloatArray) -> Boolean = { out ->
                computeHeroCoverBoxFrameState(
                    out = out,
                    frameGeometry = frameGeometry,
                    tx = heroExpandX.value.coerceIn(0f, 1f),
                    ty = heroExpandY.value.coerceIn(0f, 1f),
                    closing = activeReaderBookIdState.value == null,
                    isSeamlessActive = resolveIsSeamlessActive(),
                    targetRect = seamlessState.liveCoverTargetRect,
                    seamlessBlendRaw = seamlessState.seamlessBlendAnim.value,
                    retarget = doubleBackRetargetAnim.value,
                    revealT = readerContentReveal.value.coerceIn(0f, 1f),
                    screenW = screenW,
                    screenH = screenH,
                    fitW = fitW,
                    fitH = fitH,
                    coverAspect = coverAspect,
                    deviceCornerPx = deviceCornerPx,
                    targetCoverCornerPx = targetCoverCornerPx,
                    showcaseCornerPx = showcaseCornerPx,
                    resolveLiveStartRect = resolveLiveStartRect,
                    resolveEffectiveStartCornerPx = resolveEffectiveStartCornerPx,
                    flushCardFillCoverOnOpen = readerBook.format == com.squartor.reader.model.BookFormat.webComic ||
                        (coverThumb == null && resolveLiveCoverBitmap() == null),
                )
            }
            val latestResolveCoverBoxState = rememberUpdatedState(resolveCoverBoxState)

            val heroGlowBitmap = remember { ShelfBookGlowBitmapCache.get() }
            val extractedCoverAccent = remember(effectiveLandingBook.id, effectiveLandingBook.coverPath, CoverAssetCache.versionTick) {
                CoverAssetCache.getExtractedCoverColor(effectiveLandingBook)
            }
            val shelfGlowAccent = remember(extractedCoverAccent, isLight) {
                resolveCoverShelfAccent(rawCoverColor = extractedCoverAccent, isLight = isLight)
            }
            val heroGlowColorFilter = remember(shelfGlowAccent, isLight) {
                val glowColor = shelfGlowAccent ?: (if (isLight) Color(0xFF64748B) else Color(0xFF94A3B8))
                ColorFilter.tint(glowColor)
            }
            val activeDetailAuraPrimary = if (effectiveLandingSlotKind == HeroLandingSlotKind.ComicDetailCover) {
                homeFlipHost?.activeDetailAuraPrimaryState?.value
            } else {
                null
            }
            val slotAmbientColor = remember(effectiveLandingBook.id, readerCoverVersionTick, palette, activeDetailAuraPrimary) {
                activeDetailAuraPrimary ?: CoverAssetCache.getAmbientColor(effectiveLandingBook, 0, palette)
            }
            val slotShadowConfig = remember(effectiveLandingSlotKind, isLight, slotAmbientColor) {
                resolveHeroSlotShadowConfig(
                    slotKind = effectiveLandingSlotKind,
                    isLight = isLight,
                    readingNowAmbientColor = slotAmbientColor,
                )
            }
            // Tab 1 Shelf Row-4 bottom-band dimming model (exact 1:1 mirror of ShelfBookGridPager's
            // `alpha = 0.70f` peeking next page + MainListBottomScrollEdgeFadeHost 0.80f Light / 0.95f Dark):
            // eliminates the instant Frame-0 bright flash and landing dark snap on 4th-row local books!
            val shelfNavBottomDp = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
            val shelfCanvasBg = palette.unifiedCanvasBackground
            val isShelfBottomBandLanding = launchOriginTabState.intValue == 1 &&
                !launchedFromSeriesSheetState.value &&
                !shelfSeriesSheetOpenState.value &&
                (effectiveLandingSlotKind == HeroLandingSlotKind.ShelfGrid3 ||
                    effectiveLandingSlotKind == HeroLandingSlotKind.ShelfList)
            val isRecentReadingBottomBandLanding = !launchedFromSeriesSheetState.value &&
                (effectiveLandingSlotKind == HeroLandingSlotKind.RecentReadingGrid ||
                    effectiveLandingSlotKind == HeroLandingSlotKind.RecentReadingList)
            val isBottomBandLanding = isShelfBottomBandLanding || isRecentReadingBottomBandLanding
            val shelfHasMiniDock = isShelfBottomBandLanding &&
                (LocalSharedTopChromeHost.current?.tab1MiniDockVisible == true)
            val (shelfFadeColor, shelfFadePeakAlpha, shelfFadeExtraDp) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
                useShelfSpec = true,
                isLight = isLight,
                unifiedCanvasBackground = shelfCanvasBg,
                miniDockOnly = isRecentReadingBottomBandLanding,
                hasMiniDock = shelfHasMiniDock,
            )
            val shelfBottomFadeHeightPx = if (isBottomBandLanding) {
                with(rootDensity) { (shelfNavBottomDp + shelfFadeExtraDp.dp).toPx() }
            } else {
                0f
            }
            val bottomDockTopPx = remember(screenH, shelfNavBottomDp, rootDensity, isRecentReadingBottomBandLanding) {
                val barHPx = with(rootDensity) {
                    (if (isRecentReadingBottomBandLanding) 44.dp else 62.dp).toPx()
                }
                val dockBottomPx = with(rootDensity) {
                    com.squartor.reader.ui.glass.computeMainDockBottomDp(shelfNavBottomDp).toPx()
                }
                (screenH - dockBottomPx - barHPx).coerceAtLeast(0f)
            }
            val shelfBottomFadeBrush = remember(
                isBottomBandLanding,
                shelfBottomFadeHeightPx,
                shelfFadeColor,
                shelfFadePeakAlpha,
                screenH,
                isLight,
            ) {
                if (isBottomBandLanding && shelfBottomFadeHeightPx > 1f) {
                    val positions = if (isLight) {
                        com.squartor.reader.ui.screens.UNIFIED_BOTTOM_FADE_LIGHT_POSITIONS
                    } else {
                        com.squartor.reader.ui.screens.UNIFIED_BOTTOM_FADE_POSITIONS
                    }
                    val weights = if (isLight) {
                        com.squartor.reader.ui.screens.UNIFIED_BOTTOM_FADE_LIGHT_WEIGHTS
                    } else {
                        com.squartor.reader.ui.screens.UNIFIED_BOTTOM_FADE_DARK_WEIGHTS
                    }
                    val stops = Array(positions.size) { i ->
                        positions[i] to shelfFadeColor.copy(
                            alpha = (shelfFadePeakAlpha * weights[i]).coerceIn(0f, 1f),
                        )
                    }
                    Brush.verticalGradient(
                        colorStops = stops,
                        startY = (screenH - shelfBottomFadeHeightPx).coerceAtLeast(0f),
                        endY = screenH,
                    )
                } else {
                    null
                }
            }
            val resolveShelfRestingSlotAlpha: () -> Float = {
                if (!isShelfBottomBandLanding) {
                    1f
                } else if (activeReaderBookIdState.value == null) {
                    (shelfSlotRestingAlphaResolverState.value?.invoke(effectiveLandingBook.id)
                        ?: launchRestingSlotAlphaState.floatValue).coerceIn(0.4f, 1f)
                } else {
                    launchRestingSlotAlphaState.floatValue.coerceIn(0.4f, 1f)
                }
            }
            val resolveShelfShadowAndGlowAttenuation: (Boolean) -> Float = { suppressWhenDockOverlaps ->
                if (!isBottomBandLanding) {
                    1f
                } else {
                    val tAvg = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                    val veilBlend = com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(
                        progress = tAvg,
                        closing = activeReaderBookIdState.value == null,
                    )
                    if (veilBlend <= 0.003f) {
                        1f
                    } else {
                        val sr = resolveLiveStartRect()
                        val bottomScrimA = com.squartor.reader.ui.screens.computeUnifiedBottomDockFadeAlphaAtY(
                            yPx = sr.center.y,
                            screenHeightPx = screenH,
                            scrimHeightPx = shelfBottomFadeHeightPx,
                            peakAlpha = shelfFadePeakAlpha,
                            isLight = isLight,
                        )
                        val dockOverlap = suppressWhenDockOverlaps && sr.bottom > bottomDockTopPx
                        val baseAtRest = if (dockOverlap) 0f else (1f - bottomScrimA).coerceIn(0f, 1f)
                        val restAlpha = resolveShelfRestingSlotAlpha()
                        val liftT = (1f - veilBlend).coerceIn(0f, 1f)
                        heroFlightLerpFloat(baseAtRest * restAlpha, 1f, liftT)
                    }
                }
            }

            // [0.8] 预烘焙纯外缘柔和投影九宫格（置于外框卡片之下，系列列表/网格归位同源绘制 0 阴影闪现）
            val isSeriesModalInlineShadow = launchedFromSeriesSheetState.value && !isDoubleBackSeriesClosing
            if (!isSeriesModalInlineShadow || slotShadowConfig.elevationDp > 0.1f) {
                val heroCardPadPx = with(rootDensity) { 13.dp.toPx() }
                val heroCardCornerPx = with(rootDensity) { 22.dp.toPx() }
                val seriesModalCornerPx = with(rootDensity) { 26.dp.toPx() }
                val heroCardMarginPx = with(rootDensity) { 20.dp.toPx() }
                HeroBackdropPrebakedShadowLayer(
                    rootDensity = rootDensity,
                    isLight = isLight,
                    slotShadowConfig = slotShadowConfig,
                    heroExpandX = heroExpandX,
                    heroExpandY = heroExpandY,
                    resolveCloseSeriesStackFade = {
                        resolveCloseSeriesStackFade() * resolveShelfShadowAndGlowAttenuation(true)
                    },
                    resolveCoverBoxState = resolveCoverBoxState,
                    resolveLandingClipRect = when {
                        isSeriesModalInlineShadow -> resolveHeroSeriesClipRect
                        effectiveLandingSlotKind == HeroLandingSlotKind.ReadingNowHero -> {
                            {
                                val sr = resolveLiveStartRect()
                                Rect(
                                    left = (sr.left - heroCardPadPx).coerceAtLeast(0f),
                                    top = (sr.top - heroCardPadPx).coerceAtLeast(0f),
                                    right = (screenW - heroCardMarginPx).coerceAtLeast(sr.right + heroCardPadPx),
                                    bottom = (sr.bottom + heroCardPadPx).coerceAtMost(screenH),
                                )
                            }
                        }
                        else -> null
                    },
                    landingClipCornerPx = if (isSeriesModalInlineShadow) seriesModalCornerPx else heroCardCornerPx,
                )
            }

            // [0.9] 书架列表与九宫格起落位氛围微光 + 连退归槽时的物理阶梯/顶露叠册层
            if ((!launchedFromSeriesSheetState.value || isDoubleBackSeriesClosing) &&
                (effectiveLandingSlotKind == HeroLandingSlotKind.ShelfList ||
                    effectiveLandingSlotKind == HeroLandingSlotKind.ShelfGrid3)
            ) {
                HeroBackdropShelfGlowAndStackLayer(
                    isGrid3Landing = effectiveLandingSlotKind == HeroLandingSlotKind.ShelfGrid3,
                    isDoubleBackSeriesClosing = isDoubleBackSeriesClosing,
                    isLight = isLight,
                    shelfGlowAccent = shelfGlowAccent,
                    heroGlowBitmap = heroGlowBitmap,
                    heroGlowColorFilter = heroGlowColorFilter,
                    activeReaderBookIdState = activeReaderBookIdState,
                    heroExpandX = heroExpandX,
                    heroExpandY = heroExpandY,
                    resolveHeroCoverCompositeAlpha = resolveHeroCoverCompositeAlpha,
                    resolveCoverBoxState = resolveCoverBoxState,
                    resolveBottomFadeAttenuation = { resolveShelfShadowAndGlowAttenuation(false) },
                )
            }

            // [1 + 2] 统一硬件物理 R 角裁剪卡片容器：内含 [0.95] 纸面、[1] 阅读器冻结/活态层、[2] 封面飞行展示层
            val cardShapeScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
            val heroCardBoundsShape = remember {
                HeroDynamicCoverRectShape { outRect ->
                    latestResolveCoverBoxState.value(cardShapeScratch)
                    outRect[0] = cardShapeScratch[HeroGeo.CARD_LEFT]
                    outRect[1] = cardShapeScratch[HeroGeo.CARD_TOP]
                    outRect[2] = cardShapeScratch[HeroGeo.CARD_LEFT] + cardShapeScratch[HeroGeo.CARD_W]
                    outRect[3] = cardShapeScratch[HeroGeo.CARD_TOP] + cardShapeScratch[HeroGeo.CARD_H]
                    outRect[4] = cardShapeScratch[HeroGeo.CARD_CORNER]
                    true
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .then(
                        if (launchedFromSeriesSheetState.value) {
                            Modifier
                                .heroSeriesModalEdgeBlurFade(
                                    resolveModalClipRect = resolveHeroSeriesClipRect,
                                    expandAverageProgressProvider = {
                                        ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                                    },
                                )
                                .drawWithContent {
                                    val modalClipRect = resolveHeroSeriesClipRect()
                                    if (modalClipRect != null) {
                                        val tx = heroExpandX.value.coerceIn(0f, 1f)
                                        val ty = heroExpandY.value.coerceIn(0f, 1f)
                                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                                        val clipT = heroFlightSmoothstep01(tAvg / 0.35f)
                                        val cLeft = heroFlightLerpFloat(modalClipRect.left, 0f, clipT)
                                        val cTop = heroFlightLerpFloat(modalClipRect.top, 0f, clipT)
                                        val cRight = heroFlightLerpFloat(modalClipRect.right, screenW, clipT)
                                        val cBottom = heroFlightLerpFloat(modalClipRect.bottom, screenH, clipT)
                                        val cRadius = heroFlightLerpFloat(seriesClipCornerPx, 0f, clipT)
                                        seriesClipPath.rewind()
                                        seriesClipPath.addRoundRect(
                                            RoundRect(
                                                left = cLeft,
                                                top = cTop,
                                                right = cRight,
                                                bottom = cBottom,
                                                cornerRadius = CornerRadius(cRadius, cRadius),
                                            ),
                                        )
                                        clipPath(seriesClipPath) {
                                            this@drawWithContent.drawContent()
                                        }
                                    } else {
                                        drawContent()
                                    }
                                }
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        val tx = heroExpandX.value.coerceIn(0f, 1f)
                        val ty = heroExpandY.value.coerceIn(0f, 1f)
                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                        val fullyExpanded = tx >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                            ty >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                        val stackFade = resolveCloseSeriesStackFade()
                        val annotationFade = if (isAnnotationCardLaunch && annotationHeroSpec == null) {
                            val fadeSpan = if (activeReaderBookIdState.value == null) 0.09f else 0.08f
                            heroFlightSmoothstep01((tAvg / fadeSpan).coerceIn(0f, 1f))
                        } else {
                            1f
                        }
                        val fadeToDetailAlpha = if (isFadeClosingToDetailState.value) {
                            heroFlightSmoothstep01(readerContentReveal.value.coerceIn(0f, 1f))
                        } else {
                            1f
                        }
                        val combinedAlpha = stackFade * annotationFade * fadeToDetailAlpha
                        if (isFadeClosingToDetailState.value) {
                            val s = heroFlightLerpFloat(0.965f, 1f, readerContentReveal.value.coerceIn(0f, 1f))
                            transformOrigin = TransformOrigin.Center
                            translationX = 0f
                            translationY = 0f
                            scaleX = s
                            scaleY = s
                        } else {
                            val wallRect = if (
                                activeReaderBookIdState.value == null &&
                                launchedFromAnnotationZoomState.value &&
                                !annotZoomOpenState.value
                            ) {
                                launchAnnotationWallSourceRectState.value
                            } else {
                                null
                            }
                            val over = (doubleBackRetargetAnim.value - 1f).coerceIn(0f, 0.08f)
                            if (
                                wallRect != null &&
                                over > 0.0005f &&
                                wallRect.width > 1f &&
                                wallRect.height > 1f &&
                                size.width > 1f &&
                                size.height > 1f
                            ) {
                                val u = 1f + over
                                val extLeft = heroFlightLerpFloat(startRect.left, wallRect.left, u)
                                val extTop = heroFlightLerpFloat(startRect.top, wallRect.top, u)
                                val extRight = heroFlightLerpFloat(startRect.right, wallRect.right, u)
                                val extBottom = heroFlightLerpFloat(startRect.bottom, wallRect.bottom, u)
                                transformOrigin = TransformOrigin(
                                    (wallRect.center.x / size.width).coerceIn(0f, 1f),
                                    (wallRect.center.y / size.height).coerceIn(0f, 1f),
                                )
                                translationX = (extLeft + extRight) * 0.5f - wallRect.center.x
                                translationY = (extTop + extBottom) * 0.5f - wallRect.center.y
                                scaleX = ((extRight - extLeft) / wallRect.width).coerceIn(0.86f, 1.08f)
                                scaleY = ((extBottom - extTop) / wallRect.height).coerceIn(0.86f, 1.08f)
                            } else {
                                transformOrigin = TransformOrigin.Center
                                translationX = 0f
                                translationY = 0f
                                scaleX = 1f
                                scaleY = 1f
                            }
                        }
                        shape = if (fullyExpanded) RectangleShape else heroCardBoundsShape
                        clip = !fullyExpanded
                        alpha = combinedAlpha
                        compositingStrategy = if (combinedAlpha in 0.004f..0.996f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                    },
            ) {
                // [0.95] 独立纸底叶节点（标注卡共享容器变形时在卡片底色与阅读纸底之间平滑插值）
                HeroBackdropPaperFillLeaf(
                    activeReaderBookIdState = activeReaderBookIdState,
                    isAnnotationCardLaunch = isAnnotationCardLaunch,
                    annotationCardBgColor = annotationHeroSpec?.cardBgColor,
                    heroExpandX = heroExpandX,
                    heroExpandY = heroExpandY,
                    readerContentReveal = readerContentReveal,
                    readerPaperBgState = readerPaperBgState,
                    resolveCoverBoxState = resolveCoverBoxState,
                )

                // [1] 阅读器正文层（含开/关双相 GPU 离屏冻结层）
                if (mountedReaderForSession && !readerClosingUnmounted) {
                    val latestHeroCoverTargetCb by rememberUpdatedState { src: String?, rect: Rect? ->
                        val tAvgNow = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                        val isPage0Target = readerBook.currentChapterIndex == 0 && readerBook.currentPage == 0
                        seamlessState.onHeroCoverTargetChanged(
                            src = src,
                            rect = rect,
                            isPage0Target = isPage0Target,
                            isOpen = activeReaderBookIdState.value != null,
                            tAvgNow = tAvgNow,
                        )
                    }
                    val stableOnHeroCoverTargetChanged = remember {
                        { src: String?, rect: Rect? -> latestHeroCoverTargetCb(src, rect) }
                    }
                    HeroFrozenReaderContentLayer(
                        readerBookId = readerBook.id,
                        isClosingNow = isClosingNow,
                        hasHeroCoverOverlay = hasHeroCoverOverlay,
                        isBitmapOnlyReader = readerBook.format == com.squartor.reader.model.BookFormat.pdf ||
                            com.squartor.reader.data.BookMangaDetector.isMangaBook(readerBook),
                        isScrollViewport = !effectiveReaderStyle.readingFlow.isPaged,
                        isAnnotationCardLaunch = isAnnotationCardLaunch,
                        hasAnnotationHeroSpec = annotationHeroSpec != null,
                        screenW = screenW,
                        screenH = screenH,
                        closeEntryReveal = closeEntryReveal,
                        activeReaderBookIdState = activeReaderBookIdState,
                        readerFirstContentReadyState = readerFirstContentReadyState,
                        heroExpandX = heroExpandX,
                        heroExpandY = heroExpandY,
                        readerContentReveal = readerContentReveal,
                        resolveIsSeamlessActive = resolveIsSeamlessActive,
                        resolveLiveCoverBitmap = resolveLiveCoverBitmap,
                        resolveCoverBoxState = resolveCoverBoxState,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            renderReaderWithMissingOverlay(
                                targetReaderThemePalette,
                                readerImmersiveReady,
                                isClosingNow,
                                false,
                                if (
                                    activeReaderBookIdState.value != null &&
                                    resolveIsSeamlessActive() &&
                                    !seamlessState.seamlessHandedOff
                                ) {
                                    seamlessState.liveCoverTargetSrc
                                } else {
                                    null
                                },
                                stableOnHeroCoverTargetChanged,
                                launchAnnotationJumpTargetState?.value
                                    ?.takeIf { it.bookId == readerBook.id }
                                    ?.charOffset
                                    ?: -1,
                            )
                        }
                    }
                }

                // [2] Hero 封面展示层 / 标注卡片共享容器变形层（二选一，零重影）
                if (annotationHeroSpec != null) {
                    HeroAnnotationCardMorphLayer(
                        spec = annotationHeroSpec,
                        startRect = startRect,
                        rootDensity = rootDensity,
                        activeReaderBookIdState = activeReaderBookIdState,
                        heroExpandX = heroExpandX,
                        heroExpandY = heroExpandY,
                        readerContentReveal = readerContentReveal,
                        resolveCoverBoxState = resolveCoverBoxState,
                        doubleBackWallRect = if (launchedFromAnnotationZoomState.value) {
                            launchAnnotationWallSourceRectState.value
                        } else {
                            null
                        },
                        doubleBackRetargetAnim = if (launchedFromAnnotationZoomState.value) {
                            doubleBackRetargetAnim
                        } else {
                            null
                        },
                    )
                } else {
                    HeroCoverFlightDisplayLayer(
                        readerBook = readerBook,
                        doubleBackLeadBook = doubleBackLeadBook,
                        coverThumb = coverThumb,
                        liveCoverBitmap = resolveLiveCoverBitmap(),
                        liveCoverTargetRect = seamlessState.liveCoverTargetRect,
                        coverAspect = coverAspect,
                        screenW = screenW,
                        fitW = fitW,
                        fitH = fitH,
                        fitWidthDp = fitWidthDp,
                        fitHeightDp = fitHeightDp,
                        startRect = startRect,
                        startCornerDp = startCornerDp,
                        rootDensity = rootDensity,
                        landingPalette = palette,
                        activeReaderBookIdState = activeReaderBookIdState,
                        heroExpandX = heroExpandX,
                        heroExpandY = heroExpandY,
                        doubleBackRetargetAnim = doubleBackRetargetAnim,
                        resolveHeroCoverAlpha = resolveHeroCoverAlpha,
                        resolveCoverBoxState = resolveCoverBoxState,
                    )
                }
            }

            // [2.5] 落地边框与书脊压痕装饰层（置于裁剪卡片之上，仅起落点附近淡出/淡入）
            HeroLandingChromeDecorationLayer(
                effectiveLandingBook = effectiveLandingBook,
                effectiveLandingSlotKind = effectiveLandingSlotKind,
                isLight = isLight,
                screenW = screenW,
                screenH = screenH,
                rootDensity = rootDensity,
                activeReaderBookIdState = activeReaderBookIdState,
                launchedFromSeriesSheetState = launchedFromSeriesSheetState,
                shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
                heroExpandX = heroExpandX,
                heroExpandY = heroExpandY,
                resolveHeroCoverCompositeAlpha = resolveHeroCoverCompositeAlpha,
                resolveCoverBoxState = resolveCoverBoxState,
                resolveHeroSeriesClipRect = resolveHeroSeriesClipRect,
            )

            // [2.6] Tab 1 书架 & 最近阅读底排平滑压暗渐隐层（置于封面 + 边框/进度条之上，与底部 Dock 渐隐与 0.70 露头透明度 1:1 像素对齐）
            if (isBottomBandLanding) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2.1f)
                        .graphicsLayer {
                            val tx = heroExpandX.value.coerceIn(0f, 1f)
                            val ty = heroExpandY.value.coerceIn(0f, 1f)
                            val fullyExpanded = tx >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                                ty >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                            shape = if (fullyExpanded) RectangleShape else heroCardBoundsShape
                            clip = !fullyExpanded
                        }
                        .drawBehind {
                            val tx = heroExpandX.value.coerceIn(0f, 1f)
                            val ty = heroExpandY.value.coerceIn(0f, 1f)
                            val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                            val veilBlend = com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(
                                progress = tAvg,
                                closing = activeReaderBookIdState.value == null,
                            )
                            if (veilBlend <= 0.003f) return@drawBehind
                            val restAlpha = resolveShelfRestingSlotAlpha()
                            val peekDimAlpha = ((1f - restAlpha) * veilBlend).coerceIn(0f, 0.85f)
                            if (peekDimAlpha > 0.003f) {
                                drawRect(color = shelfCanvasBg.copy(alpha = peekDimAlpha))
                            }
                            if (shelfBottomFadeBrush != null && shelfBottomFadeHeightPx > 1f) {
                                val scrimTop = (size.height - shelfBottomFadeHeightPx).coerceAtLeast(0f)
                                drawRect(
                                    brush = shelfBottomFadeBrush,
                                    topLeft = Offset(0f, scrimTop),
                                    size = Size(size.width, (size.height - scrimTop).coerceAtLeast(0f)),
                                    alpha = veilBlend,
                                )
                            }
                        },
                )
            }
        } else if (isOnlineComicDetailOpenProvider()) {
            // 方案 A 深目录实心 iOS 原生 Push（已滑过封面无封面锚点时）：100% 不透明右推入 + 左侧柔和投影，
            // 与底层详情页 `-24%` 视差左移与轻压暗同步联动，零半透明重影、零半空悬浮框。
            HeroIosPushReaderTransitionLayer(
                screenW = screenW,
                rootDensity = rootDensity,
                heroExpandX = heroExpandX,
                readerPaperBgState = readerPaperBgState,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    renderReaderWithMissingOverlay(
                        targetReaderThemePalette,
                        activeReaderBookIdState.value != null && readerExpandSettledState.value,
                        activeReaderBookIdState.value == null,
                        false,
                        null,
                        null,
                        -1,
                    )
                }
            }
        } else {
            // 无封面/无起跳矩形回退过渡（底层已由 MainAppShell 统一承担高斯模糊与微缩景深）
            HeroFallbackReaderTransitionLayer(
                startRect = startRect,
                screenW = screenW,
                screenH = screenH,
                baseScale = baseScale,
                dynamicBoundsShape = dynamicBoundsShape,
                heroExpandX = heroExpandX,
                heroExpandY = heroExpandY,
                readerContentReveal = readerContentReveal,
                readerPaperBgState = readerPaperBgState,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    renderReaderWithMissingOverlay(
                        palette,
                        true,
                        activeReaderBookIdState.value == null,
                        true,
                        null,
                        null,
                        -1,
                    )
                }
            }
        }
    }
}
