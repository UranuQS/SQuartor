package com.squartor.reader.ui.screens

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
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
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.reader.ReaderGalleryThumbCache
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Filter tab options for the Stats Annotations Wall (`全书书签与标注统计墙`).
 * Note: `All` is retained for pure-JVM aggregation tests; the UI exposes the 3 dedicated slots
 * (`Bookmark`, `Highlight`, `Note`) matching Shelf's 3-slot Liquid Glass secondary capsule.
 */
internal enum class StatsAnnotationFilterKind(val label: String) {
    All("全部"),
    Bookmark("书签"),
    Highlight("划线"),
    Note("想法"),
}

internal val STATS_ANNOTATION_VISIBLE_TABS: List<StatsAnnotationFilterKind> = listOf(
    StatsAnnotationFilterKind.Bookmark,
    StatsAnnotationFilterKind.Highlight,
    StatsAnnotationFilterKind.Note,
)

/**
 * Sort order options for the Stats Annotations Wall (`≡ 排序`).
 */
internal enum class StatsAnnotationSortOrder(val label: String) {
    NewestFirst("最新优先"),
    OldestFirst("最早优先"),
    ByBook("按书籍分组"),
}

/**
 * Concrete card kind rendered inside the Stats Annotations Wall.
 */
internal enum class StatsAnnotationItemKind(val label: String) {
    Bookmark("书签"),
    Highlight("划线"),
    Note("想法"),
}

@Immutable
internal data class StatsHighlightColorSwatch(
    val index: Int,
    val argb: Int,
    val label: String,
)

/**
 * Canonical 5-color fluorescent highlighter palette matching `SquartorHighlightPalette` in Reader.
 */
internal val STATS_HIGHLIGHT_SWATCHES: List<StatsHighlightColorSwatch> = listOf(
    StatsHighlightColorSwatch(0, 0xFFE8B04B.toInt(), "金句"),
    StatsHighlightColorSwatch(1, 0xFF8DB580.toInt(), "共鸣"),
    StatsHighlightColorSwatch(2, 0xFF6FA8DC.toInt(), "伏笔"),
    StatsHighlightColorSwatch(3, 0xFFE39AAE.toInt(), "喜爱"),
    StatsHighlightColorSwatch(4, 0xFFA59BD8.toInt(), "存疑"),
)

private val LEGACY_HIGHLIGHT_COLOR_INDEX_MAP: Map<Int, Int> = mapOf(
    0xFFE8B04B.toInt() to 0,
    0xFF8DB580.toInt() to 1,
    0xFF7CB88E.toInt() to 1, // legacy DEFAULT_COLOR_SEMANTICS green
    0xFF6FA8DC.toInt() to 2,
    0xFFE39AAE.toInt() to 3,
    0xFFE07A7A.toInt() to 3, // legacy DEFAULT_COLOR_SEMANTICS coral/red
    0xFFA59BD8.toInt() to 4,
    0xFFA98CD8.toInt() to 4, // legacy DEFAULT_COLOR_SEMANTICS purple
)

/**
 * Maps any highlight ARGB value to its canonical 5-color highlighter index (`0..4`).
 * Uses pure integer bitwise math so pure-JVM unit tests run without Android framework mocks.
 */
internal fun resolveStatsHighlightColorIndex(argb: Int): Int {
    LEGACY_HIGHLIGHT_COLOR_INDEX_MAP[argb]?.let { return it }
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    var bestIdx = 0
    var bestDistSq = Int.MAX_VALUE
    for (swatch in STATS_HIGHLIGHT_SWATCHES) {
        val sr = (swatch.argb ushr 16) and 0xFF
        val sg = (swatch.argb ushr 8) and 0xFF
        val sb = swatch.argb and 0xFF
        val dr = r - sr
        val dg = g - sg
        val db = b - sb
        val distSq = dr * dr + dg * dg + db * db
        if (distSq < bestDistSq) {
            bestDistSq = distSq
            bestIdx = swatch.index
        }
    }
    return bestIdx
}

internal fun resolveStatsHighlightLabel(
    argb: Int,
    colorSemantics: Map<Int, String> = emptyMap(),
): String {
    colorSemantics[argb]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val idx = resolveStatsHighlightColorIndex(argb)
    return STATS_HIGHLIGHT_SWATCHES.getOrNull(idx)?.label ?: "标记"
}

/**
 * Resolves the directional horizontal slide sign (`+1` = slide in from right, `-1` = slide in from left)
 * for `全部 / 书签 / 划线 / 想法` tab transitions, matching `StatsDashboardOverlay` and `ReaderSettingsSheets`.
 */
internal fun resolveStatsAnnotationTabSlideDirection(
    from: StatsAnnotationFilterKind,
    to: StatsAnnotationFilterKind,
): Int = when {
    to.ordinal > from.ordinal -> 1
    to.ordinal < from.ordinal -> -1
    else -> 0
}

/**
 * Delegates manga EPUB detection to the unified [BookMangaDetector] so light novels with cover or
 * color-illustration chapters are never misclassified as manga thumbnails on the Annotations Wall.
 */
internal fun isLikelyMangaBookEntry(book: BookEntry): Boolean =
    BookMangaDetector.isMangaBook(book)

@Immutable
internal data class StatsAnnotationWallItem(
    val key: String,
    val id: String,
    val kind: StatsAnnotationItemKind,
    val book: BookEntry,
    val bookTitle: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val pageCount: Int,
    val charOffset: Int,
    val progress: Double,
    val excerptText: String,
    val noteText: String?,
    val customTitle: String?,
    val highlightColorArgb: Int?,
    val highlightColorIndex: Int?,
    val annotationStyle: AnnotationStyle?,
    val createdAtMillis: Long,
    val isMangaBook: Boolean,
)

@Immutable
internal data class StatsAnnotationsSummary(
    val bookmarkCount: Int,
    val highlightCount: Int,
    val noteCount: Int,
    val bookCount: Int,
) {
    /** Distinct cards in the current period/book scope (`bookmarkCount + highlightCount`, since notes attach to highlights). */
    val totalItemCount: Int get() = bookmarkCount + highlightCount
}

@Immutable
internal data class StatsAnnotationsAggregation(
    val items: List<StatsAnnotationWallItem>,
    val summary: StatsAnnotationsSummary,
    val availableBooks: List<BookEntry>,
)

