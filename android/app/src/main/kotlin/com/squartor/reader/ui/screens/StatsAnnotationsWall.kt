package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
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
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LiquidGlassPopover
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar
import com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    statusBarTopInset: Dp = (topBarPadding - 58.dp).coerceAtLeast(0.dp),
    bottomDockPadding: Dp = 0.dp,
    isPureAllShowcase: Boolean = false,
    backdrop: GlassSceneBackdrop? = null,
    colorSemantics: Map<Int, String> = emptyMap(),
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)? = null,
    onCopySnippet: ((StatsAnnotationWallItem) -> Unit)? = null,
    onExportItemMarkdown: ((StatsAnnotationWallItem) -> Unit)? = null,
    onDeleteBookmark: ((bookId: String, bookmarkId: String) -> Unit)? = null,
    onDeleteAnnotation: ((bookId: String, annotationId: String) -> Unit)? = null,
    onRenameBookmark: ((bookId: String, bookmarkId: String, customTitle: String?) -> Unit)? = null,
    onUpdateAnnotation: ((ReaderAnnotation) -> Unit)? = null,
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
    val readingStyleForPreBlur = LocalReadingStyle.current
    val localContentPreBlurBundle = com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle(
        readingStyle = readingStyleForPreBlur,
        isLight = palette.isLight,
    )
    val localContentBackdrop = localContentPreBlurBundle.effectiveBackdrop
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

    // Single-item adaptive-height Zoom Card Expansion modal state
    var zoomedItemKey by remember { mutableStateOf<String?>(null) }
    var retainedZoomItem by remember { mutableStateOf<StatsAnnotationWallItem?>(null) }
    var zoomedSourceRect by remember { mutableStateOf<Rect?>(null) }
    var zoomedPreloadedMangaThumb by remember { mutableStateOf<ImageBitmap?>(null) }
    var zoomedModalMounted by remember { mutableStateOf(false) }
    var zoomModalHiddenForHeroRedirect by remember { mutableStateOf(false) }

    // Long-press multi-select batch mode state (44dp icon-only dock: 全选 | [单选时 编辑] | 删除)
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedItemKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var batchDeleteArmed by remember { mutableStateOf(false) }
    var editingWallItem by remember { mutableStateOf<StatsAnnotationWallItem?>(null) }
    var batchDeletingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val batchDeleteDissolveAnim = remember { Animatable(0f) }
    val wallScope = rememberCoroutineScope()
    // Card-level FLIP reflow maps so deleting any annotation smoothly spring-glides surviving
    // cards across Bento row repacks (e.g. TallMangaWithTwoStacked -> AlternatingPair) with
    // ZERO instant teleport and ZERO dual-column ghost duplicates.
    val liveCardOriginsInRoot = remember { HashMap<String, androidx.compose.ui.geometry.Offset>() }
    val preDeleteFlipOrigins = remember { HashMap<String, androidx.compose.ui.geometry.Offset>() }
    var deleteFlipEpoch by remember { mutableIntStateOf(0) }
    fun capturePreDeleteFlipSnapshot() {
        preDeleteFlipOrigins.clear()
        preDeleteFlipOrigins.putAll(liveCardOriginsInRoot)
        deleteFlipEpoch += 1
    }
    LaunchedEffect(deleteFlipEpoch) {
        if (deleteFlipEpoch > 0) {
            delay(450L)
            preDeleteFlipOrigins.clear()
        }
    }

    LaunchedEffect(batchDeleteArmed) {
        if (batchDeleteArmed) {
            delay(3200L)
            batchDeleteArmed = false
        }
    }
    LaunchedEffect(isSelectionMode, selectedItemKeys) {
        if (!isSelectionMode || selectedItemKeys.isEmpty()) {
            batchDeleteArmed = false
        }
    }

    // Top-right 3-icon capsule popover anchor & recoil states (Book Filter + Sort/Export)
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
            zoomedItemKey = null
            editingWallItem = null
            isSelectionMode = false
            selectedItemKeys = emptySet()
            batchDeleteArmed = false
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

    BackHandler(enabled = isAnnotationsWallActive && isSelectionMode) {
        if (batchDeleteArmed) {
            batchDeleteArmed = false
        } else {
            isSelectionMode = false
            selectedItemKeys = emptySet()
        }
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
        if (selectedItemKeys.isNotEmpty()) {
            val validKeys = aggregation.items.mapTo(HashSet(aggregation.items.size)) { it.key }
            val pruned = selectedItemKeys.filterTo(LinkedHashSet()) { it in validKeys }
            if (pruned.size != selectedItemKeys.size) {
                selectedItemKeys = pruned
            }
        }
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
        }
    }

    // Apple Books Elevated Cards on pure L0 open canvas (#FFFFFF light / #000000 dark)
    val cardPrimaryText = if (isDark) Color(0xFFF4F6FA) else Color(0xFF14161F)
    val cardSecondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val cardSubtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val heroAnnotationSlotAlpha = LocalHeroAnnotationSlotAlpha.current
    val registerAnnotationHeroSpec = LocalAnnotationHeroSpecRegistrar.current
    val readingStyle = LocalReadingStyle.current
    val accentInk = if (isDark) lerpColor(palette.primarySoft, Color.White, 0.18f) else palette.accentText
    val convertZh = readingStyle.convertAppTraditionalToSimplified

    val annotationsCanvasBg = if (isDark) palette.unifiedDarkCanvas else palette.background

    val activeZoomItem = remember(zoomedItemKey, aggregation.items) {
        zoomedItemKey?.let { key -> aggregation.items.firstOrNull { it.key == key } }
    }
    LaunchedEffect(zoomedItemKey, activeZoomItem) {
        if (zoomedItemKey != null && activeZoomItem == null) {
            zoomedItemKey = null
        }
    }
    val copyItemSnippet: (StatsAnnotationWallItem) -> Unit = { target ->
        val textToCopy = buildString {
            if (target.excerptText.isNotBlank()) {
                append(target.excerptText)
            } else {
                append("《${target.bookTitle}》 · ${target.chapterTitle}")
            }
            target.noteText?.takeIf { it.isNotBlank() }?.let { note ->
                append("\n\n想法：")
                append(note)
            }
        }
        clipboardManager?.setPrimaryClip(
            ClipData.newPlainText("plain text", textToCopy),
        )
        onCopySnippet?.invoke(target)
    }

    // Batch multi-select helpers (44dp icon-only dock: 全选 | [单选时 编辑] | 删除)
    val enterSelectionWithItem: (StatsAnnotationWallItem) -> Unit = { target ->
        zoomedItemKey = null
        editingWallItem = null
        sortMenuExpanded = false
        bookMenuExpanded = false
        if (searchExpanded) {
            searchExpanded = false
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
        isSelectionMode = true
        batchDeleteArmed = false
        selectedItemKeys = selectedItemKeys + target.key
    }
    val toggleSelectItem: (StatsAnnotationWallItem) -> Unit = { target ->
        batchDeleteArmed = false
        selectedItemKeys = if (target.key in selectedItemKeys) {
            selectedItemKeys - target.key
        } else {
            selectedItemKeys + target.key
        }
    }
    val visibleSelectableItems = aggregation.items
    val allVisibleSelected = visibleSelectableItems.isNotEmpty() &&
        visibleSelectableItems.all { it.key in selectedItemKeys }
    val selectedItemsInOrder = remember(visibleSelectableItems, selectedItemKeys) {
        if (selectedItemKeys.isEmpty()) emptyList() else visibleSelectableItems.filter { it.key in selectedItemKeys }
    }
    val onBatchSelectAllAction: () -> Unit = {
        batchDeleteArmed = false
        selectedItemKeys = if (allVisibleSelected) {
            emptySet()
        } else {
            visibleSelectableItems.mapTo(LinkedHashSet(visibleSelectableItems.size)) { it.key }
        }
    }
    val onBatchEditAction: () -> Unit = {
        val target = selectedItemsInOrder.singleOrNull()
        if (target != null) {
            batchDeleteArmed = false
            editingWallItem = target
            sharedTopChromeHost?.let { host ->
                host.tab2AnnotationsZoomSessionIdState.intValue += 1
                host.tab2AnnotationsZoomModalActive = true
            }
        }
    }
    val onBatchDeleteAction: () -> Unit = {
        if (selectedItemsInOrder.isNotEmpty() && batchDeletingKeys.isEmpty()) {
            if (!batchDeleteArmed) {
                batchDeleteArmed = true
            } else {
                val targets = selectedItemsInOrder.toList()
                val dissolveKeys = targets.mapTo(HashSet(targets.size)) { it.key }
                batchDeletingKeys = dissolveKeys
                batchDeleteArmed = false
                selectedItemKeys = emptySet()
                isSelectionMode = false
                wallScope.launch {
                    batchDeleteDissolveAnim.snapTo(0f)
                    batchDeleteDissolveAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    )
                    capturePreDeleteFlipSnapshot()
                    targets.forEach { target ->
                        if (target.kind == StatsAnnotationItemKind.Bookmark) {
                            onDeleteBookmark?.invoke(target.book.id, target.id)
                        } else {
                            onDeleteAnnotation?.invoke(target.book.id, target.id)
                        }
                    }
                    batchDeletingKeys = emptySet()
                    batchDeleteDissolveAnim.snapTo(0f)
                }
            }
        }
    }
    val onBatchExitAction: () -> Unit = {
        if (batchDeleteArmed) {
            batchDeleteArmed = false
        } else {
            isSelectionMode = false
            selectedItemKeys = emptySet()
        }
    }
    val exportSingleItemMarkdown: (StatsAnnotationWallItem) -> Unit = { target ->
        if (onExportItemMarkdown != null) {
            onExportItemMarkdown.invoke(target)
        } else {
            val singleMd = buildAnnotationsMarkdownExport(
                items = listOf(target),
                periodLabel = periodLabel,
                colorSemantics = colorSemantics,
            )
            clipboardManager?.setPrimaryClip(
                ClipData.newPlainText("plain text", singleMd),
            )
        }
    }
    val launchAnnotationToReader: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit = { item, rect, capturedPageThumb ->
        val itemSurface = resolveScrapbookCardSurfaceColor(item = item, isDark = isDark)
        val proxyCover = if (item.book.format != BookFormat.txt) {
            CoverAssetCache.getThumb(item.book.id)
        } else {
            null
        }
        val canDeleteProxy = when (item.kind) {
            StatsAnnotationItemKind.Bookmark -> onDeleteBookmark != null
            StatsAnnotationItemKind.Highlight,
            StatsAnnotationItemKind.Note -> onDeleteAnnotation != null
        }
        registerAnnotationHeroSpec?.invoke(
            AnnotationHeroCardSpec(
                key = item.key,
                cardBgColor = itemSurface.compositeOver(annotationsCanvasBg),
                cardBorderColor = Color.Transparent,
                showBorder = false,
                cornerDp = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP.dp,
                centerVerticallyAtFullWidth = true,
                doubleBackWallCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP.dp,
                renderDoubleBackMorphContent = { morphT, sourceWidthDp, sourceHeightDp, targetWidthDp, targetHeightDp ->
                    StatsAnnotationItemHeroProxyCard(
                        item = item,
                        bookCoverThumb = proxyCover,
                        preloadedMangaThumb = capturedPageThumb,
                        nowMillis = nowMillis,
                        colorSemantics = colorSemantics,
                        palette = palette,
                        isDark = isDark,
                        canDelete = canDeleteProxy,
                        morphT = morphT,
                        sourceWidthDp = sourceWidthDp,
                        sourceHeightDp = sourceHeightDp,
                        targetWidthDp = targetWidthDp,
                        targetHeightDp = targetHeightDp,
                    )
                },
                renderContent = {
                    StatsAnnotationItemHeroProxyCard(
                        item = item,
                        bookCoverThumb = proxyCover,
                        preloadedMangaThumb = capturedPageThumb,
                        nowMillis = nowMillis,
                        colorSemantics = colorSemantics,
                        palette = palette,
                        isDark = isDark,
                        canDelete = canDeleteProxy,
                    )
                },
            ),
        )
        onOpenAnnotation(item.book, item.chapterIndex, item.charOffset, rect)
    }

    val openItemZoomCard: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit = { item, rect, preloadedManga ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        zoomModalHiddenForHeroRedirect = false
        zoomedSourceRect = rect
        zoomedPreloadedMangaThumb = preloadedManga
        zoomedItemKey = item.key
        retainedZoomItem = item
        zoomedModalMounted = true
        sharedTopChromeHost?.let { host ->
            host.tab2AnnotationsZoomSessionIdState.intValue += 1
            host.tab2AnnotationsZoomWallSourceRectState.value = rect
            host.tab2AnnotationsZoomOpen = true
            host.tab2AnnotationsZoomModalActive = true
        }
    }

    val renderZoomModalContent: @Composable () -> Unit = {
        val displayItem = activeZoomItem ?: retainedZoomItem
        val zoomCover = displayItem?.let { it ->
            remember(it.book.id, coverTick) {
                if (it.book.format != BookFormat.txt) CoverAssetCache.getThumb(it.book.id) else null
            }
        }
        val canDeleteZoomItem = when (displayItem?.kind) {
            StatsAnnotationItemKind.Bookmark -> onDeleteBookmark != null
            StatsAnnotationItemKind.Highlight,
            StatsAnnotationItemKind.Note -> onDeleteAnnotation != null
            null -> false
        }
        StatsAnnotationItemZoomModal(
            visible = activeZoomItem != null,
            item = activeZoomItem,
            sourceRectInRoot = zoomedSourceRect,
            bookCoverThumb = zoomCover,
            preloadedMangaThumb = zoomedPreloadedMangaThumb,
            nowMillis = nowMillis,
            colorSemantics = colorSemantics,
            palette = palette,
            isDark = isDark,
            resolveMangaBookmarkThumb = resolveMangaBookmarkThumb,
            canDelete = canDeleteZoomItem,
            onZoomDepthChanged = { depth ->
                sharedTopChromeHost?.tab2AnnotationsZoomDepthState?.floatValue = depth
            },
            onOpenInReader = { target, rect, thumb ->
                launchAnnotationToReader(target, rect, thumb)
            },
            onCopyItem = copyItemSnippet,
            onExportItem = exportSingleItemMarkdown,
            onDeleteItem = { target ->
                capturePreDeleteFlipSnapshot()
                if (target.kind == StatsAnnotationItemKind.Bookmark) {
                    onDeleteBookmark?.invoke(target.book.id, target.id)
                } else {
                    onDeleteAnnotation?.invoke(target.book.id, target.id)
                }
            },
            onDismissRequest = {
                val dismissingKey = zoomedItemKey ?: retainedZoomItem?.key
                if (dismissingKey != null && heroAnnotationSlotAlpha(dismissingKey) < 0.5f) {
                    zoomModalHiddenForHeroRedirect = true
                }
                zoomedItemKey = null
                sharedTopChromeHost?.tab2AnnotationsZoomOpen = false
            },
            suppressCardForHeroRedirect = zoomModalHiddenForHeroRedirect,
            onDismissFinished = {
                zoomedModalMounted = false
                zoomModalHiddenForHeroRedirect = false
                retainedZoomItem = null
                zoomedPreloadedMangaThumb = null
                sharedTopChromeHost?.let { host ->
                    host.tab2AnnotationsZoomDepthState.floatValue = 0f
                    host.tab2AnnotationsZoomOpen = false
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
        val zoomModalActiveNow = activeZoomItem != null || zoomedModalMounted
        val latestOnSelectFilterKind = rememberUpdatedState(onSelectFilterKind)
        val latestSecondaryProps = rememberUpdatedState(filterKind to aggregation.summary)
        val latestSearchExpanded = rememberUpdatedState(searchExpanded)
        val onSearchClick = remember<() -> Unit>(haptics, focusManager, softwareKeyboardController) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                sortMenuExpanded = false
                bookMenuExpanded = false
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
        val onBooksClick = remember(haptics) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                rightActionAnchorBounds = rightActionExactAnchorRect
                    ?: rightActionAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                sortMenuExpanded = false
                bookMenuExpanded = true
            }
        }
        val onSortClick = remember(haptics) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                rightActionAnchorBounds = rightActionExactAnchorRect
                    ?: rightActionAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                bookMenuExpanded = false
                sortMenuExpanded = true
            }
        }
        val actionPillItems = remember(
            isSelectionMode,
            searchExpanded,
            searchQuery,
            sortOrder,
            selectedBookId,
            accentInk,
            palette.text,
            onSearchClick,
            onBooksClick,
            onSortClick,
        ) {
            if (isSelectionMode) {
                // 1:1 Shelf multi-select parity: collapse top-right capsule to single `···` orb
                listOf(
                    ShelfActionPillItem(
                        key = "annot_sort",
                        icon = SquartorIcons.MoreHoriz,
                        contentDescription = "排序与导出",
                        tint = if (sortOrder != StatsAnnotationSortOrder.NewestFirst) accentInk else palette.text,
                        onClick = onSortClick,
                    ),
                )
            } else {
                listOf(
                    ShelfActionPillItem(
                        key = "annot_search",
                        icon = if (searchExpanded) SquartorIcons.Close else SquartorIcons.Search,
                        contentDescription = if (searchExpanded) "收起搜索" else "搜索标注",
                        tint = if (searchExpanded || searchQuery.isNotBlank()) accentInk else palette.text,
                        animateIconChange = true,
                        onClick = onSearchClick,
                    ),
                    ShelfActionPillItem(
                        key = "annot_books",
                        icon = SquartorIcons.MenuBook,
                        contentDescription = "按书籍筛选",
                        tint = if (selectedBookId != null) accentInk else palette.text,
                        onClick = onBooksClick,
                    ),
                    ShelfActionPillItem(
                        key = "annot_sort",
                        icon = SquartorIcons.MoreHoriz,
                        contentDescription = "排序与导出",
                        tint = if (sortOrder != StatsAnnotationSortOrder.NewestFirst) accentInk else palette.text,
                        onClick = onSortClick,
                    ),
                )
            }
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
        val latestOnBatchSelectAll = rememberUpdatedState(onBatchSelectAllAction)
        val latestOnBatchEdit = rememberUpdatedState(onBatchEditAction)
        val latestOnBatchDelete = rememberUpdatedState(onBatchDeleteAction)
        val latestOnBatchExit = rememberUpdatedState(onBatchExitAction)
        val stableOnBatchSelectAll = remember { { latestOnBatchSelectAll.value() } }
        val stableOnBatchEdit = remember { { latestOnBatchEdit.value() } }
        val stableOnBatchDelete = remember { { latestOnBatchDelete.value() } }
        val stableOnBatchExit = remember { { latestOnBatchExit.value() } }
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
            val zoomOpenNow = activeZoomItem != null
            if (sharedTopChromeHost.tab2AnnotationsZoomOpen != zoomOpenNow) {
                sharedTopChromeHost.tab2AnnotationsZoomOpen = zoomOpenNow
            }
            if (sharedTopChromeHost.tab2AnnotIsSelectionMode != isSelectionMode) {
                sharedTopChromeHost.tab2AnnotIsSelectionMode = isSelectionMode
            }
            if (sharedTopChromeHost.tab2AnnotSelectedCount != selectedItemsInOrder.size) {
                sharedTopChromeHost.tab2AnnotSelectedCount = selectedItemsInOrder.size
            }
            if (sharedTopChromeHost.tab2AnnotBatchAllSelected != allVisibleSelected) {
                sharedTopChromeHost.tab2AnnotBatchAllSelected = allVisibleSelected
            }
            val hasSelectionNow = selectedItemsInOrder.isNotEmpty()
            if (sharedTopChromeHost.tab2AnnotBatchHasSelection != hasSelectionNow) {
                sharedTopChromeHost.tab2AnnotBatchHasSelection = hasSelectionNow
            }
            val singleSelectedNow = selectedItemsInOrder.size == 1
            if (sharedTopChromeHost.tab2AnnotBatchSingleSelected != singleSelectedNow) {
                sharedTopChromeHost.tab2AnnotBatchSingleSelected = singleSelectedNow
            }
            if (sharedTopChromeHost.tab2AnnotBatchDeleteArmed != batchDeleteArmed) {
                sharedTopChromeHost.tab2AnnotBatchDeleteArmed = batchDeleteArmed
            }
            if (sharedTopChromeHost.tab2AnnotOnBatchSelectAll !== stableOnBatchSelectAll) {
                sharedTopChromeHost.tab2AnnotOnBatchSelectAll = stableOnBatchSelectAll
            }
            if (sharedTopChromeHost.tab2AnnotOnBatchEdit !== stableOnBatchEdit) {
                sharedTopChromeHost.tab2AnnotOnBatchEdit = stableOnBatchEdit
            }
            if (sharedTopChromeHost.tab2AnnotOnBatchDelete !== stableOnBatchDelete) {
                sharedTopChromeHost.tab2AnnotOnBatchDelete = stableOnBatchDelete
            }
            if (sharedTopChromeHost.tab2AnnotOnExitSelection !== stableOnBatchExit) {
                sharedTopChromeHost.tab2AnnotOnExitSelection = stableOnBatchExit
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
                sharedTopChromeHost.tab2AnnotationsZoomOpen = false
                sharedTopChromeHost.tab2AnnotationsZoomDepthState.floatValue = 0f
                sharedTopChromeHost.tab2AnnotIsSelectionMode = false
                sharedTopChromeHost.tab2AnnotSelectedCount = 0
                sharedTopChromeHost.tab2AnnotBatchAllSelected = false
                sharedTopChromeHost.tab2AnnotBatchHasSelection = false
                sharedTopChromeHost.tab2AnnotBatchSingleSelected = false
                sharedTopChromeHost.tab2AnnotBatchDeleteArmed = false
                sharedTopChromeHost.tab2AnnotOnBatchSelectAll = null
                sharedTopChromeHost.tab2AnnotOnBatchEdit = null
                sharedTopChromeHost.tab2AnnotOnBatchDelete = null
                sharedTopChromeHost.tab2AnnotOnExitSelection = null
            }
        }
    }

    LaunchedEffect(isPureAllShowcase) {
        if (isPureAllShowcase) {
            searchExpanded = false
            searchQuery = ""
            sortMenuExpanded = false
            bookMenuExpanded = false
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    val showSearchSlot = searchExpanded || searchExpandAnim.value > 0.001f
    val searchSlotOffsetDp = 52.dp * searchExpandAnim.value.coerceIn(0f, 1f)
    val recordLocalBackdrop = showSearchSlot || (backdrop == null &&
        (sortMenuExpanded || sortPopoverPresenting || bookMenuExpanded || bookPopoverPresenting))
    val wallDensity = LocalDensity.current
    val topInsetDp = statusBarTopInset.coerceAtLeast(0.dp)
    val wallTopVeilSpec = remember(topInsetDp) { shelfTopScrollEdgeSpec(topInsetDp) }
    val darkTopCoolBlackHeightPx = with(wallDensity) {
        (topInsetDp + 148.dp).toPx()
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

    com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur(localContentPreBlurBundle) {
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (recordLocalBackdrop) {
                        Modifier
                            .subpageGlassSceneBackdrop(
                                bundle = localContentPreBlurBundle,
                                topOnly = true,
                                topOnlyFraction = 0.28f,
                                useHeroPatchFreeze = false,
                            )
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
                ),
        ) {
            // Standalone fallback 3-slot Liquid Glass capsule when hosted without SharedTopChromeHost (unit tests / detail host)
            if (sharedTopChromeHost == null) {
                Spacer(modifier = Modifier.height(topBarPadding + searchSlotOffsetDp + 6.dp))
                StatsAnnotationsFilterCapsuleTrack(
                    selectedKind = filterKind,
                    summary = aggregation.summary,
                    palette = palette,
                    tabPillBackdrop = localContentBackdrop,
                    suspended = false,
                    suppressOuterGlass = false,
                    onSelectKind = onSelectFilterKind,
                )
            }

            // 1:1 unified Bookshelf Mini-Dock refresh transition (`fadeIn(190ms) + scaleIn(0.985f, 210ms)
            // togetherWith fadeOut(130ms)`), backed by Frame-0 sync `peekCachedStatsMangaBookmarkThumb`
            // so manga polaroids keep exact real aspect ratio on Frame 0 (zero 18dp upward kick!).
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
                    if (tabKind == filterKind &&
                        tabGranularity == granularity &&
                        tabPeriodOffset == periodOffset
                    ) {
                        aggregation
                    } else {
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
                }
                val wallClusters = remember(tabAggregation.items) {
                    buildStatsScrapbookBentoClusters(tabAggregation.items)
                }
                val wallListState = rememberLazyListState()
                var inPageResetInit by remember { mutableStateOf(false) }
                LaunchedEffect(sortOrder, selectedBookId, searchQuery) {
                    if (!inPageResetInit) {
                        inPageResetInit = true
                        return@LaunchedEffect
                    }
                    wallListState.scrollToItem(0, 0)
                }

                AnimatedContent(
                    targetState = tabAggregation.items.isEmpty(),
                    transitionSpec = {
                        fadeIn(tween(durationMillis = 190, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(durationMillis = 140, easing = FastOutSlowInEasing)))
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
                                    .padding(
                                        top = if (sharedTopChromeHost != null) topBarPadding + searchSlotOffsetDp else 0.dp,
                                        bottom = safeBottomPad,
                                    ),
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
                        @Composable
                        fun renderScrapbookCard(
                            wallItem: StatsAnnotationWallItem,
                            fillHeight: Boolean,
                            cardModifier: Modifier,
                        ) {
                            val bookThumb = remember(wallItem.book.id, coverTick) {
                                if (wallItem.book.format != BookFormat.txt) {
                                    CoverAssetCache.getThumb(wallItem.book.id)
                                } else {
                                    null
                                }
                            }
                            val isHiddenForZoom = !zoomModalHiddenForHeroRedirect &&
                                (zoomedItemKey ?: retainedZoomItem?.key) == wallItem.key &&
                                zoomedModalMounted
                            val isDissolving = wallItem.key in batchDeletingKeys
                            StatsAnnotationScrapbookCard(
                                item = wallItem,
                                bookCoverThumb = bookThumb,
                                palette = palette,
                                isDark = isDark,
                                primaryText = cardPrimaryText,
                                secondaryText = cardSecondaryText,
                                subtleText = cardSubtleText,
                                isHiddenForZoom = isHiddenForZoom,
                                slotAlphaProvider = heroAnnotationSlotAlpha,
                                resolveMangaBookmarkThumb = resolveMangaBookmarkThumb,
                                onOpenItemZoom = openItemZoomCard,
                                fillHeight = fillHeight,
                                isSelectionMode = isSelectionMode,
                                isSelected = wallItem.key in selectedItemKeys,
                                onLongPress = { enterSelectionWithItem(wallItem) },
                                onToggleSelect = { toggleSelectItem(wallItem) },
                                dissolveProgressProvider = if (isDissolving) {
                                    { batchDeleteDissolveAnim.value }
                                } else {
                                    null
                                },
                                onCardOriginPlaced = { key, origin ->
                                    liveCardOriginsInRoot[key] = origin
                                },
                                consumeFlipOrigin = { key ->
                                    preDeleteFlipOrigins.remove(key)
                                },
                                modifier = cardModifier,
                            )
                        }

                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            LazyColumn(
                                state = wallListState,
                                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = if (sharedTopChromeHost != null) {
                                        topBarPadding + searchSlotOffsetDp + 8.dp
                                    } else {
                                        8.dp
                                    },
                                    bottom = bottomDockPadding + 36.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shelfTanhVerticalOverscroll(maxPullDp = 36.dp)
                                    .scrollEdgeVeil(
                                        spec = wallTopVeilSpec,
                                        enableTop = wallListState.canScrollBackward,
                                        enableBottom = false,
                                        enabled = true,
                                    ),
                            ) {
                                items(
                                    items = wallClusters,
                                    key = { it.stableKey },
                                ) { cluster ->
                                    // Bento clusters pack 2-3 cards into one row key; disabling row
                                    // fadeIn/fadeOut prevents surviving cards that repack into an
                                    // adjacent row from ghosting in two columns simultaneously while
                                    // keeping smooth spring placement for unchanged rows below.
                                    val clusterAnimMod = Modifier.animateItem(
                                        fadeInSpec = null,
                                        fadeOutSpec = null,
                                        placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                    )
                                    when (cluster) {
                                        is StatsScrapbookBentoCluster.TallMangaWithTwoStacked -> {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = clusterAnimMod
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min),
                                            ) {
                                                if (cluster.mangaOnLeft) {
                                                    renderScrapbookCard(
                                                        wallItem = cluster.manga,
                                                        fillHeight = false,
                                                        cardModifier = Modifier.weight(SCRAPBOOK_BENTO_MANGA_WEIGHT),
                                                    )
                                                    Column(
                                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                                        modifier = Modifier
                                                            .weight(SCRAPBOOK_BENTO_STACK_WEIGHT)
                                                            .fillMaxHeight(),
                                                    ) {
                                                        renderScrapbookCard(
                                                            wallItem = cluster.topText,
                                                            fillHeight = true,
                                                            cardModifier = Modifier.weight(1f),
                                                        )
                                                        renderScrapbookCard(
                                                            wallItem = cluster.bottomText,
                                                            fillHeight = true,
                                                            cardModifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                } else {
                                                    Column(
                                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                                        modifier = Modifier
                                                            .weight(SCRAPBOOK_BENTO_STACK_WEIGHT)
                                                            .fillMaxHeight(),
                                                    ) {
                                                        renderScrapbookCard(
                                                            wallItem = cluster.topText,
                                                            fillHeight = true,
                                                            cardModifier = Modifier.weight(1f),
                                                        )
                                                        renderScrapbookCard(
                                                            wallItem = cluster.bottomText,
                                                            fillHeight = true,
                                                            cardModifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                    renderScrapbookCard(
                                                        wallItem = cluster.manga,
                                                        fillHeight = false,
                                                        cardModifier = Modifier.weight(SCRAPBOOK_BENTO_MANGA_WEIGHT),
                                                    )
                                                }
                                            }
                                        }

                                        is StatsScrapbookBentoCluster.AlternatingPair -> {
                                            val hasManga = isStatsMangaPolaroidItem(cluster.left) ||
                                                isStatsMangaPolaroidItem(cluster.right)
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.Top,
                                                modifier = clusterAnimMod
                                                    .fillMaxWidth()
                                                    .then(if (!hasManga) Modifier.height(IntrinsicSize.Min) else Modifier),
                                            ) {
                                                renderScrapbookCard(
                                                    wallItem = cluster.left,
                                                    fillHeight = !hasManga,
                                                    cardModifier = Modifier
                                                        .weight(cluster.leftWeight)
                                                        .then(if (!hasManga) Modifier.fillMaxHeight() else Modifier),
                                                )
                                                renderScrapbookCard(
                                                    wallItem = cluster.right,
                                                    fillHeight = !hasManga,
                                                    cardModifier = Modifier
                                                        .weight(cluster.rightWeight)
                                                        .then(if (!hasManga) Modifier.fillMaxHeight() else Modifier),
                                                )
                                            }
                                        }

                                        is StatsScrapbookBentoCluster.Solo -> {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = clusterAnimMod.fillMaxWidth(),
                                            ) {
                                                renderScrapbookCard(
                                                    wallItem = cluster.item,
                                                    fillHeight = false,
                                                    cardModifier = Modifier.weight(SCRAPBOOK_BENTO_WIDE_WEIGHT),
                                                )
                                                Spacer(modifier = Modifier.weight(SCRAPBOOK_BENTO_NARROW_WEIGHT))
                                            }
                                        }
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

        // Standalone fallback inline Zoom / Edit Modal when hosted without SharedTopChromeHost (tests)
        if (sharedTopChromeHost == null && (activeZoomItem != null || zoomedModalMounted)) {
            renderZoomModalContent()
        }

        val rightPillAnchorContent: @Composable () -> Unit = remember(
            isSelectionMode,
            searchExpanded,
            searchQuery,
            sortOrder,
            selectedBookId,
            accentInk,
            palette.text,
        ) {
            {
                if (isSelectionMode) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = SquartorIcons.MoreHoriz,
                            contentDescription = null,
                            tint = if (sortOrder != StatsAnnotationSortOrder.NewestFirst) accentInk else palette.text,
                            modifier = Modifier.size(19.5.dp),
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = if (searchExpanded) SquartorIcons.Close else SquartorIcons.Search,
                                contentDescription = null,
                                tint = if (searchExpanded || searchQuery.isNotBlank()) accentInk else palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = SquartorIcons.MenuBook,
                                contentDescription = null,
                                tint = if (selectedBookId != null) accentInk else palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = SquartorIcons.MoreHoriz,
                                contentDescription = null,
                                tint = if (sortOrder != StatsAnnotationSortOrder.NewestFirst) accentInk else palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                    }
                }
            }
        }

        // TopRight ⋯ Sort Order & Export Markdown Liquid Glass Popover (UI_DESIGN_SPEC §0.3 & §2.3 Grow)
        val sortPopoverItems = remember(
            sortOrder,
            accentInk,
            aggregation.items,
            periodLabel,
            colorSemantics,
            onExportCurrentMarkdown,
            onExportAllMarkdown,
        ) {
            buildList {
                StatsAnnotationSortOrder.entries.forEach { order ->
                    val icon = when (order) {
                        StatsAnnotationSortOrder.NewestFirst -> SquartorIcons.Schedule
                        StatsAnnotationSortOrder.OldestFirst -> SquartorIcons.History
                    }
                    add(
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
                        ),
                    )
                }
                add(
                    VitroGlassPopoverItem(
                        label = "导出 Markdown",
                        icon = SquartorIcons.Share,
                        sectionBreakBefore = true,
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
                            sortMenuExpanded = false
                        },
                    ),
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
            width = 196.dp,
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

        // TopRight 📖 Pure Book Filter Liquid Glass Popover with real mini book cover thumbnails
        val bookPopoverItems = remember(
            aggregation.availableBooks,
            selectedBookId,
            accentInk,
            convertZh,
            coverTick,
        ) {
            buildList {
                add(
                    VitroGlassPopoverItem(
                        label = "全部书籍",
                        icon = SquartorIcons.CollectionsBookmark,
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
                    val bkCover = if (bk.format != BookFormat.txt) {
                        CoverAssetCache.getThumb(bk.id)
                    } else {
                        null
                    }
                    add(
                        VitroGlassPopoverItem(
                            label = cleanBookTitle(bk.title).displayAppZh(convertZh),
                            icon = SquartorIcons.MenuBook,
                            leadingThumbnail = bkCover,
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

        StatsAnnotationEditSheet(
            editingItem = editingWallItem,
            existingAnnotation = editingWallItem?.let { cur ->
                annotationsByBook[cur.book.id]?.firstOrNull { it.id == cur.id }
            },
            palette = palette,
            isDark = isDark,
            backdrop = effectiveBackdrop,
            onDismiss = { editingWallItem = null },
            onSaveBookmarkTitle = { target, newTitle ->
                onRenameBookmark?.invoke(target.book.id, target.id, newTitle)
                editingWallItem = null
                isSelectionMode = false
                selectedItemKeys = emptySet()
            },
            onSaveAnnotation = { updated ->
                onUpdateAnnotation?.invoke(updated)
                editingWallItem = null
                isSelectionMode = false
                selectedItemKeys = emptySet()
            },
        )
    }
    }
}

@Composable
private fun StatsAnnotationEditSheet(
    editingItem: StatsAnnotationWallItem?,
    existingAnnotation: ReaderAnnotation?,
    palette: AppPalette,
    isDark: Boolean,
    backdrop: GlassSceneBackdrop?,
    onDismiss: () -> Unit,
    onSaveBookmarkTitle: (StatsAnnotationWallItem, String?) -> Unit,
    onSaveAnnotation: (ReaderAnnotation) -> Unit,
) {
    var retainedItem by remember { mutableStateOf<StatsAnnotationWallItem?>(null) }
    var retainedExisting by remember { mutableStateOf<ReaderAnnotation?>(null) }
    if (editingItem != null) {
        retainedItem = editingItem
        retainedExisting = existingAnnotation
    }

    LiquidGlassSheet(
        visible = editingItem != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 68f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        val item = retainedItem ?: return@LiquidGlassSheet
        val existing = retainedExisting
        val isBookmark = item.kind == StatsAnnotationItemKind.Bookmark
        var textValue by remember(item.key, editingItem != null) {
            mutableStateOf(
                if (isBookmark) {
                    item.customTitle.orEmpty()
                } else {
                    item.noteText.orEmpty()
                },
            )
        }
        val initialColorArgb = remember(item.key, existing, editingItem != null) {
            existing?.colorArgb
                ?: item.highlightColorArgb
                ?: item.highlightColorIndex?.let { STATS_HIGHLIGHT_SWATCHES.getOrNull(it)?.argb }
                ?: STATS_HIGHLIGHT_SWATCHES.first().argb
        }
        var selectedColorArgb by remember(item.key, editingItem != null) { mutableIntStateOf(initialColorArgb) }
        var inputFocused by remember(item.key, editingItem != null) { mutableStateOf(false) }

        val isLight = !isDark
        val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
        val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
        val trayBg = if (isLight) Color.White else Color(0xFF1F2026).copy(alpha = 0.92f)
        val neutralOrbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
        val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
        val selectionColors = remember(accent) {
            TextSelectionColors(
                handleColor = accent,
                backgroundColor = accent.copy(alpha = 0.24f),
            )
        }
        val submitSave = {
            if (isBookmark) {
                onSaveBookmarkTitle(item, textValue.trim().takeIf { it.isNotEmpty() })
            } else {
                val cleanedNote = textValue.trim().takeIf { it.isNotEmpty() }
                val base = existing ?: ReaderAnnotation(
                    id = item.id,
                    bookId = item.book.id,
                    chapterIndex = item.chapterIndex,
                    startCharOffset = item.charOffset,
                    endCharOffset = item.charOffset + item.excerptText.length,
                    quoteText = item.excerptText,
                    createdAtMillis = item.createdAtMillis,
                )
                onSaveAnnotation(
                    base.copy(
                        colorArgb = selectedColorArgb,
                        noteText = cleanedNote,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }

        // Apple iOS 26 three-part sheet header ([ × ]  Title  [ 保存 ]) per UI_DESIGN_SPEC §2.1
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                        contentDescription = "取消",
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "取消",
                    tint = primaryText.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }

            Text(
                text = if (isBookmark) "编辑书签名称" else "编辑标注",
                color = primaryText,
                style = opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = submitSave,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = true,
                        contentDescription = "保存",
                    )
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f))
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = "保存",
                    color = Color.White,
                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        if (!isBookmark) {
            Spacer(modifier = Modifier.height(14.dp))
            // Solid L1 Inset Grouped card (0 stroke) for excerpt preview + highlight swatch picker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppleContinuousRoundedCornerShape(18.dp))
                    .background(trayBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (item.excerptText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color(selectedColorArgb)),
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        Text(
                            text = item.excerptText,
                            color = secondaryText,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    STATS_HIGHLIGHT_SWATCHES.forEach { swatch ->
                        val picked = selectedColorArgb == swatch.argb
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(swatch.argb))
                                .then(
                                    if (picked) {
                                        Modifier.border(2.dp, primaryText.copy(alpha = 0.85f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { selectedColorArgb = swatch.argb },
                                ),
                        ) {
                            if (picked) {
                                Icon(
                                    imageVector = SquartorIcons.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        // Solid high-contrast 0-stroke input tray (1dp primary focus ring + built-in 24dp clear button)
        val inputShape = AppleContinuousRoundedCornerShape(18.dp)
        Row(
            verticalAlignment = if (isBookmark) Alignment.CenterVertically else Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .clip(inputShape)
                .background(trayBg)
                .then(
                    if (inputFocused) {
                        Modifier.border(1.dp, palette.primary.copy(alpha = 0.85f), inputShape)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (textValue.isEmpty()) {
                    Text(
                        text = if (isBookmark) {
                            item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
                        } else {
                            "输入想法或笔记（留空则仅保留划线）"
                        },
                        color = secondaryText.copy(alpha = 0.62f),
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        maxLines = if (isBookmark) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
                CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                    BasicTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        singleLine = isBookmark,
                        maxLines = if (isBookmark) 1 else 5,
                        cursorBrush = SolidColor(palette.primary),
                        textStyle = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                            color = primaryText,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { inputFocused = it.isFocused },
                    )
                }
            }
            if (textValue.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(primaryText.copy(alpha = if (isLight) 0.10f else 0.14f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { textValue = "" },
                        ),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = "清空",
                        tint = secondaryText,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}
