package com.squartor.reader.ui.screens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.novel.OnlineNovelSummary

enum class SingleSearchSortMode(val label: String) {
    Default("默认排序"),
    LatestUpdated("最近更新"),
    MostContent("章节 / 字数最多"),
}

@Immutable
internal data class CoverlessNovelRowDisplay(
    val statusLabel: String?,
    val contentTags: List<String>,
    val subtitleOrOriginalTitle: String,
    val statsParts: List<String>,
    val totalCountHint: Int,
    val activeEngines: Set<String>,
)

@Immutable
internal data class SingleSearchFilterFacets(
    val statuses: List<Pair<String, Int>>,
    val engines: List<Pair<String, Int>>,
    val ratings: List<Pair<String, Int>>,
    val topTags: List<Pair<String, Int>>,
) {
    val isEmpty: Boolean
        get() = statuses.isEmpty() && engines.isEmpty() && ratings.isEmpty() && topTags.isEmpty()
}

internal fun coverlessNovelEmeraldAccent(isLight: Boolean): Color =
    if (isLight) Color(0xFF0E8A64) else Color(0xFF63E2B7)

private val COVERLESS_STATUS_TAGS = setOf(
    "连载中",
    "連載中",
    "连载",
    "連載",
    "已完结",
    "已完結",
    "完结",
    "完結",
    "短篇",
    "休载",
    "休載",
    "暂停",
    "暫停",
)

private val COVERLESS_R18_TAGS = setOf(
    "R18",
    "R-18",
    "18+",
    "18禁",
    "成人",
    "成人向",
    "NSFW",
    "アダルト",
)

private fun isR18RatingTag(raw: String): Boolean {
    val upper = raw.trim().uppercase()
    return upper in COVERLESS_R18_TAGS
}

private val COVERLESS_RATING_TAGS = setOf(
    "R18",
    "r18",
    "R-18",
    "18+",
    "18禁",
    "成人",
    "成人向",
    "NSFW",
    "アダルト",
    "R15",
    "r15",
    "一般向",
    "全年龄",
    "全年齡",
)

private val TRANSLATION_STAT_PAIR_REGEX = Regex(
    """(总计|總計|总数|總數|百度|有道|GPT|Sakura|DeepL|机翻|機翻)\s*[：:]\s*(\d+)""",
    RegexOption.IGNORE_CASE,
)

private val WORD_COUNT_VALUE_REGEX = Regex("""(\d+(?:\.\d+)?)\s*(万|萬|千|k|K|m|M)?""")
private val DATE_SORT_KEY_REGEX = Regex("""(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""")

private fun canonicalStatusLabel(raw: String): String? {
    val t = raw.trim()
    return when (t) {
        "连载中", "連載中", "连载", "連載" -> "连载中"
        "已完结", "已完結", "完结", "完結" -> "已完结"
        "短篇" -> "短篇"
        "休载", "休載", "暂停", "暫停" -> "休载"
        else -> null
    }
}

private fun canonicalEngineLabel(raw: String): String = when (raw.trim().lowercase()) {
    "总计", "總計", "总数", "總數" -> "总计"
    "百度" -> "百度"
    "有道" -> "有道"
    "gpt" -> "GPT"
    "sakura" -> "Sakura"
    "deepl" -> "DeepL"
    "机翻", "機翻" -> "机翻"
    else -> raw.trim()
}

