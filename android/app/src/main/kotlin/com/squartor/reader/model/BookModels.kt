package com.squartor.reader.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class BookFormat {
    epub, txt, pdf, cbz, mobi, webComic, webNovel;

    fun managedFileName(): String = when (this) {
        epub -> "book.epub"
        txt -> "book.txt"
        pdf -> "book.pdf"
        cbz -> "book.cbz"
        mobi -> "book.mobi"
        webComic -> "comic.json"
        webNovel -> "novel.json"
    }

    companion object {
        fun fromName(name: String?): BookFormat =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: txt
    }
}

enum class BookStorageMode {
    LINKED_URI,
    MANAGED_COPY;

    companion object {
        fun fromName(name: String?): BookStorageMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MANAGED_COPY
    }
}

@Immutable
data class ReaderChapter(
    val title: String,
    val href: String,
    val filePath: String,
    val anchor: String? = null,
    val endAnchor: String? = null,
    val tocDepth: Int = 0,
    val cachedPageCount: Int? = null,
    val wordCount: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("href", href)
        put("filePath", filePath)
        put("anchor", anchor ?: JSONObject.NULL)
        put("endAnchor", endAnchor ?: JSONObject.NULL)
        put("tocDepth", tocDepth)
        put("cachedPageCount", cachedPageCount ?: JSONObject.NULL)
        put("wordCount", wordCount ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): ReaderChapter = ReaderChapter(
            title = obj.optString("title", "章节").ifEmpty { "章节" },
            href = obj.optString("href", ""),
            filePath = obj.optString("filePath", ""),
            anchor = obj.optString("anchor").takeIf { it.isNotEmpty() && !obj.isNull("anchor") },
            endAnchor = obj.optString("endAnchor").takeIf { it.isNotEmpty() && !obj.isNull("endAnchor") },
            tocDepth = obj.optInt("tocDepth", 0),
            cachedPageCount = if (obj.isNull("cachedPageCount") || !obj.has("cachedPageCount")) null else obj.optInt("cachedPageCount"),
            wordCount = if (obj.isNull("wordCount") || !obj.has("wordCount")) null else obj.optInt("wordCount"),
        )
    }
}

@Immutable
data class BookBookmark(
    val id: String,
    val chapterIndex: Int,
    val page: Int,
    val pageCount: Int,
    val progress: Double,
    val createdAtMillis: Long,
    val snippet: String,
    val charOffset: Int = -1,
    val fingerprint: String = "",
    val customTitle: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("chapterIndex", chapterIndex)
        put("page", page)
        put("pageCount", pageCount)
        put("progress", progress)
        put("createdAt", formatIso8601(createdAtMillis))
        put("snippet", snippet)
        put("charOffset", charOffset)
        put("fingerprint", fingerprint)
        put("customTitle", customTitle ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): BookBookmark = BookBookmark(
            id = obj.optString("id", ""),
            chapterIndex = obj.optInt("chapterIndex", 0),
            page = obj.optInt("page", 0),
            pageCount = obj.optInt("pageCount", 1).coerceAtLeast(1),
            progress = obj.optDouble("progress", 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, 1.0) },
            createdAtMillis = parseIso8601(obj.optString("createdAt")) ?: System.currentTimeMillis(),
            snippet = obj.optString("snippet", ""),
            charOffset = if (obj.has("charOffset") && !obj.isNull("charOffset")) obj.optInt("charOffset", -1) else -1,
            fingerprint = if (obj.isNull("fingerprint")) "" else obj.optString("fingerprint", ""),
            customTitle = obj.optString("customTitle").takeIf { it.isNotEmpty() && !obj.isNull("customTitle") },
        )
    }
}

@Immutable
data class BookImageItem(
    val index: Int,
    val imageSrc: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val altText: String = "",
    val estimatedCharOffset: Int = 0,
    val isColorPage: Boolean = false,
)

@Immutable
data class BookSearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val matchLength: Int,
    val beforeText: String,
    val matchText: String,
    val afterText: String,
)

@Immutable
data class BookExtendedMeta(
    val synopsis: String? = null,
    val publisher: String? = null,
    val publishDate: String? = null,
    val language: String? = null,
    val tags: List<String> = emptyList(),
    val totalCharCount: Int = 0,
    val pureTextCharCount: Int = 0,
)

enum class AnnotationStyle(val label: String) {
    highlight("荧光"),
    underline("下划线"),
    wavy("波浪线");