/**
 * Computes the half-open `[startInclusive, endExclusive)` epoch-millisecond window for the given
 * [StatsGranularity] and [periodOffset] anchored at [nowMillis] in [zoneId].
 */
internal fun resolveStatsGranularityWindowMillis(
    granularity: StatsGranularity,
    nowMillis: Long,
    periodOffset: Int = 0,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Pair<Long, Long> {
    if (granularity == StatsGranularity.All) {
        return Long.MIN_VALUE to Long.MAX_VALUE
    }
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val (startDate, endDateExclusive) = when (granularity) {
        StatsGranularity.Week -> {
            val monday = today
                .minusDays((today.dayOfWeek.value - 1).toLong())
                .plusWeeks(periodOffset.toLong())
            monday to monday.plusDays(7)
        }

        StatsGranularity.Month -> {
            val ym = YearMonth.from(today).plusMonths(periodOffset.toLong())
            ym.atDay(1) to ym.plusMonths(1).atDay(1)
        }

        StatsGranularity.Year -> {
            val year = today.year + periodOffset
            LocalDate.of(year, 1, 1) to LocalDate.of(year + 1, 1, 1)
        }

        StatsGranularity.All -> return Long.MIN_VALUE to Long.MAX_VALUE
    }
    val startMs = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endMs = endDateExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
    return startMs to endMs
}

/**
 * Aggregates bookmarks (`BookEntry.bookmarks`) and highlights/notes (`annotationsByBook`) across the
 * entire library, filtered by [granularity] (+ optional [periodOffset]), [filterKind], optional
 * 5-color [highlightColorIndex] (`0..4`), and optional [bookIdFilter].
 *
 * - `summary` reports KPI counts (`bookmarkCount`, `highlightCount`, `noteCount`, `bookCount`) for the
 *   current period & optional `bookIdFilter` scope so tapping kind/color sub-filters keeps the header
 *   overview stable and informative. Note that every `Note` (`!noteText.isNullOrBlank()`) is attached to
 *   a highlighted quote, so `highlightCount` counts all highlight annotations (including ones with notes)
 *   while `noteCount` counts those carrying a thought/note.
 * - `items` returns the exact filtered wall cards sorted newest-first.
 * - `availableBooks` lists books that contain >= 1 item in the current period, sorted by item count desc.
 */
internal fun aggregateLibraryAnnotations(
    books: List<BookEntry>,
    granularity: StatsGranularity,
    nowMillis: Long,
    filterKind: StatsAnnotationFilterKind = StatsAnnotationFilterKind.All,
    highlightColorIndex: Int? = null,
    bookIdFilter: String? = null,
    annotationsByBook: Map<String, List<ReaderAnnotation>> = emptyMap(),
    periodOffset: Int = 0,
    zoneId: ZoneId = ZoneId.systemDefault(),
    sortOrder: StatsAnnotationSortOrder = StatsAnnotationSortOrder.NewestFirst,
    searchQuery: String = "",
): StatsAnnotationsAggregation {
    val (windowStart, windowEndExclusive) = resolveStatsGranularityWindowMillis(
        granularity = granularity,
        nowMillis = nowMillis,
        periodOffset = periodOffset,
        zoneId = zoneId,
    )

    fun inPeriod(tsMillis: Long): Boolean =
        granularity == StatsGranularity.All || (tsMillis >= windowStart && tsMillis < windowEndExclusive)

    val allPeriodItems = ArrayList<StatsAnnotationWallItem>(64)
    val periodCountByBookId = LinkedHashMap<String, Int>()
    val bookById = LinkedHashMap<String, BookEntry>(books.size)

    for (book in books) {
        bookById[book.id] = book
        val cleanedTitle = cleanBookTitle(book.title)
        val isManga = isLikelyMangaBookEntry(book)
        var bookPeriodCount = 0

        for (bm in book.bookmarks) {
            if (!inPeriod(bm.createdAtMillis)) continue
            val chTitle = book.chapters.getOrNull(bm.chapterIndex)?.title?.takeIf { it.isNotBlank() }
                ?: "第 ${bm.chapterIndex + 1} 章"
            allPeriodItems.add(
                StatsAnnotationWallItem(
                    key = "bm_${book.id}_${bm.id}",
                    id = bm.id,
                    kind = StatsAnnotationItemKind.Bookmark,
                    book = book,
                    bookTitle = cleanedTitle,
                    chapterIndex = bm.chapterIndex,
                    chapterTitle = chTitle,
                    pageIndex = bm.page.coerceAtLeast(0),
                    pageCount = bm.pageCount.coerceAtLeast(1),
                    charOffset = bm.charOffset,
                    progress = bm.progress.coerceIn(0.0, 1.0),
                    excerptText = bm.snippet.trim(),
                    noteText = null,
                    customTitle = bm.customTitle?.trim()?.takeIf { it.isNotEmpty() },
                    highlightColorArgb = null,
                    highlightColorIndex = null,
                    annotationStyle = null,
                    createdAtMillis = bm.createdAtMillis,
                    isMangaBook = isManga,
                ),
            )
            bookPeriodCount++
        }

        val bookAnnotations = annotationsByBook[book.id].orEmpty()
        for (ann in bookAnnotations) {
            val ts = if (ann.updatedAtMillis > 0L) maxOf(ann.updatedAtMillis, ann.createdAtMillis) else ann.createdAtMillis
            if (!inPeriod(ts)) continue
            val trimmedNote = ann.noteText?.trim()?.takeIf { it.isNotEmpty() }
            val chTitle = book.chapters.getOrNull(ann.chapterIndex)?.title?.takeIf { it.isNotBlank() }
                ?: "第 ${ann.chapterIndex + 1} 章"
            val approxProgress = if (book.chapters.isNotEmpty()) {
                (ann.chapterIndex.toDouble() / book.chapters.size.toDouble()).coerceIn(0.0, 1.0)
            } else {
                book.progress.coerceIn(0.0, 1.0)
            }
            allPeriodItems.add(
                StatsAnnotationWallItem(
                    key = "ann_${book.id}_${ann.id}",
                    id = ann.id,
                    kind = if (trimmedNote != null) StatsAnnotationItemKind.Note else StatsAnnotationItemKind.Highlight,
                    book = book,
                    bookTitle = cleanedTitle,
                    chapterIndex = ann.chapterIndex,
                    chapterTitle = chTitle,
                    pageIndex = 0,
                    pageCount = 1,
                    charOffset = ann.startCharOffset.coerceAtLeast(0),
                    progress = approxProgress,
                    excerptText = ann.quoteText.trim(),
                    noteText = trimmedNote,
                    customTitle = null,
                    highlightColorArgb = ann.colorArgb,
                    highlightColorIndex = resolveStatsHighlightColorIndex(ann.colorArgb),
                    annotationStyle = ann.style,
                    createdAtMillis = ts,
                    isMangaBook = isManga,
                ),
            )
            bookPeriodCount++
        }

        if (bookPeriodCount > 0) {
            periodCountByBookId[book.id] = (periodCountByBookId[book.id] ?: 0) + bookPeriodCount
        }
    }

    val availableBooks = periodCountByBookId.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { bookById[it.key]?.let { b -> cleanBookTitle(b.title) } ?: "" },
        )
        .mapNotNull { bookById[it.key] }

    val normalizedBookFilter = bookIdFilter?.trim()?.takeIf { it.isNotEmpty() }
    val bookScopedItems = if (normalizedBookFilter == null) {
        allPeriodItems
    } else {
        allPeriodItems.filter { it.book.id == normalizedBookFilter }
    }

    var bookmarkCount = 0
    var highlightCount = 0
    var noteCount = 0
    val distinctBookIds = HashSet<String>()
    for (item in bookScopedItems) {
        distinctBookIds.add(item.book.id)
        when (item.kind) {
            StatsAnnotationItemKind.Bookmark -> bookmarkCount++
            StatsAnnotationItemKind.Highlight -> highlightCount++
            StatsAnnotationItemKind.Note -> {
                highlightCount++
                noteCount++
            }
        }
    }
    val summary = StatsAnnotationsSummary(
        bookmarkCount = bookmarkCount,
        highlightCount = highlightCount,
        noteCount = noteCount,
        bookCount = distinctBookIds.size,
    )

    val validColorIdx = highlightColorIndex?.takeIf { it in STATS_HIGHLIGHT_SWATCHES.indices }
    val normalizedQuery = searchQuery.trim()
    val filteredUnsorted = bookScopedItems
        .filter { item ->
            val kindOk = when (filterKind) {
                StatsAnnotationFilterKind.All -> true
                StatsAnnotationFilterKind.Bookmark -> item.kind == StatsAnnotationItemKind.Bookmark
                StatsAnnotationFilterKind.Highlight ->
                    item.kind == StatsAnnotationItemKind.Highlight || item.kind == StatsAnnotationItemKind.Note
                StatsAnnotationFilterKind.Note -> item.kind == StatsAnnotationItemKind.Note
            }
            if (!kindOk) return@filter false
            val colorOk = if (validColorIdx != null && filterKind != StatsAnnotationFilterKind.Bookmark) {
                item.kind != StatsAnnotationItemKind.Bookmark && item.highlightColorIndex == validColorIdx
            } else {
                true
            }
            if (!colorOk) return@filter false
            if (normalizedQuery.isEmpty()) {
                true
            } else {
                item.excerptText.contains(normalizedQuery, ignoreCase = true) ||
                    (item.noteText?.contains(normalizedQuery, ignoreCase = true) == true) ||
                    item.bookTitle.contains(normalizedQuery, ignoreCase = true) ||
                    item.chapterTitle.contains(normalizedQuery, ignoreCase = true) ||
                    (item.customTitle?.contains(normalizedQuery, ignoreCase = true) == true)
            }
        }

    val filteredItems = when (sortOrder) {
        StatsAnnotationSortOrder.NewestFirst -> filteredUnsorted.sortedWith(
            compareByDescending<StatsAnnotationWallItem> { it.createdAtMillis }.thenBy { it.key },
        )
        StatsAnnotationSortOrder.OldestFirst -> filteredUnsorted.sortedWith(
            compareBy<StatsAnnotationWallItem> { it.createdAtMillis }.thenBy { it.key },
        )
        StatsAnnotationSortOrder.ByBook -> filteredUnsorted.sortedWith(
            compareBy<StatsAnnotationWallItem> { it.bookTitle.lowercase(Locale.ROOT) }
                .thenBy { it.book.id }
                .thenBy { it.chapterIndex }
                .thenBy { it.charOffset }
                .thenByDescending { it.createdAtMillis }
                .thenBy { it.key },
        )
    }

    return StatsAnnotationsAggregation(
        items = filteredItems,
        summary = summary,
        availableBooks = availableBooks,
    )
}

