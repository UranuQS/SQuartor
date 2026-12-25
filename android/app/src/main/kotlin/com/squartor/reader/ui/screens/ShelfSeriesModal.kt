package com.squartor.reader.ui.screens

import android.os.Build
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.io.File
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.extractVitroBackdropLayer
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.components.SYSTEM_EDGE_RESERVE_DP
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.readAttachedVitroBackdropCoordinates
import com.squartor.reader.ui.glass.rememberCompositeVitroBackdrop
import com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.writeAttachedVitroBackdropCoordinates
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Top-level orchestrator for the Series modal overlay powered by the exact same native iOS 26
 * [Ios26ZoomSpec] (`UIZoomTransition` + `ZoomDismissPhysics.ios26`) engine as Annotations Zoom:
 * - Hoisted outside `MainHeroUnifiedBlurFreezeContainer` so the underlying Bookshelf + Top Bar
 *   recede with 1/4-res 3-level Gaussian bokeh blur (`MainReaderHeroTransitions.kt`).
 * - Measure-once 3-layer Solid Editorial Floating Card (`#FFFFFF` Light / `#1C1C1E` Dark):
 *   Drop Shadow, Zero-FBO Resting Stack Back-Cards, and Unified Clipped Floating Card with crisp
 *   source-cover <-> panel cross-fade and interactive grab-point pull-to-dismiss / back-swipe.
 * - Composite + pre-blur backdrop preserved for child Liquid Glass popovers (`···`, volume menu)
 *   and the Rename Series sheet.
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
    listRowMetrics: ShelfListRowMetrics = DEFAULT_SERIES_LIST_ROW_METRICS,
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
    activeScreenBackdrop: GlassSceneBackdrop?,
    palette: AppPalette,
    accentOnGlass: Color,
    topInset: Dp,
    bottomInset: Dp,
    onReorderSeriesBooks: (List<String>) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit = {},
    onRestartReadingBooks: ((Set<String>) -> Unit)? = null,
    onGroupSeries: (Set<String>, String) -> Unit,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    onEditBook: (BookEntry) -> Unit,
    onUpdateBookMeta: ((bookId: String, title: String, author: String, coverFile: File?) -> Unit)? = null,
    onMarkBooksFinished: ((Set<String>) -> Unit)? = null,
    onSetBooksShelved: ((Set<String>, Boolean) -> Unit)? = null,
    seriesDrawerGridModeState: State<Boolean>? = null,
    onPersistSeriesDrawerGridMode: (Boolean) -> Unit = {},
) {
    val subModalUiState = rememberSeriesSubModalUiState()
    IsolatedRecomposeScope {
        val activeSeriesBlock = activeSeriesBlockState.value
        val lastSeriesKeyRef = remember { arrayOf<String?>(null) }
        val inPlaceRenamedKeyRef = remember { arrayOf<String?>(null) }
        val seriesSessionKeyRef = remember { arrayOf<String?>(null) }
        val currentRetained = retainedSeriesBlockState.value
        // Decouple retiring Series A from newly opening Series B:
        // if Series B is tapped while Series A is still closing, immediately evict Series A's
        // close snapshot/tile coords/sub-modal state and snap retainedSeriesBlockState to Series B
        // so Series B launches cleanly from its own origin tile on Frame 0 with zero ghosting.
        // In-place renames (`inPlaceRenamedKeyRef[0] == activeSeriesBlock.key`) preserve the live
        // modal session, scroll position, and anchor rects so the rename panel collapses straight
        // back onto the live `···` orb without kicking the user out or replaying open zoom.
        if (activeSeriesBlock != null && currentRetained != null && currentRetained.key != activeSeriesBlock.key) {
            if (inPlaceRenamedKeyRef[0] == activeSeriesBlock.key) {
                lastSeriesKeyRef[0] = activeSeriesBlock.key
                inPlaceRenamedKeyRef[0] = null
                retainedSeriesBlockState.value = activeSeriesBlock
            } else {
                seriesTileCoverCoords.clear()
                seriesModalViewportCoords[0] = null
                seriesLiveState.openTileRects.clear()
                subModalUiState.seriesReorderModeState.value = false
                subModalUiState.exitManageMode()
                subModalUiState.closeAllPopovers()
                seriesActionTargetBookState.value = null
                activeSeriesBoundsT.floatValue = 0f
                activeSeriesSlotAlpha.floatValue = 0f
                seriesSessionKeyRef[0] = activeSeriesBlock.key
                retainedSeriesBlockState.value = activeSeriesBlock
            }
        }
        val retainedSeriesBlock = retainedSeriesBlockState.value
        val activeRetainedKey = retainedSeriesBlock?.key
        if (lastSeriesKeyRef[0] != activeRetainedKey) {
            lastSeriesKeyRef[0] = activeRetainedKey
            if (activeRetainedKey != null) {
                if (inPlaceRenamedKeyRef[0] == activeRetainedKey) {
                    inPlaceRenamedKeyRef[0] = null
                } else {
                    seriesTileCoverCoords.clear()
                    seriesModalViewportCoords[0] = null
                    seriesLiveState.openTileRects.clear()
                    subModalUiState.seriesReorderModeState.value = false
                    subModalUiState.exitManageMode()
                    seriesActionTargetBookState.value = null
                    seriesSessionKeyRef[0] = activeRetainedKey
                }
            } else {
                seriesSessionKeyRef[0] = null
                inPlaceRenamedKeyRef[0] = null
            }
        }
        val seriesSessionKey = seriesSessionKeyRef[0] ?: activeRetainedKey.orEmpty()
        val persistedSeriesGridMode = seriesDrawerGridModeState?.value
            ?: LocalReadingStyle.current.seriesDrawerGridMode
        var seriesDrawerGridMode by rememberSaveable { mutableStateOf(persistedSeriesGridMode) }
        LaunchedEffect(persistedSeriesGridMode) {
            if (seriesDrawerGridMode != persistedSeriesGridMode) {
                seriesDrawerGridMode = persistedSeriesGridMode
            }
        }
        val isSeriesOpen = activeSeriesBlock != null
        val dismissedDuringReaderCloseState = remember(seriesSessionKey) { mutableStateOf(false) }

        // Composite + shared pre-blur backdrop for all in-modal Liquid Glass popovers & rename sheet:
        // merges outer Shelf backdrop + rendered solid Series Card into `seriesDialogCompositeLayer`,
        // then hardware pre-blurs via `seriesDialogPreBlur`. Zero VRAM when no popover is open.
        val seriesDialogBackdropActive = subModalUiState.isDialogBackdropActive()
        val seriesPreBlurStyle = LocalReadingStyle.current
        val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
        val seriesPreBlurScale = resolvePreBlurDownsampleScale(
            blurLevel = seriesPreBlurStyle.glassBlurLevel,
            liquidPreBlurScale = RenderPerfLabState.preBlurResolution.scale,
        )
        val seriesPreBlurDp = computeSharedPreBlurFullResDp(
            blurLevel = seriesPreBlurStyle.glassBlurLevel,
        )
        val useSeriesPreBlur = activeScreenBackdrop != null &&
            !isRobolectric &&
            seriesPreBlurScale > 0f &&
            seriesPreBlurDp > 0.01f
        val seriesDialogPreBlur = rememberSharedPreBlurredVitroBackdrop(enabled = useSeriesPreBlur)
        val seriesModalCaptureLayer = rememberGraphicsLayer()
        val seriesModalOriginInRootRef = remember { arrayOf(Offset.Zero) }
        val seriesModalOverlayCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val lastSeriesDialogBakeRevRef = remember { intArrayOf(-1) }
        val lastSeriesDialogCaptureActiveRef = remember { booleanArrayOf(false) }
        val lastSeriesDialogOrbHiddenMaskRef = remember { intArrayOf(-1) }
        val lastSeriesDialogOuterBakeVerRef = remember { longArrayOf(-1L) }
        val lastSeriesDialogSizeRef = remember { intArrayOf(-1, -1) }
        val (seriesDialogCompositeLayer, seriesDialogCompositeBackdrop) = rememberCompositeVitroBackdrop(
            enabled = activeScreenBackdrop != null,
        )
        val preBlurredBackdropsRoot = LocalPreBlurredVitroBackdrops.current
        val outerPreBlurredHolder = remember(activeScreenBackdrop, preBlurredBackdropsRoot) {
            findPreBlurredBackdrop(activeScreenBackdrop, preBlurredBackdropsRoot)
        }
        val outerShelfBackdropLayer = remember(activeScreenBackdrop) {
            activeScreenBackdrop?.let { extractVitroBackdropLayer(it) }
        }
        SideEffect {
            val useOffscreen = seriesDialogBackdropActive &&
                retainedSeriesBlock != null &&
                activeScreenBackdrop != null
            val targetStrategy = if (useOffscreen) {
                LayerCompositingStrategy.Offscreen
            } else {
                LayerCompositingStrategy.Auto
            }
            // Keep `seriesModalCaptureLayer` strictly `Auto` (zero 1080x2400 10.4MB FBO!) — only
            // `seriesDialogCompositeLayer` (0.5x = 540x1200, 2.6MB) caches an Offscreen GPU texture
            // for SinglePassAgslPopoverGlass sampling, cutting Frame-0 FBO memory & fillrate by 8x!
            if (seriesModalCaptureLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                seriesModalCaptureLayer.compositingStrategy = LayerCompositingStrategy.Auto
            }
            if (seriesDialogCompositeLayer.compositingStrategy != targetStrategy) {
                seriesDialogCompositeLayer.compositingStrategy = targetStrategy
            }
        }
        LaunchedEffect(seriesDialogBackdropActive, useSeriesPreBlur, retainedSeriesBlock != null) {
            if (!seriesDialogBackdropActive || !useSeriesPreBlur || retainedSeriesBlock == null) {
                seriesDialogPreBlur.releaseOffscreen()
            }
        }
        DisposableEffect(seriesModalCaptureLayer, seriesDialogCompositeLayer, seriesDialogPreBlur) {
            onDispose {
                seriesModalCaptureLayer.compositingStrategy = LayerCompositingStrategy.Auto
                seriesDialogCompositeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                seriesDialogPreBlur.releaseOffscreen()
            }
        }
        LaunchedEffect(isSeriesOpen, activeSeriesBlockKeyState.value) {
            if (!isSeriesOpen) {
                subModalUiState.seriesReorderModeState.value = false
                subModalUiState.exitManageMode()
                subModalUiState.closeAllPopovers()
                if (retainedSeriesBlockState.value == null) {
                    seriesTileCoverCoords.clear()
                }
            }
        }
        BackHandler(enabled = isSeriesOpen) {
            if (subModalUiState.hasOpenPopover()) {
                subModalUiState.closeAllPopovers()
            } else if (subModalUiState.seriesManageModeState.value) {
                subModalUiState.exitManageMode()
            } else if (subModalUiState.seriesReorderModeState.value) {
                subModalUiState.seriesReorderModeState.value = false
            } else {
                activeSeriesBlockKeyState.value = null
            }
        }
        BackHandler(enabled = !isSeriesOpen && retainedSeriesBlock != null) {
            // Absorb extra rapid back presses while SeriesModal iOS 26 landing spring completes.
        }

        if (retainedSeriesBlock != null) {
            key(seriesSessionKey) {
                val drawerBlock = retainedSeriesBlock
                seriesLiveState.activeLeadBook = drawerBlock.books.firstOrNull()
                LaunchedEffect(drawerBlock.books) {
                    subModalUiState.retainValidSelections(drawerBlock.books.mapTo(HashSet()) { it.id })
                }
                val configuration = LocalConfiguration.current
                val density = LocalDensity.current
                val haptics = LocalHapticFeedback.current
                val touchSlop = LocalViewConfiguration.current.touchSlop
                val sharedTopChromeHost = LocalSharedTopChromeHost.current
                val heroSlotAlpha = LocalHeroBookSlotAlpha.current
                val dragScope = rememberCoroutineScope()
                // Adaptive floating book-box height cap (combined with the floating iOS Folder chrome
                // below the card, long collections fill ~82-84% screen height while 2-4 book folders stay snug).
                val maxCardHeight = (configuration.screenHeightDp * 0.78f).coerceIn(320f, 700f).dp
                val scrimInteraction = remember { MutableInteractionSource() }
                val cardInteraction = remember { MutableInteractionSource() }
                val settledCardShape = remember {
                    RoundedCornerShape(Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP.dp)
                }

                val resolvedSeriesOriginRect = seriesOriginRectState?.value ?: seriesOriginRect
                val morphState = rememberSeriesMorphState(
                    drawerBlockKey = seriesSessionKey,
                    initialOriginRect = resolvedSeriesOriginRect,
                    initialIsSeriesOpen = isSeriesOpen,
                    initialBooks = drawerBlock.books,
                    density = density,
                    seriesTileCoverCoords = seriesTileCoverCoords,
                    seriesLiveState = seriesLiveState,
                )
                val modalGridState = remember(seriesSessionKey) {
                    LazyGridState(
                        prefetchStrategy = TransitionGatedGridPrefetchStrategy(
                            isBusy = {
                                !morphState.isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                            },
                        ),
                    )
                }
                val modalListState = remember(seriesSessionKey) {
                    LazyListState(
                        prefetchStrategy = TransitionGatedListPrefetchStrategy(
                            isBusy = {
                                !morphState.isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                            },
                        ),
                    )
                }
                // Direction A Pure Book-Box: floating chrome sits outside below the card, so inside padding
                // is a clean uniform 16.dp breathing margin on all 4 edges.
                val floatingTopClearanceDp = 16.dp
                val gridTileCornerPx = with(density) { SERIES_BENTO_TILE_CORNER_DP.dp.toPx() }
                val listRowCornerPx = with(density) { SERIES_LIST_COVER_CORNER_DP.dp.toPx() }
                // Always display full 2-line volume titles + clean progress line below (matches
                // Figure 1 layout across every series without prefix stripping or `1%` collision).
                val isCompactCaption = false
                val reorderState = rememberSeriesDragReorderState(
                    drawerBlockKey = seriesSessionKey,
                    initialBooks = drawerBlock.books,
                    workingBooksRef = morphState.workingBooksRef,
                    modalGridState = modalGridState,
                    modalListState = modalListState,
                    isGridMode = seriesDrawerGridMode,
                    isCompactCaption = isCompactCaption,
                    onReorderSeriesBooks = onReorderSeriesBooks,
                )
                SeriesDragReorderEffects(
                    drawerBlockKey = seriesSessionKey,
                    drawerBlockBooks = drawerBlock.books,
                    reorderState = reorderState,
                    seriesReorderModeState = subModalUiState.seriesReorderModeState,
                    isGridMode = seriesDrawerGridMode,
                    floatingTopClearanceDp = floatingTopClearanceDp,
                )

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
                    seriesSessionKey,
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

                val isReorderMode = subModalUiState.seriesReorderModeState.value
                val isManageMode = subModalUiState.seriesManageModeState.value
                val leadBook = drawerBlock.books.firstOrNull()
                val leadCoverVersion = leadBook?.id?.let { CoverAssetCache.observeBookVersion(it) } ?: 0
                val leadThumb = remember(leadBook?.id, leadBook?.coverPath, leadCoverVersion) {
                    leadBook?.let { lb ->
                        CoverAssetCache.getThumb(lb.id)
                            ?: lb.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
                    }
                }
                morphState.isSeriesOpen = isSeriesOpen
                morphState.isGridMode = seriesDrawerGridMode
                morphState.isReorderMode = isReorderMode
                morphState.isCompactCaption = isCompactCaption
                morphState.hasLeadCoverBitmap = leadThumb != null
                morphState.isFromCompactList = resolvedIsFromCompactList
                morphState.listRowMetrics = listRowMetrics
                morphState.density = density
                morphState.flyingEntries = flyingEntries
                morphState.liveOriginRectProvider = {
                    shelfBlockOriginCoords[drawerBlock.key]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                }
                morphState.isScrolledFromTopProvider = {
                    if (morphState.isGridMode) {
                        modalGridState.firstVisibleItemIndex > 0 || modalGridState.firstVisibleItemScrollOffset > 0
                    } else {
                        modalListState.firstVisibleItemIndex > 0 || modalListState.firstVisibleItemScrollOffset > 0
                    }
                }

                SeriesMorphEffects(
                    drawerBlock = drawerBlock,
                    seriesSessionKey = seriesSessionKey,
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

                val isLightTheme = palette.isLight
                val cardSurfaceColor = if (isLightTheme) Color.White else Color(0xFF1C1C1E)
                val cardHairlineColor = if (isLightTheme) {
                    Color(0xFF10131C).copy(alpha = 0.06f)
                } else {
                    Color.White.copy(alpha = 0.08f)
                }
                val cardHairlineStrokePx = with(density) { 0.5.dp.toPx() }
                val cardHairlineStroke = remember(cardHairlineStrokePx) { Stroke(width = cardHairlineStrokePx) }
                val spineCreaseMaxWPx = with(density) { 6.dp.toPx() }
                val coverFallbackBg = if (isLightTheme) Color(0xFFE7ECF4) else Color(0xFF232836)
                val spineCreaseBitmap = remember(isLightTheme) { SpineCreaseBitmapCache.get(isLightTheme) }
                val oneShotLeadClipPath = remember(seriesSessionKey) { Path() }
                val cloudTransferMapState = com.squartor.reader.ui.glass.LocalCloudBookTransferProgressState.current
                val cloudDownloadPainter = rememberVectorPainter(com.squartor.reader.ui.icons.SquartorIcons.CloudDownload)
                val cloudUploadPainter = rememberVectorPainter(com.squartor.reader.ui.icons.SquartorIcons.CloudUpload)
                // Exact 1:1 Bookshelf bottom-band fade veil so closing a bottom-row Series cover
                // smoothly enters Bookshelf's bottom edge gradient (0 1-frame shadow pop on unmount).
                val (shelfFadeColor, shelfFadePeakAlpha, shelfFadeExtraDp) = resolveUnifiedBottomDockFadeSpec(
                    useShelfSpec = true,
                    isLight = isLightTheme,
                    unifiedCanvasBackground = palette.background,
                    miniDockOnly = false,
                    hasMiniDock = sharedTopChromeHost?.tab1MiniDockVisible == true,
                )
                val shelfBottomFadeHeightPx = with(density) { (bottomInset + shelfFadeExtraDp.dp).toPx() }
                val shelfBottomFadeStops = remember(shelfFadeColor, shelfFadePeakAlpha, isLightTheme) {
                    val positions = if (isLightTheme) {
                        UNIFIED_BOTTOM_FADE_LIGHT_POSITIONS
                    } else {
                        UNIFIED_BOTTOM_FADE_POSITIONS
                    }
                    val weights = if (isLightTheme) {
                        UNIFIED_BOTTOM_FADE_LIGHT_WEIGHTS
                    } else {
                        UNIFIED_BOTTOM_FADE_DARK_WEIGHTS
                    }
                    Array(positions.size) { i ->
                        positions[i] to shelfFadeColor.copy(
                            alpha = (shelfFadePeakAlpha * weights[i]).coerceIn(0f, 1f),
                        )
                    }
                }
                val shelfBottomFadeBrushCache = remember(shelfBottomFadeStops, shelfBottomFadeHeightPx) {
                    object {
                        var heightPx: Float = -1f
                        var brush: Brush? = null
                    }
                }

                // Interactive ZoomDismissPhysics.ios26 host (1:1 parity with StatsAnnotationItemZoomModal):
                // - Finger-grab-point downward pull-to-dismiss (header anywhere OR grid/list top overscroll)
                // - Anywhere horizontal right-swipe back-dismiss (respecting system edge back gesture)
                // - 144Hz tracking spring (`Ios26SpringChase`) + 120ms velocity projection + parabolic carry landing
                val dismissGesturesEnabled = isSeriesOpen &&
                    !isReorderMode &&
                    !isManageMode &&
                    !subModalUiState.hasOpenPopover()
                val latestDismissGesturesEnabled by rememberUpdatedState(dismissGesturesEnabled)

                val horizontalChase = remember(seriesSessionKey) { Ios26SpringChase(0f) }
                var restingDragRect by remember(seriesSessionKey) { mutableStateOf(Rect.Zero) }
                var restingDragProgress by remember(seriesSessionKey) { mutableFloatStateOf(1f) }
                var dragAnchorOverlay by remember(seriesSessionKey) { mutableStateOf(Offset.Zero) }
                var dragOriginHorizontalX by remember(seriesSessionKey) { mutableFloatStateOf(0f) }
                var dragTravelPx by remember(seriesSessionKey) { mutableFloatStateOf(0f) }
                var dragVerticalDeltaPx by remember(seriesSessionKey) { mutableFloatStateOf(0f) }
                var activeCancelJob by remember(seriesSessionKey) { mutableStateOf<Job?>(null) }
                var activeInteractiveCommitJob by remember(seriesSessionKey) { mutableStateOf<Job?>(null) }

                val passivePointerOverlayRef = remember(seriesSessionKey) { arrayOf(Offset.Zero) }
                val passiveVelocityTracker = remember(seriesSessionKey) { VelocityTracker() }
                val currentRenderScaleRef = remember(seriesSessionKey) { floatArrayOf(1f) }
                val cardBoxCoordsRef = remember(seriesSessionKey) { arrayOfNulls<LayoutCoordinates>(1) }

                LaunchedEffect(isSeriesOpen) {
                    if (isSeriesOpen) {
                        activeCancelJob?.cancel()
                        activeCancelJob = null
                        activeInteractiveCommitJob?.cancel()
                        activeInteractiveCommitJob = null
                    }
                }

                fun cardLocalToOverlay(localPos: Offset): Offset {
                    val coords = cardBoxCoordsRef[0]?.takeIf { it.isAttached }
                    if (coords != null) {
                        return coords.localToRoot(localPos) - morphState.overlayOriginInRoot
                    }
                    val h = morphState.hullState
                    return Offset(
                        x = h.panelLeft + h.glassTranslationX + localPos.x,
                        y = h.panelTop + h.glassTranslationY + localPos.y,
                    )
                }

                fun isContentScrolledToTop(): Boolean = if (morphState.isGridMode) {
                    modalGridState.firstVisibleItemIndex == 0 && modalGridState.firstVisibleItemScrollOffset == 0
                } else {
                    modalListState.firstVisibleItemIndex == 0 && modalListState.firstVisibleItemScrollOffset == 0
                }

                // 144Hz tracking-spring loop while interactively holding the floating Series card
                LaunchedEffect(morphState.activeDragGesture) {
                    if (morphState.activeDragGesture == null) return@LaunchedEffect
                    var lastNanos = 0L
                    while (morphState.activeDragGesture != null) {
                        withFrameNanos { frameNanos ->
                            val dt = if (lastNanos == 0L) 0.008f else ((frameNanos - lastNanos) * 1e-9f)
                            lastNanos = frameNanos
                            val gesture = morphState.activeDragGesture ?: return@withFrameNanos
                            horizontalChase.step(dt)
                            val srcCorner = morphState.sourceCornerDp()
                            val dstCorner = morphState.targetCornerDp()
                            val (nextFrame, nextProg) = when (gesture) {
                                Ios26DismissGesture.Pan -> ios26PanDismissedFrame(
                                    restingRect = restingDragRect,
                                    restingProgress = restingDragProgress,
                                    travelPx = dragTravelPx,
                                    horizontalOffsetPx = horizontalChase.value,
                                    anchor = dragAnchorOverlay,
                                    sourceCornerDp = srcCorner,
                                    modalCornerDp = dstCorner,
                                )
                                Ios26DismissGesture.BackSwipe -> ios26BackSwipeDismissedFrame(
                                    restingRect = restingDragRect,
                                    restingProgress = restingDragProgress,
                                    travelPx = dragTravelPx,
                                    horizontalTrackedPx = horizontalChase.value,
                                    verticalDeltaPx = dragVerticalDeltaPx,
                                    anchor = dragAnchorOverlay,
                                    sourceCornerDp = srcCorner,
                                    modalCornerDp = dstCorner,
                                )
                            }
                            morphState.liveDragFrame = nextFrame
                            morphState.liveDragProgress = nextProg
                            morphState.dragChaseTick += 1
                        }
                    }
                }

                fun beginInteractiveDrag(gesture: Ios26DismissGesture, anchorInOverlay: Offset) {
                    if (!latestDismissGesturesEnabled || morphState.pendingInteractiveCommit) return
                    activeCancelJob?.cancel()
                    activeCancelJob = null
                    activeInteractiveCommitJob?.cancel()
                    activeInteractiveCommitJob = null
                    val h = morphState.hullState
                    val restRect = morphState.currentModalFrameRef[0]?.rect?.takeIf { !it.isEmpty }
                        ?: Rect(h.panelLeft, h.panelTop, h.panelLeft + h.panelW, h.panelTop + h.panelH)
                            .takeIf { it.width >= 16f && it.height >= 16f }
                        ?: return
                    val curProg = morphState.currentEffectiveDepth().coerceAtLeast(0.05f)
                    morphState.settledOpenState.value = false
                    morphState.activeDeparture = null
                    restingDragRect = restRect
                    restingDragProgress = curProg
                    dragAnchorOverlay = anchorInOverlay
                    dragOriginHorizontalX = anchorInOverlay.x
                    dragTravelPx = 0f
                    dragVerticalDeltaPx = 0f
                    horizontalChase.snapTo(0f)
                    morphState.activeDragGesture = gesture
                }

                fun updateInteractivePanDelta(deltaY: Float, pointerOverlay: Offset) {
                    if (morphState.activeDragGesture != Ios26DismissGesture.Pan) return
                    dragTravelPx = (dragTravelPx + deltaY).coerceAtLeast(0f)
                    if (dragTravelPx > 0f) {
                        horizontalChase.target = ios26CrossAxisOffset(
                            pointerOverlay.x - dragOriginHorizontalX,
                            restingDragRect.width,
                        )
                    } else {
                        dragOriginHorizontalX = pointerOverlay.x
                        horizontalChase.target = 0f
                    }
                    val (nextFrame, nextProg) = ios26PanDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalOffsetPx = horizontalChase.value,
                        anchor = dragAnchorOverlay,
                        sourceCornerDp = morphState.sourceCornerDp(),
                        modalCornerDp = morphState.targetCornerDp(),
                    )
                    morphState.liveDragFrame = nextFrame
                    morphState.liveDragProgress = nextProg
                    morphState.dragChaseTick += 1
                }

                fun updateInteractiveBackSwipe(pointerOverlay: Offset) {
                    if (morphState.activeDragGesture != Ios26DismissGesture.BackSwipe) return
                    dragTravelPx = (pointerOverlay.x - dragAnchorOverlay.x).coerceAtLeast(0f)
                    dragVerticalDeltaPx = pointerOverlay.y - dragAnchorOverlay.y
                    horizontalChase.target = pointerOverlay.x - dragOriginHorizontalX
                    val (nextFrame, nextProg) = ios26BackSwipeDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalTrackedPx = horizontalChase.value,
                        verticalDeltaPx = dragVerticalDeltaPx,
                        anchor = dragAnchorOverlay,
                        sourceCornerDp = morphState.sourceCornerDp(),
                        modalCornerDp = morphState.targetCornerDp(),
                    )
                    morphState.liveDragFrame = nextFrame
                    morphState.liveDragProgress = nextProg
                    morphState.dragChaseTick += 1
                }

                fun endInteractiveDrag(velocityOverlay: Offset) {
                    val gesture = morphState.activeDragGesture ?: return
                    morphState.activeDragGesture = null
                    val heldFrame = morphState.liveDragFrame ?: morphState.currentModalFrameRef[0] ?: run {
                        morphState.liveDragFrame = null
                        return
                    }
                    val heldProgress = morphState.liveDragProgress.coerceIn(0.02f, 1f)
                    val commit = when (gesture) {
                        Ios26DismissGesture.Pan -> ios26ShouldCommitPan(
                            travelPx = dragTravelPx,
                            velocityYPxPerSec = velocityOverlay.y,
                            cardHeightPx = restingDragRect.height,
                        )
                        Ios26DismissGesture.BackSwipe -> ios26ShouldCommitBackSwipe(
                            travelPx = dragTravelPx,
                            velocityXPxPerSec = velocityOverlay.x,
                            cardWidthPx = restingDragRect.width,
                        )
                    }
                    val releaseCarryVel = when (gesture) {
                        Ios26DismissGesture.Pan -> Offset(
                            x = horizontalChase.velocity.coerceIn(-1800f, 1800f),
                            y = velocityOverlay.y.coerceIn(-1200f, 2200f),
                        )
                        Ios26DismissGesture.BackSwipe -> Offset(
                            x = horizontalChase.velocity.coerceIn(-1200f, 2400f),
                            y = (ios26CrossAxisSlope(dragVerticalDeltaPx, restingDragRect.width) * velocityOverlay.y)
                                .coerceIn(-1400f, 1400f),
                        )
                    }
                    val departure = Ios26ZoomDeparture(
                        frame = heldFrame,
                        progress = heldProgress,
                        toSource = commit,
                        velocityPxPerSec = releaseCarryVel,
                    )
                    morphState.liveDragFrame = null
                    morphState.activeDeparture = departure

                    if (commit) {
                        morphState.activeDepartureHeroFrame = morphState.computeInteractiveReleasedHeroFrame(heldFrame)
                        morphState.pendingInteractiveCommit = true
                        morphState.isOpeningFlight = false
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        // Drop open state immediately so scrim detaches and users can interrupt landing
                        // by tapping the same or an adjacent Shelf series with 0ms cooldown.
                        activeSeriesBlockKeyState.value = null
                        val h = morphState.hullState
                        val srcW = h.originW.coerceAtLeast(1f)
                        val tgtW = h.panelW.coerceAtLeast(1f)
                        val remainingScale = ((heldFrame.rect.width - srcW) / tgtW).coerceAtLeast(0.05f)
                        val speedWidthsPerSec = when (gesture) {
                            Ios26DismissGesture.Pan -> 0f
                            Ios26DismissGesture.BackSwipe ->
                                (velocityOverlay.x.coerceAtLeast(0f) / restingDragRect.width.coerceAtLeast(1f))
                        }
                        val rate = when (gesture) {
                            Ios26DismissGesture.Pan -> 0f
                            Ios26DismissGesture.BackSwipe ->
                                Ios26ZoomSpec.SCALE_GAIN * velocityOverlay.x.coerceAtLeast(0f) /
                                    restingDragRect.width.coerceAtLeast(1f)
                        }
                        val commitSeed = ios26CommitVelocity(rate = rate, remainingScale = remainingScale)
                        activeInteractiveCommitJob?.cancel()
                        activeInteractiveCommitJob = dragScope.launch(start = CoroutineStart.UNDISPATCHED) {
                            morphState.departureProgress.snapTo(0f)
                            morphState.carryX.snapTo(0f)
                            morphState.carryY.snapTo(0f)
                            val carryJobX = launch {
                                if (abs(releaseCarryVel.x) > 12f) {
                                    morphState.carryX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                                        initialVelocity = releaseCarryVel.x,
                                    )
                                }
                            }
                            val carryJobY = launch {
                                if (abs(releaseCarryVel.y) > 12f) {
                                    morphState.carryY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                                        initialVelocity = releaseCarryVel.y,
                                    )
                                }
                            }
                            morphState.departureProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = Ios26ZoomSpec.landingSpringSpec(speedWidthsPerSec),
                                initialVelocity = commitSeed,
                            )
                            carryJobX.cancel()
                            carryJobY.cancel()
                            morphState.flightProgress.snapTo(0f)
                            morphState.departureProgress.snapTo(0f)
                            morphState.carryX.snapTo(0f)
                            morphState.carryY.snapTo(0f)
                            if (activeSeriesBlockKeyState.value == null &&
                                retainedSeriesBlockState.value?.key == drawerBlock.key
                            ) {
                                Snapshot.withMutableSnapshot {
                                    morphState.activeDeparture = null
                                    morphState.activeDepartureHeroFrame = null
                                    morphState.liveDragFrame = null
                                    morphState.activeDragGesture = null
                                    morphState.settledOpenState.value = false
                                    morphState.pendingInteractiveCommit = false
                                    dismissedDuringReaderCloseState.value = false
                                    if (!resolvedIsReaderOverlayActiveState.value) {
                                        seriesLiveState.dismissedByDoubleBack = false
                                        seriesLiveState.activeLeadBook = null
                                    }
                                    activeSeriesBoundsT.floatValue = 0f
                                    activeSeriesSlotAlpha.floatValue = 1f
                                    seriesLiveState.boundsT = 0f
                                    seriesLiveState.contentAlpha = 0f
                                    seriesLiveState.collapsedToGrid = true
                                    sharedTopChromeHost?.tab1SeriesModalDepthState?.floatValue = 0f
                                    seriesTileCoverCoords.clear()
                                    onClearSeriesOriginRect()
                                    retainedSeriesBlockState.value = null
                                }
                            }
                        }
                    } else {
                        activeCancelJob?.cancel()
                        activeCancelJob = dragScope.launch(start = CoroutineStart.UNDISPATCHED) {
                            morphState.departureProgress.snapTo(0f)
                            morphState.departureProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = Ios26ZoomSpec.returnSpringSpec(),
                            )
                            morphState.activeDeparture = null
                            morphState.activeDepartureHeroFrame = null
                            morphState.flightProgress.snapTo(1f)
                            if (morphState.isSeriesOpen &&
                                morphState.activeDragGesture == null &&
                                morphState.liveDragFrame == null &&
                                morphState.activeDeparture == null
                            ) {
                                morphState.settledOpenState.value = true
                            }
                        }
                    }
                }

                val dismissNestedScroll = remember(seriesSessionKey, modalGridState, modalListState) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (source != NestedScrollSource.UserInput) return Offset.Zero
                            if (morphState.activeDragGesture == Ios26DismissGesture.Pan &&
                                available.y < 0f &&
                                dragTravelPx > 0f
                            ) {
                                val scale = currentRenderScaleRef[0].coerceAtLeast(0.20f)
                                val consumedLocalY = available.y.coerceAtLeast(-dragTravelPx / scale)
                                updateInteractivePanDelta(
                                    consumedLocalY * scale,
                                    passivePointerOverlayRef[0],
                                )
                                return Offset(0f, consumedLocalY)
                            }
                            return Offset.Zero
                        }

                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource,
                        ): Offset {
                            if (source != NestedScrollSource.UserInput) return Offset.Zero
                            if (latestDismissGesturesEnabled && available.y > 0f && isContentScrolledToTop()) {
                                val overlayDy = available.y * currentRenderScaleRef[0]
                                if (morphState.activeDragGesture == null) {
                                    beginInteractiveDrag(Ios26DismissGesture.Pan, passivePointerOverlayRef[0])
                                }
                                if (morphState.activeDragGesture == Ios26DismissGesture.Pan) {
                                    updateInteractivePanDelta(overlayDy, passivePointerOverlayRef[0])
                                    return Offset(0f, available.y)
                                }
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (morphState.activeDragGesture == Ios26DismissGesture.Pan) {
                                val passiveVel = runCatching { passiveVelocityTracker.calculateVelocity() }
                                    .getOrDefault(Velocity.Zero)
                                val vy = if (abs(passiveVel.y) > 1f) {
                                    passiveVel.y
                                } else {
                                    available.y * currentRenderScaleRef[0]
                                }
                                endInteractiveDrag(Offset(passiveVel.x, vy))
                                return available
                            }
                            return Velocity.Zero
                        }
                    }
                }

                // Shared dimming scrim + bottom chrome vignette: drawn BOTH over the sharp Bookshelf
                // stage AND inside `LiquidGlassContactGroup` so resting glass orbs & opening/closing
                // popovers sample the exact same pixel luminance at every card height (0 handoff snap).
                val baseDimmingScrimAlpha = if (isLightTheme) {
                    Ios26ZoomSpec.DIMMING_LIGHT_ALPHA
                } else {
                    Ios26ZoomSpec.DIMMING_DARK_ALPHA
                }
                val bottomChromeVignetteSpec = remember(isLightTheme) {
                    com.squartor.reader.ui.glass.LiquidGlassBackdropVignette(
                        startFraction = 0.60f,
                        midFraction = 0.78f,
                        midAlpha = if (isLightTheme) 0.20f else 0.14f,
                        endAlpha = if (isLightTheme) 0.42f else 0.30f,
                    )
                }
                val bottomChromeVignetteBrush = remember(bottomChromeVignetteSpec) {
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        bottomChromeVignetteSpec.startFraction to Color.Transparent,
                        bottomChromeVignetteSpec.midFraction to Color.Black.copy(alpha = bottomChromeVignetteSpec.midAlpha),
                        1.00f to Color.Black.copy(alpha = bottomChromeVignetteSpec.endAlpha),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Elevate strictly above MainBottomNavigationDockSlot (66f) alongside
                        // StatsAnnotationsZoomModal (68f) while staying below VitroPopoverOverlayHost (69f),
                        // Dialogs/Rename sheet (69.5f), and Hero Reader (70f).
                        .zIndex(67.5f)
                        .onPlaced { coords ->
                            seriesModalOverlayCoordsRef[0] = coords
                            val pos = coords.positionInRoot()
                            seriesModalOriginInRootRef[0] = pos
                            if (pos != morphState.overlayOriginInRoot) {
                                morphState.overlayOriginInRoot = pos
                            }
                        }
                        .drawWithContent {
                            val bakeRev = subModalUiState.backdropBakeRevisionState.intValue
                            val orbHiddenMask =
                                (if (subModalUiState.headerMoreOrbAlpha() < 0.05f) 1 else 0) or
                                    (if (subModalUiState.volumeContextOrbAlpha() < 0.05f) 2 else 0)
                            val outerBakeVer = outerPreBlurredHolder?.bakeVersion ?: -1L
                            val captureActive = subModalUiState.isDialogBackdropActive() &&
                                activeScreenBackdrop != null &&
                                seriesDialogCompositeBackdrop != null &&
                                outerShelfBackdropLayer != null
                            val forceFreshBake = captureActive && (
                                !lastSeriesDialogCaptureActiveRef[0] ||
                                    lastSeriesDialogBakeRevRef[0] != bakeRev ||
                                    lastSeriesDialogOrbHiddenMaskRef[0] != orbHiddenMask ||
                                    lastSeriesDialogOuterBakeVerRef[0] != outerBakeVer
                                )
                            lastSeriesDialogCaptureActiveRef[0] = captureActive
                            lastSeriesDialogBakeRevRef[0] = bakeRev
                            lastSeriesDialogOrbHiddenMaskRef[0] = orbHiddenMask
                            lastSeriesDialogOuterBakeVerRef[0] = outerBakeVer
                            if (captureActive) {
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                val sizeChanged = lastSeriesDialogSizeRef[0] != wPx || lastSeriesDialogSizeRef[1] != hPx
                                val needsCompositeRecord = forceFreshBake ||
                                    sizeChanged ||
                                    (useSeriesPreBlur && !seriesDialogPreBlur.hasBaked)
                                if (wPx > 1 && hPx > 1 && needsCompositeRecord) {
                                    lastSeriesDialogSizeRef[0] = wPx
                                    lastSeriesDialogSizeRef[1] = hPx
                                    seriesModalCaptureLayer.record(size = IntSize(wPx, hPx)) {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(seriesModalCaptureLayer)
                                    val modalCoords = seriesModalOverlayCoordsRef[0]?.takeIf { it.isAttached }
                                    val outerCoords = readAttachedVitroBackdropCoordinates(activeScreenBackdrop)
                                    val relOuter = if (modalCoords != null && outerCoords != null) {
                                        runCatching { outerCoords.localPositionOf(modalCoords, Offset.Zero) }
                                            .getOrNull()
                                            ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                                            ?: seriesModalOriginInRootRef[0]
                                    } else {
                                        seriesModalOriginInRootRef[0]
                                    }
                                    val dx = relOuter.x
                                    val dy = relOuter.y
                                    val preBlurredOuter = outerPreBlurredHolder?.takeIf {
                                        it.hasBaked && it.isFullFrameBaked
                                    }
                                    val useScaledComposite = useSeriesPreBlur && seriesDialogPreBlur.backdrop != null
                                    val compW = if (useScaledComposite) (wPx * 0.5f).roundToInt().coerceAtLeast(2) else wPx
                                    val compH = if (useScaledComposite) (hPx * 0.5f).roundToInt().coerceAtLeast(2) else hPx
                                    val compSx = compW.toFloat() / wPx.toFloat()
                                    val compSy = compH.toFloat() / hPx.toFloat()
                                    seriesDialogCompositeLayer.record(size = IntSize(compW, compH)) {
                                        withTransform({
                                            if (useScaledComposite) {
                                                scale(scaleX = compSx, scaleY = compSy, pivot = Offset.Zero)
                                            }
                                        }) {
                                            translate(left = -dx, top = -dy) {
                                                val directBmp = preBlurredOuter?.directImageBitmap
                                                val directSz = preBlurredOuter?.directImageSize ?: IntSize.Zero
                                                if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                                    drawImage(
                                                        image = directBmp,
                                                        dstSize = directSz,
                                                        filterQuality = FilterQuality.Low,
                                                    )
                                                } else if (preBlurredOuter != null) {
                                                    drawLayer(preBlurredOuter.outputLayer)
                                                } else {
                                                    drawLayer(outerShelfBackdropLayer)
                                                }
                                            }
                                            drawLayer(seriesModalCaptureLayer)
                                        }
                                    }
                                    if (modalCoords != null) {
                                        writeAttachedVitroBackdropCoordinates(seriesDialogCompositeBackdrop, modalCoords)
                                    } else {
                                        syncVitroBackdropCoordinates(
                                            from = activeScreenBackdrop,
                                            to = seriesDialogCompositeBackdrop,
                                        )
                                    }
                                    if (useScaledComposite) {
                                        val resolvedCoords = modalCoords ?: readAttachedVitroBackdropCoordinates(activeScreenBackdrop)
                                        // `outerShelfBackdropLayer` is already 1x pre-blurred (`rootPreBlur`);
                                        // copying the 0.5x composite layer directly avoids 2x double-blurring the
                                        // anchor orb zone AND cuts Frame-0 composite FBO fillrate by 4x while
                                        // staying 2x sharper than rootPreBlur (0.25x) & thickDsLayer (0.25x)!
                                        seriesDialogPreBlur.copyDirectFromScaledLayer(
                                            drawScope = this,
                                            sourceLayer = seriesDialogCompositeLayer,
                                            sourceScaleX = compSx,
                                            sourceScaleY = compSy,
                                            sourceCoords = resolvedCoords,
                                            minBakeIntervalMs = if (forceFreshBake) 0L else 32L,
                                        )
                                    }
                                } else {
                                    drawContent()
                                }
                            } else {
                                lastSeriesDialogSizeRef[0] = -1
                                lastSeriesDialogSizeRef[1] = -1
                                drawContent()
                            }
                        },
                ) {
                    // Clean iOS 26 dimming scrim + soft bottom vignette over the sharp unblurred
                    // Bookshelf so the floating white title & dark-stage Liquid Glass orbs never
                    // fight competing background cover captions (zero per-frame Brush allocation).
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val progress = morphState.ensureHullUpdatedForCurrentFrame()
                                val scrimAlpha = baseDimmingScrimAlpha * progress
                                if (scrimAlpha > 0.002f) {
                                    drawRect(Color.Black.copy(alpha = scrimAlpha))
                                    drawRect(brush = bottomChromeVignetteBrush, alpha = progress)
                                }
                            }
                            .then(
                                if (isSeriesOpen && morphState.activeDragGesture == null) {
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
                    val safeBottomInsetPx = with(density) { (bottomInset + 16.dp).toPx() }
                    val maxWidthPx = with(density) { 412.dp.roundToPx() }
                    val maxHeightPx = with(density) { maxCardHeight.roundToPx() }
                    val minHeightPx = with(density) { 200.dp.roundToPx() }
                    val fallbackCoverWPx = with(density) { 104.dp.toPx() }

                    Layout(
                        modifier = Modifier.fillMaxSize(),
                        content = {
                            // [child 0] Elevated floating-card outer shadow (`ios26ShadowFade` smoothly clears on last 10%)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        val hullState = morphState.hullState
                                        val progress = morphState.ensureHullUpdatedForCurrentFrame()
                                        val cardShadowFade = if (hullState.oneShotLeadActive) {
                                            (hullState.shadowFade * hullState.detailAlpha).coerceIn(0f, 1f)
                                        } else {
                                            hullState.shadowFade
                                        }
                                        val shadowAlpha = (if (isLightTheme) 0.22f else 0.48f) * cardShadowFade
                                        if (shadowAlpha > 0.003f) {
                                            val osX = hullState.overshootScaleX
                                            val osY = hullState.overshootScaleY
                                            val visW = (hullState.width * osX).coerceAtLeast(1f)
                                            val visH = (hullState.height * osY).coerceAtLeast(1f)
                                            val visCx = (hullState.left + hullState.right) * 0.5f + hullState.overshootOffsetX
                                            val visCy = (hullState.top + hullState.bottom) * 0.5f + hullState.overshootOffsetY
                                            val spreadPx = (14f + 8f * progress).dp.toPx()
                                            PrebakedOuterShadow.draw(
                                                scope = this,
                                                left = visCx - visW * 0.5f,
                                                top = visCy - visH * 0.5f,
                                                width = visW,
                                                height = visH,
                                                spreadPx = spreadPx,
                                                tint = Color(0xFF060810),
                                                alpha = shadowAlpha,
                                                cornerRadiusPx = hullState.cornerPx * minOf(osX, osY),
                                            )
                                        }
                                    },
                            )

                            // [child 1] Zero-FBO Resting Stack Back-Cards + Resting Lead Cover Shadow
                            SeriesHullRimAndFlyingCoversLayer(
                                drawerBlock = drawerBlock,
                                morphState = morphState,
                                palette = palette,
                                resolvedIsFromCompactList = resolvedIsFromCompactList,
                                isSeriesOpen = isSeriesOpen,
                                dismissedDuringReaderCloseState = dismissedDuringReaderCloseState,
                                resolvedIsReaderOverlayActiveState = resolvedIsReaderOverlayActiveState,
                            )

                            // [child 2] Unified Solid Editorial Floating Card (`#FFFFFF` Light / `#1C1C1E` Dark):
                            // Measured ONCE at fixed target `(panelW, panelH)` so LazyVerticalGrid never remeasures
                            // during 144Hz flight; GPU `graphicsLayer` drives iOS 26 push/pop aspect lead-lag,
                            // landing overshoot, interactive grab-point drag, and crisp cover <-> panel cross-fade.
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 200.dp)
                                    .graphicsLayer {
                                        val hullState = morphState.hullState
                                        val boundsT = morphState.ensureHullUpdatedForCurrentFrame()
                                        if (!isSeriesOpen &&
                                            hullState.detailAlpha <= 0.004f &&
                                            (hullState.oneShotLeadActive || hullState.sourceAlpha <= 0.004f)
                                        ) {
                                            // Park invisible closing card offscreen so Shelf touches pass straight through.
                                            translationX = -100_000f
                                            translationY = 0f
                                            alpha = 0f
                                            return@graphicsLayer
                                        }
                                        alpha = if (hullState.oneShotLeadActive) {
                                            hullState.detailAlpha.coerceIn(0f, 1f)
                                        } else {
                                            1f
                                        }
                                        transformOrigin = TransformOrigin.Center
                                        val bScaleX = hullState.baseScaleX
                                        val bScaleY = hullState.baseScaleY
                                        scaleX = bScaleX * hullState.overshootScaleX
                                        scaleY = bScaleY * hullState.overshootScaleY
                                        translationX = hullState.glassTranslationX + hullState.overshootOffsetX
                                        translationY = hullState.glassTranslationY + hullState.overshootOffsetY
                                        clip = true
                                        val isFullPanel = morphState.isEffectivelySettledOpen || (
                                            hullState.width >= hullState.panelW - 0.25f &&
                                                hullState.height >= hullState.panelH - 0.25f &&
                                                boundsT >= 0.995f &&
                                                morphState.liveDragFrame == null &&
                                                morphState.activeDeparture == null
                                            )
                                        shape = if (isFullPanel) {
                                            settledCardShape
                                        } else {
                                            val localW = (hullState.width / bScaleX).coerceIn(1f, hullState.panelW.coerceAtLeast(1f))
                                            val localH = (hullState.height / bScaleY).coerceIn(1f, hullState.panelH.coerceAtLeast(1f))
                                            val localL = (hullState.panelW - localW) * 0.5f
                                            val localT = (hullState.panelH - localH) * 0.5f
                                            HullClipRectShape(
                                                localLeft = localL,
                                                localTop = localT,
                                                localRight = localL + localW,
                                                localBottom = localT + localH,
                                                cornerPx = hullState.cornerPx / minOf(bScaleX, bScaleY),
                                            )
                                        }
                                    }
                                    .onPlaced { coords ->
                                        cardBoxCoordsRef[0] = coords
                                    }
                                    .drawBehind {
                                        drawRect(cardSurfaceColor)
                                    }
                                    .drawWithContent {
                                        val hullState = morphState.hullState
                                        morphState.ensureHullUpdatedForCurrentFrame()
                                        val isSettledNow = morphState.isEffectivelySettledOpen
                                        if (!isSettledNow &&
                                            hullState.detailAlpha <= 0.004f &&
                                            hullState.sourceAlpha <= 0.004f &&
                                            !hullState.oneShotLeadActive
                                        ) {
                                            return@drawWithContent
                                        }

                                        drawContent()

                                        val bScaleX = hullState.baseScaleX
                                        val bScaleY = hullState.baseScaleY
                                        val localW = if (isSettledNow) {
                                            size.width
                                        } else {
                                            (hullState.width / bScaleX).coerceIn(1f, size.width.coerceAtLeast(1f))
                                        }
                                        val localH = if (isSettledNow) {
                                            size.height
                                        } else {
                                            (hullState.height / bScaleY).coerceIn(1f, size.height.coerceAtLeast(1f))
                                        }
                                        val localL = (size.width - localW) * 0.5f
                                        val localT = (size.height - localH) * 0.5f
                                        val localCornerPx = if (isSettledNow) {
                                            Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP.dp.toPx()
                                        } else {
                                            (hullState.cornerPx / minOf(bScaleX, bScaleY))
                                                .coerceIn(0f, minOf(localW, localH) * 0.5f)
                                        }

                                        // Coverless fallback only (books with covers fly 100% solid one-shot in [child 3])
                                        val srcAlpha = hullState.sourceAlpha.coerceIn(0f, 1f)
                                        val checkHeroOwned = dismissedDuringReaderCloseState.value ||
                                            resolvedIsReaderOverlayActiveState.value
                                        val leadOwnedByHero = checkHeroOwned &&
                                            leadBook != null &&
                                            heroSlotAlpha(leadBook.id) <= 0.01f
                                        if (!hullState.oneShotLeadActive &&
                                            !isSettledNow &&
                                            !leadOwnedByHero &&
                                            srcAlpha > 0.003f &&
                                            leadBook != null &&
                                            leadThumb == null
                                        ) {
                                            drawRect(
                                                color = coverFallbackBg.copy(alpha = srcAlpha),
                                                topLeft = Offset(localL, localT),
                                                size = Size(localW, localH),
                                            )
                                        }

                                        // Crisp 0.5dp neutral editorial card hairline border
                                        val detailA = if (isSettledNow) {
                                            1f
                                        } else {
                                            hullState.detailAlpha.coerceIn(0f, 1f)
                                        }
                                        if (detailA > 0.01f && localW > 4f && localH > 4f) {
                                            val inset = cardHairlineStrokePx * 0.5f
                                            drawRoundRect(
                                                color = cardHairlineColor.copy(alpha = cardHairlineColor.alpha * detailA),
                                                topLeft = Offset(localL + inset, localT + inset),
                                                size = Size(
                                                    (localW - cardHairlineStrokePx).coerceAtLeast(1f),
                                                    (localH - cardHairlineStrokePx).coerceAtLeast(1f),
                                                ),
                                                cornerRadius = CornerRadius(localCornerPx, localCornerPx),
                                                style = cardHairlineStroke,
                                            )
                                        }
                                    }
                                    // Detach ALL pointer/click modifiers immediately when closing (!isSeriesOpen)
                                    // so rapid taps on underlying Shelf tiles pass straight through with 0ms cooldown.
                                    .then(
                                        if (dismissGesturesEnabled) {
                                            Modifier
                                                .pointerInput(seriesSessionKey, dismissGesturesEnabled) {
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(
                                                            requireUnconsumed = false,
                                                            pass = PointerEventPass.Initial,
                                                        )
                                                        val downOverlay = cardLocalToOverlay(down.position)
                                                        passivePointerOverlayRef[0] = downOverlay
                                                        passiveVelocityTracker.resetTracking()
                                                        passiveVelocityTracker.addPosition(
                                                            down.uptimeMillis,
                                                            downOverlay,
                                                        )
                                                        while (true) {
                                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                                ?: event.changes.firstOrNull()
                                                            if (change == null || !change.pressed) {
                                                                if (morphState.activeDragGesture == Ios26DismissGesture.Pan) {
                                                                    val vel = runCatching {
                                                                        passiveVelocityTracker.calculateVelocity()
                                                                    }.getOrDefault(Velocity.Zero)
                                                                    endInteractiveDrag(Offset(vel.x, vel.y))
                                                                }
                                                                break
                                                            }
                                                            val curOverlay = cardLocalToOverlay(change.position)
                                                            passivePointerOverlayRef[0] = curOverlay
                                                            passiveVelocityTracker.addPosition(
                                                                change.uptimeMillis,
                                                                curOverlay,
                                                            )
                                                            if (morphState.activeDragGesture == Ios26DismissGesture.Pan) {
                                                                horizontalChase.target = ios26CrossAxisOffset(
                                                                    curOverlay.x - dragOriginHorizontalX,
                                                                    restingDragRect.width,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                .pointerInput(
                                                    seriesSessionKey,
                                                    dismissGesturesEnabled,
                                                    touchSlop,
                                                    floatingTopClearanceDp,
                                                ) {
                                                    val edgeReservePx = SYSTEM_EDGE_RESERVE_DP.dp.toPx()
                                                    val headerHitPx = 32.dp.toPx()
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                        val startOverlay = cardLocalToOverlay(down.position)
                                                        val overlayW = morphState.hullState.overlayW
                                                        val inSystemEdge = startOverlay.x < edgeReservePx ||
                                                            startOverlay.x > (overlayW - edgeReservePx)
                                                        val startedInHeader = down.position.y <= headerHitPx
                                                        val tracker = VelocityTracker()
                                                        tracker.addPosition(down.uptimeMillis, startOverlay)
                                                        var prevOverlayY = startOverlay.y
                                                        var accX = 0f
                                                        var accY = 0f
                                                        var lockedGesture: Ios26DismissGesture? = null
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                            if (change == null || !change.pressed) {
                                                                if (lockedGesture != null) {
                                                                    val vel = runCatching {
                                                                        tracker.calculateVelocity()
                                                                    }.getOrDefault(Velocity.Zero)
                                                                    endInteractiveDrag(Offset(vel.x, vel.y))
                                                                }
                                                                break
                                                            }
                                                            val deltaLocal = change.positionChange()
                                                            val curOverlay = cardLocalToOverlay(change.position)
                                                            val overlayDy = curOverlay.y - prevOverlayY
                                                            prevOverlayY = curOverlay.y
                                                            tracker.addPosition(change.uptimeMillis, curOverlay)
                                                            if (lockedGesture == null) {
                                                                if (change.isConsumed || morphState.activeDragGesture != null) {
                                                                    continue
                                                                }
                                                                accX += deltaLocal.x
                                                                accY += deltaLocal.y
                                                                if (!inSystemEdge &&
                                                                    accX > touchSlop &&
                                                                    accX > abs(accY) * 1.15f
                                                                ) {
                                                                    lockedGesture = Ios26DismissGesture.BackSwipe
                                                                    beginInteractiveDrag(
                                                                        Ios26DismissGesture.BackSwipe,
                                                                        startOverlay,
                                                                    )
                                                                    change.consume()
                                                                    updateInteractiveBackSwipe(curOverlay)
                                                                } else if (accY > touchSlop &&
                                                                    accY >= abs(accX) &&
                                                                    (startedInHeader || isContentScrolledToTop())
                                                                ) {
                                                                    lockedGesture = Ios26DismissGesture.Pan
                                                                    beginInteractiveDrag(
                                                                        Ios26DismissGesture.Pan,
                                                                        startOverlay,
                                                                    )
                                                                    change.consume()
                                                                    updateInteractivePanDelta(
                                                                        accY - touchSlop,
                                                                        curOverlay,
                                                                    )
                                                                }
                                                            } else {
                                                                change.consume()
                                                                when (lockedGesture) {
                                                                    Ios26DismissGesture.Pan ->
                                                                        updateInteractivePanDelta(
                                                                            overlayDy,
                                                                            curOverlay,
                                                                        )
                                                                    Ios26DismissGesture.BackSwipe ->
                                                                        updateInteractiveBackSwipe(curOverlay)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                // Sibling background tap absorber behind content (blocks clicks from leaking to
                                // outer scrim without merging descendant volume row semantics in reorder mode).
                                if (isSeriesOpen) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clickable(
                                                interactionSource = cardInteraction,
                                                indication = null,
                                                onClick = {},
                                            ),
                                    )
                                }
                                // Inner Panel Content (mounted Frame 0, zero delay):
                                // Width-fitted from top-left `(localL, localT)` so the Header & 3-column Grid
                                // ALWAYS stay flush edge-to-edge across the morphing card with zero horizontal crop!
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 200.dp)
                                        .graphicsLayer {
                                            if (morphState.isEffectivelySettledOpen) {
                                                transformOrigin = TransformOrigin(0f, 0f)
                                                translationX = 0f
                                                translationY = 0f
                                                scaleX = 1f
                                                scaleY = 1f
                                                alpha = 1f
                                                currentRenderScaleRef[0] = 1f
                                                return@graphicsLayer
                                            }
                                            val hullState = morphState.hullState
                                            morphState.ensureHullUpdatedForCurrentFrame()
                                            val bScaleX = hullState.baseScaleX
                                            val bScaleY = hullState.baseScaleY
                                            val localW = (hullState.width / bScaleX).coerceIn(1f, hullState.panelW.coerceAtLeast(1f))
                                            val localH = (hullState.height / bScaleY).coerceIn(1f, hullState.panelH.coerceAtLeast(1f))
                                            val localL = (hullState.panelW - localW) * 0.5f
                                            val localT = (hullState.panelH - localH) * 0.5f
                                            val detailScale = (localW / hullState.panelW.coerceAtLeast(1f))
                                                .coerceIn(0.20f, 1.15f)
                                            currentRenderScaleRef[0] = detailScale
                                            transformOrigin = TransformOrigin(0f, 0f)
                                            translationX = localL
                                            translationY = localT
                                            scaleX = detailScale
                                            scaleY = detailScale
                                            // Outer [child 2] already modulates the entire card + contents by `detailAlpha`
                                            // when `oneShotLeadActive` is true; keep inner alpha = 1f to avoid `detailAlpha²`
                                            // premature cover fade leaving an empty white card shell behind.
                                            alpha = if (hullState.oneShotLeadActive) {
                                                1f
                                            } else {
                                                hullState.detailAlpha.coerceIn(0f, 1f)
                                            }
                                        },
                                ) {
                                    ShelfSeriesModalPanelContent(
                                        drawerBlock = drawerBlock,
                                        seriesSessionKey = seriesSessionKey,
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
                                        dismissNestedScroll = dismissNestedScroll,
                                        onRemoveFromSeries = onRemoveFromSeries,
                                        onLaunchBook = onLaunchBook,
                                    )
                                }
                            }

                            // [child 3] True One-Shot Hero Lead Cover Layer:
                            // Flies the exact same Shelf stack cover at alpha = 1f (0 crossfade, 0 swap!)
                            // directly into the enlarged top-left Bento Hero slot on open, and straight back
                            // into the Shelf stack with cushioned ~3.8% landing bounce on close!
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        val hullState = morphState.hullState
                                        morphState.ensureHullUpdatedForCurrentFrame()
                                        // Only suppress [child 3] when `leadBook` itself is owned by a
                                        // closing Reader Hero (`leadOwnedByHero`); closing the SeriesModal
                                        // while a sibling volume (e.g. Vol 4) finishes its Reader settle
                                        // tail must NEVER hide Vol 1 for 10 frames!
                                        val checkHeroOwned = dismissedDuringReaderCloseState.value ||
                                            resolvedIsReaderOverlayActiveState.value
                                        val leadOwnedByHero = checkHeroOwned &&
                                            leadBook != null &&
                                            heroSlotAlpha(leadBook.id) <= 0.01f
                                        val thumb = leadThumb
                                        val leadAlpha = hullState.leadAlpha.coerceIn(0f, 1f)
                                        if (!hullState.oneShotLeadActive ||
                                            leadOwnedByHero ||
                                            leadAlpha <= 0.003f ||
                                            thumb == null ||
                                            thumb.width <= 0 ||
                                            thumb.height <= 0
                                        ) {
                                            return@drawBehind
                                        }
                                        val osX = hullState.leadOvershootScaleX
                                        val osY = hullState.leadOvershootScaleY
                                        val visW = (hullState.leadWidth * osX).coerceAtLeast(4f)
                                        val visH = (hullState.leadHeight * osY).coerceAtLeast(4f)
                                        val visCx = (hullState.leadLeft + hullState.leadRight) * 0.5f +
                                            hullState.leadOvershootOffsetX
                                        val visCy = (hullState.leadTop + hullState.leadBottom) * 0.5f +
                                            hullState.leadOvershootOffsetY
                                        val visL = visCx - visW * 0.5f
                                        val visT = visCy - visH * 0.5f
                                        val visCorner = (hullState.leadCornerPx * minOf(osX, osY))
                                            .coerceIn(0f, minOf(visW, visH) * 0.5f)

                                        // Subtle centered hardcover shadow matching settled Bento Hero 1:1 (top = visT, 0 white lip),
                                        // smoothly dissolving across the lower flight band before resting Shelf shadow takes over.
                                        val inCardShadowAlpha = (if (isLightTheme) 0.10f else 0.24f) *
                                            zoomSmoothstep01(0.18f, 0.72f, hullState.progress) *
                                            hullState.detailAlpha.coerceIn(0f, 1f) *
                                            leadAlpha
                                        if (inCardShadowAlpha > 0.004f) {
                                            PrebakedOuterShadow.draw(
                                                scope = this,
                                                left = visL,
                                                top = visT,
                                                width = visW,
                                                height = visH,
                                                spreadPx = 7.5.dp.toPx(),
                                                tint = Color(0xFF0A0D18),
                                                alpha = inCardShadowAlpha,
                                                cornerRadiusPx = visCorner,
                                            )
                                        }

                                        oneShotLeadClipPath.rewind()
                                        oneShotLeadClipPath.addRoundRect(
                                            RoundRect(
                                                left = visL,
                                                top = visT,
                                                right = visL + visW,
                                                bottom = visT + visH,
                                                cornerRadius = CornerRadius(visCorner, visCorner),
                                            ),
                                        )
                                        clipPath(oneShotLeadClipPath) {
                                            val dstL = floor(visL).toInt()
                                            val dstT = floor(visT).toInt()
                                            val dstWInt = (ceil(visL + visW).toInt() - dstL).coerceAtLeast(1)
                                            val dstHInt = (ceil(visT + visH).toInt() - dstT).coerceAtLeast(1)
                                            val imgW = thumb.width.toFloat()
                                            val imgH = thumb.height.toFloat()
                                            val imgAspect = imgW / imgH
                                            val dstAspect = visW / visH.coerceAtLeast(1f)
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
                                                dstOffset = IntOffset(dstL, dstT),
                                                dstSize = IntSize(dstWInt, dstHInt),
                                                alpha = leadAlpha,
                                                filterQuality = FilterQuality.Medium,
                                            )
                                            val creaseW = spineCreaseMaxWPx.coerceAtMost(visW)
                                            if (creaseW > 0.5f) {
                                                drawImage(
                                                    image = spineCreaseBitmap,
                                                    dstOffset = IntOffset(dstL, dstT),
                                                    dstSize = IntSize(
                                                        creaseW.roundToInt().coerceAtLeast(1),
                                                        dstHInt,
                                                    ),
                                                    alpha = leadAlpha,
                                                )
                                            }
                                            val lb = leadBook
                                            if (lb != null && lb.isLocalFileFormat) {
                                                val activeTransfer = cloudTransferMapState?.value?.get(lb.id)
                                                if ((lb.isCloudOnly || activeTransfer != null) &&
                                                    visW >= 52.dp.toPx() &&
                                                    visH >= 70.dp.toPx()
                                                ) {
                                                    drawCloudBookCoverBadgeCanvas(
                                                        coverLeft = visL,
                                                        coverTop = visT,
                                                        coverWidth = visW,
                                                        coverHeight = visH,
                                                        isLight = isLightTheme,
                                                        palette = palette,
                                                        activeTransfer = activeTransfer,
                                                        downloadPainter = cloudDownloadPainter,
                                                        uploadPainter = cloudUploadPainter,
                                                        alpha = leadAlpha,
                                                    )
                                                }
                                            }
                                        }
                                        val bottomFadeTop = (size.height - shelfBottomFadeHeightPx).coerceAtLeast(0f)
                                        if (shelfBottomFadeHeightPx > 1f && (visT + visH) > bottomFadeTop) {
                                            val veilBlend = computeBottomBandLandingVeilBlend(
                                                progress = hullState.progress,
                                                closing = !isSeriesOpen || morphState.activeDeparture?.toSource == true,
                                            )
                                            if (veilBlend > 0.003f) {
                                                if (shelfBottomFadeBrushCache.brush == null ||
                                                    abs(shelfBottomFadeBrushCache.heightPx - size.height) > 0.5f
                                                ) {
                                                    shelfBottomFadeBrushCache.heightPx = size.height
                                                    shelfBottomFadeBrushCache.brush = Brush.verticalGradient(
                                                        colorStops = shelfBottomFadeStops,
                                                        startY = bottomFadeTop,
                                                        endY = size.height,
                                                    )
                                                }
                                                val fadeBrush = shelfBottomFadeBrushCache.brush
                                                if (fadeBrush != null) {
                                                    clipPath(oneShotLeadClipPath) {
                                                        drawRect(
                                                            brush = fadeBrush,
                                                            topLeft = Offset(visL, bottomFadeTop),
                                                            size = Size(visW, (size.height - bottomFadeTop).coerceAtLeast(0f)),
                                                            alpha = (veilBlend * leadAlpha).coerceIn(0f, 1f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                            )

                            // [child 4] Direction A iOS 26 Native Floating Folder Chrome:
                            // Strictly anchored in place below the pure book-box card (true iOS SpringBoard
                            // Folder decoupled chrome: calm in-place fade + micro-scale on open, crisp lead-out
                            // fade on close/interactive drag, 0 diagonal card chase, 0 AGSL refraction swim).
                            val resolveHeaderChromeAlpha: () -> Float = {
                                val p = morphState.ensureHullUpdatedForCurrentFrame().coerceIn(0f, 1f)
                                val isInteractiveHoldOrReturn = morphState.liveDragFrame != null ||
                                    (morphState.activeDeparture != null && morphState.activeDeparture?.toSource == false)
                                if (morphState.isEffectivelySettledOpen && !isInteractiveHoldOrReturn) {
                                    1f
                                } else {
                                    val u = when {
                                        isInteractiveHoldOrReturn -> ((p - 0.84f) / 0.16f).coerceIn(0f, 1f)
                                        !isSeriesOpen || morphState.activeDeparture?.toSource == true ->
                                            ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                                        else -> ((p - 0.38f) / 0.56f).coerceIn(0f, 1f)
                                    }
                                    u * u * (3f - 2f * u)
                                }
                            }
                            ShelfSeriesModalHeader(
                                drawerBlock = drawerBlock,
                                seriesSessionKey = seriesSessionKey,
                                isSeriesOpen = isSeriesOpen,
                                morphState = morphState,
                                reorderState = reorderState,
                                subModalUiState = subModalUiState,
                                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                                activeScreenBackdrop = activeScreenBackdrop,
                                backdropScrimAlpha = baseDimmingScrimAlpha,
                                backdropVignette = bottomChromeVignetteSpec,
                                chromeAlphaProvider = resolveHeaderChromeAlpha,
                                palette = palette,
                                accentOnGlass = accentOnGlass,
                                modifier = Modifier.graphicsLayer {
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    transformOrigin = TransformOrigin.Center
                                    val smooth = resolveHeaderChromeAlpha()
                                    if (!isSeriesOpen && smooth <= 0.004f) {
                                        alpha = 0f
                                        scaleX = 1f
                                        scaleY = 1f
                                        translationX = -100_000f
                                        translationY = 0f
                                        return@graphicsLayer
                                    }
                                    val s = 0.96f + 0.04f * smooth
                                    alpha = smooth
                                    scaleX = s
                                    scaleY = s
                                    translationX = 0f
                                    translationY = 0f
                                },
                            )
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

                        val headerPlaceable = measurables[4].measure(
                            Constraints(
                                minWidth = targetW,
                                maxWidth = targetW,
                                minHeight = 0,
                                maxHeight = (availH * 0.28f).roundToInt().coerceAtLeast(56),
                            ),
                        )
                        val headerGapPx = with(density) { 14.dp.toPx() }
                        val headerH = headerPlaceable.height.toFloat()
                        val availCardH = (availH - (headerH + headerGapPx).roundToInt())
                            .coerceAtLeast(min(minHeightPx, availH))
                        val cappedMaxH = min(maxHeightPx, availCardH).coerceAtLeast(min(minHeightPx, availCardH))

                        // Measure all layers ONCE at fixed target sizes (ZERO spring reads in Measure).
                        // While closing (!isSeriesOpen), lock card height to the last open panelH so the
                        // closing solid card stays bit-for-bit identical while LazyVerticalGrid is unmounted.
                        val lockedClosingHeightPx = if (!isSeriesOpen && morphState.hullState.panelH > 1f) {
                            morphState.hullState.panelH.roundToInt().coerceIn(min(minHeightPx, availCardH), cappedMaxH)
                        } else {
                            -1
                        }
                        val cardPlaceable = measurables[2].measure(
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
                        val endW = cardPlaceable.width.toFloat().coerceAtLeast(1f)
                        val endH = cardPlaceable.height.toFloat().coerceAtLeast(1f)
                        val shadowPlaceable = measurables[0].measure(
                            Constraints.fixed(overlayW, overlayH),
                        )
                        val stackUnderlayPlaceable = measurables[1].measure(
                            Constraints.fixed(overlayW, overlayH),
                        )
                        val oneShotLeadPlaceable = measurables[3].measure(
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
                        val endLeft = ((overlayWf - endW) * 0.5f)
                            .coerceIn(8f, (overlayWf - endW - 8f).coerceAtLeast(8f))
                        val totalGroupH = headerH + headerGapPx + endH
                        val groupTop = (usableCenterY - totalGroupH * 0.5f).coerceIn(
                            safeTopPx.coerceAtMost((overlayHf - totalGroupH - 8f).coerceAtLeast(8f)),
                            (safeBottom - totalGroupH).coerceAtLeast(safeTopPx),
                        )
                        val placedEndLeft = endLeft.roundToInt()
                        val placedEndTop = groupTop.roundToInt()
                        val placedHeaderTop = (groupTop + endH + headerGapPx).roundToInt()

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

                        // Zero spring reads in Measure or Placement: 100% Draw/GraphicsLayer-phase animation!
                        layout(overlayW, overlayH) {
                            shadowPlaceable.placeRelative(0, 0)
                            stackUnderlayPlaceable.placeRelative(0, 0)
                            headerPlaceable.placeRelative(placedEndLeft, placedHeaderTop)
                            cardPlaceable.placeRelative(placedEndLeft, placedEndTop)
                            oneShotLeadPlaceable.placeRelative(0, 0)
                        }
                    }
                }
            }
        }

        val parentPreBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val parentPreBlurredLayers = LocalPreBlurredVitroLayers.current
        val seriesPreBlurredBackdrops = remember(useSeriesPreBlur, seriesDialogPreBlur, parentPreBlurredBackdrops) {
            if (useSeriesPreBlur && seriesDialogPreBlur.backdrop != null) {
                parentPreBlurredBackdrops + seriesDialogPreBlur
            } else {
                parentPreBlurredBackdrops
            }
        }
        val seriesPreBlurredLayers = remember(useSeriesPreBlur, seriesDialogPreBlur, parentPreBlurredLayers) {
            if (useSeriesPreBlur && seriesDialogPreBlur.backdrop != null) {
                parentPreBlurredLayers + seriesDialogPreBlur.outputLayer
            } else {
                parentPreBlurredLayers
            }
        }
        val resolvedSeriesDialogBackdrop = if (useSeriesPreBlur && seriesDialogPreBlur.backdrop != null) {
            seriesDialogPreBlur.backdrop
        } else {
            seriesDialogCompositeBackdrop
        }
        CompositionLocalProvider(
            LocalPreBlurredVitroBackdrops provides seriesPreBlurredBackdrops,
            LocalPreBlurredVitroLayers provides seriesPreBlurredLayers,
        ) {
            ShelfSeriesSubModalsHost(
                subModalUiState = subModalUiState,
                retainedSeriesBlock = retainedSeriesBlock,
                isSeriesOpen = isSeriesOpen,
                seriesDrawerGridMode = seriesDrawerGridMode,
                onToggleGridMode = {
                    val next = !seriesDrawerGridMode
                    seriesDrawerGridMode = next
                    onPersistSeriesDrawerGridMode(next)
                },
                seriesDialogBackdropActive = seriesDialogBackdropActive,
                seriesDialogCompositeBackdrop = resolvedSeriesDialogBackdrop,
                activeScreenBackdrop = activeScreenBackdrop,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                palette = palette,
                onEditBook = onEditBook,
                onUpdateBookMeta = onUpdateBookMeta,
                onRestartReading = onRestartReading,
                onRestartReadingBooks = onRestartReadingBooks,
                onMarkBooksFinished = onMarkBooksFinished,
                onSetBooksShelved = onSetBooksShelved,
                onRemoveFromSeries = onRemoveFromSeries,
                onGroupSeries = onGroupSeries,
                onRenameSeriesInPlace = { newKey, newTitle ->
                    inPlaceRenamedKeyRef[0] = newKey
                    lastSeriesKeyRef[0] = newKey
                    val currentBlock = retainedSeriesBlockState.value
                    if (currentBlock != null) {
                        retainedSeriesBlockState.value = currentBlock.copy(
                            key = newKey,
                            title = newTitle,
                        )
                    }
                    seriesLiveState.lastSeriesKey = newKey
                    activeSeriesBlockKeyState.value = newKey
                },
            )
        }
    }
}

@Composable
private fun ShelfSeriesModalPanelContent(
    drawerBlock: ShelfBookBlock,
    seriesSessionKey: String = drawerBlock.key,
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
    dismissNestedScroll: NestedScrollConnection?,
    onRemoveFromSeries: (String) -> Unit,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
) {
    // Pure Book-Box inner content (floating title & glass orbs sit cleanly outside below the card;
    // in Batch Select mode, borderless opaque solid pills float cleanly over the bottom of the card).
    CompositionLocalProvider(
        LocalVitroBackdrop provides null,
        LocalGlassSurfaceDark provides !palette.isLight,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
                .onPlaced { coords ->
                    // Record INSIDE the parent `.graphicsLayer` so `panelCoords.localBoundingBoxOf(tileCoords)`
                    // always yields exact 1.0x unscaled resting rects even mid-pull-to-dismiss (0 double-scale!).
                    morphState.panelContentCoordsRef[0] = coords
                    seriesModalViewportCoords[0] = coords
                },
        ) {
            ShelfSeriesGridAndDragCanvas(
                drawerBlockKey = seriesSessionKey,
                drawerBlockTitle = drawerBlock.title,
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
                dismissNestedScroll = dismissNestedScroll,
                onLaunchBook = onLaunchBook,
            )
            ShelfSeriesManageBottomBar(
                visible = isSeriesOpen && subModalUiState.seriesManageModeState.value,
                workingBooks = reorderState.workingBooks,
                subModalUiState = subModalUiState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                palette = palette,
                onRemoveFromSeries = onRemoveFromSeries,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
