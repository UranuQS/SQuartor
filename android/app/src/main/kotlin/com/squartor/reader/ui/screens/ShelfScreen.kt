package com.squartor.reader.ui.screens

import android.os.Build
import android.util.LruCache
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.ios27JellyDragRebound
import com.squartor.reader.ui.glass.kyantLiquidGlassSurface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.ShelfMorphCoverAnchor
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesTopWaterfall
import com.squartor.reader.ui.glass.LocalSharedWaterfallKyantBackdrop
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalTabOvershootFractionState
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ShelfScreen(
    books: List<BookEntry>,
    recentImportArrival: com.squartor.reader.ui.state.BookImportArrival = com.squartor.reader.ui.state.BookImportArrival(),
    shelves: List<String>,
    palette: AppPalette,
    onOpenBook: (BookEntry) -> Unit,
    onImportFilesClick: () -> Unit,
    onImportFolderClick: () -> Unit,
    onDeleteBooks: (Set<String>) -> Unit,
    onMoveBooksToShelf: (Set<String>, String?) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
    onReorderSeriesBooks: (List<String>) -> Unit = {},
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit = {},
    onMarkBookFinished: (String) -> Unit = {},
    onUpdateBookMeta: (String, String, String, java.io.File?) -> Unit,
    onAddShelf: (String) -> Unit,
    onRenameShelf: (String, String) -> Unit = { _, _ -> },
    onDeleteShelf: (String) -> Unit,
    onActiveShelfChanged: (String?) -> Unit = {},
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onBatchStateChanged: (active: Boolean, allSelected: Boolean, hasSelection: Boolean, singleSelected: Boolean, deleteArmed: Boolean) -> Unit = { _, _, _, _, _ -> },
    onRegisterBatchActions: ((ShelfBatchActions?) -> Unit)? = null,
    onSeriesSheetOpenChanged: (Boolean) -> Unit = {},
    onSeriesSheetRenderedChanged: (Boolean) -> Unit = {},
    accelerateSeriesClose: Boolean = false,
    accelerateSeriesCloseState: State<Boolean>? = null,
    isReaderOverlayActive: Boolean = false,
    isReaderOverlayActiveState: State<Boolean>? = null,
    suspendChromeBlurState: State<Boolean>? = null,
    onRegisterSeriesDismiss: ((() -> Unit)?) -> Unit = {},
    externalSearchToken: Int = 0,
    externalCreateShelfToken: Int = 0,
    externalEnterBatchToken: Int = 0,
    isActive: Boolean = true,
    isActiveState: State<Boolean>? = null,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    sharedBackdrop: GlassBackdrop? = null,
    requireDockBackdrop: Boolean = false,
    requireDockBackdropState: State<Boolean>? = null,
    onRegisterBoundsResolver: (((String) -> Rect?) -> Unit)? = null,
    onRegisterClosingAlphaResolver: (((String) -> Float) -> Unit)? = null,
    onRegisterClipBoundsResolver: (((String) -> Rect?) -> Unit)? = null,
    onRegisterSeriesLeadBookResolver: (((String) -> BookEntry?) -> Unit)? = null,
    isBooksLoading: Boolean = false,
    onVisualStateChanged: () -> Unit = {},
    onTransitionRunningChanged: (Boolean) -> Unit = {},
    onGridModeChanged: (Boolean) -> Unit = {},
    onPersistViewMode: (String) -> Unit = {},
    onPersistBrowseMode: (String) -> Unit = {},
    seriesDrawerGridModeState: State<Boolean>? = null,
    onPersistSeriesDrawerGridMode: (Boolean) -> Unit = {},
) {
    val latestAccelerateSeriesCloseParam = rememberUpdatedState(accelerateSeriesClose)
    val resolvedAccelerateSeriesCloseState = remember(accelerateSeriesCloseState) {
        accelerateSeriesCloseState ?: latestAccelerateSeriesCloseParam
    }
    val latestIsReaderOverlayActiveParam = rememberUpdatedState(isReaderOverlayActive)
    val resolvedIsReaderOverlayActiveState = remember(isReaderOverlayActiveState) {
        isReaderOverlayActiveState ?: latestIsReaderOverlayActiveParam
    }
    val latestSuspendChromeBlurParam = rememberUpdatedState(false)
    val resolvedSuspendChromeBlurState = remember(suspendChromeBlurState) {
        suspendChromeBlurState ?: latestSuspendChromeBlurParam
    }
    val latestIsActiveParam = rememberUpdatedState(isActive)
    val resolvedIsActiveState = remember(isActiveState) {
        isActiveState ?: latestIsActiveParam
    }
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val latestRequireDockBackdropParam = rememberUpdatedState(requireDockBackdrop)
    val resolvedRequireDockBackdropState = remember(requireDockBackdropState) {
        requireDockBackdropState ?: latestRequireDockBackdropParam
    }
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val launchTracker = LocalBookLaunchTracker.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useRealtimeBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val rawScreenBackdrop = sharedBackdrop ?: rememberGlassBackdrop()
    val screenBackdrop = if (useRealtimeBackdrop) rawScreenBackdrop else null

    var selectedShelf by rememberSaveable { mutableStateOf(DEFAULT_SHELF_NAME) }
    var selectedTab by rememberSaveable { mutableStateOf("在读") }
    val observedLoadedBookIdsRef = remember { arrayOfNulls<Set<String>>(1) }
    LaunchedEffect(books, isBooksLoading) {
        if (isBooksLoading) return@LaunchedEffect
        val currentIds = books.mapTo(HashSet(books.size * 2)) { it.id }
        val prevIds = observedLoadedBookIdsRef[0]
        observedLoadedBookIdsRef[0] = currentIds
        if (prevIds != null && selectedTab == "在读" && currentIds.any { it !in prevIds }) {
            selectedTab = DEFAULT_SHELF_NAME
        }
    }
    var viewModeName by rememberSaveable { mutableStateOf(readingStyle.shelfViewMode) }
    LaunchedEffect(readingStyle.shelfViewMode) {
        if (ShelfViewMode.entries.any { it.name == readingStyle.shelfViewMode } &&
            viewModeName != readingStyle.shelfViewMode
        ) {
            viewModeName = readingStyle.shelfViewMode
        }
    }
    val viewMode = remember(viewModeName) {
        ShelfViewMode.entries.firstOrNull { it.name == viewModeName } ?: ShelfViewMode.Grid3
    }
    LaunchedEffect(viewMode) {
        onGridModeChanged(viewMode == ShelfViewMode.Grid3)
    }
    var browseModeName by rememberSaveable { mutableStateOf(readingStyle.shelfBrowseMode) }
    LaunchedEffect(readingStyle.shelfBrowseMode) {
        if (ShelfBrowseMode.entries.any { it.name == readingStyle.shelfBrowseMode } &&
            browseModeName != readingStyle.shelfBrowseMode
        ) {
            browseModeName = readingStyle.shelfBrowseMode
        }
    }
    val browseMode = remember(browseModeName) {
        ShelfBrowseMode.entries.firstOrNull { it.name == browseModeName } ?: ShelfBrowseMode.ContinuousScroll
    }
    var sortMode by rememberSaveable { mutableStateOf(ShelfSortMode.Recent) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedBookIds by remember { mutableStateOf(setOf<String>()) }
    var forceSelectionMode by remember { mutableStateOf(false) }
    var batchDeleteArmed by remember { mutableStateOf(false) }
    val isSelectionMode = forceSelectionMode || selectedBookIds.isNotEmpty()
    val searchSlotHeightDp = 56.dp
    val targetSearchVisible = searchExpanded && !isSelectionMode
    val searchExpandAnim = remember { Animatable(if (targetSearchVisible) 1f else 0f) }
    LaunchedEffect(targetSearchVisible, resolvedIsActiveState) {
        snapshotFlow { resolvedIsActiveState.value }.collectLatest { activeNow ->
            val targetVal = if (targetSearchVisible) 1f else 0f
            if (!activeNow && !targetSearchVisible) {
                if (searchExpandAnim.value > 0.001f) {
                    searchExpandAnim.snapTo(0f)
                }
            } else if (kotlin.math.abs(searchExpandAnim.value - targetVal) > 0.001f || searchExpandAnim.targetValue != targetVal) {
                searchExpandAnim.animateTo(
                    targetValue = targetVal,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = if (targetSearchVisible) 440f else 480f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            }
        }
    }

    var showShelfMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var shelfPopoverPresenting by remember { mutableStateOf(false) }
    var sortPopoverPresenting by remember { mutableStateOf(false) }
    var morePopoverPresenting by remember { mutableStateOf(false) }
    // Continuous 0..1 presence of the header left/right pills driven by each popover's own handoff curve
    // (read only in the draw phase, never recomposes the header or regroups sibling glass nodes).
    var shelfOrbVisibility by remember { mutableFloatStateOf(1f) }
    var sortOrbVisibility by remember { mutableFloatStateOf(1f) }
    var moreOrbVisibility by remember { mutableFloatStateOf(1f) }
    var sortOrbBouncing by remember { mutableStateOf(false) }
    var moreOrbBouncing by remember { mutableStateOf(false) }
    var searchIconAnimating by remember { mutableStateOf(false) }
    var showCreateShelfDialog by remember { mutableStateOf(false) }
    val createShelfVisibleState = remember { MutableTransitionState(false) }
    createShelfVisibleState.targetState = showCreateShelfDialog
    val createShelfRendered = createShelfVisibleState.currentState || createShelfVisibleState.targetState
    var shelfPendingDelete by remember { mutableStateOf<String?>(null) }
    val shelfAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val sortAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val moreAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var shelfAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var shelfExactAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var actionExactAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var sortAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var moreAnchorRect by remember { mutableStateOf<Rect?>(null) }
    val activeSeriesBlockKeyState = remember { mutableStateOf<String?>(null) }
    val retainedSeriesBlockState = remember { mutableStateOf<ShelfBookBlock?>(null) }
    val seriesOriginRectState = remember { mutableStateOf<Rect?>(null) }
    val activeSeriesBoundsT = remember { mutableFloatStateOf(0f) }
    val activeSeriesSlotAlpha = remember { mutableFloatStateOf(1f) }
    val seriesLiveState = remember { SeriesModalLiveHolder() }
    val seriesActionTargetBookState = remember { mutableStateOf<BookEntry?>(null) }
    val shelfCoverCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val shelfBlockOriginCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val seriesTileCoverCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val seriesModalViewportCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val shelfOrderCooldownState = remember { mutableStateOf(false) }
    val shelfEffectiveSuspendBlurState = remember(resolvedSuspendChromeBlurState) {
        derivedStateOf {
            resolvedSuspendChromeBlurState.value
        }
    }
    val shelfPrefetchBusyProvider = remember {
        {
            resolvedIsReaderOverlayActiveState.value ||
                activeSeriesBlockKeyState.value != null ||
                retainedSeriesBlockState.value != null ||
                shelfOrderCooldownState.value
        }
    }
    DisposableEffect(onRegisterSeriesDismiss) {
        onRegisterSeriesDismiss { activeSeriesBlockKeyState.value = null }
        onDispose { onRegisterSeriesDismiss(null) }
    }

    DisposableEffect(
        onRegisterBoundsResolver,
        onRegisterClosingAlphaResolver,
        onRegisterClipBoundsResolver,
        onRegisterSeriesLeadBookResolver,
    ) {
        onRegisterBoundsResolver?.invoke { bookId ->
            val seriesBlock = retainedSeriesBlockState.value
            if (seriesBlock != null) {
                val liveTileRect = seriesTileCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                val frozenTileRect = seriesLiveState.openTileRects[bookId]
                val stackRect = shelfBlockOriginCoords[seriesBlock.key]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    ?: seriesLiveState.lastStackRect
                if (activeSeriesBlockKeyState.value != null) {
                    liveTileRect ?: frozenTileRect ?: stackRect
                } else if (seriesLiveState.dismissedByDoubleBack) {
                    stackRect ?: frozenTileRect ?: liveTileRect
                } else {
                    val sourceTile = frozenTileRect ?: liveTileRect
                    val liveBoundsT = activeSeriesBoundsT.floatValue
                    val collapseWeight = smoothstepSeries(((liveBoundsT - 0.15f) / 0.75f).coerceIn(0f, 1f))
                    when {
                        sourceTile != null && stackRect != null -> lerpRectBounds(stackRect, sourceTile, collapseWeight)
                        stackRect != null -> stackRect
                        else -> sourceTile
                    }
                }
            } else if (seriesLiveState.collapsedToGrid) {
                val trackedStackRect = seriesLiveState.lastSeriesKey
                    ?.let { shelfBlockOriginCoords[it]?.takeIf { c -> c.isAttached }?.unclippedBoundsInRoot() }
                    ?: seriesLiveState.lastStackRect
                trackedStackRect ?: shelfCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            } else {
                shelfCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            }
        }
        onRegisterClosingAlphaResolver?.invoke { _ ->
            val seriesBlock = retainedSeriesBlockState.value
            when {
                activeSeriesBlockKeyState.value != null -> 1f
                seriesLiveState.dismissedByDoubleBack -> 1f
                seriesBlock != null -> ((activeSeriesBoundsT.floatValue - 0.54f) / 0.34f).coerceIn(0f, 1f)
                seriesLiveState.collapsedToGrid -> 0f
                else -> 1f
            }
        }
        onRegisterClipBoundsResolver?.invoke { _ ->
            val seriesBlock = retainedSeriesBlockState.value
            if (seriesBlock != null && activeSeriesBlockKeyState.value != null) {
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.topEnabled = seriesLiveState.topEdgeBlurEnabled
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.topStartPx = seriesLiveState.topEdgeFadeStartPx
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.topEndPx = seriesLiveState.topEdgeFadeEndPx
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.bottomEnabled = seriesLiveState.bottomEdgeBlurEnabled
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.bottomSpanPx = seriesLiveState.bottomEdgeFadeSpanPx
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.bottomInsetPx = seriesLiveState.bottomEdgeFadeInsetPx
                com.squartor.reader.HeroSeriesModalEdgeFadeHolder.maxBlurPx = seriesLiveState.edgeMaxBlurPx
                seriesModalViewportCoords[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            } else {
                null
            }
        }
        onRegisterSeriesLeadBookResolver?.invoke { _ ->
            retainedSeriesBlockState.value?.books?.firstOrNull() ?: seriesLiveState.activeLeadBook
        }
        onDispose { }
    }

    LaunchedEffect(resolvedIsActiveState) {
        snapshotFlow { resolvedIsActiveState.value }.collect { activeNow ->
            if (!activeNow) {
                val hadSearchInput = searchExpanded || searchQuery.isNotEmpty() || searchExpandAnim.value > 0.001f
                val hadTransientUi = hadSearchInput ||
                    showShelfMenu ||
                    showSortMenu ||
                    showMoreMenu ||
                    shelfPopoverPresenting ||
                    sortPopoverPresenting ||
                    morePopoverPresenting ||
                    shelfOrbVisibility < 0.995f ||
                    sortOrbVisibility < 0.995f ||
                    moreOrbVisibility < 0.995f ||
                    sortOrbBouncing ||
                    moreOrbBouncing ||
                    searchIconAnimating ||
                    activeSeriesBlockKeyState.value != null ||
                    retainedSeriesBlockState.value != null ||
                    seriesLiveState.activeOverlayKeyState.value != null ||
                    seriesActionTargetBookState.value != null ||
                    seriesOriginRectState.value != null ||
                    activeSeriesBoundsT.floatValue > 0.001f ||
                    activeSeriesSlotAlpha.floatValue < 0.995f ||
                    seriesLiveState.collapsedToGrid ||
                    seriesLiveState.lastSeriesKey != null ||
                    seriesLiveState.lastStackRect != null ||
                    seriesTileCoverCoords.isNotEmpty() ||
                    seriesLiveState.openTileRects.isNotEmpty()
                if (hadTransientUi) {
                    searchExpanded = false
                    searchQuery = ""
                    searchExpandAnim.snapTo(0f)
                    showShelfMenu = false
                    showSortMenu = false
                    showMoreMenu = false
                    shelfPopoverPresenting = false
                    sortPopoverPresenting = false
                    morePopoverPresenting = false
                    shelfOrbVisibility = 1f
                    sortOrbVisibility = 1f
                    moreOrbVisibility = 1f
                    sortOrbBouncing = false
                    moreOrbBouncing = false
                    searchIconAnimating = false
                    activeSeriesBlockKeyState.value = null
                    retainedSeriesBlockState.value = null
                    seriesLiveState.activeOverlayKeyState.value = null
                    seriesOriginRectState.value = null
                    activeSeriesBoundsT.floatValue = 0f
                    activeSeriesSlotAlpha.floatValue = 1f
                    seriesActionTargetBookState.value = null
                    seriesTileCoverCoords.clear()
                    seriesLiveState.collapsedToGrid = false
                    seriesLiveState.dismissedByDoubleBack = false
                    seriesLiveState.activeLeadBook = null
                    seriesLiveState.lastSeriesKey = null
                    seriesLiveState.lastStackRect = null
                    seriesLiveState.openTileRects.clear()
                    shelfCoverCoords.entries.removeAll { !it.value.isAttached }
                    shelfBlockOriginCoords.entries.removeAll { !it.value.isAttached }
                    if (hadSearchInput) {
                        focusManager.clearFocus(force = true)
                        softwareKeyboardController?.hide()
                    }
                    onVisualStateChanged()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            shelfCoverCoords.clear()
            shelfBlockOriginCoords.clear()
            seriesTileCoverCoords.clear()
            searchExpanded = false
            searchQuery = ""
            showSortMenu = false
            showMoreMenu = false
            sortPopoverPresenting = false
            morePopoverPresenting = false
            sortOrbVisibility = 1f
            moreOrbVisibility = 1f
            focusManager.clearFocus(force = true)
        }
    }

    var handledExternalEnterBatchToken by remember { mutableIntStateOf(externalEnterBatchToken) }
    LaunchedEffect(externalEnterBatchToken) {
        if (externalEnterBatchToken != handledExternalEnterBatchToken) {
            handledExternalEnterBatchToken = externalEnterBatchToken
            showSortMenu = false
            showMoreMenu = false
            sortPopoverPresenting = false
            morePopoverPresenting = false
            sortOrbVisibility = 1f
            moreOrbVisibility = 1f
            searchExpanded = false
            focusManager.clearFocus(force = true)
            forceSelectionMode = true
        }
    }

    LaunchedEffect(externalSearchToken) {
        if (externalSearchToken > 0) {
            showSortMenu = false
            showMoreMenu = false
            batchDeleteArmed = false
            forceSelectionMode = false
            selectedBookIds = emptySet()
            searchExpanded = true
        }
    }

    LaunchedEffect(externalCreateShelfToken) {
        if (externalCreateShelfToken > 0) {
            showSortMenu = false
            showMoreMenu = false
            showCreateShelfDialog = true
        }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Isolated host so reading `resolvedIsActiveState.value` on Home -> Shelf landing NEVER
    // recomposes the 2,300-line ShelfScreen body synchronously on the settle frame!
    ShelfActiveEffectsHost(
        resolvedIsActiveState = resolvedIsActiveState,
        hasMenuOpen = showShelfMenu || showSortMenu || showMoreMenu,
        onDismissMenus = {
            showShelfMenu = false
            showSortMenu = false
            showMoreMenu = false
        },
        isSelectionMode = isSelectionMode,
        onBackSelectionMode = {
            if (batchDeleteArmed) {
                batchDeleteArmed = false
            } else {
                forceSelectionMode = false
                selectedBookIds = emptySet()
            }
        },
        searchExpanded = searchExpanded,
        onBackSearch = {
            searchQuery = ""
            searchExpanded = false
            focusManager.clearFocus()
        },
        selectedShelf = selectedShelf,
        onActiveShelfChanged = onActiveShelfChanged,
    )

    fun launchBook(
        book: BookEntry,
        coverBounds: Rect?,
        slotKind: HeroLandingSlotKind = if (viewMode == ShelfViewMode.Grid3) {
            HeroLandingSlotKind.ShelfGrid3
        } else {
            HeroLandingSlotKind.ShelfList
        },
    ) {
        if (activeSeriesBlockKeyState.value == null && retainedSeriesBlockState.value != null) {
            retainedSeriesBlockState.value = null
            activeSeriesBoundsT.floatValue = 0f
            activeSeriesSlotAlpha.floatValue = 1f
            seriesLiveState.activeOverlayKeyState.value = null
            seriesLiveState.dismissedByDoubleBack = false
            seriesLiveState.activeLeadBook = null
            seriesTileCoverCoords.clear()
            seriesOriginRectState.value = null
        }
        if (activeSeriesBlockKeyState.value != null && coverBounds != null && coverBounds.width >= 8f && coverBounds.height >= 8f) {
            seriesLiveState.openTileRects[book.id] = coverBounds
            seriesLiveState.collapsedToGrid = false
        } else if (activeSeriesBlockKeyState.value == null) {
            seriesLiveState.collapsedToGrid = false
        }
        if (launchTracker != null) {
            launchTracker(book, coverBounds, slotKind)
        } else {
            onOpenBook(book)
        }
    }

    var editingBook by remember { mutableStateOf<BookEntry?>(null) }
    var showMoveShelfSheet by remember { mutableStateOf(false) }
    var showGroupSeriesDialog by remember { mutableStateOf(false) }

    val customShelves = remember(shelves) {
        shelves.filter {
            it.isNotBlank() &&
                it != DEFAULT_SHELF_NAME &&
                it != DEFAULT_SHELF_LABEL &&
                it != "默认书架" &&
                it != "全部" &&
                it != "在读" &&
                it != "未读" &&
                it != "已读"
        }.distinct()
    }

    LaunchedEffect(customShelves, selectedShelf) {
        if (selectedShelf != DEFAULT_SHELF_NAME && selectedShelf !in customShelves) {
            selectedShelf = DEFAULT_SHELF_NAME
        }
    }

    // Active shelf import-target reporting is handled in ShelfActiveEffectsHost above so
    // `resolvedIsActiveState.value` changes never recompose ShelfScreen on landing.

    val selectedShelfLabel = remember(selectedShelf) {
        if (selectedShelf == DEFAULT_SHELF_NAME) "默认书架" else selectedShelf
    }

    // 底部筛选胶囊固定展示当前所在书架的三个状态属性：在读 / 未读 / 全部（默认在读）
    val tabs = remember {
        listOf("在读", "未读", DEFAULT_SHELF_NAME)
    }

    LaunchedEffect(tabs, selectedTab) {
        if (selectedTab !in tabs) {
            selectedTab = "在读"
        }
    }

    val shelfScopedBooks = remember(books, selectedShelf) {
        if (selectedShelf == DEFAULT_SHELF_NAME) {
            books
        } else {
            books.filter { it.belongsToCustomShelf(selectedShelf) }
        }
    }

    val tabFilteredBooks = remember(shelfScopedBooks, selectedTab) {
        when (selectedTab) {
            DEFAULT_SHELF_NAME, DEFAULT_SHELF_LABEL -> shelfScopedBooks
            "在读" -> shelfScopedBooks.filter { (it.progress > 0.0 || it.lastReadAtMillis != null) && !it.isFinished }
            "未读" -> shelfScopedBooks.filter { it.progress <= 0.0 && it.lastReadAtMillis == null && !it.isFinished }
            else -> shelfScopedBooks
        }
    }

    val filteredBooks = remember(tabFilteredBooks, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) tabFilteredBooks
        else tabFilteredBooks.filter { book ->
            val effectiveSeries = book.seriesOverride
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it != "__ungrouped__" }
            cleanBookTitle(book.title).contains(q, ignoreCase = true) ||
                book.title.contains(q, ignoreCase = true) ||
                book.author.contains(q, ignoreCase = true) ||
                (effectiveSeries?.contains(q, ignoreCase = true) == true) ||
                normalizeSeriesBaseTitle(book.title).contains(q, ignoreCase = true)
        }
    }

    val cachedAllBlocksRef = remember { arrayOfNulls<Pair<List<BookEntry>, List<ShelfBookBlock>>>(1) }
    val allBlocks = remember(books) {
        val cached = cachedAllBlocksRef[0]
        val blocks = if (cached != null) {
            refreshShelfBlocksIfStructureUnchanged(cached.first, books, cached.second)
                ?: buildShelfBookBlocks(books)
        } else {
            buildShelfBookBlocks(books)
        }
        cachedAllBlocksRef[0] = books to blocks
        blocks
    }
    val allBlocksByKey = remember(allBlocks) { allBlocks.associateBy { it.key } }

    val cachedFilteredBlocksRef = remember { arrayOfNulls<Pair<List<BookEntry>, List<ShelfBookBlock>>>(1) }
    val frozenOuterOrderKeysRef = remember { arrayOfNulls<List<String>>(1) }
    val isSeriesOverlayActiveForOrderFreeze = activeSeriesBlockKeyState.value != null ||
        retainedSeriesBlockState.value != null
    val sortedBlocks = remember(allBlocks, filteredBooks, books, sortMode, isSeriesOverlayActiveForOrderFreeze) {
        val rawBlocks = if (filteredBooks === books) {
            allBlocks
        } else {
            val cached = cachedFilteredBlocksRef[0]
            val blocks = if (cached != null) {
                refreshShelfBlocksIfStructureUnchanged(cached.first, filteredBooks, cached.second)
                    ?: buildShelfBookBlocks(filteredBooks)
            } else {
                buildShelfBookBlocks(filteredBooks)
            }
            cachedFilteredBlocksRef[0] = filteredBooks to blocks
            blocks
        }
        val naturallySorted = when (sortMode) {
            ShelfSortMode.Recent -> rawBlocks.sortedByDescending {
                it.lastReadAtMillis ?: it.importedAtMillis
            }
            ShelfSortMode.Title -> rawBlocks.sortedBy { it.title }
            ShelfSortMode.Imported -> rawBlocks.sortedByDescending { it.importedAtMillis }
            ShelfSortMode.Progress -> rawBlocks.sortedByDescending { it.progress }
        }
        if (isSeriesOverlayActiveForOrderFreeze) {
            val frozenKeys = frozenOuterOrderKeysRef[0]
            if (frozenKeys != null) {
                // Keep outer shelf card positions stable behind the open/closing Series Modal
                // while allowing live progress, `已读完` badges, and cover progress bars to refresh immediately!
                val byKey = naturallySorted.associateBy { it.key }
                val ordered = ArrayList<ShelfBookBlock>(naturallySorted.size)
                val placed = HashSet<String>(naturallySorted.size * 2)
                for (k in frozenKeys) {
                    val b = byKey[k] ?: continue
                    ordered.add(b)
                    placed.add(k)
                }
                for (b in naturallySorted) {
                    if (b.key !in placed) ordered.add(b)
                }
                ordered
            } else {
                frozenOuterOrderKeysRef[0] = naturallySorted.map { it.key }
                naturallySorted
            }
        } else {
            frozenOuterOrderKeysRef[0] = naturallySorted.map { it.key }
            naturallySorted
        }
    }

    val preparedThumbCache = remember { LruCache<String, ImageBitmap>(128) }
    val prewarmSeriesBooks = remember(allBlocksByKey) {
        buildList {
            for (block in allBlocksByKey.values) {
                if (block.books.size > 1) {
                    for (book in block.books.take(24)) {
                        if (!book.coverPath.isNullOrBlank()) {
                            add(book)
                        }
                        if (size >= 96) return@buildList
                    }
                }
            }
        }
    }
    val prewarmIdentitySignature = remember(prewarmSeriesBooks) {
        prewarmSeriesBooks
            .map { "${it.id}|${it.coverPath}" }
            .sorted()
    }

    val sortedBlocksByKey = remember(sortedBlocks) { sortedBlocks.associateBy { it.key } }
    val latestSortedBlocksByKeyState = rememberUpdatedState(sortedBlocksByKey)
    val latestAllBlocksByKeyState = rememberUpdatedState(allBlocksByKey)
    val activeSeriesBlockState = remember {
        derivedStateOf {
            activeSeriesBlockKeyState.value?.let { key -> latestSortedBlocksByKeyState.value[key] }
        }
    }
    LaunchedEffect(activeSeriesBlockKeyState.value, activeSeriesBlockState.value) {
        if (activeSeriesBlockKeyState.value != null && activeSeriesBlockState.value == null) {
            activeSeriesBlockKeyState.value = null
        }
    }
    val mergedReorderSeriesBooks: (List<String>) -> Unit = remember(onReorderSeriesBooks) {
        { reorderedVisibleIds ->
            val activeKey = activeSeriesBlockKeyState.value ?: retainedSeriesBlockState.value?.key
            val fullBlock = activeKey?.let { latestAllBlocksByKeyState.value[it] }
            if (fullBlock == null || reorderedVisibleIds.size >= fullBlock.books.size) {
                onReorderSeriesBooks(reorderedVisibleIds)
            } else {
                val visibleSet = reorderedVisibleIds.toHashSet()
                var cursor = 0
                val merged = fullBlock.books.map { book ->
                    if (book.id in visibleSet && cursor < reorderedVisibleIds.size) {
                        reorderedVisibleIds[cursor++]
                    } else {
                        book.id
                    }
                }
                onReorderSeriesBooks(merged)
            }
        }
    }
    val mergedGroupSeries: (Set<String>, String) -> Unit = remember(onGroupSeries) {
        { ids, name ->
            val activeKey = activeSeriesBlockKeyState.value ?: retainedSeriesBlockState.value?.key
            val fullIds = activeKey?.let { latestAllBlocksByKeyState.value[it]?.books?.map { b -> b.id }?.toSet() }
            onGroupSeries(if (fullIds != null && ids.all { it in fullIds }) fullIds else ids, name)
        }
    }
    val reportedSeriesOpen = remember { arrayOfNulls<Boolean>(1) }
    val reportedSeriesRendered = remember { arrayOfNulls<Boolean>(1) }
    IsolatedRecomposeScope {
        val activeSeriesBlock = activeSeriesBlockState.value
        if (activeSeriesBlock != null) {
            retainedSeriesBlockState.value = activeSeriesBlock
            seriesLiveState.collapsedToGrid = false
            seriesLiveState.lastSeriesKey = activeSeriesBlock.key
        }
        val currentRetainedKey = retainedSeriesBlockState.value?.key
            ?: if (seriesLiveState.dismissedByDoubleBack && resolvedIsReaderOverlayActiveState.value) {
                seriesLiveState.lastSeriesKey
            } else {
                null
            }
        if (seriesLiveState.activeOverlayKeyState.value != currentRetainedKey) {
            seriesLiveState.activeOverlayKeyState.value = currentRetainedKey
        }
        val isSeriesSheetLogicallyOpen = activeSeriesBlock != null
        val seriesDrawerRendered = isSeriesSheetLogicallyOpen || retainedSeriesBlockState.value != null
        SideEffect {
            if (reportedSeriesOpen[0] != isSeriesSheetLogicallyOpen) {
                reportedSeriesOpen[0] = isSeriesSheetLogicallyOpen
                onSeriesSheetOpenChanged(isSeriesSheetLogicallyOpen)
            }
        }
        SideEffect {
            if (reportedSeriesRendered[0] != seriesDrawerRendered) {
                reportedSeriesRendered[0] = seriesDrawerRendered
                onSeriesSheetRenderedChanged(seriesDrawerRendered)
            }
        }
    }

    val batchAllVisibleIds = remember(filteredBooks) { filteredBooks.map { it.id }.toSet() }
    val batchAllSelected = batchAllVisibleIds.isNotEmpty() && batchAllVisibleIds.all { it in selectedBookIds }
    val batchHasSelection = selectedBookIds.isNotEmpty()
    val batchSingleSelected = selectedBookIds.size == 1
    val currentBooks by rememberUpdatedState(books)
    val currentBatchAllSelected by rememberUpdatedState(batchAllSelected)
    val currentBatchAllVisibleIds by rememberUpdatedState(batchAllVisibleIds)
    val currentSelectedBookIds by rememberUpdatedState(selectedBookIds)
    val currentOnSelectionModeChanged by rememberUpdatedState(onSelectionModeChanged)
    val currentOnBatchStateChanged by rememberUpdatedState(onBatchStateChanged)
    val currentBatchDeleteArmed by rememberUpdatedState(batchDeleteArmed)
    LaunchedEffect(selectedBookIds, isSelectionMode) {
        if (batchDeleteArmed && (!isSelectionMode || selectedBookIds.isEmpty())) {
            batchDeleteArmed = false
        }
    }
    LaunchedEffect(isSelectionMode, batchAllSelected, batchHasSelection, batchSingleSelected, batchDeleteArmed) {
        currentOnSelectionModeChanged(isSelectionMode)
        currentOnBatchStateChanged(
            isSelectionMode,
            batchAllSelected,
            batchHasSelection,
            batchSingleSelected,
            batchDeleteArmed,
        )
    }
    DisposableEffect(onRegisterBatchActions) {
        onRegisterBatchActions?.invoke(
            ShelfBatchActions(
                onSelectAll = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    batchDeleteArmed = false
                    forceSelectionMode = true
                    selectedBookIds = if (currentBatchAllSelected) emptySet() else currentBatchAllVisibleIds
                },
                onMoveToShelf = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        batchDeleteArmed = false
                        showMoveShelfSheet = true
                    }
                },
                onEditSingleBook = {
                    val singleId = currentSelectedBookIds.singleOrNull()
                    val target = singleId?.let { id -> currentBooks.firstOrNull { it.id == id } }
                    if (target != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        batchDeleteArmed = false
                        editingBook = target
                    }
                },
                onMergeSeries = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        batchDeleteArmed = false
                        showGroupSeriesDialog = true
                    }
                },
                onDelete = {
                    val targets = currentSelectedBookIds
                    if (targets.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (!currentBatchDeleteArmed) {
                            batchDeleteArmed = true
                        } else {
                            batchDeleteArmed = false
                            forceSelectionMode = false
                            selectedBookIds = emptySet()
                            onDeleteBooks(targets)
                        }
                    }
                },
                onExit = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (currentBatchDeleteArmed) {
                        batchDeleteArmed = false
                    } else {
                        batchDeleteArmed = false
                        forceSelectionMode = false
                        selectedBookIds = emptySet()
                    }
                },
            ),
        )
        onDispose {
            onRegisterBatchActions?.invoke(null)
        }
    }

    val sortedOrderSignature = remember(sortedBlocks) {
        buildString {
            for (b in sortedBlocks) {
                append(b.key)
                append('|')
            }
        }
    }
    var lastSortedOrderSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sortedOrderSignature) {
        val prev = lastSortedOrderSignature
        lastSortedOrderSignature = sortedOrderSignature
        if (prev != null && prev != sortedOrderSignature) {
            shelfOrderCooldownState.value = true
            delay(560L)
            shelfOrderCooldownState.value = false
        }
    }

    fun toggleBlockSelection(block: ShelfBookBlock) {
        batchDeleteArmed = false
        val ids = block.books.map { it.id }.toSet()
        val allSelected = ids.all { it in selectedBookIds }
        selectedBookIds = if (allSelected) {
            selectedBookIds - ids
        } else {
            selectedBookIds + ids
        }
    }

    val shelfDensity = LocalDensity.current
    val tabPagerHandles = remember { mutableMapOf<String, ShelfBookGridPagerHandle>() }
    val tabListPagerHandles = remember { mutableMapOf<String, ShelfBookGridPagerHandle>() }
    val currentTabCacheKey = "$selectedShelf::$selectedTab"
    val currentGridPagerHandle = tabPagerHandles.getOrPut(currentTabCacheKey) { ShelfBookGridPagerHandle() }
    val currentListPagerHandle = tabListPagerHandles.getOrPut(currentTabCacheKey) { ShelfBookGridPagerHandle() }
    val currentPagerHandle = if (viewMode == ShelfViewMode.ListView) currentListPagerHandle else currentGridPagerHandle
    var gridFilterResetInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(sortMode, searchQuery, selectedShelf) {
        if (!gridFilterResetInitialized) {
            gridFilterResetInitialized = true
            return@LaunchedEffect
        }
        tabPagerHandles.values.forEach { it.resetToFirstPage() }
        tabListPagerHandles.values.forEach { it.resetToFirstPage() }
    }
    val isScrolled by remember(currentPagerHandle) {
        derivedStateOf {
            currentPagerHandle.settledPage > 0 ||
                currentPagerHandle.transitioningFromPage != null ||
                currentPagerHandle.isDraggingOrRebounding
        }
    }
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val topEdgeClearance = topInset + 10.dp + 44.dp + 12.dp
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(bottomInset)
    val dockPillTopFromBottom = dockBottom + 62.dp + 12.dp + 44.dp
    val bottomClearanceDp = dockPillTopFromBottom + 12.dp
    val gridContentPadding = remember(topEdgeClearance, bottomClearanceDp) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection) = 16.dp
            override fun calculateTopPadding() =
                topEdgeClearance + 4.dp + searchSlotHeightDp * searchExpandAnim.value.coerceIn(0f, 1f)
            override fun calculateRightPadding(layoutDirection: LayoutDirection) = 16.dp
            override fun calculateBottomPadding() =
                bottomClearanceDp + searchSlotHeightDp * searchExpandAnim.value.coerceIn(0f, 1f)
        }
    }
    val accentOnGlass = com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)

    // Omit sortMode from ShelfTabSwitchKey so switching sort order updates the active pager IN-PLACE
    // with smooth synchronous slot glide animations instead of tearing down/crossfading duplicate-order pages.
    val shelfSwitchKey = remember(tabs, selectedTab, viewMode, browseMode, selectedShelf) {
        ShelfTabSwitchKey(
            tabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
            selectedTab = selectedTab,
            viewMode = viewMode,
            browseMode = browseMode,
            selectedShelf = selectedShelf,
        )
    }
    val blocksByTabCache = remember { HashMap<String, List<ShelfBookBlock>>(8) }
    if (filteredBooks.isNotEmpty()) {
        blocksByTabCache[currentTabCacheKey] = sortedBlocks
    } else {
        blocksByTabCache.remove(currentTabCacheKey)
    }
    val latestSortedBlocksState = rememberUpdatedState(sortedBlocks)
    val latestShelfSwitchKeyState = rememberUpdatedState(shelfSwitchKey)
    val readSeriesBoundsT = remember { { activeSeriesBoundsT.floatValue } }
    val readSeriesSlotAlpha = remember {
        {
            if (seriesLiveState.dismissedByDoubleBack && resolvedIsReaderOverlayActiveState.value) {
                0f
            } else {
                activeSeriesSlotAlpha.floatValue
            }
        }
    }
    LaunchedEffect(resolvedIsReaderOverlayActiveState) {
        snapshotFlow { resolvedIsReaderOverlayActiveState.value }.collect { activeOverlay ->
            if (!activeOverlay && seriesLiveState.dismissedByDoubleBack) {
                seriesLiveState.dismissedByDoubleBack = false
                seriesLiveState.activeLeadBook = null
            }
        }
    }

    val suspendShelfChromeBlurState = remember(resolvedSuspendChromeBlurState) {
        derivedStateOf {
            resolvedSuspendChromeBlurState.value
        }
    }
    val suppressGridPlacementState = remember(resolvedIsReaderOverlayActiveState) {
        derivedStateOf {
            resolvedIsReaderOverlayActiveState.value ||
                activeSeriesBlockState.value != null ||
                retainedSeriesBlockState.value != null
        }
    }
    // Keep screenBackdrop permanently attached when !powerSave so transitions between tabs never
    // tear down or rebuild the 1080x2400 BackdropNode GraphicsLayer (MainTabsPagerHost already
    // gates offscreen drawWithContent when idle).
    val activeScreenBackdrop = screenBackdrop
    val latestPrewarmSeriesBooks by rememberUpdatedState(prewarmSeriesBooks)
    val latestIsScrolled by rememberUpdatedState(isScrolled)
    var lastPrewarmedSignature by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(prewarmIdentitySignature) {
        if (prewarmIdentitySignature.isEmpty() || prewarmIdentitySignature == lastPrewarmedSignature) {
            return@LaunchedEffect
        }
        delay(120L)
        while (suspendShelfChromeBlurState.value || latestIsScrolled) {
            delay(120L)
        }
        lastPrewarmedSignature = prewarmIdentitySignature
        val candidates = latestPrewarmSeriesBooks
        val missingThumbs = candidates.filter { CoverAssetCache.getThumb(it.id) == null }
        if (missingThumbs.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                books = missingThumbs,
                includeExtendedAssets = false,
                coalesceBatchUpdates = true,
                isHomeRelevant = false,
            )
        }
        var preparedInBatch = 0
        for (book in candidates) {
            if (suspendShelfChromeBlurState.value) break
            val thumb = CoverAssetCache.getThumb(book.id) ?: continue
            if (preparedThumbCache.get(book.id) === thumb) continue
            runCatching { thumb.prepareToDraw() }
            preparedThumbCache.put(book.id, thumb)
            preparedInBatch++
            if (preparedInBatch >= 2) {
                preparedInBatch = 0
                withFrameNanos { }
            }
        }
    }
    // 保留根级 rootBackdrop / rootKyantBackdrop（含书架背景 + 滚动/拖拽到顶栏下方的书籍卡片），
    // 供顶部胶囊、搜索栏、分段筛选栏、排序/更多菜单及系列弹窗全区域实时液态玻璃折射
    val rootVitroBackdrop = LocalVitroBackdrop.current
    val rootKyantBackdropForChrome = LocalKyantBackdrop.current
    val headerBackdrop = if (!powerSave) (rootVitroBackdrop ?: screenBackdrop) else null
    val tabPillBackdrop = headerBackdrop

    CompositionLocalProvider(
        LocalVitroBackdrop provides (rootVitroBackdrop ?: activeScreenBackdrop),
        LocalGlassDarkTheme provides !palette.isLight,
    ) {
        val isAmbientAnimatingState = remember(
            resolvedIsActiveState,
            activeSeriesBlockKeyState,
            retainedSeriesBlockState,
            resolvedIsReaderOverlayActiveState,
        ) {
            derivedStateOf {
                resolvedIsActiveState.value &&
                    activeSeriesBlockKeyState.value == null &&
                    retainedSeriesBlockState.value == null &&
                    !resolvedIsReaderOverlayActiveState.value
            }
        }
        val windowContainerSize = LocalWindowInfo.current.containerSize
        var shelfRootWidthPx by remember { mutableIntStateOf(windowContainerSize.width.coerceAtLeast(1)) }
        var shelfRootHeightPx by remember { mutableIntStateOf(windowContainerSize.height.coerceAtLeast(1)) }
        var shelfRootTopInRootPx by remember { mutableFloatStateOf(0f) }
        val shelfRootWidthDp = with(shelfDensity) { shelfRootWidthPx.toDp() }
        val shelfRootHeightDp = with(shelfDensity) { shelfRootHeightPx.toDp() }
        val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
        val currentOnSeriesSheetOpenChanged by rememberUpdatedState(onSeriesSheetOpenChanged)
        val currentOnSeriesSheetRenderedChanged by rememberUpdatedState(onSeriesSheetRenderedChanged)
        val gridOnBlockPlaced = remember {
            { block: ShelfBookBlock, coords: LayoutCoordinates ->
                shelfBlockOriginCoords[block.key] = coords
                if (block.books.size == 1) {
                    shelfCoverCoords[block.books.first().id] = coords
                }
            }
        }
        val gridOnBlockClick = remember(haptics) {
            { block: ShelfBookBlock, bounds: Rect? ->
                if (latestIsSelectionMode) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    toggleBlockSelection(block)
                } else if (block.books.size > 1) {
                    // Frame-0 atomic hollowing + synchronous MainShelfSeriesModalSlot mount:
                    // hide tapped stack & arm open/rendered callbacks immediately (no 1-frame SideEffect lag).
                    activeSeriesSlotAlpha.floatValue = 0f
                    activeSeriesBoundsT.floatValue = 0f
                    seriesLiveState.collapsedToGrid = false
                    seriesLiveState.dismissedByDoubleBack = false
                    seriesLiveState.lastSeriesKey = block.key
                    if (bounds != null && bounds.width >= 8f && bounds.height >= 8f) {
                        seriesLiveState.lastStackRect = bounds
                    }
                    seriesLiveState.activeOverlayKeyState.value = block.key
                    seriesOriginRectState.value = bounds
                    retainedSeriesBlockState.value = block
                    activeSeriesBlockKeyState.value = block.key
                    reportedSeriesOpen[0] = true
                    reportedSeriesRendered[0] = true
                    currentOnSeriesSheetOpenChanged(true)
                    currentOnSeriesSheetRenderedChanged(true)
                } else {
                    launchBook(block.books.first(), bounds)
                }
            }
        }
        val gridOnBlockLongClick = remember(haptics) {
            { block: ShelfBookBlock ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                forceSelectionMode = true
                toggleBlockSelection(block)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sz ->
                    if (sz.width > 0 && shelfRootWidthPx != sz.width) shelfRootWidthPx = sz.width
                    if (sz.height > 0 && shelfRootHeightPx != sz.height) shelfRootHeightPx = sz.height
                }
                .onPlaced { coords ->
                    val topY = coords.positionInRoot().y
                    if (abs(shelfRootTopInRootPx - topY) > 0.5f) {
                        shelfRootTopInRootPx = topY
                    }
                },
        ) {
            val shelfKyantBackdrop = rememberLayerBackdrop()
            val effectiveShelfKyantBackdrop = shelfKyantBackdrop
            val useKyantShelfChrome = !powerSave &&
                surfaceMaterial.usesDynamicDropletShaders &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            val shelfCanvasBackground = palette.unifiedCanvasBackground
            // 1. 书架舞台级 Vitro Backdrop（CompositingStrategy.Auto 零额外 VRAM FBO）+ 顶区专属硬件预模糊：
            //    始终绑定书架自身画布与滚动封面，供页内内联分段筛选栏与搜索栏走单趟 AGSL/毛玻璃渲染
            //    （彻底消除 Vitro AppearanceFollower 切主题 450ms 浅色滞留闪变，且零瀑布流串色）。
            val needLocalShelfKyant = useKyantShelfChrome && rootKyantBackdropForChrome == null
            val shelfStageVitroBackdrop = activeScreenBackdrop
            val shelfHomeMorphState = LocalHomeShelfMorphState.current
            val shelfReadingStyle = LocalReadingStyle.current
            val shelfIsRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
            val shelfPreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
                blurLevel = shelfReadingStyle.glassBlurLevel,
                material = surfaceMaterial,
                enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
                liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
            )
            val shelfPreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
                blurLevel = shelfReadingStyle.glassBlurLevel,
                material = surfaceMaterial,
                enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
            )
            val parentPreBlurredHolders = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
            val parentPreBlurredLayers = com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers.current
            // 注意：ShelfScreen 位于 MainAppShell rootBackdrop 子树内部，严禁把祖先 rootPreBlur 传给书架内层
            // 控件（会触发 RenderNode 循环引用导致 libhwui prepareTreeImpl 栈溢出）。保持书架局部 shelfTopPreBlur，
            // 并收紧烘焙高度到 0.22f（覆盖顶栏与筛选条）与 28ms 节流（~36Hz），零循环且显著降低滚动 GPU 开销。
            val useShelfTopPreBlur = useRealtimeBackdrop &&
                !shelfIsRobolectric &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                shelfStageVitroBackdrop != null &&
                shelfPreBlurScale > 0f &&
                shelfPreBlurDp > 0.01f
            val shelfTopPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
                enabled = useShelfTopPreBlur,
            )
            val shelfStageCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
            val shelfRootPagerTransState = LocalPagerTransitioningState.current
            val shelfChromeVitroBackdrop = if (useShelfTopPreBlur && shelfTopPreBlur.backdrop != null) {
                shelfTopPreBlur.backdrop
            } else {
                shelfStageVitroBackdrop
            }
            val shelfPreBlurredHolders = remember(useShelfTopPreBlur, shelfTopPreBlur, parentPreBlurredHolders) {
                if (useShelfTopPreBlur && shelfTopPreBlur.backdrop != null) {
                    parentPreBlurredHolders + shelfTopPreBlur
                } else {
                    parentPreBlurredHolders
                }
            }
            val shelfPreBlurredLayers = remember(useShelfTopPreBlur, shelfTopPreBlur, parentPreBlurredLayers) {
                if (useShelfTopPreBlur && shelfTopPreBlur.backdrop != null) {
                    parentPreBlurredLayers + shelfTopPreBlur.outputLayer
                } else {
                    parentPreBlurredLayers
                }
            }
            val shelfFilterSlidingRef = remember { booleanArrayOf(false) }
            val shelfSearchSkylightHeightPx = with(LocalDensity.current) { (topInset + 166.dp).toPx().coerceAtLeast(1f) }
            val shelfSearchSkylightBrush = remember(palette.primary, palette.isLight, shelfSearchSkylightHeightPx) {
                val peakAlpha = if (palette.isLight) 0.085f else 0.095f
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0.00f to palette.primary.copy(alpha = peakAlpha),
                    0.52f to palette.primary.copy(alpha = peakAlpha * 0.36f),
                    1.00f to Color.Transparent,
                    startY = 0f,
                    endY = shelfSearchSkylightHeightPx,
                )
            }
            Box(
                modifier = Modifier.fillMaxSize(),
            ) {
            IsolatedAmbientGlassContainer(
                backdrop = shelfStageVitroBackdrop,
                paletteBackgroundColor = shelfCanvasBackground,
                isolateBottomGlow = false,
                skipCornerGlowAndIsolation = false,
                skipTopBackgroundFill = true,
                fillFullHeightBackdropAlpha = { 0f },
                modifier = (if (needLocalShelfKyant) Modifier.layerBackdrop(shelfKyantBackdrop) else Modifier)
                    .onGloballyPositioned { coords ->
                        shelfStageCoordsRef[0] = coords
                    }
                    .drawWithContent {
                        this@drawWithContent.drawContent()
                        if (useShelfTopPreBlur) {
                            val searchOpenFrac = searchExpandAnim.value.coerceIn(0f, 1f)
                            val searchBackdropActive = targetSearchVisible || searchOpenFrac > 0.004f
                            val topRegionFraction = if (searchBackdropActive) 0.36f else 0.24f
                            val topSig = ((((((if (palette.isLight) 1L else 0L) * 31L +
                                palette.primary.toArgb().toLong()) * 31L +
                                surfaceMaterial.ordinal.toLong()) * 31L) +
                                (shelfPreBlurDp * 100f).roundToInt().toLong()) * 31L +
                                (topRegionFraction * 100f).roundToInt().toLong()) * 31L +
                                (if (searchBackdropActive) 1L else 0L)
                            val forceImmediate = shelfRootPagerTransState?.value == true ||
                                !resolvedIsVisibleState.value ||
                                searchOpenFrac in 0.005f..0.995f
                            shelfTopPreBlur.bakeTopRegion(
                                drawScope = this,
                                sourceBackdrop = shelfStageVitroBackdrop,
                                fullResBlurPx = shelfPreBlurDp.dp.toPx(),
                                downsampleScale = shelfPreBlurScale,
                                heightFraction = topRegionFraction,
                                sourceCoords = shelfStageCoordsRef[0],
                                minBakeIntervalMs = when {
                                    forceImmediate -> 0L
                                    shelfFilterSlidingRef[0] -> 48L
                                    else -> 28L
                                },
                                contentSignature = topSig,
                            )
                        }
                    },
                renderAmbientBackground = true,
                ambientBackground = {
                    // Paint matching canvas + skylight into shelfStageVitroBackdrop while Search is open so
                    // ShelfSearchFilterSlot refracts the exact same cool Liquid Glass backing as Discovery search!
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val openFrac = searchExpandAnim.value.coerceIn(0f, 1f)
                                if (targetSearchVisible || openFrac > 0.004f) {
                                    val fillA = if (targetSearchVisible) 1f else openFrac
                                    val topFillH = (shelfSearchSkylightHeightPx + 96.dp.toPx()).coerceAtMost(size.height)
                                    drawRect(
                                        color = shelfCanvasBackground.copy(alpha = fillA),
                                        size = androidx.compose.ui.geometry.Size(size.width, topFillH),
                                    )
                                    drawRect(
                                        brush = shelfSearchSkylightBrush,
                                        size = androidx.compose.ui.geometry.Size(
                                            size.width,
                                            shelfSearchSkylightHeightPx.coerceAtMost(size.height),
                                        ),
                                        alpha = fillA,
                                    )
                                }
                            },
                    )
                },
            ) {
            val shelfSwitchTransition = updateTransition(
                targetState = shelfSwitchKey,
                label = "shelfTabContentSwitch",
            )
            shelfFilterSlidingRef[0] = shelfSwitchTransition.currentState != shelfSwitchTransition.targetState
            val shelfTransitionInFlight by remember {
                derivedStateOf {
                    shelfSwitchTransition.currentState != shelfSwitchTransition.targetState ||
                        shelfSwitchTransition.isRunning ||
                        searchExpandAnim.isRunning ||
                        showShelfMenu ||
                        showSortMenu ||
                        showMoreMenu ||
                        shelfPopoverPresenting ||
                        sortPopoverPresenting ||
                        morePopoverPresenting ||
                        shelfOrbVisibility < 0.995f ||
                        sortOrbVisibility < 0.995f ||
                        moreOrbVisibility < 0.995f ||
                        sortOrbBouncing ||
                        moreOrbBouncing ||
                        searchIconAnimating ||
                        currentPagerHandle.isDraggingOrRebounding ||
                        currentPagerHandle.transitioningFromPage != null ||
                        activeSeriesBlockKeyState.value != null ||
                        retainedSeriesBlockState.value != null
                }
            }
            var prevShelfTransitionInFlight by remember { mutableStateOf(shelfTransitionInFlight) }
            LaunchedEffect(shelfTransitionInFlight) {
                onTransitionRunningChanged(shelfTransitionInFlight)
                val finishedNow = prevShelfTransitionInFlight && !shelfTransitionInFlight
                prevShelfTransitionInFlight = shelfTransitionInFlight
                if (finishedNow) {
                    onVisualStateChanged()
                }
            }
            var shelfVisualEffectInitialized by remember { mutableStateOf(false) }
            LaunchedEffect(
                viewModeName,
                browseModeName,
                selectedShelf,
                selectedTab,
                sortMode,
                searchExpanded,
                searchQuery,
                isSelectionMode,
                selectedBookIds.size,
            ) {
                if (!shelfVisualEffectInitialized) {
                    shelfVisualEffectInitialized = true
                    return@LaunchedEffect
                }
                if (!shelfTransitionInFlight) {
                    onVisualStateChanged()
                }
            }
            val isLightTheme = palette.isLight
            val shelfTabOvershootState = LocalTabOvershootFractionState.current

            Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0.2f),
            ) {
            val shelfGridMorphLayer = rememberGraphicsLayer()
            val shelfGridCacheState = remember {
                object {
                    var valid = false
                    var w = 0
                    var h = 0
                    var light = false
                    var sig = 0
                }
            }
            val shelfPagerTransitioningState = LocalPagerTransitioningState.current
            val shelfGridContentBaseSig = (shelfSwitchKey.hashCode() * 31 +
                System.identityHashCode(books)) * 31 + currentPagerHandle.settledPage
            shelfSwitchTransition.AnimatedContent(
                transitionSpec = {
                    if (!resolvedIsVisibleState.value) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val tabDir = targetState.tabIndex.compareTo(initialState.tabIndex)
                        if (tabDir != 0) {
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.82f,
                                stiffness = 460f,
                                visibilityThreshold = IntOffset(1, 1),
                            )
                            // 采用 100% 不透明度纯水平位移切换分类页，避免 fadeIn/fadeOut 半透明交叉时底层瀑布流透过书籍封面闪现
                            if (tabDir > 0) {
                                slideInHorizontally(slideSpec) { w -> w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> -w }
                            } else {
                                slideInHorizontally(slideSpec) { w -> -w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> w }
                            }
                        } else {
                            (fadeIn(animationSpec = tween(210)) +
                                scaleIn(initialScale = 0.98f, animationSpec = tween(210))) togetherWith
                                fadeOut(animationSpec = tween(140))
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val morph = shelfHomeMorphState
                        if (morph != null && morph.isActiveState.value) {
                            val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                            val rawA = ((clampedT - 0.30f) / 0.70f).coerceIn(0f, 1f)
                            val smoothA = rawA * rawA * (3f - 2f * rawA)
                            alpha = smoothA
                            val s = 0.965f + 0.035f * smoothA
                            scaleX = s
                            scaleY = s
                            translationY = (1f - smoothA) * with(shelfDensity) { 28.dp.toPx() }
                            translationX = 0f
                        } else {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationY = 0f
                            translationX = (shelfTabOvershootState?.value ?: 0f) * size.width
                        }
                    }
                    .drawWithContent {
                        val morph = shelfHomeMorphState
                        if (morph != null && morph.isActiveState.value) {
                            val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                            if (clampedT <= 0.30f) return@drawWithContent
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            val sig = shelfGridContentBaseSig * 31 + CoverAssetCache.versionTick
                            if (wPx > 0 && hPx > 0) {
                                if (!shelfGridCacheState.valid ||
                                    shelfGridCacheState.w != wPx ||
                                    shelfGridCacheState.h != hPx ||
                                    shelfGridCacheState.light != isLightTheme ||
                                    shelfGridCacheState.sig != sig
                                ) {
                                    shelfGridMorphLayer.record(size = androidx.compose.ui.unit.IntSize(wPx, hPx)) {
                                        this@drawWithContent.drawContent()
                                    }
                                    shelfGridCacheState.valid = true
                                    shelfGridCacheState.w = wPx
                                    shelfGridCacheState.h = hPx
                                    shelfGridCacheState.light = isLightTheme
                                    shelfGridCacheState.sig = sig
                                }
                                drawLayer(shelfGridMorphLayer)
                                return@drawWithContent
                            }
                        }
                        this@drawWithContent.drawContent()
                    },
            ) { renderTarget ->
                val renderCacheKey = "${renderTarget.selectedShelf}::${renderTarget.selectedTab}"
                val targetPagerHandle = tabPagerHandles.getOrPut(renderCacheKey) {
                    ShelfBookGridPagerHandle()
                }
                val targetListPagerHandle = tabListPagerHandles.getOrPut(renderCacheKey) {
                    ShelfBookGridPagerHandle()
                }
                val isCurrentRenderTarget = renderTarget == latestShelfSwitchKeyState.value
                val renderBlocks = if (isCurrentRenderTarget) {
                    latestSortedBlocksState.value
                } else {
                    blocksByTabCache[renderCacheKey] ?: emptyList()
                }
                val renderIsEmpty = renderBlocks.isEmpty()
                if (renderIsEmpty) {
                    if (isBooksLoading && books.isEmpty()) {
                        Spacer(modifier = Modifier.fillMaxSize())
                    } else {
                        val emptyPlaceholderDensity = LocalDensity.current
                        EmptyShelfPlaceholder(
                            palette = palette,
                            backdrop = null,
                            isAllShelf = renderTarget.selectedShelf == DEFAULT_SHELF_NAME &&
                                (books.isEmpty() || renderTarget.selectedTab == DEFAULT_SHELF_NAME),
                            hasSearchQuery = searchQuery.isNotBlank(),
                            onClearSearch = { searchQuery = "" },
                            onImportFiles = onImportFilesClick,
                            onImportFolder = onImportFolderClick,
                            activeFilterTab = renderTarget.selectedTab,
                            shelfHasAnyBooks = shelfScopedBooks.isNotEmpty(),
                            onSwitchToAllTab = { selectedTab = DEFAULT_SHELF_NAME },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topEdgeClearance, bottom = bottomClearanceDp)
                                .offset {
                                    val shiftPx = with(emptyPlaceholderDensity) { searchSlotHeightDp.toPx() } *
                                        searchExpandAnim.value.coerceIn(0f, 1f)
                                    IntOffset(0, shiftPx.roundToInt())
                                },
                        )
                    }
                } else {
                    when (renderTarget.viewMode) {
                        ShelfViewMode.Grid3 -> {
                            if (renderTarget.browseMode == ShelfBrowseMode.ContinuousScroll) {
                                ShelfGridContinuousScroll(
                                    blocks = renderBlocks,
                                    containerWidthDp = shelfRootWidthDp,
                                    containerHeightDp = shelfRootHeightDp,
                                    topInset = topInset,
                                    topEdgeClearance = topEdgeClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                )
                            } else {
                                ShelfBookGridPager(
                                    blocks = renderBlocks,
                                    recentImportArrival = recentImportArrival,
                                    handle = targetPagerHandle,
                                    containerWidthDp = shelfRootWidthDp,
                                    containerHeightDp = shelfRootHeightDp,
                                    shelfBoxTopInRootPx = shelfRootTopInRootPx,
                                    topEdgeClearance = topEdgeClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    topInset = topInset,
                                    bottomInset = bottomInset,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    onVisualStateChanged = onVisualStateChanged,
                                )
                            }
                        }

                        ShelfViewMode.ListView -> {
                            val onEditMetaItem = remember {
                                { book: BookEntry -> editingBook = book }
                            }
                            if (renderTarget.browseMode == ShelfBrowseMode.ContinuousScroll) {
                                ShelfListContinuousScroll(
                                    blocks = renderBlocks,
                                    containerHeightDp = shelfRootHeightDp,
                                    topInset = topInset,
                                    topEdgeClearance = topEdgeClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    onEditMeta = onEditMetaItem,
                                )
                            } else {
                                ShelfListVerticalPager(
                                    blocks = renderBlocks,
                                    recentImportArrival = recentImportArrival,
                                    handle = targetListPagerHandle,
                                    containerHeightDp = shelfRootHeightDp,
                                    topEdgeClearance = topEdgeClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    onEditMeta = onEditMetaItem,
                                    onVisualStateChanged = onVisualStateChanged,
                                    topInset = topInset,
                                )
                            }
                        }
                    }
                }
            }
            }
            }

            // 书架现已采用苹果风连续竖向滚动（直接滑至底部液态玻璃 Dock 后方），隐藏书架页翻页小箭头
            val sharedChevronHost = LocalSharedPagerChevronHost.current
            if (sharedChevronHost != null) {
                SideEffect {
                    sharedChevronHost.tab1.visible = false
                }
            }
            }
            }

            // 1.5 状态栏柔和渐隐遮罩（统一 StatusBarEdgeVeil；当根壳 MainUnifiedStatusBarEdgeVeilHost 接管时跳过防叠层）
            if (!com.squartor.reader.ui.glass.LocalRootHandlesStatusBarScrim.current) {
                StatusBarEdgeVeil(
                    topInset = topInset,
                    palette = palette,
                    extraFadeDp = 36.dp,
                    surfaceColor = if (palette.isLight) Color.Black else shelfCanvasBackground,
                    peakAlphaOverride = if (palette.isLight) 0.22f else 0.38f,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(1.1f),
                )
            }

            // 2. 悬浮在 Kyant0 Backdrop 之上的 iOS 27 Beta 1 顶部液态玻璃控制栏 + 搜索滤书条 + 可拖动分段胶囊栏
            CompositionLocalProvider(
                LocalKyantBackdrop provides (if (useKyantShelfChrome) effectiveShelfKyantBackdrop else null),
            ) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2.0f)
                    .fillMaxWidth()
                    .padding(top = topInset + 10.dp),
            ) {
                run {
                    val topPillHeight = 44.dp
                    val titleFontSp = 19.5.sp
                    val titleHorizPad = 15.5.dp
                    val onExitSelectionClick = remember(haptics) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            batchDeleteArmed = false
                            forceSelectionMode = false
                            selectedBookIds = emptySet()
                        }
                    }
                    val wholeActionPillVisibilityProvider = remember {
                        {
                            val sortVis = if (showSortMenu) 0f else sortOrbVisibility
                            val moreVis = if (showMoreMenu) 0f else moreOrbVisibility
                            minOf(sortVis, moreVis)
                        }
                    }
                    val leftShelfPillVisibilityProvider = remember {
                        {
                            shelfOrbVisibility
                        }
                    }
                    val onShelfPillPlaced = remember {
                        { coords: LayoutCoordinates ->
                            shelfAnchorCoords[0] = coords
                        }
                    }
                    val onShelfAnchorBounds = remember {
                        { rect: Rect ->
                            shelfExactAnchorRect = rect
                        }
                    }
                    val onShelfPillClick = remember {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            shelfAnchorRect = shelfExactAnchorRect
                                ?: shelfAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                            showSortMenu = false
                            showMoreMenu = false
                            showShelfMenu = true
                        }
                    }
                    val onSearchButtonClick = remember<() -> Unit>(
                        haptics,
                        focusManager,
                        softwareKeyboardController,
                    ) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (searchExpanded) {
                                searchQuery = ""
                                searchExpanded = false
                                focusManager.clearFocus(force = true)
                                softwareKeyboardController?.hide()
                            } else {
                                searchExpanded = true
                            }
                        }
                    }
                    val onWholeActionPillPlaced = remember {
                        { coords: LayoutCoordinates ->
                            sortAnchorCoords[0] = coords
                            moreAnchorCoords[0] = coords
                        }
                    }
                    val onWholeActionAnchorBounds = remember {
                        { rect: Rect ->
                            actionExactAnchorRect = rect
                        }
                    }
                    val onSortButtonClick = remember {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sortAnchorRect = actionExactAnchorRect
                                ?: sortAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                            showShelfMenu = false
                            showMoreMenu = false
                            showSortMenu = true
                        }
                    }
                    val onMoreButtonClick = remember {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            moreAnchorRect = actionExactAnchorRect
                                ?: moreAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                            showShelfMenu = false
                            showSortMenu = false
                            showMoreMenu = true
                        }
                    }
                    val restingTopIconTint = if (palette.isLight) palette.text else palette.text.copy(alpha = 0.72f)
                    val actionPillItems = buildList {
                        if (!isSelectionMode) {
                            add(
                                ShelfActionPillItem(
                                    key = "search",
                                    icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = if (searchExpanded) "收起搜索" else "搜索书架",
                                    tint = if (searchExpanded || searchQuery.isNotBlank()) accentOnGlass else restingTopIconTint,
                                    animateIconChange = true,
                                    onClick = onSearchButtonClick,
                                ),
                            )
                            add(
                                ShelfActionPillItem(
                                    key = "sort",
                                    icon = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "排序方式",
                                    tint = restingTopIconTint,
                                    onClick = onSortButtonClick,
                                ),
                            )
                        }
                        add(
                            ShelfActionPillItem(
                                key = "more",
                                icon = Icons.Rounded.MoreHoriz,
                                contentDescription = "更多操作",
                                tint = restingTopIconTint,
                                onClick = onMoreButtonClick,
                            ),
                        )
                    }
                    val leftShelfPillHidden = showShelfMenu || showCreateShelfDialog || shelfPopoverPresenting
                    val actionPillHidden = showSortMenu || sortPopoverPresenting || showMoreMenu || morePopoverPresenting
                    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
                    val renderSecondaryChrome: @Composable (GlassBackdrop?, com.kyant.backdrop.Backdrop?) -> Unit = { vitroBg, kyantBg ->
                        CompositionLocalProvider(
                            LocalKyantBackdrop provides kyantBg,
                            com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides shelfPreBlurredHolders,
                            com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides shelfPreBlurredLayers,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                ShelfSearchFilterSlot(
                                    targetSearchVisible = targetSearchVisible,
                                    searchExpandAnim = searchExpandAnim,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = { searchQuery = it },
                                    focusRequester = focusRequester,
                                    palette = palette,
                                    accentOnGlass = accentOnGlass,
                                    headerBackdrop = vitroBg,
                                    suspendBlurState = shelfEffectiveSuspendBlurState,
                                )

                                if (sharedTopChromeHost == null) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    ShelfFilterCapsuleTrack(
                                        tabs = tabs,
                                        selectedTab = selectedTab,
                                        customShelves = emptyList(),
                                        books = shelfScopedBooks,
                                        palette = palette,
                                        accentOnGlass = accentOnGlass,
                                        tabPillBackdrop = vitroBg,
                                        suspendBlurState = shelfEffectiveSuspendBlurState,
                                        onSelectTab = { tab ->
                                            selectedTab = tab
                                            forceSelectionMode = false
                                            selectedBookIds = emptySet()
                                        },
                                        onRequestDeleteShelf = { tab ->
                                            shelfPendingDelete = tab
                                        },
                                    )
                                }
                            }
                        }
                    }
                    val renderSeriesModal: @Composable (GlassBackdrop?) -> Unit = { modalBackdrop ->
                        ShelfSeriesModalOverlay(
                            activeSeriesBlockState = activeSeriesBlockState,
                            retainedSeriesBlockState = retainedSeriesBlockState,
                            activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                            seriesOriginRect = null,
                            seriesOriginRectState = seriesOriginRectState,
                            isFromCompactList = viewMode == ShelfViewMode.ListView,
                            onClearSeriesOriginRect = { seriesOriginRectState.value = null },
                            activeSeriesBoundsT = activeSeriesBoundsT,
                            activeSeriesSlotAlpha = activeSeriesSlotAlpha,
                            seriesLiveState = seriesLiveState,
                            seriesActionTargetBookState = seriesActionTargetBookState,
                            shelfBlockOriginCoords = shelfBlockOriginCoords,
                            seriesTileCoverCoords = seriesTileCoverCoords,
                            seriesModalViewportCoords = seriesModalViewportCoords,
                            preparedThumbCache = preparedThumbCache,
                            sortedBlocks = sortedBlocks,
                            resolvedAccelerateSeriesCloseState = resolvedAccelerateSeriesCloseState,
                            resolvedIsReaderOverlayActiveState = resolvedIsReaderOverlayActiveState,
                            activeScreenBackdrop = modalBackdrop,
                            palette = palette,
                            accentOnGlass = accentOnGlass,
                            topInset = topInset,
                            bottomInset = bottomInset,
                            powerSave = powerSave,
                            onReorderSeriesBooks = mergedReorderSeriesBooks,
                            onRemoveFromSeries = onRemoveFromSeries,
                            onRestartReading = onRestartReading,
                            onGroupSeries = mergedGroupSeries,
                            onLaunchBook = { b, r, k -> launchBook(b, r, k) },
                            onEditBook = { editingBook = it },
                            seriesDrawerGridModeState = seriesDrawerGridModeState,
                            onPersistSeriesDrawerGridMode = onPersistSeriesDrawerGridMode,
                        )
                    }
                    val renderShelfDialogs: @Composable (GlassBackdrop?) -> Unit = { modalBackdrop ->
                        ShelfManagementDialogsAndSheets(
                            editingBook = editingBook,
                            onEditingBookChange = { editingBook = it },
                            createShelfRendered = createShelfRendered,
                            showCreateShelfDialog = showCreateShelfDialog,
                            onShowCreateShelfDialogChange = { show ->
                                if (show) {
                                    shelfAnchorRect = shelfAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                }
                                showCreateShelfDialog = show
                            },
                            createShelfVisibleState = createShelfVisibleState,
                            shelfPendingDelete = shelfPendingDelete,
                            onShelfPendingDeleteChange = { shelfPendingDelete = it },
                            showMoveShelfSheet = showMoveShelfSheet,
                            onShowMoveShelfSheetChange = { showMoveShelfSheet = it },
                            showGroupSeriesDialog = showGroupSeriesDialog,
                            onShowGroupSeriesDialogChange = { showGroupSeriesDialog = it },
                            selectedTab = selectedShelf,
                            onSelectedTabChange = { selectedShelf = it },
                            selectedBookIds = selectedBookIds,
                            onClearSelection = {
                                batchDeleteArmed = false
                                forceSelectionMode = false
                                selectedBookIds = emptySet()
                            },
                            books = books,
                            customShelves = customShelves,
                            palette = palette,
                            accentOnGlass = accentOnGlass,
                            activeScreenBackdrop = if (!useRealtimeBackdrop) null else modalBackdrop,
                            onUpdateBookMeta = onUpdateBookMeta,
                            onAddShelf = onAddShelf,
                            onDeleteShelf = onDeleteShelf,
                            onMoveBooksToShelf = onMoveBooksToShelf,
                            onGroupSeries = onGroupSeries,
                            onDeleteBooks = onDeleteBooks,
                            onRestartReading = onRestartReading,
                            onMarkBookFinished = onMarkBookFinished,
                        )
                    }
                    if (sharedTopChromeHost != null) {
                        val chromeVitro = if (!useRealtimeBackdrop) null else (rootVitroBackdrop ?: activeScreenBackdrop)
                        val latestRenderSeriesModal = rememberUpdatedState(renderSeriesModal)
                        val latestRenderShelfDialogs = rememberUpdatedState(renderShelfDialogs)
                        val latestChromeVitro = rememberUpdatedState(chromeVitro)
                        val latestFilterMorphProps = rememberUpdatedState(
                            Triple(tabs, selectedTab, shelfScopedBooks),
                        )
                        val stableFilterTrackMorphSlot = remember(sharedTopChromeHost) {
                            @Composable { livePalette: AppPalette ->
                                val triple = latestFilterMorphProps.value
                                ShelfFilterMorphPreview(
                                    tabs = triple.first,
                                    selectedTab = triple.second,
                                    books = triple.third,
                                    palette = livePalette,
                                )
                            }
                        }
                        val latestShelfSecondaryProps = rememberUpdatedState(
                            Triple(tabs, selectedTab, shelfScopedBooks),
                        )
                        val latestShelfAccentOnGlass = rememberUpdatedState(accentOnGlass)
                        val latestShelfPreBlurredHolders = rememberUpdatedState(shelfPreBlurredHolders)
                        val latestShelfPreBlurredLayers = rememberUpdatedState(shelfPreBlurredLayers)
                        val latestShelfKyantForSecondary = rememberUpdatedState(
                            if (useKyantShelfChrome) (rootKyantBackdropForChrome ?: effectiveShelfKyantBackdrop) else null,
                        )
                        val stableShelfSecondaryBarSlot = remember(sharedTopChromeHost) {
                            @Composable { livePalette: AppPalette, liveVitroBg: GlassBackdrop?, liveSuspended: Boolean ->
                                val (curTabs, curSelectedTab, curBooks) = latestShelfSecondaryProps.value
                                val suspendState = rememberUpdatedState(liveSuspended || shelfEffectiveSuspendBlurState.value)
                                CompositionLocalProvider(
                                    LocalKyantBackdrop provides latestShelfKyantForSecondary.value,
                                    com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides latestShelfPreBlurredHolders.value,
                                    com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides latestShelfPreBlurredLayers.value,
                                ) {
                                    ShelfFilterCapsuleTrack(
                                        tabs = curTabs,
                                        selectedTab = curSelectedTab,
                                        customShelves = emptyList(),
                                        books = curBooks,
                                        palette = livePalette,
                                        accentOnGlass = latestShelfAccentOnGlass.value,
                                        tabPillBackdrop = liveVitroBg,
                                        suspendBlurState = suspendState,
                                        onSelectTab = { tab ->
                                            selectedTab = tab
                                            forceSelectionMode = false
                                            selectedBookIds = emptySet()
                                        },
                                        onRequestDeleteShelf = { tab ->
                                            shelfPendingDelete = tab
                                        },
                                        suppressOuterGlass = true,
                                    )
                                }
                            }
                        }
                        val stableShelfSecondaryOffsetProvider = remember(searchExpandAnim, searchSlotHeightDp) {
                            { searchSlotHeightDp.value * searchExpandAnim.value.coerceIn(0f, 1f) }
                        }
                        val stableSeriesModalSlot = remember(sharedTopChromeHost) {
                            @Composable {
                                latestRenderSeriesModal.value(latestChromeVitro.value)
                            }
                        }
                        val stableShelfDialogsSlot = remember(sharedTopChromeHost) {
                            @Composable {
                                latestRenderShelfDialogs.value(latestChromeVitro.value)
                            }
                        }
                        // Read ALL dialog states in the composition body BEFORE SideEffect so Compose
                        // subscribes ShelfScreen to every dialog transition (reads exclusively inside
                        // SideEffect do NOT trigger recomposition, which previously prevented `合并系列` /
                        // `移至书架` / `编辑` from mounting `MainShelfDialogsSlot` until another state changed!).
                        val hasActiveShelfDialog = editingBook != null ||
                            createShelfRendered ||
                            shelfPendingDelete != null ||
                            showMoveShelfSheet ||
                            showGroupSeriesDialog
                        val shelfMiniDockSelectedIdx = tabs.indexOf(selectedTab).coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                        val latestShelfTabsForMini = rememberUpdatedState(tabs)
                        val stableShelfMiniDockSelectIndex = remember {
                            { idx: Int ->
                                val targetTab = latestShelfTabsForMini.value.getOrNull(idx)
                                if (targetTab != null) {
                                    selectedTab = targetTab
                                    forceSelectionMode = false
                                    selectedBookIds = emptySet()
                                }
                            }
                        }
                        val shelfMiniDockVisibleNow = !isSelectionMode && !searchExpanded
                        LaunchedEffect(selectedTab, searchExpanded, isSelectionMode, browseMode) {
                            if (sharedTopChromeHost.mainDockScrollHidden) {
                                sharedTopChromeHost.mainDockScrollHidden = false
                            }
                        }
                        SideEffect {
                            sharedTopChromeHost.tab1AccentColor = accentOnGlass
                            sharedTopChromeHost.tab1CountText = "${filteredBooks.size} 本"
                            sharedTopChromeHost.tab1ShelfLabel = selectedShelfLabel
                            sharedTopChromeHost.tab1OnLeftPillClick = onShelfPillClick
                            sharedTopChromeHost.tab1OnLeftPillPlaced = onShelfPillPlaced
                            sharedTopChromeHost.tab1OnLeftAnchorBounds = onShelfAnchorBounds
                            sharedTopChromeHost.tab1LeftPillHidden = leftShelfPillHidden
                            sharedTopChromeHost.tab1LeftPillVisibilityProvider = leftShelfPillVisibilityProvider
                            sharedTopChromeHost.tab1IsSelectionMode = isSelectionMode
                            sharedTopChromeHost.tab1SelectedCount = selectedBookIds.size
                            sharedTopChromeHost.tab1OnExitSelection = onExitSelectionClick
                            sharedTopChromeHost.tab1ActionItems = actionPillItems
                            sharedTopChromeHost.tab1ActionPillHidden = actionPillHidden
                            sharedTopChromeHost.tab1ActionPillVisibilityProvider = wholeActionPillVisibilityProvider
                            sharedTopChromeHost.tab1OnActionPillPlaced = onWholeActionPillPlaced
                            sharedTopChromeHost.tab1OnActionAnchorBounds = onWholeActionAnchorBounds
                            sharedTopChromeHost.tab1MenuOpen = showShelfMenu || showCreateShelfDialog || showSortMenu || showMoreMenu
                            if (sharedTopChromeHost.tab1FilterTrackMorphContent !== stableFilterTrackMorphSlot) {
                                sharedTopChromeHost.tab1FilterTrackMorphContent = stableFilterTrackMorphSlot
                            }
                            if (sharedTopChromeHost.tab1ShelfSecondaryBarContent !== stableShelfSecondaryBarSlot) {
                                sharedTopChromeHost.tab1ShelfSecondaryBarContent = stableShelfSecondaryBarSlot
                            }
                            sharedTopChromeHost.tab1ShelfSecondaryBarVisible = true
                            sharedTopChromeHost.tab1ShelfSecondaryBarOffsetYDpProvider = stableShelfSecondaryOffsetProvider
                            sharedTopChromeHost.tab1MiniDockVisible = shelfMiniDockVisibleNow
                            sharedTopChromeHost.tab1MiniDockSelectedIndex = shelfMiniDockSelectedIdx
                            if (sharedTopChromeHost.tab1MiniDockOnSelectIndex !== stableShelfMiniDockSelectIndex) {
                                sharedTopChromeHost.tab1MiniDockOnSelectIndex = stableShelfMiniDockSelectIndex
                            }
                            sharedTopChromeHost.tab1FilterContentSignature =
                                (((((selectedShelf.hashCode() * 31 + selectedTab.hashCode()) * 31 + shelfScopedBooks.size) * 31 + tabs.size) * 31) +
                                    if (palette.isLight) 1 else 0) * 31 + palette.primary.toArgb()
                            if (sharedTopChromeHost.tab1SeriesModalContent !== stableSeriesModalSlot) {
                                sharedTopChromeHost.tab1SeriesModalContent = stableSeriesModalSlot
                            }
                            if (sharedTopChromeHost.tab1DialogsContent !== stableShelfDialogsSlot) {
                                sharedTopChromeHost.tab1DialogsContent = stableShelfDialogsSlot
                            }
                            sharedTopChromeHost.tab1HasActiveDialog = hasActiveShelfDialog
                        }
                        DisposableEffect(sharedTopChromeHost) {
                            onDispose {
                                sharedTopChromeHost.tab1FilterTrackMorphContent = null
                                sharedTopChromeHost.tab1ShelfSecondaryBarContent = null
                                sharedTopChromeHost.tab1ShelfSecondaryBarVisible = false
                                sharedTopChromeHost.tab1ShelfSecondaryBarOffsetYDpProvider = null
                                sharedTopChromeHost.tab1MiniDockVisible = false
                                sharedTopChromeHost.tab1MiniDockOnSelectIndex = null
                                sharedTopChromeHost.tab1SeriesModalContent = null
                                sharedTopChromeHost.tab1DialogsContent = null
                                sharedTopChromeHost.tab1HasActiveDialog = false
                            }
                        }
                        Spacer(modifier = Modifier.height(topPillHeight))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawWithContent {
                                    if (shelfHomeMorphState?.isActiveState?.value != true) {
                                        drawContent()
                                    }
                                },
                        ) {
                            renderSecondaryChrome(
                                shelfChromeVitroBackdrop,
                                if (useKyantShelfChrome) (rootKyantBackdropForChrome ?: effectiveShelfKyantBackdrop) else null,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(topPillHeight)
                                .zIndex(2f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .heightIn(min = 44.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val standaloneLeftVis = if (!isSelectionMode) leftShelfPillVisibilityProvider().coerceIn(0f, 1f) else 1f
                                val standaloneLeftAlpha = if (leftShelfPillHidden && standaloneLeftVis <= 0.01f) 0f else standaloneLeftVis
                                Box(
                                    modifier = Modifier
                                        .height(topPillHeight)
                                        .onPlaced { coords ->
                                            if (!isSelectionMode) {
                                                onShelfPillPlaced(coords)
                                            }
                                        }
                                        .graphicsLayer { alpha = standaloneLeftAlpha }
                                        .vitroInteractiveCard(
                                            shape = CircleShape,
                                            variant = Ios27GlassVariant.Chrome,
                                            palette = palette,
                                            backdrop = headerBackdrop,
                                            disableVitroBackdrop = headerBackdrop == null || shelfEffectiveSuspendBlurState.value || (leftShelfPillHidden && standaloneLeftVis <= 0.01f),
                                            verticalOnly = false,
                                            maxPullDp = 24.dp,
                                            useLayoutOffset = true,
                                            pressScaleTarget = 1.06f,
                                            showFingerHighlight = true,
                                            onClick = if (!isSelectionMode && !leftShelfPillHidden) onShelfPillClick else null,
                                        ),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(start = titleHorizPad, end = if (!isSelectionMode) 11.dp else titleHorizPad),
                                    ) {
                                        if (!isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(accentOnGlass),
                                            )
                                        }
                                        Text(
                                            text = if (isSelectionMode) "已选 ${selectedBookIds.size} 本" else "书架",
                                            color = palette.text,
                                            fontSize = titleFontSp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.4).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(11.dp)
                                                    .background(palette.text.copy(alpha = if (palette.isLight) 0.16f else 0.22f)),
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Text(
                                                    text = selectedShelfLabel,
                                                    color = palette.text.copy(alpha = if (palette.isLight) 0.70f else 0.78f),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                                    contentDescription = "切换书架",
                                                    tint = palette.text.copy(alpha = if (palette.isLight) 0.56f else 0.66f),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            ShelfUnifiedActionPillBar(
                                items = actionPillItems,
                                palette = palette,
                                height = topPillHeight,
                                vitroBackdrop = headerBackdrop,
                                suspended = shelfEffectiveSuspendBlurState.value,
                                wholePillVisibility = wholeActionPillVisibilityProvider,
                                wholePillHidden = actionPillHidden,
                                onWholePillPlaced = onWholeActionPillPlaced,
                            )
                        }
                        renderSecondaryChrome(
                            headerBackdrop,
                            if (useKyantShelfChrome) effectiveShelfKyantBackdrop else null,
                        )
                    }
                }
            }
            }

            ShelfHeaderMenus(
                sortMode = sortMode,
                onSelectSortMode = { sortMode = it },
                showSortMenu = showSortMenu,
                onDismissSortMenu = { showSortMenu = false },
                sortAnchorRect = actionExactAnchorRect ?: sortAnchorRect,
                onSortPresentingChanged = { sortPopoverPresenting = it },
                onSortOrbVisibilityChanged = { sortOrbVisibility = it },
                viewMode = viewMode,
                onSelectViewMode = {
                    viewModeName = it.name
                    onPersistViewMode(it.name)
                },
                browseMode = browseMode,
                onSelectBrowseMode = {
                    browseModeName = it.name
                    onPersistBrowseMode(it.name)
                },
                selectedShelf = selectedShelf,
                onSelectShelf = { shelf ->
                    selectedShelf = shelf
                    batchDeleteArmed = false
                    forceSelectionMode = false
                    selectedBookIds = emptySet()
                },
                onAddShelf = onAddShelf,
                onRenameShelf = onRenameShelf,
                showCreateShelfDialog = showCreateShelfDialog,
                onShowCreateShelfDialogChange = { show ->
                    if (show) {
                        shelfAnchorRect = shelfExactAnchorRect
                            ?: shelfAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                            ?: shelfAnchorRect
                    }
                    showCreateShelfDialog = show
                },
                showShelfMenu = showShelfMenu,
                onDismissShelfMenu = { showShelfMenu = false },
                shelfAnchorRect = shelfExactAnchorRect ?: shelfAnchorRect,
                shelfPopoverPresenting = shelfPopoverPresenting,
                onShelfPresentingChanged = { shelfPopoverPresenting = it },
                onShelfOrbVisibilityChanged = { shelfOrbVisibility = it },
                customShelves = customShelves,
                onRequestDeleteShelf = { targetShelf ->
                    onDeleteShelf(targetShelf)
                    if (selectedShelf == targetShelf) {
                        selectedShelf = DEFAULT_SHELF_NAME
                    }
                    if (selectedTab == targetShelf) {
                        selectedTab = DEFAULT_SHELF_NAME
                    }
                },
                showMoreMenu = showMoreMenu,
                onDismissMoreMenu = { showMoreMenu = false },
                moreAnchorRect = actionExactAnchorRect ?: moreAnchorRect,
                onMorePresentingChanged = { morePopoverPresenting = it },
                onMoreOrbVisibilityChanged = { moreOrbVisibility = it },
                accentOnGlass = accentOnGlass,
                palette = palette,
                activeScreenBackdrop = if (powerSave) null else (rootVitroBackdrop ?: activeScreenBackdrop),
            )
        }

        if (com.squartor.reader.LocalSharedTopChromeHost.current == null) {
            ShelfSeriesModalOverlay(
                activeSeriesBlockState = activeSeriesBlockState,
                retainedSeriesBlockState = retainedSeriesBlockState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesOriginRect = null,
                seriesOriginRectState = seriesOriginRectState,
                isFromCompactList = viewMode == ShelfViewMode.ListView,
                onClearSeriesOriginRect = { seriesOriginRectState.value = null },
                activeSeriesBoundsT = activeSeriesBoundsT,
                activeSeriesSlotAlpha = activeSeriesSlotAlpha,
                seriesLiveState = seriesLiveState,
                seriesActionTargetBookState = seriesActionTargetBookState,
                shelfBlockOriginCoords = shelfBlockOriginCoords,
                seriesTileCoverCoords = seriesTileCoverCoords,
                seriesModalViewportCoords = seriesModalViewportCoords,
                preparedThumbCache = preparedThumbCache,
                sortedBlocks = sortedBlocks,
                resolvedAccelerateSeriesCloseState = resolvedAccelerateSeriesCloseState,
                resolvedIsReaderOverlayActiveState = resolvedIsReaderOverlayActiveState,
                activeScreenBackdrop = if (powerSave) null else (rootVitroBackdrop ?: activeScreenBackdrop),
                palette = palette,
                accentOnGlass = accentOnGlass,
                topInset = topInset,
                bottomInset = bottomInset,
                powerSave = powerSave,
                onReorderSeriesBooks = mergedReorderSeriesBooks,
                onRemoveFromSeries = onRemoveFromSeries,
                onRestartReading = onRestartReading,
                onGroupSeries = mergedGroupSeries,
                onLaunchBook = { b, r, k -> launchBook(b, r, k) },
                onEditBook = { editingBook = it },
                seriesDrawerGridModeState = seriesDrawerGridModeState,
                onPersistSeriesDrawerGridMode = onPersistSeriesDrawerGridMode,
            )
        }

        if (com.squartor.reader.LocalSharedTopChromeHost.current == null) {
            ShelfManagementDialogsAndSheets(
                editingBook = editingBook,
                onEditingBookChange = { editingBook = it },
                createShelfRendered = createShelfRendered,
                showCreateShelfDialog = showCreateShelfDialog,
                onShowCreateShelfDialogChange = { showCreateShelfDialog = it },
                createShelfVisibleState = createShelfVisibleState,
                shelfPendingDelete = shelfPendingDelete,
                onShelfPendingDeleteChange = { shelfPendingDelete = it },
                showMoveShelfSheet = showMoveShelfSheet,
                onShowMoveShelfSheetChange = { showMoveShelfSheet = it },
                showGroupSeriesDialog = showGroupSeriesDialog,
                onShowGroupSeriesDialogChange = { showGroupSeriesDialog = it },
                selectedTab = selectedShelf,
                onSelectedTabChange = { selectedShelf = it },
                selectedBookIds = selectedBookIds,
                onClearSelection = {
                    batchDeleteArmed = false
                    forceSelectionMode = false
                    selectedBookIds = emptySet()
                },
                books = books,
                customShelves = customShelves,
                palette = palette,
                accentOnGlass = accentOnGlass,
                activeScreenBackdrop = null,
                onUpdateBookMeta = onUpdateBookMeta,
                onAddShelf = onAddShelf,
                onDeleteShelf = onDeleteShelf,
                onMoveBooksToShelf = onMoveBooksToShelf,
                onGroupSeries = onGroupSeries,
                onDeleteBooks = onDeleteBooks,
                onRestartReading = onRestartReading,
                onMarkBookFinished = onMarkBookFinished,
            )
        }
    }
}

