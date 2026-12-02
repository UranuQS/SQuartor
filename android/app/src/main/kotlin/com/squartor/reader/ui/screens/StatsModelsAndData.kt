package com.squartor.reader.ui.screens

import android.graphics.Camera as AndroidCamera3D
import android.graphics.Matrix as AndroidMatrix
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27LiquidSegmentedPill
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27DockRestingPillStrokeColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Shared tabular numeral style used by StatsScreen & SettingsScreen. */
internal val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")

/** Shared subtle hairline divider kept for SettingsScreen grouped rows. */
@Composable
internal fun Ios27GroupedDivider(
    palette: AppPalette,
    startIndent: Dp = 52.dp,
    endIndent: Dp = 16.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent, end = endIndent),
        thickness = 0.5.dp,
        color = palette.text.copy(alpha = if (palette.isLight) 0.085f else 0.11f),
    )
}

internal enum class StatsGranularity(val shortLabel: String) {
    Week("周"),
    Month("月"),
    Year("年"),
    All("全部"),
}

@Immutable
internal data class SpineBookSegment(
    val bookId: String,
    val bookTitle: String,
    val seconds: Int,
    val fraction: Float,
    val color: Color,
)

@Immutable
internal data class DaySpineItem(
    val key: String,
    val axisLabel: String?,
    val isTodayLabel: Boolean,
    val scrubDateLabel: String,
    val totalSeconds: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
    val segments: List<SpineBookSegment>,
) {
    val leadBookTitle: String? get() = segments.firstOrNull()?.bookTitle
    val bookIds: Set<String> get() = segments.mapTo(HashSet()) { it.bookId }
}

@Immutable
internal data class PosterWallBookUnit(
    val id: String,
    val displayTitle: String,
    val author: String,
    val leadBook: BookEntry,
    val memberBooks: List<BookEntry>,
    val memberBookIds: Set<String>,
    val seconds: Int,
    val share: Float,
    val spineColor: Color,
) {
    val volumeCount: Int get() = memberBooks.size
    val avgProgress: Double
        get() = if (memberBooks.isEmpty()) 0.0 else memberBooks.sumOf { it.progress } / memberBooks.size
}

@Immutable
internal data class PosterWallPeriodSnapshot(
    val granularity: StatsGranularity,
    val periodOffset: Int,
    val periodLabel: String,
    val totalSeconds: Int,
    val spines: List<DaySpineItem>,
    val maxSpineSeconds: Int,
    val rankedSingleBooks: List<PosterWallBookUnit>,
    val rankedSeriesUnits: List<PosterWallBookUnit>,
    val seriesSubUnitsBySeriesId: Map<String, List<PosterWallBookUnit>>,
    val seriesTitleBySeriesId: Map<String, String>,
    val leadBookColor: Color,
    val currentStreakDays: Int,
    val allTimeSeconds: Int,
) {
    fun unitsFor(groupBySeries: Boolean): List<PosterWallBookUnit> =
        if (groupBySeries) rankedSeriesUnits else rankedSingleBooks
}

internal val STATS_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

internal fun dateKeyOf(date: LocalDate): String = date.format(STATS_DATE_FMT)

internal fun secondsForBookOnDate(
    bookStats: Map<String, Map<String, Int>>,
    bookId: String,
    dateKey: String,
): Int {
    bookStats[bookId]?.get(dateKey)?.let { return it }
    bookStats[dateKey]?.get(bookId)?.let { return it }
    return 0
}

