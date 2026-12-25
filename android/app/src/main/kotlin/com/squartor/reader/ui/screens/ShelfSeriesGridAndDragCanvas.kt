package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Zero-FBO resting Shelf book-stack underlay for the native iOS 26 [Ios26ZoomSpec] Series modal:
 * draws the 2 chromatic pastel back-cards and hardcover resting shadow directly behind the flying
 * card so they tuck smoothly into the expanding card on open and emerge together with the
 * underdamped landing overshoot on close (0px handoff jump into the resting Shelf slot).
 */
@Composable
internal fun SeriesHullRimAndFlyingCoversLayer(
    drawerBlock: ShelfBookBlock,
    morphState: SeriesMorphState,
    palette: AppPalette,
    resolvedIsFromCompactList: Boolean,
    @Suppress("UNUSED_PARAMETER") isSeriesOpen: Boolean,
    dismissedDuringReaderCloseState: State<Boolean>,
    resolvedIsReaderOverlayActiveState: State<Boolean>,
) {
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val isLightTheme = palette.isLight

    val leadBook = drawerBlock.books.firstOrNull()
    val coverColorBook = remember(drawerBlock.books) {
        drawerBlock.books.firstOrNull { !it.coverPath.isNullOrBlank() } ?: leadBook
    }
    val coverBookVersion = coverColorBook?.id?.let { CoverAssetCache.observeBookVersion(it) } ?: 0
    val rawCoverColor = remember(coverColorBook?.id, coverColorBook?.coverPath, coverBookVersion) {
        CoverAssetCache.getExtractedCoverColor(coverColorBook)
    }
    val chromaticCoverAccent = remember(rawCoverColor, isLightTheme) {
        resolveCoverShelfAccent(rawCoverColor = rawCoverColor, isLight = isLightTheme)
    }

    val stackPalette = remember(chromaticCoverAccent, isLightTheme, resolvedIsFromCompactList) {
        resolveShelfSeriesStackPalette(
            chromaticCoverAccent = chromaticCoverAccent,
            isLight = isLightTheme,
            isCompactList = resolvedIsFromCompactList,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val hullState = morphState.hullState
                morphState.ensureHullUpdatedForCurrentFrame()

                // Only suppress the stack/lead cover when `leadBook` ITSELF is owned by the
                // closing Reader Hero (`leadOwnedByHero`). Never hide Vol 1 blindly when a
                // sibling volume (e.g. Vol 4) is finishing its Reader Hero settle tail!
                val srcAlpha = hullState.sourceAlpha.coerceIn(0f, 1f)
                val checkHeroOwned = dismissedDuringReaderCloseState.value ||
                    resolvedIsReaderOverlayActiveState.value
                val leadOwnedByHero = checkHeroOwned && leadBook != null && heroSlotAlpha(leadBook.id) <= 0.01f
                if (!morphState.settledOpenState.value &&
                    !leadOwnedByHero &&
                    srcAlpha > 0.003f &&
                    leadBook != null
                ) {
                    val trackLead = hullState.oneShotLeadActive
                    val osX = if (trackLead) hullState.leadOvershootScaleX else hullState.overshootScaleX
                    val osY = if (trackLead) hullState.leadOvershootScaleY else hullState.overshootScaleY
                    val baseW = if (trackLead) hullState.leadWidth else hullState.width
                    val baseH = if (trackLead) hullState.leadHeight else hullState.height
                    val baseCx = if (trackLead) {
                        (hullState.leadLeft + hullState.leadRight) * 0.5f + hullState.leadOvershootOffsetX
                    } else {
                        (hullState.left + hullState.right) * 0.5f + hullState.overshootOffsetX
                    }
                    val baseCy = if (trackLead) {
                        (hullState.leadTop + hullState.leadBottom) * 0.5f + hullState.leadOvershootOffsetY
                    } else {
                        (hullState.top + hullState.bottom) * 0.5f + hullState.overshootOffsetY
                    }
                    val baseCorner = if (trackLead) hullState.leadCornerPx else hullState.cornerPx
                    val visW = (baseW * osX).coerceAtLeast(1f)
                    val visH = (baseH * osY).coerceAtLeast(1f)
                    val l = baseCx - visW * 0.5f
                    val topPx = baseCy - visH * 0.5f
                    val cr = (baseCorner * minOf(osX, osY))
                        .coerceIn(0f, minOf(visW, visH) * 0.5f)
                    val backCardsRetract = (1f - srcAlpha).coerceIn(0f, 1f)

                    if (drawerBlock.books.size > 1) {
                        drawShelfSeriesRestingBackCards(
                            leadLeft = l,
                            leadTop = topPx,
                            leadWidth = visW,
                            leadHeight = visH,
                            isCompactList = resolvedIsFromCompactList,
                            stackPalette = stackPalette,
                            alpha = srcAlpha,
                            retractFraction = backCardsRetract,
                        )
                    }
                    val restShadowAlpha = if (hullState.oneShotLeadActive) {
                        srcAlpha
                    } else {
                        srcAlpha * (1f - hullState.shadowFade.coerceIn(0f, 1f))
                    }
                    if (restShadowAlpha > 0.003f) {
                        drawShelfLeadCoverRestingShadow(
                            left = l,
                            top = topPx,
                            width = visW,
                            height = visH,
                            cornerRadiusPx = cr,
                            isCompactList = resolvedIsFromCompactList,
                            isLight = isLightTheme,
                            alpha = restShadowAlpha,
                        )
                    }
                }
            },
    )
}

