package com.squartor.reader.novel

import com.squartor.reader.comic.VeneraComicComment
import org.json.JSONObject

/**
 * Pure metadata, pagination, word-count, tag, and embedded-comment normalization utilities
 * for heterogeneous Legado 3.x book sources (ESJ Zone, Novelia, Wenku8, generic blogs/JSON APIs).
 */
internal object LegadoMetadataNormalizer {
    private val PAGE_TEMPLATE_REGEX = Regex("""\{\{\s*page\b""", RegexOption.IGNORE_CASE)
    private val URL_PAGE_SIZE_REGEX = Regex("""(?:[?&]|^)(?:pageSize|page_size|limit|per_page|size)=(\d+)""", RegexOption.IGNORE_CASE)

    internal fun computeHasMore(
        rawTemplate: String,
        resolvedRequestUrl: String,
        responseBody: String,
        page: Int,
        itemCount: Int,
    ): Boolean {
        if (itemCount <= 0) return false
        if (!PAGE_TEMPLATE_REGEX.containsMatchIn(rawTemplate)) return false
        val trimmedBody = responseBody.trimStart()
        val urlPageSize = URL_PAGE_SIZE_REGEX.find(resolvedRequestUrl)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: URL_PAGE_SIZE_REGEX.find(rawTemplate)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (trimmedBody.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmedBody) }.getOrNull()
            if (obj != null) {
                val dataObj = obj.optJSONObject("data") ?: obj
                for (flagKey in listOf("hasMore", "has_more", "hasNext", "has_next")) {
                    if (dataObj.has(flagKey) && !dataObj.isNull(flagKey)) {
                        return dataObj.optBoolean(flagKey, false)
                    }
                }
                for (totalPagesKey in listOf("pageNumber", "totalPages", "totalPage", "total_pages", "maxPage", "lastPage", "pages")) {
                    if (dataObj.has(totalPagesKey) && !dataObj.isNull(totalPagesKey)) {
                        val totalPages = dataObj.optInt(totalPagesKey, -1)
                        if (totalPages >= 0) {
                            return page < totalPages
                        }
                    }
                }
                val totalCount = listOf("total", "totalCount", "total_count", "count")
                    .firstNotNullOfOrNull { k -> if (dataObj.has(k) && !dataObj.isNull(k)) dataObj.optInt(k, -1).takeIf { it >= 0 } else null }
                val jsonPageSize = listOf("pageSize", "page_size", "limit", "perPage", "per_page")
                    .firstNotNullOfOrNull { k -> if (dataObj.has(k) && !dataObj.isNull(k)) dataObj.optInt(k, -1).takeIf { it > 0 } else null }
                    ?: urlPageSize
                if (totalCount != null && jsonPageSize != null && jsonPageSize > 0) {
                    return page * jsonPageSize < totalCount
                }
            }
        }
        if (urlPageSize != null && urlPageSize > 1 && itemCount < urlPageSize) {
            return false
        }
        // For HTML listings/search pages (e.g. ESJ Zone) with sparse results (< 8 items on a page),
        // only claim `hasMore = true` when the HTML actually contains a next-page pagination cue;
        // otherwise a 1-book search result triggers an unnecessary page-2 fetch and endless footer spinner.
        if (!trimmedBody.startsWith("{") && !trimmedBody.startsWith("[") && itemCount < 8) {
            val nextPage = page + 1
            val hasNextCue = trimmedBody.contains("/$nextPage.html", ignoreCase = true) ||
                trimmedBody.contains("page=$nextPage", ignoreCase = true) ||
                trimmedBody.contains("p=$nextPage", ignoreCase = true) ||
                trimmedBody.contains("rel=\"next\"", ignoreCase = true) ||
                trimmedBody.contains("rel='next'", ignoreCase = true) ||
                trimmedBody.contains("下一页") ||
                trimmedBody.contains("下一頁")
            if (!hasNextCue) return false
        }
        return true
    }

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val BR_TAG_REGEX = Regex("(?i)<(?:br|/p|/div|/li)\\s*/?>")
    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200F\\uFEFF]")
    private val INTRO_PREFIX_REGEX = Regex("^(?:内容简介|内容簡介|作品简介|作品簡介|故事简介|故事簡介|简介|簡介|介绍|介紹)\\s*[:：]\\s*")
    private val TAG_LINE_PREFIX_REGEX = Regex("^(?:标签|標籤|tag|tags|关键词|關鍵詞)\\s*[:：]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val TAG_SPLIT_REGEX = Regex("""(?:[🏷️🏷,，、|\n]|(?<!\d)/(?!\d))+""")
    private val HASH_TAG_TOKEN_REGEX = Regex("#([^#\\s,，、|/]{1,24})")
    private val ISO_DATE_REGEX = Regex("^\\d{4}[-/年]\\d{1,2}[-/月]\\d{1,2}日?$")
    private val STAT_TAG_PREFIX_REGEX = Regex("^(?:关注|關注|喜欢|喜歡|收藏|点赞|點贊|人气|人氣|推荐|推薦|点击|點擊|浏览|瀏覽|阅读|閱讀|订阅|訂閱|评论|評論|总计|總計|热度|熱度|评分|評分|书评|書評)\\s*[:：]?\\s*\\d")
    private val STAT_TAG_SUFFIX_REGEX = Regex("^\\d[\\d.,]*\\s*(?:PT|pt|浏览|瀏覽|观看|觀看|收藏|人|次|万|萬|赞|讚|分|票|评|評)$")

    internal fun isStatMetadataTag(raw: String): Boolean {
        val token = raw.trim().trimStart('#').replace(Regex("\\s+"), " ")
        if (token.isEmpty()) return true
        return STAT_TAG_PREFIX_REGEX.containsMatchIn(token) || STAT_TAG_SUFFIX_REGEX.matches(token)
    }

    /**
     * Universally enriches parsed plain-text comments with avatar image URLs extracted from the raw
     * book HTML page when available (zero source hardcoding: matches commenter usernames inside compact
     * comment DOM nodes against nearby avatar `<img>` tags while skipping cover art, logos, and icons).
     */
    internal fun enrichCommentsWithHtmlAvatars(
        html: String,
        baseUrl: String,
        comments: List<com.squartor.reader.comic.VeneraComicComment>,
        excludeCoverUrl: String = "",
    ): List<com.squartor.reader.comic.VeneraComicComment> {
        if (comments.isEmpty() || html.isBlank() || !html.contains("<img", ignoreCase = true)) {
            return comments
        }
        val missingAuthors = comments
            .asSequence()
            .filter { it.avatar.isNullOrBlank() }
            .map { it.userName.trim() }
            .filter { it.isNotEmpty() }
            .associateBy { it.lowercase() }
        if (missingAuthors.isEmpty()) return comments

        val avatarByUser = HashMap<String, String>()
        val avatarScoreByUser = HashMap<String, Int>()
        val normExcludeCover = excludeCoverUrl.trim()

        fun resolveImgUrl(img: org.jsoup.nodes.Element): String {
            for (attr in listOf("data-original", "data-src", "data-lazy-src", "src")) {
                val raw = img.attr(attr).trim()
                if (raw.isEmpty() || raw.startsWith("data:", ignoreCase = true)) continue
                val absUrl = img.absUrl(attr).trim().ifEmpty { raw }
                if (absUrl.startsWith("http://", ignoreCase = true) || absUrl.startsWith("https://", ignoreCase = true)) {
                    return absUrl
                }
            }
            return ""
        }

        fun isExcludedImageUrl(url: String): Boolean {
            if (url.isEmpty()) return true
            if (normExcludeCover.isNotEmpty() && url.equals(normExcludeCover, ignoreCase = true)) return true
            val low = url.lowercase()
            return low.endsWith(".svg") ||
                low.contains("/emoji") ||
                low.contains("smiley") ||
                low.contains("spinner") ||
                low.contains("loading.") ||
                low.contains("logo.") ||
                low.contains("banner") ||
                low.contains("favicon")
        }

        runCatching {
            val doc = org.jsoup.Jsoup.parse(html, baseUrl)
            val imgs = doc.select("img")
            for (img in imgs) {
                val url = resolveImgUrl(img)
                if (isExcludedImageUrl(url)) continue
                val cls = img.className().lowercase()
                val alt = img.attr("alt").trim()
                val urlLow = url.lowercase()
                val looksLikeAvatar = cls.contains("avatar") ||
                    cls.contains("head") ||
                    cls.contains("face") ||
                    cls.contains("profile") ||
                    cls.contains("portrait") ||
                    cls.contains("user") ||
                    urlLow.contains("avatar") ||
                    urlLow.contains("gravatar") ||
                    urlLow.contains("/head") ||
                    urlLow.contains("/face") ||
                    urlLow.contains("/user")
                val baseScore = if (looksLikeAvatar) 3 else 1

                if (alt.isNotEmpty()) {
                    val altKey = alt.lowercase()
                    if (altKey in missingAuthors && baseScore + 2 > (avatarScoreByUser[altKey] ?: 0)) {
                        avatarByUser[altKey] = url
                        avatarScoreByUser[altKey] = baseScore + 2
                        continue
                    }
                }

                var container: org.jsoup.nodes.Element? = img.parent()
                var depth = 0
                var matched = false
                while (container != null && depth < 4 && !matched) {
                    val containerText = container.text().trim()
                    if (containerText.length > 700) break
                    val containerMarker = "${container.className()} ${container.id()}".lowercase()
                    val inCommentNode = containerMarker.contains("comment") ||
                        containerMarker.contains("reply") ||
                        containerMarker.contains("review") ||
                        containerMarker.contains("media") ||
                        containerMarker.contains("post") ||
                        containerMarker.contains("message") ||
                        containerMarker.contains("floor")
                    val score = baseScore + (if (inCommentNode) 2 else 0)
                    if (looksLikeAvatar || inCommentNode) {
                        val authorCandidates = container.select("a, span, strong, b, h4, h5, h6, div[class*=name], div[class*=author], div[class*=user]")
                        for (el in authorCandidates) {
                            val txt = el.ownText().trim().ifEmpty { el.text().trim() }
                            if (txt.isEmpty() || txt.length > 48) continue
                            val key = txt.lowercase()
                            if (key in missingAuthors && score > (avatarScoreByUser[key] ?: 0)) {
                                avatarByUser[key] = url
                                avatarScoreByUser[key] = score
                                matched = true
                                break
                            }
                        }
                    }
                    container = container.parent()
                    depth++
                }
            }
        }

        if (avatarByUser.isEmpty()) return comments
        return comments.map { cm ->
            if (!cm.avatar.isNullOrBlank()) {
                cm
            } else {
                val found = avatarByUser[cm.userName.trim().lowercase()]
                if (found != null) cm.copy(avatar = found) else cm
            }
        }
    }
    private val WORD_COUNT_TAG_REGEX = Regex("^\\d[\\d.,]*\\s*(?:万|萬|亿|億|千)?\\s*字$")
    private val PURE_DIGITS_REGEX = Regex("^\\d+$")
    private val NUM_UNIT_NO_ZI_REGEX = Regex("^(\\d+(?:\\.\\d+)?)\\s*([万萬亿億])$")

    internal data class NormalizedLegadoMeta(
        val intro: String,
        val tags: List<String>,
        val wordCount: String,
        val updateDate: String,
        val comments: List<com.squartor.reader.comic.VeneraComicComment> = emptyList(),
    )

    private val COMMENT_SECTION_HEADER_REGEX = Regex(
        """^(?:[☕💬📝🗨️]\s*)?[【\[][^】\]]*(?:评论|評論|书评|書評|吐槽)[^】\]]*[】\]].*$""",
    )
    private val COMMENT_COUNT_LINE_REGEX = Regex("""^(?:评论数|評論數|共)\s*[:：]?\s*\d+.*$""")
    private val COMMENT_ENTRY_HEADER_REGEX = Regex(
        """^\[([^\]]+)\]\s*(?:#?\d+楼|#?\d+樓|#?\d+F|#?\d+|\S*)?\s*[【\[]([^】\]]*)[】\]]\s*$""",
    )
    private val PIPE_COMMENT_ENTRY_HEADER_REGEX = Regex(
        """^(?:└\s*)?(.+?)\s*\|\s*(\d{4}[-/]\d{1,2}[-/]\d{1,2}(?:\s+\d{1,2}:\d{2}(?::\d{2})?)?)(?:\s*\|\s*(@.+))?\s*$""",
    )

    /**
     * Universally extracts structured comment blocks embedded inside a Legado `ruleBookInfo.intro`
     * (e.g. ESJ Zone `☕【评论】\n评论数：N\n[2026-12-06] #1 【User】\n正文` OR Novelia `💬 [书籍评论 | 时间倒序]：\nUser | 2026-10-05 09:00:00\n正文\n└Reply | time | @User\nㅤ回复`),
     * cleanly separating them from the synopsis into standard [VeneraComicComment] items for the native Detail Comments tab.
     */
    internal fun splitEmbeddedIntroComments(
        cleanedIntro: String,
    ): Pair<String, List<com.squartor.reader.comic.VeneraComicComment>> {
        if (cleanedIntro.isEmpty()) return "" to emptyList()
        val lines = cleanedIntro.split('\n')
        val headerIdx = lines.indexOfFirst { COMMENT_SECTION_HEADER_REGEX.matches(it.trim()) }
        if (headerIdx < 0) return cleanedIntro to emptyList()
        val synopsisPart = lines.subList(0, headerIdx).joinToString("\n").trim()
        val commentLines = lines.subList(headerIdx + 1, lines.size)
        val parsed = ArrayList<com.squartor.reader.comic.VeneraComicComment>()
        var curTime = ""
        var curAuthor = ""
        var curReplyPrefix = ""
        val curBody = ArrayList<String>()
        fun flushCurrent() {
            if (curAuthor.isNotEmpty() || curBody.isNotEmpty()) {
                val rawBody = curBody.joinToString("\n").trim()
                val bodyText = if (curReplyPrefix.isNotEmpty() && rawBody.isNotEmpty()) {
                    "$curReplyPrefix$rawBody"
                } else {
                    rawBody
                }
                if (bodyText.isNotEmpty()) {
                    parsed.add(
                        com.squartor.reader.comic.VeneraComicComment(
                            id = "ln_cmt_${parsed.size}_${curAuthor.hashCode()}",
                            userName = curAuthor.ifBlank { "访客" },
                            content = bodyText,
                            time = curTime,
                        ),
                    )
                }
            }
            curTime = ""
            curAuthor = ""
            curReplyPrefix = ""
            curBody.clear()
        }
        for (rawLine in commentLines) {
            val t = rawLine.trim('\u3164', ' ', '\t', '\r')
            if (t.isEmpty()) continue
            if (curAuthor.isEmpty() && curBody.isEmpty() && COMMENT_COUNT_LINE_REGEX.matches(t)) {
                continue
            }
            val entryMatch = COMMENT_ENTRY_HEADER_REGEX.matchEntire(t)
            if (entryMatch != null) {
                flushCurrent()
                curTime = entryMatch.groupValues[1].trim()
                curAuthor = entryMatch.groupValues[2].trim().ifBlank { "访客" }
                continue
            }
            val pipeMatch = PIPE_COMMENT_ENTRY_HEADER_REGEX.matchEntire(t)
            if (pipeMatch != null) {
                flushCurrent()
                curAuthor = pipeMatch.groupValues[1].trim().ifBlank { "访客" }
                curTime = pipeMatch.groupValues[2].trim()
                val replyTarget = pipeMatch.groupValues[3].trim()
                curReplyPrefix = if (replyTarget.isNotEmpty()) "回复 $replyTarget：" else ""
                continue
            }
            curBody.add(t)
        }
        flushCurrent()
        return if (parsed.isNotEmpty()) {
            synopsisPart to parsed
        } else {
            cleanedIntro to emptyList()
        }
    }

    internal fun cleanLegadoIntroText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val decoded = if (trimmed.contains('<') && trimmed.contains('>')) {
            val withBreaks = BR_TAG_REGEX.replace(trimmed, "\n")
            val stripped = HTML_TAG_REGEX.replace(withBreaks, "")
            runCatching {
                org.jsoup.parser.Parser.unescapeEntities(stripped, false)
            }.getOrDefault(stripped)
        } else {
            runCatching {
                if (trimmed.contains('&') && trimmed.contains(';')) {
                    org.jsoup.parser.Parser.unescapeEntities(trimmed, false)
                } else {
                    trimmed
                }
            }.getOrDefault(trimmed)
        }
        return INTRO_PREFIX_REGEX.replace(
            ZERO_WIDTH_REGEX.replace(decoded, "")
                .replace("\u00A0", " ")
                .replace(Regex("[ \\t\\r]+"), " ")
                .replace(Regex(" *\\n *"), "\n")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim(),
            "",
        ).trim()
    }

    internal fun formatNormalizedWordCount(raw: String): String {
        val cleaned = raw
            .replace(Regex("^(?:字数|字數|总字数|總字數)\\s*[:：]?\\s*"), "")
            .replace(",", "")
            .replace("，", "")
            .replace("约", "")
            .trim()
        if (cleaned.isEmpty()) return ""
        if (PURE_DIGITS_REGEX.matches(cleaned)) {
            val count = cleaned.toLongOrNull() ?: return cleaned
            return when {
                count <= 0L -> ""
                count >= 100_000_000L -> {
                    val s = String.format(java.util.Locale.US, "%.1f", count / 1e8).removeSuffix(".0")
                    "${s}亿字"
                }
                count >= 10_000L -> {
                    val s = String.format(java.util.Locale.US, "%.1f", count / 1e4).removeSuffix(".0")
                    "${s}万字"
                }
                else -> "$count 字"
            }
        }
        val unitMatch = NUM_UNIT_NO_ZI_REGEX.matchEntire(cleaned)
        if (unitMatch != null) {
            val num = unitMatch.groupValues[1]
            val unit = if (unitMatch.groupValues[2] == "萬") "万" else if (unitMatch.groupValues[2] == "億") "亿" else unitMatch.groupValues[2]
            return "${num}${unit}字"
        }
        return cleaned
    }

    /**
     * Universal source-agnostic metadata normalizer for wild Legado 3.x sources:
     * - Extracts embedded tag lines (`🏷️a🏷️b`, `#a #b`, `标签：a / b`) out of `intro` into `tags`
     * - Separates pure dates (`2026-12-06`) & word counts out of `tags` into dedicated metadata fields
     * - Formats raw integer `wordCount` (`16722 -> 1.7万字`, `469718 -> 46.9万字`)
     * - Orders real content tags ahead of pure counter/stat badges (`关注/喜欢/PT/浏览`)
     */
    internal fun normalizeLegadoMetadata(
        rawIntro: String,
        rawTags: List<String>,
        rawWordCount: String,
        maxTags: Int = 16,
    ): NormalizedLegadoMeta {
        val cleanedIntro = cleanLegadoIntroText(rawIntro)
        val extractedTagsFromIntro = ArrayList<String>()
        val remainingLines = ArrayList<String>()
        val introLines = if (cleanedIntro.isEmpty()) emptyList() else cleanedIntro.split('\n')
        var inspectingLeading = true
        var inspectedCount = 0
        for (line in introLines) {
            val t = line.trim()
            if (t.isEmpty()) {
                if (remainingLines.isNotEmpty()) remainingLines.add("")
                continue
            }
            if (inspectingLeading && inspectedCount < 2) {
                inspectedCount++
                val prefixMatch = TAG_LINE_PREFIX_REGEX.matchEntire(t)
                val hasEmojiTag = t.contains("🏷")
                val hashMatches = if (!hasEmojiTag && prefixMatch == null && !t.contains('。') && !t.contains('！') && !t.contains('？')) {
                    HASH_TAG_TOKEN_REGEX.findAll(t).map { it.groupValues[1].trim() }.toList()
                } else {
                    emptyList()
                }
                when {
                    hasEmojiTag -> {
                        TAG_SPLIT_REGEX.split(t)
                            .map { it.trim().trimStart('#') }
                            .filter { it.isNotEmpty() && it.length <= 28 }
                            .forEach { extractedTagsFromIntro.add(it) }
                        continue
                    }
                    prefixMatch != null -> {
                        TAG_SPLIT_REGEX.split(prefixMatch.groupValues[1])
                            .flatMap { seg -> seg.split(Regex("\\s+")) }
                            .map { it.trim().trimStart('#') }
                            .filter { it.isNotEmpty() && it.length <= 28 }
                            .forEach { extractedTagsFromIntro.add(it) }
                        continue
                    }
                    hashMatches.size >= 2 -> {
                        extractedTagsFromIntro.addAll(hashMatches)
                        continue
                    }
                    else -> {
                        inspectingLeading = false
                    }
                }
            }
            remainingLines.add(t)
        }
        val rawFinalIntro = remainingLines.joinToString("\n").trim()
        val (finalIntro, extractedComments) = splitEmbeddedIntroComments(rawFinalIntro)

        var resolvedWordCount = formatNormalizedWordCount(rawWordCount)
        var resolvedDate = ""
        val primaryTags = ArrayList<String>()
        val statTags = ArrayList<String>()
        val seenLower = HashSet<String>()

        fun ingestTagCandidate(rawToken: String) {
            val token = rawToken.trim().trimStart('#').replace(Regex("\\s+"), " ")
            if (token.isEmpty() || token.length > 32) return
            if (ISO_DATE_REGEX.matches(token)) {
                if (resolvedDate.isEmpty()) {
                    resolvedDate = token.replace('年', '-').replace('月', '-').removeSuffix("日").replace('/', '-')
                }
                return
            }
            if (WORD_COUNT_TAG_REGEX.matches(token)) {
                if (resolvedWordCount.isEmpty()) {
                    resolvedWordCount = formatNormalizedWordCount(token)
                }
                return
            }
            val key = token.lowercase()
            if (!seenLower.add(key)) return
            if (STAT_TAG_PREFIX_REGEX.containsMatchIn(token) || STAT_TAG_SUFFIX_REGEX.matches(token)) {
                statTags.add(token)
            } else {
                primaryTags.add(token)
            }
        }

        // Priority 1: real story tags extracted from intro tag bar (e.g. 🏷️R18g🏷️血腥...)
        extractedTagsFromIntro.forEach { ingestTagCandidate(it) }
        // Priority 2: tags from rule.kind (split compound separators cleanly)
        for (rawEntry in rawTags) {
            val cleaned = rawEntry.trim()
            if (cleaned.isEmpty()) continue
            if (
                !ISO_DATE_REGEX.matches(cleaned) && (
                    cleaned.contains("🏷") ||
                        cleaned.contains(',') ||
                        cleaned.contains('，') ||
                        cleaned.contains('、') ||
                        cleaned.contains('|') ||
                        cleaned.contains('/') ||
                        cleaned.contains('\n')
                    )
            ) {
                TAG_SPLIT_REGEX.split(cleaned).forEach { ingestTagCandidate(it) }
            } else {
                ingestTagCandidate(cleaned)
            }
        }

        // Drop pure counter/stat badges (`关注: 5774`, `喜欢: 340`, `收藏`, `PT`) from clickable genre tags.
        val mergedTags = primaryTags.take(maxTags)
        return NormalizedLegadoMeta(
            intro = finalIntro,
            tags = mergedTags,
            wordCount = resolvedWordCount,
            updateDate = resolvedDate,
            comments = extractedComments,
        )
    }
}