internal fun normalizeMatteSpineColor(raw: Color, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(raw.toArgb(), hsl)
    if (isDark) {
        hsl[1] = hsl[1].coerceIn(0.30f, 0.56f)
        hsl[2] = 0.54f
    } else {
        hsl[1] = (hsl[1] * 0.88f).coerceIn(0.24f, 0.52f)
        hsl[2] = 0.44f
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

internal val FALLBACK_POSTER_HUES = listOf(
    Color(0xFF8C3F4D),
    Color(0xFF335E7E),
    Color(0xFF326D57),
    Color(0xFF966835),
    Color(0xFF5D4D87),
    Color(0xFF6B4C3D),
)

internal fun resolveBookSpineColor(
    book: BookEntry?,
    fallbackSeed: Color,
    isDark: Boolean,
): Color {
    val extracted = book?.let { CoverAssetCache.getExtractedCoverColor(it) }
    val raw = extracted ?: if (book != null) {
        val idx = (book.id.hashCode() and 0x7FFFFFFF) % FALLBACK_POSTER_HUES.size
        FALLBACK_POSTER_HUES[idx]
    } else {
        fallbackSeed
    }
    return normalizeMatteSpineColor(raw, isDark = isDark)
}

internal fun computeCurrentStreak(
    dailyTotals: Map<String, Int>,
    today: LocalDate,
): Int {
    var current = 0
    var cursor = today
    if ((dailyTotals[dateKeyOf(cursor)] ?: 0) <= 0) {
        cursor = today.minusDays(1)
    }
    while ((dailyTotals[dateKeyOf(cursor)] ?: 0) > 0) {
        current++
        cursor = cursor.minusDays(1)
    }
    return current
}

internal fun formatPlainDuration(seconds: Int): String {
    if (seconds <= 0) return "0 分钟"
    val totalMin = seconds / 60
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "$h 小时 $m 分钟"
        h > 0 -> "$h 小时"
        totalMin > 0 -> "$totalMin 分钟"
        else -> "$seconds 秒"
    }
}

internal fun formatShortDuration(seconds: Int): String {
    if (seconds <= 0) return "0 分钟"
    val totalMin = seconds / 60
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h}小时${m}分"
        h > 0 -> "${h}小时"
        totalMin > 0 -> "${totalMin}分钟"
        else -> "${seconds}秒"
    }
}

internal fun formatCapsuleDuration(seconds: Int): String {
    if (seconds <= 0) return "0分钟"
    val totalMin = seconds / 60
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h >= 10 -> String.format(Locale.US, "%.1fh", seconds / 3600f)
        h > 0 && m > 0 -> "${h}时${m}分"
        h > 0 -> "${h}小时"
        totalMin > 0 -> "${totalMin}分钟"
        else -> "${seconds}秒"
    }
}

internal fun resolveSeriesGroupKeyAndTitle(book: BookEntry): Pair<String, String> {
    val overrideName = book.seriesOverride?.trim()?.takeIf { it.isNotEmpty() }
    if (overrideName == com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED) {
        return "book:${book.id}" to cleanBookTitle(book.title)
    }
    if (overrideName != null) {
        val normalizedBase = normalizeSeriesBaseTitle(overrideName)
        val normalizedKey = normalizeSeriesKey(normalizedBase)
        return if (normalizedKey.length >= 2) {
            "series:$normalizedKey" to (if (normalizedBase == overrideName) overrideName else normalizedBase)
        } else {
            "series:${normalizeSeriesKey(overrideName)}" to overrideName
        }
    }
    val base = normalizeSeriesBaseTitle(cleanBookTitle(book.title))
    val key = normalizeSeriesKey(base)
    return if (key.length >= 2) {
        "series:$key" to base
    } else {
        "book:${book.id}" to cleanBookTitle(book.title)
    }
}

internal data class LibrarySeriesResolution(
    val seriesKeyByBookId: Map<String, String>,
    val seriesBooksByKey: Map<String, List<BookEntry>>,
    val seriesTitleByKey: Map<String, String>,
)