private val MARKDOWN_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

/**
 * Formats a filtered list of [StatsAnnotationWallItem] into clean, readable Markdown grouped by book.
 * Pure-JVM friendly (deterministic when [exportedAtMillis] and [zoneId] are provided).
 */
internal fun buildAnnotationsMarkdownExport(
    items: List<StatsAnnotationWallItem>,
    periodLabel: String,
    colorSemantics: Map<Int, String> = emptyMap(),
    exportedAtMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val label = periodLabel.trim().ifEmpty { "全部" }
    val exportStamp = Instant.ofEpochMilli(exportedAtMillis).atZone(zoneId).format(MARKDOWN_TIME_FMT)
    val sb = StringBuilder(items.size * 160 + 256)
    sb.append("# Squartor 阅读标注与书签（").append(label).append("）\n\n")
    sb.append("- **统计范围**：").append(label).append('\n')
    sb.append("- **导出时间**：").append(exportStamp).append('\n')

    if (items.isEmpty()) {
        sb.append("\n当前筛选条件下暂无书签或标注。\n")
        return sb.toString()
    }

    val bmCount = items.count { it.kind == StatsAnnotationItemKind.Bookmark }
    val hlCount = items.count { it.kind == StatsAnnotationItemKind.Highlight || it.kind == StatsAnnotationItemKind.Note }
    val noteCount = items.count { it.kind == StatsAnnotationItemKind.Note }
    val grouped = LinkedHashMap<String, MutableList<StatsAnnotationWallItem>>()
    for (item in items) {
        grouped.getOrPut(item.book.id) { ArrayList() }.add(item)
    }
    sb.append("- **汇总**：书签 ").append(bmCount)
        .append(" · 划线 ").append(hlCount)
        .append(" · 想法 ").append(noteCount)
        .append(" · 涉及 ").append(grouped.size).append(" 本书\n\n")

    for ((_, bookItems) in grouped) {
        val first = bookItems.first()
        val author = first.book.author.trim().takeIf { it.isNotEmpty() && it != "未知作者" }
        sb.append("## 《").append(first.bookTitle).append("》")
        if (author != null) {
            sb.append(" · ").append(author)
        }
        sb.append("\n\n")

        for (item in bookItems) {
            val itemTime = Instant.ofEpochMilli(item.createdAtMillis).atZone(zoneId).format(MARKDOWN_TIME_FMT)
            val badge = when (item.kind) {
                StatsAnnotationItemKind.Bookmark -> if (item.isMangaBook) "漫画书签" else "书签"
                StatsAnnotationItemKind.Highlight,
                StatsAnnotationItemKind.Note -> {
                    val semantic = item.highlightColorArgb?.let { resolveStatsHighlightLabel(it, colorSemantics) }
                    val styleLbl = item.annotationStyle?.label ?: "荧光"
                    if (!semantic.isNullOrBlank()) "$semantic · $styleLbl" else styleLbl
                }
            }
            val location = when {
                item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark ->
                    "第 ${item.chapterIndex + 1} 页"
                item.kind == StatsAnnotationItemKind.Bookmark -> {
                    val pct = com.squartor.reader.model.formatReadingProgressPercent(item.progress)
                    "${item.chapterTitle} · $pct%"
                }
                else -> item.chapterTitle
            }
            sb.append("- `").append(badge).append("` · ").append(location).append(" · ").append(itemTime).append('\n')
            val headline = item.customTitle?.takeIf { it.isNotBlank() }
            if (headline != null) {
                sb.append("  **").append(headline).append("**\n")
            }
            val quote = item.excerptText.trim()
            if (quote.isNotEmpty()) {
                sb.append("  > ").append(quote.replace("\n", "\n  > ")).append("\n\n")
            } else {
                sb.append('\n')
            }
            val note = item.noteText?.trim()
            if (!note.isNullOrEmpty()) {
                sb.append("  **想法**：").append(note).append("\n\n")
            }
        }
    }
    return sb.toString()
}