    companion object {
        fun fromName(name: String?): AnnotationStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: highlight
    }
}

@Immutable
data class ReaderAnnotation(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val startCharOffset: Int,
    val endCharOffset: Int,
    val quoteText: String,
    val style: AnnotationStyle = AnnotationStyle.highlight,
    val colorArgb: Int = 0xFFE8B04B.toInt(),
    val noteText: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("bookId", bookId)
        put("chapterIndex", chapterIndex)
        put("startCharOffset", startCharOffset)
        put("endCharOffset", endCharOffset)
        put("quoteText", quoteText)
        put("style", style.name)
        put("colorArgb", colorArgb)
        put("noteText", noteText ?: JSONObject.NULL)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): ReaderAnnotation {
            val created = obj.optLong("createdAtMillis", System.currentTimeMillis())
            val updated = if (obj.has("updatedAtMillis") && !obj.isNull("updatedAtMillis")) {
                obj.optLong("updatedAtMillis", created)
            } else {
                created
            }
            return ReaderAnnotation(
                id = obj.optString("id", ""),
                bookId = obj.optString("bookId", ""),
                chapterIndex = obj.optInt("chapterIndex", 0),
                startCharOffset = obj.optInt("startCharOffset", 0),
                endCharOffset = obj.optInt("endCharOffset", 0),
                quoteText = obj.optString("quoteText", ""),
                style = AnnotationStyle.fromName(obj.optString("style")),
                colorArgb = if (obj.has("colorArgb") && !obj.isNull("colorArgb")) {
                    obj.optInt("colorArgb", 0xFFE8B04B.toInt())
                } else {
                    0xFFE8B04B.toInt()
                },
                noteText = obj.optString("noteText").takeIf { it.isNotEmpty() && !obj.isNull("noteText") },
                createdAtMillis = created,
                updatedAtMillis = updated,
            )
        }
    }
}

@Immutable
data class CharacterNote(
    val id: String,
    val bookId: String,
    val name: String,
    val note: String,
    val colorArgb: Int = 0xFF6FA8DC.toInt(),
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("bookId", bookId)
        put("name", name)
        put("note", note)
        put("colorArgb", colorArgb)
        put("createdAtMillis", createdAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): CharacterNote = CharacterNote(
            id = obj.optString("id", ""),
            bookId = obj.optString("bookId", ""),
            name = obj.optString("name", ""),
            note = obj.optString("note", ""),
            colorArgb = if (obj.has("colorArgb") && !obj.isNull("colorArgb")) {
                obj.optInt("colorArgb", 0xFF6FA8DC.toInt())
            } else {
                0xFF6FA8DC.toInt()
            },
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
        )
    }
}

@Immutable
data class WordBookContext(
    val firstChapterIndex: Int,
    val firstChapterTitle: String,
    val firstSnippet: String,
    val occurrenceCount: Int,
)

@Immutable
data class ProcessTextAppOption(
    val packageName: String,
    val activityName: String,
    val label: String,
)

@Immutable
data class DictionaryLookupResult(
    val word: String,
    val pinyin: String?,
    val characterNote: CharacterNote?,
    val builtInDefinition: String?,
    val bookContext: WordBookContext?,
    val externalApps: List<ProcessTextAppOption>,
)

const val SERIES_OVERRIDE_UNGROUPED: String = "__ungrouped__"

