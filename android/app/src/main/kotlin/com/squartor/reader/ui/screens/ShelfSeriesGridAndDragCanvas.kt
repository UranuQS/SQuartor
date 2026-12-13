package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.scrollEdgeVeil
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Single-Canvas Analytic Specular Rim + Shelf Chromatic Ambient Glow + Resting Pastel Back-Cards +
 * Per-Book Spring Pop-Out ("跳出来") Flying Covers (zero extra RenderNodes, zero per-frame allocations).
 *
 * Isolated into its own Composable so [CoverAssetCache.versionTick] updates only invalidate this canvas
 * layer without recomposing the outer Vitro glass shell, book grid, header, or sub-modals.
 */
@Composable
internal fun SeriesHullRimAndFlyingCoversLayer(
    drawerBlock: ShelfBookBlock,
    morphState: SeriesMorphState,
    palette: AppPalette,
    resolvedIsFromCompactList: Boolean,
    isSeriesOpen: Boolean,
    powerSave: Boolean,
    dismissedDuringReaderCloseState: State<Boolean>,
    resolvedIsReaderOverlayActiveState: State<Boolean>,
) {
    val density = LocalDensity.current
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val isLightTheme = palette.isLight

    val stackClipReliefPx = with(density) { 18.dp.toPx() }
    val rimStrokePx = with(density) { 1.dp.toPx() }
    val spineCreaseMaxWPx = with(density) { 6.dp.toPx() }
    val shelfLeadRimWidthPx = with(density) { 0.7.dp.toPx() }
    val flyingCoverHairlinePx = with(density) { 0.5.dp.toPx() }

    // Pre-cached shelf stack ambient glow for smooth Frame-0 lift-off & landing handoff
    val leadBookForGlow = drawerBlock.books.firstOrNull()
    val coverColorBook = remember(drawerBlock.books) {
        drawerBlock.books.firstOrNull { !it.coverPath.isNullOrBlank() } ?: leadBookForGlow
    }
    val coverBookVersion = coverColorBook?.id?.let { CoverAssetCache.observeBookVersion(it) } ?: 0
    val rawCoverColor = remember(coverColorBook?.id, coverColorBook?.coverPath, coverBookVersion) {
        CoverAssetCache.getExtractedCoverColor(coverColorBook)
    }
    val chromaticCoverAccent = remember(rawCoverColor, isLightTheme) {
        resolveCoverShelfAccent(rawCoverColor = rawCoverColor, isLight = isLightTheme)
    }
    val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
    val glowCenterColor = chromaticCoverAccent ?: (if (isLightTheme) Color(0xFF64748B) else Color(0xFF94A3B8))
    val glowColorFilter = remember(glowCenterColor) { ColorFilter.tint(glowCenterColor) }
    val glowPeakAlpha = when {
        chromaticCoverAccent != null && isLightTheme -> if (resolvedIsFromCompactList) 0.19f else 0.15f
        chromaticCoverAccent != null -> if (resolvedIsFromCompactList) 0.27f else 0.21f
        isLightTheme -> if (resolvedIsFromCompactList) 0.11f else 0.08f
        else -> if (resolvedIsFromCompactList) 0.14f else 0.10f
    }

    val stackPalette = remember(chromaticCoverAccent, isLightTheme, resolvedIsFromCompactList) {
        resolveShelfSeriesStackPalette(
            chromaticCoverAccent = chromaticCoverAccent,
            isLight = isLightTheme,
            isCompactList = resolvedIsFromCompactList,
        )
    }
    val spineCreaseBitmap = remember(isLightTheme) { SpineCreaseBitmapCache.get(isLightTheme) }
    val shelfLeadRimColor = if (isLightTheme) {
        Color.Black.copy(alpha = 0.09f)
    } else {
        Color.White.copy(alpha = if (resolvedIsFromCompactList) 0.18f else 0.17f)
    }
    val flyingCoverHairline = if (isLightTheme) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val flyingCoverFallbackBg = if (isLightTheme) Color(0xFFE7ECF4) else Color(0xFF232836)
    val coverClipPath = remember(drawerBlock.key) { Path() }
    val hullEdgeClipPath = remember(drawerBlock.key) { Path() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val hullState = morphState.hullState
                val boundsT = morphState.ensureHullUpdatedForCurrentFrame()

                // 1. Analytic specular rim crossfading seamlessly into real Vitro lens rim at boundsT >= 0.85
                val glassAlpha = smoothstepSeries((boundsT / 0.14f).coerceIn(0f, 1f))
                val rimFadeOut = 1f - smoothstepSeries(((boundsT - 0.85f) / 0.15f).coerceIn(0f, 1f))
                val rimIntensity = glassAlpha * rimFadeOut
                if (rimIntensity > 0.003f && hullState.width > 4f && hullState.height > 4f) {
                    val inset = rimStrokePx * 0.5f
                    val rw = (hullState.width - rimStrokePx).coerceAtLeast(1f)
                    val rh = (hullState.height - rimStrokePx).coerceAtLeast(1f)
                    val r = hullState.cornerPx.coerceIn(0f, minOf(rw, rh) * 0.5f)
                    val cr = CornerRadius(r, r)
                    val topLeft = Offset(hullState.left + inset, hullState.top + inset)
                    val rectSize = Size(rw, rh)
                    val baseRimColor = if (isLightTheme) {
                        Color.White.copy(alpha = 0.52f * rimIntensity)
                    } else {
                        Color.White.copy(alpha = 0.20f * rimIntensity)
                    }
                    drawRoundRect(
                        color = baseRimColor,
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = cr,
                        style = Stroke(width = rimStrokePx),
                    )
                    // Top-left specular highlight catchlight along the upper glass lip
                    val topGlintColor = if (isLightTheme) {
                        Color.White.copy(alpha = 0.42f * rimIntensity)
                    } else {
                        Color.White.copy(alpha = 0.24f * rimIntensity)
                    }
                    clipRect(
                        left = hullState.left,
                        top = hullState.top,
                        right = hullState.left + hullState.width * 0.72f,
                        bottom = hullState.top + hullState.height * 0.38f,
                    ) {
                        drawRoundRect(
                            color = topGlintColor,
                            topLeft = topLeft,
                            size = rectSize,
                            cornerRadius = cr,
                            style = Stroke(width = rimStrokePx * 1.25f),
                        )
                    }
                }

                // 2. Shelf chromatic ambient glow + exact 2 resting pastel stack back-cards
                //    Matching ShelfListRowItem / ShelfUnifiedTrayBookCell 1:1 at T=0 so open Frame 0
                //    and close landing handoff have ZERO stack mutation (fixes Fig 7 -> Fig 8).
                val hideGlowForDoubleBack = dismissedDuringReaderCloseState.value &&
                    resolvedIsReaderOverlayActiveState.value
                if (!hideGlowForDoubleBack && !morphState.settledOpenState.value) {
                    val glowReveal = 1f - smoothstepSeries((boundsT / 0.22f).coerceIn(0f, 1f))
                    if (!powerSave) {
                        val peak = (glowPeakAlpha * glowReveal).coerceIn(0f, 1f)
                        if (peak > 0.004f) {
                            val glowRadius = hullState.originH * if (resolvedIsFromCompactList) 0.72f else 0.64f
                            val cx = hullState.originLeft + hullState.originW * 0.50f
                            val cy = hullState.originTop + hullState.originH * if (resolvedIsFromCompactList) 0.52f else 0.54f
                            val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                            drawImage(
                                image = glowBitmap,
                                dstOffset = IntOffset(
                                    (cx - glowRadius).roundToInt(),
                                    (cy - glowRadius).roundToInt(),
                                ),
                                dstSize = IntSize(diameterPx, diameterPx),
                                alpha = peak,
                                colorFilter = glowColorFilter,
                            )
                        }
                    }
                    if (drawerBlock.books.size > 1) {
                        val backCardSpan = if (isSeriesOpen) 0.22f else 0.28f
                        val backCardsAlpha = 1f - smoothstepSeries((boundsT / backCardSpan).coerceIn(0f, 1f))
                        if (backCardsAlpha > 0.003f) {
                            drawShelfSeriesRestingBackCards(
                                leadLeft = hullState.originLeft,
                                leadTop = hullState.originTop,
                                leadWidth = hullState.originW,
                                leadHeight = hullState.originH,
                                isCompactList = resolvedIsFromCompactList,
                                stackPalette = stackPalette,
                                alpha = backCardsAlpha,
                                retractFraction = 1f - backCardsAlpha,
                            )
                        }
                    }
                }

                // 3. Single-Canvas Per-Book Spring Pop-Out Covers
                // (zero cost once settledOpenState flips true atomically after elastic bounce settles).
                if (!morphState.settledOpenState.value && hullState.computedCount > 0) {
                    val entries = morphState.flyingEntries
                    val entryCount = min(entries.size, hullState.computedCount)
                    val checkHeroOwned = dismissedDuringReaderCloseState.value ||
                        resolvedIsReaderOverlayActiveState.value
                    val leadShadowSpan = if (isSeriesOpen) 0.26f else 0.28f
                    val leadShadowReveal = if (!powerSave && !hideGlowForDoubleBack) {
                        1f - smoothstepSeries((boundsT / leadShadowSpan).coerceIn(0f, 1f))
                    } else {
                        0f
                    }

                    // Prepare hull clip path ONLY for partially-scrolled edge-crossing entries so
                    // popping books inside the modal grid are never chopped during their jump arc.
                    val clipEngageT = smoothstepSeries((boundsT / 0.30f).coerceIn(0f, 1f))
                    val reliefPx = (1f - clipEngageT) * stackClipReliefPx
                    hullEdgeClipPath.rewind()
                    hullEdgeClipPath.addRoundRect(
                        RoundRect(
                            left = hullState.left - reliefPx,
                            top = hullState.top - reliefPx,
                            right = hullState.right + reliefPx,
                            bottom = hullState.bottom + reliefPx,
                            cornerRadius = CornerRadius(hullState.cornerPx, hullState.cornerPx),
                        ),
                    )

                    for (i in (entryCount - 1) downTo 0) {
                        if (!hullState.itemActive[i]) continue
                        val entry = entries[i]
                        // Double-back anti-ghosting: skip the book currently owned by Hero flight
                        if (checkHeroOwned && heroSlotAlpha(entry.book.id) <= 0.01f) {
                            continue
                        }
                        val itemAlpha = hullState.itemAlphas[i]
                        if (itemAlpha <= 0.003f) continue

                        val stackRank = hullState.itemStackRanks[i]
                        val pi = hullState.itemPis[i]
                        val l = hullState.itemLefts[i]
                        val topPx = hullState.itemTops[i]
                        val r = hullState.itemRights[i]
                        val bottomPx = hullState.itemBottoms[i]
                        val dstW = (r - l).coerceAtLeast(1f)
                        val dstH = (bottomPx - topPx).coerceAtLeast(1f)
                        val cr = hullState.itemCorners[i].coerceIn(0f, minOf(dstW, dstH) * 0.5f)
                        val rotDeg = hullState.itemRotations[i]
                        val pivot = Offset(l + dstW * 0.5f, topPx + dstH * 0.5f)
                        val thumb = CoverAssetCache.getThumb(entry.book.id)
                            ?: entry.book.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }

                        val strokeW = if (stackRank == 0) {
                            lerpSeriesFloat(shelfLeadRimWidthPx, flyingCoverHairlinePx, pi)
                        } else {
                            flyingCoverHairlinePx
                        }
                        val strokeInset = strokeW * 0.5f
                        val rimBaseColor = if (stackRank == 0) {
                            lerpColor(shelfLeadRimColor, flyingCoverHairline, pi)
                        } else {
                            flyingCoverHairline
                        }

                        fun drawBookCoverBody() {
                            // Resting lead cover hollow outer shadow right underneath Book 0
                            // (1:1 identical to ShelfListRowItem so T=0.001 and T=0.000 match pixel-for-pixel).
                            if (stackRank == 0 && leadShadowReveal > 0.003f) {
                                drawShelfLeadCoverRestingShadow(
                                    left = l,
                                    top = topPx,
                                    width = dstW,
                                    height = dstH,
                                    cornerRadiusPx = cr,
                                    isCompactList = resolvedIsFromCompactList,
                                    isLight = isLightTheme,
                                    alpha = leadShadowReveal * itemAlpha,
                                )
                            }
                            coverClipPath.rewind()
                            coverClipPath.addRoundRect(
                                RoundRect(
                                    left = l,
                                    top = topPx,
                                    right = r,
                                    bottom = bottomPx,
                                    cornerRadius = CornerRadius(cr, cr),
                                ),
                            )
                            clipPath(coverClipPath) {
                                if (thumb != null && thumb.width > 0 && thumb.height > 0) {
                                    val imgW = thumb.width.toFloat()
                                    val imgH = thumb.height.toFloat()
                                    val imgAspect = imgW / imgH
                                    val dstAspect = dstW / dstH
                                    val srcW: Int
                                    val srcH: Int
                                    val srcX: Int
                                    val srcY: Int
                                    if (imgAspect > dstAspect) {
                                        srcH = thumb.height
                                        srcW = (imgH * dstAspect).roundToInt().coerceIn(1, thumb.width)
                                        srcX = ((thumb.width - srcW) / 2).coerceAtLeast(0)
                                        srcY = 0
                                    } else {
                                        srcW = thumb.width
                                        srcH = (imgW / dstAspect).roundToInt().coerceIn(1, thumb.height)
                                        srcX = 0
                                        srcY = ((thumb.height - srcH) / 2).coerceAtLeast(0)
                                    }
                                    drawImage(
                                        image = thumb,
                                        srcOffset = IntOffset(srcX, srcY),
                                        srcSize = IntSize(srcW, srcH),
                                        dstOffset = IntOffset(l.roundToInt(), topPx.roundToInt()),
                                        dstSize = IntSize(
                                            dstW.roundToInt().coerceAtLeast(1),
                                            dstH.roundToInt().coerceAtLeast(1),
                                        ),
                                        alpha = itemAlpha,
                                        filterQuality = FilterQuality.Medium,
                                    )
                                    val creaseW = spineCreaseMaxWPx.coerceAtMost(dstW)
                                    if (creaseW > 0.5f) {
                                        drawImage(
                                            image = spineCreaseBitmap,
                                            dstOffset = IntOffset(l.roundToInt(), topPx.roundToInt()),
                                            dstSize = IntSize(
                                                creaseW.roundToInt().coerceAtLeast(1),
                                                dstH.roundToInt().coerceAtLeast(1),
                                            ),
                                            alpha = itemAlpha,
                                        )
                                    }
                                } else {
                                    drawRect(
                                        color = flyingCoverFallbackBg.copy(alpha = itemAlpha),
                                        topLeft = Offset(l, topPx),
                                        size = Size(dstW, dstH),
                                    )
                                }
                            }
                            drawRoundRect(
                                color = rimBaseColor.copy(alpha = rimBaseColor.alpha * itemAlpha),
                                topLeft = Offset(l + strokeInset, topPx + strokeInset),
                                size = Size(
                                    (dstW - strokeW).coerceAtLeast(1f),
                                    (dstH - strokeW).coerceAtLeast(1f),
                                ),
                                cornerRadius = CornerRadius(cr, cr),
                                style = Stroke(width = strokeW),
                            )
                        }

                        if (hullState.itemCrossesEdge[i]) {
                            clipPath(hullEdgeClipPath) {
                                if (abs(rotDeg) > 0.05f) {
                                    rotate(degrees = rotDeg, pivot = pivot) {
                                        drawBookCoverBody()
                                    }
                                } else {
                                    drawBookCoverBody()
                                }
                            }
                        } else if (abs(rotDeg) > 0.05f) {
                            rotate(degrees = rotDeg, pivot = pivot) {
                                drawBookCoverBody()
                            }
                        } else {
                            drawBookCoverBody()
                        }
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
    onRemoveFromSeries: (String) -> Unit,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    onEditBook: (BookEntry) -> Unit,
) {
    val modalDensity = LocalDensity.current
    val isReorderMode = subModalUiState.seriesReorderModeState.value
    val isManageMode = subModalUiState.seriesManageModeState.value
    val selectedVolumeIds = subModalUiState.selectedVolumeIdsState.value

    val isModalContentScrolled by remember(drawerBlockKey, seriesDrawerGridMode) {
        derivedStateOf {
            if (seriesDrawerGridMode) {
                modalGridState.firstVisibleItemIndex > 0 ||
                    modalGridState.firstVisibleItemScrollOffset > 4
            } else {
                modalListState.firstVisibleItemIndex > 0 ||
                    modalListState.firstVisibleItemScrollOffset > 4
            }
        }
    }

    AnimatedContent(
        targetState = seriesDrawerGridMode,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(initialScale = 0.98f, animationSpec = tween(180))) togetherWith
                fadeOut(tween(120))
        },
        label = "seriesDrawerViewSwitch",
        modifier = Modifier.fillMaxWidth(),
    ) { useGrid ->
        val canModalScrollForward by remember(drawerBlockKey, seriesDrawerGridMode) {
            derivedStateOf {
                if (seriesDrawerGridMode) {
                    modalGridState.canScrollForward
                } else {
                    modalListState.canScrollForward
                }
            }
        }
        val topHeaderFadeModifier = Modifier.scrollEdgeVeil(
            spec = ScrollEdgeTokens.SheetTop,
            enableTop = isModalContentScrolled,
            enableBottom = canModalScrollForward,
            topFadeEndOverride = floatingTopClearanceDp,
            bottomFadeSpanOverride = 16.dp,
            enabled = isModalContentScrolled || canModalScrollForward,
        )
        seriesLiveState.topEdgeBlurEnabled = isModalContentScrolled
        seriesLiveState.topEdgeFadeStartPx = with(modalDensity) { ScrollEdgeTokens.SheetTop.topFadeStart.toPx() }
        seriesLiveState.topEdgeFadeEndPx = with(modalDensity) { floatingTopClearanceDp.toPx() }
        seriesLiveState.bottomEdgeBlurEnabled = canModalScrollForward
        seriesLiveState.bottomEdgeFadeSpanPx = with(modalDensity) { 16.dp.toPx() }
        seriesLiveState.bottomEdgeFadeInsetPx = with(modalDensity) { ScrollEdgeTokens.SheetTop.bottomFadeInset.toPx() }
        seriesLiveState.edgeMaxBlurPx = with(modalDensity) { ScrollEdgeTokens.SheetTop.maxBlur.toPx() }

        val dragContainerModifier = Modifier
            .fillMaxWidth()
            .onPlaced { reorderState.dragContainerCoordsHolder[0] = it }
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
                useGrid = useGrid,
                morphState = morphState,
                topHeaderFadeModifier = topHeaderFadeModifier,
                palette = palette,
                accentOnGlass = accentOnGlass,
            )
        } else if (useGrid) {
            SeriesModalGridBranch(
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
                floatingTopClearanceDp = floatingTopClearanceDp,
                dragContainerModifier = dragContainerModifier,
                topHeaderFadeModifier = topHeaderFadeModifier,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesModalViewportCoords = seriesModalViewportCoords,
                palette = palette,
                accentOnGlass = accentOnGlass,
                onRemoveFromSeries = onRemoveFromSeries,
                onLaunchBook = onLaunchBook,
                onEditBook = onEditBook,
            )
        }
    }
}

