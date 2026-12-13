package com.squartor.reader.ui.screens

import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.extractVitroBackdropLayer
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberCompositeVitroBackdrop
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Top-level orchestrator for the Series modal overlay:
 * - Batch 40 composite refraction backdrop container (capturing outer Shelf + Series covers for child modals)
 * - Measure-once 4-layer reversible Q-bounce hull shell (Drop Shadow, Live Vitro Glass, Single-Canvas Rim & Flying Covers, Panel Content)
 * - Assembly of the three submodules: [SeriesMorphState]/[SeriesDragReorderState] (`ShelfSeriesPhysicsAndHull.kt`),
 *   [SeriesHullRimAndFlyingCoversLayer]/[ShelfSeriesGridAndDragCanvas] (`ShelfSeriesGridAndDragCanvas.kt`), and
 *   [ShelfSeriesModalHeader]/[ShelfSeriesSubModalsHost] (`ShelfSeriesSubModals.kt`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfSeriesModalOverlay(
    activeSeriesBlockState: State<ShelfBookBlock?>,
    retainedSeriesBlockState: MutableState<ShelfBookBlock?>,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesOriginRect: Rect?,
    seriesOriginRectState: State<Rect?>? = null,
    isFromCompactList: Boolean? = null,
    onClearSeriesOriginRect: () -> Unit,
    activeSeriesBoundsT: MutableFloatState,
    activeSeriesSlotAlpha: MutableFloatState,
    seriesLiveState: SeriesModalLiveHolder,
    seriesActionTargetBookState: MutableState<BookEntry?>,
    shelfBlockOriginCoords: Map<String, LayoutCoordinates>,
    seriesTileCoverCoords: MutableMap<String, LayoutCoordinates>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    preparedThumbCache: LruCache<String, ImageBitmap>,
    sortedBlocks: List<ShelfBookBlock>,
    resolvedAccelerateSeriesCloseState: State<Boolean>,
    resolvedIsReaderOverlayActiveState: State<Boolean>,
    activeScreenBackdrop: GlassBackdrop?,
    palette: AppPalette,
    accentOnGlass: Color,
    topInset: Dp,
    bottomInset: Dp,
    powerSave: Boolean,
    onReorderSeriesBooks: (List<String>) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit = {},
    onGroupSeries: (Set<String>, String) -> Unit,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    onEditBook: (BookEntry) -> Unit,
    seriesDrawerGridModeState: State<Boolean>? = null,
    onPersistSeriesDrawerGridMode: (Boolean) -> Unit = {},
) {
    val subModalUiState = rememberSeriesSubModalUiState()
    IsolatedRecomposeScope {
        val activeSeriesBlock = activeSeriesBlockState.value
        val lastSeriesKeyRef = remember { arrayOf<String?>(null) }
        val currentRetained = retainedSeriesBlockState.value
        // Decouple retiring Series A from newly opening Series B:
        // if Series B is tapped while Series A is still closing, immediately evict Series A's
        // close snapshot/tile coords/sub-modal state and snap retainedSeriesBlockState to Series B
        // so Series B launches cleanly from its own origin tile on Frame 0 with zero ghosting.
        if (activeSeriesBlock != null && currentRetained != null && currentRetained.key != activeSeriesBlock.key) {
            seriesTileCoverCoords.clear()
            seriesModalViewportCoords[0] = null
            seriesLiveState.openTileRects.clear()
            subModalUiState.seriesReorderModeState.value = false
            subModalUiState.exitManageMode()
            seriesActionTargetBookState.value = null
            activeSeriesBoundsT.floatValue = 0f
            activeSeriesSlotAlpha.floatValue = 0f
            retainedSeriesBlockState.value = activeSeriesBlock
        }
        val retainedSeriesBlock = retainedSeriesBlockState.value
        val activeRetainedKey = retainedSeriesBlock?.key
        if (lastSeriesKeyRef[0] != activeRetainedKey) {
            lastSeriesKeyRef[0] = activeRetainedKey
            if (activeRetainedKey != null) {
                seriesTileCoverCoords.clear()
                seriesModalViewportCoords[0] = null
                seriesLiveState.openTileRects.clear()
                subModalUiState.seriesReorderModeState.value = false
                subModalUiState.exitManageMode()
                seriesActionTargetBookState.value = null
            }
        }
        val persistedSeriesGridMode = seriesDrawerGridModeState?.value
            ?: LocalReadingStyle.current.seriesDrawerGridMode
        var seriesDrawerGridMode by rememberSaveable { mutableStateOf(persistedSeriesGridMode) }
        LaunchedEffect(persistedSeriesGridMode) {
            if (seriesDrawerGridMode != persistedSeriesGridMode) {
                seriesDrawerGridMode = persistedSeriesGridMode
            }
        }
        val isSeriesOpen = activeSeriesBlock != null
        val dismissedDuringReaderCloseState = remember(activeRetainedKey) { mutableStateOf(false) }

        // Composite backdrop for the in-modal Liquid Glass series rename bottom sheet:
        // merges outer Shelf backdrop + rendered Series Modal covers so Liquid Glass refracts the series books
        // instead of punching straight through to the Shelf grid underneath. Zero VRAM when dismissed.
        val seriesDialogBackdropActive = subModalUiState.isDialogBackdropActive()
        val seriesModalCaptureLayer = rememberGraphicsLayer()
        val seriesModalOriginInRootRef = remember { arrayOf(Offset.Zero) }
        val (seriesDialogCompositeLayer, seriesDialogCompositeBackdrop) = rememberCompositeVitroBackdrop(
            enabled = activeScreenBackdrop != null && !powerSave,
        )
        val outerShelfBackdropLayer = remember(activeScreenBackdrop) {
            activeScreenBackdrop?.let { extractVitroBackdropLayer(it) }
        }
        SideEffect {
            val useOffscreen = seriesDialogBackdropActive &&
                retainedSeriesBlock != null &&
                activeScreenBackdrop != null &&
                !powerSave
            val targetStrategy = if (useOffscreen) {
                LayerCompositingStrategy.Offscreen
            } else {
                LayerCompositingStrategy.Auto
            }
            if (seriesModalCaptureLayer.compositingStrategy != targetStrategy) {
                seriesModalCaptureLayer.compositingStrategy = targetStrategy
            }
            if (seriesDialogCompositeLayer.compositingStrategy != targetStrategy) {
                seriesDialogCompositeLayer.compositingStrategy = targetStrategy
            }
        }
        DisposableEffect(seriesModalCaptureLayer, seriesDialogCompositeLayer) {
            onDispose {
                seriesModalCaptureLayer.compositingStrategy = LayerCompositingStrategy.Auto
                seriesDialogCompositeLayer.compositingStrategy = LayerCompositingStrategy.Auto
            }
        }
        LaunchedEffect(isSeriesOpen, activeSeriesBlockKeyState.value) {
            if (!isSeriesOpen) {
                subModalUiState.seriesReorderModeState.value = false
                subModalUiState.exitManageMode()
                if (retainedSeriesBlockState.value == null) {
                    seriesTileCoverCoords.clear()
                }
            }
        }
        BackHandler(enabled = isSeriesOpen) {
            if (subModalUiState.seriesManageModeState.value) {
                subModalUiState.exitManageMode()
            } else if (subModalUiState.seriesReorderModeState.value) {
                subModalUiState.seriesReorderModeState.value = false
            } else {
                activeSeriesBlockKeyState.value = null
            }
        }
        BackHandler(enabled = !isSeriesOpen && retainedSeriesBlock != null) {
            // Absorb extra rapid back presses while SeriesModal gather animation completes.
        }

        // Phase 2: Single continuous reversible spring deal-out / gather choreography with glass grown from cover hull
        if (retainedSeriesBlock != null) {
            key(retainedSeriesBlock.key) {
            val drawerBlock = retainedSeriesBlock
            seriesLiveState.activeLeadBook = drawerBlock.books.firstOrNull()
            LaunchedEffect(drawerBlock.books) {
                subModalUiState.retainValidSelections(drawerBlock.books.mapTo(HashSet()) { it.id })
            }
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current
            val readingStyle = LocalReadingStyle.current
            val maxCardHeight = (configuration.screenHeightDp * 0.62f).coerceIn(260f, 520f).dp
            val scrimInteraction = remember { MutableInteractionSource() }
            val sheetInteraction = remember { MutableInteractionSource() }
            val stableGlassShape = remember { RoundedCornerShape(28.dp) }

            val resolvedSeriesOriginRect = seriesOriginRectState?.value ?: seriesOriginRect
            val morphState = rememberSeriesMorphState(
                drawerBlockKey = drawerBlock.key,
                initialOriginRect = resolvedSeriesOriginRect,
                initialIsSeriesOpen = isSeriesOpen,
                initialBooks = drawerBlock.books,
                density = density,
                seriesTileCoverCoords = seriesTileCoverCoords,
                seriesLiveState = seriesLiveState,
            )
            val modalGridState = remember(drawerBlock.key) {
                LazyGridState(
                    prefetchStrategy = TransitionGatedGridPrefetchStrategy(
                        isBusy = {
                            !morphState.isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                        },
                    ),
                )
            }
            val modalListState = remember(drawerBlock.key) {
                LazyListState(
                    prefetchStrategy = TransitionGatedListPrefetchStrategy(
                        isBusy = {
                            !morphState.isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                        },
                    ),
                )
            }
            val headerRowHeightPxState = remember(density) {
                mutableFloatStateOf(with(density) { 44.dp.toPx() })
            }
            val floatingTopClearanceDp = with(density) {
                // Top padding (14dp) + header Row + 18dp clears progressive blur + S-curve fade end cleanly below subtitle.
                (14.dp + headerRowHeightPxState.floatValue.toDp() + 18.dp).coerceAtLeast(74.dp)
            }
            val gridTileCornerPx = with(density) { 12.dp.toPx() }
            val listRowCornerPx = with(density) { 7.dp.toPx() }

            morphState.syncCloseSnapshotOnOpenTransition(
                drawerBooks = drawerBlock.books,
                isSeriesOpen = isSeriesOpen,
                isGridMode = seriesDrawerGridMode,
                modalGridState = modalGridState,
                modalListState = modalListState,
                gridTileCornerPx = gridTileCornerPx,
                listRowCornerPx = listRowCornerPx,
                density = density,
            )

            val defaultOpenFlyingEntries = remember(
                drawerBlock.key,
                drawerBlock.books,
                seriesDrawerGridMode,
                gridTileCornerPx,
                listRowCornerPx,
            ) {
                val limit = if (seriesDrawerGridMode) 9 else 8
                val corner = if (seriesDrawerGridMode) gridTileCornerPx else listRowCornerPx
                drawerBlock.books.take(limit).mapIndexed { index, book ->
                    SeriesFlyingEntry(
                        book = book,
                        slotIndex = index,
                        capturedTargetRect = null,
                        targetCornerPx = corner,
                        isOffscreenLead = false,
                    )
                }
            }
            val flyingEntries = morphState.closeSnapshotRef[0] ?: defaultOpenFlyingEntries
            val resolvedIsFromCompactList = isFromCompactList
                ?: ((morphState.capturedOriginRect?.width ?: 100f) < with(density) { 96.dp.toPx() })

            morphState.isSeriesOpen = isSeriesOpen
            morphState.isGridMode = seriesDrawerGridMode
            morphState.isFromCompactList = resolvedIsFromCompactList
            morphState.density = density
            morphState.flyingEntries = flyingEntries
            morphState.liveOriginRectProvider = {
                shelfBlockOriginCoords[drawerBlock.key]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            }

            SeriesMorphEffects(
                drawerBlock = drawerBlock,
                isSeriesOpen = isSeriesOpen,
                seriesDrawerGridMode = seriesDrawerGridMode,
                morphState = morphState,
                seriesOriginRect = resolvedSeriesOriginRect,
                sortedBlocks = sortedBlocks,
                shelfBlockOriginCoords = shelfBlockOriginCoords,
                seriesTileCoverCoords = seriesTileCoverCoords,
                preparedThumbCache = preparedThumbCache,
                activeSeriesBoundsT = activeSeriesBoundsT,
                activeSeriesSlotAlpha = activeSeriesSlotAlpha,
                seriesLiveState = seriesLiveState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                retainedSeriesBlockState = retainedSeriesBlockState,
                resolvedAccelerateSeriesCloseState = resolvedAccelerateSeriesCloseState,
                resolvedIsReaderOverlayActiveState = resolvedIsReaderOverlayActiveState,
                dismissedDuringReaderCloseState = dismissedDuringReaderCloseState,
                onClearSeriesOriginRect = onClearSeriesOriginRect,
            )

            val shadowMaxSpreadPx = with(density) { 28.dp.toPx() }
            val isLightTheme = palette.isLight

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Elevate strictly above MainSharedTopChromeSlot (0f), MainStatsMiniDockSlot (0f),
                    // and MainBottomNavigationDockSlot (0f) so top/bottom dark scrim taps always dismiss
                    // cleanly and never get swallowed or overlapped by surrounding bars, while staying below
                    // Recent/Updates pages (28f), VitroPopoverOverlayHost (29f), and Rename sheet (62f).
                    .zIndex(24f)
                    .onPlaced { coords ->
                        val pos = coords.positionInRoot()
                        seriesModalOriginInRootRef[0] = pos
                        if (pos != morphState.overlayOriginInRoot) {
                            morphState.overlayOriginInRoot = pos
                        }
                    }
                    .drawWithContent {
                        val captureActive = subModalUiState.renamingSeriesBlockState.value != null &&
                            activeScreenBackdrop != null &&
                            seriesDialogCompositeBackdrop != null &&
                            outerShelfBackdropLayer != null &&
                            !powerSave
                        if (captureActive) {
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 1 && hPx > 1) {
                                seriesModalCaptureLayer.record(size = IntSize(wPx, hPx)) {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(seriesModalCaptureLayer)
                                val dx = seriesModalOriginInRootRef[0].x
                                val dy = seriesModalOriginInRootRef[0].y
                                seriesDialogCompositeLayer.record(size = IntSize(wPx, hPx)) {
                                    drawLayer(outerShelfBackdropLayer)
                                    if (dx != 0f || dy != 0f) {
                                        translate(left = dx, top = dy) {
                                            drawLayer(seriesModalCaptureLayer)
                                        }
                                    } else {
                                        drawLayer(seriesModalCaptureLayer)
                                    }
                                }
                                syncVitroBackdropCoordinates(
                                    from = activeScreenBackdrop,
                                    to = seriesDialogCompositeBackdrop,
                                )
                            } else {
                                drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    },
            ) {
                // Dark/Light parity scrim (strictly continuous function of animation progress, zero recomposition per frame)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val boundsT = maxOf(
                                morphState.widthT.value.coerceIn(0f, 1f),
                                morphState.heightT.value.coerceIn(0f, 1f),
                            )
                            val scrimT = smoothstepSeries((boundsT / 0.55f).coerceIn(0f, 1f))
                            if (scrimT > 0.002f) {
                                if (isLightTheme) {
                                    drawRect(palette.background.copy(alpha = 0.40f * scrimT))
                                    drawRect(Color.Black.copy(alpha = 0.05f * scrimT))
                                } else {
                                    drawRect(Color.Black.copy(alpha = 0.46f * scrimT))
                                }
                            }
                        }
                        .then(
                            if (isSeriesOpen) {
                                Modifier.clickable(
                                    interactionSource = scrimInteraction,
                                    indication = null,
                                    onClick = { activeSeriesBlockKeyState.value = null },
                                )
                            } else {
                                Modifier
                            },
                        ),
                )

                val hMarginPx = with(density) { 16.dp.toPx() }
                val safeTopPx = with(density) { (topInset + 14.dp).toPx() }
                val safeBottomInsetPx = with(density) { (bottomInset + 22.dp).toPx() }
                val maxWidthPx = with(density) { 412.dp.roundToPx() }
                val maxHeightPx = with(density) { maxCardHeight.roundToPx() }
                val minHeightPx = with(density) { 200.dp.roundToPx() }
                val fallbackCoverWPx = with(density) { 104.dp.toPx() }

                val modalGlassBackdrop: GlassBackdrop? = activeScreenBackdrop
                val isolatedSheetBackdrop = rememberIsolatedVitroBackdrop(modalGlassBackdrop)
                val seriesSheetTint = remember(palette.isLight, readingStyle.glassBlurLevel) {
                    val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
                    if (!palette.isLight) {
                        Color(0xFF1A1D26).copy(alpha = (0.34f + blur * 0.20f).coerceIn(0.32f, 0.58f))
                    } else {
                        Color(0xFFF6F8FC).copy(alpha = (0.40f + blur * 0.20f).coerceIn(0.38f, 0.64f))
                    }
                }

                // Stagger LazyVerticalGrid + 9-tile mount by 3 frames (~21ms) off Frame 0~1 so
                // initial composition never overlaps Frame-0 rootPreBlur + Offscreen glass baking,
                // while still finishing far before child 3 becomes visible at boundsT >= 0.52 (~90ms).
                var panelContentMounted by remember(drawerBlock.key) { mutableStateOf(false) }
                LaunchedEffect(drawerBlock.key, isSeriesOpen) {
                    if (isSeriesOpen && !panelContentMounted) {
                        androidx.compose.runtime.withFrameNanos { }
                        androidx.compose.runtime.withFrameNanos { }
                        androidx.compose.runtime.withFrameNanos { }
                        panelContentMounted = true
                    }
                }

                val seriesLayoutCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
                // Lock backdrop sample rect to the settled static panel bounds (rootPreBlur is frozen
                // during SeriesModal open/close): keeps geoChanged == false across all 80 expand/collapse
                // frames so SinglePassAgslLiquidGlass stays Offscreen-cached (0.2ms blit vs 12.9ms/frame)
                // and lands with 0.00px refraction jump!
                val seriesBackdropSampleRectProvider = remember(morphState, seriesLayoutCoordsRef) {
                    { bCoords: LayoutCoordinates ->
                        val hullState = morphState.hullState
                        val overlayCoords = seriesLayoutCoordsRef[0]
                        val overlayInBackdrop = if (overlayCoords != null && overlayCoords.isAttached && bCoords.isAttached) {
                            runCatching { bCoords.localPositionOf(overlayCoords, Offset.Zero) }.getOrNull() ?: Offset.Zero
                        } else {
                            Offset.Zero
                        }
                        val w = hullState.panelW.coerceAtLeast(1f)
                        val h = hullState.panelH.coerceAtLeast(1f)
                        val left = overlayInBackdrop.x + hullState.panelLeft
                        val top = overlayInBackdrop.y + hullState.panelTop
                        Rect(left = left, top = top, right = left + w, bottom = top + h)
                    }
                }

                Layout(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPlaced { coords ->
                            seriesLayoutCoordsRef[0] = coords
                        },
                    content = {
                        // [child 0] Pre-baked hollow outer drop shadow following live Q-bounce container (strictly continuous)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val hullState = morphState.hullState
                                    val shadowT = morphState.ensureHullUpdatedForCurrentFrame()
                                    val shadowAlpha = (if (isLightTheme) 0.10f else 0.24f) * smoothstepSeries(shadowT)
                                    if (!powerSave && shadowAlpha > 0.002f) {
                                        val spreadPx = lerpSeriesFloat(0f, shadowMaxSpreadPx, shadowT)
                                        PrebakedOuterShadow.draw(
                                            scope = this,
                                            left = hullState.left,
                                            top = hullState.top,
                                            width = hullState.width,
                                            height = hullState.height,
                                            spreadPx = spreadPx,
                                            tint = Color.Black,
                                            alpha = shadowAlpha,
                                            cornerRadiusPx = hullState.cornerPx,
                                        )
                                    }
                                },
                        )

                        // [child 1] Live Vitro Liquid Glass measured & placed ONCE at fixed target (panelW, panelH);
                        // GPU graphicsLayer applies C1-continuous translation, hardware outline clip (for <= 1.0x),
                        // and subtle elastic scale (for > 1.0x Q-bounce overshoot) with zero FBO resize or clip snap.
                        Box(
                            modifier = Modifier
                                .drawBehind {
                                    syncVitroBackdropCoordinates(
                                        from = modalGlassBackdrop,
                                        to = isolatedSheetBackdrop,
                                    )
                                }
                                .graphicsLayer {
                                    val hullState = morphState.hullState
                                    val boundsT = morphState.ensureHullUpdatedForCurrentFrame()
                                    alpha = smoothstepSeries((boundsT / 0.14f).coerceIn(0f, 1f))
                                    transformOrigin = TransformOrigin.Center
                                    val osX = hullState.overshootScaleX
                                    val osY = hullState.overshootScaleY
                                    scaleX = osX
                                    scaleY = osY
                                    translationX = hullState.glassTranslationX
                                    translationY = hullState.glassTranslationY
                                    clip = true
                                    val isFullPanel = hullState.width >= hullState.panelW - 0.25f &&
                                        hullState.height >= hullState.panelH - 0.25f &&
                                        boundsT >= 0.995f
                                    shape = if (isFullPanel) {
                                        stableGlassShape
                                    } else {
                                        val localW = (hullState.width / osX).coerceIn(1f, hullState.panelW)
                                        val localH = (hullState.height / osY).coerceIn(1f, hullState.panelH)
                                        val localL = (hullState.panelW - localW) * 0.5f
                                        val localT = (hullState.panelH - localH) * 0.5f
                                        HullClipRectShape(
                                            localLeft = localL,
                                            localTop = localT,
                                            localRight = localL + localW,
                                            localBottom = localT + localH,
                                            cornerPx = hullState.cornerPx,
                                        )
                                    }
                                }
                                .ios27GlassSurface(
                                    shape = stableGlassShape,
                                    palette = palette,
                                    style = readingStyle,
                                    variant = Ios27GlassVariant.ReaderSheet,
                                    backdrop = isolatedSheetBackdrop,
                                    tintOverride = seriesSheetTint,
                                    isInteractive = false,
                                    state = null,
                                    showContrastBorder = false,
                                    darkPaperOverride = !palette.isLight,
                                    shadowScale = 0f,
                                    showFingerHighlight = false,
                                    backdropSampleRectProvider = seriesBackdropSampleRectProvider,
                                )
                                .then(
                                    if (isSeriesOpen) {
                                        Modifier.clickable(
                                            interactionSource = sheetInteraction,
                                            indication = null,
                                            onClick = {},
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                        )

                        // [child 2] Single-Canvas Analytic Specular Rim + Shelf Glow + Resting Pastel Back-Cards +
                        // Per-Book Spring Pop-Out ("跳出来") Flying Covers
                        SeriesHullRimAndFlyingCoversLayer(
                            drawerBlock = drawerBlock,
                            morphState = morphState,
                            palette = palette,
                            resolvedIsFromCompactList = resolvedIsFromCompactList,
                            isSeriesOpen = isSeriesOpen,
                            powerSave = powerSave,
                            dismissedDuringReaderCloseState = dismissedDuringReaderCloseState,
                            resolvedIsReaderOverlayActiveState = resolvedIsReaderOverlayActiveState,
                        )

                        // [child 3] Fixed-size panel content (Header + Grid/List + Reorder), locked 1:1 with the glass
                        // container's Q-bounce translation/overshoot scale; skipped strictly below boundsT = 0.52 where
                        // every child alpha is already 0.000 (zero pop on open or quick abort).
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp)
                                .graphicsLayer {
                                    val hullState = morphState.hullState
                                    val boundsT = morphState.ensureHullUpdatedForCurrentFrame()
                                    if (!isSeriesOpen && boundsT < 0.44f) {
                                        // Park invisible closing grid offscreen so Shelf touches pass straight through.
                                        translationX = -100_000f
                                        translationY = 0f
                                        alpha = 0f
                                        return@graphicsLayer
                                    }
                                    alpha = 1f
                                    transformOrigin = TransformOrigin.Center
                                    val osX = hullState.overshootScaleX
                                    val osY = hullState.overshootScaleY
                                    scaleX = osX
                                    scaleY = osY
                                    translationX = hullState.glassTranslationX
                                    translationY = hullState.glassTranslationY
                                    clip = true
                                    val isFullPanel = hullState.width >= hullState.panelW - 0.25f &&
                                        hullState.height >= hullState.panelH - 0.25f &&
                                        boundsT >= 0.995f
                                    shape = if (isFullPanel || boundsT < 0.44f) {
                                        stableGlassShape
                                    } else {
                                        val localW = (hullState.width / osX).coerceIn(1f, hullState.panelW)
                                        val localH = (hullState.height / osY).coerceIn(1f, hullState.panelH)
                                        val localL = (hullState.panelW - localW) * 0.5f
                                        val localT = (hullState.panelH - localH) * 0.5f
                                        HullClipRectShape(
                                            localLeft = localL,
                                            localTop = localT,
                                            localRight = localL + localW,
                                            localBottom = localT + localH,
                                            cornerPx = hullState.cornerPx,
                                        )
                                    }
                                }
                                .drawWithContent {
                                    val boundsT = maxOf(
                                        morphState.widthT.value.coerceIn(0f, 1f),
                                        morphState.heightT.value.coerceIn(0f, 1f),
                                    )
                                    if (morphState.settledOpenState.value || boundsT >= 0.44f) {
                                        drawContent()
                                    }
                                }
                                .onPlaced { coords ->
                                    morphState.panelContentCoordsRef[0] = coords
                                },
                        ) {
                            if (panelContentMounted || !isSeriesOpen) {
                                ShelfSeriesModalPanelContent(
                                    drawerBlock = drawerBlock,
                                    isSeriesOpen = isSeriesOpen,
                                    seriesDrawerGridMode = seriesDrawerGridMode,
                                    onToggleGridMode = {
                                        val next = !seriesDrawerGridMode
                                        seriesDrawerGridMode = next
                                        onPersistSeriesDrawerGridMode(next)
                                    },
                                    morphState = morphState,
                                    modalGridState = modalGridState,
                                    modalListState = modalListState,
                                    floatingTopClearanceDp = floatingTopClearanceDp,
                                    headerRowHeightPxState = headerRowHeightPxState,
                                    subModalUiState = subModalUiState,
                                    activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                                    seriesModalViewportCoords = seriesModalViewportCoords,
                                    seriesLiveState = seriesLiveState,
                                    palette = palette,
                                    accentOnGlass = accentOnGlass,
                                    powerSave = powerSave,
                                    onReorderSeriesBooks = onReorderSeriesBooks,
                                    onRemoveFromSeries = onRemoveFromSeries,
                                    onRestartReading = onRestartReading,
                                    onLaunchBook = onLaunchBook,
                                    onEditBook = onEditBook,
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val overlayW = constraints.maxWidth.coerceAtLeast(1)
                    val overlayH = constraints.maxHeight.coerceAtLeast(1)
                    val overlayWf = overlayW.toFloat()
                    val overlayHf = overlayH.toFloat()

                    val targetW = min(
                        (overlayWf * 0.92f).roundToInt(),
                        min(maxWidthPx, (overlayW - (hMarginPx * 2f).roundToInt()).coerceAtLeast(180)),
                    ).coerceAtLeast(180)
                    val availH = (overlayH - (safeTopPx + safeBottomInsetPx).roundToInt()).coerceAtLeast(180)
                    val cappedMaxH = min(maxHeightPx, availH).coerceAtLeast(min(minHeightPx, availH))

                    // Measure all 4 layers ONCE at fixed target sizes (ZERO seriesT reads in Measure, ZERO FBO resize).
                    // While closing (!isSeriesOpen), LazyVerticalGrid/LazyColumn is unmounted so ScrollableNode cannot
                    // swallow touches meant for underlying Shelf tiles; lock panel height to the last open panelH
                    // so the closing glass hull & fade chrome stay bit-for-bit identical with zero jump.
                    val lockedClosingHeightPx = if (!isSeriesOpen && morphState.hullState.panelH > 1f) {
                        morphState.hullState.panelH.roundToInt().coerceIn(min(minHeightPx, availH), cappedMaxH)
                    } else if (!panelContentMounted && isSeriesOpen) {
                        val bookCount = drawerBlock.books.size.coerceAtLeast(1)
                        val topClearPx = with(density) { floatingTopClearanceDp.toPx() }
                        val bottomPadPx = with(density) { 16.dp.toPx() }
                        val estH = if (seriesDrawerGridMode) {
                            val hPad = with(density) { 16.dp.toPx() }
                            val gap = with(density) { 10.dp.toPx() }
                            val colW = ((targetW - hPad * 2f - gap * 2f) / 3f).coerceAtLeast(16f)
                            val coverH = colW / 0.71f
                            val rowStep = coverH + with(density) { 49.dp.toPx() } + gap
                            val rows = (bookCount + 2) / 3
                            (topClearPx + rows * rowStep - gap + bottomPadPx).roundToInt()
                        } else {
                            val rowStep = with(density) { 72.5.dp.toPx() }
                            (topClearPx + bookCount * rowStep + bottomPadPx).roundToInt()
                        }
                        estH.coerceIn(min(minHeightPx, availH), cappedMaxH)
                    } else {
                        -1
                    }
                    val panelPlaceable = measurables[3].measure(
                        if (lockedClosingHeightPx > 0) {
                            Constraints.fixed(
                                width = targetW,
                                height = lockedClosingHeightPx,
                            )
                        } else {
                            Constraints(
                                minWidth = targetW,
                                maxWidth = targetW,
                                minHeight = 0,
                                maxHeight = cappedMaxH,
                            )
                        },
                    )
                    val endW = panelPlaceable.width.toFloat().coerceAtLeast(1f)
                    val endH = panelPlaceable.height.toFloat().coerceAtLeast(1f)
                    val glassPlaceable = measurables[1].measure(
                        Constraints.fixed(
                            width = panelPlaceable.width.coerceAtLeast(1),
                            height = panelPlaceable.height.coerceAtLeast(1),
                        ),
                    )
                    val shadowPlaceable = measurables[0].measure(
                        Constraints.fixed(overlayW, overlayH),
                    )
                    val flyingPlaceable = measurables[2].measure(
                        Constraints.fixed(overlayW, overlayH),
                    )

                    val rawOrigin = morphState.capturedOriginRect?.takeIf { it.width >= 8f && it.height >= 8f }
                    val fallbackH = fallbackCoverWPx / 0.71f
                    val startRect = if (rawOrigin != null) {
                        rawOrigin.translate(-morphState.overlayOriginInRoot.x, -morphState.overlayOriginInRoot.y)
                    } else {
                        Rect(
                            left = (overlayWf - fallbackCoverWPx) * 0.5f,
                            top = (overlayHf - fallbackH) * 0.5f,
                            right = (overlayWf + fallbackCoverWPx) * 0.5f,
                            bottom = (overlayHf + fallbackH) * 0.5f,
                        )
                    }

                    val safeBottom = (overlayHf - safeBottomInsetPx).coerceAtLeast(safeTopPx + 1f)
                    val usableCenterY = (safeTopPx + safeBottom) * 0.5f
                    val endLeft = ((overlayWf - endW) * 0.5f).coerceIn(8f, (overlayWf - endW - 8f).coerceAtLeast(8f))
                    val endTop = (usableCenterY - endH * 0.5f).coerceIn(
                        safeTopPx.coerceAtMost((overlayHf - endH - 8f).coerceAtLeast(8f)),
                        (safeBottom - endH).coerceAtLeast(safeTopPx),
                    )
                    val placedEndLeft = endLeft.roundToInt()
                    val placedEndTop = endTop.roundToInt()

                    val hullState = morphState.hullState
                    hullState.overlayW = overlayWf
                    hullState.overlayH = overlayHf
                    hullState.panelLeft = placedEndLeft.toFloat()
                    hullState.panelTop = placedEndTop.toFloat()
                    hullState.panelW = endW
                    hullState.panelH = endH
                    hullState.originLeft = startRect.left
                    hullState.originTop = startRect.top
                    hullState.originW = startRect.width.coerceAtLeast(16f)
                    hullState.originH = startRect.height.coerceAtLeast(16f)
                    hullState.topClearancePx = with(density) { floatingTopClearanceDp.toPx() }
                    hullState.invalidate()

                    // Zero spring reads in Measure or Placement: 100% Draw/GraphicsLayer-phase animation!
                    layout(overlayW, overlayH) {
                        shadowPlaceable.placeRelative(0, 0)
                        glassPlaceable.placeRelative(placedEndLeft, placedEndTop)
                        flyingPlaceable.placeRelative(0, 0)
                        panelPlaceable.placeRelative(placedEndLeft, placedEndTop)
                    }
                }
            }
            }
        }

        ShelfSeriesSubModalsHost(
            subModalUiState = subModalUiState,
            retainedSeriesBlock = retainedSeriesBlock,
            seriesDialogBackdropActive = seriesDialogBackdropActive,
            seriesDialogCompositeBackdrop = seriesDialogCompositeBackdrop,
            activeScreenBackdrop = activeScreenBackdrop,
            activeSeriesBlockKeyState = activeSeriesBlockKeyState,
            palette = palette,
            powerSave = powerSave,
            onGroupSeries = onGroupSeries,
        )
    }
}

@Composable
private fun ShelfSeriesModalPanelContent(
    drawerBlock: ShelfBookBlock,
    isSeriesOpen: Boolean,
    seriesDrawerGridMode: Boolean,
    onToggleGridMode: () -> Unit,
    morphState: SeriesMorphState,
    modalGridState: LazyGridState,
    modalListState: LazyListState,
    floatingTopClearanceDp: Dp,
    headerRowHeightPxState: MutableFloatState,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    seriesLiveState: SeriesModalLiveHolder,
    palette: AppPalette,
    accentOnGlass: Color,
    powerSave: Boolean,
    onReorderSeriesBooks: (List<String>) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    onEditBook: (BookEntry) -> Unit,
) {
    // Series header + volume grid/list
    CompositionLocalProvider(
        LocalVitroBackdrop provides null,
        LocalGlassDarkTheme provides !palette.isLight,
    ) {
        val reorderState = rememberSeriesDragReorderState(
            drawerBlockKey = drawerBlock.key,
            initialBooks = drawerBlock.books,
            workingBooksRef = morphState.workingBooksRef,
            modalGridState = modalGridState,
            modalListState = modalListState,
            isGridMode = seriesDrawerGridMode,
            powerSave = powerSave,
            onReorderSeriesBooks = onReorderSeriesBooks,
        )
        SeriesDragReorderEffects(
            drawerBlockKey = drawerBlock.key,
            drawerBlockBooks = drawerBlock.books,
            reorderState = reorderState,
            seriesReorderModeState = subModalUiState.seriesReorderModeState,
            isGridMode = seriesDrawerGridMode,
            floatingTopClearanceDp = floatingTopClearanceDp,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
                .onPlaced { seriesModalViewportCoords[0] = it },
        ) {
            ShelfSeriesGridAndDragCanvas(
                drawerBlockKey = drawerBlock.key,
                isSeriesOpen = isSeriesOpen,
                seriesDrawerGridMode = seriesDrawerGridMode,
                morphState = morphState,
                reorderState = reorderState,
                modalGridState = modalGridState,
                modalListState = modalListState,
                floatingTopClearanceDp = floatingTopClearanceDp,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesModalViewportCoords = seriesModalViewportCoords,
                seriesLiveState = seriesLiveState,
                palette = palette,
                accentOnGlass = accentOnGlass,
                onRemoveFromSeries = onRemoveFromSeries,
                onLaunchBook = onLaunchBook,
                onEditBook = onEditBook,
            )
            ShelfSeriesModalHeader(
                drawerBlock = drawerBlock,
                isSeriesOpen = isSeriesOpen,
                morphState = morphState,
                reorderState = reorderState,
                seriesDrawerGridMode = seriesDrawerGridMode,
                onToggleGridMode = onToggleGridMode,
                headerRowHeightPxState = headerRowHeightPxState,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                palette = palette,
                accentOnGlass = accentOnGlass,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            ShelfSeriesManageBottomBar(
                visible = isSeriesOpen && subModalUiState.seriesManageModeState.value,
                workingBooks = reorderState.workingBooks,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                palette = palette,
                onEditBook = onEditBook,
                onRestartReading = onRestartReading,
                onRemoveFromSeries = onRemoveFromSeries,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