private fun formatWallRelativeTime(createdAtMillis: Long, nowMillis: Long): String {
    val diffMs = (nowMillis - createdAtMillis).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1L -> "刚刚"
        minutes < 60L -> "${minutes}分钟前"
        hours < 24L -> "${hours}小时前"
        days < 30L -> "${days}天前"
        days < 365L -> "${days / 30L}个月前"
        else -> "${days / 365L}年前"
    }
}

/**
 * Loads persisted per-book highlights & notes (`annotations.json` inside each book's directory) on IO.
 */
internal suspend fun loadLibraryAnnotationsFromDisk(
    books: List<BookEntry>,
): Map<String, List<ReaderAnnotation>> = withContext(Dispatchers.IO) {
    if (books.isEmpty()) return@withContext emptyMap()
    val result = LinkedHashMap<String, List<ReaderAnnotation>>()
    for (book in books) {
        val dir = book.bookDir.trim()
        if (dir.isEmpty()) continue
        val file = File(dir, "annotations.json")
        if (!file.exists() || !file.isFile) continue
        val parsed = runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val ann = ReaderAnnotation.fromJson(obj)
                    if (ann.id.isNotBlank()) add(ann)
                }
            }
        }.getOrNull()
        if (!parsed.isNullOrEmpty()) {
            result[book.id] = parsed
        }
    }
    result
}

/**
 * Loads user-customized highlighter color semantics (`color_semantics.json`) if present on disk.
 */
internal suspend fun loadStatsColorSemanticsFromDisk(
    context: Context,
    books: List<BookEntry>,
): Map<Int, String> = withContext(Dispatchers.IO) {
    val candidates = buildList {
        books.firstOrNull { it.bookDir.isNotBlank() }?.let { sample ->
            File(sample.bookDir).parentFile?.parentFile?.let { add(File(it, "color_semantics.json")) }
        }
        add(File(File(context.dataDir, "app_flutter/squartor"), "color_semantics.json"))
        add(File(File(context.filesDir, "squartor"), "color_semantics.json"))
    }
    val target = candidates.firstOrNull { it.exists() && it.isFile } ?: return@withContext emptyMap()
    runCatching {
        val obj = JSONObject(target.readText(Charsets.UTF_8))
        val out = LinkedHashMap<Int, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val colorInt = key.toIntOrNull() ?: continue
            val label = obj.optString(key, "").trim()
            if (label.isNotEmpty()) out[colorInt] = label
        }
        out
    }.getOrElse { emptyMap() }
}

/**
 * Resolves a real manga page thumbnail for a manga bookmark card via the shared Reader thumbnail caches
 * and EPUB stream engine, returning `null` gracefully if unavailable so the card falls back cleanly.
 */
