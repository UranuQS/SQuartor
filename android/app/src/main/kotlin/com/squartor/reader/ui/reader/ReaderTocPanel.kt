package com.squartor.reader.ui.reader

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class ReaderTocTreeIndex(
    val parentIndex: IntArray,
    val hasChildren: BooleanArray,
)

private data class ReaderTocDisplayRow(
    val key: Int,
    val title: String,
    val depth: Int,
    val isParent: Boolean,
    val chapterIdx: Int,
    val parentKey: Int,
)

private fun buildWebNovelVolumeGroupedRows(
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

private fun buildReaderTocTreeIndex(chapters: List<com.squartor.reader.model.ReaderChapter>): ReaderTocTreeIndex {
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

private enum class TocAnnotationFilter(val label: String) {
    All("全部"),
    Bookmarks("书签"),
    Highlights("划线"),
    Notes("想法"),
}

internal fun resolveTocAnnotationFilterSlideDirection(
    initialOrdinal: Int,
    targetOrdinal: Int,
): Int = if (targetOrdinal >= initialOrdinal) 1 else -1

private sealed interface UnifiedAnnotationItem {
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

private fun buildUnifiedAnnotationItems(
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
    onExportMarkdown: (() -> Unit)? = null,
    isMangaMode: Boolean = false,
    bookImages: List<BookImageItem> = emptyList(),
    resolveChapterThumbSrc: (suspend (Int) -> String?)? = null,
    currentChapterPageImageSrcs: List<String> = emptyList(),
    currentPageIndex: Int = 0,
    onSelectPageInCurrentChapter: ((Int) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val mangaGridState = rememberLazyGridState()
    val bookmarksListState = rememberLazyListState()
    val isWebComicPageGrid = book.format == com.squartor.reader.model.BookFormat.webComic &&
        isMangaMode &&
        !showBookmarks &&
        currentChapterPageImageSrcs.isNotEmpty() &&
        onSelectPageInCurrentChapter != null
    val isMangaGridActive = isMangaMode &&
        !showBookmarks &&
        (isWebComicPageGrid || (book.format != com.squartor.reader.model.BookFormat.webComic && book.chapters.isNotEmpty()))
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
    val everExpandedParents = remember(book.id, book.chapters.size, useWebNovelVolumeGroups) {
        mutableStateMapOf<Int, Boolean>().apply {
            initiallyExpandedParentKeys.forEach { this[it] = true }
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
                    val hasInteracted = isExp || everExpandedParents[header.key] == true
                    if (hasInteracted) count += 1
                    if (isExp) {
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

    LaunchedEffect(currentChapterIndex, currentPageIndex, showBookmarks, tree, useWebNovelVolumeGroups, isMangaGridActive, isWebComicPageGrid) {
        if (lastAutoExpandedChapter != currentChapterIndex) {
            lastAutoExpandedChapter = currentChapterIndex
            expandedParents.clear()
            val ancestors = activeAncestorsFor(currentChapterIndex)
            ancestors.forEach {
                expandedParents[it] = true
                everExpandedParents[it] = true
            }
        }
        if (isWebComicPageGrid && currentPageIndex in currentChapterPageImageSrcs.indices) {
            mangaGridState.scrollToItem((currentPageIndex - 2).coerceAtLeast(0))
        } else if (isMangaGridActive && currentChapterIndex in book.chapters.indices) {
            mangaGridState.scrollToItem((currentChapterIndex - 2).coerceAtLeast(0))
        } else if (!showBookmarks && currentChapterIndex in book.chapters.indices) {
            val rowPitchPx = with(density) { 49.dp.roundToPx() }
            var lazyIdx = 0
            var foundIdx = -1
            var foundOffsetPx = 0
            for ((header, descendants) in tocTopLevelBlocks) {
                val headerIdx = lazyIdx++
                if (!header.isParent && header.chapterIdx == currentChapterIndex) {
                    foundIdx = (headerIdx - 2).coerceAtLeast(0)
                    break
                }
                if (header.isParent && descendants.isNotEmpty()) {
                    val isExp = expandedParents[header.key] == true
                    val hasInteracted = isExp || everExpandedParents[header.key] == true
                    val visDesc = if (hasInteracted) visibleDescendantsOf(descendants) else emptyList()
                    if (hasInteracted) {
                        val curtainIdx = lazyIdx++
                        val posInCurtain = visDesc.take(tocCurtainLimit).indexOfFirst { !it.isParent && it.chapterIdx == currentChapterIndex }
                        if (posInCurtain >= 0) {
                            if (posInCurtain <= 2) {
                                foundIdx = headerIdx
                                foundOffsetPx = 0
                            } else {
                                foundIdx = curtainIdx
                                foundOffsetPx = (posInCurtain - 2) * rowPitchPx
                            }
                            break
                        }
                    }
                    if (isExp && visDesc.size > tocCurtainLimit) {
                        val tail = visDesc.drop(tocCurtainLimit)
                        val posInTail = tail.indexOfFirst { !it.isParent && it.chapterIdx == currentChapterIndex }
                        if (posInTail >= 0) {
                            foundIdx = (lazyIdx + posInTail - 2).coerceAtLeast(0)
                            break
                        }
                        lazyIdx += tail.size
                    }
                }
            }
            if (foundIdx >= 0) {
                listState.scrollToItem(foundIdx, foundOffsetPx)
            }
        }
    }

    val rowShape = RoundedCornerShape(12.dp)
    val selectedAccent = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.22f)
    } else {
        palette.accentText
    }
    val totalAnnotationsCount = book.bookmarks.size + annotations.size
    var activeAnnotationFilter by remember(book.id) { mutableStateOf(TocAnnotationFilter.All) }
    var activeColorFilterArgb by remember(book.id) { mutableStateOf<Int?>(null) }
    val annotationFilterListStates = remember(book.id) {
        TocAnnotationFilter.entries.associateWith { LazyListState() }
    }
    val activeBookmarksListState = annotationFilterListStates[activeAnnotationFilter] ?: bookmarksListState
    val tocPowerSave = LocalPowerSaveMode.current

    val activeScrollState = if (showBookmarks) activeBookmarksListState else listState
    val scrollFadeMaskModifier = Modifier.scrollEdgeVeil(
        spec = ScrollEdgeTokens.TocSheet,
        enableTop = if (isMangaGridActive) mangaGridState.canScrollBackward else activeScrollState.canScrollBackward,
        enableBottom = if (isMangaGridActive) mangaGridState.canScrollForward else activeScrollState.canScrollForward,
        enabled = true,
    )

    val filteredUnifiedItems = remember(book.bookmarks, annotations, activeAnnotationFilter, activeColorFilterArgb) {
        buildUnifiedAnnotationItems(
            bookmarks = book.bookmarks,
            annotations = annotations,
            filter = activeAnnotationFilter,
            colorFilterArgb = activeColorFilterArgb,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp)),
    ) {
        if (showBookmarks) {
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

            if (totalAnnotationsCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 14.dp, top = 60.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "点右上角书签或长按正文划词，即可留下标注",
                            color = glass.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            } else {
                // Direction-aware sliding stage: color-dot strip + list slide together per filter tab
                // so switching to "书签" never causes a vertical jump.
                AnimatedContent(
                    targetState = activeAnnotationFilter,
                    transitionSpec = {
                        val dir = resolveTocAnnotationFilterSlideDirection(
                            initialOrdinal = initialState.ordinal,
                            targetOrdinal = targetState.ordinal,
                        )
                        val enterDur = if (tocPowerSave) 90 else 210
                        val exitDur = if (tocPowerSave) 80 else 160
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
                        .fillMaxSize()
                        .padding(top = 92.dp),
                ) { targetFilter ->
                    val pageShowColorDots = annotations.isNotEmpty() && targetFilter != TocAnnotationFilter.Bookmarks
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
                        spec = ScrollEdgeTokens.TocSheet,
                        enableTop = pageListState.canScrollBackward,
                        enableBottom = pageListState.canScrollForward,
                        enabled = true,
                    )

                    Column(modifier = Modifier.fillMaxSize()) {
                        if (pageShowColorDots) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 8.dp),
                            ) {
                                SquartorHighlightPalette.forEach { swatch ->
                                    val active = activeColorFilterArgb == swatch.argb
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(19.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color(swatch.argb).copy(
                                                    alpha = if (activeColorFilterArgb == null || active) 1f else 0.36f,
                                                ),
                                            )
                                            .clickable(enabled = isInteractive) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                activeColorFilterArgb = if (active) null else swatch.argb
                                            },
                                    ) {
                                        if (active) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    }
                                }
                                if (activeColorFilterArgb != null) {
                                    Text(
                                        text = resolveSemanticLabel(activeColorFilterArgb!!, colorSemantics),
                                        color = glass.muted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }

                        if (pageItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "当前筛选下暂无标注",
                                    color = glass.muted,
                                    fontSize = 13.sp,
                                )
                            }
                        } else {
                            LazyColumn(
                                state = pageListState,
                                userScrollEnabled = isInteractive,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .then(pageScrollVeil),
                                contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
                            ) {
                                itemsIndexed(pageItems, key = { _, item -> item.key }) { _, item ->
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
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                                                    } else {
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    }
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
                                                semanticLabel = resolveSemanticLabel(ann.colorArgb, colorSemantics),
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
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                                                    } else {
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    }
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

                // Stationary borderless annotation filter pill + Export Markdown light button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 56.dp),
                ) {
                    TocAnnotationFilterSegmentedPill(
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
                        selectedAccent = selectedAccent,
                        palette = palette,
                        glass = glass,
                        enabled = isInteractive,
                        modifier = Modifier.weight(1f),
                    )

                    if (onExportMarkdown != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(glass.pill)
                                .glassPressable(
                                    onClick = onExportMarkdown,
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = isInteractive,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                    contentDescription = "导出 Markdown 书摘",
                                )
                                .padding(horizontal = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = glass.text,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "导出 MD",
                                color = glass.text,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        } else if (isMangaGridActive) {
            // 3-column manga thumbnail TOC grid: fast visual jump across tankobon pages with active-page badge.
            val thumbPlaceholderBg = if (glass.dark) {
                Color.White.copy(alpha = 0.07f)
            } else {
                Color.Black.copy(alpha = 0.055f)
            }
            val tileShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(scrollFadeMaskModifier),
            ) {
                val gridItemCount = if (isWebComicPageGrid) currentChapterPageImageSrcs.size else book.chapters.size
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = mangaGridState,
                    userScrollEnabled = isInteractive,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 66.dp, bottom = 24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(count = gridItemCount, key = { it }) { idx ->
                        val selected = if (isWebComicPageGrid) idx == currentPageIndex else idx == currentChapterIndex
                        val knownSrc = if (isWebComicPageGrid) {
                            currentChapterPageImageSrcs.getOrNull(idx)
                        } else {
                            bookImageByChapter[idx]
                        }
                        val resolvedSrc by produceState<String?>(initialValue = knownSrc, idx, knownSrc, isWebComicPageGrid) {
                            if (knownSrc != null) {
                                value = knownSrc
                            } else if (!isWebComicPageGrid && resolveChapterThumbSrc != null) {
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
                                .border(
                                    width = if (selected) 2.dp else 0.6.dp,
                                    color = if (selected) {
                                        selectedAccent
                                    } else if (glass.dark) {
                                        Color.White.copy(alpha = 0.12f)
                                    } else {
                                        Color.Black.copy(alpha = 0.08f)
                                    },
                                    shape = tileShape,
                                )
                                .glassPressable(
                                    onClick = {
                                        if (isWebComicPageGrid) {
                                            onSelectPageInCurrentChapter?.invoke(idx)
                                        } else {
                                            onSelectChapter(idx)
                                        }
                                    },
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
                                    style = TextStyle(fontFeatureSettings = "tnum"),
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
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Borderless collapsible nested TOC tree unified 1:1 with the Detail Page directory
            // spring curtain (`squartorDirectoryExpandEnter` / `Exit`) + virtualized mega-volume tail.
            @Composable
            fun ReaderTocEntryRow(
                row: ReaderTocDisplayRow,
                modifier: Modifier = Modifier,
            ) {
                val depth = row.depth.coerceIn(0, 4)
                val indentDp = (depth * 14).dp
                val isParent = row.isParent
                val isExpanded = expandedParents[row.key] == true
                val selected = !isParent && row.chapterIdx == pendingChapterIndex
                val rowBg by animateColorAsState(
                    targetValue = if (selected) {
                        selectedAccent.copy(alpha = if (glass.dark) 0.12f else 0.09f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 120),
                    label = "tocRowBg",
                )
                val activeBarProgress by animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = if (tocPowerSave) tween(0) else tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "tocActiveBarAlpha",
                )
                val arrowRotation by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    animationSpec = com.squartor.reader.ui.glass.squartorDirectoryChevronSpring(tocPowerSave),
                    label = "tocParentArrowRotation",
                )

                Box(modifier = modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = indentDp)
                            .height(46.dp)
                            .background(rowBg, rowShape)
                            .glassPressable(
                                onClick = {
                                    if (isParent) {
                                        val nextExpanded = !isExpanded
                                        if (nextExpanded) {
                                            everExpandedParents[row.key] = true
                                        }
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
                                shape = rowShape,
                                tier = GlassPressTier.Row,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = if (isParent) {
                                    if (isExpanded) "折叠 ${row.title}" else "展开 ${row.title}"
                                } else {
                                    null
                                },
                            )
                            .padding(start = if (isParent) 6.dp else 10.dp, end = 10.dp),
                    ) {
                        if (isParent) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(width = 30.dp, height = 46.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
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
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        var chapterTitleOverflow by remember(row.title) { mutableStateOf(false) }
                        Text(
                            text = row.title,
                            color = if (selected) selectedAccent else glass.text.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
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
                    }

                    if (!isParent && activeBarProgress > 0.01f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = indentDp + 2.dp)
                                .graphicsLayer {
                                    alpha = activeBarProgress
                                    scaleY = 0.72f + 0.28f * activeBarProgress
                                }
                                .size(width = 3.dp, height = 20.dp)
                                .clip(CircleShape)
                                .background(selectedAccent),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(scrollFadeMaskModifier),
            ) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = isInteractive,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 18.dp, top = 66.dp, bottom = 24.dp),
                ) {
                    tocTopLevelBlocks.forEach { (header, descendants) ->
                        item(key = header.key) {
                            ReaderTocEntryRow(row = header)
                        }
                        if (header.isParent && descendants.isNotEmpty()) {
                            val isGroupExpanded = expandedParents[header.key] == true
                            val hasInteracted = isGroupExpanded || everExpandedParents[header.key] == true
                            val visibleDesc = if (hasInteracted) visibleDescendantsOf(descendants) else emptyList()
                            val curtainChildren = visibleDesc.take(tocCurtainLimit)
                            val tailChildren = if (visibleDesc.size > tocCurtainLimit) {
                                visibleDesc.drop(tocCurtainLimit)
                            } else {
                                emptyList()
                            }
                            if (hasInteracted) {
                                item(key = "toc_curtain_${header.key}") {
                                    val wasInitiallyExpanded = remember(header.key, initiallyExpandedParentKeys) {
                                        header.key in initiallyExpandedParentKeys
                                    }
                                    val curtainVisibleState = remember(header.key, initiallyExpandedParentKeys) {
                                        MutableTransitionState(wasInitiallyExpanded)
                                    }
                                    curtainVisibleState.targetState = isGroupExpanded
                                    AnimatedVisibility(
                                        visibleState = curtainVisibleState,
                                        enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(tocPowerSave),
                                        exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(tocPowerSave),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clipToBounds(),
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            curtainChildren.forEach { childRow ->
                                                ReaderTocEntryRow(row = childRow)
                                            }
                                        }
                                    }
                                }
                            }
                            if (isGroupExpanded && tailChildren.isNotEmpty()) {
                                itemsIndexed(
                                    items = tailChildren,
                                    key = { _, child -> child.key },
                                ) { _, childRow ->
                                    ReaderTocEntryRow(
                                        row = childRow,
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = if (tocPowerSave) null else tween(200),
                                            fadeOutSpec = if (tocPowerSave) null else tween(160),
                                            placementSpec = null,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Draggable right-edge fast scrollbar thumb (#11a)
        if (isMangaGridActive) {
            ReaderPanelGridFastScrollbar(
                gridState = mangaGridState,
                totalCount = if (isWebComicPageGrid) currentChapterPageImageSrcs.size else book.chapters.size,
                columns = 2,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 66.dp, bottom = 24.dp),
            )
        } else {
            ReaderPanelFastScrollbar(
                listState = if (showBookmarks) activeBookmarksListState else listState,
                totalCount = if (showBookmarks) filteredUnifiedItems.size else lazyTocItemCount,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = if (showBookmarks) 96.dp else 60.dp, bottom = 16.dp, end = 3.dp),
            )
        }

        // Floating header (relies cleanly on ScrollChrome edge veil — no redundant double-mask scrim)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
            ) {
                val selectedTabIndex = if (showBookmarks) 1 else 0
                val trackBg = if (glass.dark) {
                    Color.White.copy(alpha = 0.12f)
                } else {
                    Color.Black.copy(alpha = 0.055f)
                }
                // Unified flat frosted iOS segmented pill matching Shelf filter bar (#13)
                val activePillFill = if (glass.dark) {
                    Color(0xFFF0F2FA).copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.90f)
                }
                val selectedLabelColor = if (glass.dark) {
                    lerpColor(palette.primarySoft, Color.White, 0.20f)
                } else {
                    palette.accentText
                }
                val unselectedLabelColor = if (glass.dark) Color(0xFFE6E8F2) else Color(0xFF44424A)

                BoxWithConstraints(
                    modifier = Modifier
                        .width(184.dp)
                        .height(38.dp)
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
                            .clip(CircleShape)
                            .background(activePillFill),
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(false to "目录", true to "标注 ($totalAnnotationsCount)").forEach { (isBmTab, label) ->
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
                                    )
                                    .vitroFingerSpotlight(
                                        shape = CircleShape,
                                        accentColor = palette.accentText,
                                        isDarkSurface = glass.dark,
                                        maxRadiusDp = 50.dp,
                                        intensity = 0.90f,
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

                val closeFill = if (glass.dark) {
                    Color.White.copy(alpha = 0.09f)
                } else {
                    Color.Black.copy(alpha = 0.06f)
                }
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
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 38.dp,
                            intensity = 0.95f,
                        )
                        .clip(CircleShape)
                        .background(closeFill),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = glass.text,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderPanelFastScrollbar(
    listState: LazyListState,
    totalCount: Int,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestTotalCount by rememberUpdatedState(totalCount)

    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val visibleInfo by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            val count = info.totalItemsCount
            val hasOverflow = count > 1 &&
                visible.isNotEmpty() &&
                (count > visible.size || listState.canScrollForward || listState.canScrollBackward)
            val avgItemH = if (visible.isNotEmpty()) {
                (visible.sumOf { it.size }.toFloat() / visible.size).coerceAtLeast(1f)
            } else {
                1f
            }
            val viewportH = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
            val visibleEst = (viewportH / avgItemH).coerceIn(1f, count.toFloat().coerceAtLeast(1f))
            val maxFirst = (count.toFloat() - visibleEst).coerceAtLeast(1f)
            val firstFrac = (listState.firstVisibleItemScrollOffset / avgItemH).coerceIn(0f, 1f)
            val rawProgress = when {
                !listState.canScrollBackward -> 0f
                !listState.canScrollForward -> 1f
                else -> ((listState.firstVisibleItemIndex + firstFrac) / maxFirst).coerceIn(0f, 1f)
            }
            Triple(hasOverflow, (visibleEst / count.coerceAtLeast(1)).coerceIn(0.06f, 0.45f), rawProgress)
        }
    }

    val (hasOverflow, thumbRatio, scrollProgress) = visibleInfo
    if (!hasOverflow || totalCount <= 1) return

    val activeFraction = if (isDragging) dragFraction else scrollProgress
    val isScrollingOrDragging = isDragging || listState.isScrollInProgress
    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "tocScrollbarWidth",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = when {
            isDragging -> 0.88f
            isScrollingOrDragging -> 0.68f
            else -> 0.36f
        },
        animationSpec = tween(durationMillis = if (isScrollingOrDragging) 90 else 280),
        label = "tocScrollbarAlpha",
    )

    val minThumbPx = with(density) { 36.dp.toPx() }
    val thumbHeightPx = if (trackHeightPx > 1f) {
        (trackHeightPx * thumbRatio).coerceIn(minThumbPx.coerceAtMost(trackHeightPx * 0.45f), trackHeightPx * 0.50f)
    } else {
        minThumbPx
    }
    val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
    val thumbOffsetPx = (activeFraction.coerceIn(0f, 1f) * travelPx).roundToInt()

    val accentThumbColor = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.25f)
    } else {
        palette.accentText
    }
    val thumbColor = if (isDragging) {
        accentThumbColor.copy(alpha = thumbAlpha)
    } else {
        glass.text.copy(alpha = thumbAlpha)
    }

    fun jumpToPointerY(pointerY: Float) {
        val count = latestTotalCount
        if (count <= 1 || trackHeightPx <= thumbHeightPx + 1f) return
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val frac = ((pointerY - thumbHeightPx * 0.5f) / usable).coerceIn(0f, 1f)
        dragFraction = frac
        val targetIdx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
        val bucketCount = minOf(count - 1, 36).coerceAtLeast(1)
        val bucket = (frac * bucketCount).roundToInt()
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scope.launch {
            listState.scrollToItem(targetIdx)
        }
    }

    Box(
        modifier = modifier
            .width(24.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(0f) }
            .pointerInput(listState) {
                detectTapGestures { offset ->
                    if (!latestEnabled) return@detectTapGestures
                    lastHapticBucket = -1
                    jumpToPointerY(offset.y)
                }
            }
            .pointerInput(listState) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (!latestEnabled) return@detectDragGestures
                        isDragging = true
                        lastHapticBucket = -1
                        jumpToPointerY(startOffset.y)
                    },
                    onDrag = { change, _ ->
                        if (!isDragging) return@detectDragGestures
                        change.consume()
                        jumpToPointerY(change.position.y)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 2.dp)
                .offset { IntOffset(x = 0, y = thumbOffsetPx) }
                .width(thumbWidthDp)
                .height(with(density) { thumbHeightPx.toDp() })
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
private fun ReaderPanelGridFastScrollbar(
    gridState: LazyGridState,
    totalCount: Int,
    columns: Int,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestTotalCount by rememberUpdatedState(totalCount)
    val safeCols = columns.coerceAtLeast(1)

    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragPageNumber by remember { mutableIntStateOf(1) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val visibleInfo by remember(gridState, safeCols) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val visible = info.visibleItemsInfo
            val count = info.totalItemsCount
            val totalRows = ((count + safeCols - 1) / safeCols).coerceAtLeast(1)
            val hasOverflow = count > safeCols &&
                visible.isNotEmpty() &&
                (count > visible.size || gridState.canScrollForward || gridState.canScrollBackward)
            val avgRowH = if (visible.isNotEmpty()) {
                (visible.sumOf { it.size.height }.toFloat() / visible.size + info.mainAxisItemSpacing).coerceAtLeast(1f)
            } else {
                1f
            }
            val viewportH = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
            val visibleRowsEst = (viewportH / avgRowH).coerceIn(1f, totalRows.toFloat())
            val maxFirstRow = (totalRows.toFloat() - visibleRowsEst).coerceAtLeast(1f)
            val firstVisibleRow = gridState.firstVisibleItemIndex / safeCols
            val firstRowFrac = (gridState.firstVisibleItemScrollOffset / avgRowH).coerceIn(0f, 1f)
            val rawProgress = when {
                !gridState.canScrollBackward -> 0f
                !gridState.canScrollForward -> 1f
                else -> ((firstVisibleRow + firstRowFrac) / maxFirstRow).coerceIn(0f, 1f)
            }
            Triple(hasOverflow, (visibleRowsEst / totalRows.toFloat()).coerceIn(0.06f, 0.45f), rawProgress)
        }
    }

    val (hasOverflow, thumbRatio, scrollProgress) = visibleInfo
    if (!hasOverflow || totalCount <= safeCols) return

    val activeFraction = if (isDragging) dragFraction else scrollProgress
    val isScrollingOrDragging = isDragging || gridState.isScrollInProgress
    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "mangaTocScrollbarWidth",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = when {
            isDragging -> 0.90f
            isScrollingOrDragging -> 0.72f
            else -> 0.40f
        },
        animationSpec = tween(durationMillis = if (isScrollingOrDragging) 90 else 280),
        label = "mangaTocScrollbarAlpha",
    )

    val minThumbPx = with(density) { 40.dp.toPx() }
    val thumbHeightPx = if (trackHeightPx > 1f) {
        (trackHeightPx * thumbRatio).coerceIn(minThumbPx.coerceAtMost(trackHeightPx * 0.45f), trackHeightPx * 0.50f)
    } else {
        minThumbPx
    }
    val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
    val thumbOffsetPx = (activeFraction.coerceIn(0f, 1f) * travelPx).roundToInt()

    val accentThumbColor = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.25f)
    } else {
        palette.accentText
    }
    val thumbColor = if (isDragging) {
        accentThumbColor.copy(alpha = thumbAlpha)
    } else {
        glass.text.copy(alpha = thumbAlpha)
    }

    fun jumpToPointerY(pointerY: Float) {
        val count = latestTotalCount
        if (count <= 1 || trackHeightPx <= thumbHeightPx + 1f) return
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val frac = ((pointerY - thumbHeightPx * 0.5f) / usable).coerceIn(0f, 1f)
        dragFraction = frac
        val totalRows = ((count + safeCols - 1) / safeCols).coerceAtLeast(1)
        val targetRow = (frac * (totalRows - 1)).roundToInt().coerceIn(0, totalRows - 1)
        val targetIdx = (targetRow * safeCols).coerceIn(0, count - 1)
        dragPageNumber = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1) + 1
        val bucketCount = minOf(totalRows - 1, 40).coerceAtLeast(1)
        val bucket = (frac * bucketCount).roundToInt()
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scope.launch {
            gridState.scrollToItem(targetIdx)
        }
    }

    Box(
        modifier = modifier
            .width(28.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(0f) }
            .pointerInput(gridState) {
                detectTapGestures { offset ->
                    if (!latestEnabled) return@detectTapGestures
                    lastHapticBucket = -1
                    jumpToPointerY(offset.y)
                }
            }
            .pointerInput(gridState) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (!latestEnabled) return@detectDragGestures
                        isDragging = true
                        lastHapticBucket = -1
                        jumpToPointerY(startOffset.y)
                    },
                    onDrag = { change, _ ->
                        if (!isDragging) return@detectDragGestures
                        change.consume()
                        jumpToPointerY(change.position.y)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        if (isDragging) {
            val badgeBg = if (glass.dark) Color(0xE61C1E22) else Color(0xEBFFFFFF)
            val badgeHeightPx = with(density) { 26.dp.toPx() }
            val badgeOffsetY = (thumbOffsetPx + ((thumbHeightPx - badgeHeightPx) * 0.5f).roundToInt())
                .coerceIn(0, (trackHeightPx - badgeHeightPx).roundToInt().coerceAtLeast(0))
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentWidth(unbounded = true, align = Alignment.End)
                    .offset {
                        IntOffset(
                            x = -with(density) { 18.dp.roundToPx() },
                            y = badgeOffsetY,
                        )
                    }
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(
                        width = 0.6.dp,
                        color = glass.text.copy(alpha = if (glass.dark) 0.16f else 0.10f),
                        shape = CircleShape,
                    )
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$dragPageNumber / $totalCount",
                    color = glass.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(11.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        // 在右侧 12dp 留白通道正中渲染滑块：静止 4dp（左右各 4dp），拖动 6dp（左右各 3dp），绝不贴边或撞卡片
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(12.dp)
                .offset { IntOffset(x = 0, y = thumbOffsetPx) },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(thumbWidthDp)
                    .height(with(density) { thumbHeightPx.toDp() })
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

private fun formatRelativeBookmarkTime(createdAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diffMs = (nowMillis - createdAtMillis).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1L -> "刚刚"
        minutes < 60L -> "$minutes 分钟前"
        hours < 24L -> "$hours 小时前"
        days < 30L -> "$days 天前"
        days < 365L -> "${days / 30L} 个月前"
        else -> "${days / 365L} 年前"
    }
}

@Composable
private fun TocAnnotationFilterSegmentedPill(
    selectedFilter: TocAnnotationFilter,
    onSelectFilter: (TocAnnotationFilter) -> Unit,
    selectedAccent: Color,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val options = TocAnnotationFilter.entries
    val count = options.size.coerceAtLeast(1)
    val selectedIndex = options.indexOf(selectedFilter).coerceAtLeast(0)
    val trackBg = if (glass.dark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.055f)
    }
    val activePillFill = if (glass.dark) {
        Color(0xFFF0F2FA).copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.92f)
    }
    val unselectedLabelColor = if (glass.dark) {
        Color(0xFFE6E8F2).copy(alpha = 0.86f)
    } else {
        Color(0xFF44424A)
    }

    val stretchAnim = remember { Animatable(0f) }
    var lastSelectedIdx by remember { mutableIntStateOf(selectedIndex) }
    LaunchedEffect(selectedIndex, powerSave) {
        if (selectedIndex != lastSelectedIdx && !powerSave) {
            stretchAnim.snapTo(0.14f)
            stretchAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
            )
        }
        lastSelectedIdx = selectedIndex
    }

    BoxWithConstraints(
        modifier = modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(2.5.dp),
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
            label = "tocAnnotationFilterOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val s = stretchAnim.value
                    scaleX = 1f + s
                    scaleY = 1f - s * 0.38f
                }
                .clip(CircleShape)
                .background(activePillFill),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { filter ->
                val isSelected = filter == selectedFilter
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) selectedAccent else unselectedLabelColor,
                    animationSpec = tween(durationMillis = 140),
                    label = "tocAnnotationFilterLabelColor",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = {
                                if (!isSelected) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelectFilter(filter)
                                }
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = enabled,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = filter.label,
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 44.dp,
                            intensity = 0.85f,
                        ),
                ) {
                    Text(
                        text = filter.label,
                        color = labelColor,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

internal fun formatMangaBookmarkSubtitle(
    chapterIndex: Int,
    totalChapters: Int,
    displayTitle: String,
): String {
    val pageLabel = if (totalChapters > 0) {
        "第 ${chapterIndex + 1} / $totalChapters 页"
    } else {
        "第 ${chapterIndex + 1} 页"
    }
    return if (displayTitle.trim() == pageLabel) "" else pageLabel
}

private fun stripBookmarkEllipsis(raw: String): String =
    raw.trim()
        .removePrefix("...")
        .removePrefix("…")
        .removeSuffix("...")
        .removeSuffix("…")
        .replace("...", "")
        .replace("…", "")
        .replace('\n', ' ')
        .replace('\r', ' ')
        .trim()

@Composable
private fun SwipeableBookmarkRow(
    bookmark: BookBookmark,
    chapterTitle: String,
    bookFontFamily: FontFamily,
    selectedAccent: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    isRevealed: Boolean,
    isRenaming: Boolean,
    canRename: Boolean,
    onRevealChanged: (Boolean) -> Unit,
    onStartRename: () -> Unit,
    onCommitRename: (String?) -> Unit,
    onCancelRename: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    totalChapters: Int = 0,
    isMangaMode: Boolean = false,
    mangaThumbKnownSrc: String? = null,
    resolveMangaThumbSrc: (suspend (Int) -> String?)? = null,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val rowShape = RoundedCornerShape(14.dp)
    val deleteWidthDp = 76.dp
    val deleteWidthPx = with(density) { deleteWidthDp.toPx() }
    val maxSwipePx = deleteWidthPx * 1.75f
    val swipeOffsetX = remember(bookmark.id) { Animatable(0f) }

    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestOnRevealChanged by rememberUpdatedState(onRevealChanged)

    LaunchedEffect(isRevealed) {
        val target = if (isRevealed) -deleteWidthPx else 0f
        if (abs(swipeOffsetX.value - target) > 0.5f) {
            swipeOffsetX.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            )
        }
    }

    val displayTitle = bookmark.customTitle?.takeIf { it.isNotBlank() } ?: chapterTitle
    val cleanSnippet = remember(bookmark.snippet) { stripBookmarkEllipsis(bookmark.snippet) }
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(bookmark.progress)
    val relativeTime = remember(bookmark.createdAtMillis) { formatRelativeBookmarkTime(bookmark.createdAtMillis) }
    val cardBg = when {
        glass.dark -> glass.innerCard.copy(alpha = 0.055f)
        !surfaceMaterial.usesRealtimeBackdrop -> Color.Black.copy(alpha = 0.045f)
        else -> glass.innerCard.copy(alpha = 0.52f)
    }

    val resolvedMangaThumbSrc by produceState<String?>(
        initialValue = if (isMangaMode) mangaThumbKnownSrc else null,
        isMangaMode,
        bookmark.chapterIndex,
        mangaThumbKnownSrc,
    ) {
        if (!isMangaMode) {
            value = null
            return@produceState
        }
        if (!mangaThumbKnownSrc.isNullOrBlank()) {
            value = mangaThumbKnownSrc
        } else if (resolveMangaThumbSrc != null) {
            value = resolveMangaThumbSrc.invoke(bookmark.chapterIndex)
        }
    }
    val mangaThumbBmp by produceState<ImageBitmap?>(
        initialValue = if (isMangaMode) {
            resolvedMangaThumbSrc?.let { ReaderGalleryThumbCache.get(it) ?: ReaderImageCache.getBitmap(it) }
        } else {
            null
        },
        isMangaMode,
        resolvedMangaThumbSrc,
    ) {
        if (!isMangaMode) {
            value = null
            return@produceState
        }
        val src = resolvedMangaThumbSrc ?: return@produceState
        value = ReaderGalleryThumbCache.get(src)
            ?: ReaderImageCache.getBitmap(src)
            ?: ReaderGalleryThumbCache.load(src)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape),
    ) {
        // Revealed liquid-red delete action behind the card
        val revealFraction = (-swipeOffsetX.value / deleteWidthPx).coerceIn(0f, 1.25f)
        if (revealFraction > 0.02f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFFEF4444).copy(alpha = (0.88f * revealFraction.coerceAtMost(1f)))),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(deleteWidthDp)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = latestOnDelete,
                            shape = rowShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive,
                            haptic = null,
                            isDarkSurface = true,
                            contentDescription = "删除书签",
                        ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.graphicsLayer {
                            val s = 0.78f + 0.22f * revealFraction.coerceAtMost(1f)
                            scaleX = s
                            scaleY = s
                            alpha = revealFraction.coerceIn(0f, 1f)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "删除",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Foreground bookmark card (ribbon + title + progress·relativeTime + 2-line faded excerpt)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .clip(rowShape)
                .background(cardBg)
                .pointerInput(bookmark.id, isInteractive, isRenaming) {
                    if (!isInteractive || isRenaming) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val cur = swipeOffsetX.value
                            if (cur < -deleteWidthPx * 1.45f) {
                                latestOnDelete()
                            } else if (cur < -deleteWidthPx * 0.45f) {
                                latestOnRevealChanged(true)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = -deleteWidthPx,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                    )
                                }
                            } else {
                                latestOnRevealChanged(false)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            latestOnRevealChanged(false)
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val next = (swipeOffsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                            if (next != swipeOffsetX.value) {
                                change.consume()
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    swipeOffsetX.snapTo(next)
                                }
                            }
                        },
                    )
                }
                .glassPressable(
                    onClick = onSelect,
                    shape = rowShape,
                    tier = GlassPressTier.Row,
                    enabled = isInteractive && !isRenaming,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    onLongPressStart = if (canRename && !isRenaming) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartRename()
                        }
                    } else {
                        null
                    },
                    longPressDelayMs = 380L,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = if (isMangaMode) Alignment.CenterVertically else Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                // Left 3dp accent ribbon vertical bar
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 2.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(selectedAccent),
                )
                Spacer(modifier = Modifier.width(10.dp))
                if (isMangaMode) {
                    val thumbShape = RoundedCornerShape(8.dp)
                    val thumbPlaceholderBg = if (glass.dark) {
                        Color.White.copy(alpha = 0.08f)
                    } else {
                        Color.Black.copy(alpha = 0.06f)
                    }
                    val thumbBorderColor = if (glass.dark) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        Color.Black.copy(alpha = 0.09f)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 50.dp, height = 72.dp)
                            .clip(thumbShape)
                            .background(thumbPlaceholderBg)
                            .border(width = 0.6.dp, color = thumbBorderColor, shape = thumbShape),
                    ) {
                        val bmp = mangaThumbBmp
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "第 ${bookmark.chapterIndex + 1} 页缩略图",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "${bookmark.chapterIndex + 1}",
                                color = glass.subtle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(11.dp))
                    val mangaSubtitle = remember(bookmark.chapterIndex, totalChapters, displayTitle) {
                        formatMangaBookmarkSubtitle(
                            chapterIndex = bookmark.chapterIndex,
                            totalChapters = totalChapters,
                            displayTitle = displayTitle,
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .padding(vertical = 2.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = displayTitle,
                                color = glass.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalRightEdgeFadeMask(),
                            )
                            if (mangaSubtitle.isNotBlank()) {
                                Text(
                                    text = mangaSubtitle,
                                    color = glass.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "$progressPct%",
                                color = selectedAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                            Text(
                                text = "· $relativeTime",
                                color = glass.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = displayTitle,
                                color = glass.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalRightEdgeFadeMask(),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$progressPct% · $relativeTime",
                                color = glass.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }

                        if (cleanSnippet.isNotBlank()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = cleanSnippet,
                                color = glass.text.copy(alpha = 0.80f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                fontFamily = bookFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalRightEdgeFadeMask(),
                            )
                        }
                    }
                }
            }

            // Inline borderless rename bar triggered by long-press
            AnimatedVisibility(
                visible = isRenaming,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                modifier = Modifier.clipToBounds(),
            ) {
                var draftTitle by remember(bookmark.id, isRenaming) {
                    mutableStateOf(bookmark.customTitle.orEmpty())
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .padding(horizontal = 12.dp),
                    ) {
                        BasicTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = glass.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(selectedAccent),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (draftTitle.isEmpty()) {
                                        Text(
                                            text = "输入书签标题（留空恢复章节名）",
                                            color = glass.muted.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(selectedAccent.copy(alpha = if (glass.dark) 0.24f else 0.14f))
                            .glassPressable(
                                onClick = { onCommitRename(draftTitle.trim().ifBlank { null }) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "保存书签标题",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = selectedAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = onCancelRename,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "取消重命名",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeableAnnotationRow(
    annotation: ReaderAnnotation,
    chapterTitle: String,
    semanticLabel: String,
    bookFontFamily: FontFamily,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    isRevealed: Boolean,
    onRevealChanged: (Boolean) -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rowShape = RoundedCornerShape(14.dp)
    val deleteWidthDp = 76.dp
    val deleteWidthPx = with(density) { deleteWidthDp.toPx() }
    val maxSwipePx = deleteWidthPx * 1.75f
    val swipeOffsetX = remember(annotation.id) { Animatable(0f) }

    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestOnRevealChanged by rememberUpdatedState(onRevealChanged)

    LaunchedEffect(isRevealed) {
        val target = if (isRevealed) -deleteWidthPx else 0f
        if (abs(swipeOffsetX.value - target) > 0.5f) {
            swipeOffsetX.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            )
        }
    }

    val swatchColor = remember(annotation.colorArgb) { Color(annotation.colorArgb) }
    val cleanQuote = remember(annotation.quoteText) { stripBookmarkEllipsis(annotation.quoteText) }
    val cleanNote = remember(annotation.noteText) { annotation.noteText?.trim().orEmpty() }
    val relativeTime = remember(annotation.updatedAtMillis) { formatRelativeBookmarkTime(annotation.updatedAtMillis) }
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val cardBg = when {
        glass.dark -> glass.innerCard.copy(alpha = 0.055f)
        !surfaceMaterial.usesRealtimeBackdrop -> Color.Black.copy(alpha = 0.045f)
        else -> glass.innerCard.copy(alpha = 0.52f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape),
    ) {
        val revealFraction = (-swipeOffsetX.value / deleteWidthPx).coerceIn(0f, 1.25f)
        if (revealFraction > 0.02f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFFEF4444).copy(alpha = (0.88f * revealFraction.coerceAtMost(1f)))),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(deleteWidthDp)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = latestOnDelete,
                            shape = rowShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive,
                            haptic = null,
                            isDarkSurface = true,
                            contentDescription = "删除标注",
                        ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.graphicsLayer {
                            val s = 0.78f + 0.22f * revealFraction.coerceAtMost(1f)
                            scaleX = s
                            scaleY = s
                            alpha = revealFraction.coerceIn(0f, 1f)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "删除",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .clip(rowShape)
                .background(cardBg)
                .pointerInput(annotation.id, isInteractive) {
                    if (!isInteractive) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val cur = swipeOffsetX.value
                            if (cur < -deleteWidthPx * 1.45f) {
                                latestOnDelete()
                            } else if (cur < -deleteWidthPx * 0.45f) {
                                latestOnRevealChanged(true)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = -deleteWidthPx,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                    )
                                }
                            } else {
                                latestOnRevealChanged(false)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            latestOnRevealChanged(false)
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val next = (swipeOffsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                            if (next != swipeOffsetX.value) {
                                change.consume()
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    swipeOffsetX.snapTo(next)
                                }
                            }
                        },
                    )
                }
                .glassPressable(
                    onClick = onSelect,
                    shape = rowShape,
                    tier = GlassPressTier.Row,
                    enabled = isInteractive,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 2.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(swatchColor),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = chapterTitle,
                            color = glass.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalRightEdgeFadeMask(),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$semanticLabel · $relativeTime",
                            color = glass.muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }

                    if (cleanQuote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    when (annotation.style) {
                                        AnnotationStyle.highlight -> {
                                            drawRoundRect(
                                                color = swatchColor.copy(alpha = if (glass.dark) 0.22f else 0.26f),
                                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                            )
                                        }
                                        AnnotationStyle.underline -> {
                                            drawLine(
                                                color = swatchColor.copy(alpha = 0.85f),
                                                start = Offset(0f, size.height - 1.dp.toPx()),
                                                end = Offset(size.width, size.height - 1.dp.toPx()),
                                                strokeWidth = 1.6.dp.toPx(),
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                        AnnotationStyle.wavy -> {
                                            val p = Path()
                                            val amp = 1.6.dp.toPx()
                                            val waveLen = 9.dp.toPx()
                                            val yBase = size.height - 2.dp.toPx()
                                            var x = 0f
                                            var first = true
                                            while (x <= size.width) {
                                                val y = yBase + sin((x / waveLen) * 2f * PI.toFloat()) * amp
                                                if (first) {
                                                    p.moveTo(x, y)
                                                    first = false
                                                } else {
                                                    p.lineTo(x, y)
                                                }
                                                x += 2.5f
                                            }
                                            drawPath(
                                                path = p,
                                                color = swatchColor.copy(alpha = 0.88f),
                                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                                            )
                                        }
                                    }
                                }
                                .padding(
                                    horizontal = if (annotation.style == AnnotationStyle.highlight) 5.dp else 0.dp,
                                    vertical = if (annotation.style == AnnotationStyle.highlight) 3.dp else 2.dp,
                                ),
                        ) {
                            Text(
                                text = cleanQuote,
                                color = glass.text.copy(alpha = 0.88f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                fontFamily = bookFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalRightEdgeFadeMask(),
                            )
                        }
                    }

                    if (cleanNote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cleanNote,
                            color = glass.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.5.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