internal fun parseCoverlessNovelRowDisplay(
    title: String,
    tags: List<String>,
    description: String,
    wordCount: String = "",
    updateDate: String = "",
): CoverlessNovelRowDisplay {
    var statusLabel: String? = null
    val contentTags = ArrayList<String>(tags.size)
    val seenTags = HashSet<String>(tags.size)
    for (raw in tags) {
        val clean = raw.trim()
        if (clean.isEmpty()) continue
        val status = canonicalStatusLabel(clean)
        if (status != null) {
            if (statusLabel == null) statusLabel = status
            continue
        }
        if (seenTags.add(clean.lowercase())) {
            contentTags.add(clean)
        }
    }

    val rawLines = description
        .replace("\r\n", "\n")
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val subtitleLines = ArrayList<String>(2)
    val statPairs = LinkedHashMap<String, Int>()
    for (line in rawLines) {
        val matches = TRANSLATION_STAT_PAIR_REGEX.findAll(line).toList()
        if (matches.size >= 2 || (matches.size == 1 && matches[0].value.length >= line.length - 4)) {
            for (m in matches) {
                val label = canonicalEngineLabel(m.groupValues[1])
                val num = m.groupValues[2].toIntOrNull() ?: 0
                statPairs[label] = num
            }
            val remainder = TRANSLATION_STAT_PAIR_REGEX.replace(line, "")
                .replace(Regex("""[\s/·|,，、]+"""), " ")
                .trim()
            if (remainder.length >= 2 && !remainder.equals(title.trim(), ignoreCase = true)) {
                subtitleLines.add(remainder)
            }
        } else {
            if (!line.equals(title.trim(), ignoreCase = true)) {
                subtitleLines.add(line)
            }
        }
    }

    val totalCount = statPairs["总计"] ?: 0
    val activeEngines = LinkedHashSet<String>()
    val statsParts = ArrayList<String>(6)
    if (statPairs.isNotEmpty()) {
        statPairs["总计"]?.let { statsParts.add("总计 $it") }
        for ((k, v) in statPairs) {
            if (k == "总计") continue
            if (v > 0) {
                activeEngines.add(k)
                statsParts.add("$k $v")
            }
        }
    }
    wordCount.trim().takeIf { it.isNotEmpty() }?.let { wc ->
        if (statsParts.none { it.contains(wc) }) statsParts.add(wc)
    }
    updateDate.trim().takeIf { it.isNotEmpty() }?.let { ud ->
        if (statsParts.none { it.contains(ud) }) statsParts.add(ud)
    }

    val subtitle = subtitleLines.joinToString(" ").trim()
    return CoverlessNovelRowDisplay(
        statusLabel = statusLabel,
        contentTags = contentTags,
        subtitleOrOriginalTitle = subtitle,
        statsParts = statsParts,
        totalCountHint = totalCount,
        activeEngines = activeEngines,
    )
}

internal fun extractSingleSearchFilterFacets(
    comics: List<VeneraComicSummary>,
    novelByKey: Map<String, OnlineNovelSummary>,
): SingleSearchFilterFacets {
    if (comics.isEmpty()) {
        return SingleSearchFilterFacets(emptyList(), emptyList(), emptyList(), emptyList())
    }
    val statusCounts = LinkedHashMap<String, Int>()
    val engineCounts = LinkedHashMap<String, Int>()
    val ratingCounts = LinkedHashMap<String, Int>()
    val tagCounts = LinkedHashMap<String, Int>()
    var r18Count = 0
    var nonR18Count = 0
    val isCoverlessList = comics.count { it.cover.isNotBlank() } * 4 < comics.size

    for (comic in comics) {
        val novel = novelByKey["${comic.sourceKey}::${comic.id}"]
        val parsed = parseCoverlessNovelRowDisplay(
            title = comic.title,
            tags = comic.tags,
            description = comic.description,
            wordCount = novel?.wordCount.orEmpty(),
            updateDate = novel?.updateDate.orEmpty(),
        )
        parsed.statusLabel?.let { st ->
            statusCounts[st] = (statusCounts[st] ?: 0) + 1
        }
        for (eng in parsed.activeEngines) {
            engineCounts[eng] = (engineCounts[eng] ?: 0) + 1
        }
        var bookIsR18 = false
        for (tag in parsed.contentTags) {
            if (isR18RatingTag(tag)) {
                bookIsR18 = true
            } else if (tag !in COVERLESS_RATING_TAGS && tag !in COVERLESS_STATUS_TAGS) {
                tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
            }
        }
        if (bookIsR18) {
            r18Count++
        } else {
            nonR18Count++
        }
    }
    // Only expose content rating when results actually contain BOTH R18 and non-R18 items
    // so non-R18 sources (e.g. Komiic) never display a bogus "R18 (0)" filter option.
    if (r18Count > 0 && nonR18Count > 0) {
        ratingCounts["一般向"] = nonR18Count
        ratingCounts["R18"] = r18Count
    }

    val sortedStatuses = statusCounts.entries
        .sortedByDescending { it.value }
        .map { it.key to it.value }
    val sortedEngines = engineCounts.entries
        .sortedByDescending { it.value }
        .map { it.key to it.value }
    val sortedRatings = ratingCounts.entries
        .map { it.key to it.value }
    val sortedTags = tagCounts.entries
        .filter { it.value >= 1 }
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(10)
        .map { it.key to it.value }

    return SingleSearchFilterFacets(
        statuses = sortedStatuses,
        engines = sortedEngines,
        ratings = sortedRatings,
        topTags = sortedTags,
    )
}