internal suspend fun resolveStatsMangaBookmarkThumb(
    book: BookEntry,
    chapterIndex: Int,
    @Suppress("UNUSED_PARAMETER") pageIndex: Int,
): ImageBitmap? = withContext(Dispatchers.IO) {
    if (book.format != BookFormat.epub || book.chapters.isEmpty()) return@withContext null
    runCatching {
        val safeChapter = chapterIndex.coerceIn(0, book.chapters.lastIndex)
        val imgSrc: String? = ReaderPreloadCache.getBlocks(book.id, safeChapter)
            ?.firstNotNullOfOrNull { b ->
                b.imageSrc?.takeIf { it.isNotBlank() }
                    ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
            }
            ?: EpubStreamEngine.loadChapterBlocks(book, safeChapter)
                .firstNotNullOfOrNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                }
        if (imgSrc.isNullOrBlank()) return@runCatching null
        ReaderGalleryThumbCache.get(imgSrc)
            ?: ReaderImageCache.getBitmap(imgSrc)
            ?: ReaderGalleryThumbCache.load(imgSrc)
    }.getOrNull()
}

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
    val clipboard = LocalClipboardManager.current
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
                rightActionAnchorBounds = rightActionAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                bookMenuExpanded = false
                actionTargetItem = null
                sortMenuExpanded = true
            }
        }
        val onBooksClick = remember(haptics) {
            {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                rightActionAnchorBounds = rightActionAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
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
            if (sharedTopChromeHost.tab2AnnotSecondaryBarContent !== stableAnnotSecondaryBarSlot) {
                sharedTopChromeHost.tab2AnnotSecondaryBarContent = stableAnnotSecondaryBarSlot
            }
            if (!sharedTopChromeHost.tab2AnnotSecondaryBarVisible) {
                sharedTopChromeHost.tab2AnnotSecondaryBarVisible = true
            }
        }
        DisposableEffect(sharedTopChromeHost) {
            onDispose {
                sharedTopChromeHost.tab2AnnotationsActionItems = emptyList()
                sharedTopChromeHost.tab2AnnotationsActionPillHidden = false
                sharedTopChromeHost.tab2AnnotationsActionPillVisibilityProvider = null
                sharedTopChromeHost.tab2OnAnnotationsActionPillPlaced = null
                sharedTopChromeHost.tab2AnnotSecondaryBarContent = null
                sharedTopChromeHost.tab2AnnotSecondaryBarVisible = false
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
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp),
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
                        .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp),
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
                                start = 20.dp,
                                end = 20.dp,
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
                                clipboard.setText(AnnotatedString(textToCopy))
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
                                    clipboard.setText(AnnotatedString(singleMd))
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
            anchorBoundsInRoot = rightActionAnchorBounds,
            items = sortPopoverItems,
            palette = palette,
            onDismiss = { sortMenuExpanded = false },
            backdrop = effectiveBackdrop,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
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
                                    clipboard.setText(AnnotatedString(md))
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
            anchorBoundsInRoot = rightActionAnchorBounds,
            items = bookPopoverItems,
            palette = palette,
            onDismiss = { bookMenuExpanded = false },
            backdrop = effectiveBackdrop,
            width = 216.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            placement = VitroPopoverPlacement.CoverAnchor,
            bottomClearanceDp = bottomDockPadding,
            onPresentingChanged = { bookPopoverPresenting = it },
            onOrbVisibilityChanged = { bookOrbVisibility = it },
        )
    }
}

/**
 * 1:1 Shelf-identical 3-slot Liquid Glass Segmented Capsule (`书签 N | 划线 N | 想法 N`),
 * hosted natively inside `SharedSecondaryMorphCapsule` (`suppressOuterGlass = true`) so Tab 1 ↔ Tab 2
 * transitions and 3D flips morph in place with zero flash; falls back to standalone glass in tests.
 */