@Composable
internal fun DitheredDockBottomThemeGlow(
    accentColor: Color,
    modifier: Modifier = Modifier,
    peakAlpha: Float = 0.085f,
) {
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
    }
    val shaderState = remember {
        object {
            var h = -1f
            var argb = 0
            var alphaKey = -1f
        }
    }
    androidx.compose.foundation.layout.Spacer(
        modifier = modifier.drawBehind {
            val h = size.height
            val w = size.width
            if (h <= 1f || w <= 1f) return@drawBehind
            val argb = accentColor.toArgb()
            if (shaderState.h != h || shaderState.argb != argb || shaderState.alphaKey != peakAlpha) {
                val r = android.graphics.Color.red(argb)
                val g = android.graphics.Color.green(argb)
                val b = android.graphics.Color.blue(argb)
                val c0 = android.graphics.Color.argb(0, r, g, b)
                val c1 = android.graphics.Color.argb((peakAlpha * 0.34f * 255f).roundToInt().coerceIn(0, 255), r, g, b)
                val c2 = android.graphics.Color.argb((peakAlpha * 255f).roundToInt().coerceIn(0, 255), r, g, b)
                paint.shader = android.graphics.LinearGradient(
                    0f,
                    0f,
                    0f,
                    h,
                    intArrayOf(c0, c1, c2),
                    floatArrayOf(0f, 0.56f, 1f),
                    android.graphics.Shader.TileMode.CLAMP,
                )
                shaderState.h = h
                shaderState.argb = argb
                shaderState.alphaKey = peakAlpha
            }
            drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        },
    )
}

@Composable
private fun ShelfActiveEffectsHost(
    resolvedIsActiveState: State<Boolean>,
    hasMenuOpen: Boolean,
    onDismissMenus: () -> Unit,
    isSelectionMode: Boolean,
    onBackSelectionMode: () -> Unit,
    searchExpanded: Boolean,
    onBackSearch: () -> Unit,
    selectedShelf: String,
    onActiveShelfChanged: (String?) -> Unit,
) {
    val isActive = resolvedIsActiveState.value
    BackHandler(enabled = isActive && hasMenuOpen, onBack = onDismissMenus)
    BackHandler(enabled = isActive && isSelectionMode, onBack = onBackSelectionMode)
    BackHandler(enabled = isActive && searchExpanded && !isSelectionMode, onBack = onBackSearch)
    val currentActiveShelfCallback by rememberUpdatedState(onActiveShelfChanged)
    LaunchedEffect(isActive, selectedShelf) {
        val target = if (isActive && selectedShelf != DEFAULT_SHELF_NAME) {
            selectedShelf
        } else {
            null
        }
        currentActiveShelfCallback(target)
    }
}