@Immutable
data class BookEntry(
    val id: String,
    val title: String,
    val author: String,
    val format: BookFormat,
    val bookDir: String,
    val sourcePath: String,
    val importedAtMillis: Long,
    val chapters: List<ReaderChapter>,
    val coverPath: String? = null,
    val currentChapterIndex: Int = 0,
    val currentPage: Int = 0,
    val pageCount: Int = 1,
    val progress: Double = 0.0,
    val lastReadAtMillis: Long? = null,
    val shelfName: String? = null,
    val extraShelfNames: List<String> = emptyList(),
    val wordCount: Int? = null,
    val seriesOverride: String? = null,
    val seriesOrder: Int? = null,
    val bookmarks: List<BookBookmark> = emptyList(),
    val storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
    val sourceUri: String? = null,
    val fileSizeBytes: Long = 0L,
    val readingOverride: BookReadingOverride? = null,
    val synopsis: String? = null,
    val publisher: String? = null,
    val publishDate: String? = null,
    val language: String? = null,
    val tags: List<String> = emptyList(),
    val pureTextCharCount: Int? = null,
    val rating: Float? = null,
    val isFavorite: Boolean = false,
    val isShelved: Boolean = false,
    val startedAtMillis: Long? = null,
    val finishedAtMillis: Long? = null,
    val readingResetAtMillis: Long? = null,
    val sourceSha256: String? = null,
    val remoteComicMeta: com.squartor.reader.comic.RemoteComicMeta? = null,
    val remoteNovelMeta: com.squartor.reader.novel.RemoteNovelMeta? = null,
    val metaUpdatedAtMillis: Long? = null,
    val cloudBlobKey: String? = null,
    val cloudCoverKey: String? = null,
    val isCloudOnly: Boolean = false,
) {
    val isLocalFileFormat: Boolean
        get() = format != BookFormat.webComic && format != BookFormat.webNovel
    val formatLabel: String
        get() = when (format) {
            BookFormat.epub -> "EPUB"
            BookFormat.txt -> "TXT"
            BookFormat.pdf -> "PDF"
            BookFormat.cbz -> "CBZ"
            BookFormat.mobi -> "MOBI"
            BookFormat.webComic -> remoteComicMeta?.sourceName?.trim()?.takeIf { it.isNotEmpty() } ?: "在线漫画"
            BookFormat.webNovel -> remoteNovelMeta?.sourceName?.trim()?.takeIf { it.isNotEmpty() } ?: "在线轻小说"
        }

    /**
     * 持久化「已读完」状态：只要曾经读到全书末尾（写入 `finishedAtMillis`）或当前进度已达 100%，
     * 即视为已读完；后续回看插图、重翻章节或从标注点进预览不会退回未读完，直到用户主动点击「重新阅读」。
     */
    val isFinished: Boolean
        get() = finishedAtMillis != null || progress >= BOOK_FINISHED_PROGRESS_THRESHOLD

    /**
     * Reconciles `finishedAtMillis` and `progress` when an ongoing online comic or light novel
     * publishes new chapters beyond the locally tracked chapter count.
     *
     * - Local finished books (EPUB/PDF/CBZ/TXT/MOBI) are untouched.
     * - If the source glitches and returns fewer or equal chapters, nothing is reverted.
     * - When genuine new chapters are appended beyond `nextChapterIndex`, `finishedAtMillis` is
     *   cleared so the book smoothly transitions from「已读完」back to「在读」without resetting the
     *   user's current chapter/page position, and `progress` is rescaled to the new total.
     */
    fun reconcileOnlineChapterExpansion(
        newChapterCount: Int,
        nextChapterIndex: Int,
        newChapters: List<ReaderChapter> = emptyList(),
    ): Pair<Long?, Double> {
        val isOnlineSerialized = format == BookFormat.webComic || format == BookFormat.webNovel
        val oldChapterCount = chapters.size
        if (!isOnlineSerialized || oldChapterCount <= 0 || newChapterCount <= oldChapterCount) {
            return finishedAtMillis to progress
        }
        if (format == BookFormat.webComic && newChapters.size == newChapterCount) {
            val activeTrack = resolveComicTrackIndicesForChapter(newChapters, nextChapterIndex)
            if (activeTrack != null) {
                val localIdx = activeTrack.indexOf(nextChapterIndex)
                if (localIdx >= activeTrack.lastIndex) {
                    return finishedAtMillis to progress
                }
                val oldTrack = resolveComicTrackIndicesForChapter(
                    chapters,
                    currentChapterIndex.coerceIn(0, oldChapterCount - 1),
                )
                val oldTrackCount = (oldTrack?.size ?: oldChapterCount).coerceAtLeast(1)
                val newTrackCount = activeTrack.size.coerceAtLeast(1)
                if (newTrackCount <= oldTrackCount) {
                    return finishedAtMillis to progress
                }
                val completedWeight = if (isFinished) {
                    oldTrackCount.toDouble()
                } else {
                    progress.coerceIn(0.0, 1.0) * oldTrackCount.toDouble()
                }
                val rescaled = (completedWeight / newTrackCount.toDouble()).coerceIn(0.0, 0.985)
                return null to rescaled
            }
        }
        if (nextChapterIndex >= newChapterCount - 1) {
            return finishedAtMillis to progress
        }
        val completedChapterWeight = if (isFinished) {
            oldChapterCount.toDouble()
        } else {
            progress.coerceIn(0.0, 1.0) * oldChapterCount.toDouble()
        }
        val rescaledProgress = (completedChapterWeight / newChapterCount.toDouble()).coerceIn(0.0, 0.985)
        return null to rescaledProgress
    }

    val allCustomShelfNames: Set<String>
        get() = buildSet {
            shelfName?.trim()?.takeIf { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }?.let { add(it) }
            extraShelfNames.forEach { raw ->
                raw.trim().takeIf { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }?.let { add(it) }
            }
        }

    fun belongsToCustomShelf(targetShelf: String): Boolean {
        if (targetShelf.isBlank() || targetShelf == DEFAULT_SHELF_NAME) return true
        return shelfName == targetShelf || extraShelfNames.contains(targetShelf)
    }

    val safeCurrentChapter: ReaderChapter
        get() = if (chapters.isEmpty()) {
            ReaderChapter(title = "正文", href = "", filePath = "")
        } else {
            chapters[currentChapterIndex.coerceIn(0, chapters.size - 1)]
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("author", author)
        put("format", format.name)
        put("bookDir", bookDir)
        put("sourcePath", sourcePath)
        put("importedAt", formatIso8601(importedAtMillis))
        put("chapters", JSONArray().apply { chapters.forEach { put(it.toJson()) } })
        put("coverPath", coverPath ?: JSONObject.NULL)
        put("currentChapterIndex", currentChapterIndex)
        put("currentPage", currentPage)
        put("pageCount", pageCount)
        put("progress", progress)
        put("lastReadAt", lastReadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        put("shelfName", shelfName ?: JSONObject.NULL)
        if (extraShelfNames.isNotEmpty()) {
            put("extraShelfNames", JSONArray().apply { extraShelfNames.forEach { put(it) } })
        }
        put("wordCount", wordCount ?: JSONObject.NULL)
        put("seriesOverride", seriesOverride ?: JSONObject.NULL)
        put("seriesOrder", seriesOrder ?: JSONObject.NULL)
        put("bookmarks", JSONArray().apply { bookmarks.forEach { put(it.toJson()) } })
        put("storageMode", storageMode.name)
        put("sourceUri", sourceUri ?: JSONObject.NULL)
        put("fileSizeBytes", fileSizeBytes)
        put("readingOverride", readingOverride?.toJson() ?: JSONObject.NULL)
        put("synopsis", synopsis ?: JSONObject.NULL)
        put("publisher", publisher ?: JSONObject.NULL)
        put("publishDate", publishDate ?: JSONObject.NULL)
        put("language", language ?: JSONObject.NULL)
        put("tags", JSONArray().apply { tags.forEach { put(it) } })
        put("pureTextCharCount", pureTextCharCount ?: JSONObject.NULL)
        put("rating", rating?.toDouble() ?: JSONObject.NULL)
        put("isFavorite", isFavorite)
        put("isShelved", isShelved)
        put("startedAt", startedAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        put("finishedAt", finishedAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        if (readingResetAtMillis != null) {
            put("readingResetAt", formatIso8601(readingResetAtMillis))
        }
        put("sourceSha256", sourceSha256 ?: JSONObject.NULL)
        put("remoteComicMeta", remoteComicMeta?.toJson() ?: JSONObject.NULL)
        put("remoteNovelMeta", remoteNovelMeta?.toJson() ?: JSONObject.NULL)
        if (metaUpdatedAtMillis != null) {
            put("metaUpdatedAt", formatIso8601(metaUpdatedAtMillis))
        }
        if (!cloudBlobKey.isNullOrBlank()) {
            put("cloudBlobKey", cloudBlobKey)
        }
        if (!cloudCoverKey.isNullOrBlank()) {
            put("cloudCoverKey", cloudCoverKey)
        }
        if (isCloudOnly) {
            put("isCloudOnly", true)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): BookEntry {
            val chaptersArr = obj.optJSONArray("chapters")
            val chapters = mutableListOf<ReaderChapter>()
            if (chaptersArr != null) {
                for (i in 0 until chaptersArr.length()) {
                    chaptersArr.optJSONObject(i)?.let { chapters.add(ReaderChapter.fromJson(it)) }
                }
            }
            val bookmarksArr = obj.optJSONArray("bookmarks")
            val bookmarks = mutableListOf<BookBookmark>()
            if (bookmarksArr != null) {
                for (i in 0 until bookmarksArr.length()) {
                    bookmarksArr.optJSONObject(i)?.let {
                        val bm = BookBookmark.fromJson(it)
                        if (bm.id.isNotEmpty()) bookmarks.add(bm)
                    }
                }
            }
            val rawStorageMode = obj.optString("storageMode").takeIf { it.isNotEmpty() && !obj.isNull("storageMode") }
            return BookEntry(
                id = obj.optString("id", ""),
                title = obj.optString("title", "未命名书籍").ifEmpty { "未命名书籍" },
                author = obj.optString("author", "未知作者").ifEmpty { "未知作者" },
                format = BookFormat.fromName(obj.optString("format")),
                bookDir = obj.optString("bookDir", ""),
                sourcePath = obj.optString("sourcePath", ""),
                importedAtMillis = parseIso8601(obj.optString("importedAt")) ?: System.currentTimeMillis(),
                chapters = chapters,
                coverPath = obj.optString("coverPath").takeIf { it.isNotEmpty() && !obj.isNull("coverPath") },
                currentChapterIndex = obj.optInt("currentChapterIndex", 0),
                currentPage = obj.optInt("currentPage", 0),
                pageCount = obj.optInt("pageCount", 1).coerceAtLeast(1),
                progress = obj.optDouble("progress", 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, 1.0) },
                lastReadAtMillis = if (obj.isNull("lastReadAt")) null else parseIso8601(obj.optString("lastReadAt")),
                shelfName = obj.optString("shelfName").takeIf { it.isNotEmpty() && !obj.isNull("shelfName") },
                extraShelfNames = buildList {
                    val arr = obj.optJSONArray("extraShelfNames")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val s = arr.optString(i, "").trim()
                            if (s.isNotEmpty() && s != DEFAULT_SHELF_NAME && !contains(s)) add(s)
                        }
                    }
                },
                wordCount = if (obj.isNull("wordCount") || !obj.has("wordCount")) null else obj.optInt("wordCount"),
                seriesOverride = obj.optString("seriesOverride").takeIf { it.isNotEmpty() && !obj.isNull("seriesOverride") },
                seriesOrder = if (obj.isNull("seriesOrder") || !obj.has("seriesOrder")) null else obj.optInt("seriesOrder"),
                bookmarks = bookmarks,
                storageMode = BookStorageMode.fromName(rawStorageMode),
                sourceUri = obj.optString("sourceUri").takeIf { it.isNotEmpty() && !obj.isNull("sourceUri") },
                fileSizeBytes = obj.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                readingOverride = BookReadingOverride.fromJson(obj.optJSONObject("readingOverride")),
                synopsis = obj.optString("synopsis").takeIf { it.isNotEmpty() && !obj.isNull("synopsis") },
                publisher = obj.optString("publisher").takeIf { it.isNotEmpty() && !obj.isNull("publisher") },
                publishDate = obj.optString("publishDate").takeIf { it.isNotEmpty() && !obj.isNull("publishDate") },
                language = obj.optString("language").takeIf { it.isNotEmpty() && !obj.isNull("language") },
                tags = buildList {
                    val tagsArr = obj.optJSONArray("tags")
                    if (tagsArr != null) {
                        for (i in 0 until tagsArr.length()) {
                            val tag = tagsArr.optString(i, "").trim()
                            if (tag.isNotEmpty() && !contains(tag)) add(tag)
                        }
                    }
                },
                pureTextCharCount = if (obj.isNull("pureTextCharCount") || !obj.has("pureTextCharCount")) {
                    null
                } else {
                    obj.optInt("pureTextCharCount").coerceAtLeast(0)
                },
                rating = if (obj.isNull("rating") || !obj.has("rating")) {
                    null
                } else {
                    obj.optDouble("rating").let { if (it.isNaN()) null else it.toFloat().coerceIn(0f, 5f) }
                },
                isFavorite = obj.optBoolean("isFavorite", false),
                isShelved = obj.optBoolean("isShelved", false),
                startedAtMillis = if (obj.isNull("startedAt") || !obj.has("startedAt")) null else parseIso8601(obj.optString("startedAt")),
                finishedAtMillis = if (obj.isNull("finishedAt") || !obj.has("finishedAt")) null else parseIso8601(obj.optString("finishedAt")),
                readingResetAtMillis = if (obj.isNull("readingResetAt") || !obj.has("readingResetAt")) {
                    null
                } else {
                    parseIso8601(obj.optString("readingResetAt"))
                },
                sourceSha256 = obj.optString("sourceSha256").takeIf { it.isNotEmpty() && !obj.isNull("sourceSha256") },
                remoteComicMeta = com.squartor.reader.comic.RemoteComicMeta.fromJson(obj.optJSONObject("remoteComicMeta")),
                remoteNovelMeta = com.squartor.reader.novel.RemoteNovelMeta.fromJson(obj.optJSONObject("remoteNovelMeta")),
                metaUpdatedAtMillis = if (obj.isNull("metaUpdatedAt") || !obj.has("metaUpdatedAt")) {
                    null
                } else {
                    parseIso8601(obj.optString("metaUpdatedAt"))
                },
                cloudBlobKey = obj.optString("cloudBlobKey").takeIf { it.isNotBlank() && !obj.isNull("cloudBlobKey") },
                cloudCoverKey = obj.optString("cloudCoverKey").takeIf { it.isNotBlank() && !obj.isNull("cloudCoverKey") },
                isCloudOnly = obj.optBoolean("isCloudOnly", false),
            )
        }
    }
}