@Composable
internal fun StatsAnnotationsFilterCapsuleTrack(
    selectedKind: StatsAnnotationFilterKind,
    summary: StatsAnnotationsSummary,
    palette: AppPalette,
    tabPillBackdrop: GlassBackdrop?,
    suspended: Boolean,
    suppressOuterGlass: Boolean,
    onSelectKind: (StatsAnnotationFilterKind) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isDarkGlass = !palette.isLight
    val dockBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val activeInnerCapsuleColor = remember(isDarkGlass, dockBlurLevel) {
        if (!isDarkGlass) {
            val lightEase = 0.12f * dockBlurLevel + 0.28f * dockBlurLevel * dockBlurLevel + 0.60f * dockBlurLevel * dockBlurLevel * dockBlurLevel
            val a = (0.34f + lightEase * 0.48f).coerceIn(0.32f, 0.84f)
            Color.White.copy(alpha = a)
        } else {
            val a = (0.09f + dockBlurLevel * 0.26f).coerceIn(0.09f, 0.36f)
            Color(0xFFF0F2FA).copy(alpha = a)
        }
    }
    val selectedPillTextColor = if (palette.isLight) {
        palette.accentText
    } else {
        lerpColor(palette.primarySoft, Color.White, 0.20f)
    }
    val unselectedPillTextColor = if (palette.isLight) Color(0xFF44424A) else Color(0xFFE6E8F2)
    val tabs = STATS_ANNOTATION_VISIBLE_TABS
    val effectiveSelectedKind = if (selectedKind in tabs) selectedKind else StatsAnnotationFilterKind.Highlight

    val tabBounds = remember { mutableStateMapOf<StatsAnnotationFilterKind, Pair<Float, Float>>() }
    val pillLeftAnim = remember { Animatable(0f) }
    val pillWidthAnim = remember { Animatable(0f) }
    var pillInitialized by remember { mutableStateOf(false) }
    var isDraggingThumb by remember { mutableStateOf(false) }
    var dragPreviewKind by remember { mutableStateOf<StatsAnnotationFilterKind?>(null) }

    val latestSelectedKind by rememberUpdatedState(effectiveSelectedKind)
    val latestOnSelectKind by rememberUpdatedState(onSelectKind)
    val effectiveHighlightedKind = dragPreviewKind ?: effectiveSelectedKind

    LaunchedEffect(effectiveSelectedKind, powerSave) {
        snapshotFlow { tabBounds[effectiveSelectedKind] }.collectLatest { bounds ->
            if (bounds == null || isDraggingThumb) return@collectLatest
            val (targetLeft, targetWidth) = bounds
            if (targetWidth <= 0f) return@collectLatest
            if (!pillInitialized || powerSave) {
                pillLeftAnim.snapTo(targetLeft)
                pillWidthAnim.snapTo(targetWidth)
                pillInitialized = true
            } else {
                coroutineScope {
                    launch {
                        pillLeftAnim.animateTo(
                            targetValue = targetLeft,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
                        )
                    }
                    launch {
                        pillWidthAnim.animateTo(
                            targetValue = targetWidth,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
                        )
                    }
                }
            }
        }
    }

    fun resolveKindAtX(x: Float): StatsAnnotationFilterKind {
        var best = latestSelectedKind
        var bestDist = Float.MAX_VALUE
        for (kind in tabs) {
            val b = tabBounds[kind] ?: continue
            val cx = b.first + b.second * 0.5f
            val dist = abs(x - cx)
            if (dist < bestDist) {
                bestDist = dist
                best = kind
            }
        }
        return best
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (suppressOuterGlass) Modifier else Modifier.padding(horizontal = 20.dp))
            .height(44.dp),
    ) {
        val isolatedTrackBackdrop = rememberIsolatedVitroBackdrop(tabPillBackdrop)
        if (!suppressOuterGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        syncVitroBackdropCoordinates(
                            from = tabPillBackdrop,
                            to = isolatedTrackBackdrop,
                        )
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = if (powerSave) null else isolatedTrackBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        isHidden = false,
                        suspendVitroBlur = powerSave || suspended,
                        showFingerHighlight = false,
                    ),
            )
        }

        val insetPx = with(density) { 3.dp.toPx() }
        var trackInnerWidthPx by remember { mutableFloatStateOf(0f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp)
                .onPlaced { coords ->
                    val w = coords.size.width.toFloat()
                    if (w > 0f && abs(trackInnerWidthPx - w) > 0.5f) {
                        trackInnerWidthPx = w
                    }
                }
                .pointerInput(tabs) {
                    val touchSlopPx = viewConfiguration.touchSlop * 0.5f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val curSelBounds = tabBounds[latestSelectedKind]
                        val startedOnSelectedPill = curSelBounds != null &&
                            startX >= curSelBounds.first - 12f &&
                            startX <= curSelBounds.first + curSelBounds.second + 12f
                        var dragging = false
                        var grabOffsetInPill = 0f
                        var hoveredKind = latestSelectedKind

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                    val targetKind = hoveredKind
                                    val targetBounds = tabBounds[targetKind]
                                    isDraggingThumb = false
                                    dragPreviewKind = null
                                    if (targetKind != latestSelectedKind) {
                                        latestOnSelectKind(targetKind)
                                    }
                                    if (targetBounds != null) {
                                        scope.launch {
                                            launch {
                                                pillLeftAnim.animateTo(
                                                    targetBounds.first,
                                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                                )
                                            }
                                            launch {
                                                pillWidthAnim.animateTo(
                                                    targetBounds.second,
                                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                                )
                                            }
                                        }
                                    }
                                }
                                break
                            }
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging && abs(dx) > touchSlopPx && abs(dx) >= abs(dy) * 0.85f) {
                                dragging = true
                                isDraggingThumb = true
                                val currentLeft = pillLeftAnim.value
                                val currentWidth = pillWidthAnim.value.coerceAtLeast(1f)
                                grabOffsetInPill = if (startedOnSelectedPill) {
                                    (startX - currentLeft).coerceIn(currentWidth * 0.2f, currentWidth * 0.8f)
                                } else {
                                    currentWidth * 0.5f
                                }
                                hoveredKind = resolveKindAtX(change.position.x)
                                dragPreviewKind = hoveredKind
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (dragging) {
                                change.consume()
                                val nextKind = resolveKindAtX(change.position.x)
                                if (nextKind != hoveredKind) {
                                    hoveredKind = nextKind
                                    dragPreviewKind = nextKind
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextWidth = tabBounds[nextKind]?.second
                                    if (nextWidth != null && nextWidth > 1f) {
                                        scope.launch {
                                            pillWidthAnim.animateTo(
                                                nextWidth,
                                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                                            )
                                        }
                                    }
                                }
                                val pillW = pillWidthAnim.value.coerceAtLeast(1f)
                                val minLeft = tabBounds[tabs.first()]?.first ?: 0f
                                val lastBounds = tabBounds[tabs.last()]
                                val maxLeft = if (lastBounds != null) {
                                    (lastBounds.first + lastBounds.second - pillW).coerceAtLeast(minLeft)
                                } else {
                                    (trackInnerWidthPx - pillW).coerceAtLeast(0f)
                                }
                                val rawLeft = change.position.x - grabOffsetInPill
                                val dampedLeft = when {
                                    rawLeft < minLeft -> minLeft - 14f * tanh((minLeft - rawLeft) / 42f)
                                    rawLeft > maxLeft -> maxLeft + 14f * tanh((rawLeft - maxLeft) / 42f)
                                    else -> rawLeft
                                }
                                scope.launch {
                                    pillLeftAnim.snapTo(dampedLeft)
                                }
                            }
                        }
                    }
                },
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .clip(CircleShape)
                        .drawBehind {
                            val pillH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                            val currentBounds = tabBounds[effectiveSelectedKind]
                            val pillLeft = if (pillInitialized) pillLeftAnim.value else (currentBounds?.first ?: 0f)
                            val pillWidth = if (pillInitialized) pillWidthAnim.value else (currentBounds?.second ?: 0f)
                            if (pillWidth > 2f) {
                                val r = pillH * 0.5f
                                if (!isDarkGlass && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                                    PrebakedOuterShadow.draw(
                                        scope = this,
                                        left = pillLeft,
                                        top = insetPx + 1.dp.toPx(),
                                        width = pillWidth,
                                        height = pillH,
                                        spreadPx = 3.5.dp.toPx(),
                                        tint = Color.Black,
                                        alpha = 0.055f,
                                        cornerRadiusPx = r,
                                    )
                                }
                                drawRoundRect(
                                    color = activeInnerCapsuleColor,
                                    topLeft = Offset(pillLeft, insetPx),
                                    size = Size(pillWidth, pillH),
                                    cornerRadius = CornerRadius(r, r),
                                )
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { kind ->
                        key(kind) {
                            val isSelected = effectiveHighlightedKind == kind
                            val selectProgressState = animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0f,
                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
                                label = "annotTabSelectProgress_${kind.name}",
                            )
                            val count = when (kind) {
                                StatsAnnotationFilterKind.Bookmark -> summary.bookmarkCount
                                StatsAnnotationFilterKind.Highlight,
                                StatsAnnotationFilterKind.All -> summary.highlightCount
                                StatsAnnotationFilterKind.Note -> summary.noteCount
                            }
                            val tabInteraction = remember(kind) { MutableInteractionSource() }
                            val isTabPressed by tabInteraction.collectIsPressedAsState()
                            val tabPressScale by animateFloatAsState(
                                targetValue = if (isTabPressed && !isDraggingThumb) 0.95f else 1f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
                                label = "annotTabPressScale_${kind.name}",
                            )
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) selectedPillTextColor else unselectedPillTextColor,
                                animationSpec = tween(durationMillis = if (powerSave) 0 else 200),
                                label = "annotTabTextColor_${kind.name}",
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .semantics { contentDescription = kind.label }
                                    .onPlaced { coords ->
                                        tabBounds[kind] = coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .graphicsLayer {
                                        scaleX = tabPressScale
                                        scaleY = tabPressScale
                                    }
                                    .clickable(
                                        interactionSource = tabInteraction,
                                        indication = null,
                                    ) {
                                        if (effectiveSelectedKind != kind) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelectKind(kind)
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        val s = 1f + 0.025f * selectProgressState.value
                                        scaleX = s
                                        scaleY = s
                                    },
                                ) {
                                    Text(
                                        text = "${kind.label} $count",
                                        color = textColor,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        style = TabularNumStyle,
                                        maxLines = 1,
                                        softWrap = false,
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

@Composable
private fun StatsAnnotationsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    focusRequester: FocusRequester,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    accentColor: Color,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val searchInteraction = remember { MutableInteractionSource() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = null,
                isInteractive = false,
                showContrastBorder = true,
                shadowScale = 0.75f,
                suspendVitroBlur = powerSave,
                showFingerHighlight = false,
            )
            .clickable(
                interactionSource = searchInteraction,
                indication = null,
                onClick = { runCatching { focusRequester.requestFocus() } },
            )
            .padding(horizontal = 14.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = palette.text.copy(alpha = if (palette.isLight) 0.56f else 0.65f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "搜索摘录、想法、书名或章节…",
                    color = palette.text.copy(alpha = if (palette.isLight) 0.45f else 0.52f),
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accentColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus(force = true)
                        softwareKeyboardController?.hide()
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.72f),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.72f),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(palette.text.copy(alpha = if (palette.isLight) 0.12f else 0.18f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onQueryChange("") },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清空搜索",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Text(
            text = "收起",
            color = accentColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun StatsHighlightColorDotRow(
    selectedColorIndex: Int?,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    onToggleColor: (Int) -> Unit,
) {
    val labelInk = if (isDark) Color(0xFFAEB3C4) else Color(0xFF565B6C)
    val ringColor = if (isDark) Color.White.copy(alpha = 0.90f) else Color(0xFF14161F).copy(alpha = 0.80f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            STATS_HIGHLIGHT_SWATCHES.forEach { swatch ->
                val isSelected = selectedColorIndex == swatch.index
                val dotScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.14f else 1f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                    label = "statsHighlightDotScale_${swatch.index}",
                )
                val semantic = colorSemantics[swatch.argb]?.takeIf { it.isNotBlank() } ?: swatch.label
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .clip(CircleShape)
                        .then(
                            if (isSelected) Modifier.border(1.8.dp, ringColor, CircleShape)
                            else Modifier,
                        )
                        .glassPressable(
                            onClick = { onToggleColor(swatch.index) },
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            haptic = null,
                            isDarkSurface = isDark,
                            contentDescription = "按${semantic}筛选",
                        )
                        .padding(3.5.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(swatch.argb)),
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color(0xFF12131A),
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }
        val activeColorLabel = selectedColorIndex
            ?.let { idx -> STATS_HIGHLIGHT_SWATCHES.getOrNull(idx) }
            ?.let { sw -> colorSemantics[sw.argb]?.takeIf { it.isNotBlank() } ?: sw.label }
            ?: "全部颜色"
        Text(
            text = activeColorLabel,
            color = if (selectedColorIndex != null) palette.accentText else labelInk,
            fontSize = 11.5.sp,
            fontWeight = if (selectedColorIndex != null) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatsTextAnnotationMasonryCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    isActionHighlighted: Boolean = false,
    isHeroProxy: Boolean = false,
    slotAlphaProvider: () -> Float = { 1f },
    onMeasuredBounds: (Rect) -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val accentColor = remember(item.highlightColorArgb, item.kind, palette.primary, palette.primarySoft, isDark) {
        item.highlightColorArgb?.let { Color(it) }
            ?: if (isDark) lerpColor(palette.primarySoft, Color.White, 0.14f) else palette.primary
    }
    val kindBadgeText = remember(item.kind, item.highlightColorArgb, item.annotationStyle, colorSemantics) {
        when (item.kind) {
            StatsAnnotationItemKind.Bookmark -> "书签"
            StatsAnnotationItemKind.Highlight ->
                item.highlightColorArgb?.let { resolveStatsHighlightLabel(it, colorSemantics) } ?: "划线"
            StatsAnnotationItemKind.Note -> "想法"
        }
    }
    val timeText = remember(item.createdAtMillis, nowMillis) {
        formatWallRelativeTime(item.createdAtMillis, nowMillis)
    }
    val fallbackSpineColor = remember(item.book.id, palette.primary, isDark) {
        resolveBookSpineColor(item.book, palette.primary, isDark)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = if (isHeroProxy) {
            Modifier
                .fillMaxWidth()
                .padding(12.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = slotAlphaProvider() }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onMeasuredBounds(coords.boundsInRoot())
                }
                .clip(cardShape)
                .background(cardBgColor)
                .then(
                    if (isActionHighlighted) {
                        Modifier.border(
                            width = 1.25.dp,
                            color = palette.primary.copy(alpha = if (isDark) 0.72f else 0.56f),
                            shape = cardShape,
                        )
                    } else {
                        Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
                    },
                )
                .glassPressable(
                    onClick = onClick,
                    shape = cardShape,
                    tier = GlassPressTier.Row,
                    isDarkSurface = isDark,
                    onLongPressStart = { onLongPress() },
                    longPressDelayMs = 360L,
                )
                .padding(12.dp)
        },
    ) {
        // Header row: kind pill + relative timestamp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (isDark) 0.18f else 0.13f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = kindBadgeText,
                    color = if (isDark) lerpColor(accentColor, Color.White, 0.32f) else lerpColor(accentColor, Color(0xFF14161F), 0.36f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
            Text(
                text = timeText,
                color = subtleText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }

        // Optional custom bookmark title
        if (!item.customTitle.isNullOrBlank()) {
            Text(
                text = item.customTitle,
                color = primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
            )
        }

        // Main quote / bookmark snippet with left 3dp fluorescent accent bar
        val displayExcerpt = item.excerptText.ifBlank {
            val pct = com.squartor.reader.model.formatReadingProgressPercent(item.progress)
            "${item.chapterTitle} · $pct%"
        }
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
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = displayExcerpt,
                color = primaryText.copy(alpha = if (isDark) 0.94f else 0.92f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // Optional thought / note callout box
        if (!item.noteText.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isDark) accentColor.copy(alpha = 0.13f) else accentColor.copy(alpha = 0.10f),
                    )
                    .padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = if (isDark) lerpColor(accentColor, Color.White, 0.30f) else lerpColor(accentColor, Color(0xFF14161F), 0.35f),
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(12.dp),
                )
                Text(
                    text = item.noteText,
                    color = if (isDark) Color(0xFFEAECEF) else Color(0xFF272A36),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Footer: mini book cover + book title & chapter caption
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 20.dp, height = 28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(fallbackSpineColor)
                    .border(
                        width = 0.5.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(4.dp),
                    ),
            ) {
                if (bookCoverThumb != null) {
                    Image(
                        bitmap = bookCoverThumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.84f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = item.bookTitle,
                    color = secondaryText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                Text(
                    text = item.chapterTitle,
                    color = subtleText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}

@Composable
private fun StatsMangaBookmarkMasonryCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryText: Color,
    secondaryText: Color,
    isActionHighlighted: Boolean = false,
    isHeroProxy: Boolean = false,
    preloadedPageThumb: ImageBitmap? = null,
    slotAlphaProvider: () -> Float = { 1f },
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    onPageThumbReady: ((ImageBitmap?) -> Unit)? = null,
    onMeasuredBounds: (Rect) -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val pageThumb by produceState<ImageBitmap?>(
        initialValue = preloadedPageThumb,
        item.book.id,
        item.chapterIndex,
        item.pageIndex,
        resolveMangaBookmarkThumb,
        preloadedPageThumb,
    ) {
        if (preloadedPageThumb != null) {
            value = preloadedPageThumb
        } else if (resolveMangaBookmarkThumb != null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    resolveMangaBookmarkThumb(item.book, item.chapterIndex, item.pageIndex)
                }.getOrNull()
            }
            value = loaded
            onPageThumbReady?.invoke(loaded)
        }
    }
    val fallbackSpineColor = remember(item.book.id, palette.primary, isDark) {
        resolveBookSpineColor(item.book, palette.primary, isDark)
    }
    val pageNumber = item.chapterIndex + 1
    val progressPct = (item.progress * 100.0).roundToInt().coerceIn(0, 100)
    val timeText = remember(item.createdAtMillis, nowMillis) {
        formatWallRelativeTime(item.createdAtMillis, nowMillis)
    }

    Column(
        modifier = if (isHeroProxy) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = slotAlphaProvider() }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onMeasuredBounds(coords.boundsInRoot())
                }
                .clip(cardShape)
                .background(cardBgColor)
                .then(
                    if (isActionHighlighted) {
                        Modifier.border(
                            width = 1.25.dp,
                            color = palette.primary.copy(alpha = if (isDark) 0.72f else 0.56f),
                            shape = cardShape,
                        )
                    } else {
                        Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
                    },
                )
                .glassPressable(
                    onClick = onClick,
                    shape = cardShape,
                    tier = GlassPressTier.Row,
                    isDarkSurface = isDark,
                    onLongPressStart = { onLongPress() },
                    longPressDelayMs = 360L,
                )
        },
    ) {
        // Tall portrait manga page thumbnail + corner page bookmark badge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .background(fallbackSpineColor),
        ) {
            val previewBmp = pageThumb ?: bookCoverThumb
            if (previewBmp != null) {
                Image(
                    bitmap = previewBmp,
                    contentDescription = "${item.bookTitle} 第 ${pageNumber} 页",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(fallbackSpineColor, Color(0xFF171A24)),
                            ),
                        ),
                ) {
                    Text(
                        text = "P.${String.format(Locale.US, "%03d", pageNumber)}",
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        style = TabularNumStyle,
                    )
                }
            }

            // Subtle bottom gradient cushion inside thumbnail so edge blends softly
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color(0x7A090B12),
                        ),
                    ),
            )

            // Corner page bookmark badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xB80B0D14))
                    .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 3.5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = palette.primarySoft,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = "P.$pageNumber",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }

            if (pageThumb == null && bookCoverThumb != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x9E0B0D14))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "第 $pageNumber 页",
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularNumStyle,
                    )
                }
            }
        }

        // Caption strip below manga thumbnail
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            Text(
                text = item.customTitle ?: item.bookTitle,
                color = primaryText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "第 $pageNumber 页 · $progressPct%",
                    color = secondaryText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                Text(
                    text = timeText,
                    color = secondaryText.copy(alpha = 0.78f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}

@Composable
private fun StatsAnnotationsEmptyState(
    tabKind: StatsAnnotationFilterKind,
    periodTotalCount: Int,
    granularity: StatsGranularity,
    periodLabel: String,
    hasActiveFilters: Boolean,
    showSwitchToAll: Boolean,
    palette: AppPalette,
    primaryText: Color,
    secondaryText: Color,
    onSwitchToAll: () -> Unit,
    onResetFilters: () -> Unit,
) {
    val isDark = !palette.isLight
    val accent = if (isDark) lerpColor(palette.primarySoft, Color.White, 0.16f) else palette.accentText
    val quoteTint = (if (isDark) palette.primarySoft else palette.primary).copy(alpha = 0.14f)
    val headline = when {
        hasActiveFilters -> "当前筛选下暂无记录"
        periodTotalCount == 0 && granularity == StatsGranularity.All -> "还没有标注或书签"
        periodTotalCount == 0 -> "${periodLabel}暂无标注"
        granularity == StatsGranularity.All -> "还没有${tabKind.label}"
        else -> "${periodLabel}暂无${tabKind.label}"
    }
    val hint = if (hasActiveFilters) {
        "调整搜索词或筛选条件即可查看其他摘录"
    } else {
        "阅读时划词或添加书签，会汇聚到这里"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
    ) {
        Text(
            text = "“",
            color = quoteTint,
            fontSize = 64.sp,
            lineHeight = 48.sp,
            fontWeight = FontWeight.Light,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = headline,
            color = primaryText,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hint,
            color = secondaryText.copy(alpha = 0.85f),
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.widthIn(max = 260.dp),
        )
        if (showSwitchToAll) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onSwitchToAll,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "查看全部时间 ›",
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        } else if (hasActiveFilters) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onResetFilters,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "重置筛选",
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}
