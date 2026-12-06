package com.squartor.reader.ui.screens

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27LiquidSegmentedPill
import com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar
import com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.reader.ReaderGalleryThumbCache
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Filter tab options for the Stats Annotations Wall (`全书书签与标注统计墙`).
 */
internal enum class StatsAnnotationFilterKind(val label: String) {
    All("全部"),
    Bookmark("书签"),
    Highlight("划线"),
    Note("想法"),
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
    val filteredItems = bookScopedItems
        .filter { item ->
            val kindOk = when (filterKind) {
                StatsAnnotationFilterKind.All -> true
                StatsAnnotationFilterKind.Bookmark -> item.kind == StatsAnnotationItemKind.Bookmark
                StatsAnnotationFilterKind.Highlight ->
                    item.kind == StatsAnnotationItemKind.Highlight || item.kind == StatsAnnotationItemKind.Note
                StatsAnnotationFilterKind.Note -> item.kind == StatsAnnotationItemKind.Note
            }
            if (!kindOk) return@filter false
            if (validColorIdx != null && filterKind != StatsAnnotationFilterKind.Bookmark) {
                item.kind != StatsAnnotationItemKind.Bookmark && item.highlightColorIndex == validColorIdx
            } else {
                true
            }
        }
        .sortedWith(compareByDescending<StatsAnnotationWallItem> { it.createdAtMillis }.thenBy { it.key })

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
 * - Compact KPI summary strip (`书签 / 划线 / 想法 / 涉及书`) + spring-animated segmented kind filter
 *   (`全部 / 书签 / 划线 / 想法`) + 5-color fluorescent highlighter dots + horizontal book filter chips.
 * - 2-column staggered masonry (`LazyVerticalStaggeredGrid`) rendering rich text highlight/note cards
 *   (fluorescent vertical bar, quote excerpt, soft note callout, mini book cover + chapter caption) and
 *   manga bookmark cards (actual page thumbnail with corner page badge, graceful fallback when unavailable).
 * - Styled crisply across Dark Mode, Light Mode, and all 3 `SurfaceMaterialMode` tiers (`liquidGlass`,
 *   `frostedGlass`, `cleanMinimal`) with zero white-on-white or clipping defects.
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
    @Suppress("UNUSED_PARAMETER") onExportAllMarkdown: ((markdown: String, periodLabel: String) -> Unit)? = null,
    onFilteredItemsChanged: ((List<StatsAnnotationWallItem>) -> Unit)? = null,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val effectiveBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) null else backdrop
    val clipboard = LocalClipboardManager.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val allGridState = rememberLazyStaggeredGridState()
    val bookmarkGridState = rememberLazyStaggeredGridState()
    val highlightGridState = rememberLazyStaggeredGridState()
    val noteGridState = rememberLazyStaggeredGridState()

    var filterKind by remember { mutableStateOf(StatsAnnotationFilterKind.All) }
    var selectedColorIndex by remember { mutableStateOf<Int?>(null) }
    var selectedBookId by remember { mutableStateOf<String?>(null) }

    // Long-press action popover anchor state
    var actionTargetItem by remember { mutableStateOf<StatsAnnotationWallItem?>(null) }
    var actionAnchorBounds by remember { mutableStateOf<Rect?>(null) }

    val aggregation = remember(
        books,
        annotationsByBook,
        granularity,
        periodOffset,
        nowMillis,
        filterKind,
        selectedColorIndex,
        selectedBookId,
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
        )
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

    val kindOptions = remember {
        StatsAnnotationFilterKind.entries.map { it to it.label }
    }
    val isCleanMinimal = surfaceMaterial == SurfaceMaterialMode.cleanMinimal
    // Soft, borderless / whisper-hairline card surfaces matching FrostedSectionCard (SettingsScreen / ShelfScreen)
    val cardBgColor = when {
        isCleanMinimal && !isDark -> Color(0xFFFFFFFF)
        isCleanMinimal && isDark -> Color(0xFF191B22)
        !isDark -> Color.White.copy(alpha = 0.90f)
        else -> Color(0xFF1B1C22).copy(alpha = 0.90f)
    }
    val cardBorderColor = when {
        !isDark -> Color(0xFF10131C).copy(alpha = if (isCleanMinimal) 0.055f else 0.028f)
        else -> Color.White.copy(alpha = if (isCleanMinimal) 0.075f else 0.060f)
    }
    val cardPrimaryText = if (isDark) Color(0xFFF4F6FA) else Color(0xFF14161F)
    val cardSecondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val cardSubtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val heroAnnotationSlotAlpha = LocalHeroAnnotationSlotAlpha.current
    val registerAnnotationHeroSpec = LocalAnnotationHeroSpecRegistrar.current

    val annotationsCanvasBg = if (isDark) palette.unifiedDarkCanvas else palette.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(annotationsCanvasBg),
    ) {
        if (isDark) {
            DitheredDockBottomThemeGlow(
                accentColor = palette.primary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomDockPadding + 84.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topBarPadding + 10.dp),
        ) {
            // Stationary top KPI summary + kind pill + book filter strip (zero vertical jump across tab switches!)
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                StatsAnnotationsKpiCard(
                    summary = aggregation.summary,
                    periodLabel = periodLabel,
                    palette = palette,
                    isDark = isDark,
                    isCleanMinimal = isCleanMinimal,
                    cardBgColor = cardBgColor,
                    cardBorderColor = cardBorderColor,
                )

                // Smooth spring-animated 4-segment kind filter pill (`全部 / 书签 / 划线 / 想法`)
                Ios27LiquidSegmentedPill(
                    options = kindOptions,
                    selected = filterKind,
                    onSelect = { next ->
                        if (next != filterKind) {
                            filterKind = next
                            actionTargetItem = null
                            if (next == StatsAnnotationFilterKind.Bookmark) {
                                selectedColorIndex = null
                            }
                        }
                    },
                    palette = palette,
                    isDarkSurface = isDark,
                    height = 36.dp,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Horizontal book filter chip strip when >= 2 books have annotations in period
                if (aggregation.availableBooks.size > 1) {
                    StatsAnnotationBookFilterRow(
                        availableBooks = aggregation.availableBooks,
                        selectedBookId = selectedBookId,
                        palette = palette,
                        isDark = isDark,
                        onSelectBookId = { nextId ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            selectedBookId = if (selectedBookId == nextId) null else nextId
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Directional horizontal slide across `全部 / 书签 / 划线 / 想法` carrying both the 5-color
            // highlighter strip (non-Bookmark tabs only) and the 2-column masonry / empty state together
            // with zero vertical bounce and zero card shadow clipping (`SizeTransform(clip = false)`).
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
                    .weight(1f),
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
                    )
                }
                val tabGridState = when (tabKind) {
                    StatsAnnotationFilterKind.All -> allGridState
                    StatsAnnotationFilterKind.Bookmark -> bookmarkGridState
                    StatsAnnotationFilterKind.Highlight -> highlightGridState
                    StatsAnnotationFilterKind.Note -> noteGridState
                }

                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    state = tabGridState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 2.dp,
                        bottom = bottomDockPadding + 24.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalItemSpacing = 11.dp,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 5-color fluorescent highlighter strip lives inside the sliding tab pane (non-Bookmark tabs only)
                    if (tabKind != StatsAnnotationFilterKind.Bookmark && tabAggregation.summary.highlightCount > 0) {
                        item(key = "annotations_color_dots_${tabKind.name}", span = StaggeredGridItemSpan.FullLine) {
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

                    if (tabAggregation.items.isEmpty()) {
                        item(key = "annotations_empty_state_${tabKind.name}", span = StaggeredGridItemSpan.FullLine) {
                            val hasActiveFilters = tabKind != StatsAnnotationFilterKind.All ||
                                tabColorIdx != null ||
                                selectedBookId != null
                            StatsAnnotationsEmptyStateCard(
                                periodLabel = periodLabel,
                                hasActiveFilters = hasActiveFilters,
                                palette = palette,
                                cardBgColor = cardBgColor,
                                cardBorderColor = cardBorderColor,
                                primaryText = cardPrimaryText,
                                secondaryText = cardSecondaryText,
                                onResetFilters = {
                                    filterKind = StatsAnnotationFilterKind.All
                                    selectedColorIndex = null
                                    selectedBookId = null
                                },
                            )
                        }
                    } else {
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
                                    isCleanMinimal = isCleanMinimal,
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
                                                cardBgColor = cardBgColor,
                                                cardBorderColor = cardBorderColor,
                                                showBorder = isDark || isCleanMinimal,
                                                renderContent = {
                                                    StatsMangaBookmarkMasonryCard(
                                                        item = item,
                                                        bookCoverThumb = bookThumb,
                                                        nowMillis = nowMillis,
                                                        palette = palette,
                                                        isDark = isDark,
                                                        isCleanMinimal = isCleanMinimal,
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
                                    isCleanMinimal = isCleanMinimal,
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
                                                cardBgColor = cardBgColor,
                                                cardBorderColor = cardBorderColor,
                                                showBorder = isDark || isCleanMinimal,
                                                renderContent = {
                                                    StatsTextAnnotationMasonryCard(
                                                        item = item,
                                                        bookCoverThumb = bookThumb,
                                                        nowMillis = nowMillis,
                                                        colorSemantics = colorSemantics,
                                                        palette = palette,
                                                        isDark = isDark,
                                                        isCleanMinimal = isCleanMinimal,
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
        )
    }
}

@Composable
private fun StatsAnnotationsKpiCard(
    summary: StatsAnnotationsSummary,
    periodLabel: String,
    palette: AppPalette,
    isDark: Boolean,
    isCleanMinimal: Boolean,
    cardBgColor: Color,
    cardBorderColor: Color,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val primaryInk = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
    val subInk = if (isDark) Color(0xFFA7ACBE) else Color(0xFF5A5F72)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    val kpiAccent = if (isDark) lerpColor(palette.primarySoft, Color.White, 0.16f) else palette.accentText

    val surfaceModifier = Modifier
        .fillMaxWidth()
        .then(
            if (isCleanMinimal) {
                Modifier.shadow(
                    elevation = if (isDark) 3.dp else 2.dp,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.20f else 0.045f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.06f),
                )
            } else {
                Modifier
            },
        )
        .clip(cardShape)
        .background(cardBgColor)
        .then(
            if (isDark || isCleanMinimal) {
                Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
            } else {
                Modifier
            },
        )

    Box(modifier = surfaceModifier) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalKyantBackdrop provides null,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(kpiAccent),
                        )
                        Text(
                            text = "${periodLabel}书签与标注",
                            color = primaryInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatsKpiMetricCell(
                        value = summary.bookmarkCount,
                        label = "书签",
                        valueColor = primaryInk,
                        labelColor = subInk,
                        modifier = Modifier.weight(1f),
                    )
                    Box(modifier = Modifier.width(0.8.dp).fillMaxHeight(0.65f).background(dividerColor))
                    StatsKpiMetricCell(
                        value = summary.highlightCount,
                        label = "划线",
                        valueColor = primaryInk,
                        labelColor = subInk,
                        modifier = Modifier.weight(1f),
                    )
                    Box(modifier = Modifier.width(0.8.dp).fillMaxHeight(0.65f).background(dividerColor))
                    StatsKpiMetricCell(
                        value = summary.noteCount,
                        label = "想法",
                        valueColor = kpiAccent,
                        labelColor = subInk,
                        modifier = Modifier.weight(1f),
                    )
                    Box(modifier = Modifier.width(0.8.dp).fillMaxHeight(0.65f).background(dividerColor))
                    StatsKpiMetricCell(
                        value = summary.bookCount,
                        label = "涉及书",
                        valueColor = primaryInk,
                        labelColor = subInk,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsKpiMetricCell(
    value: Int,
    label: String,
    valueColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.padding(vertical = 2.dp),
    ) {
        Text(
            text = value.toString(),
            color = valueColor,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
        )
        Text(
            text = label,
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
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
private fun StatsAnnotationBookFilterRow(
    availableBooks: List<BookEntry>,
    selectedBookId: String?,
    palette: AppPalette,
    isDark: Boolean,
    onSelectBookId: (String?) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "book_filter_all") {
            StatsBookFilterChip(
                label = "全部书籍",
                selected = selectedBookId == null,
                palette = palette,
                isDark = isDark,
                onClick = { onSelectBookId(null) },
            )
        }
        items(items = availableBooks, key = { "book_filter_${it.id}" }) { book ->
            StatsBookFilterChip(
                label = cleanBookTitle(book.title).displayAppZh(),
                selected = selectedBookId == book.id,
                palette = palette,
                isDark = isDark,
                onClick = { onSelectBookId(book.id) },
            )
        }
    }
}

@Composable
private fun StatsBookFilterChip(
    label: String,
    selected: Boolean,
    palette: AppPalette,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> palette.primary.copy(alpha = if (isDark) 0.30f else 0.14f)
            isDark -> Color.White.copy(alpha = 0.08f)
            else -> Color.Black.copy(alpha = 0.055f)
        },
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "statsBookChipBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> palette.accentText.copy(alpha = if (isDark) 0.55f else 0.38f)
            isDark -> Color.White.copy(alpha = 0.10f)
            else -> Color.Black.copy(alpha = 0.07f)
        },
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "statsBookChipBorder",
    )
    val textColor by animateColorAsState(
        targetValue = when {
            selected -> if (isDark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
            isDark -> Color(0xFFD5D9E6)
            else -> Color(0xFF3E4250)
        },
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "statsBookChipText",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(width = 0.7.dp, color = borderColor, shape = CircleShape)
            .glassPressable(
                onClick = onClick,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                haptic = null,
                isDarkSurface = isDark,
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
    isCleanMinimal: Boolean,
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
                .then(
                    if (isCleanMinimal) {
                        Modifier.shadow(
                            elevation = if (isDark) 3.dp else 2.dp,
                            shape = cardShape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.18f else 0.045f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.22f else 0.055f),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(cardShape)
                .background(cardBgColor)
                .then(
                    when {
                        isActionHighlighted -> Modifier.border(
                            width = 1.25.dp,
                            color = palette.primary.copy(alpha = if (isDark) 0.72f else 0.56f),
                            shape = cardShape,
                        )
                        isDark || isCleanMinimal -> Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
                        else -> Modifier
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
                fontSize = 13.sp,
                lineHeight = 19.sp,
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
    isCleanMinimal: Boolean,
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
                .then(
                    if (isCleanMinimal) {
                        Modifier.shadow(
                            elevation = if (isDark) 3.dp else 2.dp,
                            shape = cardShape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.18f else 0.045f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.22f else 0.055f),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(cardShape)
                .background(cardBgColor)
                .then(
                    when {
                        isActionHighlighted -> Modifier.border(
                            width = 1.25.dp,
                            color = palette.primary.copy(alpha = if (isDark) 0.72f else 0.56f),
                            shape = cardShape,
                        )
                        isDark || isCleanMinimal -> Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
                        else -> Modifier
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
private fun StatsAnnotationsEmptyStateCard(
    periodLabel: String,
    hasActiveFilters: Boolean,
    palette: AppPalette,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryText: Color,
    secondaryText: Color,
    onResetFilters: () -> Unit,
) {
    val isDark = !palette.isLight
    val shape = RoundedCornerShape(22.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .clip(shape)
            .background(cardBgColor)
            .then(
                if (isDark) Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = shape)
                else Modifier,
            )
            .padding(horizontal = 24.dp, vertical = 32.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Bookmark,
            contentDescription = null,
            tint = palette.accentText.copy(alpha = 0.72f),
            modifier = Modifier.size(30.dp),
        )
        Text(
            text = if (hasActiveFilters) "当前筛选下暂无标注" else "${periodLabel}还没有书签或划线记录",
            color = primaryText,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (hasActiveFilters) {
                "可以切换荧光色或重置筛选查看全部摘录"
            } else {
                "在阅读时添加书签或长按划词记录想法，它们会汇聚在这里"
            },
            color = secondaryText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        )
        if (hasActiveFilters) {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = if (isDark) 0.24f else 0.12f))
                    .glassPressable(
                        onClick = onResetFilters,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = "重置筛选",
                    color = palette.accentText,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(12.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}