@Immutable
data class ShelfBookBlock(
    val key: String,
    val title: String,
    val author: String,
    val books: List<BookEntry>,
) {
    val progress: Double = if (books.isEmpty()) 0.0 else books.sumOf { it.progress } / books.size
    val lastReadAtMillis: Long? = run {
        var maxVal: Long? = null
        for (book in books) {
            val t = book.lastReadAtMillis ?: continue
            if (maxVal == null || t > maxVal) maxVal = t
        }
        maxVal
    }
    val importedAtMillis: Long = run {
        var maxVal = 0L
        for (book in books) {
            if (book.importedAtMillis > maxVal) maxVal = book.importedAtMillis
        }
        maxVal
    }
}

data class ImportedFont(
    val name: String,
    val path: String,
    val cloudKey: String? = null,
    val importedAtMillis: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("path", path)
        if (!cloudKey.isNullOrBlank()) {
            put("cloudKey", cloudKey)
        }
        if (importedAtMillis > 0L) {
            put("importedAtMillis", importedAtMillis)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): ImportedFont = ImportedFont(
            name = obj.optString("name", "自定义字体").ifEmpty { "自定义字体" },
            path = obj.optString("path", ""),
            cloudKey = obj.optString("cloudKey", "").trim().takeIf { it.isNotEmpty() && !obj.isNull("cloudKey") },
            importedAtMillis = obj.optLong("importedAtMillis", 0L).coerceAtLeast(0L),
        )
    }
}

