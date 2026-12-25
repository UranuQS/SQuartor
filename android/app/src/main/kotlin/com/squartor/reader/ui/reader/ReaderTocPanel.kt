package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.scrollEdgeVeil
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class ReaderTocTreeIndex(
    val parentIndex: IntArray,
    val hasChildren: BooleanArray,
)

internal data class ReaderTocDisplayRow(
    val key: Int,
    val title: String,
    val depth: Int,
    val isParent: Boolean,
    val chapterIdx: Int,
    val parentKey: Int,
)

internal fun buildWebNovelVolumeGroupedRows(
    chapters: List<com.squartor.reader.model.ReaderChapter>,
): List<ReaderTocDisplayRow> {
    val rows = ArrayList<ReaderTocDisplayRow>(chapters.size + 16)
    var volCount = 0
    var currentVolTitle: String? = null
    var currentVolKey = -1
    for (idx in chapters.indices) {
        val ch = chapters[idx]
        val vol = ch.anchor?.trim()?.takeIf { it.isNotEmpty() }
        if (vol != null && vol != currentVolTitle) {
            currentVolTitle = vol
            currentVolKey = -(100 + volCount)
            volCount++
            rows.add(
                ReaderTocDisplayRow(
                    key = currentVolKey,
                    title = vol,
                    depth = 0,
                    isParent = true,
                    chapterIdx = -1,
                    parentKey = -1,
                ),
            )
        } else if (vol == null) {
            currentVolTitle = null
            currentVolKey = -1
        }
        val rawTitle = ch.title.trim()
        val displayTitle = if (vol != null && rawTitle.startsWith("$vol · ")) {
            rawTitle.removePrefix("$vol · ").trim().ifBlank { rawTitle }
        } else {
            rawTitle
        }
        rows.add(
            ReaderTocDisplayRow(
                key = idx,
                title = displayTitle.ifBlank { "第 ${idx + 1} 章" },
                depth = if (currentVolKey != -1) 1 else 0,
                isParent = false,
                chapterIdx = idx,
                parentKey = currentVolKey,
            ),
        )
    }
    return rows
}

internal fun buildReaderTocTreeIndex(chapters: List<com.squartor.reader.model.ReaderChapter>): ReaderTocTreeIndex {
    val n = chapters.size
    val parentIndex = IntArray(n) { -1 }
    val hasChildren = BooleanArray(n)
    val stack = IntArray(n)
    var top = 0
    for (i in 0 until n) {
        val d = chapters[i].tocDepth.coerceAtLeast(0)
        while (top > 0 && chapters[stack[top - 1]].tocDepth.coerceAtLeast(0) >= d) {
            top--
        }
        if (top > 0) {
            val parent = stack[top - 1]
            parentIndex[i] = parent
            hasChildren[parent] = true
        }
        stack[top++] = i
    }
    return ReaderTocTreeIndex(parentIndex = parentIndex, hasChildren = hasChildren)
}

internal enum class TocAnnotationFilter(val label: String) {
    All("全部"),
    Bookmarks("书签"),
    Highlights("划线"),
    Notes("想法"),
}

internal fun resolveTocAnnotationFilterSlideDirection(
    initialOrdinal: Int,
    targetOrdinal: Int,
): Int = if (targetOrdinal >= initialOrdinal) 1 else -1

internal sealed interface UnifiedAnnotationItem {
    val key: String
    val createdAtMillis: Long

    data class BookmarkItem(val bookmark: BookBookmark) : UnifiedAnnotationItem {
        override val key: String = "bm_${bookmark.id}"
        override val createdAtMillis: Long = bookmark.createdAtMillis
    }

    data class HighlightItem(val annotation: ReaderAnnotation) : UnifiedAnnotationItem {
        override val key: String = "ann_${annotation.id}"
        override val createdAtMillis: Long = annotation.updatedAtMillis
    }
}

internal fun buildUnifiedAnnotationItems(
    bookmarks: List<BookBookmark>,
    annotations: List<ReaderAnnotation>,
    filter: TocAnnotationFilter,
    colorFilterArgb: Int?,
): List<UnifiedAnnotationItem> {
    val out = ArrayList<UnifiedAnnotationItem>(bookmarks.size + annotations.size)
    val effectiveColorFilter = if (filter == TocAnnotationFilter.Bookmarks) null else colorFilterArgb
    val includeBookmarks = effectiveColorFilter == null &&
        (filter == TocAnnotationFilter.All || filter == TocAnnotationFilter.Bookmarks)
    if (includeBookmarks) {
        bookmarks.forEach { out.add(UnifiedAnnotationItem.BookmarkItem(it)) }
    }
    val includeAnnotations = filter != TocAnnotationFilter.Bookmarks
    if (includeAnnotations) {
        annotations.forEach { ann ->
            val matchesType = when (filter) {
                TocAnnotationFilter.All, TocAnnotationFilter.Highlights -> true
                TocAnnotationFilter.Notes -> !ann.noteText.isNullOrBlank()
                TocAnnotationFilter.Bookmarks -> false
            }
            val matchesColor = effectiveColorFilter == null || ann.colorArgb == effectiveColorFilter
            if (matchesType && matchesColor) {
                out.add(UnifiedAnnotationItem.HighlightItem(ann))
            }
        }
    }
    out.sortByDescending { it.createdAtMillis }
    return out
}

