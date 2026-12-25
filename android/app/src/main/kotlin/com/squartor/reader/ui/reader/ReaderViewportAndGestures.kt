package com.squartor.reader.ui.reader

import android.os.SystemClock
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Registers hardware volume-key page turns into [ReaderVolumeKeyBridge] with repeat-rate throttling
 * and automatic inhibition while overlays, loupe, selection, or closing animations are active.
 */
@Composable
internal fun ReaderVolumeKeyBridgeEffect(
    style: ReadingStyle,
    isClosing: Boolean,
    isMangaRtlActive: Boolean,
    mangaLoupeState: MangaLoupeState,
    interaction: ReaderInteractionState,
    pagination: ReaderPaginationRuntime,
    fixedLayoutState: FixedLayoutReaderState? = null,
    pdfReaderState: PdfReaderState? = null,
) {
    val latestVolumeKeyPageTurn by rememberUpdatedState(style.volumeKeyPageTurn)
    val latestReverseVolumeKeyPageTurn by rememberUpdatedState(style.reverseVolumeKeyPageTurn)
    val latestIsMangaRtl by rememberUpdatedState(fixedLayoutState?.meta?.pageProgressionRtl ?: isMangaRtlActive)
    val latestIsClosing by rememberUpdatedState(isClosing)
    val latestFixedLayoutState by rememberUpdatedState(fixedLayoutState)
    val latestPdfReaderState by rememberUpdatedState(pdfReaderState)
    var lastVolumeKeyTurnUptimeMs by remember { mutableLongStateOf(0L) }

    SideEffect {
        ReaderVolumeKeyBridge.onVolumeKeyAction = { isVolumeUp, isActionDown, repeatCount ->
            if (latestIsClosing ||
                !latestVolumeKeyPageTurn ||
                interaction.overlayState != ReaderOverlayState.None ||
                mangaLoupeState.isActive ||
                interaction.activeImageViewer != null ||
                interaction.activeSelectionRange != null ||
                interaction.activeQuoteCardText != null ||
                interaction.activeFootnote != null
            ) {
                false
            } else {
                if (isActionDown) {
                    val nowMs = SystemClock.uptimeMillis()
                    if (repeatCount == 0 || nowMs - lastVolumeKeyTurnUptimeMs >= 165L) {
                        lastVolumeKeyTurnUptimeMs = nowMs
                        val goNext = resolveVolumeKeyAdvancesNext(
                            isVolumeUp = isVolumeUp,
                            reverseVolumeKeyPageTurn = latestReverseVolumeKeyPageTurn,
                            isMangaRtl = latestIsMangaRtl,
                        )
                        val pdf = latestPdfReaderState
                        val fxl = latestFixedLayoutState
                        if (pdf != null) {
                            if (goNext) pdf.goToNextPage() else pdf.goToPreviousPage()
                        } else if (fxl != null) {
                            if (goNext) fxl.goToNextPage() else fxl.goToPreviousPage()
                        } else if (goNext) {
                            pagination.goToNextPageOrChapter(0.78f)
                        } else {
                            pagination.goToPreviousPageOrChapter(0.78f)
                        }
                    }
                }
                true
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            ReaderVolumeKeyBridge.onVolumeKeyAction = null
        }
    }
}

internal fun findTappedFootnoteOnPage(
    localOffset: Offset,
    isPaged: Boolean,
    density: Float,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    pagination: ReaderPaginationRuntime,
): Pair<PageFootnoteHit, Rect>? {
    val padPx = 14f * density
    if (isPaged) {
        val activePage = pagination.pagerWindowState.slots.getOrNull(pagination.activePagedSlotIdx)?.page
            ?: pagination.composedPages.getOrNull(pagination.currentPageIndex)
            ?: return null
        for (el in activePage.elements) {
            if (el !is PageElement.TextSlice || el.footnotes.isEmpty()) continue
            val sliceX = horizontalMarginPx.toFloat() + if (el.isQuote) el.quoteInsetPx else 0f
            val sliceY = topMarginPx.toFloat() + el.yOffset
            for (hit in el.footnotes) {
                val badgeRect = Rect(
                    left = sliceX + hit.left,
                    top = sliceY + hit.top,
                    right = sliceX + hit.right,
                    bottom = sliceY + hit.bottom,
                )
                if (localOffset.x >= badgeRect.left - padPx &&
                    localOffset.x <= badgeRect.right + padPx &&
                    localOffset.y >= badgeRect.top - padPx &&
                    localOffset.y <= badgeRect.bottom + padPx
                ) {
                    return hit to badgeRect
                }
            }
        }
    } else {
        val info = pagination.scrollListState.layoutInfo
        val vpStart = info.viewportStartOffset.toFloat()
        for (vis in info.visibleItemsInfo) {
            val streamItem = pagination.scrollStreamItems.getOrNull(vis.index) as? ScrollStreamItem.PageBlock ?: continue
            val itemTopY = vis.offset.toFloat() - vpStart
            for (el in streamItem.page.elements) {
                if (el !is PageElement.TextSlice || el.footnotes.isEmpty()) continue
                val sliceX = horizontalMarginPx.toFloat() + if (el.isQuote) el.quoteInsetPx else 0f
                val sliceY = itemTopY + el.yOffset
                for (hit in el.footnotes) {
                    val badgeRect = Rect(
                        left = sliceX + hit.left,
                        top = sliceY + hit.top,
                        right = sliceX + hit.right,
                        bottom = sliceY + hit.bottom,
                    )
                    if (localOffset.x >= badgeRect.left - padPx &&
                        localOffset.x <= badgeRect.right + padPx &&
                        localOffset.y >= badgeRect.top - padPx &&
                        localOffset.y <= badgeRect.bottom + padPx
                    ) {
                        return hit to badgeRect
                    }
                }
            }
        }
    }
    return null
}

/**
 * Isolated recomposition boundary for the primary reading viewport:
 * - Layer 1: Backdrop-registered paper stage + touch/tap/footnote gesture dispatch + `ReaderPageViewport`
 *   (Pager / Curl / Continuous Scroll).
 * - Layer 1.3: Zero-recomposition `ReaderTypographyPreviewOverlaySlot` for 144Hz `Aa` slider drags.
 * - Layer 1.5: Lens Mode anchor-sentence margin indicator.
 * - Layer 2: `ReaderPaperFooter` (with manga whisper-thin edge feather & bookmark ribbon sync).
 */
@Composable
internal fun BoxScope.ReaderViewportStageLayer(
    book: BookEntry,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    effectiveGlassPalette: AppPalette,
    isPaperDark: Boolean,
    activeReaderBackdrop: GlassSceneBackdrop?,
    paperWipeState: ReaderPaperWipeState? = null,
    immersiveReady: Boolean,
    isClosing: Boolean,
    clockText: String,
    screenWidthPx: Int,
    screenHeightPx: Int,
    navBarBottom: Dp,
    safeBottom: Dp,
    effectiveTopPadding: Dp,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    bottomMarginPx: Int,
    contentWidthPx: Int,
    contentHeightPx: Int,
    density: Float,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    footnoteAccentArgb: Int,
    heroHiddenCoverSrc: String?,
    contentState: ReaderBookContentState,
    pagination: ReaderPaginationRuntime,
    interaction: ReaderInteractionState,
    typographyDragStates: ReaderTypographyDragStates,
    mangaLoupeState: MangaLoupeState,
    ttsState: TtsPlaybackState,
    readerRootCoordsHolder: Array<LayoutCoordinates?>,
    view: View,
    loadImageBytes: suspend (String) -> ByteArray?,
    onPostBackdropDraw: ((DrawScope) -> Unit)? = null,
    mangaScrollOverlayState: ReaderMangaScrollOverlayState? = null,
) {
    val scope = rememberCoroutineScope()
    val detectedImageBook = contentState.detectedImageBook
    val chapterCount = contentState.chapterCount
    val liveOuterGlassBackdrop = com.squartor.reader.ui.glass.LocalVitroBackdrop.current
    val scrollFooterFadeSpec = remember(style.readingFlow.isPaged, detectedImageBook, isPaperDark) {
        resolveReaderScrollFooterFadeSpec(
            isScrollMode = !style.readingFlow.isPaged,
            isMangaMode = detectedImageBook,
            isPaperDark = isPaperDark,
        )
    }
    var holdFooterForSheetClose by remember { mutableStateOf(false) }
    val isSideOverlayOpen = interaction.isSideOverlayOpen
    LaunchedEffect(isSideOverlayOpen) {
        if (isSideOverlayOpen) {
            holdFooterForSheetClose = true
        } else if (holdFooterForSheetClose) {
            delay(190L)
            holdFooterForSheetClose = false
        }
    }
    val footerAlphaState = animateFloatAsState(
        targetValue = if (interaction.overlayState == ReaderOverlayState.None && !holdFooterForSheetClose) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "footerAlpha",
    )
    val footerVisible by remember {
        derivedStateOf { footerAlphaState.value > 0.01f }
    }
    val bookmarkedPageKeys by remember(book.bookmarks) {
        derivedStateOf {
            if (book.bookmarks.isEmpty()) {
                emptySet()
            } else {
                val keys = HashSet<Long>(book.bookmarks.size)
                for (bm in book.bookmarks) {
                    val chPages = pagination.chapterPagesMap[bm.chapterIndex]
                    val resolvedPage = if (bm.charOffset > 0 && !chPages.isNullOrEmpty()) {
                        NativeStaticLayoutPager.findPageIndexForCharOffset(chPages, bm.charOffset)
                    } else {
                        bm.page
                    }
                    keys.add(CurlFooterConfig.bookmarkKey(bm.chapterIndex, resolvedPage))
                }
                keys
            }
        }
    }
    val hasBookmarkHere = CurlFooterConfig.bookmarkKey(
        pagination.displayChapterIndex,
        pagination.currentPageIndex,
    ) in bookmarkedPageKeys
    val footerAccentColor = effectiveGlassPalette.accentText
    val footerHorizontalPadding = maxOf(style.pageMargin.dp, 20.dp)
    val footerBottomPadding = maxOf(navBarBottom, 10.dp)
    val footerAlphaProvider = remember(footerAlphaState) { { footerAlphaState.value } }

    // Track whether scroll list or pager was mid-fling at touch down so stopping a scroll doesn't pop Chrome
    var wasScrollingOnDown by remember { mutableStateOf(false) }

    // 信息栏展开时，用户一旦手动滚动或左右滑动翻页，立即顺手收起信息栏，不遮挡视野
    LaunchedEffect(style.readingFlow, pagination.useCurlStage) {
        snapshotFlow {
            val manualMoving = if (style.readingFlow.isPaged) {
                (!pagination.useCurlStage && pagination.pagerState.isScrollInProgress && pagination.programmaticTurnCount == 0) ||
                    (pagination.useCurlStage && pagination.curlController.isCurling)
            } else {
                pagination.scrollListState.isScrollInProgress && pagination.programmaticTurnCount == 0
            }
            manualMoving && interaction.overlayState == ReaderOverlayState.Chrome
        }.collect { shouldDismissChrome ->
            if (shouldDismissChrome) {
                interaction.overlayState = ReaderOverlayState.None
            }
        }
    }

    val latestTapPageTurnEnabled by rememberUpdatedState(style.tapPageTurnEnabled)
    val latestReverseTapPageTurn by rememberUpdatedState(style.reverseTapPageTurn)
    val latestIsMangaRtl by rememberUpdatedState(pagination.isMangaRtlActive)

    fun dispatchReaderTapLocalX(localX: Float, localY: Float = screenHeightPx * 0.78f) {
        if (interaction.activeImageViewer != null || interaction.activeQuoteCardText != null || mangaLoupeState.isActive) return
        if (!immersiveReady || isClosing) return
        if (interaction.activeSelectionRange != null || interaction.characterPopoverNote != null) {
            interaction.requestDismissSelection()
            return
        }
        if (interaction.activeFootnote != null) {
            interaction.activeFootnote = null
            return
        }
        if (wasScrollingOnDown) {
            wasScrollingOnDown = false
            return
        }
        if (pagination.useCurlStage && pagination.curlController.isCurling) {
            return
        }
        val w = screenWidthPx.toFloat().coerceAtLeast(1f)
        val h = screenHeightPx.toFloat().coerceAtLeast(1f)
        val ratio = (localX / w).coerceIn(0f, 1f)
        val tapYRatio = (localY / h).coerceIn(0f, 1f)
        // 目录/设置/搜索等浮层面板展开时，点击外侧仅负责关闭面板，不触发误翻页。
        if (interaction.overlayState != ReaderOverlayState.None &&
            interaction.overlayState != ReaderOverlayState.Chrome
        ) {
            interaction.overlayState = ReaderOverlayState.None
            return
        }
        // 信息栏展开时不再吞掉整次点击：点左右翻页区照常翻页并顺手收起信息栏，
        // 只有点中央才单纯收起信息栏。
        val chromeWasOpen = interaction.overlayState == ReaderOverlayState.Chrome
        when (
            resolveReaderTapAction(
                tapXRatio = ratio,
                tapPageTurnEnabled = latestTapPageTurnEnabled,
                reverseTapPageTurn = latestReverseTapPageTurn,
                isMangaRtl = latestIsMangaRtl,
            )
        ) {
            ReaderTapAction.PreviousPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                pagination.goToPreviousPageOrChapter(tapYRatio)
            }
            ReaderTapAction.NextPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                pagination.goToNextPageOrChapter(tapYRatio)
            }
            ReaderTapAction.ToggleChrome -> {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                interaction.overlayState = if (chromeWasOpen) {
                    ReaderOverlayState.None
                } else {
                    ReaderOverlayState.Chrome
                }
            }
            ReaderTapAction.None -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
            }
        }
    }

    fun dispatchReaderTapLocalOffset(localOffset: Offset) {
        if (!immersiveReady || isClosing) return
        if (interaction.activeImageViewer != null) return
        if (interaction.activeFootnote != null) {
            interaction.activeFootnote = null
            return
        }
        if (interaction.overlayState == ReaderOverlayState.None && !wasScrollingOnDown) {
            val tapped = findTappedFootnoteOnPage(
                localOffset = localOffset,
                isPaged = style.readingFlow.isPaged,
                density = density,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                pagination = pagination,
            )
            if (tapped != null) {
                val (hit, badgeRect) = tapped
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                interaction.lastFootnoteAnchorRect = badgeRect
                interaction.footnoteMorphPresenting = true
                interaction.activeFootnote = ReaderFootnoteState(
                    label = hit.label,
                    content = hit.content,
                    anchorRect = badgeRect,
                )
                return
            }
        }
        dispatchReaderTapLocalX(localOffset.x, localOffset.y)
    }

    fun dispatchReaderTapRootX(rootX: Float) {
        val rootLeft = readerRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot()?.x ?: 0f
        dispatchReaderTapLocalX(rootX - rootLeft)
    }

    // Update via SideEffect + holder arrays so Kotlin FunctionReference.equals() never pins stale closures
    val tapLocalOffsetHolder = remember { arrayOf<(Offset) -> Unit>({}) }
    val tapRootXHolder = remember { arrayOf<(Float) -> Unit>({}) }
    val stableTapRootX = remember<(Float) -> Unit> { { rootX -> tapRootXHolder[0](rootX) } }
    SideEffect {
        tapLocalOffsetHolder[0] = { dispatchReaderTapLocalOffset(it) }
        tapRootXHolder[0] = { dispatchReaderTapRootX(it) }
    }

    // 1. Reader Canvas + Footer Layer (keeps persistent readerBackdrop mounted once activated so 2nd/Nth HUD re-open
    // never detaches Vitro coordinates/shader; idle HUD hides release FBO VRAM via compositingStrategy = Auto in ReaderScreen)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (activeReaderBackdrop != null) {
                    Modifier
                        .drawWithContent {
                            drawContent()
                            onPostBackdropDraw?.invoke(this)
                        }
                        .glassSceneBackdrop(activeReaderBackdrop)
                        .readerPaperWipeStage(paperWipeState)
                        .background(readerPaper.background)
                } else {
                    Modifier
                        .readerPaperWipeStage(paperWipeState)
                        .background(readerPaper.background)
                },
            )
            .then(
                if (!isClosing) {
                    Modifier
                        .pointerInput(style.readingFlow) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                wasScrollingOnDown = if (style.readingFlow.isPaged) {
                                    (pagination.pagerState.isScrollInProgress && pagination.programmaticTurnCount == 0) ||
                                        (pagination.useCurlStage && pagination.curlController.isCurling)
                                } else {
                                    pagination.scrollListState.isScrollInProgress && pagination.programmaticTurnCount == 0
                                }
                            }
                        }
                        .pointerInput(style.readingFlow, style.tapPageTurnEnabled, style.reverseTapPageTurn) {
                            val touchSlop = viewConfiguration.touchSlop
                            val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                                val startPos = down.position
                                val downTime = down.uptimeMillis
                                val pointerId = down.id
                                var cancelled = false
                                var upPos = startPos
                                var upTime = downTime
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    if (event.changes.count { it.pressed } > 1) {
                                        cancelled = true
                                        break
                                    }
                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                    if (change == null || change.isConsumed) {
                                        cancelled = true
                                        break
                                    }
                                    if (!change.pressed) {
                                        upPos = change.position
                                        upTime = change.uptimeMillis
                                        break
                                    }
                                    if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                                        cancelled = true
                                        break
                                    }
                                }
                                if (!cancelled &&
                                    upTime - downTime <= longPressTimeout &&
                                    hypot(upPos.x - startPos.x, upPos.y - startPos.y) <= touchSlop
                                ) {
                                    tapLocalOffsetHolder[0](upPos)
                                }
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        val curlFooterConfig = remember(
            pagination.useCurlStage,
            clockText,
            isPaperDark,
            chapterCount,
            bookmarkedPageKeys,
            footerAccentColor,
            footerHorizontalPadding,
            footerBottomPadding,
            footerVisible,
            footerAlphaProvider,
            detectedImageBook,
        ) {
            if (pagination.useCurlStage) {
                CurlFooterConfig(
                    clockText = clockText,
                    isPaperDark = isPaperDark,
                    chapterCount = chapterCount.coerceAtLeast(1),
                    bookmarkedPageKeys = bookmarkedPageKeys,
                    accentColor = footerAccentColor,
                    horizontalPadding = footerHorizontalPadding,
                    bottomPadding = footerBottomPadding,
                    footerVisible = footerVisible,
                    footerAlphaProvider = footerAlphaProvider,
                    isMangaPageMode = detectedImageBook,
                )
            } else {
                null
            }
        }

        // Stabilize all 8 viewport callbacks via a single SideEffect-updated holder so page flips,
        // clock ticks, or overlay state changes NEVER defeat Compose skippability of ReaderPageViewport.
        val viewportCallbacks = remember { ReaderViewportCallbacksHolder() }
        SideEffect {
            viewportCallbacks.liveChapterPageLookup = { chIdx -> pagination.chapterPagesMap[chIdx]?.firstOrNull() }
            viewportCallbacks.onImageDecoded = { contentState.notifyImageDecoded(it) }
            viewportCallbacks.onImageLongPress = { src, rect -> interaction.openImageViewer(src, rect) }
            viewportCallbacks.onTapAnnotation = { ann, _ ->
                if (interaction.overlayState == ReaderOverlayState.None &&
                    interaction.activeFootnote == null &&
                    interaction.activeImageViewer == null
                ) {
                    interaction.characterPopoverRect = null
                    interaction.characterPopoverNote = null
                    interaction.editingAnnotation = ann
                    interaction.editingCharacterNote = null
                    interaction.selectionInitialMode = if (!ann.noteText.isNullOrBlank()) {
                        SelectionPanelMode.NoteEditor
                    } else {
                        SelectionPanelMode.StyleAndColor
                    }
                    val safeEndInclusive = (ann.endCharOffset - 1).coerceAtLeast(ann.startCharOffset)
                    interaction.activeSelectionRange = ann.startCharOffset..safeEndInclusive
                    interaction.activeSelectionChapterIndex = ann.chapterIndex
                    interaction.selectionBloomOrigin = null
                    interaction.isSelectionDismissing = false
                    interaction.isSelectionDraggingHandle = false
                    scope.launch { interaction.selectionBloomAnim.snapTo(1f) }
                }
            }
            viewportCallbacks.onTapCharacterNote = { note, rect ->
                if (interaction.overlayState == ReaderOverlayState.None &&
                    interaction.activeFootnote == null &&
                    interaction.activeImageViewer == null
                ) {
                    interaction.dismissSelectionImmediate()
                    interaction.characterPopoverNote = note
                    interaction.characterPopoverRect = rect
                    interaction.editingCharacterNote = note
                    interaction.selectionInitialMode = SelectionPanelMode.Dictionary
                    interaction.isSelectionDismissing = false
                }
            }
            viewportCallbacks.onLongPressText = { hit, touchOffset ->
                if (interaction.overlayState == ReaderOverlayState.None &&
                    interaction.activeFootnote == null &&
                    interaction.activeImageViewer == null &&
                    interaction.activeQuoteCardText == null
                ) {
                    val pageObj = pagination.currentActivePageObj
                    if (pageObj != null) {
                        interaction.characterPopoverRect = null
                        interaction.characterPopoverNote = null
                        interaction.editingAnnotation = null
                        interaction.editingCharacterNote = null
                        interaction.selectionInitialMode = SelectionPanelMode.CompactBar
                        val expanded = NativeStaticLayoutPager.expandSelectionToClause(pageObj, hit.logicalCharOffset)
                        interaction.activeSelectionRange = expanded
                        interaction.activeSelectionChapterIndex = pagination.displayChapterIndex
                        interaction.selectionBloomOrigin = touchOffset
                        interaction.isSelectionDismissing = false
                        interaction.isSelectionDraggingHandle = false
                        scope.launch {
                            interaction.selectionBloomAnim.snapTo(0f)
                            interaction.selectionBloomAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                }
            }
            viewportCallbacks.onDragSelectionHandle = { isStartHandle, dragOffsetInPage ->
                interaction.handleSelectionHandleDrag(
                    isStartHandle = isStartHandle,
                    dragOffsetInPage = dragOffsetInPage,
                    pageObj = pagination.currentActivePageObj,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    view = view,
                )
            }
            viewportCallbacks.onDragSelectionHandleEnd = {
                interaction.endSelectionHandleDrag()
            }
        }
        val stableLiveChapterPageLookup = remember(viewportCallbacks) {
            { chIdx: Int -> viewportCallbacks.liveChapterPageLookup(chIdx) }
        }
        val stableOnImageDecoded = remember(viewportCallbacks) {
            { src: String -> viewportCallbacks.onImageDecoded(src) }
        }
        val stableOnImageLongPress = remember(viewportCallbacks) {
            { src: String, rect: Rect? -> viewportCallbacks.onImageLongPress(src, rect) }
        }
        val stableOnTapAnnotation = remember(viewportCallbacks) {
            { ann: ReaderAnnotation, rect: Rect -> viewportCallbacks.onTapAnnotation(ann, rect) }
        }
        val stableOnTapCharacterNote = remember(viewportCallbacks) {
            { note: CharacterNote, rect: Rect -> viewportCallbacks.onTapCharacterNote(note, rect) }
        }
        val stableOnLongPressText = remember(viewportCallbacks) {
            { hit: CharHitResult, off: Offset -> viewportCallbacks.onLongPressText(hit, off) }
        }
        val stableOnDragSelectionHandle = remember(viewportCallbacks) {
            { isStart: Boolean, off: Offset -> viewportCallbacks.onDragSelectionHandle(isStart, off) }
        }
        val stableOnDragSelectionHandleEnd = remember(viewportCallbacks) {
            { viewportCallbacks.onDragSelectionHandleEnd() }
        }
        val resolvedTtsHighlightRange = remember(
            ttsState.active,
            ttsState.followHighlight,
            ttsState.activeStartCharOffset,
            ttsState.activeEndCharOffset,
        ) {
            if (ttsState.active &&
                ttsState.followHighlight &&
                ttsState.activeStartCharOffset >= 0 &&
                ttsState.activeEndCharOffset > ttsState.activeStartCharOffset
            ) {
                ttsState.activeStartCharOffset until ttsState.activeEndCharOffset
            } else {
                null
            }
        }

        androidx.compose.runtime.CompositionLocalProvider(
            com.squartor.reader.ui.glass.LocalVitroBackdrop provides null,
        ) {
        ReaderPageViewport(
            bookId = book.id,
            style = style,
            readerPaper = readerPaper,
            currentChapterIndex = contentState.currentChapterIndex,
            chapterCount = chapterCount,
            composedPages = pagination.composedPages,
            immersiveReady = immersiveReady,
            isClosing = isClosing,
            overlayState = interaction.overlayState,
            isFootnoteOpen = interaction.activeFootnote != null,
            pagerState = pagination.pagerState,
            pagerWindowState = pagination.pagerWindowState,
            liveChapterPageLookup = stableLiveChapterPageLookup,
            scrollListState = pagination.scrollListState,
            curlController = pagination.curlController,
            scrollStreamItems = pagination.scrollStreamItems,
            directMangaScrollItemLookup = pagination.directMangaScrollItemLookup,
            density = density,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
            footnoteAccentArgb = footnoteAccentArgb,
            horizontalMarginPx = horizontalMarginPx,
            topMarginPx = topMarginPx,
            contentWidthPx = contentWidthPx,
            effectiveTopPadding = effectiveTopPadding,
            safeBottom = safeBottom,
            loadImageBytes = loadImageBytes,
            onImageDecoded = stableOnImageDecoded,
            hiddenImageSrc = interaction.activeImageViewer?.src ?: heroHiddenCoverSrc,
            hiddenFootnoteRect = if (interaction.activeFootnote != null || interaction.footnoteMorphPresenting) {
                interaction.activeFootnote?.anchorRect ?: interaction.lastFootnoteAnchorRect
            } else {
                null
            },
            onImageTapRootX = stableTapRootX,
            onImageLongPress = stableOnImageLongPress,
            curlFooterConfig = curlFooterConfig,
            bookmarkedPageKeys = bookmarkedPageKeys,
            bookmarkAccentColor = footerAccentColor,
            bookmarkAnimateToken = interaction.bookmarkPulseSeq,
            searchHighlight = interaction.searchHighlightState,
            imagePulse = interaction.imagePulseState,
            pageAnnotations = interaction.bookAnnotations,
            pageCharacterNotes = interaction.bookCharacterNotes,
            activeSelectionRange = interaction.activeSelectionRange,
            activeSelectionChapterIndex = interaction.activeSelectionChapterIndex,
            selectionBloomProgress = interaction.selectionBloomAnim.value,
            selectionBloomOrigin = interaction.selectionBloomOrigin,
            isSelectionDismissing = interaction.isSelectionDismissing,
            ttsHighlightRange = resolvedTtsHighlightRange,
            ttsHighlightChapterIndex = if (ttsState.active) ttsState.chapterIndex else -1,
            onTapAnnotation = stableOnTapAnnotation,
            onTapCharacterNote = stableOnTapCharacterNote,
            onLongPressText = stableOnLongPressText,
            onDragSelectionHandle = stableOnDragSelectionHandle,
            onDragSelectionHandleEnd = stableOnDragSelectionHandleEnd,
            isMangaMode = detectedImageBook,
            mangaLoupeState = if (detectedImageBook && style.mangaLoupeEnabled) mangaLoupeState else null,
            readerRootCoordsHolder = readerRootCoordsHolder,
            isMangaRtl = pagination.isMangaRtlActive,
            mangaSpreadSlots = pagination.activeMangaSpreadSlots,
            isWebComic = book.format == com.squartor.reader.model.BookFormat.webComic,
            chapterTitles = remember(book.chapters) { book.chapters.map { it.title } },
            onRequestStepChapter = if (book.format == com.squartor.reader.model.BookFormat.webComic) {
                { delta ->
                    val targetCh = (contentState.currentChapterIndex + delta)
                        .coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
                    if (targetCh != contentState.currentChapterIndex) {
                        contentState.requestExternalJump(targetCh, if (delta > 0) 0 else 99999)
                    }
                }
            } else {
                null
            },
            mangaScrollOverlayState = mangaScrollOverlayState,
        )
        }

        // 1.3 Fixed-Page Snapshot Typography Preview Canvas during Aa slider drags:
        // Isolated in a dedicated leaf composable so 144Hz slider drags recompose ONLY this leaf
        // (zero ReaderScreen recomposition!), and waits until chapterPaginatedSigMap matches the
        // exact post-commit pagination signature before revealing the freshly re-paginated chapter underneath.
        ReaderTypographyPreviewOverlaySlot(
            typographyDragDraftState = typographyDragStates.dragDraftState,
            pendingTypographyCommitDraftState = typographyDragStates.pendingCommitDraftState,
            pendingTypographyTargetSigState = typographyDragStates.pendingTargetSigState,
            frozenTypographySnapshotPageState = typographyDragStates.frozenSnapshotPageState,
            chapterPaginatedSigMap = pagination.chapterPaginatedSigMap,
            currentChapterIndex = contentState.currentChapterIndex,
            currentTargetSignature = pagination.currentTargetSignature,
            baseStyle = style,
            readerPaper = readerPaper,
            footnoteAccentArgb = footnoteAccentArgb,
            topMarginPx = topMarginPx,
            contentHeightPx = contentHeightPx,
            baseContentWidthPx = contentWidthPx,
            isPaperDark = isPaperDark,
            density = density,
        )

        // 1.5 Lens Mode anchor-sentence margin indicator (lights gently during live reflow, fades 800ms after release)
        var anchorStripVisible by remember(book.id) { mutableStateOf(false) }
        val lensModeActive = interaction.lensModeActive
        LaunchedEffect(lensModeActive) {
            if (lensModeActive) {
                anchorStripVisible = true
            } else if (anchorStripVisible) {
                delay(800L)
                anchorStripVisible = false
            }
        }
        val anchorStripAlpha by animateFloatAsState(
            targetValue = if (anchorStripVisible) 1f else 0f,
            animationSpec = if (anchorStripVisible) tween(durationMillis = 160) else tween(durationMillis = 420),
            label = "readerLensAnchorStripAlpha",
        )
        if (anchorStripAlpha > 0.004f) {
            val activePageForAnchor = pagination.composedPages.getOrNull(pagination.currentPageIndex)
            val anchorCharOffset = contentState.anchorCharOffset
            val anchorFraction = remember(activePageForAnchor, anchorCharOffset) {
                if (activePageForAnchor != null && anchorCharOffset >= 0) {
                    val span = (activePageForAnchor.endCharOffset - activePageForAnchor.startCharOffset)
                        .coerceAtLeast(1)
                    ((anchorCharOffset - activePageForAnchor.startCharOffset).toFloat() / span.toFloat())
                        .coerceIn(0.06f, 0.72f)
                } else {
                    0.16f
                }
            }
            val accentColor = effectiveGlassPalette.accentText
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barW = 3.dp.toPx()
                val haloW = 7.dp.toPx()
                val barH = 44.dp.toPx()
                val usableTop = topMarginPx.toFloat() + 8.dp.toPx()
                val usableBottom = (size.height - bottomMarginPx.toFloat() - barH - 88.dp.toPx())
                    .coerceAtLeast(usableTop + 1f)
                val barTop = usableTop + (usableBottom - usableTop) * anchorFraction
                val barLeft = (horizontalMarginPx.toFloat() - 9.dp.toPx()).coerceAtLeast(4.dp.toPx())
                // Subtle soft halo
                drawRoundRect(
                    color = accentColor.copy(alpha = (if (isPaperDark) 0.16f else 0.12f) * anchorStripAlpha),
                    topLeft = Offset(barLeft - (haloW - barW) * 0.5f, barTop - 3.dp.toPx()),
                    size = Size(haloW, barH + 6.dp.toPx()),
                    cornerRadius = CornerRadius(haloW * 0.5f, haloW * 0.5f),
                )
                // Core slender anchor marker
                drawRoundRect(
                    color = accentColor.copy(alpha = (if (isPaperDark) 0.62f else 0.50f) * anchorStripAlpha),
                    topLeft = Offset(barLeft, barTop),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                )
            }
        }

        // 2. Outer footer for paged slide/cover & novel scroll modes (curl renders inside each page;
        // manga scroll corner Liquid Glass pills render outside glassSceneBackdrop below for live refraction!)
        val scrollFooterBgBrush = remember(scrollFooterFadeSpec, readerPaper.background) {
            if (!scrollFooterFadeSpec.hasBackdrop) {
                null
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        readerPaper.background.copy(alpha = scrollFooterFadeSpec.midStopAlpha),
                        readerPaper.background.copy(alpha = scrollFooterFadeSpec.bottomStopAlpha),
                    ),
                )
            }
        }
        if (footerVisible &&
            !scrollFooterFadeSpec.useCornerPills &&
            (!pagination.useCurlStage || pagination.composedPages.isEmpty())
        ) {
            ReaderPaperFooter(
                clockText = clockText,
                isPaperDark = isPaperDark,
                currentPage = pagination.currentPageIndex + 1,
                pageCount = pagination.pageCount.coerceAtLeast(1),
                currentChapter = pagination.displayChapterIndex + 1,
                chapterCount = chapterCount.coerceAtLeast(1),
                isBookmarked = hasBookmarkHere,
                readerPaper = readerPaper,
                accentColor = footerAccentColor,
                horizontalPadding = footerHorizontalPadding,
                bottomPadding = footerBottomPadding,
                topFadePadding = scrollFooterFadeSpec.topFadePaddingDp.dp,
                scrollFadeBrush = scrollFooterBgBrush,
                isMangaPageMode = detectedImageBook,
                useLegibleTextShadow = scrollFooterFadeSpec.useLegibleTextShadow,
                useCornerPills = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = footerAlphaState.value },
            )
        }
    }

    // 2.5 Borderless Liquid Glass manga scroll corner pills & pull-to-chapter progress capsule
    // mounted OUTSIDE `glassSceneBackdrop` so both refract the live scrolling manga panels safely!
    if (footerVisible && scrollFooterFadeSpec.useCornerPills) {
        ReaderPaperFooter(
            clockText = clockText,
            isPaperDark = isPaperDark,
            currentPage = pagination.currentPageIndex + 1,
            pageCount = pagination.pageCount.coerceAtLeast(1),
            currentChapter = pagination.displayChapterIndex + 1,
            chapterCount = chapterCount.coerceAtLeast(1),
            isBookmarked = hasBookmarkHere,
            readerPaper = readerPaper,
            accentColor = footerAccentColor,
            horizontalPadding = footerHorizontalPadding,
            bottomPadding = footerBottomPadding,
            topFadePadding = 0.dp,
            scrollFadeBrush = null,
            isMangaPageMode = detectedImageBook,
            useLegibleTextShadow = false,
            useCornerPills = true,
            glassPalette = effectiveGlassPalette,
            glassStyle = style,
            glassBackdrop = liveOuterGlassBackdrop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = footerAlphaState.value },
        )
    }
    if (mangaScrollOverlayState != null &&
        book.format == com.squartor.reader.model.BookFormat.webComic &&
        !style.readingFlow.isPaged &&
        !isClosing
    ) {
        ReaderChapterPullGlassOverlay(
            state = mangaScrollOverlayState,
            palette = effectiveGlassPalette,
            style = style,
            isPaperDark = isPaperDark,
            backdrop = liveOuterGlassBackdrop,
            effectiveTopPadding = effectiveTopPadding,
            navBarBottom = navBarBottom,
        )
    }
}