@Immutable
data class BookStorageItem(
    val bookId: String,
    val title: String,
    val bytes: Long,
    val storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
)

@Immutable
data class StorageStats(
    val booksBytes: Long,
    val cacheBytes: Long,
    val bookFilesBytes: Long = booksBytes,
    val coversAndFontsBytes: Long = 0L,
    val tempAndRenderCacheBytes: Long = cacheBytes,
    val metadataBytes: Long = 0L,
    val topLargestBooks: List<BookStorageItem> = emptyList(),
) {
    val totalBytes: Long
        get() = bookFilesBytes + coversAndFontsBytes + tempAndRenderCacheBytes + metadataBytes

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            if (bytes < 1024L * 1024L) return String.format("%.1f KB", bytes / 1024.0)
            if (bytes < 1024L * 1024L * 1024L) return String.format("%.1f MB", bytes / (1024.0 * 1024.0))
            return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

const val DEFAULT_SHELF_NAME = "__all__"
const val DEFAULT_SHELF_LABEL = "全部"

private val SXSY_PREFIX_REGEX = Regex("^sxsy[_-]org\\s*", RegexOption.IGNORE_CASE)

fun cleanBookTitle(raw: String): String {
    var s = raw.trim()
    if (s.startsWith("sxsy", ignoreCase = true)) {
        s = s.replace(SXSY_PREFIX_REGEX, "")
    }
    if (s.startsWith("【") && s.endsWith("】") && s.length > 2) {
        val inner = s.substring(1, s.length - 1)
        if (!inner.contains("【") && !inner.contains("】")) {
            s = inner.trim()
        }
    }
    return s.ifEmpty { raw }
}

fun parseIso8601(raw: String?): Long? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return try {
        OffsetDateTime.parse(raw).toInstant().toEpochMilli()
    } catch (_: Throwable) {
        try {
            LocalDateTime.parse(raw).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Throwable) {
            try {
                Instant.parse(raw).toEpochMilli()
            } catch (_: Throwable) {
                null
            }
        }
    }
}

