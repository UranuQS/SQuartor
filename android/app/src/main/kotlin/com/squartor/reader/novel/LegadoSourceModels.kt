package com.squartor.reader.novel

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persisted metadata attached to a Shelf / Recent [com.squartor.reader.model.BookEntry]
 * representing an online light novel backed by a Legado-compatible JSON book source.
 */
@Immutable
data class RemoteNovelMeta(
    val sourceUrl: String,
    val sourceName: String,
    val bookUrl: String,
    val tocUrl: String = "",
    val coverUrl: String = "",
    val description: String = "",
    val lastChapter: String = "",
    val tags: List<String> = emptyList(),
    val lastSyncedAtMillis: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("sourceUrl", sourceUrl)
        put("sourceName", sourceName)
        put("bookUrl", bookUrl)
        put("tocUrl", tocUrl)
        put("coverUrl", coverUrl)
        put("description", description)
        put("lastChapter", lastChapter)
        put("tags", JSONArray().apply { tags.forEach { put(it) } })
        put("lastSyncedAtMillis", lastSyncedAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject?): RemoteNovelMeta? {
            if (obj == null) return null
            val sourceUrl = obj.optString("sourceUrl", "").trim()
            val bookUrl = obj.optString("bookUrl", "").trim()
            if (sourceUrl.isEmpty() || bookUrl.isEmpty()) return null
            val tagsArr = obj.optJSONArray("tags")
            val tags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until tagsArr.length()) {
                        val s = tagsArr.optString(i, "").trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            return RemoteNovelMeta(
                sourceUrl = sourceUrl,
                sourceName = obj.optString("sourceName", sourceUrl).ifBlank { sourceUrl },
                bookUrl = bookUrl,
                tocUrl = obj.optString("tocUrl", "").trim(),
                coverUrl = obj.optString("coverUrl", "").trim(),
                description = obj.optString("description", "").trim(),
                lastChapter = obj.optString("lastChapter", "").trim(),
                tags = tags,
                lastSyncedAtMillis = obj.optLong("lastSyncedAtMillis", 0L),
            )
        }
    }
}

@Immutable
data class LegadoBookListRule(
    val bookList: String = "",
    val name: String = "",
    val author: String = "",
    val intro: String = "",
    val kind: String = "",
    val lastChapter: String = "",
    val bookUrl: String = "",
    val coverUrl: String = "",
    val wordCount: String = "",
) {
    companion object {
        fun fromJson(obj: JSONObject?): LegadoBookListRule? {
            if (obj == null) return null
            val list = obj.optString("bookList", "").trim()
            val name = obj.optString("name", "").trim()
            if (list.isEmpty() && name.isEmpty()) return null
            return LegadoBookListRule(
                bookList = list,
                name = name,
                author = obj.optString("author", "").trim(),
                intro = obj.optString("intro", "").trim(),
                kind = obj.optString("kind", "").trim(),
                lastChapter = obj.optString("lastChapter", "").trim(),
                bookUrl = obj.optString("bookUrl", "").trim(),
                coverUrl = obj.optString("coverUrl", "").trim(),
                wordCount = obj.optString("wordCount", "").trim(),
            )
        }
    }
}

@Immutable
data class LegadoBookInfoRule(
    val init: String = "",
    val name: String = "",
    val author: String = "",
    val intro: String = "",
    val kind: String = "",
    val lastChapter: String = "",
    val coverUrl: String = "",
    val tocUrl: String = "",
    val wordCount: String = "",
) {
    companion object {
        fun fromJson(obj: JSONObject?): LegadoBookInfoRule? {
            if (obj == null) return null
            return LegadoBookInfoRule(
                init = obj.optString("init", "").trim(),
                name = obj.optString("name", "").trim(),
                author = obj.optString("author", "").trim(),
                intro = obj.optString("intro", "").trim(),
                kind = obj.optString("kind", "").trim(),
                lastChapter = obj.optString("lastChapter", "").trim(),
                coverUrl = obj.optString("coverUrl", "").trim(),
                tocUrl = obj.optString("tocUrl", "").trim(),
                wordCount = obj.optString("wordCount", "").trim(),
            )
        }
    }
}

