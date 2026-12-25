package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.computeUnifiedBottomDockRetreatAlpha
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.BookSearchHit
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.ios27BaseTintAlpha
import com.squartor.reader.ui.glass.ios27ChromeTint
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlinx.coroutines.delay

@Composable
internal fun BoxScope.ReaderOverlayChromeHost(
    book: BookEntry,
    style: ReadingStyle,
    globalStyle: ReadingStyle = style,
    committedEffectiveStyle: ReadingStyle = style,
    bookOverride: BookReadingOverride? = book.readingOverride,
    importedFonts: List<ImportedFont> = emptyList(),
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
    chapterCount: Int,
    chapterPagesMap: Map<Int, List<ComposedPage>>,
    displayChapterIndex: Int,
    displayChapterTitle: String,
    currentPageIndex: Int,
    pageCount: Int,
    overallProgress: Double,
    hasBookmarkHere: Boolean,
    overlayState: ReaderOverlayState,
    onOverlayStateChange: (ReaderOverlayState) -> Unit,
    isSideOverlayOpen: Boolean,
    bookmarkPulseSeq: Int,
    tocShowsBookmarks: Boolean,
    onTocShowsBookmarksChange: (Boolean) -> Unit,
    view: View,
    onBack: () -> Unit,
    onToggleCurrentPageBookmark: () -> Unit,
    onRequestExternalJump: (Int, Int) -> Unit,
    onSelectBookmark: (BookBookmark) -> Unit = { bm -> onRequestExternalJump(bm.chapterIndex, bm.page) },
    onRemoveBookmark: (String) -> Unit,
    onRenameBookmark: (String, String?) -> Unit = { _, _ -> },
    onUpdateStyle: (ReadingStyle) -> Unit,
    onImportFontClick: (() -> Unit)? = null,
    onEnableBookOverride: (() -> Unit)? = null,
    onUpdateBookOverride: (((BookReadingOverride) -> BookReadingOverride) -> Unit)? = null,
    onResetBookOverride: (() -> Unit)? = null,
    onPromoteBookOverrideToGlobal: (() -> Unit)? = null,
    isTypographyPreviewActive: Boolean = false,
    onTypographyPreviewActiveChange: (Boolean) -> Unit = {},
    onTypographyDragDraftChanged: (ReaderTypographyDragDraft?) -> Unit = {},
    onTypographyDragCommit: (ReaderTypographyDragDraft) -> Unit = {},
    onOverlayVisualVisibleChanged: (Boolean) -> Unit = {},
    onLensModeChanged: (Boolean) -> Unit = {},
    onSettingsBackdropSuspendChanged: (Boolean) -> Unit = {},
    onLensPreviewBaselineChanged: (ReadingStyle?) -> Unit = {},
    totalReadSeconds: Long = 0L,
    extendedMeta: BookExtendedMeta? = null,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchHits: List<BookSearchHit> = emptyList(),
    isSearching: Boolean = false,
    searchedChapters: Int = 0,
    activeSearchHitIndex: Int = -1,
    onSelectSearchHit: (BookSearchHit, Int) -> Unit = { _, _ -> },
    onStepSearchHit: (Int) -> Unit = {},
    bookImages: List<BookImageItem> = emptyList(),
    isLoadingBookImages: Boolean = false,
    hiddenGalleryImageSrc: String? = null,
    isMangaMode: Boolean = false,
    resolveChapterThumbSrc: (suspend (Int) -> String?)? = null,
    onOpenGalleryImage: (BookImageItem, Int, Rect?) -> Unit = { _, _, _ -> },
    onLocateImageInText: (BookImageItem) -> Unit = {},
    returnToPositionLabel: String? = null,
    onReturnToPreviousPosition: (() -> Unit)? = null,
    onPageWheelJumpToPage: (Int) -> Unit = { pg -> onRequestExternalJump(displayChapterIndex, pg) },
    onPageWheelSelectChapter: (Int) -> Unit = { ch -> onRequestExternalJump(ch, 0) },
    onUpdateBookRatingAndFavorite: (Float?, Boolean?) -> Unit = { _, _ -> },
    onOpenSeries: (() -> Unit)? = null,
    onEditBookInfo: (() -> Unit)? = null,
    onRestartReading: (() -> Unit)? = null,
    onShareExcerpt: (() -> Unit)? = null,
    annotations: List<ReaderAnnotation> = emptyList(),
    colorSemantics: Map<Int, String> = emptyMap(),
    onSelectAnnotation: ((ReaderAnnotation) -> Unit)? = null,
    onDeleteAnnotation: ((String) -> Unit)? = null,
    onExportMarkdown: (() -> Unit)? = null,
    ttsState: TtsPlaybackState = TtsPlaybackState(),
    audiobookPlayerExpanded: Boolean = false,
    audiobookSourceCapsuleAlphaProvider: () -> Float = DefaultDockOneProvider,
    onStartOrToggleTts: () -> Unit = {},
    onOpenListenFromStrip: (Rect?) -> Unit = { onStartOrToggleTts() },
    onCycleTtsSpeed: () -> Unit = {},
    onSetTtsSpeechRate: (Float) -> Unit = {},
    onSetTtsSleepTimer: (Int?, Boolean) -> Unit = { _, _ -> },
    onSelectTtsVoice: (String?) -> Unit = {},
    onSetTtsFollowHighlight: (Boolean) -> Unit = {},
    onStopTts: () -> Unit = {},
) {
    val isDockLight = !isPaperDark
    val dockActiveTint = if (isDockLight) {
        effectiveGlassPalette.accentText
    } else {
        lerpColor(effectiveGlassPalette.primarySoft, Color.White, 0.20f)
    }
    val dockInactiveInk = remember(chromeDarkFraction) {
        val t = chromeDarkFraction.coerceIn(0f, 1f)
        when {
            t <= 0.001f -> Color(0xFF44424A)
            t >= 0.999f -> Color(0xFFE6E8F2)
            else -> lerpColor(Color(0xFF44424A), Color(0xFFE6E8F2), t)
        }
    }
    val dockInactiveSubInk = dockInactiveInk.copy(alpha = 0.78f)

    // Anchor rects for bottom Dock orbs/capsule & top-right fused capsule (whole capsule morphs into window)
    var tocOrbBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var aaPillBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var chapterCapsuleBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var tocTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var aaTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var chapterTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var chapterStripBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var ttsTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    var topFusedCapsuleBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var topCapsuleTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val latestOnOverlayStateChange by rememberUpdatedState(onOverlayStateChange)
    val latestOnTypographyPreviewActiveChange by rememberUpdatedState(onTypographyPreviewActiveChange)
    val audiobookHostRef = LocalAudiobookHost.current

    val tocTargetOpen = overlayState == ReaderOverlayState.Toc
    val settingsTargetOpen = overlayState == ReaderOverlayState.Settings
    val pageWheelTargetOpen = overlayState == ReaderOverlayState.PageWheel
    val searchTargetOpen = overlayState == ReaderOverlayState.Search
    val imagesGalleryTargetOpen = overlayState == ReaderOverlayState.ImagesGallery
    val bookInfoTargetOpen = overlayState == ReaderOverlayState.BookInfo
    val ttsTargetOpen = overlayState == ReaderOverlayState.TtsSettings

    val hasBookOverride = bookOverride != null
    val readerHudLightTint = rememberReaderHudLightTint(isLight = isDockLight, blurLevel = style.glassBlurLevel)
    if (isDockLight) {
        remember { PrebakedOuterShadow.getBitmap() }
    }

    var lastSideOverlay by remember { mutableStateOf(ReaderOverlayState.Toc) }
    val activeFrontOverlay = if (isSideOverlayOpen) overlayState else lastSideOverlay
    SideEffect {
        if (isSideOverlayOpen && lastSideOverlay != overlayState) {
            lastSideOverlay = overlayState
        }
    }

    val tocHandle = rememberMorphSheetHandle(tocTargetOpen, labelPrefix = "readerTocSheet")
    val settingsHandle = rememberMorphSheetHandle(settingsTargetOpen, labelPrefix = "readerSettingsSheet")
    val pageWheelHandle = rememberMorphSheetHandle(
        pageWheelTargetOpen,
        labelPrefix = "readerPageWheelSheet",
        usePageWheelSpring = true,
    )
    val searchHandle = rememberMorphSheetHandle(searchTargetOpen, labelPrefix = "readerSearchSheet")
    val imagesGalleryHandle = rememberMorphSheetHandle(imagesGalleryTargetOpen, labelPrefix = "readerImagesGallerySheet")
    val bookInfoHandle = rememberMorphSheetHandle(bookInfoTargetOpen, labelPrefix = "readerBookInfoSheet")
    val ttsHandle = rememberMorphSheetHandle(ttsTargetOpen, labelPrefix = "readerTtsSheet")

    val tocMorph = tocHandle.morph
    val tocSheetVisible = tocHandle.visible
    val settingsMorph = settingsHandle.morph
    val settingsSheetVisible = settingsHandle.visible
    val pageWheelMorph = pageWheelHandle.morph
    val pageWheelSheetVisible = pageWheelHandle.visible
    val searchMorph = searchHandle.morph
    val searchSheetVisible = searchHandle.visible
    val imagesGalleryMorph = imagesGalleryHandle.morph
    val imagesGallerySheetVisible = imagesGalleryHandle.visible
    val bookInfoMorph = bookInfoHandle.morph
    val bookInfoSheetVisible = bookInfoHandle.visible
    val ttsMorph = ttsHandle.morph
    val ttsSheetVisible = ttsHandle.visible

    val topCapsuleSheetTargetOpen = searchTargetOpen || imagesGalleryTargetOpen || pageWheelTargetOpen
    val anyTopCapsuleSheetVisible = searchSheetVisible || imagesGallerySheetVisible || pageWheelSheetVisible
    val topCapsuleMorphState = rememberChromeTopCapsuleMorphState(
        overlayState = overlayState,
        isPaperDark = isPaperDark,
        topCapsuleSheetTargetOpen = topCapsuleSheetTargetOpen,
        anyTopCapsuleSheetVisible = anyTopCapsuleSheetVisible,
        searchSheetVisible = searchSheetVisible,
        searchMorph = searchMorph,
        imagesGallerySheetVisible = imagesGallerySheetVisible,
        imagesGalleryMorph = imagesGalleryMorph,
        pageWheelSheetVisible = pageWheelSheetVisible,
        pageWheelMorph = pageWheelMorph,
    )

    val anySheetVisible = tocSheetVisible ||
        settingsSheetVisible ||
        pageWheelSheetVisible ||
        searchSheetVisible ||
        imagesGallerySheetVisible ||
        bookInfoSheetVisible ||
        ttsSheetVisible

    val latestOnOverlayVisualVisibleChanged by rememberUpdatedState(onOverlayVisualVisibleChanged)
    var hudExitGraceActive by remember { mutableStateOf(overlayState != ReaderOverlayState.None) }
    LaunchedEffect(overlayState, anySheetVisible) {
        if (overlayState != ReaderOverlayState.None || anySheetVisible) {
            hudExitGraceActive = true
            latestOnOverlayVisualVisibleChanged(true)
        } else {
            // Keep readerBackdrop alive through the 180ms TopBar/Dock slide-out exit before disarming.
            delay(240L)
            hudExitGraceActive = false
            latestOnOverlayVisualVisibleChanged(false)
        }
    }
    DisposableEffect(Unit) {
        onDispose { latestOnOverlayVisualVisibleChanged(false) }
    }

    LaunchedEffect(tocSheetVisible) {
        if (!tocSheetVisible) tocTapOriginBoundsInRoot = null
    }
    LaunchedEffect(settingsSheetVisible) {
        if (!settingsSheetVisible) aaTapOriginBoundsInRoot = null
    }
    LaunchedEffect(bookInfoSheetVisible) {
        if (!bookInfoSheetVisible) chapterTapOriginBoundsInRoot = null
    }
    LaunchedEffect(anyTopCapsuleSheetVisible) {
        if (!anyTopCapsuleSheetVisible) topCapsuleTapOriginBoundsInRoot = null
    }
    LaunchedEffect(ttsSheetVisible) {
        if (!ttsSheetVisible) ttsTapOriginBoundsInRoot = null
    }

    // Zero-click Aa split-view + Auto-Ghost While Dragging: softly ghosts sheet glass while actively dragging
    // any typography slider (zero layout resize, zero timer, instant restore on finger lift).
    var isSettingsSliderDragging by remember(book.id) { mutableStateOf(false) }
    LaunchedEffect(settingsTargetOpen) {
        if (!settingsTargetOpen) {
            isSettingsSliderDragging = false
            onLensPreviewBaselineChanged(null)
            if (isTypographyPreviewActive) {
                latestOnTypographyPreviewActiveChange(false)
            }
        }
    }
    val settingsDragGhostActive = settingsTargetOpen && isSettingsSliderDragging
    LaunchedEffect(settingsDragGhostActive) {
        onLensModeChanged(settingsDragGhostActive)
    }
    val settingsGhostAlphaState = animateFloatAsState(
        targetValue = if (settingsDragGhostActive) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (settingsDragGhostActive) 105 else 155,
            easing = FastOutSlowInEasing,
        ),
        label = "readerSettingsGhostAlpha",
    )
    val settingsGhostAlphaProvider = remember(settingsGhostAlphaState) { { settingsGhostAlphaState.value } }
    val latestOnSettingsBackdropSuspendChanged by rememberUpdatedState(onSettingsBackdropSuspendChanged)
    val settingsSheetFullyGhosted by remember {
        derivedStateOf { settingsDragGhostActive && settingsGhostAlphaState.value <= 0.01f }
    }
    LaunchedEffect(settingsSheetFullyGhosted) {
        latestOnSettingsBackdropSuspendChanged(settingsSheetFullyGhosted)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnSettingsBackdropSuspendChanged(false) }
    }

    // Interactive pull-down-to-dismiss state for BookInfo & TTS Liquid Glass sheets
    val bookInfoPullController = rememberMorphSheetPullDismissController(
        targetOpen = bookInfoTargetOpen,
        view = view,
        onDismiss = { latestOnOverlayStateChange(ReaderOverlayState.Chrome) },
    )
    val ttsPullController = rememberMorphSheetPullDismissController(
        targetOpen = ttsTargetOpen,
        view = view,
        onDismiss = { latestOnOverlayStateChange(ReaderOverlayState.Chrome) },
    )
    var wasTtsTargetOpen by remember { mutableStateOf(false) }
    LaunchedEffect(ttsTargetOpen) {
        if (ttsTargetOpen) {
            wasTtsTargetOpen = true
        } else if (wasTtsTargetOpen) {
            wasTtsTargetOpen = false
            audiobookHostRef?.onIdleSheetClosed?.invoke()
        }
    }

    // 3. Soft Apple iOS 26 presentation dim scrim + tap-to-dismiss catcher for floating Liquid Glass sheets
    // (Excludes PageWheel and fades out cleanly to 0% while dragging typography sliders in Auto-Ghost mode)
    val anyLargeSheetVisible = tocSheetVisible ||
        settingsSheetVisible ||
        searchSheetVisible ||
        imagesGallerySheetVisible ||
        bookInfoSheetVisible ||
        ttsSheetVisible
    val latestIsPaperDark = rememberUpdatedState(isPaperDark)
    val latestSettingsTargetOpen = rememberUpdatedState(settingsTargetOpen)
    if (isSideOverlayOpen || anyLargeSheetVisible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val sheetT = maxOf(
                        if (tocSheetVisible && !tocMorph.isSettledClosed) tocMorph.boundsT else 0f,
                        if (settingsSheetVisible && !settingsMorph.isSettledClosed) settingsMorph.boundsT else 0f,
                        if (searchSheetVisible && !searchMorph.isSettledClosed) searchMorph.boundsT else 0f,
                        if (imagesGallerySheetVisible && !imagesGalleryMorph.isSettledClosed) imagesGalleryMorph.boundsT else 0f,
                        if (bookInfoSheetVisible && !bookInfoMorph.isSettledClosed) bookInfoMorph.boundsT else 0f,
                        if (ttsSheetVisible && !ttsMorph.isSettledClosed) ttsMorph.boundsT else 0f,
                    ).coerceIn(0f, 1f)
                    val ghostA = if (latestSettingsTargetOpen.value) settingsGhostAlphaState.value.coerceIn(0f, 1f) else 1f
                    val peakScrim = if (latestIsPaperDark.value) 0.30f else 0.14f
                    val scrimA = (peakScrim * sheetT * ghostA).coerceIn(0f, 0.36f)
                    if (scrimA > 0.002f) {
                        drawRect(Color.Black.copy(alpha = scrimA))
                    }
                }
                .then(
                    if (isSideOverlayOpen) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            latestOnOverlayStateChange(ReaderOverlayState.Chrome)
                        }
                    } else {
                        Modifier
                    },
                ),
        )
    }

    // 4. Apple Books 27.2 Top Bar: Close Orb | [Search Quick-Jump Pill] + [Whole-Morphing Fused 3-Action Capsule] + [Liquid-Fill Bookmark Orb]
    // Keep TopBar mounted across bottom-sheet transitions (TOC / BookInfo / Aa / TTS) and drive its
    // hide/reveal purely on GPU graphicsLayer so closing a sheet never triggers mid-flight remount jank.
    val latestTocVisible = rememberUpdatedState(tocSheetVisible)
    val latestSettingsVisible = rememberUpdatedState(settingsSheetVisible)
    val latestBookInfoVisible = rememberUpdatedState(bookInfoSheetVisible)
    val latestTtsVisible = rememberUpdatedState(ttsSheetVisible)
    val latestSearchVisible = rememberUpdatedState(searchSheetVisible)
    val latestImagesGalleryVisible = rememberUpdatedState(imagesGallerySheetVisible)
    var suppressTopBarForBottomSheetDismiss by remember { mutableStateOf(false) }
    var suppressDockForTopModalDismiss by remember { mutableStateOf(false) }
    val prevOverlayStateRef = remember { arrayOf(overlayState) }
    val prevOverlayState = prevOverlayStateRef[0]
    if (prevOverlayState != overlayState) {
        prevOverlayStateRef[0] = overlayState
    }
    val anyBottomSheetVisible = tocSheetVisible || settingsSheetVisible || bookInfoSheetVisible || ttsSheetVisible
    val cameDirectlyFromBottomSheet = prevOverlayState == ReaderOverlayState.Toc ||
        prevOverlayState == ReaderOverlayState.Settings ||
        prevOverlayState == ReaderOverlayState.BookInfo ||
        prevOverlayState == ReaderOverlayState.TtsSettings
    val cameDirectlyFromTopModal = prevOverlayState == ReaderOverlayState.Search ||
        prevOverlayState == ReaderOverlayState.ImagesGallery
    // Only suppress TopBar when dismissing DIRECTLY from a bottom sheet to None (e.g. chapter jump);
    // never snap-hide TopBar on Chrome -> None even if a recently closed bottom sheet is still settling.
    if (overlayState == ReaderOverlayState.None && cameDirectlyFromBottomSheet && anyBottomSheetVisible) {
        suppressTopBarForBottomSheetDismiss = true
    } else if (overlayState != ReaderOverlayState.None) {
        suppressTopBarForBottomSheetDismiss = false
    }
    val latestSuppressTopBarForBottomSheetDismiss = rememberUpdatedState(suppressTopBarForBottomSheetDismiss)
    val topBarSheetRevealProvider = remember(tocMorph, settingsMorph, bookInfoMorph, ttsMorph) {
        {
            if (latestSuppressTopBarForBottomSheetDismiss.value) {
                0f
            } else {
                val maxBottomT = maxOf(
                    if (latestTocVisible.value && !tocMorph.isSettledClosed) tocMorph.boundsT else 0f,
                    if (latestSettingsVisible.value && !settingsMorph.isSettledClosed) settingsMorph.boundsT else 0f,
                    if (latestBookInfoVisible.value && !bookInfoMorph.isSettledClosed) bookInfoMorph.boundsT else 0f,
                    if (latestTtsVisible.value && !ttsMorph.isSettledClosed) ttsMorph.boundsT else 0f,
                )
                val raw = ((0.70f - maxBottomT) / (0.70f - 0.08f)).coerceIn(0f, 1f)
                raw * raw * (3f - 2f * raw)
            }
        }
    }
    // Keep TopBar mounted while any top-capsule sheet (Search / ImagesGallery / PageWheel) is still
    // collapsing back into the top-right capsule (e.g. jump-to-hit -> None), symmetric with dockVisible.
    val topBarMounted = overlayState != ReaderOverlayState.None || anyTopCapsuleSheetVisible
    val topBarInteractive = overlayState == ReaderOverlayState.Chrome || topCapsuleSheetTargetOpen
    val hasActiveSearchSession = searchQuery.isNotBlank() && searchHits.isNotEmpty()
    // Image-only books (web comics, CBZ/ZIP manga, image-only EPUBs, PDF, fixed-layout manga EPUBs)
    // have no searchable text flow, so hide full-book Search from the top capsule. Local manga also
    // hides the redundant middle gallery button because bottom-left TOC already shows the page grid.
    val isWebComicBook = book.format == com.squartor.reader.model.BookFormat.webComic
    val isImageOnlyBook = isMangaMode || LocalReaderFixedPageMode.current
    val showTopSearchAction = !isImageOnlyBook
    val showTopGalleryAction = !isMangaMode || isWebComicBook
    ChromeTopBarHost(
        visible = topBarMounted,
        topCapsuleSheetTargetOpen = topCapsuleSheetTargetOpen,
        sheetRevealProvider = topBarSheetRevealProvider,
        sheetInteractive = topBarInteractive,
        hasActiveSearchSession = showTopSearchAction && hasActiveSearchSession,
        searchHitsCount = searchHits.size,
        activeSearchHitIndex = activeSearchHitIndex,
        hasBookmarkHere = hasBookmarkHere,
        bookmarkPulseSeq = bookmarkPulseSeq,
        safeTop = safeTop,
        style = style,
        effectiveGlassPalette = effectiveGlassPalette,
        glass = glass,
        dockActiveTint = dockActiveTint,
        isPaperDark = isPaperDark,
        readerBackdrop = readerBackdrop,
        readerHudLightTint = readerHudLightTint,
        topCapsuleMorphState = topCapsuleMorphState,
        view = view,
        onBack = onBack,
        onStepSearchHit = onStepSearchHit,
        onToggleCurrentPageBookmark = onToggleCurrentPageBookmark,
        onOpenTopCapsuleSheet = { targetOverlay ->
            topCapsuleTapOriginBoundsInRoot = topFusedCapsuleBoundsInRoot
            latestOnOverlayStateChange(targetOverlay)
        },
        onTopFusedCapsuleBoundsChanged = { topFusedCapsuleBoundsInRoot = it },
        isWebComic = isWebComicBook,
        showSearchAction = showTopSearchAction,
        showGalleryAction = showTopGalleryAction,
    )

    val tocInteraction = remember { MutableInteractionSource() }
    val tocPressed by tocInteraction.collectIsPressedAsState()
    var tocDragging by remember { mutableStateOf(false) }

    val aaInteraction = remember { MutableInteractionSource() }
    val aaPressed by aaInteraction.collectIsPressedAsState()
    var aaDragging by remember { mutableStateOf(false) }

    val centerInteraction = remember { MutableInteractionSource() }
    val centerPressed by centerInteraction.collectIsPressedAsState()
    var centerDragging by remember { mutableStateOf(false) }

    // Keep bottom Dock mounted during top full-height sheets (Search / ImagesGallery) and softly tuck it
    // on GPU graphicsLayer so closing Search/ImagesGallery never remounts Dock glass layers mid-flight.
    val fullHeightModalOpen = searchTargetOpen || imagesGalleryTargetOpen
    val dockVisible = overlayState != ReaderOverlayState.None ||
        tocSheetVisible || settingsSheetVisible || bookInfoSheetVisible || ttsSheetVisible
    val latestDockVisible = rememberUpdatedState(dockVisible)
    if (overlayState == ReaderOverlayState.None && cameDirectlyFromTopModal && (searchSheetVisible || imagesGallerySheetVisible)) {
        suppressDockForTopModalDismiss = true
    } else if (overlayState != ReaderOverlayState.None) {
        suppressDockForTopModalDismiss = false
    }
    val latestSuppressDockForTopModalDismiss = rememberUpdatedState(suppressDockForTopModalDismiss)
    LaunchedEffect(dockVisible, fullHeightModalOpen) {
        if (!dockVisible || fullHeightModalOpen) {
            tocDragging = false
            aaDragging = false
            centerDragging = false
        }
    }

    val settingsMorphEngaged by remember(settingsMorph) {
        derivedStateOf { !settingsMorph.isSettledClosed && settingsMorph.collapseMetric > 0.06f }
    }
    val aaAccentEngaged = settingsTargetOpen || aaPressed || aaDragging ||
        (settingsSheetVisible && settingsMorphEngaged)
    val aaLabelColor by animateColorAsState(
        targetValue = if (aaAccentEngaged) dockActiveTint else dockInactiveInk,
        animationSpec = tween(
            durationMillis = if (aaAccentEngaged) 100 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "readerAaLabelColor",
    )
    val aaSubLabelColor by animateColorAsState(
        targetValue = if (aaAccentEngaged) dockActiveTint else dockInactiveSubInk,
        animationSpec = tween(
            durationMillis = if (aaAccentEngaged) 100 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "readerAaSubLabelColor",
    )

    val tocMorphEngaged by remember(tocMorph) {
        derivedStateOf { !tocMorph.isSettledClosed && tocMorph.collapseMetric > 0.06f }
    }
    val tocAccentEngaged = tocTargetOpen || tocPressed || tocDragging ||
        (tocSheetVisible && tocMorphEngaged)
    val tocIconColor by animateColorAsState(
        targetValue = if (tocAccentEngaged) dockActiveTint else dockInactiveInk,
        animationSpec = tween(
            durationMillis = if (tocAccentEngaged) 100 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "readerTocIconColor",
    )

    val tocDockRevealProvider = rememberMorphSheetDockRevealProvider(tocTargetOpen, tocSheetVisible, tocMorph)
    val tocCollapseMetricProvider = rememberMorphSheetCollapseMetricProvider(tocSheetVisible, tocMorph)
    val tocSiblingAlphaProvider = rememberMorphSheetSiblingAlphaProvider(tocSheetVisible, tocMorph)
    val aaDockRevealProvider = rememberMorphSheetDockRevealProvider(settingsTargetOpen, settingsSheetVisible, settingsMorph)
    val aaCollapseMetricProvider = rememberMorphSheetCollapseMetricProvider(settingsSheetVisible, settingsMorph)
    val settingsSiblingAlphaProvider = rememberMorphSheetSiblingAlphaProvider(settingsSheetVisible, settingsMorph)
    val bookInfoDockRevealProvider = rememberMorphSheetDockRevealProvider(bookInfoTargetOpen, bookInfoSheetVisible, bookInfoMorph)
    val bookInfoCollapseMetricProvider = rememberMorphSheetCollapseMetricProvider(bookInfoSheetVisible, bookInfoMorph)
    val bookInfoSiblingAlphaProvider = rememberMorphSheetSiblingAlphaProvider(bookInfoSheetVisible, bookInfoMorph)
    val ttsDockRevealProvider = rememberMorphSheetDockRevealProvider(ttsTargetOpen, ttsSheetVisible, ttsMorph)
    val ttsCollapseMetricProvider = rememberMorphSheetCollapseMetricProvider(ttsSheetVisible, ttsMorph)
    val ttsSiblingAlphaProvider = rememberMorphSheetSiblingAlphaProvider(ttsSheetVisible, ttsMorph)
    val dockInteractive = overlayState != ReaderOverlayState.None &&
        !fullHeightModalOpen && !tocTargetOpen && !settingsTargetOpen && !bookInfoTargetOpen && !ttsTargetOpen

    // 5. Apple Music-inspired 2-row Liquid Glass Dock (Row 1: [TOC] [Book+Progress -> BookInfo] [Aa]; Row 2: slim chapter strip)
    // Unified with Main Dock retreat physics (DESIGN.md §4.1 / SquartorMotion.DockRetreatDown & DockRetreatUp).
    // Always initialize offscreen (1f) so lazy ReaderOverlayChromeHost first-tap mounts glide smoothly in via DockRetreatUp instead of snapping in on Frame 0.
    val dockRetreatAnim = remember { Animatable(1f) }
    LaunchedEffect(dockVisible) {
        val target = if (dockVisible) 0f else 1f
        if (kotlin.math.abs(dockRetreatAnim.value - target) <= SquartorMotion.DockRetreatVisibilityThreshold) {
            dockRetreatAnim.snapTo(target)
        } else {
            dockRetreatAnim.animateTo(
                targetValue = target,
                animationSpec = if (dockVisible) SquartorMotion.DockRetreatUp else SquartorMotion.DockRetreatDown,
            )
        }
    }
    val dockRetreatMounted by remember(dockRetreatAnim) {
        derivedStateOf { dockRetreatAnim.value < 0.995f }
    }
    if (dockVisible || dockRetreatMounted) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (dockBottomDp - 16.dp).coerceAtLeast(0.dp))
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val slideT = dockRetreatAnim.value.coerceIn(0f, 1f)
                    val retreatAlpha = computeUnifiedBottomDockRetreatAlpha(slideT)
                    val settingsGhostA = if (settingsTargetOpen) settingsGhostAlphaState.value else 1f
                    val modalReveal = if (latestSuppressDockForTopModalDismiss.value) {
                        0f
                    } else {
                        val topModalT = maxOf(
                            if (latestSearchVisible.value && !searchMorph.isSettledClosed) searchMorph.boundsT else 0f,
                            if (latestImagesGalleryVisible.value && !imagesGalleryMorph.isSettledClosed) imagesGalleryMorph.boundsT else 0f,
                        )
                        val modalRevealRaw = ((0.70f - topModalT) / (0.70f - 0.08f)).coerceIn(0f, 1f)
                        modalRevealRaw * modalRevealRaw * (3f - 2f * modalRevealRaw)
                    }
                    alpha = (settingsGhostA * modalReveal * retreatAlpha).coerceIn(0f, 1f)
                    translationY = SquartorMotion.DockRetreatTravelDp.toPx() * slideT +
                        (1f - modalReveal) * 20.dp.toPx()
                }
                .drawWithContent {
                    if (dockRetreatAnim.value < 0.995f) {
                        drawContent()
                    }
                },
        ) {
        val activeFraction = overallProgress.toFloat().coerceIn(0f, 1f)
        val activeChapterTitle = book.chapters.getOrNull(displayChapterIndex)?.title ?: displayChapterTitle

        ReaderBottomDockBar(
            book = book,
            style = style,
            isPaperDark = isPaperDark,
            backdrop = readerBackdrop,
            effectiveGlassPalette = effectiveGlassPalette,
            chapterTitle = activeChapterTitle,
            progress = activeFraction,
            dockInteractive = dockInteractive,
            tocTargetOpen = tocTargetOpen,
            settingsTargetOpen = settingsTargetOpen,
            pageWheelTargetOpen = bookInfoTargetOpen,
            hideTocOrbGlass = false,
            hideAaOrbGlass = false,
            hidePageWheelCapsuleGlass = false,
            tocDockRevealProvider = tocDockRevealProvider,
            tocOrbIconRevealProvider = tocDockRevealProvider,
            tocCollapseMetricProvider = tocCollapseMetricProvider,
            tocSiblingAlphaProvider = tocSiblingAlphaProvider,
            aaDockRevealProvider = aaDockRevealProvider,
            aaOrbIconRevealProvider = aaDockRevealProvider,
            aaCollapseMetricProvider = aaCollapseMetricProvider,
            settingsSiblingAlphaProvider = settingsSiblingAlphaProvider,
            pageWheelDockRevealProvider = bookInfoDockRevealProvider,
            bookInfoCollapseMetricProvider = bookInfoCollapseMetricProvider,
            bookInfoSiblingAlphaProvider = bookInfoSiblingAlphaProvider,
            ttsTargetOpen = ttsTargetOpen,
            ttsDockRevealProvider = ttsDockRevealProvider,
            ttsCollapseMetricProvider = ttsCollapseMetricProvider,
            ttsSiblingAlphaProvider = ttsSiblingAlphaProvider,
            tocIconColor = tocIconColor,
            aaLabelColor = aaLabelColor,
            aaSubLabelColor = aaSubLabelColor,
            hasBookOverride = hasBookOverride,
            tocInteraction = tocInteraction,
            tocPressed = tocPressed,
            tocDragging = tocDragging,
            onTocDraggingChanged = { tocDragging = it },
            aaInteraction = aaInteraction,
            aaPressed = aaPressed,
            aaDragging = aaDragging,
            onAaDraggingChanged = { aaDragging = it },
            centerInteraction = centerInteraction,
            centerPressed = centerPressed,
            centerDragging = centerDragging,
            onCenterDraggingChanged = { centerDragging = it },
            onTocOrbBoundsChanged = {
                if (latestDockVisible.value && it.width > 0f && it.height > 0f) tocOrbBoundsInRoot = it
            },
            onAaPillBoundsChanged = {
                if (latestDockVisible.value && it.width > 0f && it.height > 0f) aaPillBoundsInRoot = it
            },
            onChapterCapsuleBoundsChanged = {
                if (latestDockVisible.value && it.width > 0f && it.height > 0f) chapterCapsuleBoundsInRoot = it
            },
            onTapToc = { tapOrigin ->
                if (!dockInteractive) return@ReaderBottomDockBar
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (overlayState == ReaderOverlayState.Toc) {
                    onOverlayStateChange(ReaderOverlayState.Chrome)
                } else {
                    tocTapOriginBoundsInRoot = tapOrigin ?: tocOrbBoundsInRoot
                    onOverlayStateChange(ReaderOverlayState.Toc)
                }
            },
            onTapChapterCapsule = { tapOrigin ->
                if (!dockInteractive) return@ReaderBottomDockBar
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (overlayState == ReaderOverlayState.BookInfo) {
                    onOverlayStateChange(ReaderOverlayState.Chrome)
                } else {
                    chapterTapOriginBoundsInRoot = tapOrigin ?: chapterCapsuleBoundsInRoot
                    onOverlayStateChange(ReaderOverlayState.BookInfo)
                }
            },
            onTapSettings = { tapOrigin ->
                if (!dockInteractive) return@ReaderBottomDockBar
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (overlayState == ReaderOverlayState.Settings) {
                    onOverlayStateChange(ReaderOverlayState.Chrome)
                } else {
                    aaTapOriginBoundsInRoot = tapOrigin ?: aaPillBoundsInRoot
                    onOverlayStateChange(ReaderOverlayState.Settings)
                }
            },
            ttsState = ttsState,
            isMangaMode = isMangaMode,
            audiobookPlayerExpanded = audiobookPlayerExpanded,
            audiobookSourceCapsuleAlphaProvider = audiobookSourceCapsuleAlphaProvider,
            onStartOrToggleTts = onStartOrToggleTts,
            onOpenListenFromStrip = { stripRect ->
                if (!dockInteractive || isMangaMode) return@ReaderBottomDockBar
                onOpenListenFromStrip(stripRect)
                ttsTapOriginBoundsInRoot = stripRect ?: chapterStripBoundsInRoot
                onOverlayStateChange(ReaderOverlayState.TtsSettings)
            },
            onCycleTtsSpeed = onCycleTtsSpeed,
            onOpenTtsSettings = { stripRect ->
                if (!dockInteractive || isMangaMode) return@ReaderBottomDockBar
                if (overlayState == ReaderOverlayState.TtsSettings) {
                    onOverlayStateChange(ReaderOverlayState.Chrome)
                } else {
                    ttsTapOriginBoundsInRoot = stripRect ?: chapterStripBoundsInRoot
                    onOverlayStateChange(ReaderOverlayState.TtsSettings)
                }
            },
            onStopTts = onStopTts,
            onChapterStripBoundsChanged = {
                if (latestDockVisible.value && it.width > 0f && it.height > 0f) chapterStripBoundsInRoot = it
            },
        )
        }
    }

    // 5.5 HUD-Hidden Minimalist Breathing Soundwave TTS Capsule
    ChromeBottomTtsMiniSlot(
        visible = !isMangaMode && ttsState.active && overlayState == ReaderOverlayState.None && !anySheetVisible,
        dockBottomDp = dockBottomDp,
        ttsState = ttsState,
        effectiveGlassPalette = effectiveGlassPalette,
        style = style,
        isPaperDark = isPaperDark,
        readerBackdrop = readerBackdrop,
        onTogglePlayPause = onStartOrToggleTts,
        onStopTts = onStopTts,
        onRestoreHud = {
            onOverlayStateChange(ReaderOverlayState.Chrome)
        },
    )

    // 6. Concurrent Liquid Glass morph sheets (every sheet morphs strictly from/to its own origin cell or Dock orb)
    if (anySheetVisible) {
        val themeSwatchColor = remember(palette) { resolveThemeReaderPalette(palette).background }
        val lightSheetOpacityMix = remember(style.readerOverlayOpacity) {
            resolveReaderSheetOpacityMix(style.readerOverlayOpacity, isDark = false)
        }
        val darkSheetOpacityMix = remember(style.readerOverlayOpacity) {
            resolveReaderSheetOpacityMix(style.readerOverlayOpacity, isDark = true)
        }
        val lightSheetBaseTint = remember(style.readerOverlayOpacity, lightSheetOpacityMix.vitroTintAlpha) {
            resolveReaderSheetGlassBaseColor(style.readerOverlayOpacity, isDark = false)
                .copy(alpha = lightSheetOpacityMix.vitroTintAlpha)
        }
        val darkSheetBaseTint = remember(style.readerOverlayOpacity, darkSheetOpacityMix.vitroTintAlpha) {
            resolveReaderSheetGlassBaseColor(style.readerOverlayOpacity, isDark = true)
                .copy(alpha = darkSheetOpacityMix.vitroTintAlpha)
        }
        val sheetBaseTint = remember(lightSheetBaseTint, darkSheetBaseTint, chromeDarkFraction) {
            val t = chromeDarkFraction.coerceIn(0f, 1f)
            when {
                t <= 0.001f -> lightSheetBaseTint
                t >= 0.999f -> darkSheetBaseTint
                else -> lerpColor(lightSheetBaseTint, darkSheetBaseTint, t)
            }
        }
        val darkDockOrbChromeTint = remember(style.glassBlurLevel) {
            ios27ChromeTint(
                baseTintAlpha = ios27BaseTintAlpha(
                    blur = style.glassBlurLevel.coerceIn(0f, 1f),
                    isDark = true,
                ),
                isDark = true,
            )
        }
        val lightDockOrbChromeTint = remember(style.glassBlurLevel) {
            ios27ChromeTint(
                baseTintAlpha = ios27BaseTintAlpha(
                    blur = style.glassBlurLevel.coerceIn(0f, 1f),
                    isDark = false,
                ),
                isDark = false,
            )
        }
        val dockOrbChromeTint = remember(
            lightDockOrbChromeTint,
            darkDockOrbChromeTint,
            readerHudLightTint,
            chromeDarkFraction,
        ) {
            val t = chromeDarkFraction.coerceIn(0f, 1f)
            when {
                t <= 0.001f -> readerHudLightTint
                t >= 0.999f -> darkDockOrbChromeTint
                else -> lerpColor(lightDockOrbChromeTint, darkDockOrbChromeTint, t)
            }
        }
        val morphSheetEnv = remember(
            safeTop,
            readerRootCoordsHolder,
            dockBottomDp,
            style,
            isPaperDark,
            readerBackdrop,
            effectiveGlassPalette,
            sheetBaseTint,
            dockOrbChromeTint,
        ) {
            MorphSheetHostEnv(
                safeTopDp = safeTop,
                rootCoordsHolder = readerRootCoordsHolder,
                dockBottomDp = dockBottomDp,
                style = style,
                isPaperDark = isPaperDark,
                readerBackdrop = readerBackdrop,
                effectiveGlassPalette = effectiveGlassPalette,
                sheetBaseTint = sheetBaseTint,
                dockOrbChromeTint = dockOrbChromeTint,
            )
        }
        val tocZIndex = if (activeFrontOverlay == ReaderOverlayState.Toc) 2f else 0f
        val settingsZIndex = if (activeFrontOverlay == ReaderOverlayState.Settings) 2f else 0f
        val pageWheelZIndex = if (activeFrontOverlay == ReaderOverlayState.PageWheel) 2f else 0f
        val searchZIndex = if (activeFrontOverlay == ReaderOverlayState.Search) 2f else 0f
        val imagesGalleryZIndex = if (activeFrontOverlay == ReaderOverlayState.ImagesGallery) 2f else 0f
        val bookInfoZIndex = if (activeFrontOverlay == ReaderOverlayState.BookInfo) 2f else 0f
        val ttsZIndex = if (activeFrontOverlay == ReaderOverlayState.TtsSettings) 2f else 0f

        // Warm-retained sheet pool scoped to `book.id`:
        // After Chrome settles (220ms), staggered 1-by-1 idle prewarm mounts the high-frequency
        // Reader big sheets parked offscreen (0 draw, 0 glass, 0 touch, 0 FBO VRAM) so tapping
        // Aa / TOC / BookInfo / Gallery NEVER pays a 15-35ms cold Compose mount hitch on Frame 0!
        var tocWarmMounted by remember(book.id) { mutableStateOf(tocSheetVisible) }
        var settingsWarmMounted by remember(book.id) { mutableStateOf(settingsSheetVisible) }
        var bookInfoWarmMounted by remember(book.id) { mutableStateOf(bookInfoSheetVisible) }
        var imagesGalleryWarmMounted by remember(book.id) { mutableStateOf(imagesGallerySheetVisible) }
        var searchWarmMounted by remember(book.id) { mutableStateOf(searchSheetVisible) }
        if (tocSheetVisible && !tocWarmMounted) tocWarmMounted = true
        if (settingsSheetVisible && !settingsWarmMounted) settingsWarmMounted = true
        if (bookInfoSheetVisible && !bookInfoWarmMounted) bookInfoWarmMounted = true
        if (imagesGallerySheetVisible && !imagesGalleryWarmMounted) imagesGalleryWarmMounted = true
        if (searchSheetVisible && !searchWarmMounted) searchWarmMounted = true

        val latestAnySheetVisible = rememberUpdatedState(anySheetVisible)
        val latestIsLoadingBookImages = rememberUpdatedState(isLoadingBookImages)
        LaunchedEffect(book.id, isWebComicBook, showTopGalleryAction) {
            delay(220L)
            suspend fun waitUntilNoSheetInFlight() {
                while (true) {
                    var waitedForSheet = false
                    while (latestAnySheetVisible.value) {
                        waitedForSheet = true
                        delay(120L)
                    }
                    if (waitedForSheet) {
                        // Let closing sheet spring finish its exit cleanly before warm-mounting parked siblings.
                        delay(450L)
                        if (latestAnySheetVisible.value) continue
                    }
                    withFrameNanos { }
                    break
                }
            }
            if (!settingsWarmMounted) {
                waitUntilNoSheetInFlight()
                settingsWarmMounted = true
                delay(90L)
            }
            if (!tocWarmMounted) {
                waitUntilNoSheetInFlight()
                tocWarmMounted = true
                delay(90L)
            }
            if (!bookInfoWarmMounted) {
                waitUntilNoSheetInFlight()
                bookInfoWarmMounted = true
                delay(90L)
            }
            // Prewarm local/EPUB illustration gallery once image index is ready; skip for local manga
            // (gallery button hidden) and defer online webComic until first user tap to avoid unsolicited fetches.
            if (showTopGalleryAction && !isWebComicBook && !imagesGalleryWarmMounted && !latestIsLoadingBookImages.value) {
                waitUntilNoSheetInFlight()
                imagesGalleryWarmMounted = true
            }
        }

        // Freeze volatile page/chapter counters for parked sheets so PageWheel scrubbing and page
        // flips never recompose parked TOC / BookInfo sheets in the background.
        var tocSyncedChapterIndex by remember(book.id) { mutableIntStateOf(displayChapterIndex) }
        if (tocSheetVisible || !tocWarmMounted) {
            tocSyncedChapterIndex = displayChapterIndex
        }
        var bookInfoSyncedChapterIndex by remember(book.id) { mutableIntStateOf(displayChapterIndex) }
        var bookInfoSyncedPageIndex by remember(book.id) { mutableIntStateOf(currentPageIndex) }
        var bookInfoSyncedPageCount by remember(book.id) { mutableIntStateOf(pageCount.coerceAtLeast(1)) }
        var bookInfoSyncedOverallProgress by remember(book.id) { mutableFloatStateOf(overallProgress.toFloat().coerceIn(0f, 1f)) }
        var bookInfoSyncedReadSeconds by remember(book.id) { mutableStateOf(totalReadSeconds) }

        val hostMaxWidth = maxWidth
        val hostMaxHeight = maxHeight
        val fullSheetWidthDp = minOf(392.dp, (hostMaxWidth - 20.dp).coerceAtLeast(280.dp))
        val fullSheetHeightDp = (hostMaxHeight - safeTop - dockBottomDp - 16.dp)
            .coerceAtLeast(460.dp)
        val bottomAnchoredSheetOffsetDp = maxOf(dockBottomDp - 4.dp, 12.dp)
        // Bottom-anchored compact sheet: covers bottom capsules while keeping generous live prose visible above,
        // and aligns TOC (`目录`) strictly to the exact same height as Aa (`阅读版式`).
        val settingsSheetHeightDp = minOf(
            600.dp,
            (hostMaxHeight - safeTop - bottomAnchoredSheetOffsetDp - 116.dp).coerceAtLeast(488.dp),
        )
        val tocSheetHeightDp = settingsSheetHeightDp
        val wheelBarWidthDp = computeReaderFullDockWidth(hostMaxWidth)
        val hasChapterScrubber = chapterCount > 1
        val hasReturnPill = !returnToPositionLabel.isNullOrBlank() && onReturnToPreviousPosition != null
        val targetWheelBarHeightDp = when {
            hasChapterScrubber && hasReturnPill -> 168.dp
            hasChapterScrubber -> 136.dp
            hasReturnPill -> 124.dp
            else -> 94.dp
        }
        val wheelBarHeightDp by animateDpAsState(
            targetValue = targetWheelBarHeightDp,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
            label = "readerPageWheelHeight",
        )
        val activeChapterPageCount = (chapterPagesMap[displayChapterIndex]?.size ?: pageCount).coerceAtLeast(1)
        val activeChapterTitle = book.chapters.getOrNull(displayChapterIndex)?.title ?: displayChapterTitle
        val chapterTitles = remember(book.chapters) { book.chapters.map { it.title } }
        if (bookInfoSheetVisible || !bookInfoWarmMounted) {
            bookInfoSyncedChapterIndex = displayChapterIndex
            bookInfoSyncedPageIndex = currentPageIndex
            bookInfoSyncedPageCount = activeChapterPageCount
            bookInfoSyncedOverallProgress = overallProgress.toFloat().coerceIn(0f, 1f)
            bookInfoSyncedReadSeconds = totalReadSeconds
        }
        val bookInfoChapterProgressFraction = remember(bookInfoSyncedPageIndex, bookInfoSyncedPageCount) {
            ((bookInfoSyncedPageIndex + 1).toFloat() / bookInfoSyncedPageCount.coerceAtLeast(1).toFloat())
                .coerceIn(0f, 1f)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (tocSheetVisible || tocWarmMounted) {
                MorphSheetZLayeredHost(
                    zIndex = if (tocSheetVisible) tocZIndex else -1f,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.Toc,
                    sheetWidthDp = fullSheetWidthDp,
                    sheetHeightDp = tocSheetHeightDp,
                    sheetBottomOffsetDp = bottomAnchoredSheetOffsetDp,
                    endCornerDp = 28.dp,
                    targetOpen = tocTargetOpen,
                    isSheetVisible = tocSheetVisible,
                    morph = tocMorph,
                    restingOriginBoundsInRoot = tocOrbBoundsInRoot,
                    tapOriginBoundsInRoot = tocTapOriginBoundsInRoot,
                    originIconColor = tocIconColor,
                    originSubLabelColor = tocIconColor,
                ) {
                    ReaderTocFloatingPanel(
                        book = book,
                        currentChapterIndex = tocSyncedChapterIndex,
                        showBookmarks = tocShowsBookmarks,
                        isInteractive = tocTargetOpen,
                        onToggleBookmarks = {
                            if (tocTargetOpen) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onTocShowsBookmarksChange(it)
                            }
                        },
                        palette = effectiveGlassPalette,
                        glass = glass,
                        onClosePanel = {
                            if (tocTargetOpen) {
                                onOverlayStateChange(ReaderOverlayState.Chrome)
                            }
                        },
                        onSelectChapter = { idx ->
                            if (tocTargetOpen) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onRequestExternalJump(idx, 0)
                                onOverlayStateChange(ReaderOverlayState.None)
                            }
                        },
                        onSelectBookmark = { bm ->
                            if (tocTargetOpen) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectBookmark(bm)
                                onOverlayStateChange(ReaderOverlayState.None)
                            }
                        },
                        onRemoveBookmark = { bmId ->
                            if (tocTargetOpen) {
                                onRemoveBookmark(bmId)
                            }
                        },
                        onRenameBookmark = { bm, customTitle ->
                            if (tocTargetOpen) {
                                onRenameBookmark(bm.id, customTitle)
                            }
                        },
                        annotations = annotations,
                        colorSemantics = colorSemantics,
                        isMangaMode = isMangaMode,
                        bookImages = bookImages,
                        resolveChapterThumbSrc = resolveChapterThumbSrc,
                        onSelectAnnotation = { ann ->
                            if (tocTargetOpen) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectAnnotation?.invoke(ann)
                                onOverlayStateChange(ReaderOverlayState.None)
                            }
                        },
                        onDeleteAnnotation = { annId ->
                            if (tocTargetOpen) {
                                onDeleteAnnotation?.invoke(annId)
                            }
                        },
                        onExportMarkdown = onExportMarkdown,
                    )
                }
            }

            if (settingsSheetVisible || settingsWarmMounted) {
                MorphSheetZLayeredHost(
                    zIndex = if (settingsSheetVisible) settingsZIndex else -1f,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.Settings,
                    sheetWidthDp = fullSheetWidthDp,
                    sheetHeightDp = settingsSheetHeightDp,
                    sheetBottomOffsetDp = bottomAnchoredSheetOffsetDp,
                    endCornerDp = 28.dp,
                    hasBookOverride = hasBookOverride,
                    targetOpen = settingsTargetOpen,
                    isSheetVisible = settingsSheetVisible,
                    morph = settingsMorph,
                    restingOriginBoundsInRoot = aaPillBoundsInRoot,
                    tapOriginBoundsInRoot = aaTapOriginBoundsInRoot,
                    originIconColor = aaLabelColor,
                    originSubLabelColor = aaLabelColor,
                    sheetGhostAlphaProvider = settingsGhostAlphaProvider,
                ) {
                    ReaderSettingsFloatingPanel(
                        bookTitle = book.title,
                        globalStyle = globalStyle,
                        effectiveStyle = style,
                        bookOverride = bookOverride,
                        importedFonts = importedFonts,
                        palette = effectiveGlassPalette,
                        themeSwatchColor = themeSwatchColor,
                        glass = glass,
                        isInteractive = settingsTargetOpen,
                        onSliderDraggingChanged = { dragging ->
                            isSettingsSliderDragging = dragging
                            if (!dragging) {
                                latestOnSettingsBackdropSuspendChanged(false)
                            }
                        },
                        onTypographyDragDraftChanged = onTypographyDragDraftChanged,
                        onTypographyDragCommit = onTypographyDragCommit,
                        onImportFontClick = onImportFontClick,
                        onEnableBookOverride = onEnableBookOverride,
                        onUpdateBookOverride = onUpdateBookOverride,
                        onResetBookOverride = onResetBookOverride,
                        onPromoteBookOverrideToGlobal = onPromoteBookOverrideToGlobal,
                        onClosePanel = {
                            if (settingsTargetOpen) {
                                onOverlayStateChange(ReaderOverlayState.Chrome)
                            }
                        },
                        onUpdateGlobalStyle = { nextStyle ->
                            if (settingsTargetOpen) {
                                onUpdateStyle(nextStyle)
                            }
                        },
                    )
                }
            }

            // Top-anchored Page Jump sheet morphing seamlessly from the WHOLE top-right fused capsule
            if (pageWheelSheetVisible) {
                MorphSheetZLayeredHost(
                    zIndex = pageWheelZIndex,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.PageWheel,
                    sheetWidthDp = wheelBarWidthDp,
                    sheetHeightDp = wheelBarHeightDp,
                    sheetTopOffsetDp = safeTop + 6.dp,
                    endCornerDp = 26.dp,
                    targetOpen = pageWheelTargetOpen,
                    morph = pageWheelMorph,
                    restingOriginBoundsInRoot = topFusedCapsuleBoundsInRoot,
                    tapOriginBoundsInRoot = topCapsuleTapOriginBoundsInRoot,
                    originIconColor = dockActiveTint,
                    originSubLabelColor = dockActiveTint,
                    originInactiveIconColor = glass.text,
                    hasActiveSearchSession = showTopSearchAction && hasActiveSearchSession,
                    showTopSearchAction = showTopSearchAction,
                    showTopGalleryAction = showTopGalleryAction,
                ) {
                    ReaderChapterPageWheelPanel(
                        chapterTitle = activeChapterTitle,
                        chapterIndex = displayChapterIndex,
                        currentPageIndex = currentPageIndex,
                        pageCount = activeChapterPageCount,
                        palette = effectiveGlassPalette,
                        glass = glass,
                        view = view,
                        isInteractive = pageWheelTargetOpen,
                        onJumpToPage = { targetPg ->
                            if (pageWheelTargetOpen) {
                                onPageWheelJumpToPage(targetPg)
                            }
                        },
                        chapterCount = chapterCount,
                        currentChapterIndex = displayChapterIndex,
                        chapterTitles = chapterTitles,
                        isMangaMode = isMangaMode,
                        onSelectChapter = { chIdx ->
                            if (pageWheelTargetOpen) {
                                onPageWheelSelectChapter(chIdx)
                            }
                        },
                        returnToPositionLabel = returnToPositionLabel,
                        onReturnToPreviousPosition = onReturnToPreviousPosition,
                    )
                }
            }

            // Full-Book Search sheet morphing seamlessly from the WHOLE top-right fused capsule
            if (showTopSearchAction && (searchSheetVisible || searchWarmMounted)) {
                MorphSheetZLayeredHost(
                    zIndex = if (searchSheetVisible) searchZIndex else -1f,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.Search,
                    sheetWidthDp = fullSheetWidthDp,
                    sheetHeightDp = fullSheetHeightDp,
                    sheetTopOffsetDp = safeTop + 6.dp,
                    endCornerDp = 28.dp,
                    targetOpen = searchTargetOpen,
                    isSheetVisible = searchSheetVisible,
                    morph = searchMorph,
                    restingOriginBoundsInRoot = topFusedCapsuleBoundsInRoot,
                    tapOriginBoundsInRoot = topCapsuleTapOriginBoundsInRoot,
                    originIconColor = dockActiveTint,
                    originSubLabelColor = dockActiveTint,
                    originInactiveIconColor = glass.text,
                    hasActiveSearchSession = hasActiveSearchSession,
                    showTopSearchAction = showTopSearchAction,
                    showTopGalleryAction = showTopGalleryAction,
                ) {
                    ReaderSearchOverlaySheet(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        hits = searchHits,
                        isSearching = isSearching,
                        searchedChapters = searchedChapters,
                        totalChapters = chapterCount,
                        activeHitIndex = activeSearchHitIndex,
                        palette = effectiveGlassPalette,
                        readerPalette = readerPaper,
                        style = style,
                        backdrop = null,
                        isInteractive = searchTargetOpen,
                        onSelectHit = { hit, idx ->
                            if (searchTargetOpen) {
                                onSelectSearchHit(hit, idx)
                            }
                        },
                        onClose = {
                            if (searchTargetOpen) {
                                onOverlayStateChange(ReaderOverlayState.Chrome)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Book Images Gallery sheet morphing seamlessly from the WHOLE top-right fused capsule
            if (imagesGallerySheetVisible || (showTopGalleryAction && imagesGalleryWarmMounted)) {
                MorphSheetZLayeredHost(
                    zIndex = if (imagesGallerySheetVisible) imagesGalleryZIndex else -1f,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.ImagesGallery,
                    sheetWidthDp = fullSheetWidthDp,
                    sheetHeightDp = fullSheetHeightDp,
                    sheetTopOffsetDp = safeTop + 6.dp,
                    endCornerDp = 28.dp,
                    targetOpen = imagesGalleryTargetOpen,
                    isSheetVisible = imagesGallerySheetVisible,
                    morph = imagesGalleryMorph,
                    restingOriginBoundsInRoot = topFusedCapsuleBoundsInRoot,
                    tapOriginBoundsInRoot = topCapsuleTapOriginBoundsInRoot,
                    originIconColor = dockActiveTint,
                    originSubLabelColor = dockActiveTint,
                    originInactiveIconColor = glass.text,
                    hasActiveSearchSession = showTopSearchAction && hasActiveSearchSession,
                    showTopSearchAction = showTopSearchAction,
                    showTopGalleryAction = showTopGalleryAction,
                ) {
                    if (book.format == com.squartor.reader.model.BookFormat.webComic) {
                        val currentChapterPageImageSrcs = remember(displayChapterIndex, chapterPagesMap[displayChapterIndex]) {
                            chapterPagesMap[displayChapterIndex]
                                ?.mapNotNull { page ->
                                    page.elements.firstNotNullOfOrNull { (it as? PageElement.ImageSlice)?.imageSrc }
                                }
                                .orEmpty()
                        }
                        ReaderWebComicPageGridSheet(
                            bookTitle = book.title,
                            chapterTitle = activeChapterTitle,
                            pageImageSrcs = currentChapterPageImageSrcs,
                            currentPageIndex = currentPageIndex,
                            isInteractive = imagesGalleryTargetOpen,
                            palette = effectiveGlassPalette,
                            readerPalette = readerPaper,
                            onSelectPage = { pgIdx ->
                                if (imagesGalleryTargetOpen) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onRequestExternalJump(displayChapterIndex, pgIdx)
                                    onOverlayStateChange(ReaderOverlayState.None)
                                }
                            },
                            onClose = {
                                if (imagesGalleryTargetOpen) {
                                    onOverlayStateChange(ReaderOverlayState.Chrome)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        ReaderImagesGallerySheet(
                            images = bookImages,
                            isLoading = isLoadingBookImages,
                            palette = effectiveGlassPalette,
                            readerPalette = readerPaper,
                            style = style,
                            backdrop = null,
                            isInteractive = imagesGalleryTargetOpen,
                            hiddenImageSrc = hiddenGalleryImageSrc,
                            onOpenImage = { item, idx, bounds ->
                                if (imagesGalleryTargetOpen) {
                                    onOpenGalleryImage(item, idx, bounds)
                                }
                            },
                            onJumpToImageLocation = { item ->
                                if (imagesGalleryTargetOpen) {
                                    onLocateImageInText(item)
                                }
                            },
                            onClose = {
                                if (imagesGalleryTargetOpen) {
                                    onOverlayStateChange(ReaderOverlayState.Chrome)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // Full-height Borderless Book Info sheet morphing from bottom Dock center Book capsule
            if (bookInfoSheetVisible || bookInfoWarmMounted) {
                MorphSheetZLayeredHost(
                    zIndex = if (bookInfoSheetVisible) bookInfoZIndex else -1f,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.BookInfo,
                    sheetWidthDp = fullSheetWidthDp,
                    sheetHeightDp = fullSheetHeightDp,
                    sheetBottomOffsetDp = maxOf(dockBottomDp, 16.dp),
                    endCornerDp = 28.dp,
                    targetOpen = bookInfoTargetOpen,
                    isSheetVisible = bookInfoSheetVisible,
                    morph = bookInfoMorph,
                    restingOriginBoundsInRoot = chapterCapsuleBoundsInRoot,
                    tapOriginBoundsInRoot = chapterTapOriginBoundsInRoot,
                    originIconColor = dockActiveTint,
                    originSubLabelColor = dockActiveTint,
                    bookInfoPreviewBook = book,
                    bookInfoPreviewProgress = bookInfoSyncedOverallProgress,
                    externalDragOffsetYProvider = bookInfoPullController.offsetYProvider,
                ) {
                    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
                    DisposableEffect(bookInfoSheetVisible, homeSearchFlipHost, onRequestExternalJump, onOverlayStateChange, onBack) {
                        if (bookInfoSheetVisible) {
                            homeSearchFlipHost?.onJumpOpenReaderToChapter = { targetChapterIdx ->
                                onRequestExternalJump(targetChapterIdx, 0)
                                onOverlayStateChange(ReaderOverlayState.None)
                            }
                            homeSearchFlipHost?.onDismissOpenReaderForTagSearch = {
                                onOverlayStateChange(ReaderOverlayState.None)
                                onBack()
                            }
                        }
                        onDispose {
                            if (bookInfoSheetVisible) {
                                homeSearchFlipHost?.onJumpOpenReaderToChapter = null
                                homeSearchFlipHost?.onDismissOpenReaderForTagSearch = null
                            }
                        }
                    }
                    val openWebComicDetailAction: ((androidx.compose.ui.geometry.Rect, androidx.compose.ui.geometry.Rect) -> Unit)? =
                        remember(book, homeSearchFlipHost) {
                            val comicMeta = book.remoteComicMeta
                            val novelMeta = book.remoteNovelMeta
                            when {
                                book.format == com.squartor.reader.model.BookFormat.webComic && comicMeta != null -> {
                                    { coverRect, cardRect ->
                                        val summary = com.squartor.reader.comic.VeneraComicSummary(
                                            sourceKey = comicMeta.sourceKey,
                                            sourceName = comicMeta.sourceName,
                                            id = comicMeta.comicId,
                                            title = book.title,
                                            subtitle = book.author,
                                            cover = comicMeta.coverUrl,
                                            tags = comicMeta.tags,
                                            description = comicMeta.description,
                                        )
                                        val thumbBmp = runCatching {
                                            com.squartor.reader.ui.glass.CoverAssetCache.getThumb(book.id)?.asAndroidBitmap()
                                        }.getOrNull()
                                        if (homeSearchFlipHost?.standaloneDetailLaunchState?.value == null) {
                                            homeSearchFlipHost?.onNavigateToComicDetailFromReader?.invoke(
                                                summary,
                                                coverRect,
                                                cardRect,
                                                thumbBmp,
                                            )
                                        }
                                    }
                                }
                                (book.format == com.squartor.reader.model.BookFormat.webNovel || novelMeta != null) && novelMeta != null -> {
                                    { coverRect, cardRect ->
                                        val novelSummary = com.squartor.reader.novel.OnlineNovelSummary(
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
                                        val thumbBmp = runCatching {
                                            com.squartor.reader.ui.glass.CoverAssetCache.getThumb(book.id)?.asAndroidBitmap()
                                        }.getOrNull()
                                        if (homeSearchFlipHost?.standaloneDetailLaunchState?.value == null) {
                                            homeSearchFlipHost?.onNavigateToNovelDetailFromReader?.invoke(
                                                novelSummary,
                                                coverRect,
                                                cardRect,
                                                thumbBmp,
                                            )
                                        }
                                    }
                                }
                                else -> null
                            }
                        }
                    ReaderBookInfoSheet(
                        book = book,
                        extendedMeta = extendedMeta,
                        totalReadSeconds = bookInfoSyncedReadSeconds,
                        currentChapterIndex = bookInfoSyncedChapterIndex,
                        currentPage = bookInfoSyncedPageIndex,
                        totalPages = bookInfoSyncedPageCount,
                        chapterProgressFraction = bookInfoChapterProgressFraction,
                        palette = effectiveGlassPalette,
                        readerPalette = readerPaper,
                        style = style,
                        backdrop = null,
                        isSheetVisible = bookInfoSheetVisible,
                        hideCoverForDetailTransition = homeSearchFlipHost?.standaloneDetailHideCoverState?.value == true,
                        onRatingChange = { nextRating ->
                            onUpdateBookRatingAndFavorite(nextRating, null)
                        },
                        onToggleFavorite = {
                            onUpdateBookRatingAndFavorite(null, !book.isFavorite)
                        },
                        onOpenSeries = onOpenSeries,
                        onEditBookInfo = onEditBookInfo,
                        onOpenComicDetail = openWebComicDetailAction,
                        onRestartReading = onRestartReading,
                        onShareExcerpt = onShareExcerpt,
                        pullOffsetYProvider = bookInfoPullController.offsetYProvider,
                        onPullDownDelta = bookInfoPullController.onPullDownDelta,
                        onPullDownRelease = bookInfoPullController.onPullDownRelease,
                        onClose = {
                            if (bookInfoTargetOpen) {
                                onOverlayStateChange(ReaderOverlayState.Chrome)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Native upward-morphing Liquid Glass Listen & TTS Sheet blooming directly from bottom strip
            if (ttsSheetVisible) {
                val activeChapterTitle = book.chapters.getOrNull(displayChapterIndex)?.title ?: displayChapterTitle
                val rawTtsHeightDp = if (ttsState.availableVoices.isNotEmpty()) 420.dp else 358.dp
                val ttsSheetHeightDp = rawTtsHeightDp.coerceAtMost(
                    (hostMaxHeight - safeTop - dockBottomDp - 44.dp).coerceAtLeast(310.dp),
                )
                MorphSheetZLayeredHost(
                    zIndex = ttsZIndex,
                    env = morphSheetEnv,
                    morphOrigin = ReaderMorphOrigin.TtsSettings,
                    sheetWidthDp = wheelBarWidthDp,
                    sheetHeightDp = ttsSheetHeightDp,
                    sheetBottomOffsetDp = maxOf(dockBottomDp - 4.dp, 16.dp),
                    endCornerDp = 28.dp,
                    targetOpen = ttsTargetOpen,
                    morph = ttsMorph,
                    restingOriginBoundsInRoot = chapterStripBoundsInRoot,
                    tapOriginBoundsInRoot = ttsTapOriginBoundsInRoot,
                    originIconColor = dockActiveTint,
                    originSubLabelColor = dockActiveTint,
                    externalDragOffsetYProvider = ttsPullController.offsetYProvider,
                ) {
                    ReaderTtsSettingsPanel(
                        chapterTitle = activeChapterTitle,
                        ttsState = ttsState,
                        palette = effectiveGlassPalette,
                        glass = glass,
                        isInteractive = ttsTargetOpen,
                        onTogglePlayPause = onStartOrToggleTts,
                        onSkipSentence = { delta -> audiobookHostRef?.onSkipSentence?.invoke(delta) },
                        onOpenFullScreenPlayer = audiobookHostRef?.let { host ->
                            {
                                onOverlayStateChange(ReaderOverlayState.Chrome)
                                host.onOpenPlayerFromAnchor(chapterStripBoundsInRoot)
                            }
                        },
                        onSetSpeechRate = onSetTtsSpeechRate,
                        onSetSleepTimer = onSetTtsSleepTimer,
                        onSelectVoice = onSelectTtsVoice,
                        onSetFollowHighlight = onSetTtsFollowHighlight,
                        onStopTts = {
                            onStopTts()
                            onOverlayStateChange(ReaderOverlayState.Chrome)
                        },
                        onPullDownDelta = ttsPullController.onPullDownDelta,
                        onPullDownRelease = ttsPullController.onPullDownRelease,
                        onClose = {
                            if (ttsTargetOpen) {
                                onOverlayStateChange(ReaderOverlayState.Chrome)
                            }
                        },
                    )
                }
            }
        }
    }
}