fun formatIso8601(millis: Long): String {
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
}

internal val COMIC_VOLUME_CHAPTER_REGEX = Regex(
    """(第?\s*\d+\s*卷|卷\s*\d+|vol\.?\s*\d+|volume\s*\d+|单行本|單行本|全一册|全一冊|番外卷)""",
    RegexOption.IGNORE_CASE,
)

/**
 * For mixed online comics containing BOTH tankobon volumes (`单行本`) and serial episodes (`连载话`),
 * isolates the chapter indices belonging to the track that contains [activeChapterIndex].
 * Returns `null` when all chapters belong to a single track (homogeneous comic), so single-track
 * comics and novels always use the complete chapter list unchanged.
 */
fun resolveComicTrackIndicesForChapter(
    chapters: List<ReaderChapter>,
    activeChapterIndex: Int,
): List<Int>? {
    if (chapters.size < 2 || activeChapterIndex !in chapters.indices) return null
    val isVolumeFlags = BooleanArray(chapters.size) { idx ->
        COMIC_VOLUME_CHAPTER_REGEX.containsMatchIn(chapters[idx].title.trim())
    }
    var volumeCount = 0
    for (flag in isVolumeFlags) {
        if (flag) volumeCount++
    }
    if (volumeCount == 0 || volumeCount == chapters.size) return null
    val targetIsVolume = isVolumeFlags[activeChapterIndex]
    return buildList(if (targetIsVolume) volumeCount else chapters.size - volumeCount) {
        for (idx in chapters.indices) {
            if (isVolumeFlags[idx] == targetIsVolume) add(idx)
        }
    }
}