@Composable
private fun SeriesModalClosingChromeBranch(
    useGrid: Boolean,
    morphState: SeriesMorphState,
    topHeaderFadeModifier: Modifier,
    palette: AppPalette,
    accentOnGlass: Color,
) {
    val density = LocalDensity.current
    val listHorizPadPx = with(density) { 16.dp.roundToPx() }
    val listCoverTopInsetPx = with(density) { 9.dp.roundToPx() }
    val closingEntries = morphState.flyingEntries.filter { !it.isOffscreenLead }
    if (closingEntries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize())
        return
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
                        skipCoverAndAnimationsForClosing = true,
                    )
                } else {
                    SeriesVolumeRow(
                        book = volume,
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
                        onEditMeta = {},
                        onRemoveFromSeries = {},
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

    Box(modifier = dragContainerModifier) {
        LazyVerticalGrid(
            state = modalGridState,
            userScrollEnabled = isSeriesOpen && draggedBookId == null && settlingBookId == null,
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = floatingTopClearanceDp,
                bottom = if (isManageMode) 84.dp else 16.dp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(topHeaderFadeModifier),
        ) {
            items(workingBooks, key = { it.id }) { volume ->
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
                            // Ignore accidental taps on barely-peeking clipped bottom/top rows faded out by scrollEdgeVeil
                            val vp = seriesModalViewportCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                            val visibleH = if (vp != null && bounds != null) {
                                min(bounds.bottom, vp.bottom) - maxOf(bounds.top, vp.top)
                            } else {
                                Float.MAX_VALUE
                            }
                            if (visibleH >= minVisibleCoverPx) {
                                // Keep series card open so closing volume zooms back accurately into this slot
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
                                        dampingRatio = 0.84f,
                                        stiffness = 460f,
                                    ),
                                )
                            },
                        ),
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
                    )
                }
            }
        }

        if (overlayBook != null && reorderState.draggedItemSize.width > 0 && reorderState.draggedItemSize.height > 0) {
            SeriesFloatingDraggedGridTile(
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
    overlayBook: BookEntry,
    reorderState: SeriesDragReorderState,
    palette: AppPalette,
    accentOnGlass: Color,
) {
    val modalDensity = LocalDensity.current
    val draggedItemSize = reorderState.draggedItemSize
    val floatW = with(modalDensity) { draggedItemSize.width.toDp() }
    val floatH = with(modalDensity) { draggedItemSize.height.toDp() }
    val overlayHighlight = if (reorderState.draggedBookId != null || reorderState.settleTracker.hasPending) {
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
                    scaleX = 1.05f
                    scaleY = 1.05f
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
    floatingTopClearanceDp: Dp,
    dragContainerModifier: Modifier,
    topHeaderFadeModifier: Modifier,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    palette: AppPalette,
    accentOnGlass: Color,
    onRemoveFromSeries: (String) -> Unit,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    onEditBook: (BookEntry) -> Unit,
) {
    val listDensity = LocalDensity.current
    val minVisibleRowPx = with(listDensity) { 24.dp.toPx() }
    val latestOnLaunchBook by rememberUpdatedState(onLaunchBook)
    val latestOnEditBook by rememberUpdatedState(onEditBook)
    val latestOnRemoveFromSeries by rememberUpdatedState(onRemoveFromSeries)
    val workingBooks = reorderState.workingBooks
    val draggedBookId = reorderState.draggedBookId
    val settlingBookId = reorderState.settlingBookId
    val overlayBookId = draggedBookId ?: settlingBookId
    val overlayBook = overlayBookId?.let { activeId ->
        workingBooks.firstOrNull { it.id == activeId }
    }

    Box(modifier = dragContainerModifier) {
        LazyColumn(
            state = modalListState,
            userScrollEnabled = isSeriesOpen && draggedBookId == null && settlingBookId == null,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = floatingTopClearanceDp,
                bottom = if (isManageMode) 84.dp else 16.dp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(topHeaderFadeModifier),
        ) {
            itemsIndexed(workingBooks, key = { _, volume -> volume.id }) { index, volume ->
                val isHiddenInSlot = draggedBookId == volume.id || settlingBookId == volume.id
                val isSelected = volume.id in selectedVolumeIds
                val dismissIfSmall = workingBooks.size <= 2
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
                val onEditMetaVolume = remember(volume, isSeriesOpen) {
                    {
                        if (isSeriesOpen) {
                            latestOnEditBook(volume)
                        }
                    }
                }
                val onRemoveVolume = remember(volume.id, isSeriesOpen, dismissIfSmall) {
                    {
                        if (isSeriesOpen) {
                            latestOnRemoveFromSeries(volume.id)
                            if (dismissIfSmall) {
                                activeSeriesBlockKeyState.value = null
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
                                        dampingRatio = 0.84f,
                                        stiffness = 460f,
                                    ),
                                )
                            },
                        ),
                ) {
                    SeriesVolumeRow(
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
                        showDivider = index < workingBooks.lastIndex && !isHiddenInSlot,
                        dragHandleModifier = Modifier,
                        onHandlePlaced = onHandlePlacedVolume,
                        onCoverPlaced = onCoverPlacedVolume,
                        onOpen = onOpenVolume,
                        onEditMeta = onEditMetaVolume,
                        onRemoveFromSeries = onRemoveVolume,
                        onToggleSelect = onToggleSelectVolume,
                        onLongPressManage = onLongPressManageVolume,
                    )
                }
            }
        }

        if (overlayBook != null && reorderState.draggedItemSize.width > 0 && reorderState.draggedItemSize.height > 0) {
            SeriesFloatingDraggedListRow(
                overlayBook = overlayBook,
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
    reorderState: SeriesDragReorderState,
    palette: AppPalette,
    accentOnGlass: Color,
) {
    val modalDensity = LocalDensity.current
    val draggedItemSize = reorderState.draggedItemSize
    val floatW = with(modalDensity) { draggedItemSize.width.toDp() }
    val floatH = with(modalDensity) { draggedItemSize.height.toDp() }
    val overlayHighlight = if (reorderState.draggedBookId != null || reorderState.settleTracker.hasPending) {
        1f
    } else {
        reorderState.settleAnimHighlight.value.coerceIn(0f, 1f)
    }
    val listFloatCornerPx = with(modalDensity) { 14.dp.toPx() }
    val listFloatBlurPx = with(modalDensity) { 10.dp.toPx() }
    val listFloatShadowDyPx = with(modalDensity) { 3.5.dp.toPx() }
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
                    translationX = topLeft.x
                    translationY = topLeft.y
                    scaleX = 1.02f
                    scaleY = 1.02f
                } else {
                    val pending = reorderState.settleTracker.hasPending
                    translationX = if (pending) reorderState.settleTracker.pendingX else animX
                    translationY = if (pending) reorderState.settleTracker.pendingY else animY
                    val s = if (pending) reorderState.settleTracker.pendingScale else animS
                    scaleX = s
                    scaleY = s
                }
                clip = false
            }
            .drawBehind {
                val sAlpha = (overlayHighlight * overlayHighlight) *
                    (if (isModalLight) 0.14f else 0.30f)
                if (sAlpha <= 0.004f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    return@drawBehind
                }
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = 0f,
                    top = listFloatShadowDyPx,
                    width = size.width,
                    height = size.height,
                    spreadPx = listFloatBlurPx * 1.15f,
                    tint = Color.Black,
                    alpha = sAlpha,
                    cornerRadiusPx = listFloatCornerPx,
                )
            },
    ) {
        SeriesVolumeRow(
            book = overlayBook,
            palette = palette,
            accentOnGlass = accentOnGlass,
            coverAlpha = 1f,
            isReorderMode = true,
            isDragged = true,
            interactive = false,
            dragHighlightProgress = overlayHighlight,
            showDivider = false,
            dragHandleModifier = Modifier,
            onHandlePlaced = null,
            onCoverPlaced = null,
            onOpen = { _ -> },
            onEditMeta = {},
            onRemoveFromSeries = {},
        )
    }
}
