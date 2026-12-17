package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.LiquidGlassPopover
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar
import com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop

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
private data class StatsAnnotationsWallPageKey(
    val filterKind: StatsAnnotationFilterKind,
    val granularity: StatsGranularity,
    val periodOffset: Int,
    val periodLabel: String,
)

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
    backdrop: GlassSceneBackdrop? = null,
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
    externalFilterKind: StatsAnnotationFilterKind? = null,
    onExternalFilterKindChange: ((StatsAnnotationFilterKind) -> Unit)? = null,
) {
    val isDark = !palette.isLight
    val sharedTopChromeHost = LocalSharedTopChromeHost.current
    val localContentBackdrop = rememberGlassSceneBackdrop()
    val effectiveBackdrop = backdrop ?: localContentBackdrop
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current

    var localFilterKind by remember { mutableStateOf(StatsAnnotationFilterKind.Highlight) }
    val filterKind = externalFilterKind ?: localFilterKind
    var selectedBookId by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(StatsAnnotationSortOrder.NewestFirst) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val searchExpandAnim = remember { Animatable(0f) }

    // App Store Today Zoom Card Expansion modal state
    var zoomedBookId by remember { mutableStateOf<String?>(null) }
    var retainedZoomBookId by remember { mutableStateOf<String?>(null) }
    var zoomedSourceRect by remember { mutableStateOf<Rect?>(null) }
    var zoomedPreloadedHeroThumb by remember { mutableStateOf<ImageBitmap?>(null) }
    var zoomedHeroTheme by remember { mutableStateOf<TodayHeroCardTheme?>(null) }
    var zoomedModalMounted by remember { mutableStateOf(false) }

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
            zoomedBookId = null
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
        searchExpandAnim.animateTo(
            targetValue = if (searchExpanded) 1f else 0f,
            animationSpec = if (searchExpanded) {
                spring(dampingRatio = 0.86f, stiffness = 420f)
            } else {
                spring(dampingRatio = 0.90f, stiffness = 460f)
            },
        )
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
        selectedBookId,
        sortOrder,
        searchQuery,
    ) {
        aggregateLibraryAnnotations(
            books = books,
            granularity = granularity,
            nowMillis = nowMillis,
            filterKind = filterKind,
            highlightColorIndex = null,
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
            if (onExternalFilterKindChange != null) {
                onExternalFilterKindChange(next)
            } else {
                localFilterKind = next
            }
            actionTargetItem = null
        }
    }
    LaunchedEffect(filterKind) {
        actionTargetItem = null
    }

    // Apple Books Elevated Cards on pure L0 open canvas (#FFFFFF light / #000000 dark)
    val cardHairlineColor = if (isDark) {
        Color.White.copy(alpha = 0.075f)
    } else {
        Color(0xFF10131C).copy(alpha = 0.065f)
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

    val allCurrentGroups = remember(aggregation.items) {
        groupAnnotationItemsByBook(aggregation.items)
    }
    val activeZoomGroup = remember(zoomedBookId, allCurrentGroups) {
        zoomedBookId?.let { id -> allCurrentGroups.firstOrNull { it.book.id == id } }
    }
    LaunchedEffect(zoomedBookId, activeZoomGroup) {
        if (zoomedBookId != null && activeZoomGroup == null) {
            zoomedBookId = null
        }
    }
    val launchAnnotationToReader: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit = { item, rect, capturedPageThumb ->
        val noteCalloutBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color(0xFFF3F4F8)
        val itemSurface = resolveAnnotationTodayCardSurface(
            book = item.book,
            isMangaBookmarkOnly = item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark,
            palette = palette,
            isDark = isDark,
        )
        registerAnnotationHeroSpec?.invoke(
            AnnotationHeroCardSpec(
                key = item.key,
                cardBgColor = itemSurface.compositeOver(annotationsCanvasBg),
                cardBorderColor = Color.Transparent,
                showBorder = false,
                renderContent = {
                    if (item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark) {
                        StatsMangaHeroProxyTile(
                            item = item,
                            preloadedPageThumb = capturedPageThumb,
                            isDark = isDark,
                            secondaryText = cardSecondaryText,
                        )
                    } else {
                        StatsGroupedTextAnnotationRow(
                            item = item,
                            colorSemantics = colorSemantics,
                            palette = palette,
                            isDark = isDark,
                            primaryText = cardPrimaryText,
                            secondaryText = cardSecondaryText,
                            subtleText = cardSubtleText,
                            noteCalloutBg = noteCalloutBg,
                            isHeroProxy = true,
                        )
                    }
                },
            ),
        )
        onOpenAnnotation(item.book, item.chapterIndex, item.charOffset, rect)
    }
    val exportBookGroupMarkdown: (StatsAnnotationBookGroup) -> Unit = { group ->
        val md = buildAnnotationsMarkdownExport(
            items = group.items,
            periodLabel = periodLabel,
            colorSemantics = colorSemantics,
        )
        if (onExportAllMarkdown != null) {
            onExportAllMarkdown.invoke(md, "${group.bookTitle} · $periodLabel")
        } else {
            clipboardManager?.setPrimaryClip(
                ClipData.newPlainText("plain text", md),
            )
        }
    }

    val openBookZoomCard: (StatsAnnotationBookGroup, Rect?, ImageBitmap?, TodayHeroCardTheme?) -> Unit = { grp, rect, preloadedThumb, heroTheme ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        zoomedSourceRect = rect
        zoomedPreloadedHeroThumb = preloadedThumb
        zoomedHeroTheme = heroTheme
        zoomedBookId = grp.book.id
        retainedZoomBookId = grp.book.id
        zoomedModalMounted = true
        sharedTopChromeHost?.let { host ->
            host.tab2AnnotationsZoomSessionIdState.intValue += 1
            host.tab2AnnotationsZoomModalActive = true
        }
    }

    val renderZoomModalContent: @Composable () -> Unit = {
        val zoomCover = activeZoomGroup?.let { grp ->
            zoomedPreloadedHeroThumb ?: remember(grp.book.id, coverTick) {
                if (grp.book.format != BookFormat.txt) CoverAssetCache.getThumb(grp.book.id) else null
            }
        }
        StatsAnnotationBookZoomModal(
            visible = activeZoomGroup != null,
            group = activeZoomGroup,
            sourceRectInRoot = zoomedSourceRect,
            bookCoverThumb = zoomCover,
            initialHeroTheme = zoomedHeroTheme,
            nowMillis = nowMillis,
            colorSemantics = colorSemantics,
            palette = palette,
            isDark = isDark,
            resolveMangaBookmarkThumb = resolveMangaBookmarkThumb,
            activeActionItemKey = actionTargetItem?.key,
            slotAlphaProvider = heroAnnotationSlotAlpha,
            onZoomDepthChanged = { depth ->
                sharedTopChromeHost?.tab2AnnotationsZoomDepthState?.floatValue = depth
            },
            onClickItem = { item, rect, thumb ->
                // Keep the floating Today modal calmly open underneath the Reader (z=68f < z=70f):
                // Reader Hero launches cleanly from and returns pixel-perfectly to this exact row/tile!
                launchAnnotationToReader(item, rect, thumb)
            },
            onLongPressItem = { item, rect ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                actionAnchorBounds = rect
                actionTargetItem = item
            },
            onExportBookMarkdown = exportBookGroupMarkdown,
            onDismissRequest = { zoomedBookId = null },
            onDismissFinished = {
                zoomedModalMounted = false
                retainedZoomBookId = null
                zoomedPreloadedHeroThumb = null
                zoomedHeroTheme = null
                sharedTopChromeHost?.let { host ->
                    host.tab2AnnotationsZoomDepthState.floatValue = 0f
                    host.tab2AnnotationsZoomModalActive = false
                }
            },
        )
    }

    // Wire 1:1 Shelf-style TopRight 3-icon capsule & SharedSecondaryMorphCapsule 3-slot filter bar
    if (sharedTopChromeHost != null) {
        val latestZoomModalContent = rememberUpdatedState(renderZoomModalContent)
        val stableZoomModalSlot = remember(sharedTopChromeHost) {
            @Composable { latestZoomModalContent.value() }
        }
        val zoomModalActiveNow = activeZoomGroup != null || zoomedModalMounted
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
                minOf(sortOrbVisibility, bookOrbVisibility)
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
            @Composable { livePalette: AppPalette, liveBackdrop: GlassSceneBackdrop?, liveSuspended: Boolean ->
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
            if (sharedTopChromeHost.tab2AnnotationsZoomModalContent !== stableZoomModalSlot) {
                sharedTopChromeHost.tab2AnnotationsZoomModalContent = stableZoomModalSlot
            }
            if (sharedTopChromeHost.tab2AnnotationsZoomModalActive != zoomModalActiveNow) {
                sharedTopChromeHost.tab2AnnotationsZoomModalActive = zoomModalActiveNow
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
                sharedTopChromeHost.tab2AnnotMiniDockVisible = true
                sharedTopChromeHost.tab2AnnotOnSelectIndex = null
                sharedTopChromeHost.tab2AnnotationsZoomModalContent = null
                sharedTopChromeHost.tab2AnnotationsZoomModalActive = false
                sharedTopChromeHost.tab2AnnotationsZoomDepthState.floatValue = 0f
            }
        }
    }

    val showSearchSlot = searchExpanded || searchExpandAnim.value > 0.001f
    val searchSlotOffsetDp = 52.dp * searchExpandAnim.value.coerceIn(0f, 1f)
    val recordLocalBackdrop = showSearchSlot || (backdrop == null &&
        (sortMenuExpanded || sortPopoverPresenting || bookMenuExpanded || bookPopoverPresenting || actionTargetItem != null || cardPopoverPresenting))
    val wallDensity = LocalDensity.current
    val darkTopCoolBlackHeightPx = with(wallDensity) {
        ((topBarPadding - 58.dp).coerceAtLeast(0.dp) + 148.dp).toPx()
    }
    val darkTopCoolBlackBrush = remember(isDark, darkTopCoolBlackHeightPx) {
        if (!isDark || darkTopCoolBlackHeightPx <= 1f) {
            null
        } else {
            Brush.verticalGradient(
                0.00f to DarkCoolEdgeBlack,
                0.42f to DarkCoolEdgeBlack.copy(alpha = 0.94f),
                0.72f to DarkCoolEdgeBlack.copy(alpha = 0.42f),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = darkTopCoolBlackHeightPx,
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (recordLocalBackdrop) {
                        Modifier
                            .glassSceneBackdrop(localContentBackdrop)
                            .drawBehind {
                                drawRect(annotationsCanvasBg)
                                if (darkTopCoolBlackBrush != null) {
                                    // Mirror MainSharedTopWaterfallAmbientProducer's dark top cool-black (#0C0C11)
                                    // behind top capsules & search bar so local backdrop fill never occludes it.
                                    drawRect(
                                        brush = darkTopCoolBlackBrush,
                                        size = Size(size.width, darkTopCoolBlackHeightPx),
                                    )
                                }
                            }
                    } else {
                        Modifier
                    },
                )
                .padding(top = topBarPadding + searchSlotOffsetDp),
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

            // Unified Mini-Dock & Filter transition across both period (`周/月/年/全部`) and kind (`书签/划线/想法`),
            // matching ShelfScreenChromeHost & RecentReadingFullScreenPage 1:1 (fadeIn 190ms + scaleIn 0.985f 210ms / fadeOut 130ms).
            AnimatedContent(
                targetState = StatsAnnotationsWallPageKey(
                    filterKind = filterKind,
                    granularity = granularity,
                    periodOffset = periodOffset,
                    periodLabel = periodLabel,
                ),
                contentKey = { "${it.filterKind.ordinal}:${it.granularity.ordinal}:${it.periodOffset}" },
                transitionSpec = {
                    (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(130, easing = FastOutSlowInEasing))
                },
                label = "statsAnnotationsFilterAndPeriodFade",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { pageKey ->
                val tabKind = pageKey.filterKind
                val tabGranularity = pageKey.granularity
                val tabPeriodOffset = pageKey.periodOffset
                val tabPeriodLabel = pageKey.periodLabel
                val tabAggregation = remember(
                    books,
                    annotationsByBook,
                    tabGranularity,
                    tabPeriodOffset,
                    nowMillis,
                    tabKind,
                    selectedBookId,
                    sortOrder,
                    searchQuery,
                ) {
                    aggregateLibraryAnnotations(
                        books = books,
                        granularity = tabGranularity,
                        nowMillis = nowMillis,
                        filterKind = tabKind,
                        highlightColorIndex = null,
                        bookIdFilter = selectedBookId,
                        annotationsByBook = annotationsByBook,
                        periodOffset = tabPeriodOffset,
                        sortOrder = sortOrder,
                        searchQuery = searchQuery,
                    )
                }
                val tabGridState = rememberLazyListState()
                var inPageResetInit by remember { mutableStateOf(false) }
                LaunchedEffect(sortOrder, selectedBookId, searchQuery) {
                    if (!inPageResetInit) {
                        inPageResetInit = true
                        return@LaunchedEffect
                    }
                    tabGridState.scrollToItem(0, 0)
                }

                AnimatedContent(
                    targetState = tabAggregation.items.isEmpty(),
                    transitionSpec = {
                        fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(durationMillis = 150, easing = FastOutSlowInEasing)))
                    },
                    label = "statsAnnotationsEmptyVsGrid_${tabKind.name}_${tabGranularity.name}",
                    modifier = Modifier.fillMaxSize(),
                ) { isEmptyTab ->
                    if (isEmptyTab) {
                        val hasActiveSubFilters = selectedBookId != null ||
                            searchQuery.isNotBlank()
                        val showSwitchToAll = !hasActiveSubFilters &&
                            tabGranularity != StatsGranularity.All &&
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
                                    granularity = tabGranularity,
                                    periodLabel = tabPeriodLabel,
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
                                            val fallbackKind = when {
                                                allAgg.summary.highlightCount > 0 -> StatsAnnotationFilterKind.Highlight
                                                allAgg.summary.bookmarkCount > 0 -> StatsAnnotationFilterKind.Bookmark
                                                allAgg.summary.noteCount > 0 -> StatsAnnotationFilterKind.Note
                                                else -> filterKind
                                            }
                                            onSelectFilterKind(fallbackKind)
                                        }
                                    },
                                    onResetFilters = {
                                        selectedBookId = null
                                        searchQuery = ""
                                    },
                                )
                            }
                        }
                    } else {
                        val bookGroups = remember(tabAggregation.items) {
                            groupAnnotationItemsByBook(tabAggregation.items)
                        }
                        val bentoRows = remember(bookGroups) {
                            buildStatsTodayBentoRows(bookGroups)
                        }
                        LazyColumn(
                            state = tabGridState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = if (searchExpanded) 10.dp else 12.dp,
                                bottom = bottomDockPadding + 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                items = bentoRows,
                                key = { row -> "row_${row.rowIndex}_${row.left.key}_${row.right?.key.orEmpty()}" },
                            ) { row ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(STATS_TODAY_BENTO_ROW_HEIGHT_DP.dp),
                                ) {
                                    @Composable
                                    fun RenderBentoSlot(group: StatsAnnotationBookGroup, modifier: Modifier) {
                                        val bookThumb = remember(group.book.id, coverTick) {
                                            if (group.book.format != BookFormat.txt) CoverAssetCache.getThumb(group.book.id) else null
                                        }
                                        val isHiddenForZoom = (zoomedBookId ?: retainedZoomBookId) == group.book.id && zoomedModalMounted
                                        Box(modifier = modifier.fillMaxHeight()) {
                                            if (group.isMangaBookmarkOnly) {
                                                StatsMangaBookGroupMasonryCard(
                                                    group = group,
                                                    bookCoverThumb = bookThumb,
                                                    nowMillis = nowMillis,
                                                    palette = palette,
                                                    isDark = isDark,
                                                    primaryText = cardPrimaryText,
                                                    secondaryText = cardSecondaryText,
                                                    subtleText = cardSubtleText,
                                                    isHiddenForZoom = isHiddenForZoom,
                                                    activeActionItemKey = actionTargetItem?.key,
                                                    slotAlphaProvider = heroAnnotationSlotAlpha,
                                                    onOpenBookZoom = openBookZoomCard,
                                                    onClickPage = { item, pageRect, capturedPageThumb ->
                                                        launchAnnotationToReader(item, pageRect, capturedPageThumb)
                                                    },
                                                    onLongPressPage = { item, pageRect ->
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        actionAnchorBounds = pageRect
                                                        actionTargetItem = item
                                                    },
                                                )
                                            } else {
                                                StatsTextBookGroupMasonryCard(
                                                    group = group,
                                                    bookCoverThumb = bookThumb,
                                                    colorSemantics = colorSemantics,
                                                    palette = palette,
                                                    isDark = isDark,
                                                    hairlineColor = cardHairlineColor,
                                                    primaryText = cardPrimaryText,
                                                    secondaryText = cardSecondaryText,
                                                    subtleText = cardSubtleText,
                                                    isHiddenForZoom = isHiddenForZoom,
                                                    activeActionItemKey = actionTargetItem?.key,
                                                    slotAlphaProvider = heroAnnotationSlotAlpha,
                                                    onOpenBookZoom = { grp, rect, theme -> openBookZoomCard(grp, rect, bookThumb, theme) },
                                                    onClickItem = { item, rowRect ->
                                                        launchAnnotationToReader(item, rowRect, null)
                                                    },
                                                    onLongPressItem = { item, rowRect ->
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        actionAnchorBounds = rowRect
                                                        actionTargetItem = item
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    RenderBentoSlot(
                                        group = row.left,
                                        modifier = Modifier.weight(row.leftWeight),
                                    )
                                    val rightGroup = row.right
                                    if (rightGroup != null) {
                                        RenderBentoSlot(
                                            group = rightGroup,
                                            modifier = Modifier.weight(row.rightWeight),
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.weight(row.rightWeight).fillMaxHeight())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sibling floating Liquid Glass search capsule (1:1 ShelfSearchFilterSlot & OnlineBrowseSecondaryChromeBar)
        if (showSearchSlot) {
            StatsAnnotationsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                searchExpandAnim = searchExpandAnim,
                focusRequester = searchFocusRequester,
                palette = palette,
                readingStyle = readingStyle,
                accentColor = accentInk,
                backdrop = localContentBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = topBarPadding)
                    .zIndex(2f),
            )
        }

        // Standalone fallback inline Zoom Modal when hosted without SharedTopChromeHost (tests)
        if (sharedTopChromeHost == null && (activeZoomGroup != null || zoomedModalMounted)) {
            renderZoomModalContent()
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
        LiquidGlassPopover(
            visible = activeTarget != null && popoverItems.isNotEmpty(),
            anchorBoundsInRoot = actionAnchorBounds,
            items = popoverItems,
            palette = palette,
            onDismiss = { actionTargetItem = null },
            backdrop = effectiveBackdrop,
            width = 196.dp,
            anchorCornerDp = 18.dp,
            anchorIcon = null,
            placement = VitroPopoverPlacement.CoverAnchor,
            opening = LiquidGlassPopupOpening.Grow,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { cardPopoverPresenting = it },
        )

        val rightPillAnchorContent: @Composable () -> Unit = remember(
            searchExpanded,
            searchQuery,
            sortOrder,
            selectedBookId,
            accentInk,
            palette.text,
        ) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (searchExpanded || searchQuery.isNotBlank()) accentInk else palette.text,
                            modifier = Modifier.size(19.5.dp),
                        )
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = null,
                            tint = if (sortOrder != StatsAnnotationSortOrder.NewestFirst) accentInk else palette.text,
                            modifier = Modifier.size(19.5.dp),
                        )
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = if (selectedBookId != null) accentInk else palette.text,
                            modifier = Modifier.size(19.5.dp),
                        )
                    }
                }
            }
        }

        // TopRight ≡ Sort Order Liquid Glass Popover (UI_DESIGN_SPEC §0.3 & §2.3 Grow)
        val sortPopoverItems = remember(sortOrder, accentInk) {
            StatsAnnotationSortOrder.entries.map { order ->
                val icon = when (order) {
                    StatsAnnotationSortOrder.NewestFirst -> Icons.Rounded.Schedule
                    StatsAnnotationSortOrder.OldestFirst -> Icons.Rounded.History
                    StatsAnnotationSortOrder.ByBook -> Icons.Rounded.AutoStories
                }
                VitroGlassPopoverItem(
                    label = order.label,
                    icon = icon,
                    selected = sortOrder == order,
                    tint = if (sortOrder == order) accentInk else Color.Unspecified,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        sortOrder = order
                        sortMenuExpanded = false
                    },
                )
            }
        }
        LiquidGlassPopover(
            visible = sortMenuExpanded,
            anchorBoundsInRoot = rightActionExactAnchorRect ?: rightActionAnchorBounds,
            items = sortPopoverItems,
            palette = palette,
            onDismiss = { sortMenuExpanded = false },
            backdrop = effectiveBackdrop,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorContent = rightPillAnchorContent,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            placement = VitroPopoverPlacement.CoverAnchor,
            opening = LiquidGlassPopupOpening.Grow,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { presenting ->
                sortPopoverPresenting = presenting
                if (!presenting) {
                    sortOrbVisibility = 1f
                }
            },
            onOrbVisibilityChanged = { sortOrbVisibility = it },
        )

        // TopRight 📖 Book Filter + Export Markdown Liquid Glass Popover (UI_DESIGN_SPEC §0.3 & §2.3 Grow)
        val bookPopoverItems = remember(
            aggregation.availableBooks,
            aggregation.items,
            selectedBookId,
            accentInk,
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
                        icon = Icons.Rounded.CollectionsBookmark,
                        selected = selectedBookId == null,
                        tint = if (selectedBookId == null) accentInk else Color.Unspecified,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            selectedBookId = null
                            bookMenuExpanded = false
                        },
                    ),
                )
                aggregation.availableBooks.forEach { bk ->
                    val isBookSelected = selectedBookId == bk.id
                    add(
                        VitroGlassPopoverItem(
                            label = cleanBookTitle(bk.title).displayAppZh(convertZh),
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            selected = isBookSelected,
                            tint = if (isBookSelected) accentInk else Color.Unspecified,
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
        LiquidGlassPopover(
            visible = bookMenuExpanded,
            anchorBoundsInRoot = rightActionExactAnchorRect ?: rightActionAnchorBounds,
            items = bookPopoverItems,
            palette = palette,
            onDismiss = { bookMenuExpanded = false },
            backdrop = effectiveBackdrop,
            width = 216.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorContent = rightPillAnchorContent,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            placement = VitroPopoverPlacement.CoverAnchor,
            opening = LiquidGlassPopupOpening.Grow,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { presenting ->
                bookPopoverPresenting = presenting
                if (!presenting) {
                    bookOrbVisibility = 1f
                }
            },
            onOrbVisibilityChanged = { bookOrbVisibility = it },
        )
    }
}
