package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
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
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.squartor.reader.ui.glass.BottomMiniDockScrollEdgeFade
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.DarkTopCoolBlackHeaderBand
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassSegmentedDock
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import com.squartor.reader.ui.glass.MINI_DOCK_PAD
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.glass.glassSceneBackdropWithHeroPatchFreeze
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class RecentReadingFilterTab(val label: String) {
    All("全部"),
    Local("本地"),
    Online("在线"),
}

internal enum class RecentReadingBucket(val label: String) {
    Today("今天"),
    Week("近 7 天"),
    Earlier("更早"),
}

internal data class RecentReadingItemModel(
    val book: BookEntry,
    val isOnShelf: Boolean,
    val isOnlineComic: Boolean,
    val timestampMillis: Long,
    val bucket: RecentReadingBucket,
    val totalReadSeconds: Int,
)

private val RecentDangerColor = Color(0xFFE5484D)

/**
 * Scheme A Full-Screen「最近阅读」Page (ZERO bottom dock, open-canvas chronological grouping,
 * 3-column grid default with 1-tap toggle to detailed reading log list, spring-gliding filter rail,
 * `tanh` vertical overscroll, and Hero cover transition into Reader).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun RecentReadingFullScreenPage(
    shelfBooks: List<BookEntry>,
    recentTransientBooks: List<BookEntry>,
    bookStats: Map<String, Map<String, Int>>,
    palette: AppPalette,
    onBack: () -> Unit,
    onOpenBook: (BookEntry, Rect?, com.squartor.reader.ui.glass.HeroLandingSlotKind) -> Unit,
    onRemoveTransientRecent: (String) -> Unit,
    onClearTransientRecent: () -> Unit,
    onRemoveRecentBooks: (Set<String>) -> Unit,
    recentHiddenBeforeMillis: Long = 0L,
    recentHiddenBookIds: Set<String> = emptySet(),
    activeReaderBookId: String? = null,
    retainedReaderBookId: String? = null,
    retiringHeroBookIds: List<String> = emptyList(),
    hasEarnedTimestampAdvance: (bookId: String, baselineMillis: Long) -> Boolean = { _, _ -> false },
    onCommitPendingReorder: () -> Unit = {},
    onPersistListView: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val recentFlipHost = LocalHomeSearchFlipHost.current
    val isDark = !palette.isLight
    val isLight = palette.isLight

    // Live zero-recomposition cover LayoutCoordinates map so closing Reader/Detail Hero flights
    // track fast-scrolled Recent Reading rows & Grid3 cells pixel-for-pixel at 144Hz.
    val liveCoverCoordsMap = remember { java.util.HashMap<String, LayoutCoordinates>() }
    DisposableEffect(recentFlipHost) {
        val resolver: (String) -> Rect? = { bookId ->
            liveCoverCoordsMap[bookId]
                ?.takeIf { it.isAttached }
                ?.unclippedVisibleBoundsInRoot()
                ?.takeUnless { it.isEmpty }
        }
        recentFlipHost?.recentReadingBookBoundsResolver = resolver
        onDispose {
            if (recentFlipHost?.recentReadingBookBoundsResolver === resolver) {
                recentFlipHost.recentReadingBookBoundsResolver = null
            }
            liveCoverCoordsMap.clear()
        }
    }

    val preBlurBundle = com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle(
        readingStyle = readingStyle,
        isLight = isLight,
    )
    val effectiveBackdrop = preBlurBundle.effectiveBackdrop
    val isolatedHeaderBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val isolatedBottomBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val canvasBg = palette.unifiedCanvasBackground
    val accent = if (isLight) palette.primary else palette.primarySoft
    val accentText = if (isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.20f)
    val dividerColor = palette.text.copy(alpha = if (isLight) 0.08f else 0.09f)

    var selectedFilter by remember { mutableStateOf(RecentReadingFilterTab.All) }
    var isListView by remember { mutableStateOf(readingStyle.recentReadingListView) }
    LaunchedEffect(readingStyle.recentReadingListView) {
        if (isListView != readingStyle.recentReadingListView) {
            isListView = readingStyle.recentReadingListView
        }
    }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf(setOf<String>()) }
    var showClearMenu by remember { mutableStateOf(false) }
    var clearMenuPresenting by remember { mutableStateOf(false) }
    var clearOrbVisibility by remember { mutableFloatStateOf(1f) }
    var clearAnchorRect by remember { mutableStateOf<Rect?>(null) }
    val clearAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // 与书架右上角排序 / 更多菜单一致：整颗功能胶囊作为形变锚点，并在菜单展开期间整体让位。
    val clearPillVisibilityProvider = remember {
        {
            if (showClearMenu) 0f else clearOrbVisibility
        }
    }
    val searchExpandAnim = remember { Animatable(0f) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val suspendBlurState = remember { mutableStateOf(false) }
    val recentMiniDockLabels = remember { listOf("全部", "本地", "在线") }
    LaunchedEffect(searchExpanded) {
        searchExpandAnim.animateTo(
            targetValue = if (searchExpanded) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        )
        if (searchExpanded) runCatching { focusRequester.requestFocus() }
    }
    var contextTargetBook by remember { mutableStateOf<RecentReadingItemModel?>(null) }
    var contextAnchorRect by remember { mutableStateOf<Rect?>(null) }

    fun exitSelection() {
        isSelectionMode = false
        selectedBookIds = emptySet()
    }

    fun enterSelection() {
        searchQuery = ""
        searchExpanded = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        contextTargetBook = null
        contextAnchorRect = null
        selectedBookIds = emptySet()
        isSelectionMode = true
    }

    BackHandler(enabled = isSelectionMode) {
        exitSelection()
    }

    // Coordinate post-Reader return choreography 1:1 with Shelf (`retiringHeroFlights`):
    // 1) Keep list order frozen across Reader open AND the entire closing Hero return flight
    //    (`retiringHeroBookIds.isNotEmpty()`), because `activeReaderBookId` & `retainedReaderBookId`
    //    turn null on Frame 0 of the closing flight while `heroSlotAlpha` is still 0f!
    // 2) Once the Hero cover has 100% landed in its original slot (`alpha == 1f`), either:
    //    - Glide directly to slot 0 if already near top of Today on screen 1; OR
    //    - Smoothly dissolve the card IN PLACE (250ms) and keep it hidden until the reordered
    //      list arrives (zero 1-frame pop-back), so every neighbor card visibly glides forward!
    val readerSessionActive = activeReaderBookId != null || retainedReaderBookId != null
    val readerOrHeroActive = readerSessionActive || retiringHeroBookIds.isNotEmpty()
    var lastReturnedBookId by remember { mutableStateOf<String?>(null) }
    var reorderHoldActive by remember { mutableStateOf(false) }
    var dissolvingBookId by remember { mutableStateOf<String?>(null) }
    val activeFirstVisibleIndexRef = remember { intArrayOf(0) }
    val activeFirstVisibleOffsetRef = remember { intArrayOf(0) }
    var pendingAnchorRestore by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    if (readerOrHeroActive) {
        val currentId = activeReaderBookId ?: retainedReaderBookId ?: retiringHeroBookIds.lastOrNull()
        if (currentId != null) lastReturnedBookId = currentId
        reorderHoldActive = true
        dissolvingBookId = null
        pendingAnchorRestore = null
    }
    val frozenShelfHolder = remember { arrayOf(shelfBooks) }
    val frozenTransientHolder = remember { arrayOf(recentTransientBooks) }
    if (!reorderHoldActive || frozenShelfHolder[0].isEmpty()) {
        frozenShelfHolder[0] = shelfBooks
    }
    if (!reorderHoldActive || frozenTransientHolder[0].isEmpty()) {
        frozenTransientHolder[0] = recentTransientBooks
    }
    val effectiveShelfBooks = frozenShelfHolder[0]
    val effectiveTransientBooks = frozenTransientHolder[0]

    DisposableEffect(Unit) {
        onDispose {
            if (reorderHoldActive) {
                onCommitPendingReorder()
            }
        }
    }

    // Merge shelf read books + non-shelf transient online comics into chronological buckets
    val allItems = remember(
        effectiveShelfBooks,
        effectiveTransientBooks,
        bookStats,
        recentHiddenBeforeMillis,
        recentHiddenBookIds,
    ) {
        val zone = ZoneId.systemDefault()
        val todayDate = LocalDate.now(zone)
        val weekCutoffDate = todayDate.minusDays(6)
        val shelfIds = effectiveShelfBooks.mapTo(HashSet()) { it.id }

        val merged = buildList {
            effectiveShelfBooks.forEach { book ->
                if (book.lastReadAtMillis != null || book.progress > 0.0) {
                    val ts = book.lastReadAtMillis ?: book.importedAtMillis
                    // 「选择书籍删除」：按书籍 ID 隐藏书架记录，不动书籍 / 进度 / 书架 / 统计。
                    if (book.id in recentHiddenBookIds) return@forEach
                    // 「全部清除」水位线：只隐藏记录，不动进度 / 书架 / 统计；再次阅读会重新出现
                    if (recentHiddenBeforeMillis > 0L && ts <= recentHiddenBeforeMillis) return@forEach
                    val date = Instant.ofEpochMilli(ts.coerceAtLeast(0L)).atZone(zone).toLocalDate()
                    val bucket = when {
                        !date.isBefore(todayDate) -> RecentReadingBucket.Today
                        !date.isBefore(weekCutoffDate) -> RecentReadingBucket.Week
                        else -> RecentReadingBucket.Earlier
                    }
                    val totalSec = bookStats[book.id]?.values?.sum() ?: 0
                    add(
                        RecentReadingItemModel(
                            book = book,
                            isOnShelf = true,
                            isOnlineComic = book.format == BookFormat.webComic ||
                                book.format == BookFormat.webNovel ||
                                book.remoteComicMeta != null ||
                                book.remoteNovelMeta != null,
                            timestampMillis = ts,
                            bucket = bucket,
                            totalReadSeconds = totalSec,
                        ),
                    )
                }
            }
            effectiveTransientBooks.forEach { book ->
                if (book.id !in shelfIds) {
                    val ts = book.lastReadAtMillis ?: book.importedAtMillis
                    val date = Instant.ofEpochMilli(ts.coerceAtLeast(0L)).atZone(zone).toLocalDate()
                    val bucket = when {
                        !date.isBefore(todayDate) -> RecentReadingBucket.Today
                        !date.isBefore(weekCutoffDate) -> RecentReadingBucket.Week
                        else -> RecentReadingBucket.Earlier
                    }
                    val totalSec = bookStats[book.id]?.values?.sum() ?: 0
                    add(
                        RecentReadingItemModel(
                            book = book,
                            isOnShelf = false,
                            isOnlineComic = book.format == BookFormat.webComic ||
                                book.format == BookFormat.webNovel ||
                                book.remoteComicMeta != null ||
                                book.remoteNovelMeta != null,
                            timestampMillis = ts,
                            bucket = bucket,
                            totalReadSeconds = totalSec,
                        ),
                    )
                }
            }
        }
        merged.sortedWith(
            compareByDescending<RecentReadingItemModel> { it.timestampMillis }
                .thenByDescending { it.book.progress },
        )
    }

    LaunchedEffect(readerOrHeroActive) {
        if (readerOrHeroActive || !reorderHoldActive) return@LaunchedEffect
        val targetId = lastReturnedBookId
        val targetIdx = if (targetId != null) allItems.indexOfFirst { it.book.id == targetId } else -1
        val targetItem = allItems.getOrNull(targetIdx)
        val liveTargetBook = if (targetId != null) {
            shelfBooks.firstOrNull { it.id == targetId }
                ?: recentTransientBooks.firstOrNull { it.id == targetId }
        } else {
            null
        }
        val liveTargetTs = liveTargetBook?.let { it.lastReadAtMillis ?: it.importedAtMillis } ?: 0L
        val timestampAdvanced = targetId != null && targetItem != null && (
            liveTargetTs > targetItem.timestampMillis ||
                hasEarnedTimestampAdvance(targetId, targetItem.timestampMillis)
            )
        val alreadyTopToday = targetIdx == 0 && targetItem?.bucket == RecentReadingBucket.Today
        if (targetId == null || targetItem == null || alreadyTopToday || !timestampAdvanced) {
            dissolvingBookId = null
            reorderHoldActive = false
            onCommitPendingReorder()
            return@LaunchedEffect
        }
        val nearVisibleTop = activeFirstVisibleIndexRef[0] == 0 &&
            targetItem.bucket == RecentReadingBucket.Today &&
            targetIdx in 1..5
        if (nearVisibleTop) {
            delay(160L)
            reorderHoldActive = false
            onCommitPendingReorder()
        } else {
            // Hero cover is now 100% landed and visible (`alpha == 1f`). Hold 120ms so landing
            // feels grounded, then dissolve IN PLACE over 250ms before committing reorder!
            delay(120L)
            dissolvingBookId = targetId
            delay(260L)
            val savedFirstIdx = activeFirstVisibleIndexRef[0]
            val savedFirstOff = activeFirstVisibleOffsetRef[0]
            if (savedFirstIdx > 0) {
                pendingAnchorRestore = savedFirstIdx to savedFirstOff
            }
            reorderHoldActive = false
            onCommitPendingReorder()
            // Keep `dissolvingBookId` held until the promoted book actually leaves its old slot
            // (so it NEVER flashes back to alpha = 1f for 1 frame before LazyGrid reorders).
            withTimeoutOrNull(320L) {
                snapshotFlow {
                    val idxNow = allItems.indexOfFirst { it.book.id == targetId }
                    idxNow != targetIdx
                }.first { it }
            }
            dissolvingBookId = null
        }
    }

    val filteredItems = remember(allItems, selectedFilter, searchQuery) {
        val base = when (selectedFilter) {
            RecentReadingFilterTab.All -> allItems
            RecentReadingFilterTab.Local -> allItems.filter { !it.isOnlineComic }
            RecentReadingFilterTab.Online -> allItems.filter { it.isOnlineComic }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) base else base.filter {
            it.book.title.contains(q, ignoreCase = true) || it.book.author.contains(q, ignoreCase = true)
        }
    }
    val groupedSections = remember(filteredItems) {
        RecentReadingBucket.entries.mapNotNull { bucket ->
            val items = filteredItems.filter { it.bucket == bucket }
            if (items.isEmpty()) null else bucket to items
        }
    }
    val visibleBookIds = remember(filteredItems) { filteredItems.mapTo(LinkedHashSet()) { it.book.id } }
    val selectedVisibleIds = remember(selectedBookIds, visibleBookIds) {
        selectedBookIds.filterTo(LinkedHashSet()) { it in visibleBookIds }
    }
    val allVisibleSelected = visibleBookIds.isNotEmpty() && selectedVisibleIds.size == visibleBookIds.size
    val selectionAccent = if (isLight) palette.primary else palette.accentText

    fun toggleSelection(bookId: String) {
        selectedBookIds = if (bookId in selectedBookIds) {
            selectedBookIds - bookId
        } else {
            selectedBookIds + bookId
        }
    }

    // 单行顶栏(44) + 搜索槽(展开 56)；分段筛选已迁移至底部悬浮液态玻璃小 Dock，顶部释放更大阅读画布
    val topBarHeightDp = topInset + 10.dp + 44.dp

    com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur(preBlurBundle) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // Layer 0 (recorded into pageBackdrop & pre-blurred into SubpageGlassPreBlurBundle so top &
        // hoisted bottom Liquid Glass controls run Single-Pass AGSL + BigGlow with zero white-hole snap!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .subpageGlassSceneBackdrop(
                    bundle = preBlurBundle,
                    fullFrameBakeProvider = { showClearMenu || clearMenuPresenting || contextTargetBook != null },
                    useHeroPatchFreeze = true,
                    recordAndBakeEnabledProvider = {
                        val host = recentFlipHost
                        val detailOpaque = host != null &&
                            (host.detailPageOverlayContentState.value != null || host.standaloneDetailLaunchState.value != null) &&
                            host.detailHeroBackdropDepthState.floatValue >= com.squartor.reader.HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                        !detailOpaque
                    },
                )
                .background(canvasBg),
        ) {
            DarkTopCoolBlackHeaderBand(
                topInset = topInset,
                isLight = isLight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            AnimatedContent(
                targetState = Pair(isListView, selectedFilter),
                transitionSpec = {
                    (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(130, easing = FastOutSlowInEasing))
                },
                label = "recentReadingContentSwitch",
                modifier = Modifier.fillMaxSize(),
            ) { (listMode, tabFilter) ->
                // Strictly derive each AnimatedContent page's sections from its own `tabFilter`
                // so the exiting tab never re-layouts or triggers animateItem ghost covers at top-right!
                val pageSections = remember(allItems, tabFilter, searchQuery) {
                    val base = when (tabFilter) {
                        RecentReadingFilterTab.All -> allItems
                        RecentReadingFilterTab.Local -> allItems.filter { !it.isOnlineComic }
                        RecentReadingFilterTab.Online -> allItems.filter { it.isOnlineComic }
                    }
                    val q = searchQuery.trim()
                    val filtered = if (q.isEmpty()) base else base.filter {
                        it.book.title.contains(q, ignoreCase = true) || it.book.author.contains(q, ignoreCase = true)
                    }
                    RecentReadingBucket.entries.mapNotNull { bucket ->
                        val items = filtered.filter { it.bucket == bucket }
                        if (items.isEmpty()) null else bucket to items
                    }
                }
                val gridState = rememberLazyGridState()
                SideEffect {
                    activeFirstVisibleIndexRef[0] = gridState.firstVisibleItemIndex
                    activeFirstVisibleOffsetRef[0] = gridState.firstVisibleItemScrollOffset
                }
                LaunchedEffect(allItems, pendingAnchorRestore) {
                    val restore = pendingAnchorRestore ?: return@LaunchedEffect
                    if (!reorderHoldActive) {
                        val (savedIdx, savedOff) = restore
                        if (savedIdx > 0 && gridState.firstVisibleItemIndex == 0 && !gridState.isScrollInProgress) {
                            gridState.scrollToItem(savedIdx, savedOff)
                        }
                        pendingAnchorRestore = null
                    }
                }
                val leadingBucketName = pageSections.firstOrNull()?.first?.name
                var prevLeadingBucketName by remember(tabFilter, listMode) { mutableStateOf(leadingBucketName) }
                LaunchedEffect(leadingBucketName) {
                    val prev = prevLeadingBucketName
                    prevLeadingBucketName = leadingBucketName
                    // When reading a Week/Earlier book promotes it into a newly created Today bucket
                    // above the previously anchored header while the user is resting near the top,
                    // keep index 0 in view so the card visibly glides into Today instead of scrolling offscreen.
                    if (prev != null && leadingBucketName != null && prev != leadingBucketName &&
                        gridState.firstVisibleItemIndex <= 2 && !gridState.isScrollInProgress
                    ) {
                        gridState.scrollToItem(0, 0)
                    }
                }
                val overscrollMod = Modifier.shelfTanhVerticalOverscroll()
                val cols = if (listMode) 1 else 3

                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        state = gridState,
                        flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                        contentPadding = PaddingValues(
                            top = topBarHeightDp + 16.dp + 56.dp * searchExpandAnim.value,
                            start = 16.dp,
                            end = 16.dp,
                            bottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom) + 44.dp + 24.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (listMode) 0.dp else 10.5.dp),
                        verticalArrangement = Arrangement.spacedBy(if (listMode) 0.dp else 14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(overscrollMod),
                    ) {
                        if (pageSections.isEmpty()) {
                            item(
                                key = "recent_empty_state",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "recent_empty",
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 88.dp, bottom = 48.dp),
                                ) {
                                    AppleEmptyStateView(
                                        icon = if (searchQuery.isNotBlank()) SquartorIcons.Search else SquartorIcons.MenuBook,
                                        headline = when {
                                            searchQuery.isNotBlank() -> "没有匹配的阅读记录"
                                            tabFilter == RecentReadingFilterTab.All -> "还没有最近阅读记录"
                                            tabFilter == RecentReadingFilterTab.Local -> "还没有本地书籍阅读记录"
                                            else -> "还没有在线阅读记录"
                                        },
                                        subtitle = if (searchQuery.isNotBlank()) {
                                            "试试调整书名或作者关键词"
                                        } else {
                                            "打开任意本地书籍或在线作品后，阅读足迹会出现在这里"
                                        },
                                        palette = palette,
                                    )
                                }
                            }
                        } else {
                            pageSections.forEachIndexed { secIdx, (bucket, sectionItems) ->
                                item(
                                    key = "bucket_hdr_${bucket.name}",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "recent_hdr",
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .animateItem(
                                                fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                                fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                            )
                                            .fillMaxWidth()
                                            .padding(
                                                top = if (secIdx == 0) 2.dp else 12.dp,
                                                bottom = if (listMode) 6.dp else 2.dp,
                                            ),
                                    ) {
                                        Text(
                                            text = bucket.label,
                                            color = palette.text,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Text(
                                            text = "${sectionItems.size} 本",
                                            color = palette.muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                        )
                                    }
                                }

                                val hasActiveDissolve = dissolvingBookId != null
                                items(
                                    count = sectionItems.size,
                                    // Bucket-scoped key: same-bucket promotions (Today #3 -> Today #1) still
                                    // preserve identity & glide smoothly, while cross-bucket promotions
                                    // (Week/Earlier -> Today) dissolve cleanly in place instead of launching
                                    // the card upward through other covers, section headers, and the top bar!
                                    key = { idx -> "${bucket.name}::${sectionItems[idx].book.id}" },
                                    contentType = { if (listMode) "recent_list" else "recent_grid" },
                                ) { idx ->
                                    val model = sectionItems[idx]
                                    val itemKey = "${bucket.name}::${model.book.id}"
                                    val isSelected = model.book.id in selectedVisibleIds
                                    val dissolveMod = if (hasActiveDissolve) {
                                        val isDissolvingCard = dissolvingBookId == model.book.id
                                        val dissolveProgress = remember(itemKey) { Animatable(1f) }
                                        LaunchedEffect(isDissolvingCard) {
                                            if (isDissolvingCard) {
                                                dissolveProgress.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                                                )
                                            } else {
                                                dissolveProgress.snapTo(1f)
                                            }
                                        }
                                        Modifier.graphicsLayer {
                                            val p = dissolveProgress.value.coerceIn(0f, 1f)
                                            if (p < 0.999f) {
                                                alpha = p
                                                val s = 0.84f + 0.16f * p
                                                scaleX = s
                                                scaleY = s
                                                translationY = -(1f - p) * 16.dp.toPx()
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                    val itemModifier = Modifier
                                        .animateItem(
                                            fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                            fadeOutSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                            placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                        )
                                        .then(dissolveMod)
                                    val onCoverPlacedItem = remember(model.book.id) {
                                        { coords: LayoutCoordinates ->
                                            liveCoverCoordsMap[model.book.id] = coords
                                        }
                                    }
                                    val onItemClick = remember(model.book, isSelectionMode, listMode) {
                                        { rect: Rect? ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (isSelectionMode) {
                                                toggleSelection(model.book.id)
                                            } else {
                                                val slotKind = if (listMode) {
                                                    com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingList
                                                } else {
                                                    com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingGrid
                                                }
                                                onOpenBook(model.book, rect, slotKind)
                                            }
                                        }
                                    }
                                    val onItemLongPress = remember(model, isSelectionMode) {
                                        { rect: Rect? ->
                                            if (isSelectionMode) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                toggleSelection(model.book.id)
                                            } else if (!model.isOnShelf) {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                contextTargetBook = model
                                                contextAnchorRect = rect
                                            }
                                        }
                                    }
                                    if (listMode) {
                                        RecentReadingListRow(
                                            model = model,
                                            showDivider = idx < sectionItems.lastIndex,
                                            dividerColor = dividerColor,
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = isSelected,
                                            selectionAccent = selectionAccent,
                                            onCoverPlaced = onCoverPlacedItem,
                                            onClick = onItemClick,
                                            onLongPress = onItemLongPress,
                                            modifier = itemModifier,
                                        )
                                    } else {
                                        RecentReadingGridCard(
                                            model = model,
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = isSelected,
                                            selectionAccent = selectionAccent,
                                            onCoverPlaced = onCoverPlacedItem,
                                            onClick = onItemClick,
                                            onLongPress = onItemLongPress,
                                            modifier = itemModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            BottomMiniDockScrollEdgeFade(
                bottomInset = navBottom,
                isLight = isLight,
                lightColor = canvasBg,
                visible = !searchExpanded && !isSelectionMode,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            // Layer 1: 顶部软边缘渐隐置于 backdrop 内部，与底部渐隐对称（让顶栏玻璃实时折射柔化后的封面）
            StatusBarEdgeVeil(
                topInset = topInset,
                palette = palette,
                extraFadeDp = if (isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_TOP_BAR_EXTRA_DP.dp else 36.dp,
                surfaceColor = if (isLight) canvasBg else DarkCoolEdgeBlack,
                peakAlphaOverride = if (isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.38f,
                useVitroLightEase = isLight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // Layer 2: 与书架页完全一致的顶部液态玻璃控制栏（可拖动果冻位移 + 按压缩放 + 手指高光）
        //   [ ← 最近阅读 ]                       [ ⊞/☰  🔍  🗑 ]
        //   [ 搜索滤书条（展开时）]
        //   [ 全部 51 | 书架 39 | 在线漫画 16 ]  ← 可拖动液态玻璃分段胶囊（ShelfFilterCapsuleTrack）
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RecentMorphingGlassCapsule(
                    selectionMode = isSelectionMode,
                    palette = palette,
                    backdrop = isolatedHeaderBackdrop,
                    height = 44.dp,
                    onNormalClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                    normalContent = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = SquartorIcons.ChevronLeft,
                                contentDescription = "返回",
                                tint = palette.text,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    },
                    selectionContent = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(44.dp),
                        ) {
                            ShelfUnifiedActionPillButton(
                                icon = SquartorIcons.Close,
                                contentDescription = "退出选择",
                                tint = palette.text,
                                isLight = isLight,
                                onClick = {
                                    if (!isSelectionMode) return@ShelfUnifiedActionPillButton
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    exitSelection()
                                },
                            )
                        }
                    },
                    modifier = Modifier.drawBehind {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                    },
                )

                val actionItems = listOf(
                    ShelfActionPillItem(
                        key = "view",
                        icon = if (isListView) SquartorIcons.GridView else SquartorIcons.ViewList,
                        contentDescription = if (isListView) "切换为三列网格" else "切换为列表视图",
                        tint = palette.text,
                        animateIconChange = true,
                        onClick = {
                            if (isSelectionMode) return@ShelfActionPillItem
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val nextListView = !isListView
                            isListView = nextListView
                            onPersistListView(nextListView)
                        },
                    ),
                    ShelfActionPillItem(
                        key = "search",
                        icon = if (searchExpanded) SquartorIcons.Close else SquartorIcons.Search,
                        contentDescription = if (searchExpanded) "收起搜索" else "搜索阅读记录",
                        tint = if (searchExpanded || searchQuery.isNotBlank()) accentText else palette.text,
                        animateIconChange = true,
                        onClick = {
                            if (isSelectionMode) return@ShelfActionPillItem
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (searchExpanded) {
                                searchQuery = ""
                                searchExpanded = false
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            } else {
                                searchExpanded = true
                            }
                        },
                    ),
                    ShelfActionPillItem(
                        key = "clear",
                        icon = SquartorIcons.DeleteOutline,
                        contentDescription = "清除阅读历史",
                        tint = if (allItems.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text,
                        onClick = {
                            if (isSelectionMode) return@ShelfActionPillItem
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (allItems.isNotEmpty()) {
                                clearAnchorRect = clearAnchorCoords[0]
                                    ?.takeIf { it.isAttached }
                                    ?.boundsInRoot()
                                showClearMenu = true
                            }
                        },
                    ),
                )
                RecentMorphingGlassCapsule(
                    selectionMode = isSelectionMode,
                    palette = palette,
                    height = 44.dp,
                    backdrop = isolatedHeaderBackdrop,
                    wholePillVisibility = clearPillVisibilityProvider,
                    wholePillHidden = showClearMenu || clearMenuPresenting,
                    onWholePillPlaced = { coords -> clearAnchorCoords[0] = coords },
                    normalContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp),
                        ) {
                            actionItems.forEach { item ->
                                ShelfUnifiedActionPillButton(
                                    icon = item.icon,
                                    contentDescription = item.contentDescription,
                                    tint = item.tint,
                                    isLight = isLight,
                                    hidden = item.hidden,
                                    orbVisibility = item.orbVisibility,
                                    animateIconChange = item.animateIconChange,
                                    onClick = item.onClick,
                                )
                            }
                        }
                    },
                    selectionContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp),
                        ) {
                            ShelfUnifiedActionPillButton(
                                icon = if (allVisibleSelected) SquartorIcons.CheckCircle else SquartorIcons.SelectAll,
                                contentDescription = if (allVisibleSelected) "取消全选" else "全选",
                                tint = if (allVisibleSelected) accentText else palette.text,
                                isLight = isLight,
                                clickableEnabled = visibleBookIds.isNotEmpty(),
                                onClick = {
                                    if (!isSelectionMode) return@ShelfUnifiedActionPillButton
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedBookIds = if (allVisibleSelected) emptySet() else visibleBookIds
                                },
                            )
                            ShelfUnifiedActionPillButton(
                                icon = SquartorIcons.SwapHoriz,
                                contentDescription = "反选",
                                tint = palette.text,
                                isLight = isLight,
                                clickableEnabled = visibleBookIds.isNotEmpty(),
                                onClick = {
                                    if (!isSelectionMode) return@ShelfUnifiedActionPillButton
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedBookIds = visibleBookIds - selectedVisibleIds
                                },
                            )
                            ShelfUnifiedActionPillButton(
                                icon = SquartorIcons.Check,
                                contentDescription = "确认删除",
                                tint = RecentDangerColor.copy(alpha = if (selectedVisibleIds.isEmpty()) 0.38f else 1f),
                                isLight = isLight,
                                clickableEnabled = selectedVisibleIds.isNotEmpty(),
                                onClick = {
                                    if (!isSelectionMode) return@ShelfUnifiedActionPillButton
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRemoveRecentBooks(selectedVisibleIds.toSet())
                                    exitSelection()
                                },
                            )
                        }
                    },
                    modifier = Modifier.drawBehind {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                    },
                )
            }

            Box(
                modifier = Modifier.drawBehind {
                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                },
            ) {
                ShelfSearchFilterSlot(
                    targetSearchVisible = searchExpanded && !isSelectionMode,
                    searchExpandAnim = searchExpandAnim,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    focusRequester = focusRequester,
                    palette = palette,
                    accentOnGlass = accentText,
                    headerBackdrop = isolatedHeaderBackdrop,
                    suspendBlurState = suspendBlurState,
                )
            }
        }

        // Layer 2.5: 底部居中悬浮液态玻璃小 Dock（[ 全部 | 书架 | 漫画 ]，提升至 z=66f 与主发现页共享 Hero 退场/返场）
        val recentBottomDockVis by animateFloatAsState(
            targetValue = if (!searchExpanded && !isSelectionMode) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (!searchExpanded && !isSelectionMode) 180 else 140,
                easing = FastOutSlowInEasing,
            ),
            label = "recentMiniDockVis",
        )
        SubpageBottomMiniDockPortal(slotKey = "recent_reading") {
            com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur(preBlurBundle) {
                if (recentBottomDockVis > 0.004f) {
                    val segPillWidthDp = 68.dp * recentMiniDockLabels.size + MINI_DOCK_PAD * 2
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom))
                            .graphicsLayer {
                                alpha = recentBottomDockVis
                                translationY = (1f - recentBottomDockVis) * 20.dp.toPx()
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            }
                            .width(segPillWidthDp)
                            .height(MINI_DOCK_HEIGHT)
                            .drawBehind {
                                syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBottomBackdrop)
                            },
                    ) {
                        LiquidGlassSegmentedDock(
                            labels = recentMiniDockLabels,
                            selectedIndex = selectedFilter.ordinal,
                            onSelectIndex = { idx ->
                                RecentReadingFilterTab.entries.getOrNull(idx)?.let { next ->
                                    if (selectedFilter != next) {
                                        exitSelection()
                                        selectedFilter = next
                                    }
                                }
                            },
                            palette = palette,
                            backdrop = isolatedBottomBackdrop,
                            slotWidth = 68.dp,
                            style = readingStyle,
                            isHidden = recentBottomDockVis <= 0.004f,
                            touchEnabled = !searchExpanded && !isSelectionMode,
                            modifier = Modifier.wrapContentSize(unbounded = true),
                        )
                    }
                }
            }
        }

        // 清除阅读历史：点击右上垃圾桶后，整颗功能胶囊原位形变为液态玻璃列表做二次确认；
        // 菜单呈现期间整颗胶囊让位，关闭归位时按 DESIGN.md §4 执行无回弹平滑落位。
        val clearItems = remember(allItems.size, onClearTransientRecent) {
            listOf(
                VitroGlassPopoverItem(
                    label = "清除未收藏",
                    icon = SquartorIcons.DeleteOutline,
                    tint = RecentDangerColor,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearTransientRecent()
                    },
                ),
                VitroGlassPopoverItem(
                    label = "选择书籍删除",
                    icon = SquartorIcons.SelectAll,
                    tint = RecentDangerColor,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        enterSelection()
                    },
                ),
            )
        }
        val clearAnchorContent: @Composable () -> Unit = remember(
            isSelectionMode,
            allVisibleSelected,
            selectedVisibleIds.isEmpty(),
            isListView,
            searchExpanded,
            searchQuery,
            allItems.isEmpty(),
            palette.text,
            accentText,
        ) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .padding(horizontal = 4.dp),
                ) {
                    val anchorIcons = if (isSelectionMode) {
                        listOf(
                            (if (allVisibleSelected) SquartorIcons.CheckCircle else SquartorIcons.SelectAll) to
                                (if (allVisibleSelected) accentText else palette.text),
                            SquartorIcons.SwapHoriz to palette.text,
                            SquartorIcons.Check to
                                RecentDangerColor.copy(alpha = if (selectedVisibleIds.isEmpty()) 0.38f else 1f),
                        )
                    } else {
                        listOf(
                            (if (isListView) SquartorIcons.GridView else SquartorIcons.ViewList) to palette.text,
                            (if (searchExpanded) SquartorIcons.Close else SquartorIcons.Search) to
                                (if (searchExpanded || searchQuery.isNotBlank()) accentText else palette.text),
                            SquartorIcons.DeleteOutline to
                                (if (allItems.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text),
                        )
                    }
                    anchorIcons.forEach { (icon, tint) ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
        VitroGlassPopoverMenu(
            visible = showClearMenu,
            anchorBoundsInRoot = clearAnchorRect,
            items = clearItems,
            palette = palette,
            onDismiss = { showClearMenu = false },
            backdrop = effectiveBackdrop,
            width = 212.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorContent = clearAnchorContent,
            onPresentingChanged = { presenting ->
                clearMenuPresenting = presenting
                if (!presenting) {
                    clearOrbVisibility = 1f
                }
            },
            onOrbVisibilityChanged = { clearOrbVisibility = it },
        )

        // Long-press action menu for removing a single transient online comic from Recent Reading
        val targetForMenu = contextTargetBook
        val itemMenuItems = remember(targetForMenu?.book?.id) {
            if (targetForMenu == null) {
                emptyList()
            } else {
                listOf(
                    VitroGlassPopoverItem(
                        label = "移出最近阅读",
                        icon = SquartorIcons.DeleteOutline,
                        tint = RecentDangerColor,
                        onClick = {
                            onRemoveTransientRecent(targetForMenu.book.id)
                            contextTargetBook = null
                        },
                    ),
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = targetForMenu != null,
            anchorBoundsInRoot = contextAnchorRect,
            items = itemMenuItems,
            palette = palette,
            onDismiss = { contextTargetBook = null },
            backdrop = effectiveBackdrop,
            width = 164.dp,
            anchorCornerDp = 14.dp,
            anchorContent = {
                Text(
                    text = targetForMenu?.book?.title?.displayAppZh().orEmpty(),
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            },
        )
    }
    }
}