@Composable
internal fun ReaderTocFloatingPanel(
    book: BookEntry,
    currentChapterIndex: Int,
    showBookmarks: Boolean,
    isInteractive: Boolean = true,
    onToggleBookmarks: (Boolean) -> Unit,
    palette: AppPalette,
    glass: ReaderGlassColors,
    onClosePanel: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onSelectBookmark: (BookBookmark) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onRenameBookmark: ((BookBookmark, String?) -> Unit)? = null,
    annotations: List<ReaderAnnotation> = emptyList(),
    colorSemantics: Map<Int, String> = emptyMap(),
    onSelectAnnotation: ((ReaderAnnotation) -> Unit)? = null,
    onDeleteAnnotation: ((String) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onExportMarkdown: (() -> Unit)? = null,
    isMangaMode: Boolean = false,
    bookImages: List<BookImageItem> = emptyList(),
    resolveChapterThumbSrc: (suspend (Int) -> String?)? = null,
) {
    val listState = rememberLazyListState()
    val mangaGridState = rememberLazyGridState()
    val bookmarksListState = rememberLazyListState()
    val isWebComicChapters = book.format == BookFormat.webComic
    var webComicReverseOrder by remember(book.id) { mutableStateOf(false) }
    val isMangaGridActive = isMangaMode &&
        !showBookmarks &&
        !isWebComicChapters &&
        book.chapters.isNotEmpty()
    val bookImageByChapter = remember(bookImages) {
        val map = HashMap<Int, String>(bookImages.size)
        for (item in bookImages) {
            if (!map.containsKey(item.chapterIndex) && item.imageSrc.isNotBlank()) {
                map[item.chapterIndex] = item.imageSrc
            }
        }
        map
    }
    val bookImagesByChapter = remember(bookImages) {
        val map = HashMap<Int, MutableList<String>>(bookImages.size)
        for (item in bookImages) {
            if (item.imageSrc.isNotBlank()) {
                map.getOrPut(item.chapterIndex) { ArrayList(2) }.add(item.imageSrc)
            }
        }
        map
    }
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tree = remember(book.chapters) { buildReaderTocTreeIndex(book.chapters) }
    val useWebNovelVolumeGroups = remember(book.format, book.chapters) {
        book.format == BookFormat.webNovel && book.chapters.any { !it.anchor.isNullOrBlank() }
    }
    val allTocRows = remember(book.chapters, tree, useWebNovelVolumeGroups) {
        if (useWebNovelVolumeGroups) {
            buildWebNovelVolumeGroupedRows(book.chapters)
        } else {
            book.chapters.mapIndexed { idx, ch ->
                ReaderTocDisplayRow(
                    key = idx,
                    title = ch.title,
                    depth = ch.tocDepth.coerceIn(0, 4),
                    isParent = tree.hasChildren[idx],
                    chapterIdx = idx,
                    parentKey = tree.parentIndex[idx],
                )
            }
        }
    }
    val parentKeyByChapterKey = remember(allTocRows) {
        HashMap<Int, Int>(allTocRows.size).apply {
            for (r in allTocRows) {
                if (r.parentKey != -1) put(r.key, r.parentKey)
            }
        }
    }
    val parentKeysSet = remember(allTocRows) {
        allTocRows.filter { it.isParent }.mapTo(HashSet()) { it.key }
    }

    fun resolveLeafHighlightIndex(chapterIdx: Int): Int {
        if (chapterIdx !in book.chapters.indices) return -1
        if (useWebNovelVolumeGroups || !tree.hasChildren[chapterIdx]) return chapterIdx
        val parentDepth = book.chapters[chapterIdx].tocDepth.coerceAtLeast(0)
        for (i in (chapterIdx + 1) until book.chapters.size) {
            val d = book.chapters[i].tocDepth.coerceAtLeast(0)
            if (d <= parentDepth) break
            if (!tree.hasChildren[i]) return i
        }
        return -1
    }

    val initialHighlightedChapter = remember(book.id, currentChapterIndex, tree, useWebNovelVolumeGroups) {
        resolveLeafHighlightIndex(currentChapterIndex)
    }
    var pendingChapterIndex by remember(book.id, currentChapterIndex, initialHighlightedChapter) {
        mutableIntStateOf(initialHighlightedChapter)
    }
    var chapterJumpJob by remember { mutableStateOf<Job?>(null) }
    val indicatorSlideDeltaY = remember { Animatable(0f) }

    fun activeAncestorsFor(chapterIdx: Int): Set<Int> {
        if (chapterIdx !in book.chapters.indices) return emptySet()
        val ancestors = HashSet<Int>(8)
        var cursor = if (chapterIdx in parentKeysSet) chapterIdx else (parentKeyByChapterKey[chapterIdx] ?: -1)
        while (cursor != -1) {
            if (cursor in parentKeysSet) {
                ancestors.add(cursor)
            }
            cursor = parentKeyByChapterKey[cursor] ?: -1
        }
        return ancestors
    }

    val initiallyExpandedParentKeys = remember(book.id, book.chapters.size, useWebNovelVolumeGroups) {
        buildSet {
            addAll(activeAncestorsFor(currentChapterIndex))
            if (initialHighlightedChapter >= 0) {
                addAll(activeAncestorsFor(initialHighlightedChapter))
            }
        }
    }
    val expandedParents = remember(book.id, book.chapters.size, useWebNovelVolumeGroups) {
        mutableStateMapOf<Int, Boolean>().apply {
            initiallyExpandedParentKeys.forEach { this[it] = true }
        }
    }
    val curtainVisibleStates = remember(book.id, book.chapters.size, useWebNovelVolumeGroups) {
        HashMap<Int, MutableTransitionState<Boolean>>().apply {
            initiallyExpandedParentKeys.forEach { this[it] = MutableTransitionState(true) }
        }
    }
    var lastAutoExpandedChapter by remember(book.id, book.chapters.size) {
        mutableIntStateOf(currentChapterIndex)
    }

    val tocCurtainLimit = 24
    val tocTopLevelBlocks = remember(allTocRows) {
        val blocks = ArrayList<Pair<ReaderTocDisplayRow, List<ReaderTocDisplayRow>>>()
        var i = 0
        while (i < allTocRows.size) {
            val row = allTocRows[i]
            if (row.isParent && row.depth == 0) {
                val descendants = ArrayList<ReaderTocDisplayRow>()
                var j = i + 1
                while (j < allTocRows.size && allTocRows[j].depth > 0) {
                    descendants.add(allTocRows[j])
                    j++
                }
                blocks.add(row to descendants)
                i = j
            } else {
                blocks.add(row to emptyList())
                i++
            }
        }
        blocks
    }

    fun visibleDescendantsOf(descendants: List<ReaderTocDisplayRow>): List<ReaderTocDisplayRow> {
        if (descendants.isEmpty()) return emptyList()
        if (descendants.none { it.isParent }) return descendants
        val out = ArrayList<ReaderTocDisplayRow>(descendants.size)
        var collapsedDepth = Int.MAX_VALUE
        for (child in descendants) {
            val d = child.depth.coerceAtLeast(1)
            if (d > collapsedDepth) continue
            collapsedDepth = Int.MAX_VALUE
            out.add(child)
            if (child.isParent && expandedParents[child.key] != true) {
                collapsedDepth = d
            }
        }
        return out
    }

    val lazyTocItemCount by remember(tocTopLevelBlocks) {
        derivedStateOf {
            var count = 0
            for ((header, descendants) in tocTopLevelBlocks) {
                count += 1
                if (header.isParent && descendants.isNotEmpty()) {
                    val isExp = expandedParents[header.key] == true
                    val curtainState = curtainVisibleStates[header.key]
                    val curtainSettledOpen = curtainState != null && curtainState.currentState && curtainState.isIdle
                    if (isExp && curtainSettledOpen) {
                        val visDesc = visibleDescendantsOf(descendants)
                        if (visDesc.size > tocCurtainLimit) {
                            count += (visDesc.size - tocCurtainLimit)
                        }
                    }
                }
            }
            count
        }
    }

    LaunchedEffect(isInteractive, currentChapterIndex, showBookmarks, tree, useWebNovelVolumeGroups, isMangaGridActive, isWebComicChapters) {
        if (lastAutoExpandedChapter != currentChapterIndex) {
            lastAutoExpandedChapter = currentChapterIndex
            expandedParents.clear()
            curtainVisibleStates.clear()
            val ancestors = activeAncestorsFor(currentChapterIndex)
            ancestors.forEach {
                expandedParents[it] = true
                curtainVisibleStates[it] = MutableTransitionState(true)
            }
        }
        if (isWebComicChapters && !showBookmarks) {
            // Scroll focus is owned by ReaderWebComicChaptersDirectoryBody
        } else if (isMangaGridActive && currentChapterIndex in book.chapters.indices) {
            mangaGridState.scrollToItem((currentChapterIndex - 2).coerceAtLeast(0))
        } else if (!showBookmarks && currentChapterIndex in book.chapters.indices) {
            val rowPitchPx = with(density) { 48.dp.roundToPx() }
            var lazyIdx = 0
            var foundIdx = -1
            var foundOffsetPx = 0
            for ((header, descendants) in tocTopLevelBlocks) {
                val blockItemIdx = lazyIdx++
                if (!header.isParent && header.chapterIdx == currentChapterIndex) {
                    foundIdx = (blockItemIdx - 2).coerceAtLeast(0)
                    break
                }
                if (header.isParent && descendants.isNotEmpty()) {
                    val isExp = expandedParents[header.key] == true
                    val visDesc = if (isExp) visibleDescendantsOf(descendants) else emptyList()
                    if (isExp) {
                        val posInCurtain = visDesc.take(tocCurtainLimit).indexOfFirst { !it.isParent && it.chapterIdx == currentChapterIndex }
                        if (posInCurtain >= 0) {
                            foundIdx = blockItemIdx
                            foundOffsetPx = ((posInCurtain + 1 - 2).coerceAtLeast(0)) * rowPitchPx
                            break
                        }
                        if (visDesc.size > tocCurtainLimit) {
                            val tail = visDesc.drop(tocCurtainLimit)
                            val posInTail = tail.indexOfFirst { !it.isParent && it.chapterIdx == currentChapterIndex }
                            if (posInTail >= 0) {
                                foundIdx = (lazyIdx + posInTail - 2).coerceAtLeast(blockItemIdx)
                                break
                            }
                            lazyIdx += tail.size
                        }
                    }
                }
            }
            if (foundIdx >= 0) {
                listState.scrollToItem(foundIdx, foundOffsetPx)
            }
        }
    }

    val selectedAccent = remember(palette.primary, glass.dark) {
        resolveReaderCrispAccent(palette, glass.dark)
    }
    val isImageOnlyBook = isMangaMode || LocalReaderFixedPageMode.current
    val totalAnnotationsCount = book.bookmarks.size + annotations.size
    var activeAnnotationFilter by remember(book.id) { mutableStateOf(TocAnnotationFilter.All) }
    val effectiveAnnotationFilter = if (isImageOnlyBook) TocAnnotationFilter.Bookmarks else activeAnnotationFilter
    var activeColorFilterArgb by remember(book.id) { mutableStateOf<Int?>(null) }
    val annotationFilterListStates = remember(book.id) {
        TocAnnotationFilter.entries.associateWith { LazyListState() }
    }
    val activeBookmarksListState = annotationFilterListStates[effectiveAnnotationFilter] ?: bookmarksListState

    val mangaGridScrollVeil = Modifier.scrollEdgeVeil(
        spec = ScrollEdgeTokens.TocSheet,
        topFadeEndOverride = 64.dp,
        enableTop = mangaGridState.canScrollBackward,
        enableBottom = mangaGridState.canScrollForward,
        enabled = isMangaGridActive,
    )

    val filteredUnifiedItems = remember(book.bookmarks, annotations, effectiveAnnotationFilter, activeColorFilterArgb) {
        buildUnifiedAnnotationItems(
            bookmarks = book.bookmarks,
            annotations = annotations,
            filter = effectiveAnnotationFilter,
            colorFilterArgb = activeColorFilterArgb,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp)),
    ) {
        // 1. Bounded Content Stage with smooth directional slide + fade between 目录 and 标注.
        // Local manga thumbnail grid runs full-bleed BEHIND the floating header (1:1 unified with
        // ReaderImagesGallerySheet / ReaderWebComicPageGridSheet) so top edge fade dissolves behind
        // `[目录 | 标注]` instead of darkening the top of cards 1 & 2 below the header.
        AnimatedContent(
            targetState = showBookmarks,
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { w -> dir * (w / 5) } +
                    fadeIn(tween(200, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { w -> -dir * (w / 6) } +
                            fadeOut(tween(140, easing = FastOutSlowInEasing)),
                    )
                    .using(SizeTransform(clip = true))
            },
            label = "tocPanelRootTabSlide",
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) { targetShowBookmarks ->
            val targetIsWebComicChapters = isWebComicChapters && !targetShowBookmarks
            val targetIsMangaGridActive = isMangaMode &&
                !targetShowBookmarks &&
                !isWebComicChapters &&
                book.chapters.isNotEmpty()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (targetIsMangaGridActive || targetIsWebComicChapters) {
                            Modifier
                        } else {
                            Modifier.padding(top = 59.dp)
                        },
                    ),
            ) {
            if (targetShowBookmarks) {
            val context = LocalContext.current
            val readingStyle = LocalReadingStyle.current
            val bookExcerptFontFamily = remember(context, readingStyle.fontPath, readingStyle.fontWeightValue) {
                runCatching {
                    val tf = NativeStaticLayoutPager.resolveTypeface(
                        context,
                        readingStyle.fontPath,
                        readingStyle.fontWeightValue,
                    )
                    FontFamily(tf)
                }.getOrDefault(FontFamily.Default)
            }
            var revealedItemKey by remember { mutableStateOf<String?>(null) }
            var renamingBookmarkId by remember { mutableStateOf<String?>(null) }

            val isSecondaryTabEmpty = if (isImageOnlyBook) book.bookmarks.isEmpty() else totalAnnotationsCount == 0
            AnimatedContent(
                targetState = isSecondaryTabEmpty,
                transitionSpec = {
                    fadeIn(tween(220, delayMillis = 30, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(150, easing = FastOutSlowInEasing)))
                },
                label = "tocSecondaryEmptyTransition",
                modifier = Modifier.fillMaxSize(),
            ) { emptyNow ->
            if (emptyNow) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = SquartorIcons.BookmarkAdd,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isImageOnlyBook) {
                                "点右上角书签，即可添加当前页书签"
                            } else {
                                "点右上角书签或长按正文划词，即可留下标注"
                            },
                            color = glass.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!isImageOnlyBook) {
                    // Option A: Single flat borderless filter row (inline text tabs + right-aligned highlight color dots)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    ) {
                        TocAnnotationFilterTextTabs(
                            selectedFilter = activeAnnotationFilter,
                            onSelectFilter = { filter ->
                                if (activeAnnotationFilter != filter) {
                                    revealedItemKey = null
                                    renamingBookmarkId = null
                                    activeAnnotationFilter = filter
                                    if (filter == TocAnnotationFilter.Bookmarks) {
                                        activeColorFilterArgb = null
                                    }
                                }
                            },
                            glass = glass,
                            enabled = isInteractive,
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        AnimatedVisibility(
                            visible = annotations.isNotEmpty() && activeAnnotationFilter != TocAnnotationFilter.Bookmarks,
                            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.86f, animationSpec = tween(180, easing = FastOutSlowInEasing)),
                            exit = fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.86f, animationSpec = tween(130, easing = FastOutSlowInEasing)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 2.dp),
                            ) {
                                SquartorHighlightPalette.forEach { swatch ->
                                    val active = activeColorFilterArgb == swatch.argb
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color(swatch.argb).copy(
                                                    alpha = if (activeColorFilterArgb == null || active) 1f else 0.34f,
                                                ),
                                            )
                                            .clickable(enabled = isInteractive) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                activeColorFilterArgb = if (active) null else swatch.argb
                                            },
                                    ) {
                                        if (active) {
                                            Icon(
                                                imageVector = SquartorIcons.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(9.5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }

                    // Direction-aware sliding stage across filter tabs with rock-solid vertical baseline
                    AnimatedContent(
                        targetState = effectiveAnnotationFilter,
                        transitionSpec = {
                            val dir = resolveTocAnnotationFilterSlideDirection(
                                initialOrdinal = initialState.ordinal,
                                targetOrdinal = targetState.ordinal,
                            )
                            val enterDur = 210
                            val exitDur = 160
                            (slideInHorizontally(tween(enterDur, easing = FastOutSlowInEasing)) { w ->
                                dir * (w / 4)
                            } + fadeIn(tween(enterDur, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    slideOutHorizontally(tween(exitDur, easing = FastOutSlowInEasing)) { w ->
                                        -dir * (w / 4)
                                    } + fadeOut(tween(exitDur, easing = FastOutSlowInEasing)),
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "tocAnnotationFilterSlide",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) { targetFilter ->
                        val pageItems = remember(book.bookmarks, annotations, targetFilter, activeColorFilterArgb) {
                            buildUnifiedAnnotationItems(
                                bookmarks = book.bookmarks,
                                annotations = annotations,
                                filter = targetFilter,
                                colorFilterArgb = activeColorFilterArgb,
                            )
                        }
                        val pageListState = annotationFilterListStates[targetFilter] ?: bookmarksListState
                        val pageScrollVeil = Modifier.scrollEdgeVeil(
                            spec = ScrollEdgeTokens.Footnote,
                            enableTop = pageListState.canScrollBackward,
                            enableBottom = pageListState.canScrollForward,
                            enabled = true,
                        )

                        Column(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = pageItems.isEmpty(),
                                transitionSpec = {
                                    fadeIn(tween(200, easing = FastOutSlowInEasing))
                                        .togetherWith(fadeOut(tween(140, easing = FastOutSlowInEasing)))
                                },
                                label = "tocFilterPageEmptyTransition",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) { pageEmpty ->
                            if (pageEmpty) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (isImageOnlyBook) "暂无书签" else "当前筛选下暂无标注",
                                        color = glass.muted,
                                        fontSize = 13.sp,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = pageListState,
                                    flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                                    userScrollEnabled = isInteractive,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = 12.dp)
                                        .then(pageScrollVeil),
                                    contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 2.dp, bottom = 4.dp),
                                ) {
                                itemsIndexed(pageItems, key = { _, item -> item.key }) { _, item ->
                                    Box(
                                        modifier = Modifier.animateItem(
                                            placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                        ),
                                    ) {
                                    when (item) {
                                        is UnifiedAnnotationItem.BookmarkItem -> {
                                            val bm = item.bookmark
                                            val chTitle = book.chapters.getOrNull(bm.chapterIndex)?.title
                                                ?: "第 ${bm.chapterIndex + 1} 章"
                                            val knownThumbSrc = if (isMangaMode) {
                                                bookImagesByChapter[bm.chapterIndex]?.getOrNull(bm.page)
                                                    ?: bookImageByChapter[bm.chapterIndex]
                                            } else {
                                                null
                                            }
                                            SwipeableBookmarkRow(
                                                bookmark = bm,
                                                chapterTitle = chTitle,
                                                totalChapters = book.chapters.size,
                                                isMangaMode = isMangaMode,
                                                mangaThumbKnownSrc = knownThumbSrc,
                                                resolveMangaThumbSrc = resolveChapterThumbSrc,
                                                bookFontFamily = bookExcerptFontFamily,
                                                selectedAccent = selectedAccent,
                                                glass = glass,
                                                isInteractive = isInteractive,
                                                isRevealed = revealedItemKey == item.key,
                                                isRenaming = renamingBookmarkId == bm.id,
                                                canRename = onRenameBookmark != null,
                                                onRevealChanged = { open ->
                                                    revealedItemKey = if (open) item.key else if (revealedItemKey == item.key) null else revealedItemKey
                                                },
                                                onStartRename = {
                                                    revealedItemKey = null
                                                    renamingBookmarkId = bm.id
                                                },
                                                onCommitRename = { newTitle ->
                                                    renamingBookmarkId = null
                                                    onRenameBookmark?.invoke(bm, newTitle)
                                                },
                                                onCancelRename = {
                                                    if (renamingBookmarkId == bm.id) renamingBookmarkId = null
                                                },
                                                onSelect = {
                                                    if (revealedItemKey != null) {
                                                        revealedItemKey = null
                                                    } else {
                                                        onSelectBookmark(bm)
                                                    }
                                                },
                                                onDelete = {
                                                    revealedItemKey = null
                                                    if (renamingBookmarkId == bm.id) renamingBookmarkId = null
                                                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                                                    onRemoveBookmark(bm.id)
                                                },
                                            )
                                        }

                                        is UnifiedAnnotationItem.HighlightItem -> {
                                            val ann = item.annotation
                                            val chTitle = book.chapters.getOrNull(ann.chapterIndex)?.title
                                                ?: "第 ${ann.chapterIndex + 1} 章"
                                            SwipeableAnnotationRow(
                                                annotation = ann,
                                                chapterTitle = chTitle,
                                                semanticLabel = if (ann.noteText.isNullOrBlank()) "划线" else "想法",
                                                bookFontFamily = bookExcerptFontFamily,
                                                glass = glass,
                                                isInteractive = isInteractive,
                                                isRevealed = revealedItemKey == item.key,
                                                onRevealChanged = { open ->
                                                    revealedItemKey = if (open) item.key else if (revealedItemKey == item.key) null else revealedItemKey
                                                },
                                                onSelect = {
                                                    if (revealedItemKey != null) {
                                                        revealedItemKey = null
                                                    } else {
                                                        onSelectAnnotation?.invoke(ann)
                                                    }
                                                },
                                                onDelete = {
                                                    revealedItemKey = null
                                                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                                                    onDeleteAnnotation?.invoke(ann.id)
                                                },
                                            )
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
            }
            }
            } else if (targetIsWebComicChapters) {
                ReaderWebComicChaptersDirectoryBody(
                    bookTitle = book.title,
                    chapters = book.chapters,
                    currentChapterIndex = currentChapterIndex,
                    reverseOrder = webComicReverseOrder,
                    isInteractive = isInteractive,
                    glass = glass,
                    accent = selectedAccent,
                    onSelectChapter = onSelectChapter,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (targetIsMangaGridActive) {
                // 2-column manga thumbnail TOC grid: fast visual jump across local tankobon pages with active-page badge.
                val thumbPlaceholderBg = glass.solidCard
                val tileShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(mangaGridScrollVeil),
                ) {
                    val gridItemCount = book.chapters.size
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = mangaGridState,
                        flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                        userScrollEnabled = isInteractive,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 62.dp, bottom = 18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(count = gridItemCount, key = { it }) { idx ->
                            val selected = idx == currentChapterIndex
                            val knownSrc = bookImageByChapter[idx]
                            val resolvedSrc by produceState<String?>(initialValue = knownSrc, idx, knownSrc) {
                                if (knownSrc != null) {
                                    value = knownSrc
                                } else if (resolveChapterThumbSrc != null) {
                                    value = resolveChapterThumbSrc.invoke(idx)
                                }
                            }
                            val thumbBmp by produceState<ImageBitmap?>(
                                initialValue = resolvedSrc?.let { ReaderGalleryThumbCache.get(it) },
                                resolvedSrc,
                            ) {
                                val src = resolvedSrc ?: return@produceState
                                value = ReaderGalleryThumbCache.get(src) ?: ReaderGalleryThumbCache.load(src)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.69f)
                                    .clip(tileShape)
                                    .background(thumbPlaceholderBg)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                width = 2.dp,
                                                color = selectedAccent,
                                                shape = tileShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .glassPressable(
                                        onClick = { onSelectChapter(idx) },
                                    shape = tileShape,
                                    tier = GlassPressTier.Row,
                                    enabled = isInteractive,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                    contentDescription = "第 ${idx + 1} 页",
                                ),
                        ) {
                            val bmp = thumbBmp
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "第 ${idx + 1} 页",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = "${idx + 1}",
                                    color = glass.subtle,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (selected) {
                                            selectedAccent.copy(alpha = 0.92f)
                                        } else {
                                            Color.Black.copy(alpha = 0.56f)
                                        },
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Apple iOS 26 Apple Books continuous Inset Grouped TOC list over translucent Liquid Glass:
            // one unified borderless white/charcoal card across all volumes and chapters with inset hairlines,
            // full-bleed row selection/press feedback matching exact outer corners, and unified rounded curtain reveal.
            val insetCardRadius = 20.dp
            val cardFullShape = remember { RoundedCornerShape(insetCardRadius) }
            val cardTopShape = remember { RoundedCornerShape(topStart = insetCardRadius, topEnd = insetCardRadius) }
            val cardBottomShape = remember { RoundedCornerShape(bottomStart = insetCardRadius, bottomEnd = insetCardRadius) }

            @Composable
            fun ReaderTocEntryRow(
                row: ReaderTocDisplayRow,
                isFirstInCard: Boolean,
                isLastInCard: Boolean,
                showTopDivider: Boolean,
                drawOwnCardSurface: Boolean = true,
                modifier: Modifier = Modifier,
            ) {
                val depth = row.depth.coerceIn(0, 4)
                val indentDp = (depth * 14).dp
                val isParent = row.isParent
                val isExpanded = expandedParents[row.key] == true
                val selected = !isParent && row.chapterIdx == pendingChapterIndex
                val cardShape = when {
                    isFirstInCard && isLastInCard -> cardFullShape
                    isFirstInCard -> cardTopShape
                    isLastInCard -> cardBottomShape
                    else -> RectangleShape
                }
                val arrowRotation by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    animationSpec = com.squartor.reader.ui.glass.squartorDirectoryChevronSpring(),
                    label = "tocParentArrowRotation",
                )

                val containerModifier = if (drawOwnCardSurface) {
                    modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(glass.solidCard)
                } else {
                    modifier.fillMaxWidth()
                }

                Box(modifier = containerModifier) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .glassPressable(
                                onClick = {
                                    if (isParent) {
                                        val nextExpanded = !isExpanded
                                        val state = curtainVisibleStates.getOrPut(row.key) {
                                            MutableTransitionState(isExpanded)
                                        }
                                        state.targetState = nextExpanded
                                        expandedParents[row.key] = nextExpanded
                                    } else {
                                        val targetChapterIdx = row.chapterIdx
                                        chapterJumpJob?.cancel()
                                        pendingChapterIndex = targetChapterIdx
                                        chapterJumpJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            delay(60L)
                                            onSelectChapter(targetChapterIdx)
                                        }
                                    }
                                },
                                shape = RectangleShape,
                                tier = GlassPressTier.Row,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                scaleOnPress = false,
                                contentDescription = if (isParent) {
                                    if (isExpanded) "折叠 ${row.title}" else "展开 ${row.title}"
                                } else {
                                    null
                                },
                            )
                            .padding(start = indentDp + if (isParent) 10.dp else 14.dp, end = 16.dp),
                    ) {
                        if (isParent) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(width = 28.dp, height = 42.dp),
                            ) {
                                Icon(
                                    imageVector = SquartorIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = if (isExpanded) selectedAccent else glass.muted,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .graphicsLayer {
                                            rotationZ = arrowRotation
                                        },
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.width(24.dp),
                            ) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(selectedAccent),
                                    )
                                } else {
                                    Text(
                                        text = "${row.chapterIdx + 1}",
                                        color = glass.subtle,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        var chapterTitleOverflow by remember(row.title) { mutableStateOf(false) }
                        Text(
                            text = row.title,
                            color = if (selected) glass.text else glass.text.copy(alpha = 0.88f),
                            fontSize = if (isParent && depth == 0) 14.5.sp else 14.sp,
                            fontWeight = when {
                                selected -> FontWeight.SemiBold
                                isParent && depth == 0 -> FontWeight.SemiBold
                                isParent -> FontWeight.Medium
                                else -> FontWeight.Normal
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            onTextLayout = { chapterTitleOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                            modifier = Modifier
                                .weight(1f)
                                .readerRightEdgeFadeMask(enabled = chapterTitleOverflow, fadeWidthDp = 18.dp),
                        )

                        if (selected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = SquartorIcons.Check,
                                contentDescription = "当前章节",
                                tint = selectedAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (showTopDivider) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(start = indentDp + if (isParent) 16.dp else 44.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(glass.solidHairline),
                        )
                    }
                }
            }

            // Bounded 20.dp rounded-card viewport below the pinned header: keeps both top and bottom
            // card corners razor-clean at every scroll position with zero header bleed or foggy bottom smear.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 18.dp, bottom = 14.dp)
                    .clip(cardFullShape),
            ) {
                val totalBlocks = tocTopLevelBlocks.size
                val curtainEnter = remember {
                    expandVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        expandFrom = Alignment.Top,
                    )
                }
                val curtainExit = remember {
                    shrinkVertically(
                        animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                        shrinkTowards = Alignment.Top,
                    )
                }
                LazyColumn(
                    state = listState,
                    flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                    userScrollEnabled = isInteractive,
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    tocTopLevelBlocks.forEachIndexed { blockIdx, (header, descendants) ->
                        val isFirstBlock = blockIdx == 0
                        val isLastBlock = blockIdx == totalBlocks - 1
                        val isParentBlock = header.isParent && descendants.isNotEmpty()

                        if (!isParentBlock) {
                            item(key = header.key) {
                                ReaderTocEntryRow(
                                    row = header,
                                    isFirstInCard = isFirstBlock,
                                    isLastInCard = isLastBlock,
                                    showTopDivider = blockIdx > 0,
                                    drawOwnCardSurface = true,
                                )
                            }
                        } else {
                            val isGroupExpanded = expandedParents[header.key] == true
                            val curtainState = curtainVisibleStates.getOrPut(header.key) {
                                MutableTransitionState(header.key in initiallyExpandedParentKeys)
                            }
                            if (curtainState.targetState != isGroupExpanded) {
                                curtainState.targetState = isGroupExpanded
                            }
                            val curtainActive = isGroupExpanded || curtainState.currentState || curtainState.targetState
                            val visibleDesc = if (curtainActive) visibleDescendantsOf(descendants) else emptyList()
                            val curtainChildren = visibleDesc.take(tocCurtainLimit)
                            val tailChildren = if (visibleDesc.size > tocCurtainLimit) {
                                visibleDesc.drop(tocCurtainLimit)
                            } else {
                                emptyList()
                            }
                            // Only append tailChildren after the 24-row curtain (~1152dp, well past viewport)
                            // settles open, eliminating Frame-0 tail pop-in and preserving rounded bottom corners.
                            val showTail = isGroupExpanded &&
                                tailChildren.isNotEmpty() &&
                                curtainState.currentState &&
                                curtainState.isIdle
                            val blockHasRoundedBottom = isLastBlock && !showTail
                            val blockShape = when {
                                isFirstBlock && blockHasRoundedBottom -> cardFullShape
                                isFirstBlock -> cardTopShape
                                blockHasRoundedBottom -> cardBottomShape
                                else -> RectangleShape
                            }

                            item(key = "toc_block_${header.key}") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(blockShape)
                                        .background(glass.solidCard),
                                ) {
                                    ReaderTocEntryRow(
                                        row = header,
                                        isFirstInCard = false,
                                        isLastInCard = false,
                                        showTopDivider = blockIdx > 0,
                                        drawOwnCardSurface = false,
                                    )
                                    AnimatedVisibility(
                                        visibleState = curtainState,
                                        enter = curtainEnter,
                                        exit = curtainExit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clipToBounds(),
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(0.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            curtainChildren.forEach { childRow ->
                                                ReaderTocEntryRow(
                                                    row = childRow,
                                                    isFirstInCard = false,
                                                    isLastInCard = false,
                                                    showTopDivider = true,
                                                    drawOwnCardSurface = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (showTail) {
                                itemsIndexed(
                                    items = tailChildren,
                                    key = { _, child -> child.key },
                                ) { tIdx, childRow ->
                                    ReaderTocEntryRow(
                                        row = childRow,
                                        isFirstInCard = false,
                                        isLastInCard = isLastBlock && tIdx == tailChildren.lastIndex,
                                        showTopDivider = true,
                                        drawOwnCardSurface = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Draggable right-edge fast scrollbar thumb (#11a)
        if (targetIsMangaGridActive) {
            ReaderPanelGridFastScrollbar(
                gridState = mangaGridState,
                totalCount = book.chapters.size,
                columns = 2,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 62.dp, bottom = 18.dp, end = 3.dp),
            )
        } else if (!targetIsWebComicChapters) {
            ReaderPanelFastScrollbar(
                listState = if (targetShowBookmarks) activeBookmarksListState else listState,
                totalCount = if (targetShowBookmarks) filteredUnifiedItems.size else lazyTocItemCount,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = if (targetShowBookmarks) 40.dp else 8.dp, bottom = 22.dp, end = 3.dp),
            )
        }
        }
        }

        // 2. Floating Top Header overlaid at TopCenter (full-bleed grid fades smoothly behind it)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
            ) {
                val selectedTabIndex = if (showBookmarks) 1 else 0
                // Match L1-Inset solid card container (`glass.solidCard`) over Liquid Glass so `[目录 | 标注]`
                // aligns 1:1 with Settings segmented tracks and the right-hand solid `正序`/`×` orbs.
                val trackBg = glass.solidCard
                val activePillFill = glass.solidActiveThumb
                val selectedLabelColor = if (glass.dark) Color.White else Color(0xFF111114)
                val unselectedLabelColor = if (glass.dark) {
                    Color.White.copy(alpha = 0.56f)
                } else {
                    Color(0xFF111114).copy(alpha = 0.54f)
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .width(184.dp)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(trackBg)
                        .padding(3.dp),
                ) {
                    val segmentWidth = maxWidth / 2f
                    val indicatorOffset by animateDpAsState(
                        targetValue = segmentWidth * selectedTabIndex,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
                        label = "tocHeaderPillOffset",
                    )

                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(segmentWidth)
                            .fillMaxHeight()
                            .then(
                                if (!glass.dark) {
                                    Modifier.shadow(
                                        elevation = 1.5.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.08f),
                                        spotColor = Color.Black.copy(alpha = 0.12f),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clip(CircleShape)
                            .background(activePillFill),
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val secondaryTabLabel = if (isImageOnlyBook) "书签" else "标注"
                        listOf(false to "目录", true to secondaryTabLabel).forEach { (isBmTab, label) ->
                            val active = showBookmarks == isBmTab
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .glassPressable(
                                        onClick = {
                                            if (showBookmarks != isBmTab) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                onToggleBookmarks(isBmTab)
                                            }
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        enabled = isInteractive,
                                        haptic = null,
                                        isDarkSurface = glass.dark,
                                    ),
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) selectedLabelColor else unselectedLabelColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isWebComicChapters && !showBookmarks) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .glassPressable(
                                onClick = { webComicReverseOrder = !webComicReverseOrder },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .clip(CircleShape)
                            .background(glass.solidOrb)
                            .padding(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.SwapVert,
                            contentDescription = null,
                            tint = glass.text,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (webComicReverseOrder) "倒序" else "正序",
                            color = glass.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                val closeFill = glass.solidOrb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .glassPressable(
                            onClick = onClosePanel,
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            enabled = isInteractive,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = glass.dark,
                            contentDescription = "关闭",
                        )
                        .clip(CircleShape)
                        .background(closeFill),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = null,
                        tint = glass.text,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

