package com.squartor.reader.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.semantics
import com.squartor.reader.comic.WebComicStreamEngine
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.CbzStreamEngine
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.MobiStreamEngine
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.decodeReaderImageBitmap
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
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
 * Canonical 4-color pure fluorescent highlighter palette matching `SquartorHighlightPalette` in Reader.
 */
internal val STATS_HIGHLIGHT_SWATCHES: List<StatsHighlightColorSwatch> = listOf(
    StatsHighlightColorSwatch(0, 0xFFE8B04B.toInt(), "暖黄"),
    StatsHighlightColorSwatch(1, 0xFF8DB580.toInt(), "浅绿"),
    StatsHighlightColorSwatch(2, 0xFF6FA8DC.toInt(), "天蓝"),
    StatsHighlightColorSwatch(3, 0xFFE39AAE.toInt(), "柔粉"),
)

private val LEGACY_HIGHLIGHT_COLOR_INDEX_MAP: Map<Int, Int> = mapOf(
    0xFFE8B04B.toInt() to 0,
    0xFF8DB580.toInt() to 1,
    0xFF7CB88E.toInt() to 1, // legacy green
    0xFF6FA8DC.toInt() to 2,
    0xFFE39AAE.toInt() to 3,
    0xFFE07A7A.toInt() to 3, // legacy coral/red
    0xFFA59BD8.toInt() to 2, // legacy purple mapped safely to nearest cool swatch
    0xFFA98CD8.toInt() to 2,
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

@Immutable
internal data class StatsAnnotationBookGroup(
    val book: BookEntry,
    val bookTitle: String,
    val isMangaBook: Boolean,
    val isMangaBookmarkOnly: Boolean,
    val items: List<StatsAnnotationWallItem>,
    val latestCreatedAtMillis: Long,
) {
    val key: String get() = "book_group_${book.id}"
}

internal fun groupAnnotationItemsByBook(
    items: List<StatsAnnotationWallItem>,
): List<StatsAnnotationBookGroup> {
    if (items.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, MutableList<StatsAnnotationWallItem>>()
    for (item in items) {
        grouped.getOrPut(item.book.id) { ArrayList() }.add(item)
    }
    return grouped.values.map { bookItems ->
        val first = bookItems.first()
        val latestTs = bookItems.maxOf { it.createdAtMillis }
        StatsAnnotationBookGroup(
            book = first.book,
            bookTitle = first.bookTitle,
            isMangaBook = first.isMangaBook,
            isMangaBookmarkOnly = first.isMangaBook && bookItems.all { it.kind == StatsAnnotationItemKind.Bookmark },
            items = bookItems,
            latestCreatedAtMillis = latestTs,
        )
    }
}

internal const val STATS_TODAY_BENTO_WIDE_WEIGHT = 0.55f
internal const val STATS_TODAY_BENTO_NARROW_WEIGHT = 0.45f
internal const val STATS_TODAY_BENTO_ROW_HEIGHT_DP = 236f

internal data class StatsTodayBentoRow(
    val rowIndex: Int,
    val left: StatsAnnotationBookGroup,
    val right: StatsAnnotationBookGroup?,
    val leftWeight: Float,
    val rightWeight: Float,
)

/**
 * Arranges grouped book cards into Apple App Store Today's alternating Z-zigzag equal-height
 * two-column Bento rows (`55:45` on even rows, `45:55` on odd rows).
 */
internal fun buildStatsTodayBentoRows(
    groups: List<StatsAnnotationBookGroup>,
): List<StatsTodayBentoRow> = groups.chunked(2).mapIndexed { rowIdx, pair ->
    val leftIsWide = rowIdx % 2 == 0
    val leftWeight = if (leftIsWide) STATS_TODAY_BENTO_WIDE_WEIGHT else STATS_TODAY_BENTO_NARROW_WEIGHT
    val rightWeight = if (leftIsWide) STATS_TODAY_BENTO_NARROW_WEIGHT else STATS_TODAY_BENTO_WIDE_WEIGHT
    StatsTodayBentoRow(
        rowIndex = rowIdx,
        left = pair[0],
        right = pair.getOrNull(1),
        leftWeight = leftWeight,
        rightWeight = rightWeight,
    )
}

internal fun resolveMangaBookmarkDisplayPageNumber(item: StatsAnnotationWallItem): Int =
    if (item.pageCount > 1) item.pageIndex + 1 else item.chapterIndex + 1

internal fun formatMangaBookmarkPageLabel(item: StatsAnnotationWallItem): String =
    "第 ${resolveMangaBookmarkDisplayPageNumber(item)} 页"

internal fun pickBookmarkImageSrc(imageSrcs: List<String>, pageIndex: Int): String? {
    if (imageSrcs.isEmpty()) return null
    val idx = pageIndex.coerceAtLeast(0)
    return imageSrcs.getOrNull(idx) ?: imageSrcs.firstOrNull()
}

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
    val cleanedTitleByBookId = HashMap<String, String>(16)

    for (book in books) {
        val bookAnnotations = annotationsByBook[book.id]
        if (book.bookmarks.isEmpty() && bookAnnotations.isNullOrEmpty()) continue
        var cleanedTitle: String? = null
        var isMangaComputed = false
        var isManga = false
        var bookPeriodCount = 0

        for (bm in book.bookmarks) {
            if (!inPeriod(bm.createdAtMillis)) continue
            if (cleanedTitle == null) {
                cleanedTitle = cleanBookTitle(book.title)
                cleanedTitleByBookId[book.id] = cleanedTitle
                bookById[book.id] = book
            }
            if (!isMangaComputed) {
                isManga = isLikelyMangaBookEntry(book)
                isMangaComputed = true
            }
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

        if (!bookAnnotations.isNullOrEmpty()) {
            for (ann in bookAnnotations) {
                val ts = if (ann.updatedAtMillis > 0L) maxOf(ann.updatedAtMillis, ann.createdAtMillis) else ann.createdAtMillis
                if (!inPeriod(ts)) continue
                if (cleanedTitle == null) {
                    cleanedTitle = cleanBookTitle(book.title)
                    cleanedTitleByBookId[book.id] = cleanedTitle
                    bookById[book.id] = book
                }
                if (!isMangaComputed) {
                    isManga = isLikelyMangaBookEntry(book)
                    isMangaComputed = true
                }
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
        }

        if (bookPeriodCount > 0) {
            periodCountByBookId[book.id] = (periodCountByBookId[book.id] ?: 0) + bookPeriodCount
        }
    }

    val availableBooks = periodCountByBookId.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { cleanedTitleByBookId[it.key] ?: "" },
        )
        .mapNotNull { bookById[it.key] }

    return filterPeriodAnnotationsAggregation(
        periodAllItems = allPeriodItems,
        availableBooks = availableBooks,
        filterKind = filterKind,
        highlightColorIndex = highlightColorIndex,
        bookIdFilter = bookIdFilter,
        sortOrder = sortOrder,
        searchQuery = searchQuery,
    )
}

/**
 * Filters and sorts an already-collected period item list in O(N_items), avoiding redundant
 * full-library scans when the caller (e.g. `StatsScreen`) has already aggregated the period.
 */
internal fun filterPeriodAnnotationsAggregation(
    periodAllItems: List<StatsAnnotationWallItem>,
    availableBooks: List<BookEntry>,
    filterKind: StatsAnnotationFilterKind = StatsAnnotationFilterKind.All,
    highlightColorIndex: Int? = null,
    bookIdFilter: String? = null,
    sortOrder: StatsAnnotationSortOrder = StatsAnnotationSortOrder.NewestFirst,
    searchQuery: String = "",
): StatsAnnotationsAggregation {
    val normalizedBookFilter = bookIdFilter?.trim()?.takeIf { it.isNotEmpty() }
    val bookScopedItems = if (normalizedBookFilter == null) {
        periodAllItems
    } else {
        periodAllItems.filter { it.book.id == normalizedBookFilter }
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
                    val customSemantic = item.highlightColorArgb?.let { colorSemantics[it]?.trim()?.takeIf { lbl -> lbl.isNotEmpty() } }
                    val styleLbl = item.annotationStyle?.label ?: "荧光"
                    when {
                        !customSemantic.isNullOrBlank() -> "$customSemantic · $styleLbl"
                        item.kind == StatsAnnotationItemKind.Note -> "想法 · $styleLbl"
                        else -> styleLbl
                    }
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

internal fun formatWallRelativeTime(createdAtMillis: Long, nowMillis: Long): String {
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

private const val STATS_MANGA_THUMB_MEM_CACHE_MAX = 48
private val statsMangaThumbMemCacheLock = Any()
private val statsMangaThumbMemCache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
        size > STATS_MANGA_THUMB_MEM_CACHE_MAX
}

private fun statsMangaThumbCacheKey(bookId: String, chapterIndex: Int, pageIndex: Int): String =
    "$bookId:$chapterIndex:$pageIndex"

internal fun peekCachedStatsMangaBookmarkThumb(
    bookId: String,
    chapterIndex: Int,
    pageIndex: Int,
): ImageBitmap? = synchronized(statsMangaThumbMemCacheLock) {
    statsMangaThumbMemCache[statsMangaThumbCacheKey(bookId, chapterIndex, pageIndex)]
}

private fun putCachedStatsMangaBookmarkThumb(
    bookId: String,
    chapterIndex: Int,
    pageIndex: Int,
    bitmap: ImageBitmap,
) {
    synchronized(statsMangaThumbMemCacheLock) {
        statsMangaThumbMemCache[statsMangaThumbCacheKey(bookId, chapterIndex, pageIndex)] = bitmap
    }
}

/**
 * Resolves the actual bookmarked manga page thumbnail across all supported formats
 * (`epub`, `cbz`, `webComic`, `pdf`, `mobi`), honoring [pageIndex] for multi-page chapters.
 * Returns `null` when unavailable so the UI displays a clean page placeholder instead of the cover.
 */
internal suspend fun resolveStatsMangaBookmarkThumb(
    book: BookEntry,
    chapterIndex: Int,
    pageIndex: Int,
): ImageBitmap? {
    peekCachedStatsMangaBookmarkThumb(book.id, chapterIndex, pageIndex)?.let { return it }
    return withContext(Dispatchers.IO) {
        if (book.chapters.isEmpty() && book.format != BookFormat.pdf) return@withContext null
        runCatching {
            val safeChapter = if (book.chapters.isNotEmpty()) {
                chapterIndex.coerceIn(0, book.chapters.lastIndex)
            } else {
                chapterIndex.coerceAtLeast(0)
            }
            if (book.format == BookFormat.pdf) {
                val chPath = book.chapters.getOrNull(safeChapter)?.filePath?.trim().orEmpty()
                val pdfUri = when {
                    chPath.startsWith("sq-pdf://", ignoreCase = true) ||
                        chPath.startsWith("sq-pdf-thumb://", ignoreCase = true) -> chPath
                    else -> {
                        val src = book.sourceUri?.takeIf { it.isNotBlank() } ?: book.sourcePath
                        if (src.isBlank()) return@runCatching null
                        "sq-pdf://$src#$safeChapter"
                    }
                }
                return@runCatching (
                    ReaderImageCache.getBitmap(pdfUri)
                        ?: com.squartor.reader.data.PdfStreamEngine.renderThumbForUri(pdfUri, targetWidthPx = 1080)
                            ?.also { ReaderImageCache.putBitmap(pdfUri, it) }
                    )?.also { putCachedStatsMangaBookmarkThumb(book.id, chapterIndex, pageIndex, it) }
            }

            val ch = book.chapters[safeChapter]
            val preloadedSrcs = ReaderPreloadCache.getBlocks(book.id, safeChapter)
                ?.mapNotNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                }
                .orEmpty()

            val imageSrcs: List<String> = if (preloadedSrcs.isNotEmpty()) {
                preloadedSrcs
            } else {
                val rawBlocks = when (book.format) {
                    BookFormat.epub -> {
                        val managedEpub = book.bookDir.takeIf { it.isNotBlank() }?.let { File(it, "book.epub") }
                        val fallbackEpub = when {
                            book.sourcePath.isNotBlank() -> book.sourcePath
                            !book.sourceUri.isNullOrBlank() -> book.sourceUri
                            managedEpub?.exists() == true -> managedEpub.absolutePath
                            else -> ""
                        }
                        EpubStreamEngine.readChapterBlocks(
                            chapter = ch,
                            fallbackEpubPath = fallbackEpub,
                        )
                    }
                    BookFormat.cbz -> CbzStreamEngine.readChapterBlocks(
                        chapter = ch,
                        fallbackCbzPath = book.sourcePath,
                        fallbackBookDir = book.bookDir,
                        fallbackSourceUri = book.sourceUri,
                    )
                    BookFormat.webComic -> WebComicStreamEngine.readChapterBlocks(book, ch)
                    BookFormat.mobi -> MobiStreamEngine.readChapterBlocks(
                        chapter = ch,
                        fallbackMobiPath = book.sourcePath,
                        fallbackBookDir = book.bookDir,
                        fallbackSourceUri = book.sourceUri,
                    )
                    else -> emptyList()
                }
                rawBlocks.mapNotNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                }
            }

            val imgSrc = pickBookmarkImageSrc(imageSrcs, pageIndex) ?: return@runCatching null
            (
                ReaderImageCache.getBitmap(imgSrc)
                    ?: decodeReaderImageBitmap(imgSrc) { src ->
                        when {
                            src.startsWith("sq-epub://", ignoreCase = true) -> EpubStreamEngine.readEpubImageBytes(src)
                            src.startsWith("sq-cbz://", ignoreCase = true) -> CbzStreamEngine.readCbzImageBytes(src)
                            src.startsWith("sq-webcomic://", ignoreCase = true) -> WebComicStreamEngine.readWebComicImageBytes(src)
                            src.startsWith("sq-mobi://", ignoreCase = true) -> MobiStreamEngine.readMobiImageBytes(src)
                            else -> null
                        }
                    }
                )?.also { putCachedStatsMangaBookmarkThumb(book.id, chapterIndex, pageIndex, it) }
        }.getOrNull()
    }
}
