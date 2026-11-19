package com.squartor.reader.ui.screens

import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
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
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27UnifiedTopStatusScrim
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ShelfScreen(
    books: List<BookEntry>,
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
    onUpdateBookMeta: (String, String, String) -> Unit,
    onAddShelf: (String) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onBatchStateChanged: (active: Boolean, allSelected: Boolean, hasSelection: Boolean) -> Unit = { _, _, _ -> },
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
    isBooksLoading: Boolean = false,
    onVisualStateChanged: () -> Unit = {},
    onTransitionRunningChanged: (Boolean) -> Unit = {},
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
    val rawScreenBackdrop = sharedBackdrop ?: rememberGlassBackdrop()
    val screenBackdrop = if (powerSave) null else rawScreenBackdrop

    var selectedTab by rememberSaveable { mutableStateOf(DEFAULT_SHELF_NAME) }
    var viewModeName by rememberSaveable { mutableStateOf(ShelfViewMode.Grid3.name) }
    val viewMode = remember(viewModeName) {
        ShelfViewMode.entries.firstOrNull { it.name == viewModeName } ?: ShelfViewMode.Grid3
    }
    var sortMode by rememberSaveable { mutableStateOf(ShelfSortMode.Recent) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedBookIds by remember { mutableStateOf(setOf<String>()) }
    var forceSelectionMode by remember { mutableStateOf(false) }
    val isSelectionMode = forceSelectionMode || selectedBookIds.isNotEmpty()
    val searchSlotHeightDp = 60.dp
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

    var showMoreMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var sortPopoverPresenting by remember { mutableStateOf(false) }
    var morePopoverPresenting by remember { mutableStateOf(false) }
    // Continuous 0..1 presence of the header [≡]/[⋯] orbs driven by each popover's own handoff curve
    // (read only in the draw phase, never recomposes the header or regroups sibling glass nodes).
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
    val sortAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val moreAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var sortAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var moreAnchorRect by remember { mutableStateOf<Rect?>(null) }
    val activeSeriesBlockKeyState = remember { mutableStateOf<String?>(null) }
    val retainedSeriesBlockState = remember { mutableStateOf<ShelfBookBlock?>(null) }
    var seriesOriginRect by remember { mutableStateOf<Rect?>(null) }
    val activeSeriesBoundsT = remember { mutableFloatStateOf(0f) }
    val activeSeriesSlotAlpha = remember { mutableFloatStateOf(1f) }
    val seriesLiveState = remember { SeriesModalLiveHolder() }
    val seriesActionTargetBookState = remember { mutableStateOf<BookEntry?>(null) }
    val shelfCoverCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val shelfBlockOriginCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val seriesTileCoverCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val seriesModalViewportCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val currentRetainedSeriesBlock by rememberUpdatedState(retainedSeriesBlockState.value)
    val currentActiveSeriesKey by rememberUpdatedState(activeSeriesBlockKeyState.value)
    val shelfOrderCooldownState = remember { mutableStateOf(false) }
    val shelfEffectiveSuspendBlurState = remember(resolvedSuspendChromeBlurState) {
        derivedStateOf {
            resolvedSuspendChromeBlurState.value
        }
    }
    val shelfPrefetchBusyProvider = remember {
        {
            resolvedIsReaderOverlayActiveState.value ||
                currentActiveSeriesKey != null ||
                currentRetainedSeriesBlock != null ||
                shelfOrderCooldownState.value
        }
    }
    DisposableEffect(onRegisterSeriesDismiss) {
        onRegisterSeriesDismiss { activeSeriesBlockKeyState.value = null }
        onDispose { onRegisterSeriesDismiss(null) }
    }

    DisposableEffect(onRegisterBoundsResolver, onRegisterClosingAlphaResolver, onRegisterClipBoundsResolver) {
        onRegisterBoundsResolver?.invoke { bookId ->
            val seriesBlock = retainedSeriesBlockState.value
            if (seriesBlock != null) {
                val liveTileRect = seriesTileCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                val frozenTileRect = seriesLiveState.openTileRects[bookId]
                val stackRect = shelfBlockOriginCoords[seriesBlock.key]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    ?: seriesLiveState.lastStackRect
                if (activeSeriesBlockKeyState.value != null) {
                    liveTileRect ?: frozenTileRect ?: stackRect
                } else {
                    val sourceTile = frozenTileRect ?: liveTileRect
                    val collapseWeight = smoothstepSeries(seriesLiveState.boundsT / 0.90f)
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
                seriesBlock != null -> ((seriesLiveState.boundsT - 0.14f) / 0.42f).coerceIn(0f, 1f)
                seriesLiveState.collapsedToGrid -> 0f
                else -> 1f
            }
        }
        onRegisterClipBoundsResolver?.invoke { _ ->
            val seriesBlock = retainedSeriesBlockState.value
            if (seriesBlock != null && activeSeriesBlockKeyState.value != null) {
                seriesModalViewportCoords[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            } else {
                null
            }
        }
        onDispose { }
    }

    LaunchedEffect(resolvedIsActiveState) {
        snapshotFlow { resolvedIsActiveState.value }.collect { activeNow ->
            if (!activeNow) {
                val hadSearchInput = searchExpanded || searchQuery.isNotEmpty() || searchExpandAnim.value > 0.001f
                val hadTransientUi = hadSearchInput ||
                    showSortMenu ||
                    showMoreMenu ||
                    sortPopoverPresenting ||
                    morePopoverPresenting ||
                    sortOrbVisibility < 0.995f ||
                    moreOrbVisibility < 0.995f ||
                    sortOrbBouncing ||
                    moreOrbBouncing ||
                    searchIconAnimating ||
                    activeSeriesBlockKeyState.value != null ||
                    retainedSeriesBlockState.value != null ||
                    seriesLiveState.activeOverlayKeyState.value != null ||
                    seriesActionTargetBookState.value != null ||
                    seriesOriginRect != null ||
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
                    showSortMenu = false
                    showMoreMenu = false
                    sortPopoverPresenting = false
                    morePopoverPresenting = false
                    sortOrbVisibility = 1f
                    moreOrbVisibility = 1f
                    sortOrbBouncing = false
                    moreOrbBouncing = false
                    searchIconAnimating = false
                    activeSeriesBlockKeyState.value = null
                    retainedSeriesBlockState.value = null
                    seriesLiveState.activeOverlayKeyState.value = null
                    seriesOriginRect = null
                    activeSeriesBoundsT.floatValue = 0f
                    activeSeriesSlotAlpha.floatValue = 1f
                    seriesActionTargetBookState.value = null
                    seriesTileCoverCoords.clear()
                    seriesLiveState.collapsedToGrid = false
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

    BackHandler(enabled = showSortMenu || showMoreMenu) {
        showSortMenu = false
        showMoreMenu = false
    }

    BackHandler(enabled = isSelectionMode) {
        forceSelectionMode = false
        selectedBookIds = emptySet()
    }

    BackHandler(enabled = searchExpanded && !isSelectionMode) {
        searchQuery = ""
        searchExpanded = false
        focusManager.clearFocus()
    }

    fun launchBook(book: BookEntry, coverBounds: Rect?) {
        if (activeSeriesBlockKeyState.value != null && coverBounds != null && coverBounds.width >= 8f && coverBounds.height >= 8f) {
            seriesLiveState.openTileRects[book.id] = coverBounds
            seriesLiveState.collapsedToGrid = false
        } else if (activeSeriesBlockKeyState.value == null) {
            seriesLiveState.collapsedToGrid = false
        }
        if (launchTracker != null) {
            launchTracker(book, coverBounds)
        } else {
            onOpenBook(book)
        }
    }

    var editingBook by remember { mutableStateOf<BookEntry?>(null) }
    var showMoveShelfSheet by remember { mutableStateOf(false) }
    var showGroupSeriesDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val customShelves = remember(shelves) {
        shelves.filter {
            it.isNotBlank() &&
                it != DEFAULT_SHELF_NAME &&
                it != DEFAULT_SHELF_LABEL &&
                it != "全部" &&
                it != "在读" &&
                it != "未读" &&
                it != "已读"
        }.distinct()
    }

    val tabs = remember(customShelves) {
        listOf(DEFAULT_SHELF_NAME, "在读", "未读") + customShelves
    }

    LaunchedEffect(tabs, selectedTab) {
        if (selectedTab !in tabs) {
            selectedTab = DEFAULT_SHELF_NAME
        }
    }

    val tabFilteredBooks = remember(books, selectedTab) {
        when (selectedTab) {
            DEFAULT_SHELF_NAME, DEFAULT_SHELF_LABEL -> books
            "在读" -> books.filter { it.progress > 0.0 && it.progress < 0.999 }
            "未读" -> books.filter { it.progress <= 0.0 }
            else -> books.filter { it.shelfName == selectedTab }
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
    val sortedBlocks = remember(allBlocks, filteredBooks, books, sortMode) {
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
        when (sortMode) {
            ShelfSortMode.Recent -> rawBlocks.sortedByDescending {
                it.lastReadAtMillis ?: it.importedAtMillis
            }
            ShelfSortMode.Title -> rawBlocks.sortedBy { it.title }
            ShelfSortMode.Imported -> rawBlocks.sortedByDescending { it.importedAtMillis }
            ShelfSortMode.Progress -> rawBlocks.sortedByDescending { it.progress }
        }
    }

    val preparedThumbCache = remember { LruCache<String, ImageBitmap>(128) }
    val prewarmSeriesBooks = remember(sortedBlocks) {
        buildList {
            for (block in sortedBlocks) {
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

    val sortedFlatBooks = remember(filteredBooks, sortMode, viewMode) {
        if (viewMode != ShelfViewMode.ListView) {
            emptyList()
        } else {
            when (sortMode) {
                ShelfSortMode.Recent -> filteredBooks.sortedByDescending {
                    it.lastReadAtMillis ?: it.importedAtMillis
                }
                ShelfSortMode.Title -> filteredBooks.sortedBy { cleanBookTitle(it.title) }
                ShelfSortMode.Imported -> filteredBooks.sortedByDescending { it.importedAtMillis }
                ShelfSortMode.Progress -> filteredBooks.sortedByDescending { it.progress }
            }
        }
    }

    val latestAllBlocksByKeyState = rememberUpdatedState(allBlocksByKey)
    val activeSeriesBlockState = remember {
        derivedStateOf {
            activeSeriesBlockKeyState.value?.let { key -> latestAllBlocksByKeyState.value[key] }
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
    val currentBatchAllSelected by rememberUpdatedState(batchAllSelected)
    val currentBatchAllVisibleIds by rememberUpdatedState(batchAllVisibleIds)
    val currentSelectedBookIds by rememberUpdatedState(selectedBookIds)
    val currentOnSelectionModeChanged by rememberUpdatedState(onSelectionModeChanged)
    val currentOnBatchStateChanged by rememberUpdatedState(onBatchStateChanged)
    LaunchedEffect(isSelectionMode, batchAllSelected, batchHasSelection) {
        currentOnSelectionModeChanged(isSelectionMode)
        currentOnBatchStateChanged(isSelectionMode, batchAllSelected, batchHasSelection)
    }
    DisposableEffect(onRegisterBatchActions) {
        onRegisterBatchActions?.invoke(
            ShelfBatchActions(
                onSelectAll = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedBookIds = if (currentBatchAllSelected) emptySet() else currentBatchAllVisibleIds
                },
                onMoveToShelf = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showMoveShelfSheet = true
                    }
                },
                onMergeSeries = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showGroupSeriesDialog = true
                    }
                },
                onDelete = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showDeleteConfirmDialog = true
                    }
                },
                onExit = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    forceSelectionMode = false
                    selectedBookIds = emptySet()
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
        val ids = block.books.map { it.id }.toSet()
        val allSelected = ids.all { it in selectedBookIds }
        selectedBookIds = if (allSelected) {
            selectedBookIds - ids
        } else {
            selectedBookIds + ids
        }
    }

    val shelfDensity = LocalDensity.current
    val tabGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val tabListStates = remember { mutableMapOf<String, LazyListState>() }
    val currentGridState = tabGridStates.getOrPut(selectedTab) {
        LazyGridState(
            prefetchStrategy = TransitionGatedGridPrefetchStrategy(shelfPrefetchBusyProvider),
        )
    }
    val currentListState = tabListStates.getOrPut(selectedTab) { LazyListState() }
    var gridFilterResetInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(sortMode, searchQuery) {
        if (!gridFilterResetInitialized) {
            gridFilterResetInitialized = true
            return@LaunchedEffect
        }
        tabGridStates.values.forEach { state ->
            if (state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0) {
                state.scrollToItem(0)
            }
        }
    }
    val isScrolled by remember(viewMode, currentGridState, currentListState) {
        derivedStateOf {
            if (viewMode == ShelfViewMode.ListView) {
                currentListState.firstVisibleItemIndex > 0 || currentListState.firstVisibleItemScrollOffset > 28
            } else {
                currentGridState.firstVisibleItemIndex > 0 || currentGridState.firstVisibleItemScrollOffset > 28
            }
        }
    }
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val topEdgeClearance = topInset + 10.dp + 44.dp + 8.dp + 44.dp + 10.dp
    val dockBottom = (bottomInset.value * 0.65f + 16f).coerceIn(24f, 32f).dp
    val dockPillTopFromBottom = dockBottom + 62.dp
    val bottomClearanceDp = (bottomInset.value * 0.65f + 104f).coerceIn(108f, 132f).dp
    val gridContentPadding = remember(topEdgeClearance, bottomClearanceDp) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection) = 20.dp
            override fun calculateTopPadding() =
                topEdgeClearance + 4.dp + searchSlotHeightDp * searchExpandAnim.value.coerceIn(0f, 1f)
            override fun calculateRightPadding(layoutDirection: LayoutDirection) = 20.dp
            override fun calculateBottomPadding() =
                bottomClearanceDp + searchSlotHeightDp * searchExpandAnim.value.coerceIn(0f, 1f)
        }
    }
    val accentOnGlass = if (palette.isLight) {
        lerpColor(palette.accentText, Color.Black, 0.18f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.10f)
    }

    val shelfSwitchKey = remember(tabs, selectedTab, viewMode) {
        ShelfTabSwitchKey(
            tabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
            selectedTab = selectedTab,
            viewMode = viewMode,
        )
    }
    val blocksByTabCache = remember { HashMap<String, List<ShelfBookBlock>>(4) }
    val flatBooksByTabCache = remember { HashMap<String, List<BookEntry>>(4) }
    if (filteredBooks.isNotEmpty()) {
        blocksByTabCache[selectedTab] = sortedBlocks
        flatBooksByTabCache[selectedTab] = sortedFlatBooks
    } else {
        blocksByTabCache.remove(selectedTab)
        flatBooksByTabCache.remove(selectedTab)
    }
    val latestSortedBlocksState = rememberUpdatedState(sortedBlocks)
    val latestSortedFlatBooksState = rememberUpdatedState(sortedFlatBooks)
    val latestShelfSwitchKeyState = rememberUpdatedState(shelfSwitchKey)
    val readSeriesBoundsT = remember { { activeSeriesBoundsT.floatValue } }
    val readSeriesSlotAlpha = remember { { activeSeriesSlotAlpha.floatValue } }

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
    val headerBackdrop = screenBackdrop
    val tabPillBackdrop = screenBackdrop

    CompositionLocalProvider(
        LocalVitroBackdrop provides activeScreenBackdrop,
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
                    seriesOriginRect = bounds
                    activeSeriesBlockKeyState.value = block.key
                } else {
                    launchBook(block.books.first(), bounds)
                }
            }
        }
        val gridOnBlockLongClick = remember(haptics) {
            { block: ShelfBookBlock ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
            val seriesBackdropFillAlphaState = animateFloatAsState(
                targetValue = if (activeSeriesBlockKeyState.value != null) 1f else 0f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                label = "seriesBackdropSyncAlpha",
            )
            // 1. 书架独立页面 Backdrop 隔离底层氛围光 + 透明滚动层，退出系列弹窗时与 Dock 上移严格同步淡入，杜绝氛围光先闪现
            IsolatedAmbientGlassContainer(
                backdrop = activeScreenBackdrop,
                paletteBackgroundColor = palette.background,
                fillFullHeightBackdropAlpha = { seriesBackdropFillAlphaState.value.coerceIn(0f, 1f) },
                ambientBackground = {
                    AmbientSubpageBackground(
                        palette = palette,
                        topOnlyWhenPagerTransitioning = true,
                        isAnimatingState = isAmbientAnimatingState,
                    )
                },
            ) {
            val shelfSwitchTransition = updateTransition(
                targetState = shelfSwitchKey,
                label = "shelfTabContentSwitch",
            )
            val shelfTransitionInFlight by remember {
                derivedStateOf {
                    shelfSwitchTransition.currentState != shelfSwitchTransition.targetState ||
                        shelfSwitchTransition.isRunning ||
                        searchExpandAnim.isRunning ||
                        showSortMenu ||
                        showMoreMenu ||
                        sortPopoverPresenting ||
                        morePopoverPresenting ||
                        sortOrbVisibility < 0.995f ||
                        moreOrbVisibility < 0.995f ||
                        sortOrbBouncing ||
                        moreOrbBouncing ||
                        searchIconAnimating ||
                        currentGridState.isScrollInProgress ||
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
                onVisualStateChanged()
            }
            shelfSwitchTransition.AnimatedContent(
                transitionSpec = {
                    if (!resolvedIsVisibleState.value) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val tabDir = targetState.tabIndex.compareTo(initialState.tabIndex)
                        if (tabDir != 0) {
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.88f,
                                stiffness = 420f,
                            )
                            if (tabDir > 0) {
                                (slideInHorizontally(slideSpec) { w -> (w * 0.22f).roundToInt() } +
                                    fadeIn(animationSpec = tween(220))) togetherWith
                                    (slideOutHorizontally(slideSpec) { w -> -(w * 0.16f).roundToInt() } +
                                        fadeOut(animationSpec = tween(150)))
                            } else {
                                (slideInHorizontally(slideSpec) { w -> -(w * 0.22f).roundToInt() } +
                                    fadeIn(animationSpec = tween(220))) togetherWith
                                    (slideOutHorizontally(slideSpec) { w -> (w * 0.16f).roundToInt() } +
                                        fadeOut(animationSpec = tween(150)))
                            }
                        } else {
                            (fadeIn(animationSpec = tween(210)) +
                                scaleIn(initialScale = 0.98f, animationSpec = tween(210))) togetherWith
                                fadeOut(animationSpec = tween(140))
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize(),
            ) { renderTarget ->
                val targetGridState = tabGridStates.getOrPut(renderTarget.selectedTab) {
                    LazyGridState(
                        prefetchStrategy = TransitionGatedGridPrefetchStrategy(shelfPrefetchBusyProvider),
                    )
                }
                val targetListState = tabListStates.getOrPut(renderTarget.selectedTab) {
                    LazyListState(
                        prefetchStrategy = TransitionGatedListPrefetchStrategy(shelfPrefetchBusyProvider),
                    )
                }
                val isCurrentRenderTarget = renderTarget == latestShelfSwitchKeyState.value
                val renderBlocks = if (isCurrentRenderTarget) {
                    latestSortedBlocksState.value
                } else {
                    blocksByTabCache[renderTarget.selectedTab] ?: emptyList()
                }
                val renderFlatBooks = if (isCurrentRenderTarget) {
                    latestSortedFlatBooksState.value
                } else {
                    flatBooksByTabCache[renderTarget.selectedTab] ?: emptyList()
                }
                val renderIsEmpty = if (renderTarget.viewMode == ShelfViewMode.ListView) {
                    renderFlatBooks.isEmpty()
                } else {
                    renderBlocks.isEmpty()
                }
                if (renderIsEmpty) {
                    if (isBooksLoading && books.isEmpty()) {
                        Spacer(modifier = Modifier.fillMaxSize())
                    } else {
                        val emptyPlaceholderDensity = LocalDensity.current
                        EmptyShelfPlaceholder(
                            palette = palette,
                            backdrop = null,
                            isAllShelf = renderTarget.selectedTab == DEFAULT_SHELF_NAME,
                            hasSearchQuery = searchQuery.isNotBlank(),
                            onClearSearch = { searchQuery = "" },
                            onImportFiles = onImportFilesClick,
                            onImportFolder = onImportFolderClick,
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
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                state = targetGridState,
                                contentPadding = gridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(renderBlocks, key = { it.key }) { block ->
                                    val blockSelected = block.books.all { it.id in selectedBookIds }
                                    val partiallySelected = !blockSelected && block.books.any { it.id in selectedBookIds }
                                    val onCoverPlacedItem = remember(block.key, isCurrentRenderTarget) {
                                        if (isCurrentRenderTarget) {
                                            { coords: LayoutCoordinates -> gridOnBlockPlaced(block, coords) }
                                        } else {
                                            null
                                        }
                                    }
                                    val onClickItem = remember(block) {
                                        { bounds: Rect? -> gridOnBlockClick(block, bounds) }
                                    }
                                    val onLongClickItem = remember(block) {
                                        { gridOnBlockLongClick(block) }
                                    }
                                    ShelfGrid3Item(
                                        block = block,
                                        palette = palette,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = blockSelected,
                                        isPartial = partiallySelected,
                                        activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                                        seriesSlotAlpha = readSeriesSlotAlpha,
                                        onCoverPlaced = onCoverPlacedItem,
                                        onClick = onClickItem,
                                        onLongClick = onLongClickItem,
                                    )
                                }
                            }
                        }

                        ShelfViewMode.ListView -> {
                            LazyColumn(
                                state = targetListState,
                                contentPadding = gridContentPadding,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(renderFlatBooks, key = { it.id }) { book ->
                                    val selected = book.id in selectedBookIds
                                    val onCoverPlacedItem = remember(book.id) {
                                        { coords: LayoutCoordinates ->
                                            shelfCoverCoords[book.id] = coords
                                        }
                                    }
                                    val onClickItem = remember(book, isSelectionMode, selected) {
                                        { bounds: Rect? ->
                                            if (isSelectionMode) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedBookIds = if (selected) {
                                                    selectedBookIds - book.id
                                                } else {
                                                    selectedBookIds + book.id
                                                }
                                            } else {
                                                launchBook(book, bounds)
                                            }
                                        }
                                    }
                                    val onLongClickItem = remember(book.id, selected) {
                                        {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            selectedBookIds = if (selected) {
                                                selectedBookIds - book.id
                                            } else {
                                                selectedBookIds + book.id
                                            }
                                        }
                                    }
                                    val onEditMetaItem = remember(book) {
                                        { editingBook = book }
                                    }
                                    ShelfPlacementListItemBox(
                                        suppressPlacementState = suppressGridPlacementState,
                                    ) {
                                        ShelfListRowItem(
                                            book = book,
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = selected,
                                            onCoverPlaced = onCoverPlacedItem,
                                            onClick = onClickItem,
                                            onLongClick = onLongClickItem,
                                            onEditMeta = onEditMetaItem,
                                        )
                                    }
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

            // 1.5 统一顶部状态栏氛围遮罩：严格限定在状态栏区（按钮顶边之前完全淡至 0% 透明），绝不覆盖按钮
            Ios27UnifiedTopStatusScrim(
                topInset = topInset,
                palette = palette,
                extraFadeDp = 10.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(1.1f),
            )

            // 2. 悬浮在 Backdrop 之上的 iOS 27 顶部玻璃控制栏 + 搜索滤书条 + 平滑胶囊标签栏
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2.0f)
                    .fillMaxWidth()
                    .padding(top = topInset + 10.dp),
            ) {
                // Left [书架] title capsule stays an independent Vitro glass node, while the right
                // action Row ([🔍], [≡], [⋯]) shares glassEffectContainer(spacing = 6.dp) so resting
                // buttons with 8.dp spacing stay separated and fuse smoothly on >= 3.dp elastic drag.
                run {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(44.dp)
                            .zIndex(2f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val topPillHeight = 44.dp
                        val titleFontSp = 20.5.sp
                        val titleHorizPad = 15.dp
                        val onExitSelectionClick = remember(haptics) {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                forceSelectionMode = false
                                selectedBookIds = emptySet()
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .heightIn(min = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isSelectionMode) {
                                FrostedCircleIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "退出多选",
                                    palette = palette,
                                    backdrop = headerBackdrop,
                                    size = topPillHeight,
                                    suspendBlurState = shelfEffectiveSuspendBlurState,
                                    onClick = onExitSelectionClick,
                                )
                            }

                            val headerLightTintOverride = remember(palette.isLight) {
                                if (palette.isLight) Color.White.copy(alpha = 0.80f) else Color.Unspecified
                            }
                            Box(
                                modifier = Modifier.height(topPillHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                IsolatedRecomposeScope {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .ios27FloatingChromeElevation(
                                                isLight = palette.isLight,
                                                powerSave = powerSave,
                                            )
                                            .ios27GlassSurface(
                                                shape = CircleShape,
                                                palette = palette,
                                                style = readingStyle,
                                                variant = Ios27GlassVariant.Chrome,
                                                backdrop = headerBackdrop,
                                                tintOverride = headerLightTintOverride,
                                                isInteractive = false,
                                                suspendVitroBlur = shelfEffectiveSuspendBlurState.value,
                                                showContrastBorder = false,
                                                showFingerHighlight = false,
                                            ),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = titleHorizPad),
                                ) {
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
                                        Text(
                                            text = "${filteredBooks.size} 本",
                                            color = palette.text.copy(alpha = if (palette.isLight) 0.66f else 0.72f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        val sortOrbVisibilityProvider = remember {
                            { if (showSortMenu) 0f else sortOrbVisibility }
                        }
                        val moreOrbVisibilityProvider = remember {
                            { if (showMoreMenu) 0f else moreOrbVisibility }
                        }
                        val actionPillTintOverride = remember(palette.isLight) {
                            if (palette.isLight) Color.White.copy(alpha = 0.80f) else Color.Unspecified
                        }
                        // iOS 27 Beta 1 合并式顶部功能玻璃胶囊（[ 🔍  ≡  ⋯ ] 一体化胶囊，浅色模式下带柔和外投影与清晰轮廓）
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.height(topPillHeight),
                        ) {
                            IsolatedRecomposeScope {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .ios27FloatingChromeElevation(
                                            isLight = palette.isLight,
                                            powerSave = powerSave,
                                        )
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.Chrome,
                                            backdrop = headerBackdrop,
                                            tintOverride = actionPillTintOverride,
                                            isInteractive = false,
                                            suspendVitroBlur = shelfEffectiveSuspendBlurState.value,
                                            showContrastBorder = false,
                                            showFingerHighlight = false,
                                        ),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(horizontal = if (isSelectionMode) 2.dp else 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (!isSelectionMode) {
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
                                    val onSortAnchorPlaced = remember {
                                        { coords: LayoutCoordinates -> sortAnchorCoords[0] = coords }
                                    }
                                    val onSortButtonClick = remember {
                                        {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            sortAnchorRect = sortAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                            showMoreMenu = false
                                            showSortMenu = true
                                        }
                                    }
                                    ShelfUnifiedActionPillButton(
                                        icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = if (searchExpanded) "收起搜索" else "搜索书架",
                                        tint = if (searchExpanded || searchQuery.isNotBlank()) accentOnGlass else palette.text,
                                        isLight = palette.isLight,
                                        animateIconChange = true,
                                        onClick = onSearchButtonClick,
                                    )

                                    Box(
                                        modifier = Modifier.onPlaced(onSortAnchorPlaced),
                                    ) {
                                        ShelfUnifiedActionPillButton(
                                            icon = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = "排序方式",
                                            tint = palette.text,
                                            isLight = palette.isLight,
                                            hidden = sortPopoverPresenting || showSortMenu,
                                            orbVisibility = sortOrbVisibilityProvider,
                                            onClick = onSortButtonClick,
                                        )
                                    }
                                }

                                val onMoreAnchorPlaced = remember {
                                    { coords: LayoutCoordinates -> moreAnchorCoords[0] = coords }
                                }
                                val onMoreButtonClick = remember {
                                    {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        moreAnchorRect = moreAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                        showSortMenu = false
                                        showMoreMenu = true
                                    }
                                }
                                Box(
                                    modifier = Modifier.onPlaced(onMoreAnchorPlaced),
                                ) {
                                    ShelfUnifiedActionPillButton(
                                        icon = Icons.Rounded.MoreHoriz,
                                        contentDescription = "更多操作",
                                        tint = palette.text,
                                        isLight = palette.isLight,
                                        hidden = morePopoverPresenting || showMoreMenu,
                                        orbVisibility = moreOrbVisibilityProvider,
                                        onClick = onMoreButtonClick,
                                    )
                                }
                            }
                        }
                    }
                }

                ShelfSearchFilterSlot(
                    targetSearchVisible = targetSearchVisible,
                    searchExpandAnim = searchExpandAnim,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    focusRequester = focusRequester,
                    palette = palette,
                    accentOnGlass = accentOnGlass,
                    headerBackdrop = headerBackdrop,
                    suspendBlurState = shelfEffectiveSuspendBlurState,
                )

                Spacer(modifier = Modifier.height(8.dp))

                ShelfFilterCapsuleTrack(
                    tabs = tabs,
                    selectedTab = selectedTab,
                    customShelves = customShelves,
                    books = books,
                    palette = palette,
                    accentOnGlass = accentOnGlass,
                    tabPillBackdrop = tabPillBackdrop,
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

            ShelfHeaderMenus(
                sortMode = sortMode,
                onSelectSortMode = { sortMode = it },
                showSortMenu = showSortMenu,
                onDismissSortMenu = { showSortMenu = false },
                sortAnchorRect = sortAnchorRect,
                onSortPresentingChanged = { sortPopoverPresenting = it },
                onSortOrbVisibilityChanged = { sortOrbVisibility = it },
                viewMode = viewMode,
                onSelectViewMode = { viewModeName = it.name },
                selectedTab = selectedTab,
                customShelves = customShelves,
                onRequestDeleteShelf = { shelfPendingDelete = it },
                showMoreMenu = showMoreMenu,
                onDismissMoreMenu = { showMoreMenu = false },
                moreAnchorRect = moreAnchorRect,
                onMorePresentingChanged = { morePopoverPresenting = it },
                onMoreOrbVisibilityChanged = { moreOrbVisibility = it },
                palette = palette,
                activeScreenBackdrop = activeScreenBackdrop,
            )
        }

        ShelfSeriesModalOverlay(
            activeSeriesBlockState = activeSeriesBlockState,
            retainedSeriesBlockState = retainedSeriesBlockState,
            activeSeriesBlockKeyState = activeSeriesBlockKeyState,
            seriesOriginRect = seriesOriginRect,
            onClearSeriesOriginRect = { seriesOriginRect = null },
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
            activeScreenBackdrop = activeScreenBackdrop,
            palette = palette,
            accentOnGlass = accentOnGlass,
            topInset = topInset,
            bottomInset = bottomInset,
            powerSave = powerSave,
            onReorderSeriesBooks = onReorderSeriesBooks,
            onRemoveFromSeries = onRemoveFromSeries,
            onGroupSeries = onGroupSeries,
            onLaunchBook = ::launchBook,
            onEditBook = { editingBook = it },
        )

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
            showDeleteConfirmDialog = showDeleteConfirmDialog,
            onShowDeleteConfirmDialogChange = { showDeleteConfirmDialog = it },
            selectedTab = selectedTab,
            onSelectedTabChange = { selectedTab = it },
            selectedBookIds = selectedBookIds,
            onClearSelection = {
                forceSelectionMode = false
                selectedBookIds = emptySet()
            },
            books = books,
            customShelves = customShelves,
            palette = palette,
            accentOnGlass = accentOnGlass,
            activeScreenBackdrop = activeScreenBackdrop,
            onUpdateBookMeta = onUpdateBookMeta,
            onAddShelf = onAddShelf,
            onDeleteShelf = onDeleteShelf,
            onMoveBooksToShelf = onMoveBooksToShelf,
            onGroupSeries = onGroupSeries,
            onDeleteBooks = onDeleteBooks,
        )
    }
}