/**
 * Scrollable internal Grid/List volume viewport, slot coordinate reporting, drag-reorder pointer
 * gesture handler, and follow-finger floating dragged card overlay.
 *
 * Isolated as an independent Composable so drag swaps, scroll-edge veil changes, and drag settle
 * frames never trigger recomposition of the top bar or sub-modals.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfSeriesGridAndDragCanvas(
    drawerBlockKey: String,
    drawerBlockTitle: String = "",
    isSeriesOpen: Boolean,
    seriesDrawerGridMode: Boolean,
    morphState: SeriesMorphState,
    reorderState: SeriesDragReorderState,
    modalGridState: LazyGridState,
    modalListState: LazyListState,
    floatingTopClearanceDp: Dp,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    seriesLiveState: SeriesModalLiveHolder,
    palette: AppPalette,
    accentOnGlass: Color,
    dismissNestedScroll: NestedScrollConnection? = null,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
) {
    val isReorderMode = subModalUiState.seriesReorderModeState.value
    val isManageMode = subModalUiState.seriesManageModeState.value
    val selectedVolumeIds = subModalUiState.selectedVolumeIdsState.value

    AnimatedContent(
        targetState = seriesDrawerGridMode,
        transitionSpec = {
            ((fadeIn(tween(180)) + scaleIn(initialScale = 0.98f, animationSpec = tween(180))) togetherWith
                fadeOut(tween(120))) using SizeTransform(clip = false) { _, _ ->
                spring(dampingRatio = 0.86f, stiffness = 420f)
            }
        },
        label = "seriesDrawerViewSwitch",
        modifier = Modifier.fillMaxWidth(),
    ) { useGrid ->
        // Apple-native razor-sharp hard clip at card edges (zero blurry top/bottom scroll fog over covers!)
        val topHeaderFadeModifier = Modifier
        seriesLiveState.topEdgeBlurEnabled = false
        seriesLiveState.topEdgeFadeStartPx = 0f
        seriesLiveState.topEdgeFadeEndPx = 0f
        seriesLiveState.bottomEdgeBlurEnabled = false
        seriesLiveState.bottomEdgeFadeSpanPx = 0f
        seriesLiveState.bottomEdgeFadeInsetPx = 0f
        seriesLiveState.edgeMaxBlurPx = 0f

        val dragContainerModifier = Modifier
            .fillMaxWidth()
            .onPlaced { reorderState.dragContainerCoordsHolder[0] = it }
            .then(
                if (dismissNestedScroll != null && isSeriesOpen && !isReorderMode && !isManageMode) {
                    Modifier.nestedScroll(dismissNestedScroll)
                } else {
                    Modifier
                },
            )
            .seriesDragReorderPointerInput(
                isSeriesOpen = isSeriesOpen,
                isReorderMode = isReorderMode,
                isGridMode = seriesDrawerGridMode,
                useGrid = useGrid,
                drawerBlockKey = drawerBlockKey,
                reorderState = reorderState,
            )

        if (!isSeriesOpen) {
            // Unmount LazyVerticalGrid / LazyColumn immediately on close so Compose's ScrollableNode
            // (a PointerInputModifierNode with sharePointerInputWithSiblings == false) never swallows
            // rapid taps on adjacent Shelf series/books while Series A gathers back to its stack.
            // Visible non-cover chrome (titles, progress, badges, dividers) still fades out smoothly
            // at the exact 0.00px scrolled cover coordinates captured before close.
            SeriesModalClosingChromeBranch(
                drawerBlockTitle = drawerBlockTitle,
                useGrid = useGrid,
                morphState = morphState,
                topHeaderFadeModifier = topHeaderFadeModifier,
                palette = palette,
                accentOnGlass = accentOnGlass,
            )
        } else if (useGrid) {
            SeriesModalGridBranch(
                drawerBlockTitle = drawerBlockTitle,
                isSeriesOpen = isSeriesOpen,
                isReorderMode = isReorderMode,
                isManageMode = isManageMode,
                selectedVolumeIds = selectedVolumeIds,
                morphState = morphState,
                reorderState = reorderState,
                modalGridState = modalGridState,
                floatingTopClearanceDp = floatingTopClearanceDp,
                dragContainerModifier = dragContainerModifier,
                topHeaderFadeModifier = topHeaderFadeModifier,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesModalViewportCoords = seriesModalViewportCoords,
                seriesLiveState = seriesLiveState,
                palette = palette,
                accentOnGlass = accentOnGlass,
                onLaunchBook = onLaunchBook,
            )
        } else {
            SeriesModalListBranch(
                isSeriesOpen = isSeriesOpen,
                isReorderMode = isReorderMode,
                isManageMode = isManageMode,
                selectedVolumeIds = selectedVolumeIds,
                morphState = morphState,
                reorderState = reorderState,
                modalListState = modalListState,
                dragContainerModifier = dragContainerModifier,
                topHeaderFadeModifier = topHeaderFadeModifier,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesModalViewportCoords = seriesModalViewportCoords,
                seriesLiveState = seriesLiveState,
                palette = palette,
                accentOnGlass = accentOnGlass,
                onLaunchBook = onLaunchBook,
            )
        }
    }
}

@Composable
private fun SeriesModalClosingChromeBranch(
    drawerBlockTitle: String,
    useGrid: Boolean,
    morphState: SeriesMorphState,
    topHeaderFadeModifier: Modifier,
    palette: AppPalette,
    accentOnGlass: Color,
) {
    val density = LocalDensity.current
    val listHorizPadPx = with(density) { 16.dp.roundToPx() }
    val listRowMetrics = morphState.listRowMetrics
    val listCoverTopInsetPx = with(density) { listRowMetrics.rowVerticalPadDp.roundToPx() }
    val closingEntries = morphState.flyingEntries.filter { !it.isOffscreenLead }
    if (closingEntries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val leadBookId = morphState.workingBooksRef[0].firstOrNull()?.id
    val bentoLayout = morphState.isBentoLayoutActive()
    val preResolvedRects = closingEntries.map { entry ->
        morphState.resolveFlyingEntryTargetRect(entry)
    }
    Layout(
        modifier = Modifier
            .fillMaxSize()
            .then(topHeaderFadeModifier),
        content = {
            closingEntries.forEachIndexed { index, entry ->
                val volume = entry.book
                val volumeCoverAlphaProvider = remember(volume.id, morphState) {
                    { morphState.coverAlphaForBook(volume.id) }
                }
                val volumeChromeAlphaProvider = remember(volume.id, morphState) {
                    { morphState.chromeAlphaForBook(volume.id) }
                }
                if (useGrid) {
                    val capturedRect = preResolvedRects[index]
                    val isHeroTile = bentoLayout && volume.id == leadBookId
                    SeriesVolumeGridTile(
                        book = volume,
                        palette = palette,
                        accentOnGlass = accentOnGlass,
                        coverAlpha = 1f,
                        coverAlphaProvider = volumeCoverAlphaProvider,
                        chromeAlphaProvider = volumeChromeAlphaProvider,
                        isReorderMode = false,
                        isDragged = false,
                        interactive = false,
                        dragHandleModifier = Modifier,
                        onHandlePlaced = null,
                        onCoverPlaced = null,
                        onOpen = { _ -> },
                        onOpenMoreMenu = {},
                        skipCoverAndAnimationsForClosing = false,
                        seriesTitle = drawerBlockTitle,
                        isBentoHero = isHeroTile,
                        bentoCoverHeightDp = with(density) { capturedRect.height.toDp() },
                        useBentoCaption = true,
                        isCompactCaption = morphState.isCompactCaption,
                    )
                } else {
                    SeriesVolumeRow(
                        book = volume,
                        listRowMetrics = listRowMetrics,
                        palette = palette,
                        accentOnGlass = accentOnGlass,
                        coverAlpha = 1f,
                        coverAlphaProvider = volumeCoverAlphaProvider,
                        chromeAlphaProvider = volumeChromeAlphaProvider,
                        isReorderMode = false,
                        isDragged = false,
                        interactive = false,
                        showDivider = index < closingEntries.lastIndex,
                        dragHandleModifier = Modifier,
                        onHandlePlaced = null,
                        onCoverPlaced = null,
                        onOpen = { _ -> },
                        onOpenMoreMenu = {},
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val layoutW = constraints.maxWidth.coerceAtLeast(1)
        val layoutH = if (constraints.hasBoundedHeight) {
            constraints.maxHeight.coerceAtLeast(1)
        } else {
            morphState.hullState.panelH.roundToInt().coerceAtLeast(1)
        }
        val hullState = morphState.hullState
        val resolvedRects = Array(closingEntries.size) { idx ->
            morphState.resolveFlyingEntryTargetRect(closingEntries[idx])
        }
        val listRowW = (layoutW - listHorizPadPx * 2).coerceAtLeast(1)
        val placeables = measurables.mapIndexed { idx, measurable ->
            if (useGrid) {
                val tileW = resolvedRects[idx].width.roundToInt().coerceIn(1, layoutW)
                measurable.measure(
                    Constraints(
                        minWidth = tileW,
                        maxWidth = tileW,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity,
                    ),
                )
            } else {
                measurable.measure(
                    Constraints(
                        minWidth = listRowW,
                        maxWidth = listRowW,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity,
                    ),
                )
            }
        }
        layout(layoutW, layoutH) {
            placeables.forEachIndexed { idx, placeable ->
                val rect = resolvedRects[idx]
                if (useGrid) {
                    val x = (rect.left - hullState.panelLeft).roundToInt()
                    val y = (rect.top - hullState.panelTop).roundToInt()
                    placeable.placeRelative(x, y)
                } else {
                    val y = (rect.top - hullState.panelTop).roundToInt() - listCoverTopInsetPx
                    placeable.placeRelative(listHorizPadPx, y)
                }
            }
        }
    }
}

private fun Modifier.seriesDragReorderPointerInput(
    isSeriesOpen: Boolean,
    isReorderMode: Boolean,
    isGridMode: Boolean,
    useGrid: Boolean,
    drawerBlockKey: String,
    reorderState: SeriesDragReorderState,
): Modifier {
    if (!isSeriesOpen || !isReorderMode) return this
    return pointerInput(isSeriesOpen, isReorderMode, isGridMode, drawerBlockKey) {
    if (!isSeriesOpen || !isReorderMode) return@pointerInput
    val handleInflatePx = 6.dp.toPx()
    val gridHandleZonePx = 46.dp.toPx()
    val listHandleZonePx = 54.dp.toPx()
    val touchSlopPx = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial,
        )
        if (reorderState.draggedBookId != null) return@awaitEachGesture
        val slotRects = reorderState.resolveLogicalSlotRects()
        if (slotRects.isEmpty()) return@awaitEachGesture

        var hitId: String? = null
        var hitDistSq = Float.MAX_VALUE
        for ((id, slot) in slotRects) {
            val hRect = if (isGridMode) {
                Rect(
                    left = (slot.right - gridHandleZonePx).coerceAtLeast(slot.left),
                    top = slot.top,
                    right = slot.right,
                    bottom = (slot.top + gridHandleZonePx).coerceAtMost(slot.bottom),
                )
            } else {
                Rect(
                    left = (slot.right - listHandleZonePx).coerceAtLeast(slot.left),
                    top = slot.top,
                    right = slot.right,
                    bottom = slot.bottom,
                )
            }
            if (hRect.inflate(handleInflatePx).contains(down.position)) {
                val dx = down.position.x - hRect.center.x
                val dy = down.position.y - hRect.center.y
                val dSq = dx * dx + dy * dy
                if (dSq < hitDistSq) {
                    hitDistSq = dSq
                    hitId = id
                }
            }
        }

        var startFingerPos = down.position
        if (hitId == null) {
            val bodyCandidateId = slotRects.entries.firstOrNull { (_, slot) ->
                slot.contains(down.position)
            }?.key ?: return@awaitEachGesture

            var cancelled = false
            val timedOut = withTimeoutOrNull(130L) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                        ?: ev.changes.firstOrNull()
                    if (ch == null || !ch.pressed) {
                        cancelled = true
                        break
                    }
                    startFingerPos = ch.position
                    if ((ch.position - down.position).getDistance() > touchSlopPx) {
                        cancelled = true
                        break
                    }
                }
            }
            if (cancelled || timedOut != null) return@awaitEachGesture
            hitId = bodyCandidateId
        }

        val grabbedId = hitId
        val itemRect = reorderState.resolveLogicalSlotRects()[grabbedId]
            ?: reorderState.itemRectsInContainer[grabbedId]
            ?: return@awaitEachGesture
        down.consume()
        reorderState.beginDrag(
            bookId = grabbedId,
            itemRect = itemRect,
            startFingerPos = startFingerPos,
        )

        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                    ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) {
                    change?.consume()
                    break
                }
                change.consume()
                reorderState.dragFingerPos = change.position
                reorderState.trySwapDraggedItemAt(reorderState.currentFloatingCardCenter())
            }
        } finally {
            reorderState.finishSeriesDrag(
                bookId = grabbedId,
                elevatedScale = if (useGrid) 1.05f else 1.02f,
            )
        }
    }
}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SeriesModalGridBranch(
    drawerBlockTitle: String,
    isSeriesOpen: Boolean,
    isReorderMode: Boolean,
    isManageMode: Boolean,
    selectedVolumeIds: Set<String>,
    morphState: SeriesMorphState,
    reorderState: SeriesDragReorderState,
    modalGridState: LazyGridState,
    floatingTopClearanceDp: Dp,
    dragContainerModifier: Modifier,
    topHeaderFadeModifier: Modifier,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    seriesLiveState: SeriesModalLiveHolder,
    palette: AppPalette,
    accentOnGlass: Color,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
) {
    val gridDensity = LocalDensity.current
    val minVisibleCoverPx = with(gridDensity) { 28.dp.toPx() }
    val latestOnLaunchBook by rememberUpdatedState(onLaunchBook)
    val workingBooks = reorderState.workingBooks
    val draggedBookId = reorderState.draggedBookId
    val settlingBookId = reorderState.settlingBookId
    val overlayBookId = draggedBookId ?: settlingBookId
    val overlayBook = overlayBookId?.let { activeId ->
        workingBooks.firstOrNull { it.id == activeId }
    }
    val useBentoHero = workingBooks.size >= 2
    val isCompactCaption = morphState.isCompactCaption
    val animatedBottomPadDp by animateDpAsState(
        targetValue = if (isManageMode) 82.dp else 16.dp,
        animationSpec = if (isManageMode) {
            spring(dampingRatio = 0.86f, stiffness = 420f)
        } else {
            spring(dampingRatio = 1.0f, stiffness = 460f)
        },
        label = "seriesGridManageBottomPad",
    )

    @Composable
    fun RenderVolumeSlot(
        volume: BookEntry,
        isBentoHero: Boolean,
        bentoCoverHeightDp: Dp,
        modifier: Modifier = Modifier,
    ) {
        val isHiddenInSlot = draggedBookId == volume.id || settlingBookId == volume.id
        val isSelected = volume.id in selectedVolumeIds
        val onCoverPlacedVolume = remember(volume.id, morphState) {
            { coords: LayoutCoordinates ->
                morphState.recordCoverTileCoords(volume.id, coords, activeSeriesBlockKeyState)
            }
        }
        val volumeCoverAlphaProvider = remember(volume.id, morphState) {
            { morphState.coverAlphaForBook(volume.id) }
        }
        val volumeChromeAlphaProvider = remember(volume.id, morphState) {
            { morphState.chromeAlphaForBook(volume.id) }
        }
        val onHandlePlacedVolume = remember(volume.id, reorderState) {
            { coords: LayoutCoordinates ->
                reorderState.recordHandleBounds(volume.id, coords)
            }
        }
        val onOpenVolume = remember(volume, isSeriesOpen, isReorderMode, isManageMode, minVisibleCoverPx) {
            { bounds: Rect? ->
                if (isSeriesOpen && !isReorderMode && !isManageMode) {
                    val vp = seriesModalViewportCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                    val visibleH = if (vp != null && bounds != null) {
                        min(bounds.bottom, vp.bottom) - maxOf(bounds.top, vp.top)
                    } else {
                        Float.MAX_VALUE
                    }
                    if (visibleH >= minVisibleCoverPx) {
                        latestOnLaunchBook(volume, bounds, HeroLandingSlotKind.SeriesGrid)
                    }
                }
            }
        }
        val onToggleSelectVolume = remember(volume.id, isSeriesOpen, isReorderMode, subModalUiState) {
            {
                if (isSeriesOpen && !isReorderMode) {
                    subModalUiState.toggleVolumeSelection(volume.id)
                }
            }
        }
        val onLongPressManageVolume = remember(volume.id, isSeriesOpen, isReorderMode, subModalUiState) {
            {
                if (isSeriesOpen && !isReorderMode) {
                    subModalUiState.enterManageMode(volume.id)
                }
            }
        }
        val onOpenMoreVolume = remember(volume, isSeriesOpen, isReorderMode, subModalUiState, seriesLiveState) {
            { anchor: Rect? ->
                if (isSeriesOpen && !isReorderMode) {
                    subModalUiState.openVolumeContextMenu(
                        book = volume,
                        anchorRect = anchor ?: seriesLiveState.openTileRects[volume.id],
                    )
                }
            }
        }
        val moreOrbAlphaProvider = remember(volume.id, subModalUiState) {
            { subModalUiState.volumeMoreOrbAlphaFor(volume.id) }
        }
        val swapScope = rememberCoroutineScope()
        val swapOffsetX = remember(volume.id) { mutableFloatStateOf(0f) }
        val swapOffsetY = remember(volume.id) { mutableFloatStateOf(0f) }
        val swapScaleX = remember(volume.id) { mutableFloatStateOf(1f) }
        val swapScaleY = remember(volume.id) { mutableFloatStateOf(1f) }
        val swapJobRef = remember(volume.id) { arrayOfNulls<Job>(1) }
        LaunchedEffect(isReorderMode) {
            if (!isReorderMode) {
                swapJobRef[0]?.cancel()
                swapJobRef[0] = null
                swapOffsetX.floatValue = 0f
                swapOffsetY.floatValue = 0f
                swapScaleX.floatValue = 1f
                swapScaleY.floatValue = 1f
            }
        }
        Box(
            modifier = modifier
                .onPlaced { coords ->
                    reorderState.recordItemBounds(volume.id, coords)
                    val prevRect = reorderState.pendingBentoSwapStartRects.remove(volume.id)
                    val newRect = reorderState.itemRectsInContainer[volume.id]
                    if (isReorderMode &&
                        !isHiddenInSlot &&
                        prevRect != null &&
                        newRect != null &&
                        newRect.width > 1f &&
                        newRect.height > 1f
                    ) {
                        val startDx = prevRect.center.x - newRect.center.x
                        val startDy = prevRect.center.y - newRect.center.y
                        val startSx = (prevRect.width / newRect.width).coerceIn(0.45f, 2.2f)
                        val startSy = (prevRect.height / newRect.height).coerceIn(0.45f, 2.2f)
                        if (abs(startDx) > 1f ||
                            abs(startDy) > 1f ||
                            abs(startSx - 1f) > 0.01f ||
                            abs(startSy - 1f) > 0.01f
                        ) {
                            // Synchronous Frame-0 seed so Bento slot swaps glide smoothly without a 1-frame snap.
                            swapOffsetX.floatValue = startDx
                            swapOffsetY.floatValue = startDy
                            swapScaleX.floatValue = startSx
                            swapScaleY.floatValue = startSy
                            swapJobRef[0]?.cancel()
                            swapJobRef[0] = swapScope.launch {
                                val spec = spring<Float>(
                                    dampingRatio = 0.86f,
                                    stiffness = 420f,
                                    visibilityThreshold = 0.002f,
                                )
                                animate(initialValue = 1f, targetValue = 0f, animationSpec = spec) { remain, _ ->
                                    swapOffsetX.floatValue = startDx * remain
                                    swapOffsetY.floatValue = startDy * remain
                                    swapScaleX.floatValue = 1f + (startSx - 1f) * remain
                                    swapScaleY.floatValue = 1f + (startSy - 1f) * remain
                                }
                                swapOffsetX.floatValue = 0f
                                swapOffsetY.floatValue = 0f
                                swapScaleX.floatValue = 1f
                                swapScaleY.floatValue = 1f
                            }
                        }
                    }
                }
                .graphicsLayer {
                    alpha = if (isHiddenInSlot) 0f else 1f
                    translationX = swapOffsetX.floatValue
                    translationY = swapOffsetY.floatValue
                    scaleX = swapScaleX.floatValue
                    scaleY = swapScaleY.floatValue
                },
        ) {
            SeriesVolumeGridTile(
                book = volume,
                palette = palette,
                accentOnGlass = accentOnGlass,
                coverAlpha = 1f,
                coverAlphaProvider = volumeCoverAlphaProvider,
                chromeAlphaProvider = volumeChromeAlphaProvider,
                isReorderMode = isReorderMode,
                isManageMode = isManageMode,
                isSelected = isSelected,
                isDragged = isHiddenInSlot,
                interactive = isSeriesOpen,
                dragHandleModifier = Modifier,
                onHandlePlaced = onHandlePlacedVolume,
                onCoverPlaced = onCoverPlacedVolume,
                onOpen = onOpenVolume,
                onToggleSelect = onToggleSelectVolume,
                onLongPressManage = onLongPressManageVolume,
                onOpenMoreMenu = onOpenMoreVolume,
                moreOrbAlphaProvider = moreOrbAlphaProvider,
                seriesTitle = drawerBlockTitle,
                isBentoHero = isBentoHero,
                bentoCoverHeightDp = bentoCoverHeightDp,
                useBentoCaption = true,
                isCompactCaption = isCompactCaption,
            )
        }
    }

    Box(modifier = dragContainerModifier) {
        val bentoGapDp = SERIES_BENTO_GAP_DP.dp
        LazyVerticalGrid(
            state = modalGridState,
            flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
            userScrollEnabled = isSeriesOpen && draggedBookId == null && settlingBookId == null,
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(bentoGapDp),
            horizontalArrangement = Arrangement.spacedBy(bentoGapDp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = floatingTopClearanceDp,
                bottom = animatedBottomPadDp.coerceAtLeast(0.dp),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(topHeaderFadeModifier),
        ) {
            if (useBentoHero) {
                item(
                    key = SERIES_BENTO_HERO_ITEM_KEY,
                    span = { GridItemSpan(3) },
                    contentType = "series_bento_hero",
                ) {
                    val hPadPx = with(gridDensity) { 32.dp.toPx() }
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val metrics = computeSeriesBentoMetrics(
                            bookCount = workingBooks.size,
                            panelWidthPx = constraints.maxWidth.toFloat() + hPadPx,
                            density = gridDensity,
                            isCompactCaption = isCompactCaption,
                        )
                        val heroWidthDp = with(gridDensity) { metrics.heroWidthPx.toDp() }
                        val heroCoverHDp = with(gridDensity) { metrics.heroCoverHeightPx.toDp() }
                        if (metrics.isTwoBookLayout && workingBooks.size >= 2) {
                            val rightWidthDp = with(gridDensity) { metrics.twoBookRightWidthPx.toDp() }
                            val rightCoverHDp = with(gridDensity) { metrics.twoBookRightCoverHeightPx.toDp() }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                RenderVolumeSlot(
                                    volume = workingBooks[0],
                                    isBentoHero = true,
                                    bentoCoverHeightDp = heroCoverHDp,
                                    modifier = Modifier.width(heroWidthDp),
                                )
                                RenderVolumeSlot(
                                    volume = workingBooks[1],
                                    isBentoHero = true,
                                    bentoCoverHeightDp = rightCoverHDp,
                                    modifier = Modifier.width(rightWidthDp),
                                )
                            }
                        } else if (workingBooks.size >= 3) {
                            val colWidthDp = with(gridDensity) { metrics.colWidthPx.toDp() }
                            val smallCoverHDp = with(gridDensity) { metrics.smallCoverHeightPx.toDp() }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(bentoGapDp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                RenderVolumeSlot(
                                    volume = workingBooks[0],
                                    isBentoHero = true,
                                    bentoCoverHeightDp = heroCoverHDp,
                                    modifier = Modifier.width(heroWidthDp),
                                )
                                Column(
                                    modifier = Modifier.width(colWidthDp),
                                    verticalArrangement = Arrangement.spacedBy(bentoGapDp),
                                ) {
                                    RenderVolumeSlot(
                                        volume = workingBooks[1],
                                        isBentoHero = false,
                                        bentoCoverHeightDp = smallCoverHDp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    RenderVolumeSlot(
                                        volume = workingBooks[2],
                                        isBentoHero = false,
                                        bentoCoverHeightDp = smallCoverHDp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
                if (workingBooks.size > 3) {
                    itemsIndexed(
                        items = workingBooks.drop(3),
                        key = { _, v -> v.id },
                        contentType = { _, _ -> "series_grid_vol" },
                    ) { _, volume ->
                        RenderVolumeSlot(
                            volume = volume,
                            isBentoHero = false,
                            bentoCoverHeightDp = Dp.Unspecified,
                            modifier = Modifier.animateItem(
                                fadeOutSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                            ),
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = workingBooks,
                    key = { _, v -> v.id },
                    contentType = { _, _ -> "series_grid_vol" },
                ) { _, volume ->
                    val isHiddenInSlot = draggedBookId == volume.id || settlingBookId == volume.id
                    RenderVolumeSlot(
                        volume = volume,
                        isBentoHero = false,
                        bentoCoverHeightDp = Dp.Unspecified,
                        modifier = if (isHiddenInSlot) {
                            Modifier
                        } else {
                            Modifier.animateItem(
                                fadeOutSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                            )
                        },
                    )
                }
            }
        }

        if (overlayBook != null && reorderState.draggedItemSize.width > 0 && reorderState.draggedItemSize.height > 0) {
            SeriesFloatingDraggedGridTile(
                drawerBlockTitle = drawerBlockTitle,
                overlayBook = overlayBook,
                reorderState = reorderState,
                palette = palette,
                accentOnGlass = accentOnGlass,
            )
        }
    }
}

@Composable
private fun BoxScope.SeriesFloatingDraggedGridTile(
    drawerBlockTitle: String,
    overlayBook: BookEntry,
    reorderState: SeriesDragReorderState,
    palette: AppPalette,
    accentOnGlass: Color,
) {
    val modalDensity = LocalDensity.current
    val draggedItemSize = reorderState.draggedItemSize
    val isActivelyDragging = reorderState.draggedBookId != null
    val curWPx = when {
        isActivelyDragging -> draggedItemSize.width.toFloat().coerceAtLeast(1f)
        reorderState.settleTracker.hasPending -> reorderState.settleTracker.pendingWidth.coerceAtLeast(1f)
        else -> reorderState.settleAnimWidth.value.coerceAtLeast(1f)
    }
    val curHPx = when {
        isActivelyDragging -> draggedItemSize.height.toFloat().coerceAtLeast(1f)
        reorderState.settleTracker.hasPending -> reorderState.settleTracker.pendingHeight.coerceAtLeast(1f)
        else -> reorderState.settleAnimHeight.value.coerceAtLeast(1f)
    }
    val floatW = with(modalDensity) { curWPx.toDp() }
    val floatH = with(modalDensity) { curHPx.toDp() }
    val captionTotalDp = if (reorderState.isCompactCaption) 24.dp else SERIES_BENTO_FULL_CAPTION_HEIGHT_DP.dp
    val floatCoverHDp = (floatH - captionTotalDp).coerceAtLeast(32.dp)
    val currentSlotIdx = reorderState.workingBooks.indexOfFirst { it.id == overlayBook.id }.coerceAtLeast(0)
    val isHeroSlotNow = reorderState.workingBooks.size >= 2 && currentSlotIdx == 0
    val overlayHighlight = if (isActivelyDragging || reorderState.settleTracker.hasPending) {
        1f
    } else {
        reorderState.settleAnimHighlight.value.coerceIn(0f, 1f)
    }
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(width = floatW, height = floatH)
            .zIndex(20f)
            .graphicsLayer {
                val animX = reorderState.settleAnimX.value
                val animY = reorderState.settleAnimY.value
                val animS = reorderState.settleAnimScale.value
                if (reorderState.draggedBookId != null) {
                    val topLeft = reorderState.computeFloatingCardTopLeft(reorderState.containerViewportHeightPx())
                    translationX = topLeft.x
                    translationY = topLeft.y
                    scaleX = 1.04f
                    scaleY = 1.04f
                } else {
                    val pending = reorderState.settleTracker.hasPending
                    translationX = if (pending) reorderState.settleTracker.pendingX else animX
                    translationY = if (pending) reorderState.settleTracker.pendingY else animY
                    val s = if (pending) reorderState.settleTracker.pendingScale else animS
                    scaleX = s
                    scaleY = s
                }
            },
    ) {
        SeriesVolumeGridTile(
            book = overlayBook,
            palette = palette,
            accentOnGlass = accentOnGlass,
            coverAlpha = 1f,
            isReorderMode = true,
            isDragged = true,
            interactive = false,
            dragHighlightProgress = overlayHighlight,
            dragHandleModifier = Modifier,
            onHandlePlaced = null,
            onCoverPlaced = null,
            onOpen = { _ -> },
            seriesTitle = drawerBlockTitle,
            isBentoHero = isHeroSlotNow,
            bentoCoverHeightDp = floatCoverHDp,
            useBentoCaption = true,
            isCompactCaption = reorderState.isCompactCaption,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SeriesModalListBranch(
    isSeriesOpen: Boolean,
    isReorderMode: Boolean,
    isManageMode: Boolean,
    selectedVolumeIds: Set<String>,
    morphState: SeriesMorphState,
    reorderState: SeriesDragReorderState,
    modalListState: LazyListState,
    dragContainerModifier: Modifier,
    topHeaderFadeModifier: Modifier,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    seriesLiveState: SeriesModalLiveHolder,
    palette: AppPalette,
    accentOnGlass: Color,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
) {
    val listDensity = LocalDensity.current
    val minVisibleRowPx = with(listDensity) { 24.dp.toPx() }
    val latestOnLaunchBook by rememberUpdatedState(onLaunchBook)
    val workingBooks = reorderState.workingBooks
    val draggedBookId = reorderState.draggedBookId
    val settlingBookId = reorderState.settlingBookId
    val overlayBookId = draggedBookId ?: settlingBookId
    val overlayBook = overlayBookId?.let { activeId ->
        workingBooks.firstOrNull { it.id == activeId }
    }

    val listRowMetrics = morphState.listRowMetrics
    val animatedListBottomPadDp by animateDpAsState(
        targetValue = if (isManageMode) 82.dp else 0.dp,
        animationSpec = if (isManageMode) {
            spring(dampingRatio = 0.86f, stiffness = 420f)
        } else {
            // Critically damped (1.0f) + non-negative clamp prevents spring undershoot below 0.dp
            // from crashing PaddingValues when exiting Series List multi-select mode.
            spring(dampingRatio = 1.0f, stiffness = 460f)
        },
        label = "seriesListManageBottomPad",
    )

    Box(modifier = dragContainerModifier) {
        LazyColumn(
            state = modalListState,
            flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
            userScrollEnabled = isSeriesOpen && draggedBookId == null && settlingBookId == null,
            verticalArrangement = Arrangement.Top,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 0.dp,
                bottom = animatedListBottomPadDp.coerceAtLeast(0.dp),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(topHeaderFadeModifier),
        ) {
            itemsIndexed(
                items = workingBooks,
                key = { _, volume -> volume.id },
                contentType = { _, _ -> "series_list_vol" },
            ) { index, volume ->
                val isHiddenInSlot = draggedBookId == volume.id || settlingBookId == volume.id
                val isSelected = volume.id in selectedVolumeIds
                val onCoverPlacedVolume = remember(volume.id, morphState) {
                    { coords: LayoutCoordinates ->
                        morphState.recordCoverTileCoords(volume.id, coords, activeSeriesBlockKeyState)
                    }
                }
                val volumeCoverAlphaProvider = remember(volume.id, morphState) {
                    { morphState.coverAlphaForBook(volume.id) }
                }
                val volumeChromeAlphaProvider = remember(volume.id, morphState) {
                    { morphState.chromeAlphaForBook(volume.id) }
                }
                val onHandlePlacedVolume = remember(volume.id, reorderState) {
                    { coords: LayoutCoordinates ->
                        reorderState.recordHandleBounds(volume.id, coords)
                    }
                }
                val onOpenVolume = remember(volume, isSeriesOpen, isReorderMode, isManageMode, minVisibleRowPx) {
                    { bounds: Rect? ->
                        if (isSeriesOpen && !isReorderMode && !isManageMode) {
                            val vp = seriesModalViewportCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                            val visibleH = if (vp != null && bounds != null) {
                                min(bounds.bottom, vp.bottom) - maxOf(bounds.top, vp.top)
                            } else {
                                Float.MAX_VALUE
                            }
                            if (visibleH >= minVisibleRowPx) {
                                // Keep series card open so closing volume zooms back accurately into this row
                                latestOnLaunchBook(volume, bounds, HeroLandingSlotKind.SeriesList)
                            }
                        }
                    }
                }
                val onToggleSelectVolume = remember(volume.id, isSeriesOpen, isReorderMode, subModalUiState) {
                    {
                        if (isSeriesOpen && !isReorderMode) {
                            subModalUiState.toggleVolumeSelection(volume.id)
                        }
                    }
                }
                val onLongPressManageVolume = remember(volume.id, isSeriesOpen, isReorderMode, subModalUiState) {
                    {
                        if (isSeriesOpen && !isReorderMode) {
                            subModalUiState.enterManageMode(volume.id)
                        }
                    }
                }
                val onOpenMoreVolume = remember(volume, isSeriesOpen, isReorderMode, subModalUiState, seriesLiveState) {
                    { anchor: Rect? ->
                        if (isSeriesOpen && !isReorderMode) {
                            subModalUiState.openVolumeContextMenu(
                                book = volume,
                                anchorRect = anchor ?: seriesLiveState.openTileRects[volume.id],
                            )
                        }
                    }
                }
                val moreOrbAlphaProvider = remember(volume.id, subModalUiState) {
                    { subModalUiState.volumeMoreOrbAlphaFor(volume.id) }
                }
                Box(
                    modifier = Modifier
                        .onPlaced { coords -> reorderState.recordItemBounds(volume.id, coords) }
                        .then(
                            if (isHiddenInSlot) {
                                Modifier.graphicsLayer { alpha = 0f }
                            } else {
                                Modifier.animateItem(
                                    fadeOutSpec = tween(
                                        durationMillis = 220,
                                        easing = FastOutSlowInEasing,
                                    ),
                                    placementSpec = spring(
                                        dampingRatio = 0.86f,
                                        stiffness = 420f,
                                    ),
                                )
                            },
                        ),
                ) {
                    SeriesVolumeRow(
                        book = volume,
                        listRowMetrics = listRowMetrics,
                        palette = palette,
                        accentOnGlass = accentOnGlass,
                        coverAlpha = 1f,
                        coverAlphaProvider = volumeCoverAlphaProvider,
                        chromeAlphaProvider = volumeChromeAlphaProvider,
                        isReorderMode = isReorderMode,
                        isManageMode = isManageMode,
                        isSelected = isSelected,
                        isDragged = isHiddenInSlot,
                        interactive = isSeriesOpen,
                        showDivider = index < workingBooks.lastIndex && !isHiddenInSlot,
                        dragHandleModifier = Modifier,
                        onHandlePlaced = onHandlePlacedVolume,
                        onCoverPlaced = onCoverPlacedVolume,
                        onOpen = onOpenVolume,
                        onToggleSelect = onToggleSelectVolume,
                        onLongPressManage = onLongPressManageVolume,
                        onOpenMoreMenu = onOpenMoreVolume,
                        moreOrbAlphaProvider = moreOrbAlphaProvider,
                    )
                }
            }
        }

        if (overlayBook != null && reorderState.draggedItemSize.width > 0 && reorderState.draggedItemSize.height > 0) {
            SeriesFloatingDraggedListRow(
                overlayBook = overlayBook,
                listRowMetrics = listRowMetrics,
                reorderState = reorderState,
                palette = palette,
                accentOnGlass = accentOnGlass,
            )
        }
    }
}

@Composable
private fun BoxScope.SeriesFloatingDraggedListRow(
    overlayBook: BookEntry,
    listRowMetrics: ShelfListRowMetrics,
    reorderState: SeriesDragReorderState,
    palette: AppPalette,
    accentOnGlass: Color,
) {
    val modalDensity = LocalDensity.current
    val draggedItemSize = reorderState.draggedItemSize
    val cardInsetPadDp = 10.dp
    val coverHeightDp = listRowMetrics.coverHeightDp
    val rowVerticalPadDp = listRowMetrics.rowVerticalPadDp
    val floatW = with(modalDensity) { draggedItemSize.width.toDp() } + cardInsetPadDp * 2
    val floatH = coverHeightDp + cardInsetPadDp * 2
    val padXPx = with(modalDensity) { cardInsetPadDp.toPx() }
    val padYDeltaPx = with(modalDensity) { (rowVerticalPadDp - cardInsetPadDp).toPx() }
    val overlayHighlight = if (reorderState.draggedBookId != null || reorderState.settleTracker.hasPending) {
        1f
    } else {
        reorderState.settleAnimHighlight.value.coerceIn(0f, 1f)
    }
    val listFloatCornerPx = with(modalDensity) { 18.dp.toPx() }
    val listFloatBlurPx = with(modalDensity) { 12.dp.toPx() }
    val listFloatShadowDyPx = with(modalDensity) { 3.dp.toPx() }
    val isModalLight = palette.isLight
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(width = floatW, height = floatH)
            .zIndex(20f)
            .graphicsLayer {
                val animX = reorderState.settleAnimX.value
                val animY = reorderState.settleAnimY.value
                val animS = reorderState.settleAnimScale.value
                if (reorderState.draggedBookId != null) {
                    val topLeft = reorderState.computeFloatingCardTopLeft(reorderState.containerViewportHeightPx())
                    translationX = topLeft.x - padXPx
                    translationY = topLeft.y + padYDeltaPx
                    scaleX = 1.025f
                    scaleY = 1.025f
                } else {
                    val pending = reorderState.settleTracker.hasPending
                    translationX = (if (pending) reorderState.settleTracker.pendingX else animX) - padXPx
                    translationY = (if (pending) reorderState.settleTracker.pendingY else animY) + padYDeltaPx
                    val s = if (pending) reorderState.settleTracker.pendingScale else animS
                    scaleX = s
                    scaleY = s
                }
                clip = false
            }
            .drawBehind {
                val sAlpha = (overlayHighlight * overlayHighlight) *
                    (if (isModalLight) 0.14f else 0.36f)
                if (sAlpha <= 0.004f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    return@drawBehind
                }
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = 0f,
                    top = listFloatShadowDyPx,
                    width = size.width,
                    height = size.height,
                    spreadPx = listFloatBlurPx,
                    tint = Color(0xFF060810),
                    alpha = sAlpha,
                    cornerRadiusPx = listFloatCornerPx,
                )
            },
    ) {
        SeriesVolumeRow(
            book = overlayBook,
            listRowMetrics = listRowMetrics,
            palette = palette,
            accentOnGlass = accentOnGlass,
            coverAlpha = 1f,
            isReorderMode = true,
            isDragged = true,
            interactive = false,
            dragHighlightProgress = overlayHighlight,
            showDivider = false,
            rowVerticalPadOverride = cardInsetPadDp,
            horizontalContentPad = cardInsetPadDp,
            dragHandleModifier = Modifier,
            onHandlePlaced = null,
            onCoverPlaced = null,
            onOpen = { _ -> },
        )
    }
}