/**
 * Computes per-chapter weights favoring real character/word counts so zero-text front matter
 * (such as cover/illustration/TOC pages) does not inflate early progress to 10%+.
 * For sparsely populated online chapters (`null` wordCount or `null` cachedPageCount), unknown
 * chapters are estimated using the median of known positive counts instead of falling back to
 * `1.0`, preventing a single visited 25-page chapter from weighing 25x more than unvisited ones.
 */
fun buildChapterProgressWeights(chapters: List<ReaderChapter>): DoubleArray {
    if (chapters.isEmpty()) return DoubleArray(0)
    val hasWordCounts = chapters.any { (it.wordCount ?: 0) > 0 }
    if (hasWordCounts) {
        return DoubleArray(chapters.size) { idx ->
            (chapters[idx].wordCount ?: 0).coerceAtLeast(0).toDouble()
        }
    }
    val positivePageCounts = chapters.mapNotNull { it.cachedPageCount?.takeIf { pc -> pc > 0 } }
    if (positivePageCounts.isNotEmpty()) {
        val sorted = positivePageCounts.sorted()
        val medianPages = sorted[sorted.size / 2].toDouble().coerceAtLeast(1.0)
        return DoubleArray(chapters.size) { idx ->
            chapters[idx].cachedPageCount?.takeIf { it > 0 }?.toDouble() ?: medianPages
        }
    }
    return DoubleArray(chapters.size) { 1.0 }
}

/**
 * Computes normalized overall reading progress in [0.0, 1.0] weighted by chapter word/page length
 * when available, falling back cleanly to chapter count otherwise.
 * When [scopeByComicTrack] is true and a comic mixes tankobon volumes (`单行本`) with serial
 * episodes (`连载话`), progress and 100% completion are evaluated within the active track so
 * finishing all serial episodes cleanly reaches 100% even when bundled volumes are also listed.
 */
