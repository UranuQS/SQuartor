package com.squartor.reader.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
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
    onOpenBook: (BookEntry, Rect?) -> Unit,
    onRemoveTransientRecent: (String) -> Unit,
    onClearTransientRecent: () -> Unit,
    onRemoveRecentBooks: (Set<String>) -> Unit,
    recentHiddenBeforeMillis: Long = 0L,
    recentHiddenBookIds: Set<String> = emptySet(),
    activeReaderBookId: String? = null,
    retainedReaderBookId: String? = null,
    retiringHeroBookIds: List<String> = emptyList(),
    onCommitPendingReorder: () -> Unit = {},
    onPersistListView: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave

    val pageBackdrop = rememberGlassBackdrop()
    val effectiveBackdrop = if (useRealtimeBackdrop) pageBackdrop else null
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
    val readerOrHeroActive = activeReaderBookId != null ||
        retainedReaderBookId != null ||
        retiringHeroBookIds.isNotEmpty()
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
                                book.remoteComicMeta != null,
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
                                book.remoteComicMeta != null,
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
        val alreadyTopToday = targetIdx == 0 && targetItem?.bucket == RecentReadingBucket.Today
        if (targetId == null || targetItem == null || alreadyTopToday || powerSave) {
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
    val selectionChromeVisible = isSelectionMode && !showClearMenu && !clearMenuPresenting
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // Layer 0 (recorded into pageBackdrop so top Liquid Glass controls refract live scrolling content!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(pageBackdrop) else Modifier)
                .background(canvasBg),
        ) {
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
                val overscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                val cols = if (listMode) 1 else 3

                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        state = gridState,
                        contentPadding = PaddingValues(
                            top = topBarHeightDp + 16.dp + 56.dp * searchExpandAnim.value,
                            start = 20.dp,
                            end = 20.dp,
                            bottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom) + 44.dp + 24.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (listMode) 0.dp else 13.dp),
                        verticalArrangement = Arrangement.spacedBy(if (listMode) 0.dp else 14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(overscrollMod),
                    ) {
                        if (pageSections.isEmpty()) {
                            item(key = "recent_empty_state", span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 96.dp, bottom = 48.dp),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                            contentDescription = null,
                                            tint = palette.muted.copy(alpha = 0.45f),
                                            modifier = Modifier.size(38.dp),
                                        )
                                        Text(
                                            text = when {
                                                searchQuery.isNotBlank() -> "没有匹配的阅读记录"
                                                tabFilter == RecentReadingFilterTab.All -> "还没有最近阅读记录"
                                                tabFilter == RecentReadingFilterTab.Local -> "还没有本地书籍阅读记录"
                                                else -> "还没有在线阅读记录"
                                            },
                                            color = palette.muted,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        } else {
                            pageSections.forEachIndexed { secIdx, (bucket, sectionItems) ->
                                item(
                                    key = "bucket_hdr_${bucket.name}",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .animateItem(
                                                fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                                fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                placementSpec = spring(dampingRatio = 0.86f, stiffness = 340f),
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
                                        )
                                    }
                                }

                                items(
                                    count = sectionItems.size,
                                    // Bucket-scoped key: same-bucket promotions (Today #3 -> Today #1) still
                                    // preserve identity & glide smoothly, while cross-bucket promotions
                                    // (Week/Earlier -> Today) dissolve cleanly in place instead of launching
                                    // the card upward through other covers, section headers, and the top bar!
                                    key = { idx -> "${bucket.name}::${sectionItems[idx].book.id}" },
                                ) { idx ->
                                    val model = sectionItems[idx]
                                    val itemKey = "${bucket.name}::${model.book.id}"
                                    val isSelected = model.book.id in selectedVisibleIds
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
                                    val itemModifier = Modifier
                                        .animateItem(
                                            fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                            fadeOutSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                            placementSpec = spring(dampingRatio = 0.80f, stiffness = 300f),
                                        )
                                        .graphicsLayer {
                                            val p = dissolveProgress.value.coerceIn(0f, 1f)
                                            if (p < 0.999f) {
                                                alpha = p
                                                val s = 0.84f + 0.16f * p
                                                scaleX = s
                                                scaleY = s
                                                translationY = -(1f - p) * 16.dp.toPx()
                                            }
                                        }
                                    val onItemClick: (Rect?) -> Unit = { rect ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isSelectionMode) {
                                            toggleSelection(model.book.id)
                                        } else {
                                            onOpenBook(model.book, rect)
                                        }
                                    }
                                    val onItemLongPress: (Rect?) -> Unit = { rect ->
                                        if (isSelectionMode) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            toggleSelection(model.book.id)
                                        } else if (!model.isOnShelf) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            contextTargetBook = model
                                            contextAnchorRect = rect
                                        }
                                    }
                                    if (listMode) {
                                        RecentReadingListRow(
                                            model = model,
                                            showDivider = idx < sectionItems.lastIndex,
                                            dividerColor = dividerColor,
                                            palette = palette,
                                            accentText = accentText,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = isSelected,
                                            selectionAccent = selectionAccent,
                                            onClick = onItemClick,
                                            onLongPress = onItemLongPress,
                                            modifier = itemModifier,
                                        )
                                    } else {
                                        RecentReadingGridCard(
                                            model = model,
                                            palette = palette,
                                            accentColor = accent,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = isSelected,
                                            selectionAccent = selectionAccent,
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
        }

        // Layer 1: 状态栏柔和渐隐遮罩（与书架 / 在读页同一条 StatusBarEdgeVeil）
        StatusBarEdgeVeil(
            topInset = topInset,
            palette = palette,
            extraFadeDp = 36.dp,
            surfaceColor = canvasBg,
            peakAlphaOverride = if (isLight) 0.42f else 0.38f,
            modifier = Modifier.align(Alignment.TopCenter),
        )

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
                    .padding(horizontal = 20.dp)
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val titlePillReveal by animateFloatAsState(
                    targetValue = if (selectionChromeVisible) 0f else 1f,
                    animationSpec = if (powerSave) {
                        tween(1)
                    } else if (selectionChromeVisible) {
                        tween(150, easing = FastOutSlowInEasing)
                    } else {
                        tween(200, easing = FastOutSlowInEasing)
                    },
                    label = "recentTitlePillReveal",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecentMorphingGlassCapsule(
                        selectionMode = selectionChromeVisible,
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
                                    imageVector = Icons.Rounded.ChevronLeft,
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
                                    icon = Icons.Rounded.Close,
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

                    if (titlePillReveal > 0.005f) {
                        val clampedTitleReveal = titlePillReveal.coerceIn(0f, 1f)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(44.dp)
                                .graphicsLayer {
                                    val s = 0.90f + 0.10f * clampedTitleReveal
                                    alpha = clampedTitleReveal
                                    scaleX = s
                                    scaleY = s
                                    compositingStrategy =
                                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                }
                                .drawBehind {
                                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                                }
                                .vitroInteractiveCard(
                                    shape = CircleShape,
                                    variant = Ios27GlassVariant.Chrome,
                                    palette = palette,
                                    style = readingStyle,
                                    backdrop = isolatedHeaderBackdrop,
                                    disableVitroBackdrop = isolatedHeaderBackdrop == null,
                                    verticalOnly = false,
                                    maxPullDp = 24.dp,
                                    useLayoutOffset = true,
                                    pressScaleTarget = 1.06f,
                                    showFingerHighlight = true,
                                    onClick = null,
                                )
                                .padding(horizontal = 16.dp),
                        ) {
                            Text(
                                text = "最近阅读",
                                color = palette.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                            )
                        }
                    }
                }

                val actionItems = listOf(
                    ShelfActionPillItem(
                        key = "view",
                        icon = if (isListView) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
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
                        icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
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
                        icon = Icons.Rounded.DeleteOutline,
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
                                icon = Icons.Rounded.SelectAll,
                                contentDescription = "全选",
                                tint = if (allVisibleSelected) accentText else palette.text,
                                isLight = isLight,
                                clickableEnabled = visibleBookIds.isNotEmpty(),
                                onClick = {
                                    if (!isSelectionMode) return@ShelfUnifiedActionPillButton
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedBookIds = visibleBookIds
                                },
                            )
                            ShelfUnifiedActionPillButton(
                                icon = Icons.Rounded.SwapHoriz,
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
                                icon = Icons.Rounded.Check,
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

        // Layer 2.5: 底部居中悬浮液态玻璃小 Dock（[ 全部 | 书架 | 漫画 ]，与书架/统计页同源物理引擎与色散液滴）
        androidx.compose.animation.AnimatedVisibility(
            visible = !searchExpanded && !isSelectionMode,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                androidx.compose.animation.slideInVertically(spring(dampingRatio = 0.84f, stiffness = 460f)) { h -> h / 2 },
            exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                androidx.compose.animation.slideOutVertically(
                    spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = 520f),
                ) { h -> h / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom) - 18.dp).coerceAtLeast(0.dp)),
        ) {
            Box(
                modifier = Modifier.drawBehind {
                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBottomBackdrop)
                },
            ) {
                StandaloneFloatingSegmentedMiniDock(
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
                )
            }
        }

        // 清除阅读历史：点击右上垃圾桶后，整颗功能胶囊原位形变为液态玻璃列表做二次确认；
        // 菜单呈现期间整颗胶囊让位，关闭归位时按 UI_DESIGN_SPEC §4 执行惯性回弹。
        val clearItems = remember(allItems.size) {
            listOf(
                VitroGlassPopoverItem(
                    label = "清除未收藏",
                    icon = Icons.Rounded.DeleteOutline,
                    tint = RecentDangerColor,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearTransientRecent()
                    },
                ),
                VitroGlassPopoverItem(
                    label = "选择书籍删除",
                    icon = Icons.Rounded.SelectAll,
                    tint = RecentDangerColor,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        enterSelection()
                    },
                ),
            )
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
            // 整颗胶囊本身就是形变主体：不叠加单个垃圾桶图标拷贝，避免看起来像「图标弹出列表」。
            anchorIcon = null,
            onPresentingChanged = { clearMenuPresenting = it },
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
                        icon = Icons.Rounded.DeleteOutline,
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
        )
    }
}