@Immutable
data class LegadoTocRule(
    val preUpdateJs: String = "",
    val chapterList: String = "",
    val chapterName: String = "",
    val chapterUrl: String = "",
    val isVolume: String = "",
    val updateTime: String = "",
    val nextTocUrl: String = "",
) {
    companion object {
        fun fromJson(obj: JSONObject?): LegadoTocRule? {
            if (obj == null) return null
            val list = obj.optString("chapterList", "").trim()
            if (list.isEmpty()) return null
            return LegadoTocRule(
                preUpdateJs = obj.optString("preUpdateJs", "").trim(),
                chapterList = list,
                chapterName = obj.optString("chapterName", "").trim(),
                chapterUrl = obj.optString("chapterUrl", "").trim(),
                isVolume = obj.optString("isVolume", "").trim(),
                updateTime = obj.optString("updateTime", "").trim(),
                nextTocUrl = obj.optString("nextTocUrl", "").trim(),
            )
        }
    }
}

@Immutable
data class LegadoContentRule(
    val content: String = "",
    val title: String = "",
    val nextContentUrl: String = "",
    val replaceRegex: String = "",
    val imageStyle: String = "",
) {
    companion object {
        fun fromJson(obj: JSONObject?): LegadoContentRule? {
            if (obj == null) return null
            val content = obj.optString("content", "").trim()
            if (content.isEmpty()) return null
            return LegadoContentRule(
                content = content,
                title = obj.optString("title", "").trim(),
                nextContentUrl = obj.optString("nextContentUrl", "").trim(),
                replaceRegex = obj.optString("replaceRegex", "").trim(),
                imageStyle = obj.optString("imageStyle", "").trim(),
            )
        }
    }
}

@Immutable
data class LegadoExploreKind(
    val title: String,
    val url: String,
    val group: String = "",
)

@Immutable
data class LegadoLoginField(
    val name: String,
    val type: String = "text",
)

/**
 * Standard Legado 3.x book source record (`bookSource` JSON schema).
 * Retains [rawJson] verbatim so user-imported sources survive round-trips losslessly.
 */