fun computeWeightedReadingProgress(
    chapters: List<ReaderChapter>,
    chapterCountFallback: Int,
    chapterIndex: Int,
    page: Int,
    pageCount: Int,
    isScrollAtBookEnd: Boolean = false,
    scopeByComicTrack: Boolean = false,
): Double {
    val count = if (chapters.isNotEmpty()) chapters.size else chapterCountFallback
    if (count <= 0) return 0.0
    if (isScrollAtBookEnd) return 1.0
    val safeRawChapter = chapterIndex.coerceIn(0, count - 1)
    if (scopeByComicTrack && chapters.isNotEmpty()) {
        val trackIndices = resolveComicTrackIndicesForChapter(chapters, safeRawChapter)
        if (trackIndices != null) {
            val localChapterIdx = trackIndices.indexOf(safeRawChapter).coerceAtLeast(0)
            val trackChapters = trackIndices.map { chapters[it] }
            return computeWeightedReadingProgress(
                chapters = trackChapters,
                chapterCountFallback = trackChapters.size,
                chapterIndex = localChapterIdx,
                page = page,
                pageCount = pageCount,
                isScrollAtBookEnd = false,
                scopeByComicTrack = false,
            )
        }
    }
    val safeChapter = safeRawChapter
    val safePageCount = pageCount.coerceAtLeast(1)
    val safePage = page.coerceIn(0, safePageCount - 1)
    val isLastChapter = safeChapter >= count - 1
    if (isLastChapter && safePage >= safePageCount - 1) return 1.0
    if (count == 1) {
        return if (safePageCount <= 1) 1.0 else (safePage.toDouble() / (safePageCount - 1).toDouble()).coerceIn(0.0, 0.9999)
    }
    val chapterFrac = if (safePageCount <= 1) 0.0 else safePage.toDouble() / (safePageCount - 1).toDouble()
    if (chapters.isEmpty()) {
        return ((safeChapter.toDouble() + chapterFrac) / count.toDouble()).coerceIn(0.0, 0.9999)
    }
    val weights = buildChapterProgressWeights(chapters)
    val totalWeight = weights.sum()
    if (totalWeight <= 0.0) {
        return ((safeChapter.toDouble() + chapterFrac) / count.toDouble()).coerceIn(0.0, 0.9999)
    }
    var prefixWeight = 0.0
    for (i in 0 until safeChapter) {
        prefixWeight += weights[i]
    }
    val curWeight = weights[safeChapter]
    return ((prefixWeight + curWeight * chapterFrac) / totalWeight).coerceIn(0.0, 0.9999)
}

const val BOOK_FINISHED_PROGRESS_THRESHOLD = 0.999999

/**
 * Converts normalized reading progress in [0.0, 1.0] to a display integer percentage in [0, 100]:
 * - Shows 100% ONLY when truly finished (`isFinished` or `progress >= BOOK_FINISHED_PROGRESS_THRESHOLD`).
 * - Caps unfinished books at 99% so long novels with dozens of pages left never prematurely show 100%.
 * - Shows at least 1% once reading has started (`progress > 0.0`).
 */
fun formatReadingProgressPercent(progress: Double, isFinished: Boolean = false): Int {
    val clamped = if (progress.isNaN()) 0.0 else progress.coerceIn(0.0, 1.0)
    if (isFinished || clamped >= BOOK_FINISHED_PROGRESS_THRESHOLD) return 100
    if (clamped <= 0.0) return 0
    return kotlin.math.round(clamped * 100.0).toInt().coerceIn(1, 99)
}

fun formatReadingProgressPercent(progress: Float, isFinished: Boolean = false): Int =
    formatReadingProgressPercent(progress.toDouble(), isFinished)

/**
 * Maps a normalized progress scrub fraction in [0f, 1f] back to (chapterIndex, inChapterFraction)
 * using the same weights as [computeWeightedReadingProgress].
 */
fun resolveWeightedProgressPosition(
    fraction: Float,
    chapters: List<ReaderChapter>,
    chapterCountFallback: Int,
): Pair<Int, Float> {
    val p = fraction.coerceIn(0f, 1f)
    val count = if (chapters.isNotEmpty()) chapters.size else chapterCountFallback
    if (count <= 1) return 0 to p
    if (p >= 0.996f) return (count - 1) to 1f
    if (chapters.isEmpty()) {
        val scaled = (p * count).coerceIn(0f, count - 0.0001f)
        val chIdx = scaled.toInt().coerceIn(0, count - 1)
        return chIdx to (scaled - chIdx).coerceIn(0f, 1f)
    }
    val weights = buildChapterProgressWeights(chapters)
    val totalWeight = weights.sum()
    if (totalWeight <= 0.0) {
        val scaled = (p * count).coerceIn(0f, count - 0.0001f)
        val chIdx = scaled.toInt().coerceIn(0, count - 1)
        return chIdx to (scaled - chIdx).coerceIn(0f, 1f)
    }
    if (p <= 0.0001f) return 0 to 0f
    val targetWeight = p.toDouble() * totalWeight
    var acc = 0.0
    for (i in 0 until count) {
        val w = weights[i]
        if (w <= 0.0) continue
        if (acc + w >= targetWeight) {
            val inChFrac = ((targetWeight - acc) / w).toFloat().coerceIn(0f, 1f)
            return i to inChFrac
        }
        acc += w
    }
    return (count - 1) to 1f
}