internal fun resolveLibrarySeriesBuckets(books: List<BookEntry>): LibrarySeriesResolution {
    val buckets = LinkedHashMap<String, MutableList<BookEntry>>()
    val titles = HashMap<String, String>()
    val keyByBookId = HashMap<String, String>(books.size * 2)
    for (b in books) {
        val (sKey, sTitle) = resolveSeriesGroupKeyAndTitle(b)
        buckets.getOrPut(sKey) { ArrayList() }.add(b)
        titles.putIfAbsent(sKey, sTitle)
        keyByBookId[b.id] = sKey
    }

    // Self-heal orphaned single-book stray folder `seriesOverride`s (identical to Shelf `buildShelfBookBlocks`):
    // if a book carries an explicit `seriesOverride` (not `__ungrouped__`) forming a 1-book bucket,
    // AND its natural title series already exists in the library, reunite it back into its natural series.
    val orphanKeysToMerge = ArrayList<Pair<String, String>>()
    for ((sKey, bucketBooks) in buckets) {
        if (bucketBooks.size != 1) continue
        val sole = bucketBooks.first()
        val rawOverride = sole.seriesOverride?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        if (rawOverride == com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED) continue
        val naturalBase = normalizeSeriesBaseTitle(cleanBookTitle(sole.title))
        val naturalNormKey = normalizeSeriesKey(naturalBase)
        val naturalGroupKey = "series:$naturalNormKey"
        if (naturalGroupKey != sKey && naturalNormKey.length >= 2 && buckets.containsKey(naturalGroupKey)) {
            orphanKeysToMerge.add(sKey to naturalGroupKey)
        }
    }
    for ((orphanKey, targetKey) in orphanKeysToMerge) {
        val removed = buckets.remove(orphanKey) ?: continue
        titles.remove(orphanKey)
        buckets[targetKey]?.addAll(removed)
        for (b in removed) {
            keyByBookId[b.id] = targetKey
        }
    }
    return LibrarySeriesResolution(
        seriesKeyByBookId = keyByBookId,
        seriesBooksByKey = buckets,
        seriesTitleByKey = titles,
    )
}

