package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.os.Build
import android.util.LruCache
import com.squartor.reader.ui.glass.glassLayerBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassLayerBackdrop
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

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
    onMoveBooksToShelves: ((Set<String>, Set<String>) -> Unit)? = null,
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
    sharedBackdrop: GlassSceneBackdrop? = null,
    requireDockBackdrop: Boolean = false,
    requireDockBackdropState: State<Boolean>? = null,
    onRegisterBoundsResolver: (((String) -> Rect?) -> Unit)? = null,
    onRegisterClosingAlphaResolver: (((String) -> Float) -> Unit)? = null,
    onRegisterSlotRestingAlphaResolver: (((String) -> Float) -> Unit)? = null,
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
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val launchTracker = LocalBookLaunchTracker.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val screenBackdrop = sharedBackdrop ?: rememberGlassSceneBackdrop()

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

    val shelfEffectiveSuspendBlurState = remember(resolvedSuspendChromeBlurState) {
        derivedStateOf {
            resolvedSuspendChromeBlurState.value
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
            // 搜索默认面向当前书架全部书籍，自动切到「全部」分组
            if (selectedTab != DEFAULT_SHELF_NAME) {
                selectedTab = DEFAULT_SHELF_NAME
            }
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
            val trimmedName = name.trim()
            if (activeKey != null && trimmedName.isNotEmpty()) {
                val nextKey = "series::${normalizeSeriesKey(normalizeSeriesBaseTitle(trimmedName))}"
                if (nextKey != activeKey) {
                    frozenOuterOrderKeysRef[0]?.let { frozen ->
                        frozenOuterOrderKeysRef[0] = frozen.map { if (it == activeKey) nextKey else it }
                    }
                }
            }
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
    val latestSortedBlocksForAlpha by rememberUpdatedState(sortedBlocks)
    val latestViewModeForAlpha by rememberUpdatedState(viewMode)
    val latestBrowseModeForAlpha by rememberUpdatedState(browseMode)
    val latestGridHandleForAlpha by rememberUpdatedState(currentGridPagerHandle)
    val latestListHandleForAlpha by rememberUpdatedState(currentListPagerHandle)
    DisposableEffect(onRegisterSlotRestingAlphaResolver) {
        onRegisterSlotRestingAlphaResolver?.invoke { bookId ->
            if (activeSeriesBlockKeyState.value != null ||
                latestBrowseModeForAlpha == ShelfBrowseMode.ContinuousScroll
            ) {
                1f
            } else {
                val slotsPerPage = if (latestViewModeForAlpha == ShelfViewMode.Grid3) 9 else 3
                val activeHandle = if (latestViewModeForAlpha == ShelfViewMode.Grid3) {
                    latestGridHandleForAlpha
                } else {
                    latestListHandleForAlpha
                }
                val idx = latestSortedBlocksForAlpha.indexOfFirst { block ->
                    block.books.any { it.id == bookId }
                }
                if (idx < 0) {
                    1f
                } else {
                    val pageIdx = idx / slotsPerPage
                    val below = (pageIdx - activeHandle.settledPage).coerceIn(0, 1).toFloat()
                    (1f - 0.30f * below).coerceIn(0.4f, 1f)
                }
            }
        }
        onDispose { }
    }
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
    // Legacy bottom floating shelf filter pill removed: bottom clearance aligns cleanly with Main Dock top
    val dockPillTopFromBottom = dockBottom + 62.dp
    val bottomClearanceDp = dockPillTopFromBottom + 16.dp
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
    // Keep screenBackdrop permanently attached so transitions between tabs never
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
    val headerBackdrop = rootVitroBackdrop ?: screenBackdrop
    val tabPillBackdrop = headerBackdrop

    CompositionLocalProvider(
        LocalVitroBackdrop provides (rootVitroBackdrop ?: activeScreenBackdrop),
        LocalGlassSurfaceDark provides !palette.isLight,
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
        // Preserve the exact original waterfall header height (`straddleCenterDp + 44.dp`) and Row 1
        // top alignment so the cover waterfall never elongates past the straddling Mini-Dock capsule,
        // while the aurora silk wave undulates purely inside the `[+22dp .. +44dp]` gap between capsule & covers.
        val straddleCenterDp = (shelfRootHeightDp * 0.375f).coerceIn(300.dp, 340.dp)
        val headerHeightDp = straddleCenterDp + 44.dp
        val auroraWaveStartDp = straddleCenterDp + 22.dp
        val topBarBottomDp = topInset + 10.dp + 44.dp
        val stickyFilterTopDp = topBarBottomDp + SHELF_FILTER_STICKY_GAP_DP
        val expandedFilterPillTopDp = (straddleCenterDp - SHELF_FILTER_EXPANDED_HEIGHT_DP * 0.5f)
            .coerceAtLeast(stickyFilterTopDp + 1.dp)
        val headerBookTopSpacerDp = straddleCenterDp + 44.dp
        val straddleBottomClearanceDp = (headerHeightDp - expandedFilterPillTopDp + 14.dp).coerceAtLeast(60.dp)
        val stickyTopEdgeClearance = stickyFilterTopDp + SHELF_FILTER_STICKY_HEIGHT_DP + 10.dp
        // 书籍较少（无瀑布流头图）时由根壳 UnifiedFloatingBottomMiniDock 悬浮在底部主 Dock 上方 12.dp
        // （与发现页/统计页同位置、同液态玻璃材质），顶部不再占位，书架首行直接紧贴顶栏下方留白。
        val collapsedBookTopSpacerDp = topEdgeClearance
        val bottomFloatingFilterPillTopDp = (shelfRootHeightDp - dockBottom - 62.dp - 12.dp - MINI_DOCK_HEIGHT)
            .coerceAtLeast(stickyFilterTopDp + 1.dp)
        var measuredStraddleTopInRootPx by remember { mutableFloatStateOf(0f) }
        val straddleTopInRootPx = if (measuredStraddleTopInRootPx > 0f) {
            measuredStraddleTopInRootPx
        } else {
            shelfRootTopInRootPx + with(shelfDensity) { expandedFilterPillTopDp.toPx() }
        }
        val straddleToBottomDeltaYPx = with(shelfDensity) {
            (expandedFilterPillTopDp - bottomFloatingFilterPillTopDp).toPx()
        }.coerceAtMost(0f)
        val collapseDistancePx = with(shelfDensity) {
            (expandedFilterPillTopDp - stickyFilterTopDp).coerceAtLeast(1.dp).toPx()
        }
        val headerScrollState = remember { ShelfHeaderScrollState() }
        val hasWaterfallHeader = remember(shelfScopedBooks, readingStyle.hideR18InWaterfall) {
            shouldShowShelfWaterfallHeader(shelfScopedBooks, readingStyle.hideR18InWaterfall)
        }
        val prevWaterfallForStraddleFlightRef = remember { booleanArrayOf(hasWaterfallHeader) }
        val committedStraddleFlightEpochRef = remember { intArrayOf(0) }
        var straddleFlightFromBottomActive by remember { mutableStateOf(false) }
        val startingStraddleFlightFromBottom =
            resolvedIsActiveState.value &&
                !prevWaterfallForStraddleFlightRef[0] &&
                hasWaterfallHeader &&
                straddleToBottomDeltaYPx < -2f
        val straddleFlightFromBottomEpoch =
            committedStraddleFlightEpochRef[0] + if (startingStraddleFlightFromBottom) 1 else 0
        val effectiveStraddleFlightFromBottomActive =
            (straddleFlightFromBottomActive && hasWaterfallHeader) || startingStraddleFlightFromBottom
        SideEffect {
            if (prevWaterfallForStraddleFlightRef[0] != hasWaterfallHeader) {
                if (startingStraddleFlightFromBottom) {
                    committedStraddleFlightEpochRef[0] = straddleFlightFromBottomEpoch
                    straddleFlightFromBottomActive = true
                } else if (!hasWaterfallHeader) {
                    straddleFlightFromBottomActive = false
                }
                prevWaterfallForStraddleFlightRef[0] = hasWaterfallHeader
            }
        }
        val effectiveDockPillTopFromBottom = if (hasWaterfallHeader) {
            dockPillTopFromBottom
        } else {
            dockPillTopFromBottom + 12.dp + MINI_DOCK_HEIGHT
        }
        val effectiveBottomClearanceDp = effectiveDockPillTopFromBottom + 16.dp
        val hasSharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current != null
        val animatedFilterExpandedTopState = animateDpAsState(
            targetValue = if (hasWaterfallHeader || hasSharedTopChromeHost) expandedFilterPillTopDp else stickyFilterTopDp,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            label = "shelfFilterExpandedTopDp",
        )
        // 书架瀑布流取色始终锚定当前书架「在读」列表的第一本书（不跳过无封面书：无封面时回落主题色，与在读页 1:1 一致；
        // 仅在切换书架时变化，切换 在读/未读/全部 不变色）
        val shelfAccentSeedBook = remember(shelfScopedBooks, sortMode, readingStyle.hideR18InWaterfall) {
            val readingBooks = shelfScopedBooks.filter {
                (it.progress > 0.0 || it.lastReadAtMillis != null) && !it.isFinished
            }
            val readingBlocks = if (readingBooks.isNotEmpty()) {
                val raw = buildShelfBookBlocks(readingBooks)
                when (sortMode) {
                    ShelfSortMode.Recent -> raw.sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
                    ShelfSortMode.Title -> raw.sortedBy { it.title }
                    ShelfSortMode.Imported -> raw.sortedByDescending { it.importedAtMillis }
                    ShelfSortMode.Progress -> raw.sortedByDescending { it.progress }
                }
            } else {
                emptyList()
            }
            val firstReadingBook = readingBlocks
                .asSequence()
                .flatMap { it.books.asSequence() }
                .firstOrNull { !readingStyle.hideR18InWaterfall || !isLikelyR18Book(it) }
            firstReadingBook ?: pickShelfHeaderAccentSeedBook(shelfScopedBooks, readingStyle.hideR18InWaterfall)
        }
        // Pre-extract cover color for the active sort-leader book immediately, and warm top visible books
        // plus every custom shelf's seed book so sort & shelf switches land on Frame 0 with zero lag.
        LaunchedEffect(shelfAccentSeedBook?.id, shelfAccentSeedBook?.coverPath) {
            val seedBook = shelfAccentSeedBook ?: return@LaunchedEffect
            if (CoverAssetCache.getExtractedCoverColor(seedBook) == null) {
                CoverAssetCache.ensureColorLoaded(seedBook)
            }
        }
        LaunchedEffect(books, customShelves, sortedBlocks, readingStyle.hideR18InWaterfall) {
            val allShelfSeeds = buildList {
                sortedBlocks.asSequence()
                    .flatMap { it.books.asSequence() }
                    .filter { !it.coverPath.isNullOrBlank() && (!readingStyle.hideR18InWaterfall || !isLikelyR18Book(it)) }
                    .take(6)
                    .forEach { add(it) }
                pickShelfHeaderAccentSeedBook(books, readingStyle.hideR18InWaterfall)?.let { add(it) }
                for (shelf in customShelves) {
                    pickShelfHeaderAccentSeedBook(
                        books.filter { it.belongsToCustomShelf(shelf) },
                        readingStyle.hideR18InWaterfall,
                    )?.let { add(it) }
                }
            }.distinctBy { it.id }
            for (seed in allShelfSeeds) {
                if (CoverAssetCache.getExtractedCoverColor(seed) == null) {
                    CoverAssetCache.ensureColorLoaded(seed)
                }
            }
        }
        val extractedShelfSeed = CoverAssetCache.getExtractedCoverColor(shelfAccentSeedBook)
        val rawShelfPalette = remember(hasWaterfallHeader, extractedShelfSeed, palette) {
            if (hasWaterfallHeader && extractedShelfSeed != null) {
                com.squartor.reader.model.buildPaletteFromSeed(
                    seed = extractedShelfSeed,
                    isLight = palette.isLight,
                    label = "书架封面",
                    id = com.squartor.reader.model.AppThemeId.wallpaper,
                )
            } else {
                palette
            }
        }
        val rawShelfSeedColor = rawShelfPalette.primary
        val shelfWaterfallSeedColor by animateColorAsState(
            targetValue = rawShelfSeedColor,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "shelfWaterfallSeedColor",
        )
        val shelfPrimarySoftAnimated by animateColorAsState(
            targetValue = rawShelfPalette.primarySoft,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "shelfPrimarySoftAnimated",
        )
        val shelfAccentPalette = remember(rawShelfPalette, shelfWaterfallSeedColor, shelfPrimarySoftAnimated) {
            rawShelfPalette.copy(
                primary = shelfWaterfallSeedColor,
                primarySoft = shelfPrimarySoftAnimated,
            )
        }
        val shelfAccentOnGlass = remember(shelfAccentPalette) {
            com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(shelfAccentPalette)
        }
        val hasWaterfallHeaderFracState = animateFloatAsState(
            targetValue = if (hasWaterfallHeader) 1f else 0f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "shelfHasWaterfallHeaderFrac",
        )
        val readShelfWaterfallTopFrac = remember(collapseDistancePx, headerScrollState, hasWaterfallHeaderFracState) {
            {
                val headerVis = hasWaterfallHeaderFracState.value.coerceIn(0f, 1f)
                if (headerVis <= 0.001f) {
                    0f
                } else {
                    val scrollPx = headerScrollState.readScrollYPx(collapseDistancePx)
                    val t = (scrollPx / collapseDistancePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val easedOut = t * t * (3f - 2f * t)
                    ((1f - easedOut) * headerVis).coerceIn(0f, 1f)
                }
            }
        }
        val isShelfWaterfallTopActive by remember(readShelfWaterfallTopFrac) {
            derivedStateOf {
                readShelfWaterfallTopFrac() >= 0.45f
            }
        }
        // Trigger right-orb `+ -> ↑` strictly after the cover waterfall has visually faded out
        // (`progress >= 0.92` -> waterfall alpha < 0.018 — completely gone on screen, never on initial drag).
        val isShelfScrollToTopReady by remember(
            headerScrollState,
            collapseDistancePx,
            searchExpanded,
            isSelectionMode,
        ) {
            derivedStateOf {
                if (searchExpanded || isSelectionMode) return@derivedStateOf false
                val liveScrollPx = (headerScrollState.activeScrollPxProvider?.invoke() ?: 0f).coerceAtLeast(0f)
                liveScrollPx >= collapseDistancePx.coerceAtLeast(1f) * 0.92f
            }
        }
        val shelfWaterfallFlowBakeBucketState = remember { mutableIntStateOf(0) }
        SideEffect {
            headerScrollState.collapsibleHeaderEnabledState.value = true
        }
        var headerResetInitialized by remember { mutableStateOf(false) }
        LaunchedEffect(selectedShelf, selectedTab, viewMode, browseMode) {
            if (!headerResetInitialized) {
                headerResetInitialized = true
                return@LaunchedEffect
            }
            headerScrollState.stickyTuckRequestedState.value = false
            val prevScroll = headerScrollState.readScrollYPx(collapseDistancePx)
            if (prevScroll > 1f) {
                headerScrollState.handoffOffsetAnim.snapTo(prevScroll.coerceAtMost(collapseDistancePx))
                headerScrollState.handoffOffsetAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                )
            } else if (headerScrollState.handoffOffsetAnim.value > 0.5f) {
                headerScrollState.handoffOffsetAnim.snapTo(0f)
            }
        }
        LaunchedEffect(searchExpanded, isSelectionMode) {
            if (searchExpanded || isSelectionMode) {
                headerScrollState.stickyTuckRequestedState.value = false
            }
        }
        val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
        val latestLaunchBook by rememberUpdatedState { book: BookEntry, bounds: Rect? ->
            launchBook(book, bounds)
        }
        val latestToggleBlockSelection by rememberUpdatedState { block: ShelfBookBlock ->
            toggleBlockSelection(block)
        }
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
        val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
        val gridOnBlockClick = remember(haptics, sharedTopChromeHost) {
            { block: ShelfBookBlock, bounds: Rect? ->
                if (latestIsSelectionMode) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestToggleBlockSelection(block)
                } else if (block.books.size > 1) {
                    // Frame-0 atomic hollowing + synchronous MainShelfSeriesModalSlot mount:
                    // hide tapped stack & arm open/rendered callbacks immediately (no 1-frame SideEffect lag).
                    sharedTopChromeHost?.let { host ->
                        host.tab1SeriesModalSessionIdState.intValue += 1
                    }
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
                    latestLaunchBook(block.books.first(), bounds)
                }
            }
        }
        val gridOnBlockLongClick = remember(haptics) {
            { block: ShelfBookBlock ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                forceSelectionMode = true
                latestToggleBlockSelection(block)
            }
        }
        val activeShelfListRowMetrics = remember(
            shelfRootHeightDp,
            hasWaterfallHeader,
            stickyTopEdgeClearance,
            topEdgeClearance,
            collapsedBookTopSpacerDp,
            effectiveDockPillTopFromBottom,
            browseMode,
            headerBookTopSpacerDp,
        ) {
            val isContinuous = browseMode == ShelfBrowseMode.ContinuousScroll
            val listTopClearance = if (hasWaterfallHeader) {
                if (isContinuous) stickyTopEdgeClearance else topEdgeClearance
            } else {
                collapsedBookTopSpacerDp
            }
            computeShelfListRowMetrics(
                containerHeightDp = shelfRootHeightDp,
                topEdgeClearance = listTopClearance,
                dockPillTopFromBottom = effectiveDockPillTopFromBottom,
                isContinuousScroll = isContinuous,
                hasHeaderSpacer = hasWaterfallHeader,
                headerSpacerHeightDp = if (hasWaterfallHeader) headerBookTopSpacerDp else 0.dp,
            )
        }
        val renderSeriesModal: @Composable (GlassSceneBackdrop?) -> Unit = { modalBackdrop ->
            ShelfSeriesModalOverlay(
                activeSeriesBlockState = activeSeriesBlockState,
                retainedSeriesBlockState = retainedSeriesBlockState,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesOriginRect = null,
                seriesOriginRectState = seriesOriginRectState,
                isFromCompactList = viewMode == ShelfViewMode.ListView,
                listRowMetrics = activeShelfListRowMetrics,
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
                onReorderSeriesBooks = mergedReorderSeriesBooks,
                onRemoveFromSeries = onRemoveFromSeries,
                onRestartReading = onRestartReading,
                onGroupSeries = mergedGroupSeries,
                onLaunchBook = { b, r, k -> launchBook(b, r, k) },
                onEditBook = { editingBook = it },
                onUpdateBookMeta = onUpdateBookMeta,
                onMarkBookFinished = onMarkBookFinished,
                seriesDrawerGridModeState = seriesDrawerGridModeState,
                onPersistSeriesDrawerGridMode = onPersistSeriesDrawerGridMode,
            )
        }
        val renderShelfDialogs: @Composable (GlassSceneBackdrop?) -> Unit = { modalBackdrop ->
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
                displayBlocks = sortedBlocks,
                customShelves = customShelves,
                palette = palette,
                accentOnGlass = accentOnGlass,
                activeScreenBackdrop = modalBackdrop,
                onUpdateBookMeta = onUpdateBookMeta,
                onAddShelf = onAddShelf,
                onDeleteShelf = onDeleteShelf,
                onMoveBooksToShelf = onMoveBooksToShelf,
                onMoveBooksToShelves = onMoveBooksToShelves,
                onGroupSeries = onGroupSeries,
                onDeleteBooks = onDeleteBooks,
                onRestartReading = onRestartReading,
                onMarkBookFinished = onMarkBookFinished,
            )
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
            val shelfKyantBackdrop = rememberGlassLayerBackdrop()
            val effectiveShelfKyantBackdrop = shelfKyantBackdrop
            val shelfCanvasBackground = palette.unifiedCanvasBackground
            // 1. 书架舞台级 Vitro Backdrop（CompositingStrategy.Auto 零额外 VRAM FBO）+ 顶区专属硬件预模糊：
            //    始终绑定书架自身画布与滚动封面，供页内内联分段筛选栏与搜索栏走单趟 AGSL/毛玻璃渲染
            //    （彻底消除 Vitro AppearanceFollower 切主题 450ms 浅色滞留闪变，且零瀑布流串色）。
            // ShelfStraddlingStickyFilterPill is a sibling of IsolatedAmbientGlassContainer, so local
            // recording avoids ancestor rootBackdrop RenderNode cycles while giving its 52dp droplet real refraction.
            val needLocalShelfKyant = rootKyantBackdropForChrome == null || hasWaterfallHeader
            val shelfStageVitroBackdrop = activeScreenBackdrop
            val shelfHomeMorphState = LocalHomeShelfMorphState.current
            val shelfReadingStyle = LocalReadingStyle.current
            val shelfIsRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
            val shelfPreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
                blurLevel = shelfReadingStyle.glassBlurLevel,
                liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
            )
            val shelfPreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
                blurLevel = shelfReadingStyle.glassBlurLevel,
            )
            val parentPreBlurredHolders = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
            val parentPreBlurredLayers = com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers.current
            // 注意：ShelfScreen 位于 MainAppShell rootBackdrop 子树内部，严禁把祖先 rootPreBlur 传给书架内层
            // 控件（会触发 RenderNode 循环引用导致 libhwui prepareTreeImpl 栈溢出）。保持书架局部 shelfTopPreBlur，
            // 并收紧烘焙高度到 0.22f（覆盖顶栏与筛选条）与 28ms 节流（~36Hz），零循环且显著降低滚动 GPU 开销。
            val useShelfTopPreBlur = !shelfIsRobolectric &&
                shelfPreBlurScale > 0f &&
                shelfPreBlurDp > 0.01f
            val shelfTopPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
                enabled = useShelfTopPreBlur,
            )
            val shelfStageCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
            val waterfallVitroBackdrop = rememberGlassSceneBackdrop()
            val waterfallKyantBackdrop = rememberGlassLayerBackdrop()
            val waterfallTopPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
                enabled = useShelfTopPreBlur,
            )
            val waterfallStageCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
            LaunchedEffect(useShelfTopPreBlur, sharedTopChromeHost, targetSearchVisible, resolvedIsVisibleState) {
                if (!useShelfTopPreBlur) {
                    shelfTopPreBlur.releaseOffscreen()
                    waterfallTopPreBlur.releaseOffscreen()
                    return@LaunchedEffect
                }
                snapshotFlow {
                    val visible = resolvedIsVisibleState.value
                    val needShelfTop = visible && (sharedTopChromeHost == null || targetSearchVisible || searchExpandAnim.value > 0.004f)
                    val needWaterfallTop = visible && (hasWaterfallHeader || effectiveStraddleFlightFromBottomActive)
                    needShelfTop to needWaterfallTop
                }.distinctUntilChanged().collectLatest { (needShelfTop, needWaterfallTop) ->
                    if (!needShelfTop) shelfTopPreBlur.releaseOffscreen()
                    if (!needWaterfallTop) waterfallTopPreBlur.releaseOffscreen()
                }
            }
            DisposableEffect(shelfTopPreBlur, waterfallTopPreBlur) {
                onDispose {
                    shelfTopPreBlur.releaseOffscreen()
                    waterfallTopPreBlur.releaseOffscreen()
                }
            }
            val waterfallChromeVitroBackdrop = if (useShelfTopPreBlur && waterfallTopPreBlur.backdrop != null) {
                waterfallTopPreBlur.backdrop
            } else {
                waterfallVitroBackdrop
            }
            val waterfallPreBlurredHolders = remember(useShelfTopPreBlur, waterfallTopPreBlur, parentPreBlurredHolders) {
                if (useShelfTopPreBlur && waterfallTopPreBlur.backdrop != null) {
                    parentPreBlurredHolders + waterfallTopPreBlur
                } else {
                    parentPreBlurredHolders
                }
            }
            val waterfallPreBlurredLayers = remember(useShelfTopPreBlur, waterfallTopPreBlur, parentPreBlurredLayers) {
                if (useShelfTopPreBlur && waterfallTopPreBlur.backdrop != null) {
                    parentPreBlurredLayers + waterfallTopPreBlur.outputLayer
                } else {
                    parentPreBlurredLayers
                }
            }
            val straddlePillFadeSpanPx = with(shelfDensity) { SHELF_FILTER_FADE_SPAN_DP.toPx() }
            val straddlePillCollapseSpanPx = maxOf(collapseDistancePx, straddlePillFadeSpanPx)
            val hideStraddleForBottomDock = sharedTopChromeHost != null && !hasWaterfallHeader
            val isStraddlePillVisibleOnScroll: () -> Boolean = {
                if (!headerScrollState.collapsibleHeaderEnabledState.value) {
                    true
                } else {
                    headerScrollState.readScrollYPx(straddlePillCollapseSpanPx) < straddlePillFadeSpanPx
                }
            }
            val shouldRelayCoversAbovePill: () -> Boolean = {
                !shelfIsRobolectric &&
                    hasWaterfallHeader &&
                    !hideStraddleForBottomDock &&
                    !effectiveStraddleFlightFromBottomActive &&
                    isStraddlePillVisibleOnScroll()
            }
            val coversRelayLayer = rememberGraphicsLayer()
            val coversRelayedRef = remember { booleanArrayOf(false) }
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
            val parentScreenGazeState = LocalScreenPointerGazeState.current
            val localScreenGazeState = remember { ScreenPointerGazeState() }
            val activeScreenGazeState = parentScreenGazeState ?: localScreenGazeState
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (parentScreenGazeState == null) {
                            Modifier.observeScreenPointerGaze(localScreenGazeState)
                        } else {
                            Modifier
                        },
                    ),
            ) {
            IsolatedAmbientGlassContainer(
                backdrop = shelfStageVitroBackdrop,
                paletteBackgroundColor = shelfCanvasBackground,
                isolateBottomGlow = false,
                skipCornerGlowAndIsolation = false,
                skipTopBackgroundFill = true,
                fillFullHeightBackdropAlpha = { 0f },
                modifier = (if (needLocalShelfKyant) Modifier.glassLayerBackdrop(shelfKyantBackdrop) else Modifier)
                    .onGloballyPositioned { coords ->
                        shelfStageCoordsRef[0] = coords
                    }
                    .drawWithContent {
                        this@drawWithContent.drawContent()
                        if (useShelfTopPreBlur) {
                            val searchOpenFrac = searchExpandAnim.value.coerceIn(0f, 1f)
                            val searchBackdropActive = targetSearchVisible || searchOpenFrac > 0.004f
                            // Under the root shell (`sharedTopChromeHost != null`), `shelfTopPreBlur` is
                            // consumed strictly by `ShelfSearchFilterSlot`; skip 16ms/84ms Gaussian bakes
                            // completely whenever Shelf search is closed.
                            if (sharedTopChromeHost == null || searchBackdropActive) {
                                val topRegionFraction = if (searchBackdropActive) 0.34f else 0.24f
                                val scrollTick = headerScrollState.scrollBakeTickPx.floatValue.roundToInt().toLong()
                                val scrollPxNow = headerScrollState.readScrollYPx(collapseDistancePx)
                                val waterfallVisibleNow = hasWaterfallHeader &&
                                    scrollPxNow < collapseDistancePx * 0.96f
                                val flowBakeBucket = if (waterfallVisibleNow) {
                                    shelfWaterfallFlowBakeBucketState.intValue.toLong() and 0xFFFFL
                                } else {
                                    0L
                                }
                                val filterKey = shelfReadingStyle.activeWaterfallFilter(palette.isLight).ordinal.toLong()
                                val topSig = ((((((((if (palette.isLight) 1L else 0L) * 31L +
                                    (if (hasWaterfallHeader) 1L else 0L)) * 31L +
                                    palette.primary.toArgb().toLong()) * 31L +
                                    shelfWaterfallSeedColor.toArgb().toLong()) * 31L +
                                    (shelfPreBlurDp * 100f).roundToInt().toLong()) * 31L +
                                    (topRegionFraction * 100f).roundToInt().toLong()) * 31L +
                                    (if (searchBackdropActive) 1L else 0L)) * 31L +
                                    filterKey) * 31L +
                                    ((scrollTick and 0xFFFFL) xor (flowBakeBucket shl 16))
                                val forceImmediate = shelfRootPagerTransState?.value == true ||
                                    !resolvedIsVisibleState.value ||
                                    searchOpenFrac in 0.005f..0.995f ||
                                    effectiveStraddleFlightFromBottomActive ||
                                    !shelfTopPreBlur.hasBaked
                                val isScrollingNow = scrollPxNow > 1f
                                shelfTopPreBlur.bakeTopRegion(
                                    drawScope = this,
                                    sourceBackdrop = shelfStageVitroBackdrop,
                                    fullResBlurPx = shelfPreBlurDp.dp.toPx(),
                                    downsampleScale = shelfPreBlurScale,
                                    heightFraction = topRegionFraction,
                                    sourceCoords = shelfStageCoordsRef[0],
                                    minBakeIntervalMs = when {
                                        forceImmediate -> 0L
                                        isScrollingNow -> 16L
                                        shelfFilterSlidingRef[0] -> 32L
                                        else -> 84L
                                    },
                                    contentSignature = topSig,
                                )
                            }
                        }
                    },
                renderAmbientBackground = false,
                ambientBackground = {},
            ) {
            val darkTopCoolBlackHeightPx = with(shelfDensity) { (topInset + 148.dp).toPx() }
            val darkTopCoolBlackBrush = remember(palette.isLight, darkTopCoolBlackHeightPx) {
                if (palette.isLight || darkTopCoolBlackHeightPx <= 1f) {
                    null
                } else {
                    val coolBlack = Color(0xFF0C0C11)
                    Brush.verticalGradient(
                        0.00f to coolBlack,
                        0.42f to coolBlack.copy(alpha = 0.94f),
                        0.72f to coolBlack.copy(alpha = 0.42f),
                        1.00f to Color.Transparent,
                        startY = 0f,
                        endY = darkTopCoolBlackHeightPx,
                    )
                }
            }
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
            Box(modifier = Modifier.fillMaxSize()) {
                // Layer 1 (z = 0.05f): Unified canvas + Adaptive Flowing Bookshelf Parallax Header.
                // Records its own acyclic `waterfallVitroBackdrop` / `waterfallKyantBackdrop` +
                // `waterfallTopPreBlur` so the straddling Mini-Dock refracts ONLY the waterfall & canvas
                // while visually sitting STRICTLY BELOW the rising book covers (zero RenderNode cycle!).
                val lastWaterfallSnapshotRef = remember {
                    object {
                        var shelf: String = selectedShelf
                        var books: List<BookEntry> = shelfScopedBooks
                        var seedColor: Color = rawShelfSeedColor
                    }
                }
                if (hasWaterfallHeader) {
                    lastWaterfallSnapshotRef.shelf = selectedShelf
                    lastWaterfallSnapshotRef.books = shelfScopedBooks
                    lastWaterfallSnapshotRef.seedColor = rawShelfSeedColor
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(0.05f)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                waterfallStageCoordsRef[0] = coords
                            }
                        }
                        .drawWithContent {
                            this@drawWithContent.drawContent()
                            val bakeWaterfallPreBlur = useShelfTopPreBlur &&
                                !hideStraddleForBottomDock &&
                                (isStraddlePillVisibleOnScroll() || effectiveStraddleFlightFromBottomActive)
                            if (bakeWaterfallPreBlur) {
                                val searchOpenFrac = searchExpandAnim.value.coerceIn(0f, 1f)
                                val searchBackdropActive = targetSearchVisible || searchOpenFrac > 0.004f
                                val wfRegionFraction = when {
                                    effectiveStraddleFlightFromBottomActive -> 1.0f
                                    searchBackdropActive -> 0.54f
                                    else -> 0.48f
                                }
                                val scrollTick = headerScrollState.scrollBakeTickPx.floatValue.roundToInt().toLong()
                                val scrollPxNow = headerScrollState.readScrollYPx(collapseDistancePx)
                                val waterfallVisibleNow = hasWaterfallHeader &&
                                    scrollPxNow < collapseDistancePx * 0.96f
                                val flowBakeBucket = if (waterfallVisibleNow) {
                                    shelfWaterfallFlowBakeBucketState.intValue.toLong() and 0xFFFFL
                                } else {
                                    0L
                                }
                                val filterKey = shelfReadingStyle.activeWaterfallFilter(palette.isLight).ordinal.toLong()
                                val wfSig = ((((((((if (palette.isLight) 1L else 0L) * 31L +
                                    (if (hasWaterfallHeader) 1L else 0L)) * 31L +
                                    palette.primary.toArgb().toLong()) * 31L +
                                    shelfWaterfallSeedColor.toArgb().toLong()) * 31L +
                                    (shelfPreBlurDp * 100f).roundToInt().toLong()) * 31L +
                                    (wfRegionFraction * 100f).roundToInt().toLong()) * 31L +
                                    (if (searchBackdropActive) 1L else 0L)) * 31L +
                                    filterKey) * 31L +
                                    ((scrollTick and 0xFFFFL) xor (flowBakeBucket shl 16))
                                val forceImmediate = shelfRootPagerTransState?.value == true ||
                                    !resolvedIsVisibleState.value ||
                                    searchOpenFrac in 0.005f..0.995f ||
                                    effectiveStraddleFlightFromBottomActive ||
                                    !waterfallTopPreBlur.hasBaked
                                val isScrollingNow = scrollPxNow > 1f
                                waterfallTopPreBlur.bakeTopRegion(
                                    drawScope = this,
                                    sourceBackdrop = waterfallVitroBackdrop,
                                    fullResBlurPx = shelfPreBlurDp.dp.toPx(),
                                    downsampleScale = shelfPreBlurScale,
                                    heightFraction = wfRegionFraction,
                                    sourceCoords = waterfallStageCoordsRef[0],
                                    minBakeIntervalMs = when {
                                        forceImmediate -> 0L
                                        isScrollingNow -> 16L
                                        shelfFilterSlidingRef[0] -> 32L
                                        else -> 84L
                                    },
                                    contentSignature = wfSig,
                                )
                            }
                        }
                        .glassSceneBackdrop(waterfallVitroBackdrop)
                        .glassLayerBackdrop(waterfallKyantBackdrop)
                        .drawBehind {
                            drawRect(color = shelfCanvasBackground)
                            if (darkTopCoolBlackBrush != null) {
                                val coolH = darkTopCoolBlackHeightPx.coerceAtMost(size.height)
                                if (coolH > 1f) {
                                    drawRect(
                                        brush = darkTopCoolBlackBrush,
                                        size = Size(size.width, coolH),
                                    )
                                }
                            }
                        },
                ) {
                    AnimatedVisibility(
                        visible = hasWaterfallHeader,
                        enter = fadeIn(tween(240, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
                        label = "shelfAdaptiveWaterfallVisibility",
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        val headerFlowActiveState = remember(
                            isAmbientAnimatingState,
                            resolvedIsVisibleState,
                            shelfRootPagerTransState,
                        ) {
                            derivedStateOf {
                                isAmbientAnimatingState.value &&
                                    resolvedIsVisibleState.value &&
                                    shelfRootPagerTransState?.value != true
                            }
                        }
                        ShelfAdaptiveHeaderBackdrop(
                            selectedShelf = lastWaterfallSnapshotRef.shelf,
                            shelfScopedBooks = lastWaterfallSnapshotRef.books,
                            palette = palette,
                            shelfSeedColor = lastWaterfallSnapshotRef.seedColor,
                            topInset = topInset,
                            headerHeightDp = headerHeightDp,
                            straddleBottomClearanceDp = straddleBottomClearanceDp,
                            collapseDistancePx = collapseDistancePx,
                            headerScrollState = headerScrollState,
                            canvasBackgroundColor = shelfCanvasBackground,
                            flowActiveState = headerFlowActiveState,
                            auroraWaveStartDp = auroraWaveStartDp,
                            onFlowBucketChanged = { bucket -> shelfWaterfallFlowBakeBucketState.intValue = bucket },
                        )
                    }
                }

                // Layer 2 (z = 0.20f): Borderless Books Content Stage.
                // While the straddling Mini-Dock is visible near scroll top, records into a zero-FBO
                // hardware RenderNode (`coversRelayLayer`) so Layer 2.5 draws the Mini-Dock FIRST and
                // then composites book covers STRICTLY ON TOP of the fading Mini-Dock in the same frame,
                // keeping full native touch/drag hit-testing on the Mini-Dock when uncovered.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(0.20f)
                        .drawWithContent {
                            val relayNow = shouldRelayCoversAbovePill()
                            if (relayNow && size.width >= 1f && size.height >= 1f) {
                                coversRelayedRef[0] = true
                                coversRelayLayer.record(
                                    size = IntSize(
                                        size.width.toInt().coerceAtLeast(1),
                                        size.height.toInt().coerceAtLeast(1),
                                    ),
                                ) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                coversRelayedRef[0] = false
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    ShelfBooksContentStage(
                        shelfSwitchTransition = shelfSwitchTransition,
                        shelfSwitchKey = shelfSwitchKey,
                        books = books,
                        currentPagerHandle = currentPagerHandle,
                        resolvedIsVisibleState = resolvedIsVisibleState,
                        shelfHomeMorphState = shelfHomeMorphState,
                        shelfDensity = shelfDensity,
                        isLightTheme = isLightTheme,
                        tabPagerHandles = tabPagerHandles,
                        tabListPagerHandles = tabListPagerHandles,
                        latestShelfSwitchKeyState = latestShelfSwitchKeyState,
                        latestSortedBlocksState = latestSortedBlocksState,
                        blocksByTabCache = blocksByTabCache,
                        isBooksLoading = isBooksLoading,
                        palette = palette,
                        searchQuery = searchQuery,
                        onClearSearch = { searchQuery = "" },
                        onImportFilesClick = onImportFilesClick,
                        onImportFolderClick = onImportFolderClick,
                        shelfScopedBooks = shelfScopedBooks,
                        onSwitchToAllTab = { selectedTab = DEFAULT_SHELF_NAME },
                        topEdgeClearance = topEdgeClearance,
                        bottomClearanceDp = effectiveBottomClearanceDp,
                        searchSlotHeightDp = searchSlotHeightDp,
                        searchExpandAnim = searchExpandAnim,
                        shelfRootWidthDp = shelfRootWidthDp,
                        shelfRootHeightDp = shelfRootHeightDp,
                        shelfRootTopInRootPx = shelfRootTopInRootPx,
                        topInset = topInset,
                        bottomInset = bottomInset,
                        dockPillTopFromBottom = effectiveDockPillTopFromBottom,
                        isSelectionMode = isSelectionMode,
                        selectedBookIds = selectedBookIds,
                        activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                        readSeriesSlotAlpha = readSeriesSlotAlpha,
                        gridOnBlockPlaced = gridOnBlockPlaced,
                        gridOnBlockClick = gridOnBlockClick,
                        gridOnBlockLongClick = gridOnBlockLongClick,
                        recentImportArrival = recentImportArrival,
                        onEditMeta = { book -> editingBook = book },
                        onVisualStateChanged = onVisualStateChanged,
                        sortResetKey = sortMode to searchQuery,
                        headerScrollState = headerScrollState,
                        headerSpacerHeightDp = headerBookTopSpacerDp,
                        collapseDistancePx = collapseDistancePx,
                        stickyTopEdgeClearance = stickyTopEdgeClearance,
                        hasWaterfallHeader = hasWaterfallHeader,
                        collapsedBookTopSpacerDp = collapsedBookTopSpacerDp,
                        allowStickyAutoTuck = false,
                    )
                }

                // Layer 2.5 (z = 0.30f): Straddling Liquid Glass Filter Mini-Dock + Ink Pet
                // followed immediately by the relayed book covers layer so covers ALWAYS glide in front
                // of the fading Mini-Dock on upward scroll, while uncovered taps/drags stay 100% native.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(0.30f)
                        .drawWithContent {
                            val relayNow = shouldRelayCoversAbovePill()
                            this@drawWithContent.drawContent()
                            if (relayNow && coversRelayedRef[0]) {
                                drawLayer(coversRelayLayer)
                            }
                        },
                ) {
                    CompositionLocalProvider(
                        LocalKyantBackdrop provides waterfallKyantBackdrop,
                        LocalScreenPointerGazeState provides activeScreenGazeState,
                        com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides waterfallPreBlurredHolders,
                        com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides waterfallPreBlurredLayers,
                    ) {
                        val straddlePetTickActiveState = remember(isAmbientAnimatingState, resolvedIsVisibleState) {
                            derivedStateOf {
                                resolvedIsVisibleState.value && isAmbientAnimatingState.value
                            }
                        }
                        ShelfStraddlingStickyFilterPill(
                            tabs = tabs,
                            selectedTab = selectedTab,
                            onSelectTab = { tab ->
                                selectedTab = tab
                                if (!isSelectionMode) {
                                    forceSelectionMode = false
                                    selectedBookIds = emptySet()
                                }
                            },
                            displayedBookCount = tabFilteredBooks.size,
                            maxShelfBookCount = shelfScopedBooks.size,
                            palette = shelfAccentPalette,
                            washSeedColor = shelfWaterfallSeedColor,
                            headerBackdrop = waterfallChromeVitroBackdrop,
                            suspendBlurState = shelfEffectiveSuspendBlurState,
                            headerScrollState = headerScrollState,
                            expandedTopDp = expandedFilterPillTopDp,
                            expandedTopDpProvider = { animatedFilterExpandedTopState.value },
                            stickyTopDp = stickyFilterTopDp,
                            topBarBottomDp = topBarBottomDp,
                            searchSlotHeightDp = searchSlotHeightDp,
                            searchExpandAnim = searchExpandAnim,
                            isHidden = hideStraddleForBottomDock,
                            snapVisibility = true,
                            isPetHanging = !hasWaterfallHeader && sharedTopChromeHost == null,
                            petReactionKey = Triple(selectedShelf, selectedTab, sortMode),
                            petRelocationEpoch = straddleFlightFromBottomEpoch,
                            flightFromBottomEpoch = straddleFlightFromBottomEpoch,
                            flightFromBottomStartOffsetYPx = (-straddleToBottomDeltaYPx).coerceAtLeast(0f),
                            onFlightFromBottomActiveChanged = { active ->
                                straddleFlightFromBottomActive = active
                            },
                            onStraddleCapsuleTopInRoot = { topPx ->
                                if (kotlin.math.abs(measuredStraddleTopInRootPx - topPx) > 0.25f) {
                                    measuredStraddleTopInRootPx = topPx
                                }
                            },
                            petTickActiveState = straddlePetTickActiveState,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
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

            // 1.5 状态栏柔和渐隐遮罩（统一 StatusBarEdgeVeil；当根壳 MainUnifiedStatusBarEdgeVeilHost 接管或处于浅色瀑布顶部时跳过）
            if (!com.squartor.reader.ui.glass.LocalRootHandlesStatusBarScrim.current &&
                !(palette.isLight && isShelfWaterfallTopActive)
            ) {
                StatusBarEdgeVeil(
                    topInset = topInset,
                    palette = palette,
                    extraFadeDp = 36.dp,
                    surfaceColor = shelfCanvasBackground,
                    peakAlphaOverride = if (palette.isLight) 0.42f else 0.38f,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(1.1f),
                )
            }

            // 2. 悬浮在 Kyant0 Backdrop 之上的 iOS 27 Beta 1 顶部液态玻璃控制栏 + 搜索滤书条
            CompositionLocalProvider(
                LocalKyantBackdrop provides effectiveShelfKyantBackdrop,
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
                                // 搜索默认面向当前书架全部书籍，自动切到「全部」分组
                                if (selectedTab != DEFAULT_SHELF_NAME) {
                                    selectedTab = DEFAULT_SHELF_NAME
                                }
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
                    val lightWaterfallUsesWash = readingStyle.activeWaterfallFilter(true).usesLightColorWashStage
                    val useShelfWashInk = palette.isLight &&
                        lightWaterfallUsesWash &&
                        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                        com.squartor.reader.ui.glass.LabWaterfallMode.Off &&
                        isShelfWaterfallTopActive
                    val shelfWashPalette = remember(shelfWaterfallSeedColor) {
                        com.squartor.reader.ui.glass.computeLightColorWashPalette(shelfWaterfallSeedColor)
                    }
                    // Defer waterfall top-frac icon tint resolution strictly to the draw phase via
                    // `liveTintProvider` so scrolling the Bookshelf triggers ZERO Shelf/TopBar recompositions.
                    val restingTopIconFallbackTint = if (palette.isLight) {
                        palette.text
                    } else {
                        palette.text.copy(alpha = 0.72f)
                    }
                    val latestReadShelfWaterfallTopFrac = rememberUpdatedState(readShelfWaterfallTopFrac)
                    val restingTopIconTintProvider = remember(
                        palette.isLight,
                        lightWaterfallUsesWash,
                        palette.text,
                        shelfWashPalette.inkPrimary,
                    ) {
                        {
                            if (palette.isLight) {
                                val topBarWashBlend = if (lightWaterfallUsesWash &&
                                    com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                                    com.squartor.reader.ui.glass.LabWaterfallMode.Off
                                ) {
                                    latestReadShelfWaterfallTopFrac.value().coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                androidx.compose.ui.graphics.lerp(palette.text, shelfWashPalette.inkPrimary, topBarWashBlend)
                            } else {
                                palette.text.copy(alpha = 0.72f)
                            }
                        }
                    }
                    val searchIconAccentActive = searchExpanded || searchQuery.isNotBlank()
                    val actionPillItems = buildList {
                        if (!isSelectionMode) {
                            add(
                                ShelfActionPillItem(
                                    key = "search",
                                    icon = if (searchExpanded) SquartorIcons.Close else SquartorIcons.Search,
                                    contentDescription = if (searchExpanded) "收起搜索" else "搜索书架",
                                    tint = if (searchIconAccentActive) shelfAccentOnGlass else restingTopIconFallbackTint,
                                    liveTintProvider = if (searchIconAccentActive) null else restingTopIconTintProvider,
                                    animateIconChange = true,
                                    onClick = onSearchButtonClick,
                                ),
                            )
                            add(
                                ShelfActionPillItem(
                                    key = "sort",
                                    icon = SquartorIcons.Sort,
                                    contentDescription = "排序方式",
                                    tint = restingTopIconFallbackTint,
                                    liveTintProvider = restingTopIconTintProvider,
                                    onClick = onSortButtonClick,
                                ),
                            )
                        }
                        add(
                            ShelfActionPillItem(
                                key = "more",
                                icon = SquartorIcons.MoreHoriz,
                                contentDescription = "更多操作",
                                tint = restingTopIconFallbackTint,
                                liveTintProvider = restingTopIconTintProvider,
                                onClick = onMoreButtonClick,
                            ),
                        )
                    }
                    val leftShelfPillHidden = showShelfMenu || showCreateShelfDialog || shelfPopoverPresenting
                    val actionPillHidden = showSortMenu || sortPopoverPresenting || showMoreMenu || morePopoverPresenting
                    val renderSecondaryChrome: @Composable (GlassSceneBackdrop?, com.squartor.reader.ui.glass.GlassLayerBackdrop?) -> Unit = { vitroBg, kyantBg ->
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
                                    accentOnGlass = shelfAccentOnGlass,
                                    headerBackdrop = vitroBg,
                                    suspendBlurState = shelfEffectiveSuspendBlurState,
                                )
                            }
                        }
                    }
                    if (sharedTopChromeHost != null) {
                        // Read ALL dialog states in the composition body BEFORE SideEffect so Compose
                        // subscribes ShelfScreen to every dialog transition.
                        val hasActiveShelfDialog = editingBook != null ||
                            createShelfRendered ||
                            shelfPendingDelete != null ||
                            showMoveShelfSheet ||
                            showGroupSeriesDialog
                        ShelfSharedTopChromeBridgeSection(
                            sharedTopChromeHost = sharedTopChromeHost,
                            rootVitroBackdrop = rootVitroBackdrop,
                            activeScreenBackdrop = activeScreenBackdrop,
                            tabs = tabs,
                            selectedTab = selectedTab,
                            onSelectTab = { tab ->
                                selectedTab = tab
                                forceSelectionMode = false
                                selectedBookIds = emptySet()
                            },
                            onRequestDeleteShelf = { tab -> shelfPendingDelete = tab },
                            shelfScopedBooks = shelfScopedBooks,
                            accentOnGlass = shelfAccentOnGlass,
                            shelfPreBlurredHolders = shelfPreBlurredHolders,
                            shelfPreBlurredLayers = shelfPreBlurredLayers,
                            rootKyantBackdropForChrome = rootKyantBackdropForChrome,
                            effectiveShelfKyantBackdrop = effectiveShelfKyantBackdrop,
                            shelfEffectiveSuspendBlurState = shelfEffectiveSuspendBlurState,
                            searchExpandAnim = searchExpandAnim,
                            searchSlotHeightDp = searchSlotHeightDp,
                            hasActiveShelfDialog = hasActiveShelfDialog,
                            isSelectionMode = isSelectionMode,
                            hasWaterfallHeader = hasWaterfallHeader,
                            straddleDeltaYPx = straddleToBottomDeltaYPx,
                            straddleTopInRootPx = straddleTopInRootPx,
                            isWaterfallTopActive = isShelfWaterfallTopActive,
                            waterfallTopFracProvider = readShelfWaterfallTopFrac,
                            scrollToTopReady = isShelfScrollToTopReady,
                            onScrollToTop = { headerScrollState.activeScrollToTopAction?.invoke() },
                            washSeedColor = shelfWaterfallSeedColor,
                            searchExpanded = searchExpanded,
                            browseMode = browseMode,
                            filteredBooksCount = filteredBooks.size,
                            miniDockBookCount = tabFilteredBooks.size,
                            petReactionKey = Triple(selectedShelf, selectedTab, sortMode),
                            selectedShelf = selectedShelf,
                            selectedShelfLabel = selectedShelfLabel,
                            selectedBookIdsCount = selectedBookIds.size,
                            onShelfPillClick = onShelfPillClick,
                            onShelfPillPlaced = onShelfPillPlaced,
                            onShelfAnchorBounds = onShelfAnchorBounds,
                            leftShelfPillHidden = leftShelfPillHidden,
                            leftShelfPillVisibilityProvider = leftShelfPillVisibilityProvider,
                            onExitSelectionClick = onExitSelectionClick,
                            actionPillItems = actionPillItems,
                            actionPillHidden = actionPillHidden,
                            wholeActionPillVisibilityProvider = wholeActionPillVisibilityProvider,
                            onWholeActionPillPlaced = onWholeActionPillPlaced,
                            onWholeActionAnchorBounds = onWholeActionAnchorBounds,
                            tab1MenuOpen = showShelfMenu || showCreateShelfDialog || showSortMenu || showMoreMenu,
                            palette = palette,
                            topPillHeight = topPillHeight,
                            shelfHomeMorphState = shelfHomeMorphState,
                            shelfChromeVitroBackdrop = shelfChromeVitroBackdrop,
                            renderSeriesModal = renderSeriesModal,
                            renderShelfDialogs = renderShelfDialogs,
                            renderSecondaryChrome = renderSecondaryChrome,
                        )
                    } else {
                        ShelfStandaloneTopBarSection(
                            topPillHeight = topPillHeight,
                            titleHorizPad = titleHorizPad,
                            titleFontSp = titleFontSp,
                            isSelectionMode = isSelectionMode,
                            selectedBookIdsCount = selectedBookIds.size,
                            selectedShelfLabel = selectedShelfLabel,
                            accentOnGlass = shelfAccentOnGlass,
                            palette = palette,
                            headerBackdrop = headerBackdrop,
                            shelfEffectiveSuspendBlurState = shelfEffectiveSuspendBlurState,
                            leftShelfPillHidden = leftShelfPillHidden,
                            leftShelfPillVisibilityProvider = leftShelfPillVisibilityProvider,
                            onShelfPillPlaced = onShelfPillPlaced,
                            onShelfPillClick = onShelfPillClick,
                            actionPillItems = actionPillItems,
                            wholeActionPillVisibilityProvider = wholeActionPillVisibilityProvider,
                            actionPillHidden = actionPillHidden,
                            onWholeActionPillPlaced = onWholeActionPillPlaced,
                            effectiveShelfKyantBackdrop = effectiveShelfKyantBackdrop,
                            useWashInk = useShelfWashInk,
                            washPalette = shelfWashPalette,
                            renderSecondaryChrome = renderSecondaryChrome,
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
                tabs = tabs,
                selectedTab = selectedTab,
                onSelectTab = { tab ->
                    selectedTab = tab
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
                accentOnGlass = shelfAccentOnGlass,
                palette = palette,
                activeScreenBackdrop = rootVitroBackdrop ?: activeScreenBackdrop,
                useWashInk = palette.isLight &&
                    readingStyle.activeWaterfallFilter(true).usesLightColorWashStage &&
                    com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                    com.squartor.reader.ui.glass.LabWaterfallMode.Off &&
                    isShelfWaterfallTopActive,
                washSeedColor = shelfWaterfallSeedColor,
            )
        }

        if (sharedTopChromeHost == null) {
            renderSeriesModal(rootVitroBackdrop ?: activeScreenBackdrop)
            renderShelfDialogs(null)
        }
    }
}