private fun estimateSortableWordOrChapterScore(
    comic: VeneraComicSummary,
    novel: OnlineNovelSummary?,
    parsed: CoverlessNovelRowDisplay,
): Double {
    if (parsed.totalCountHint > 0) return parsed.totalCountHint.toDouble()
    val rawWordCount = novel?.wordCount?.trim().orEmpty()
    if (rawWordCount.isNotEmpty()) {
        val m = WORD_COUNT_VALUE_REGEX.find(rawWordCount)
        if (m != null) {
            val base = m.groupValues[1].toDoubleOrNull() ?: 0.0
            val mult = when (m.groupValues[2]) {
                "万", "萬" -> 10_000.0
                "千", "k", "K" -> 1_000.0
                "m", "M" -> 1_000_000.0
                else -> 1.0
            }
            return base * mult
        }
    }
    return comic.tags.size.toDouble() * 0.01
}

private fun extractSortableDateKey(novel: OnlineNovelSummary?, comic: VeneraComicSummary): Int {
    val sources = listOf(novel?.updateDate.orEmpty(), comic.description)
    for (text in sources) {
        val m = DATE_SORT_KEY_REGEX.find(text) ?: continue
        val y = m.groupValues[1].toIntOrNull() ?: continue
        val mo = m.groupValues[2].toIntOrNull() ?: continue
        val d = m.groupValues[3].toIntOrNull() ?: continue
        return y * 10000 + mo * 100 + d
    }
    return 0
}

internal fun applySingleSearchRefine(
    comics: List<VeneraComicSummary>,
    novelByKey: Map<String, OnlineNovelSummary>,
    sortMode: SingleSearchSortMode,
    statusFilter: String?,
    engineFilter: String?,
    tagFilter: String?,
): List<VeneraComicSummary> {
    if (comics.isEmpty()) return comics
    val needsFilter = !statusFilter.isNullOrBlank() || !engineFilter.isNullOrBlank() || !tagFilter.isNullOrBlank()
    if (!needsFilter && sortMode == SingleSearchSortMode.Default) return comics

    val parsedByIndex = comics.mapIndexed { idx, comic ->
        val novel = novelByKey["${comic.sourceKey}::${comic.id}"]
        val parsed = parseCoverlessNovelRowDisplay(
            title = comic.title,
            tags = comic.tags,
            description = comic.description,
            wordCount = novel?.wordCount.orEmpty(),
            updateDate = novel?.updateDate.orEmpty(),
        )
        Triple(idx, comic, novel to parsed)
    }

    val filtered = if (!needsFilter) {
        parsedByIndex
    } else {
        parsedByIndex.filter { (_, comic, meta) ->
            val (_, parsed) = meta
            val okStatus = statusFilter.isNullOrBlank() || parsed.statusLabel == statusFilter
            val okEngine = engineFilter.isNullOrBlank() || engineFilter in parsed.activeEngines
            val okTag = when {
                tagFilter.isNullOrBlank() -> true
                tagFilter == "一般向" -> comic.tags.none { isR18RatingTag(it) }
                tagFilter == "R18" -> comic.tags.any { isR18RatingTag(it) }
                else -> parsed.contentTags.any { it.equals(tagFilter, ignoreCase = true) }
            }
            okStatus && okEngine && okTag
        }
    }

    val sorted = when (sortMode) {
        SingleSearchSortMode.Default -> filtered
        SingleSearchSortMode.LatestUpdated -> filtered.sortedWith(
            compareByDescending<Triple<Int, VeneraComicSummary, Pair<OnlineNovelSummary?, CoverlessNovelRowDisplay>>> {
                extractSortableDateKey(it.third.first, it.second)
            }.thenBy { it.first },
        )
        SingleSearchSortMode.MostContent -> filtered.sortedWith(
            compareByDescending<Triple<Int, VeneraComicSummary, Pair<OnlineNovelSummary?, CoverlessNovelRowDisplay>>> {
                estimateSortableWordOrChapterScore(it.second, it.third.first, it.third.second)
            }.thenBy { it.first },
        )
    }
    return sorted.map { it.second }
}
