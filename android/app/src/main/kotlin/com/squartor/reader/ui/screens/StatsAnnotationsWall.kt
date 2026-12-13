package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar
import com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.scrollEdgeVeil
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs

/**
 * Full-Library Bookmarks & Annotations Statistics Wall (`全书书签与标注统计墙`):
 * - Designed as the back face of Stats Screen's dual canvas (3D card-flip sibling to the Cover Poster Wall).
 * - 1:1 Shelf-aligned chrome: second-row 3-slot Liquid Glass capsule (`书签 N | 划线 N | 想法 N`) hosted natively
 *   inside `SharedSecondaryMorphCapsule`, paired with the top-right 3-icon action capsule (`🔍 搜索 | ≡ 排序 | 📖 书籍筛选`).
 * - Smooth `AnimatedVisibility` 5-color fluorescent highlighter dots for both `划线` and `想法`.
 * - 2-column staggered masonry (`LazyVerticalStaggeredGrid`) rendering L1 Tonal Bento excerpt cards
 *   (fluorescent vertical bar, 15sp quote excerpt, soft note callout, mini book cover + chapter caption) and
 *   manga bookmark cards (actual page thumbnail with corner page badge, graceful fallback when unavailable).
 * - Typographic empty state anchored at upper-third (~38%) with direct all-time period escape hatch.
 */