internal fun buildPosterWallSnapshot(
    granularity: StatsGranularity,
    periodOffset: Int,
    today: LocalDate,
    books: List<BookEntry>,
    dailyTotals: Map<String, Int>,
    bookStats: Map<String, Map<String, Int>>,
    palette: AppPalette,
): PosterWallPeriodSnapshot {
    val isDark = !palette.isLight
    val booksById = books.associateBy { it.id }
    val periodBookTotals = HashMap<String, Int>()
    val spines = ArrayList<DaySpineItem>(32)

    fun collectSegmentsForDates(
        dates: List<LocalDate>,
        maxBands: Int,
        accumulateIntoPeriod: Boolean = true,
    ): Pair<Int, List<SpineBookSegment>> {
        var total = 0
        val perBook = HashMap<String, Int>()
        for (d in dates) {
            val dk = dateKeyOf(d)
            val daySec = (dailyTotals[dk] ?: 0).coerceAtLeast(0)
            var matchedBookSum = 0
            for (b in books) {
                val bs = secondsForBookOnDate(bookStats, b.id, dk).coerceAtLeast(0)
                if (bs > 0) {
                    perBook[b.id] = (perBook[b.id] ?: 0) + bs
                    if (accumulateIntoPeriod) {
                        periodBookTotals[b.id] = (periodBookTotals[b.id] ?: 0) + bs
                    }
                    matchedBookSum += bs
                }
            }
            total += maxOf(daySec, matchedBookSum)
        }
        if (total <= 0) return 0 to emptyList()
        if (perBook.isEmpty()) {
            val fallbackBook = books.maxByOrNull { it.lastReadAtMillis ?: 0L }
            return total to listOf(
                SpineBookSegment(
                    bookId = fallbackBook?.id ?: "__default__",
                    bookTitle = fallbackBook?.title?.let(::cleanBookTitle) ?: "阅读",
                    seconds = total,
                    fraction = 1f,
                    color = resolveBookSpineColor(fallbackBook, palette.primary, isDark),
                ),
            )
        }
        val sorted = perBook.entries.sortedByDescending { it.value }.take(maxBands)
        val sumTop = sorted.sumOf { it.value }.coerceAtLeast(1)
        val segs = sorted.map { (bid, sec) ->
            val b = booksById[bid]
            SpineBookSegment(
                bookId = bid,
                bookTitle = b?.title?.let(::cleanBookTitle) ?: "未知书籍",
                seconds = sec,
                fraction = sec.toFloat() / sumTop.toFloat(),
                color = resolveBookSpineColor(b, palette.primary, isDark),
            )
        }
        return total to segs
    }

    val periodLabel: String
    when (granularity) {
        StatsGranularity.Week -> {
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).plusWeeks(periodOffset.toLong())
            val weekDayNames = listOf("一", "二", "三", "四", "五", "六", "日")
            periodLabel = when (periodOffset) {
                0 -> "本周"
                -1 -> "上周"
                else -> {
                    val sunday = monday.plusDays(6)
                    "${monday.monthValue}/${monday.dayOfMonth} - ${sunday.monthValue}/${sunday.dayOfMonth}"
                }
            }
            for (i in 0 until 7) {
                val d = monday.plusDays(i.toLong())
                val isToday = d == today
                val isFuture = d.isAfter(today)
                val (sec, segs) = collectSegmentsForDates(listOf(d), maxBands = 4)
                spines.add(
                    DaySpineItem(
                        key = dateKeyOf(d),
                        axisLabel = if (isToday) "今" else weekDayNames[i],
                        isTodayLabel = isToday,
                        scrubDateLabel = "周${weekDayNames[i]} · ${d.monthValue}/${d.dayOfMonth}",
                        totalSeconds = sec,
                        isToday = isToday,
                        isFuture = isFuture,
                        segments = segs,
                    ),
                )
            }
        }

        StatsGranularity.Month -> {
            val ym = YearMonth.from(today).plusMonths(periodOffset.toLong())
            val daysInMonth = ym.lengthOfMonth()
            periodLabel = when (periodOffset) {
                0 -> "本月"
                -1 -> "上月"
                else -> "${ym.year}年${ym.monthValue}月"
            }
            val todayDay = if (ym.year == today.year && ym.monthValue == today.monthValue) today.dayOfMonth else -1
            val sparseDays = listOf(1, 10, 20, daysInMonth)
            for (day in 1..daysInMonth) {
                val d = ym.atDay(day)
                val isToday = day == todayDay
                val isFuture = d.isAfter(today)
                val (sec, segs) = collectSegmentsForDates(listOf(d), maxBands = 4)
                val label = when {
                    isToday -> "今"
                    day in sparseDays && (todayDay <= 0 || abs(day - todayDay) >= 3) -> "$day"
                    else -> null
                }
                spines.add(
                    DaySpineItem(
                        key = dateKeyOf(d),
                        axisLabel = label,
                        isTodayLabel = isToday,
                        scrubDateLabel = "${d.monthValue}月${d.dayOfMonth}日",
                        totalSeconds = sec,
                        isToday = isToday,
                        isFuture = isFuture,
                        segments = segs,
                    ),
                )
            }
        }

        StatsGranularity.Year -> {
            val year = today.year + periodOffset
            periodLabel = when (periodOffset) {
                0 -> "今年"
                -1 -> "去年"
                else -> "${year}年"
            }
            for (m in 1..12) {
                val ym = YearMonth.of(year, m)
                val isCurrentMonth = year == today.year && m == today.monthValue
                val isFuture = year > today.year || (year == today.year && m > today.monthValue)
                val monthDates = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
                val (sec, segs) = collectSegmentsForDates(monthDates, maxBands = 4)
                spines.add(
                    DaySpineItem(
                        key = String.format(Locale.US, "%04d-%02d", year, m),
                        axisLabel = if (isCurrentMonth) "今" else "$m",
                        isTodayLabel = isCurrentMonth,
                        scrubDateLabel = "${year}年${m}月",
                        totalSeconds = sec,
                        isToday = isCurrentMonth,
                        isFuture = isFuture,
                        segments = segs,
                    ),
                )
            }
        }

        StatsGranularity.All -> {
            periodLabel = "全部"
            for (b in books) {
                val bookMap = bookStats[b.id] ?: continue
                val sum = bookMap.values.sumOf { it.coerceAtLeast(0) }
                if (sum > 0) periodBookTotals[b.id] = sum
            }
            val endYm = YearMonth.from(today)
            for (i in 11 downTo 0) {
                val ym = endYm.minusMonths(i.toLong())
                val isCurrentMonth = i == 0
                val monthDates = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
                val (sec, segs) = collectSegmentsForDates(monthDates, maxBands = 4, accumulateIntoPeriod = false)
                spines.add(
                    DaySpineItem(
                        key = String.format(Locale.US, "%04d-%02d", ym.year, ym.monthValue),
                        axisLabel = if (isCurrentMonth) "今" else "${ym.monthValue}",
                        isTodayLabel = isCurrentMonth,
                        scrubDateLabel = "${ym.year}年${ym.monthValue}月",
                        totalSeconds = sec,
                        isToday = isCurrentMonth,
                        isFuture = false,
                        segments = segs,
                    ),
                )
            }
        }
    }

    val allTimeSeconds = maxOf(
        dailyTotals.values.sumOf { it.coerceAtLeast(0) },
        periodBookTotals.values.sum(),
    )
    val totalSeconds = if (granularity == StatsGranularity.All) allTimeSeconds else spines.sumOf { it.totalSeconds }
    val maxSpineSeconds = spines.maxOfOrNull { it.totalSeconds } ?: 0

    if (periodBookTotals.isEmpty() && totalSeconds > 0 && books.isNotEmpty()) {
        val recent = books.maxByOrNull { it.lastReadAtMillis ?: it.importedAtMillis }
        if (recent != null) periodBookTotals[recent.id] = totalSeconds
    }

    val rankedSum = periodBookTotals.values.sum().coerceAtLeast(1)
    val singleUnits = periodBookTotals.entries
        .mapNotNull { (bid, sec) ->
            val b = booksById[bid] ?: return@mapNotNull null
            if (sec <= 0) return@mapNotNull null
            PosterWallBookUnit(
                id = b.id,
                displayTitle = cleanBookTitle(b.title),
                author = b.author,
                leadBook = b,
                memberBooks = listOf(b),
                memberBookIds = setOf(b.id),
                seconds = sec,
                share = sec.toFloat() / rankedSum.toFloat(),
                spineColor = resolveBookSpineColor(b, palette.primary, isDark),
            )
        }
        .sortedWith(compareByDescending<PosterWallBookUnit> { it.seconds }.thenBy { it.id })

    // Group all library books by series key so flipping any multi-volume series reveals ALL volumes in that series
    val seriesResolution = resolveLibrarySeriesBuckets(books)
    val allLibrarySeriesBuckets = seriesResolution.seriesBooksByKey
    val allLibrarySeriesTitles = seriesResolution.seriesTitleByKey
    val resolvedSeriesKeyByBookId = seriesResolution.seriesKeyByBookId
    val allTimeSecondsByBookId = HashMap<String, Int>(books.size)
    for (b in books) {
        val sumAll = bookStats[b.id]?.values?.sumOf { it.coerceAtLeast(0) } ?: 0
        allTimeSecondsByBookId[b.id] = sumAll
    }

    val seriesBuckets = LinkedHashMap<String, MutableList<Pair<BookEntry, Int>>>()
    val seriesTitleByKey = HashMap<String, String>()
    for (unit in singleUnits) {
        val (fallbackKey, fallbackTitle) = resolveSeriesGroupKeyAndTitle(unit.leadBook)
        val sKey = resolvedSeriesKeyByBookId[unit.leadBook.id] ?: fallbackKey
        seriesBuckets.getOrPut(sKey) { ArrayList() }.add(unit.leadBook to unit.seconds)
        seriesTitleByKey.putIfAbsent(sKey, allLibrarySeriesTitles[sKey] ?: fallbackTitle)
    }

    val seriesSubUnitsBySeriesId = HashMap<String, List<PosterWallBookUnit>>()
    val seriesTitleBySeriesId = HashMap<String, String>()
    val seriesUnits = seriesBuckets.entries.map { (sKey, entries) ->
        val sortedPeriodMembers = entries.sortedByDescending { it.second }
        val periodSecByBookId = entries.associate { it.first.id to it.second }
        val lead = sortedPeriodMembers.first().first
        val secSum = sortedPeriodMembers.sumOf { it.second }.coerceAtLeast(1)
        val fullSeriesBooks = (allLibrarySeriesBuckets[sKey] ?: sortedPeriodMembers.map { it.first })
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<BookEntry> { periodSecByBookId[it.id] ?: 0 }
                    .thenByDescending { allTimeSecondsByBookId[it.id] ?: 0 }
                    .thenBy { cleanBookTitle(it.title) },
            )
        val isMultiVolumeSeries = fullSeriesBooks.size > 1
        val unitId = if (isMultiVolumeSeries) sKey else lead.id
        val title = if (isMultiVolumeSeries) {
            seriesTitleByKey[sKey] ?: cleanBookTitle(lead.title)
        } else {
            cleanBookTitle(lead.title)
        }
        if (isMultiVolumeSeries) {
            seriesTitleBySeriesId[unitId] = title
            seriesSubUnitsBySeriesId[unitId] = fullSeriesBooks.map { b ->
                val pSec = periodSecByBookId[b.id] ?: 0
                PosterWallBookUnit(
                    id = b.id,
                    displayTitle = cleanBookTitle(b.title),
                    author = b.author,
                    leadBook = b,
                    memberBooks = listOf(b),
                    memberBookIds = setOf(b.id),
                    seconds = pSec,
                    share = pSec.toFloat() / secSum.toFloat(),
                    spineColor = resolveBookSpineColor(b, palette.primary, isDark),
                )
            }
        }
        PosterWallBookUnit(
            id = unitId,
            displayTitle = title,
            author = lead.author,
            leadBook = lead,
            memberBooks = fullSeriesBooks,
            memberBookIds = fullSeriesBooks.mapTo(HashSet()) { it.id },
            seconds = secSum,
            share = secSum.toFloat() / rankedSum.toFloat(),
            spineColor = resolveBookSpineColor(lead, palette.primary, isDark),
        )
    }.sortedWith(compareByDescending<PosterWallBookUnit> { it.seconds }.thenBy { it.id })

    val leadColor = singleUnits.firstOrNull()?.let {
        CoverAssetCache.getExtractedCoverColor(it.leadBook) ?: it.spineColor
    } ?: palette.primary

    return PosterWallPeriodSnapshot(
        granularity = granularity,
        periodOffset = periodOffset,
        periodLabel = periodLabel,
        totalSeconds = totalSeconds,
        spines = spines,
        maxSpineSeconds = maxSpineSeconds,
        rankedSingleBooks = singleUnits,
        rankedSeriesUnits = seriesUnits,
        seriesSubUnitsBySeriesId = seriesSubUnitsBySeriesId,
        seriesTitleBySeriesId = seriesTitleBySeriesId,
        leadBookColor = leadColor,
        currentStreakDays = computeCurrentStreak(dailyTotals, today),
        allTimeSeconds = allTimeSeconds,
    )
}