@Immutable
data class LegadoBookSource(
    val bookSourceUrl: String,
    val bookSourceName: String,
    val bookSourceGroup: String = "",
    val bookSourceType: Int = 0, // 0 = Text/LightNovel, 1 = Audio, 2 = Image
    val bookSourceComment: String = "",
    val enabled: Boolean = true,
    val enabledExplore: Boolean = true,
    val customOrder: Int = 0,
    val header: String = "",
    val jsLib: String = "",
    val loginUrl: String = "",
    val loginUi: String = "",
    val loginCheckJs: String = "",
    val bookUrlPattern: String = "",
    val exploreUrl: String = "",
    val searchUrl: String = "",
    val ruleExplore: LegadoBookListRule? = null,
    val ruleSearch: LegadoBookListRule? = null,
    val ruleBookInfo: LegadoBookInfoRule? = null,
    val ruleToc: LegadoTocRule? = null,
    val ruleContent: LegadoContentRule? = null,
    val rawJson: String = "",
) {
    val hasSearch: Boolean
        get() = searchUrl.isNotBlank() && ruleSearch != null

    val loginUiFields: List<LegadoLoginField>
        get() = parseLoginUiFields(loginUi)

    val hasLoginConfig: Boolean
        get() = loginUrl.isNotBlank() || loginUiFields.isNotEmpty()

    val hasDynamicExplore: Boolean
        get() {
            val t = exploreUrl.trimStart()
            return t.startsWith("@js:", ignoreCase = true) || t.startsWith("<js>", ignoreCase = true)
        }

    val exploreKinds: List<LegadoExploreKind>
        get() = parseExploreKinds(exploreUrl)

    val hasExplore: Boolean
        get() = enabledExplore &&
            (hasDynamicExplore || exploreKinds.any { it.url.isNotBlank() }) &&
            (ruleExplore != null || ruleSearch != null)

    fun toPersistedJson(): JSONObject {
        val base = runCatching { JSONObject(rawJson) }.getOrElse { JSONObject() }
        base.put("bookSourceUrl", bookSourceUrl)
        base.put("bookSourceName", bookSourceName)
        base.put("bookSourceGroup", bookSourceGroup)
        base.put("bookSourceType", bookSourceType)
        base.put("bookSourceComment", bookSourceComment)
        base.put("enabled", enabled)
        base.put("enabledExplore", enabledExplore)
        base.put("customOrder", customOrder)
        if (header.isNotBlank()) base.put("header", header)
        if (jsLib.isNotBlank()) base.put("jsLib", jsLib)
        if (loginUrl.isNotBlank()) base.put("loginUrl", loginUrl)
        if (loginUi.isNotBlank()) base.put("loginUi", loginUi)
        if (loginCheckJs.isNotBlank()) base.put("loginCheckJs", loginCheckJs)
        if (exploreUrl.isNotBlank()) base.put("exploreUrl", exploreUrl)
        if (searchUrl.isNotBlank()) base.put("searchUrl", searchUrl)
        return base
    }

    companion object {
        fun fromJson(obj: JSONObject): LegadoBookSource? {
            val url = obj.optString("bookSourceUrl", "").trim()
            val name = obj.optString("bookSourceName", "").trim()
            if (url.isEmpty() && name.isEmpty()) return null
            val safeUrl = url.ifBlank { "legado://${name.hashCode()}" }
            val safeName = name.ifBlank { safeUrl.substringAfter("://").substringBefore('/').ifBlank { safeUrl } }
            return LegadoBookSource(
                bookSourceUrl = safeUrl,
                bookSourceName = safeName,
                bookSourceGroup = obj.optString("bookSourceGroup", "").trim(),
                bookSourceType = obj.optInt("bookSourceType", 0),
                bookSourceComment = obj.optString("bookSourceComment", "").trim(),
                enabled = obj.optBoolean("enabled", true),
                enabledExplore = obj.optBoolean("enabledExplore", true),
                customOrder = obj.optInt("customOrder", 0),
                header = if (obj.isNull("header")) "" else obj.optString("header", "").trim(),
                jsLib = if (obj.isNull("jsLib")) "" else obj.optString("jsLib", "").trim(),
                loginUrl = if (obj.isNull("loginUrl")) "" else obj.optString("loginUrl", "").trim(),
                loginUi = if (obj.isNull("loginUi")) "" else obj.optString("loginUi", "").trim(),
                loginCheckJs = if (obj.isNull("loginCheckJs")) "" else obj.optString("loginCheckJs", "").trim(),
                bookUrlPattern = if (obj.isNull("bookUrlPattern")) "" else obj.optString("bookUrlPattern", "").trim(),
                exploreUrl = if (obj.isNull("exploreUrl")) "" else obj.optString("exploreUrl", "").trim(),
                searchUrl = if (obj.isNull("searchUrl")) "" else obj.optString("searchUrl", "").trim(),
                ruleExplore = LegadoBookListRule.fromJson(obj.optJSONObject("ruleExplore")),
                ruleSearch = LegadoBookListRule.fromJson(obj.optJSONObject("ruleSearch")),
                ruleBookInfo = LegadoBookInfoRule.fromJson(obj.optJSONObject("ruleBookInfo")),
                ruleToc = LegadoTocRule.fromJson(obj.optJSONObject("ruleToc")),
                ruleContent = LegadoContentRule.fromJson(obj.optJSONObject("ruleContent")),
                rawJson = obj.toString(),
            )
        }

        /**
         * Parses both Legado JSON-array format (`[{"title":"...","url":"..."}]`) and classic
         * line/&& format (`热门::/top/{{page}}.html\n最新::/new/{{page}}.html`).
         */
        fun parseExploreKinds(raw: String): List<LegadoExploreKind> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.startsWith("@js:", ignoreCase = true) || trimmed.startsWith("<js>", ignoreCase = true)) {
                return emptyList()
            }
            fun cleanGroupTitle(rawTitle: String): String =
                rawTitle.replace(Regex("^[>》【\\s]+|[<《】\\s]+$"), "").trim()

            if (trimmed.startsWith("[")) {
                val parsed = runCatching {
                    val arr = JSONArray(trimmed)
                    var currentGroup = ""
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val title = if (o.isNull("title")) "" else o.optString("title", "").trim()
                            val url = if (o.isNull("url")) "" else o.optString("url", "").trim()
                            if (title.isEmpty()) continue
                            if (url.isEmpty()) {
                                currentGroup = cleanGroupTitle(title)
                            } else {
                                add(LegadoExploreKind(title = title, url = url, group = currentGroup))
                            }
                        }
                    }
                }.getOrNull()
                if (!parsed.isNullOrEmpty()) return parsed
            }
            val out = ArrayList<LegadoExploreKind>()
            var currentGroup = ""
            val segments = trimmed.split(Regex("(&&|\\r?\\n)+"))
            for (seg in segments) {
                val line = seg.trim()
                if (line.isEmpty()) continue
                val parts = line.split("::", limit = 2)
                if (parts.size == 2) {
                    val title = parts[0].trim()
                    val url = parts[1].trim()
                    if (title.isNotEmpty() && url.isEmpty()) {
                        currentGroup = cleanGroupTitle(title)
                    } else if (title.isNotEmpty() && url.isNotEmpty()) {
                        out.add(LegadoExploreKind(title = title, url = url, group = currentGroup))
                    }
                }
            }
            return out
        }

        fun parseLoginUiFields(raw: String): List<LegadoLoginField> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("[")) return emptyList()
            return runCatching {
                val arr = JSONArray(trimmed)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = if (o.isNull("name")) "" else o.optString("name", "").trim()
                        val rawType = if (o.isNull("type")) "text" else o.optString("type", "text").trim().lowercase()
                        if (name.isEmpty() || rawType == "button") continue
                        val normalizedType = if (rawType == "password") "password" else "text"
                        add(LegadoLoginField(name = name, type = normalizedType))
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun isAccountExploreKind(kind: LegadoExploreKind): Boolean {
            val t = kind.title.lowercase()
            val uPath = kind.url.replace(Regex("""\{\{[\s\S]*?\}\}"""), "").lowercase()
            return uPath.contains("/my/") ||
                uPath.contains("/user/") ||
                uPath.contains("favorite") ||
                uPath.contains("favored") ||
                uPath.contains("history") ||
                uPath.contains("bookcase") ||
                uPath.contains("/account") ||
                uPath.contains("/login") ||
                uPath.contains("login.php") ||
                t.contains("个人中心") ||
                t.contains("個人中心") ||
                t.contains("收藏") ||
                t.contains("观看记录") ||
                t.contains("觀看記錄") ||
                t.contains("阅读历史") ||
                t.contains("閱讀歷史") ||
                t.contains("我的书架") ||
                t.contains("我的書架") ||
                t.contains("书架") ||
                t.contains("書架") ||
                t.contains("历史") ||
                t.contains("歷史") ||
                t.contains("登录") ||
                t.contains("登錄")
        }

        /**
         * Picks the best default public readable explore category:
         * - Skips account-gated personal items (我的收藏 / 观看记录 / 阅读历史 / favorite / history / bookcase)
         * - When a source mixes download-only wenku listings (`/api/wenku`) with readable web chapters (`/api/novel`),
         *   prefers the first readable online category so users immediately land on readable chapters.
         */
        fun pickDefaultExploreKindIndex(kinds: List<LegadoExploreKind>): Int {
            if (kinds.isEmpty()) return 0
            val hasOnlineNovelApi = kinds.any { it.url.contains("/api/novel", ignoreCase = true) }
            val preferred = kinds.indexOfFirst { k ->
                !isAccountExploreKind(k) && (!hasOnlineNovelApi || !k.url.contains("/api/wenku", ignoreCase = true))
            }
            if (preferred >= 0) return preferred
            val publicIdx = kinds.indexOfFirst { !isAccountExploreKind(it) }
            return if (publicIdx >= 0) publicIdx else 0
        }
    }
}

@Immutable
data class OnlineNovelSummary(
    val sourceUrl: String,
    val sourceName: String,
    val bookUrl: String,
    val title: String,
    val author: String = "",
    val coverUrl: String = "",
    val intro: String = "",
    val tags: List<String> = emptyList(),
    val lastChapter: String = "",
    val wordCount: String = "",
    val updateDate: String = "",
)

@Immutable
data class OnlineNovelChapter(
    val title: String,
    val url: String,
    val isVolume: Boolean = false,
    val volumeTitle: String? = null,
    val updateTime: String? = null,
)

@Immutable
data class OnlineNovelDetails(
    val summary: OnlineNovelSummary,
    val tocUrl: String,
    val chapters: List<OnlineNovelChapter>,
    val description: String = summary.intro,
    val tags: List<String> = summary.tags,
    val coverUrl: String = summary.coverUrl,
    val lastChapter: String = summary.lastChapter,
    val comments: List<com.squartor.reader.comic.VeneraComicComment> = emptyList(),
)

@Immutable
data class OnlineNovelSearchResult(
    val sourceUrl: String,
    val sourceName: String,
    val novels: List<OnlineNovelSummary>,
    val hasMore: Boolean = false,
    val error: String? = null,
)