@Composable
internal fun StatsAnnotationsWallContent(
    books: List<BookEntry>,
    annotationsByBook: Map<String, List<ReaderAnnotation>>,
    granularity: StatsGranularity,
    periodLabel: String,
    palette: AppPalette,
    onOpenAnnotation: (book: BookEntry, chapterIndex: Int, charOffset: Int, sourceRect: Rect?) -> Unit,
    modifier: Modifier = Modifier,
    periodOffset: Int = 0,
    nowMillis: Long = System.currentTimeMillis(),
    topBarPadding: Dp = 0.dp,
    bottomDockPadding: Dp = 0.dp,
    backdrop: GlassBackdrop? = null,
    colorSemantics: Map<Int, String> = emptyMap(),
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)? = null,
    onCopySnippet: ((StatsAnnotationWallItem) -> Unit)? = null,
    onExportItemMarkdown: ((StatsAnnotationWallItem) -> Unit)? = null,
    onDeleteBookmark: ((bookId: String, bookmarkId: String) -> Unit)? = null,
    onDeleteAnnotation: ((bookId: String, annotationId: String) -> Unit)? = null,
    onExportAllMarkdown: ((markdown: String, periodLabel: String) -> Unit)? = null,
    onExportCurrentMarkdown: (() -> Unit)? = null,
    onFilteredItemsChanged: ((List<StatsAnnotationWallItem>) -> Unit)? = null,
    onSwitchToAllGranularity: (() -> Unit)? = null,
    isAnnotationsWallActive: Boolean = true,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val sharedTopChromeHost = LocalSharedTopChromeHost.current
    val localContentBackdrop = rememberGlassBackdrop()
    val useLivePopoverBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val effectiveBackdrop = if (useLivePopoverBackdrop) (backdrop ?: localContentBackdrop) else null
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val bookmarkGridState = rememberLazyStaggeredGridState()
    val highlightGridState = rememberLazyStaggeredGridState()
    val noteGridState = rememberLazyStaggeredGridState()

    var filterKind by remember { mutableStateOf(StatsAnnotationFilterKind.Highlight) }
    var selectedColorIndex by remember { mutableStateOf<Int?>(null) }
    var selectedBookId by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(StatsAnnotationSortOrder.NewestFirst) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    // Long-press action popover anchor state
    var actionTargetItem by remember { mutableStateOf<StatsAnnotationWallItem?>(null) }
    var actionAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    var cardPopoverPresenting by remember { mutableStateOf(false) }

    // Top-right 3-icon capsule popover anchor & recoil states (Sort + Book Filter)
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var sortPopoverPresenting by remember { mutableStateOf(false) }
    var sortOrbVisibility by remember { mutableFloatStateOf(1f) }
    var bookMenuExpanded by remember { mutableStateOf(false) }
    var bookPopoverPresenting by remember { mutableStateOf(false) }
    var bookOrbVisibility by remember { mutableFloatStateOf(1f) }
    val rightActionAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var rightActionAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    var rightActionExactAnchorRect by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(isAnnotationsWallActive) {
        if (!isAnnotationsWallActive) {
            sortMenuExpanded = false
            bookMenuExpanded = false
            actionTargetItem = null
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    LaunchedEffect(searchExpanded, powerSave) {
        if (searchExpanded && !powerSave) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = isAnnotationsWallActive && searchExpanded) {
        searchQuery = ""
        searchExpanded = false
        focusManager.clearFocus(force = true)
        softwareKeyboardController?.hide()
    }

    val aggregation = remember(
        books,
        annotationsByBook,
        granularity,
        periodOffset,
        nowMillis,
        filterKind,
        selectedColorIndex,
        selectedBookId,
        sortOrder,
        searchQuery,
    ) {
        aggregateLibraryAnnotations(
            books = books,
            granularity = granularity,
            nowMillis = nowMillis,
            filterKind = filterKind,
            highlightColorIndex = selectedColorIndex,
            bookIdFilter = selectedBookId,
            annotationsByBook = annotationsByBook,
            periodOffset = periodOffset,
            sortOrder = sortOrder,
            searchQuery = searchQuery,
        )
    }

    val hasAllTimeAnnotations = remember(books, annotationsByBook) {
        books.any { it.bookmarks.isNotEmpty() || !annotationsByBook[it.id].isNullOrEmpty() }
    }

    // Clear stale book filter if the selected book has no items in the newly chosen period
    LaunchedEffect(aggregation.availableBooks, selectedBookId) {
        if (selectedBookId != null && aggregation.availableBooks.none { it.id == selectedBookId }) {
            selectedBookId = null
        }
    }

    LaunchedEffect(aggregation.items, onFilteredItemsChanged) {
        onFilteredItemsChanged?.invoke(aggregation.items)
    }

    // Warm thumbnails for books visible in the masonry wall
    LaunchedEffect(aggregation.availableBooks) {
        aggregation.availableBooks.take(24).forEach { b ->
            if (!b.coverPath.isNullOrBlank()) {
                CoverAssetCache.ensureLoaded(b)
            }
        }
    }
    val coverTick = CoverAssetCache.versionTick

    val onSelectFilterKind: (StatsAnnotationFilterKind) -> Unit = { next ->
        if (next != filterKind) {
            filterKind = next
            actionTargetItem = null
            if (next == StatsAnnotationFilterKind.Bookmark) {
                selectedColorIndex = null
            }
        }
    }

    val latestFilterKind by rememberUpdatedState(filterKind)
    val latestPowerSave by rememberUpdatedState(powerSave)
    val tabSwipeModifier = Modifier.pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop
        val edgeGuardPx = 22.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x < edgeGuardPx || down.position.x > size.width - edgeGuardPx) {
                return@awaitEachGesture
            }
            val pointerId = down.id
            var totalDx = 0f
            var totalDy = 0f
            var lockedHorizontal = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) break
                if (!lockedHorizontal && change.isConsumed) break
                val d = change.positionChange()
                totalDx += d.x
                totalDy += d.y
                if (!lockedHorizontal) {
                    val ax = abs(totalDx)
                    val ay = abs(totalDy)
                    if (ay > touchSlop && ay >= ax) break
                    if (ax > touchSlop && ax > ay * 1.15f) {
                        lockedHorizontal = true
                        change.consume()
                    }
                } else {
                    change.consume()
                }
            }
            if (lockedHorizontal) {
                val threshold = if (latestPowerSave) 64f else 72f
                val entries = STATS_ANNOTATION_VISIBLE_TABS
                val curIdx = entries.indexOf(latestFilterKind).coerceAtLeast(0)
                val nextIdx = when {
                    totalDx < -threshold -> (curIdx + 1).coerceAtMost(entries.lastIndex)
                    totalDx > threshold -> (curIdx - 1).coerceAtLeast(0)
                    else -> curIdx
                }
                if (nextIdx != curIdx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val next = entries[nextIdx]
                    filterKind = next
                    actionTargetItem = null
                    if (next == StatsAnnotationFilterKind.Bookmark) {
                        selectedColorIndex = null
                    }
                }
            }
        }
    }

    // Unified L1 Tonal Bento surfaces (pure white in light; neutral 6% white over canvas in dark, zero MD3 tint)
    val cardBgColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFFFFFFF)
    val cardBorderColor = if (isDark) {
        Color.White.copy(alpha = 0.065f)
    } else {
        Color(0xFF10131C).copy(alpha = 0.055f)
    }
    val cardPrimaryText = if (isDark) Color(0xFFF4F6FA) else Color(0xFF14161F)
    val cardSecondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val cardSubtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val heroAnnotationSlotAlpha = LocalHeroAnnotationSlotAlpha.current
    val registerAnnotationHeroSpec = LocalAnnotationHeroSpecRegistrar.current
    val readingStyle = LocalReadingStyle.current
    val accentInk = if (isDark) lerpColor(palette.primarySoft, Color.White, 0.18f) else palette.accentText
    val convertZh = readingStyle.convertAppTraditionalToSimplified

    val annotationsCanvasBg = if (isDark) palette.unifiedDarkCanvas else palette.background
    val heroCardBgColor = remember(cardBgColor, annotationsCanvasBg) {
        cardBgColor.compositeOver(annotationsCanvasBg)
    }

    // Wire 1:1 Shelf-style TopRight 3-icon capsule & SharedSecondaryMorphCapsule 3-slot filter bar
    if (sharedTopChromeHost != null) {
        val latestOnSelectFilterKind = rememberUpdatedState(onSelectFilterKind)
        val latestSecondaryProps = rememberUpdatedState(filterKind to aggregation.summary)
        val latestSearchExpanded = rememberUpdatedState(searchExpanded)
        val onSearchClick = remember<() -> Unit>(haptics, focusManager, softwareKeyboardController) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                sortMenuExpanded = false
                bookMenuExpanded = false
                actionTargetItem = null
                if (latestSearchExpanded.value) {
                    searchQuery = ""
                    searchExpanded = false
                    focusManager.clearFocus(force = true)
                    softwareKeyboardController?.hide()
                } else {
                    searchExpanded = true
                }
            }
        }
        val onSortClick = remember(haptics) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                rightActionAnchorBounds = rightActionExactAnchorRect
                    ?: rightActionAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                bookMenuExpanded = false
                actionTargetItem = null
                sortMenuExpanded = true
            }
        }
        val onBooksClick = remember(haptics) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                rightActionAnchorBounds = rightActionExactAnchorRect
                    ?: rightActionAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                sortMenuExpanded = false
                actionTargetItem = null
                bookMenuExpanded = true
            }
        }
        val actionPillItems = remember(
            searchExpanded,
            searchQuery,
            sortOrder,
            selectedBookId,
            accentInk,
            palette.text,
            onSearchClick,
            onSortClick,
            onBooksClick,
        ) {
            listOf(
                ShelfActionPillItem(
                    key = "annot_search",
                    icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (searchExpanded) "收起搜索" else "搜索标注",
                    tint = if (searchExpanded || searchQuery.isNotBlank()) accentInk else palette.text,
                    animateIconChange = true,
                    onClick = onSearchClick,
                ),
                ShelfActionPillItem(
                    key = "annot_sort",
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = "排序方式",
                    tint = if (sortOrder != StatsAnnotationSortOrder.NewestFirst) accentInk else palette.text,
                    onClick = onSortClick,
                ),
                ShelfActionPillItem(
                    key = "annot_books",
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = "按书籍筛选",
                    tint = if (selectedBookId != null) accentInk else palette.text,
                    onClick = onBooksClick,
                ),
            )
        }
        val actionPillHidden = sortMenuExpanded || sortPopoverPresenting || bookMenuExpanded || bookPopoverPresenting
        val wholeActionPillVisibilityProvider = remember {
            {
                val sortVis = if (sortMenuExpanded) 0f else sortOrbVisibility
                val bookVis = if (bookMenuExpanded) 0f else bookOrbVisibility
                minOf(sortVis, bookVis)
            }
        }
        val onRightActionPillPlaced = remember {
            { coords: LayoutCoordinates ->
                rightActionAnchorCoords[0] = coords
            }
        }
        val onRightActionAnchorBounds = remember {
            { rect: Rect ->
                rightActionExactAnchorRect = rect
            }
        }
        val stableAnnotSecondaryBarSlot = remember(sharedTopChromeHost) {
            @Composable { livePalette: AppPalette, liveBackdrop: GlassBackdrop?, liveSuspended: Boolean ->
                val (curKind, curSummary) = latestSecondaryProps.value
                StatsAnnotationsFilterCapsuleTrack(
                    selectedKind = curKind,
                    summary = curSummary,
                    palette = livePalette,
                    tabPillBackdrop = liveBackdrop,
                    suspended = liveSuspended,
                    suppressOuterGlass = true,
                    onSelectKind = { next -> latestOnSelectFilterKind.value(next) },
                )
            }
        }
        val annotMiniDockSelectedIdx = when (filterKind) {
            StatsAnnotationFilterKind.Bookmark -> 0
            StatsAnnotationFilterKind.Note -> 2
            else -> 1
        }
        val stableAnnotMiniDockSelectIndex = remember {
            { idx: Int ->
                val nextKind = when (idx) {
                    0 -> StatsAnnotationFilterKind.Bookmark
                    2 -> StatsAnnotationFilterKind.Note
                    else -> StatsAnnotationFilterKind.Highlight
                }
                latestOnSelectFilterKind.value(nextKind)
            }
        }
        val annotMiniDockVisibleNow = !searchExpanded
        SideEffect {
            if (sharedTopChromeHost.tab2AnnotationsActionItems != actionPillItems) {
                sharedTopChromeHost.tab2AnnotationsActionItems = actionPillItems
            }
            if (sharedTopChromeHost.tab2AnnotationsActionPillHidden != actionPillHidden) {
                sharedTopChromeHost.tab2AnnotationsActionPillHidden = actionPillHidden
            }
            if (sharedTopChromeHost.tab2AnnotationsActionPillVisibilityProvider !== wholeActionPillVisibilityProvider) {
                sharedTopChromeHost.tab2AnnotationsActionPillVisibilityProvider = wholeActionPillVisibilityProvider
            }
            if (sharedTopChromeHost.tab2OnAnnotationsActionPillPlaced !== onRightActionPillPlaced) {
                sharedTopChromeHost.tab2OnAnnotationsActionPillPlaced = onRightActionPillPlaced
            }
            if (sharedTopChromeHost.tab2OnAnnotationsActionAnchorBounds !== onRightActionAnchorBounds) {
                sharedTopChromeHost.tab2OnAnnotationsActionAnchorBounds = onRightActionAnchorBounds
            }
            if (sharedTopChromeHost.tab2AnnotSecondaryBarContent !== stableAnnotSecondaryBarSlot) {
                sharedTopChromeHost.tab2AnnotSecondaryBarContent = stableAnnotSecondaryBarSlot
            }
            if (!sharedTopChromeHost.tab2AnnotSecondaryBarVisible) {
                sharedTopChromeHost.tab2AnnotSecondaryBarVisible = true
            }
            sharedTopChromeHost.tab2AnnotMiniDockVisible = annotMiniDockVisibleNow
            sharedTopChromeHost.tab2AnnotSelectedIndex = annotMiniDockSelectedIdx
            if (sharedTopChromeHost.tab2AnnotOnSelectIndex !== stableAnnotMiniDockSelectIndex) {
                sharedTopChromeHost.tab2AnnotOnSelectIndex = stableAnnotMiniDockSelectIndex
            }
        }
        DisposableEffect(sharedTopChromeHost) {
            onDispose {
                sharedTopChromeHost.tab2AnnotationsActionItems = emptyList()
                sharedTopChromeHost.tab2AnnotationsActionPillHidden = false
                sharedTopChromeHost.tab2AnnotationsActionPillVisibilityProvider = null
                sharedTopChromeHost.tab2OnAnnotationsActionPillPlaced = null
                sharedTopChromeHost.tab2OnAnnotationsActionAnchorBounds = null
                sharedTopChromeHost.tab2AnnotSecondaryBarContent = null
                sharedTopChromeHost.tab2AnnotSecondaryBarVisible = false
                sharedTopChromeHost.tab2AnnotMiniDockVisible = false
                sharedTopChromeHost.tab2AnnotOnSelectIndex = null
            }
        }
    }

    val recordLocalBackdrop = useLivePopoverBackdrop &&
        backdrop == null &&
        (sortMenuExpanded || sortPopoverPresenting || bookMenuExpanded || bookPopoverPresenting || actionTargetItem != null || cardPopoverPresenting)
    val showColorDotsNow = filterKind != StatsAnnotationFilterKind.Bookmark && (
        if (filterKind == StatsAnnotationFilterKind.Note) {
            aggregation.summary.noteCount > 0
        } else {
            aggregation.summary.highlightCount > 0
        }
    )

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (recordLocalBackdrop) {
                        Modifier
                            .glassBackdrop(localContentBackdrop)
                            .background(annotationsCanvasBg)
                    } else {
                        Modifier
                    },
                )
                .padding(top = topBarPadding),
        ) {
            // Standalone fallback 3-slot Liquid Glass capsule when hosted without SharedTopChromeHost (unit tests / detail host)
            if (sharedTopChromeHost == null) {
                Spacer(modifier = Modifier.height(6.dp))
                StatsAnnotationsFilterCapsuleTrack(
                    selectedKind = filterKind,
                    summary = aggregation.summary,
                    palette = palette,
                    tabPillBackdrop = null,
                    suspended = false,
                    suppressOuterGlass = false,
                    onSelectKind = onSelectFilterKind,
                )
            }

            // Expandable frosted search bar triggered by TopRight 🔍 icon
            // Must NOT sample ancestor `effectiveBackdrop` from inside the recorded Column subtree (UI_DESIGN_SPEC §6.5).
            AnimatedVisibility(
                visible = searchExpanded,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(durationMillis = if (powerSave) 0 else 200, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(durationMillis = if (powerSave) 0 else 150, easing = FastOutSlowInEasing)),
            ) {
                StatsAnnotationsSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onDismiss = {
                        searchQuery = ""
                        searchExpanded = false
                        focusManager.clearFocus(force = true)
                        softwareKeyboardController?.hide()
                    },
                    focusRequester = searchFocusRequester,
                    palette = palette,
                    readingStyle = readingStyle,
                    accentColor = accentInk,
                    powerSave = powerSave,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                )
            }

            // Smooth AnimatedVisibility 5-color fluorescent highlighter strip for both 划线 and 想法 (zero bare-if pop-in!)
            AnimatedVisibility(
                visible = showColorDotsNow,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(durationMillis = if (powerSave) 0 else 200, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(durationMillis = if (powerSave) 0 else 150, easing = FastOutSlowInEasing)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                ) {
                    StatsHighlightColorDotRow(
                        selectedColorIndex = selectedColorIndex,
                        colorSemantics = colorSemantics,
                        palette = palette,
                        isDark = isDark,
                        onToggleColor = { idx ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            selectedColorIndex = if (selectedColorIndex == idx) null else idx
                        },
                    )
                }
            }

            // Directional horizontal slide across `书签 / 划线 / 想法` carrying the 2-column Bento masonry wall.
            AnimatedContent(
                targetState = filterKind,
                contentKey = { it.ordinal },
                transitionSpec = {
                    val dir = resolveStatsAnnotationTabSlideDirection(initialState, targetState).let {
                        if (it == 0) 1 else it
                    }
                    val enterDur = if (powerSave) 90 else 220
                    val exitDur = if (powerSave) 70 else 150
                    (slideInHorizontally(
                        animationSpec = tween(durationMillis = enterDur, easing = FastOutSlowInEasing),
                    ) { fullWidth -> dir * (fullWidth / 4) } +
                        fadeIn(tween(durationMillis = enterDur, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = exitDur, easing = FastOutSlowInEasing),
                            ) { fullWidth -> -dir * (fullWidth / 4) } +
                                fadeOut(tween(durationMillis = exitDur, easing = FastOutSlowInEasing)),
                        )
                        .using(SizeTransform(clip = false))
                },
                label = "statsAnnotationsFilterKindSlide",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(tabSwipeModifier),
            ) { tabKind ->
                val tabColorIdx = if (tabKind == StatsAnnotationFilterKind.Bookmark) null else selectedColorIndex
                val tabAggregation = remember(
                    books,
                    annotationsByBook,
                    granularity,
                    periodOffset,
                    nowMillis,
                    tabKind,
                    tabColorIdx,
                    selectedBookId,
                    sortOrder,
                    searchQuery,
                ) {
                    aggregateLibraryAnnotations(
                        books = books,
                        granularity = granularity,
                        nowMillis = nowMillis,
                        filterKind = tabKind,
                        highlightColorIndex = tabColorIdx,
                        bookIdFilter = selectedBookId,
                        annotationsByBook = annotationsByBook,
                        periodOffset = periodOffset,
                        sortOrder = sortOrder,
                        searchQuery = searchQuery,
                    )
                }
                val tabGridState = when (tabKind) {
                    StatsAnnotationFilterKind.Bookmark -> bookmarkGridState
                    StatsAnnotationFilterKind.Highlight,
                    StatsAnnotationFilterKind.All -> highlightGridState
                    StatsAnnotationFilterKind.Note -> noteGridState
                }

                AnimatedContent(
                    targetState = tabAggregation.items.isEmpty(),
                    transitionSpec = {
                        val durIn = if (powerSave) 0 else 200
                        val durOut = if (powerSave) 0 else 150
                        fadeIn(tween(durationMillis = durIn, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(durationMillis = durOut, easing = FastOutSlowInEasing)))
                    },
                    label = "statsAnnotationsEmptyVsGrid_${tabKind.name}",
                    modifier = Modifier.fillMaxSize(),
                ) { isEmptyTab ->
                    if (isEmptyTab) {
                        val hasActiveSubFilters = tabColorIdx != null ||
                            selectedBookId != null ||
                            searchQuery.isNotBlank()
                        val showSwitchToAll = !hasActiveSubFilters &&
                            granularity != StatsGranularity.All &&
                            hasAllTimeAnnotations &&
                            onSwitchToAllGranularity != null
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val safeBottomPad = (maxHeight - 210.dp)
                                .coerceAtLeast(0.dp)
                                .coerceAtMost(bottomDockPadding)
                            Box(
                                contentAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.28f),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = safeBottomPad),
                            ) {
                                StatsAnnotationsEmptyState(
                                    tabKind = tabKind,
                                    periodTotalCount = tabAggregation.summary.totalItemCount,
                                    granularity = granularity,
                                    periodLabel = periodLabel,
                                    hasActiveFilters = hasActiveSubFilters,
                                    showSwitchToAll = showSwitchToAll,
                                    palette = palette,
                                    primaryText = cardPrimaryText,
                                    secondaryText = cardSecondaryText,
                                    onSwitchToAll = {
                                        onSwitchToAllGranularity?.invoke()
                                        val allAgg = aggregateLibraryAnnotations(
                                            books = books,
                                            granularity = StatsGranularity.All,
                                            nowMillis = nowMillis,
                                            filterKind = tabKind,
                                            annotationsByBook = annotationsByBook,
                                        )
                                        if (allAgg.items.isEmpty()) {
                                            filterKind = when {
                                                allAgg.summary.highlightCount > 0 -> StatsAnnotationFilterKind.Highlight
                                                allAgg.summary.bookmarkCount > 0 -> StatsAnnotationFilterKind.Bookmark
                                                allAgg.summary.noteCount > 0 -> StatsAnnotationFilterKind.Note
                                                else -> filterKind
                                            }
                                        }
                                    },
                                    onResetFilters = {
                                        selectedColorIndex = null
                                        selectedBookId = null
                                        searchQuery = ""
                                    },
                                )
                            }
                        }
                    } else {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            state = tabGridState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = if (showColorDotsNow || searchExpanded) 8.dp else 12.dp,
                                bottom = bottomDockPadding + 24.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdgeVeil(
                                    spec = ScrollEdgeTokens.SheetTop,
                                    enableTop = tabGridState.canScrollBackward,
                                    enableBottom = false,
                                    enabled = tabGridState.canScrollBackward,
                                ),
                        ) {
                            items(
                                items = tabAggregation.items,
                                key = { it.key },
                            ) { item ->
                                val bookThumb = remember(item.book.id, coverTick) {
                                    if (item.book.format != BookFormat.txt) CoverAssetCache.getThumb(item.book.id) else null
                                }
                                var cardRect by remember(item.key) { mutableStateOf<Rect?>(null) }
                                val isActionTarget = actionTargetItem?.key == item.key

                                if (item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark) {
                                    var latestMangaPageThumb by remember(item.key) { mutableStateOf<ImageBitmap?>(null) }
                                    StatsMangaBookmarkMasonryCard(
                                        item = item,
                                        bookCoverThumb = bookThumb,
                                        nowMillis = nowMillis,
                                        palette = palette,
                                        isDark = isDark,
                                        cardBgColor = cardBgColor,
                                        cardBorderColor = cardBorderColor,
                                        primaryText = cardPrimaryText,
                                        secondaryText = cardSecondaryText,
                                        isActionHighlighted = isActionTarget,
                                        slotAlphaProvider = { heroAnnotationSlotAlpha(item.key) },
                                        resolveMangaBookmarkThumb = resolveMangaBookmarkThumb,
                                        onPageThumbReady = { latestMangaPageThumb = it },
                                        onMeasuredBounds = { cardRect = it },
                                        onClick = {
                                            val capturedPageThumb = latestMangaPageThumb
                                            registerAnnotationHeroSpec?.invoke(
                                                AnnotationHeroCardSpec(
                                                    key = item.key,
                                                    cardBgColor = heroCardBgColor,
                                                    cardBorderColor = cardBorderColor,
                                                    showBorder = true,
                                                    renderContent = {
                                                        StatsMangaBookmarkMasonryCard(
                                                            item = item,
                                                            bookCoverThumb = bookThumb,
                                                            nowMillis = nowMillis,
                                                            palette = palette,
                                                            isDark = isDark,
                                                            cardBgColor = cardBgColor,
                                                            cardBorderColor = cardBorderColor,
                                                            primaryText = cardPrimaryText,
                                                            secondaryText = cardSecondaryText,
                                                            isHeroProxy = true,
                                                            preloadedPageThumb = capturedPageThumb,
                                                            resolveMangaBookmarkThumb = null,
                                                            onMeasuredBounds = {},
                                                            onClick = {},
                                                            onLongPress = {},
                                                        )
                                                    },
                                                ),
                                            )
                                            onOpenAnnotation(item.book, item.chapterIndex, item.charOffset.coerceAtLeast(0), cardRect)
                                        },
                                        onLongPress = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionAnchorBounds = cardRect
                                            actionTargetItem = item
                                        },
                                    )
                                } else {
                                    StatsTextAnnotationMasonryCard(
                                        item = item,
                                        bookCoverThumb = bookThumb,
                                        nowMillis = nowMillis,
                                        colorSemantics = colorSemantics,
                                        palette = palette,
                                        isDark = isDark,
                                        cardBgColor = cardBgColor,
                                        cardBorderColor = cardBorderColor,
                                        primaryText = cardPrimaryText,
                                        secondaryText = cardSecondaryText,
                                        subtleText = cardSubtleText,
                                        isActionHighlighted = isActionTarget,
                                        slotAlphaProvider = { heroAnnotationSlotAlpha(item.key) },
                                        onMeasuredBounds = { cardRect = it },
                                        onClick = {
                                            registerAnnotationHeroSpec?.invoke(
                                                AnnotationHeroCardSpec(
                                                    key = item.key,
                                                    cardBgColor = heroCardBgColor,
                                                    cardBorderColor = cardBorderColor,
                                                    showBorder = true,
                                                    renderContent = {
                                                        StatsTextAnnotationMasonryCard(
                                                            item = item,
                                                            bookCoverThumb = bookThumb,
                                                            nowMillis = nowMillis,
                                                            colorSemantics = colorSemantics,
                                                            palette = palette,
                                                            isDark = isDark,
                                                            cardBgColor = cardBgColor,
                                                            cardBorderColor = cardBorderColor,
                                                            primaryText = cardPrimaryText,
                                                            secondaryText = cardSecondaryText,
                                                            subtleText = cardSubtleText,
                                                            isHeroProxy = true,
                                                            onMeasuredBounds = {},
                                                            onClick = {},
                                                            onLongPress = {},
                                                        )
                                                    },
                                                ),
                                            )
                                            onOpenAnnotation(item.book, item.chapterIndex, item.charOffset.coerceAtLeast(0), cardRect)
                                        },
                                        onLongPress = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionAnchorBounds = cardRect
                                            actionTargetItem = item
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Long-press action popover menu (Copy / Export Markdown / Delete)
        val activeTarget = actionTargetItem
        val popoverItems = remember(
            activeTarget,
            periodLabel,
            colorSemantics,
            onCopySnippet,
            onExportItemMarkdown,
            onDeleteBookmark,
            onDeleteAnnotation,
        ) {
            if (activeTarget == null) {
                emptyList()
            } else {
                buildList {
                    add(
                        VitroGlassPopoverItem(
                            label = "复制摘录",
                            icon = Icons.Rounded.Description,
                            onClick = {
                                val textToCopy = buildString {
                                    if (activeTarget.excerptText.isNotBlank()) {
                                        append(activeTarget.excerptText)
                                    } else {
                                        append("《${activeTarget.bookTitle}》 · ${activeTarget.chapterTitle}")
                                    }
                                    activeTarget.noteText?.takeIf { it.isNotBlank() }?.let { note ->
                                        append("\n\n想法：")
                                        append(note)
                                    }
                                }
                                clipboardManager?.setPrimaryClip(
                                    ClipData.newPlainText("plain text", textToCopy),
                                )
                                onCopySnippet?.invoke(activeTarget)
                                actionTargetItem = null
                            },
                        ),
                    )
                    add(
                        VitroGlassPopoverItem(
                            label = "导出 Markdown 卡片",
                            icon = Icons.Rounded.Share,
                            onClick = {
                                if (onExportItemMarkdown != null) {
                                    onExportItemMarkdown.invoke(activeTarget)
                                } else {
                                    val singleMd = buildAnnotationsMarkdownExport(
                                        items = listOf(activeTarget),
                                        periodLabel = periodLabel,
                                        colorSemantics = colorSemantics,
                                    )
                                    clipboardManager?.setPrimaryClip(
                                        ClipData.newPlainText("plain text", singleMd),
                                    )
                                }
                                actionTargetItem = null
                            },
                        ),
                    )
                    val canDelete = when (activeTarget.kind) {
                        StatsAnnotationItemKind.Bookmark -> onDeleteBookmark != null
                        StatsAnnotationItemKind.Highlight,
                        StatsAnnotationItemKind.Note -> onDeleteAnnotation != null
                    }
                    if (canDelete) {
                        add(
                            VitroGlassPopoverItem(
                                label = if (activeTarget.kind == StatsAnnotationItemKind.Bookmark) "删除书签" else "删除标注",
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Color(0xFFFF453A),
                                onClick = {
                                    if (activeTarget.kind == StatsAnnotationItemKind.Bookmark) {
                                        onDeleteBookmark?.invoke(activeTarget.book.id, activeTarget.id)
                                    } else {
                                        onDeleteAnnotation?.invoke(activeTarget.book.id, activeTarget.id)
                                    }
                                    actionTargetItem = null
                                },
                            ),
                        )
                    }
                }
            }
        }
        VitroGlassPopoverMenu(
            visible = activeTarget != null && popoverItems.isNotEmpty(),
            anchorBoundsInRoot = actionAnchorBounds,
            items = popoverItems,
            palette = palette,
            onDismiss = { actionTargetItem = null },
            backdrop = effectiveBackdrop,
            width = 196.dp,
            anchorCornerDp = 18.dp,
            anchorIcon = null,
            placement = VitroPopoverPlacement.AdjacentVertical,
            anchorGapDp = 10.dp,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { cardPopoverPresenting = it },
        )

        // TopRight ≡ Sort Order Liquid Glass Popover (UI_DESIGN_SPEC §4 recoil + §6.6 Liquid Glass)
        val sortPopoverItems = remember(sortOrder) {
            StatsAnnotationSortOrder.entries.map { order ->
                VitroGlassPopoverItem(
                    label = order.label,
                    selected = sortOrder == order,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        sortOrder = order
                        sortMenuExpanded = false
                    },
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = sortMenuExpanded,
            anchorBoundsInRoot = rightActionExactAnchorRect ?: rightActionAnchorBounds,
            items = sortPopoverItems,
            palette = palette,
            onDismiss = { sortMenuExpanded = false },
            backdrop = effectiveBackdrop,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            placement = VitroPopoverPlacement.CoverAnchor,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { sortPopoverPresenting = it },
            onOrbVisibilityChanged = { sortOrbVisibility = it },
        )

        // TopRight 📖 Book Filter + Export Markdown Liquid Glass Popover (UI_DESIGN_SPEC §4 recoil + §6.6 Liquid Glass)
        val bookPopoverItems = remember(
            aggregation.availableBooks,
            aggregation.items,
            selectedBookId,
            convertZh,
            periodLabel,
            colorSemantics,
            onExportCurrentMarkdown,
            onExportAllMarkdown,
        ) {
            buildList {
                add(
                    VitroGlassPopoverItem(
                        label = "全部书籍",
                        selected = selectedBookId == null,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            selectedBookId = null
                            bookMenuExpanded = false
                        },
                    ),
                )
                aggregation.availableBooks.forEach { bk ->
                    add(
                        VitroGlassPopoverItem(
                            label = cleanBookTitle(bk.title).displayAppZh(convertZh),
                            selected = selectedBookId == bk.id,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                selectedBookId = if (selectedBookId == bk.id) null else bk.id
                                bookMenuExpanded = false
                            },
                        ),
                    )
                }
                add(
                    VitroGlassPopoverItem(
                        label = "导出 Markdown",
                        icon = Icons.Rounded.Share,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            if (onExportCurrentMarkdown != null) {
                                onExportCurrentMarkdown.invoke()
                            } else {
                                val md = buildAnnotationsMarkdownExport(
                                    items = aggregation.items,
                                    periodLabel = periodLabel,
                                    colorSemantics = colorSemantics,
                                )
                                if (onExportAllMarkdown != null) {
                                    onExportAllMarkdown.invoke(md, periodLabel)
                                } else {
                                    clipboardManager?.setPrimaryClip(
                                        ClipData.newPlainText("plain text", md),
                                    )
                                }
                            }
                            bookMenuExpanded = false
                        },
                    ),
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = bookMenuExpanded,
            anchorBoundsInRoot = rightActionExactAnchorRect ?: rightActionAnchorBounds,
            items = bookPopoverItems,
            palette = palette,
            onDismiss = { bookMenuExpanded = false },
            backdrop = effectiveBackdrop,
            width = 216.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            placement = VitroPopoverPlacement.CoverAnchor,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { bookPopoverPresenting = it },
            onOrbVisibilityChanged = { bookOrbVisibility = it },
        )
    }
}