internal enum class WallTransitionKind {
    None,
    SeriesCardFlip,
    GroupingMorph,
    TierZoomMorph,
}

@Immutable
internal data class WallTransitionRequest(
    val kind: WallTransitionKind,
    val direction: Float,
    val originPx: Offset,
    val nonce: Int,
)

@Immutable
internal data class FrozenWallSnapshot(
    val layout: UncroppedPosterCanvasResult,
    val unitById: Map<String, PosterWallBookUnit>,
    val thumbsByUnitId: Map<String, ImageBitmap?>,
    val labelsBySourceId: Map<String, PremeasuredTileLabels>,
    val panX: Float,
    val panY: Float,
    val zoom: Float,
    val kind: WallTransitionKind,
    val direction: Float, // +1f: enter series / merge / widen tier, -1f: exit series / split / narrow tier
    val originPx: Offset,
)

@Immutable
internal data class CameraFocusTile(
    val unit: PosterWallBookUnit,
    val tile: UncroppedPosterTile,
    val rankInView: Int,
    val isInsideSeriesDrillDown: Boolean,
    val startPanX: Float,
    val startPanY: Float,
    val startUserZoom: Float,
    val wallTargetZoom: Float,
    val startScreenCx: Float,
    val startScreenCy: Float,
    val startScreenW: Float,
    val startScreenH: Float,
    val targetScreenCx: Float,
    val targetScreenCy: Float,
    val targetUncroppedW: Float,
    val targetUncroppedH: Float,
)

@Immutable
internal data class PremeasuredTileLabels(
    val titleLayout: TextLayoutResult,
    val subLayout: TextLayoutResult?,
    val badgeLayout: TextLayoutResult?,
)


internal fun buildAdaptiveGlassPalette(base: AppPalette, isLightSurface: Boolean): AppPalette {
    if (base.isLight == isLightSurface) return base
    return if (isLightSurface) {
        base.copy(
            background = Color(0xFFF6F7FB),
            surface = Color(0xFFF6F7FB),
            card = Color(0xFFFFFFFF),
            line = Color(0x1E000000),
            text = Color(0xFF171922),
            muted = Color(0xFF5A5E6C),
        )
    } else {
        base.copy(
            background = Color(0xFF0C0E14),
            surface = Color(0xFF202432),
            card = Color(0xFF282D3E),
            line = Color(0x34FFFFFF),
            text = Color(0xFFF5F7FC),
            muted = Color(0xFFB8BFCE),
        )
    }
}
