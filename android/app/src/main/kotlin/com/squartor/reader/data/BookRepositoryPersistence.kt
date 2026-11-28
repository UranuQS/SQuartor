package com.squartor.reader.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.formatIso8601
import com.squartor.reader.model.parseIso8601
import java.io.ByteArrayInputStream
import java.io.File
import java.io.ObjectInputStream
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.URI
import java.net.URL
import java.security.KeyStore
import java.time.YearMonth
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.max
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistence, legacy SharedPreferences/Flutter decoding, AES-GCM credential encryption,
 * per-book atomic metadata I/O, Markdown note export, and WebDAV cloud sync engine
 * backing [BookRepository].
 */
internal object BookRepositoryPersistence {

    fun loadBooksWithStatus(
        repo: BookRepository,
        snapshot: Map<String, *>? = null,
    ): Pair<List<BookEntry>, Boolean> {
        if (readPrefRaw(repo, BookRepository.KEY_BOOKS, BookRepository.FALLBACK_KEY_BOOKS, snapshot) == null) {
            return emptyList<BookEntry>() to true
        }
        val arr = decodeJsonArrayFromPref(repo, BookRepository.KEY_BOOKS, BookRepository.FALLBACK_KEY_BOOKS, snapshot)
            ?: return emptyList<BookEntry>() to false
        val rawBooks = mutableListOf<BookEntry>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: when (val str = arr.optString(i)) {
                "" -> null
                else -> try {
                    JSONObject(str)
                } catch (_: Throwable) {
                    null
                }
            }
            if (item != null) {
                val book = BookEntry.fromJson(item)
                if (book.id.isNotEmpty()) {
                    rawBooks.add(book)
                }
            }
        }
        return rawBooks to true
    }

    fun saveBooks(repo: BookRepository, books: List<BookEntry>) {
        val arr = JSONArray()
        for (book in books) {
            arr.put(book.toJson())
        }
        repo.prefs.edit().putString(BookRepository.KEY_BOOKS, arr.toString()).apply()
    }

    fun saveBooksSync(repo: BookRepository, books: List<BookEntry>): Boolean {
        val arr = JSONArray()
        for (book in books) {
            arr.put(book.toJson())
        }
        return repo.prefs.edit().putString(BookRepository.KEY_BOOKS, arr.toString()).commit()
    }

    fun loadStyle(repo: BookRepository, snapshot: Map<String, *>? = null): ReadingStyle {
        val obj = decodeJsonObjectFromPref(repo, BookRepository.KEY_STYLE, BookRepository.FALLBACK_KEY_STYLE, snapshot)
            ?: return ReadingStyle()
        return ReadingStyle.fromJson(obj)
    }

    fun saveStyle(repo: BookRepository, style: ReadingStyle) {
        repo.prefs.edit().putString(BookRepository.KEY_STYLE, style.toJson().toString()).apply()
    }

    fun loadFonts(repo: BookRepository, snapshot: Map<String, *>? = null): List<ImportedFont> {
        val arr = decodeJsonArrayFromPref(repo, BookRepository.KEY_FONTS, BookRepository.FALLBACK_KEY_FONTS, snapshot)
            ?: return emptyList()
        val fonts = mutableListOf<ImportedFont>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: when (val str = arr.optString(i)) {
                "" -> null
                else -> try {
                    JSONObject(str)
                } catch (_: Throwable) {
                    null
                }
            }
            if (item != null) {
                val font = ImportedFont.fromJson(item)
                if (font.path.isNotEmpty()) {
                    fonts.add(font)
                }
            }
        }
        return fonts
    }

    fun saveFonts(repo: BookRepository, fonts: List<ImportedFont>) {
        val arr = JSONArray()
        for (font in fonts) {
            arr.put(font.toJson())
        }
        repo.prefs.edit().putString(BookRepository.KEY_FONTS, arr.toString()).apply()
    }

    fun loadReadingStats(
        repo: BookRepository,
        snapshot: Map<String, *>? = null,
    ): Map<String, Map<String, Int>> {
        val obj = decodeJsonObjectFromPref(
            repo,
            BookRepository.KEY_READING_STATS,
            BookRepository.FALLBACK_KEY_READING_STATS,
            snapshot,
        ) ?: return emptyMap()
        return parseReadingStatsObject(obj)
    }

    fun saveReadingStats(
        repo: BookRepository,
        stats: Map<String, Map<String, Int>>,
        synchronous: Boolean = false,
    ) {
        val outer = JSONObject()
        for ((bookId, dayMap) in stats) {
            val inner = JSONObject()
            for ((dateKey, seconds) in dayMap) {
                inner.put(dateKey, seconds)
            }
            outer.put(bookId, inner)
        }
        val editor = repo.prefs.edit().putString(BookRepository.KEY_READING_STATS, outer.toString())
        if (synchronous) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    fun appendReadingSession(repo: BookRepository, session: ReadingSession) {
        if (session.durationSec <= 0 || session.bookId.isBlank()) return
        synchronized(repo.sessionLogLock) {
            runCatching {
                val target = File(repo.statsRootDir, ReadingSession.fileNameFor(session.yearMonth()))
                target.parentFile?.mkdirs()
                target.appendText(session.toJsonLine() + "\n", Charsets.UTF_8)
            }
        }
    }

    fun loadReadingSessions(
        repo: BookRepository,
        yearMonths: Set<YearMonth>? = null,
    ): List<ReadingSession> {
        synchronized(repo.sessionLogLock) {
            val dir = repo.statsRootDir
            val files = if (yearMonths != null) {
                yearMonths.map { File(dir, ReadingSession.fileNameFor(it)) }.filter { it.isFile }
            } else {
                dir.listFiles { f -> f.isFile && f.name.startsWith("sessions-") && f.name.endsWith(".jsonl") }
                    ?.sortedBy { it.name }
                    .orEmpty()
            }
            if (files.isEmpty()) return emptyList()
            val out = ArrayList<ReadingSession>(128)
            for (file in files) {
                runCatching {
                    file.forEachLine(Charsets.UTF_8) { line ->
                        ReadingSession.fromJsonLine(line)?.let(out::add)
                    }
                }
            }
            return out
        }
    }

    fun loadShelves(repo: BookRepository, snapshot: Map<String, *>? = null): List<String> {
        val arr = decodeJsonArrayFromPref(repo, BookRepository.KEY_SHELVES, BookRepository.FALLBACK_KEY_SHELVES, snapshot)
            ?: return emptyList()
        val shelves = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val name = arr.optString(i, "").trim()
            if (name.isNotEmpty() && !shelves.contains(name)) {
                shelves.add(name)
            }
        }
        return shelves
    }

    fun saveShelves(repo: BookRepository, shelves: List<String>) {
        val arr = JSONArray()
        for (shelf in shelves) {
            val trimmed = shelf.trim()
            if (trimmed.isNotEmpty()) {
                arr.put(trimmed)
            }
        }
        repo.prefs.edit().putString(BookRepository.KEY_SHELVES, arr.toString()).apply()
    }

    fun loadCloudSyncSettings(repo: BookRepository, snapshot: Map<String, *>? = null): CloudSyncSettings {
        val obj = decodeJsonObjectFromPref(
            repo,
            BookRepository.KEY_CLOUD_SYNC,
            BookRepository.FALLBACK_KEY_CLOUD_SYNC,
            snapshot,
        ) ?: return CloudSyncSettings()
        val raw = CloudSyncSettings.fromJson(obj)
        return raw.copy(password = decryptCloudPassword(raw.password))
    }

    fun saveCloudSyncSettings(repo: BookRepository, settings: CloudSyncSettings) {
        val encrypted = settings.copy(password = encryptCloudPassword(settings.password))
        repo.prefs.edit().putString(BookRepository.KEY_CLOUD_SYNC, encrypted.toJson().toString()).apply()
    }

    fun loadTtsSettings(repo: BookRepository, snapshot: Map<String, *>? = null): TtsSettings {
        val obj = decodeJsonObjectFromPref(
            repo,
            BookRepository.KEY_TTS_SETTINGS,
            BookRepository.KEY_TTS_SETTINGS,
            snapshot,
        ) ?: return TtsSettings()
        val raw = TtsSettings.fromJson(obj)
        return raw.copy(customApiKey = decryptCloudPassword(raw.customApiKey))
    }

    fun saveTtsSettings(repo: BookRepository, settings: TtsSettings) {
        val encrypted = settings.copy(customApiKey = encryptCloudPassword(settings.customApiKey))
        repo.prefs.edit().putString(BookRepository.KEY_TTS_SETTINGS, encrypted.toJson().toString()).apply()
    }

    fun uploadCloudSync(
        settings: CloudSyncSettings,
        payload: JSONObject,
    ) {
        val folderUrl = resolveWebDavFolderUrl(settings)
        val fileUrl = URL(folderUrl, BookRepository.SYNC_FILE_NAME)
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)

        ensureRemoteWebDavFolder(folderUrl, settings)

        val conn = (fileUrl.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 25_000
            requestMethod = "PUT"
            doOutput = true
            setRequestProperty("Authorization", basicAuthHeader(settings))
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setFixedLengthStreamingMode(bytes.size)
        }
        try {
            conn.outputStream.use { out ->
                out.write(bytes)
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw buildHttpSyncException(conn, code, "上传失败")
            }
        } finally {
            conn.disconnect()
        }
    }

    fun downloadCloudSync(settings: CloudSyncSettings): JSONObject {
        val folderUrl = resolveWebDavFolderUrl(settings)
        val fileUrl = URL(folderUrl, BookRepository.SYNC_FILE_NAME)
        val conn = (fileUrl.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 25_000
            requestMethod = "GET"
            setRequestProperty("Authorization", basicAuthHeader(settings))
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                throw IllegalStateException("远端还没有同步数据，请先上传本机数据")
            }
            if (code !in 200..299) {
                throw buildHttpSyncException(conn, code, "下载失败")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return try {
                JSONObject(body)
            } catch (_: Throwable) {
                throw IllegalStateException("远端同步文件格式不正确")
            }
        } finally {
            conn.disconnect()
        }
    }

    fun buildCloudSyncPayload(
        books: List<BookEntry>,
        shelves: List<String>,
        readingStats: Map<String, Map<String, Int>>,
        nowMillis: Long = System.currentTimeMillis(),
    ): JSONObject {
        val payload = JSONObject()
        payload.put("schema", 1)
        payload.put("updatedAt", formatIso8601(nowMillis))

        val shelvesArr = JSONArray()
        shelves.forEach { shelvesArr.put(it) }
        payload.put("shelves", shelvesArr)

        val statsObj = JSONObject()
        for ((bookId, dayMap) in readingStats) {
            val inner = JSONObject()
            for ((dateKey, seconds) in dayMap) {
                inner.put(dateKey, seconds)
            }
            statsObj.put(bookId, inner)
        }
        payload.put("readingStats", statsObj)

        val booksArr = JSONArray()
        for (book in books) {
            val item = JSONObject()
            item.put("identity", BookRepository.syncStrictKey(book))
            item.put("identityBase", BookRepository.syncBaseKey(book))

            val bookStatsObj = JSONObject()
            readingStats[book.id]?.forEach { (dateKey, seconds) ->
                bookStatsObj.put(dateKey, seconds)
            }
            item.put("readingStats", bookStatsObj)
            item.put("title", book.title)
            item.put("author", book.author)
            item.put("format", book.format.name)
            item.put("chapterCount", book.chapters.size)
            item.put("wordCount", book.wordCount ?: JSONObject.NULL)
            item.put("currentChapterIndex", book.currentChapterIndex)
            item.put("currentPage", book.currentPage)
            item.put("pageCount", book.pageCount)
            item.put("progress", book.progress)
            item.put("lastReadAt", book.lastReadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
            item.put("shelfName", book.shelfName ?: JSONObject.NULL)

            val bmArr = JSONArray()
            book.bookmarks.forEach { bmArr.put(it.toJson()) }
            item.put("bookmarks", bmArr)
            booksArr.put(item)
        }
        payload.put("books", booksArr)
        return payload
    }

    fun mergeCloudSyncPayload(
        payload: JSONObject,
        localBooks: List<BookEntry>,
        localShelves: List<String>,
        localReadingStats: Map<String, Map<String, Int>>,
    ): CloudSyncMergeResult {
        var shelves = localShelves
        var shelvesChanged = false
        val shelvesArr = payload.optJSONArray("shelves")
        if (shelvesArr != null) {
            val remoteShelves = mutableListOf<String>()
            for (i in 0 until shelvesArr.length()) {
                val s = shelvesArr.optString(i, "").trim()
                if (s.isNotEmpty() && !remoteShelves.contains(s)) {
                    remoteShelves.add(s)
                }
            }
            if (remoteShelves != localShelves) {
                shelves = remoteShelves
                shelvesChanged = true
            }
        }

        var books = localBooks
        var booksChanged = false
        val mergedStats = LinkedHashMap<String, Map<String, Int>>(localReadingStats)
        var readingStatsChanged = false

        val remoteBooksArr = payload.optJSONArray("books")
        if (remoteBooksArr != null) {
            val remoteByKey = indexRemoteBooks(remoteBooksArr)
            val updatedBooks = mutableListOf<BookEntry>()
            for (book in localBooks) {
                val remote = findRemoteForBook(book, remoteByKey)
                if (remote != null) {
                    val (mergedBook, changed) = mergeSingleBook(book, remote)
                    if (changed) booksChanged = true
                    updatedBooks.add(mergedBook)

                    val remoteBookStatsObj = remote.optJSONObject("readingStats")
                    if (remoteBookStatsObj != null) {
                        val remoteBookStats = parseSingleBookStats(remoteBookStatsObj)
                        val existingBookStats = mergedStats[book.id] ?: emptyMap()
                        val combined = mergeDayStats(existingBookStats, remoteBookStats)
                        if (combined != existingBookStats) {
                            mergedStats[book.id] = combined
                            readingStatsChanged = true
                        }
                    }
                } else {
                    updatedBooks.add(book)
                }
            }
            books = updatedBooks
        }

        if (!readingStatsChanged) {
            val topLevelStatsObj = payload.optJSONObject("readingStats")
            if (topLevelStatsObj != null) {
                val remoteTopStats = parseReadingStatsObject(topLevelStatsObj)
                for ((bookId, remoteDayMap) in remoteTopStats) {
                    val existing = mergedStats[bookId] ?: emptyMap()
                    val combined = mergeDayStats(existing, remoteDayMap)
                    if (combined != existing) {
                        mergedStats[bookId] = combined
                        readingStatsChanged = true
                    }
                }
            }
        }

        return CloudSyncMergeResult(
            shelves = shelves,
            shelvesChanged = shelvesChanged,
            books = books,
            booksChanged = booksChanged,
            readingStats = mergedStats,
            readingStatsChanged = readingStatsChanged,
        )
    }

    fun loadBookAnnotations(
        repo: BookRepository,
        bookId: String,
        bookDirHint: String = "",
    ): List<ReaderAnnotation> {
        if (bookId.isBlank()) return emptyList()
        val file = resolvePerBookMetaFile(repo, bookId, bookDirHint, BookRepository.ANNOTATIONS_FILE_NAME)
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val ann = ReaderAnnotation.fromJson(obj)
                    if (ann.id.isNotBlank()) add(ann)
                }
            }.sortedWith(compareBy<ReaderAnnotation>({ it.chapterIndex }, { it.startCharOffset }, { it.createdAtMillis }))
        }.getOrElse { emptyList() }
    }

    fun saveBookAnnotations(
        repo: BookRepository,
        bookId: String,
        annotations: List<ReaderAnnotation>,
        bookDirHint: String = "",
    ) {
        if (bookId.isBlank()) return
        val file = resolvePerBookMetaFile(repo, bookId, bookDirHint, BookRepository.ANNOTATIONS_FILE_NAME)
        val arr = JSONArray().apply { annotations.forEach { put(it.toJson()) } }
        writeTextAtomically(file, arr.toString())
    }

    fun loadCharacterNotes(
        repo: BookRepository,
        bookId: String,
        bookDirHint: String = "",
    ): List<CharacterNote> {
        if (bookId.isBlank()) return emptyList()
        val file = resolvePerBookMetaFile(repo, bookId, bookDirHint, BookRepository.CHARACTERS_FILE_NAME)
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val note = CharacterNote.fromJson(obj)
                    if (note.id.isNotBlank() && note.name.isNotBlank()) add(note)
                }
            }.sortedBy { it.createdAtMillis }
        }.getOrElse { emptyList() }
    }

    fun saveCharacterNotes(
        repo: BookRepository,
        bookId: String,
        notes: List<CharacterNote>,
        bookDirHint: String = "",
    ) {
        if (bookId.isBlank()) return
        val file = resolvePerBookMetaFile(repo, bookId, bookDirHint, BookRepository.CHARACTERS_FILE_NAME)
        val arr = JSONArray().apply { notes.forEach { put(it.toJson()) } }
        writeTextAtomically(file, arr.toString())
    }

    fun loadColorSemantics(repo: BookRepository): Map<Int, String> {
        val merged = LinkedHashMap<Int, String>(BookRepository.DEFAULT_COLOR_SEMANTICS)
        val file = File(repo.rootDir, BookRepository.COLOR_SEMANTICS_FILE_NAME)
        if (file.exists() && file.isFile) {
            runCatching {
                val obj = JSONObject(file.readText(Charsets.UTF_8))
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val keyStr = keys.next()
                    val colorInt = keyStr.toIntOrNull() ?: continue
                    val label = obj.optString(keyStr, "").trim()
                    if (label.isNotEmpty()) {
                        merged[colorInt] = label
                    }
                }
            }
        }
        return merged
    }

    fun saveColorSemantics(repo: BookRepository, semantics: Map<Int, String>) {
        val file = File(repo.rootDir, BookRepository.COLOR_SEMANTICS_FILE_NAME)
        val obj = JSONObject()
        for ((color, label) in semantics) {
            val clean = label.trim()
            if (clean.isNotEmpty()) {
                obj.put(color.toString(), clean)
            }
        }
        writeTextAtomically(file, obj.toString())
    }

    fun exportBookAnnotationsMarkdown(
        book: BookEntry,
        annotations: List<ReaderAnnotation>,
        colorSemantics: Map<Int, String>,
        characterNotes: List<CharacterNote>,
    ): String {
        val sb = StringBuilder()
        sb.append("# 《").append(book.title).append("》 读书笔记\n\n")
        if (book.author.isNotBlank()) {
            sb.append("- **作者**：").append(book.author).append('\n')
        }
        sb.append("- **导出时间**：").append(formatIso8601(System.currentTimeMillis()).replace('T', ' ')).append('\n')
        sb.append("- **标注数**：").append(annotations.size)
        if (characterNotes.isNotEmpty()) {
            sb.append(" · **人物便签**：").append(characterNotes.size)
        }
        sb.append("\n\n")

        if (annotations.isEmpty() && characterNotes.isEmpty()) {
            sb.append("暂无划线标注或人物便签。\n")
            return sb.toString()
        }

        if (annotations.isNotEmpty()) {
            val sorted = annotations.sortedWith(
                compareBy<ReaderAnnotation>({ it.chapterIndex }, { it.startCharOffset }, { it.createdAtMillis }),
            )
            val grouped = sorted.groupBy { it.chapterIndex }
            for ((chIdx, list) in grouped) {
                val chTitle = book.chapters.getOrNull(chIdx)?.title?.takeIf { it.isNotBlank() }
                    ?: "第 ${chIdx + 1} 章"
                sb.append("## ").append(chTitle).append("\n\n")
                for (ann in list) {
                    val semantic = colorSemantics[ann.colorArgb]?.takeIf { it.isNotBlank() }
                    val tagLine = if (semantic != null) {
                        "`$semantic · ${ann.style.label}`"
                    } else {
                        "`${ann.style.label}`"
                    }
                    sb.append("- ").append(tagLine).append('\n')
                    sb.append("  > ").append(ann.quoteText.trim().replace("\n", "\n  > ")).append("\n\n")
                    val note = ann.noteText?.trim()
                    if (!note.isNullOrEmpty()) {
                        sb.append("  **想法**：").append(note).append("\n\n")
                    }
                }
            }
        }

        if (characterNotes.isNotEmpty()) {
            sb.append("## 人物便签\n\n")
            for (chNote in characterNotes) {
                sb.append("- **").append(chNote.name.trim()).append("**：").append(chNote.note.trim()).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun mergeSingleBook(book: BookEntry, remote: JSONObject): Pair<BookEntry, Boolean> {
        val remoteLastReadMillis = if (remote.isNull("lastReadAt")) {
            null
        } else {
            parseIso8601(remote.optString("lastReadAt"))
        }
        val hasRemoteProgress = remote.has("progress") && !remote.isNull("progress")
        val remoteProgress = if (hasRemoteProgress) {
            remote.optDouble("progress", book.progress).let {
                if (it.isNaN()) book.progress else it.coerceIn(0.0, 1.0)
            }
        } else {
            null
        }

        val remoteIsAhead = remoteProgress != null && remoteProgress > book.progress + 0.001
        val remoteIsNewer = remoteLastReadMillis != null &&
            (book.lastReadAtMillis == null || remoteLastReadMillis > book.lastReadAtMillis)
        val shouldUseRemotePosition = remoteIsAhead || remoteIsNewer

        val remoteBookmarksArr = remote.optJSONArray("bookmarks")
        val bookmarksById = LinkedHashMap<String, BookBookmark>()
        for (bm in book.bookmarks) {
            if (bm.id.isNotEmpty()) bookmarksById[bm.id] = bm
        }
        if (remoteBookmarksArr != null) {
            for (i in 0 until remoteBookmarksArr.length()) {
                val bmObj = remoteBookmarksArr.optJSONObject(i) ?: continue
                val bm = BookBookmark.fromJson(bmObj)
                if (bm.id.isNotEmpty()) {
                    bookmarksById[bm.id] = bm
                }
            }
        }
        val mergedBookmarks = bookmarksById.values.sortedByDescending { it.createdAtMillis }
        val bookmarkChanged = mergedBookmarks != book.bookmarks

        val remoteShelf = remote.optString("shelfName").takeIf {
            it.isNotEmpty() && !remote.isNull("shelfName")
        }
        val shouldUpdateShelf = remote.has("shelfName") && remoteShelf != book.shelfName

        if (!shouldUseRemotePosition && !bookmarkChanged && !shouldUpdateShelf) {
            return book to false
        }

        val maxChapterIdx = (book.chapters.size - 1).coerceAtLeast(0)
        val safeRemoteChapter = if (remote.has("currentChapterIndex") && !remote.isNull("currentChapterIndex")) {
            remote.optInt("currentChapterIndex", book.currentChapterIndex).coerceIn(0, maxChapterIdx)
        } else {
            book.currentChapterIndex
        }

        val updated = book.copy(
            currentChapterIndex = if (shouldUseRemotePosition) safeRemoteChapter else book.currentChapterIndex,
            currentPage = if (shouldUseRemotePosition) {
                remote.optInt("currentPage", book.currentPage).coerceAtLeast(0)
            } else {
                book.currentPage
            },
            pageCount = if (shouldUseRemotePosition) {
                remote.optInt("pageCount", book.pageCount).coerceAtLeast(1)
            } else {
                book.pageCount
            },
            progress = if (shouldUseRemotePosition) {
                remoteProgress ?: book.progress
            } else {
                book.progress
            },
            lastReadAtMillis = if (shouldUseRemotePosition && remoteLastReadMillis != null) {
                remoteLastReadMillis
            } else {
                book.lastReadAtMillis
            },
            shelfName = if (shouldUpdateShelf) remoteShelf else book.shelfName,
            bookmarks = mergedBookmarks,
        )
        return updated to true
    }

    private fun indexRemoteBooks(remoteBooksArr: JSONArray): Map<String, JSONObject> {
        val remoteByKey = HashMap<String, JSONObject>()
        val ambiguousKeys = HashSet<String>()

        fun addKey(key: String, remote: JSONObject) {
            if (key.isEmpty() || ambiguousKeys.contains(key)) return
            val existing = remoteByKey[key]
            if (existing == null || existing === remote) {
                remoteByKey[key] = remote
                return
            }
            remoteByKey.remove(key)
            ambiguousKeys.add(key)
        }

        for (i in 0 until remoteBooksArr.length()) {
            val remote = remoteBooksArr.optJSONObject(i) ?: continue
            for (key in matchKeysForRemote(remote)) {
                addKey(key, remote)
            }
        }
        return remoteByKey
    }

    private fun findRemoteForBook(
        book: BookEntry,
        remoteByIdentity: Map<String, JSONObject>,
    ): JSONObject? {
        val candidates = listOf(
            "strict:${BookRepository.syncStrictKey(book)}",
            "base:${BookRepository.syncBaseKey(book)}",
            "title:${BookRepository.syncTitleKey(book)}",
        )
        for (key in candidates) {
            remoteByIdentity[key]?.let { return it }
        }
        return null
    }

    private fun matchKeysForRemote(remote: JSONObject): Set<String> {
        val keys = LinkedHashSet<String>()
        val strictIdentity = remote.optString("identity", "").trim()
        if (strictIdentity.isNotEmpty() && !remote.isNull("identity")) {
            keys.add("strict:$strictIdentity")
        }
        val baseIdentity = remote.optString("identityBase", "").trim()
        if (baseIdentity.isNotEmpty() && !remote.isNull("identityBase")) {
            keys.add("base:$baseIdentity")
        }
        val format = remote.optString("format", "").trim().lowercase()
        val title = BookRepository.normalizeIdentityText(remote.optString("title", ""))
        val author = BookRepository.normalizeIdentityText(remote.optString("author", ""))
        if (format.isEmpty() || title.isEmpty()) return keys

        if (remote.has("chapterCount") && !remote.isNull("chapterCount")) {
            val chapterCount = remote.optInt("chapterCount", 0)
            keys.add("base:$format|$title|$author|$chapterCount")
            if (remote.has("wordCount") && !remote.isNull("wordCount")) {
                val wordCount = remote.optInt("wordCount", -1)
                keys.add("strict:$format|$title|$author|$chapterCount|$wordCount")
            }
        }
        keys.add("title:$format|$title|$author")
        return keys
    }

    private fun mergeDayStats(
        local: Map<String, Int>,
        remote: Map<String, Int>,
    ): Map<String, Int> {
        val merged = LinkedHashMap<String, Int>(local)
        for ((day, seconds) in remote) {
            merged[day] = max(merged[day] ?: 0, seconds)
        }
        return merged
    }

    private fun resolveWebDavFolderUrl(settings: CloudSyncSettings): URL {
        if (!settings.configured) {
            throw IllegalStateException("请先填写 WebDAV 地址、账号和密码")
        }
        val rawEndpoint = settings.endpoint.trim()
        val normalized = if (rawEndpoint.endsWith("/")) rawEndpoint else "$rawEndpoint/"
        val uri = try {
            URI(normalized)
        } catch (_: Throwable) {
            throw IllegalStateException("WebDAV 地址格式不正确")
        }
        val scheme = uri.scheme?.lowercase() ?: ""
        if (scheme != "http" && scheme != "https") {
            throw IllegalStateException("WebDAV 地址需要以 http 或 https 开头")
        }
        if (uri.host.isNullOrBlank()) {
            throw IllegalStateException("WebDAV 地址缺少服务器主机名")
        }
        val pathSegments = (uri.path ?: "").split('/').filter { it.isNotEmpty() }
        val folderUri = if (pathSegments.lastOrNull() == BookRepository.SYNC_FOLDER_NAME) {
            uri
        } else {
            uri.resolve("${BookRepository.SYNC_FOLDER_NAME}/")
        }
        return folderUri.toURL()
    }

    private fun ensureRemoteWebDavFolder(folderUrl: URL, settings: CloudSyncSettings) {
        var conn: HttpURLConnection? = null
        try {
            conn = (folderUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Authorization", basicAuthHeader(settings))
                setFixedLengthStreamingMode(0)
            }
            if (!setWebDavRequestMethod(conn, "MKCOL")) {
                return
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_CREATED ||
                code == HttpURLConnection.HTTP_OK ||
                code == HttpURLConnection.HTTP_NO_CONTENT ||
                code == HttpURLConnection.HTTP_BAD_METHOD ||
                code == 405
            ) {
                return
            }
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                throw buildHttpSyncException(conn, code, "创建同步文件夹失败")
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (_: Throwable) {
            // Best-effort MKCOL; some servers or Android HttpURLConnection implementations disallow MKCOL
        } finally {
            conn?.disconnect()
        }
    }

    private fun setWebDavRequestMethod(conn: HttpURLConnection, method: String): Boolean {
        return try {
            conn.requestMethod = method
            true
        } catch (_: ProtocolException) {
            try {
                var target: Any = conn
                try {
                    val delegateField = conn.javaClass.getDeclaredField("delegate")
                    delegateField.isAccessible = true
                    delegateField.get(conn)?.let { target = it }
                } catch (_: Throwable) {
                }
                var cls: Class<*>? = target.javaClass
                while (cls != null) {
                    try {
                        val methodField = cls.getDeclaredField("method")
                        methodField.isAccessible = true
                        methodField.set(target, method)
                        return true
                    } catch (_: NoSuchFieldException) {
                        cls = cls.superclass
                    }
                }
                false
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun basicAuthHeader(settings: CloudSyncSettings): String {
        val raw = "${settings.username}:${settings.password}".toByteArray(Charsets.UTF_8)
        return "Basic ${Base64.encodeToString(raw, Base64.NO_WRAP)}"
    }

    private fun buildHttpSyncException(
        conn: HttpURLConnection,
        code: Int,
        action: String,
    ): IllegalStateException {
        val detail = try {
            (conn.errorStream ?: conn.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        } catch (_: Throwable) {
            ""
        }
        val friendly = when (code) {
            HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN ->
                "账号或应用密码不正确，或没有写入权限"
            HttpURLConnection.HTTP_NOT_FOUND ->
                "远端路径不存在，请确认 WebDAV 地址是否正确"
            HttpURLConnection.HTTP_CONFLICT ->
                "父文件夹不存在，请检查 WebDAV 地址"
            HttpURLConnection.HTTP_BAD_METHOD ->
                "当前 WebDAV 地址不允许写入"
            else -> compactErrorDetail(detail)
        }
        val suffix = if (friendly.isEmpty()) "" else "：$friendly"
        return IllegalStateException("$action（HTTP $code）$suffix")
    }

    private fun compactErrorDetail(detail: String): String {
        val text = detail
            .replace(Regex("""<[^>]*>"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (text.isEmpty()) return ""
        return if (text.length <= 90) text else "${text.substring(0, 90)}..."
    }

    private fun parseReadingStatsObject(obj: JSONObject): Map<String, Map<String, Int>> {
        val keys = obj.keys()
        if (!keys.hasNext()) return emptyMap()
        val firstKey = keys.next()
        val firstVal = obj.opt(firstKey)
        if (firstVal is JSONObject) {
            val result = LinkedHashMap<String, Map<String, Int>>()
            val allKeys = obj.keys()
            while (allKeys.hasNext()) {
                val bookId = allKeys.next()
                val innerObj = obj.optJSONObject(bookId) ?: continue
                result[bookId] = parseSingleBookStats(innerObj)
            }
            return result
        }
        val legacyMap = parseSingleBookStats(obj)
        return if (legacyMap.isEmpty()) emptyMap() else mapOf("__legacy__" to legacyMap)
    }

    private fun parseSingleBookStats(obj: JSONObject): Map<String, Int> {
        val map = LinkedHashMap<String, Int>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            val v = obj.optInt(k, 0)
            if (v > 0) {
                map[k] = v
            }
        }
        return map
    }

    private fun readPrefRaw(
        repo: BookRepository,
        primaryKey: String,
        fallbackKey: String,
        snapshot: Map<String, *>? = null,
    ): Any? {
        val all = snapshot ?: repo.prefs.all
        return all[primaryKey] ?: all[fallbackKey]
    }

    private fun decodeJsonArrayFromPref(
        repo: BookRepository,
        primaryKey: String,
        fallbackKey: String,
        snapshot: Map<String, *>? = null,
    ): JSONArray? {
        val raw = readPrefRaw(repo, primaryKey, fallbackKey, snapshot) ?: return null
        when (raw) {
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) return null
                if (trimmed.startsWith(BookRepository.FLUTTER_LIST_PREFIX)) {
                    val rest = trimmed.removePrefix(BookRepository.FLUTTER_LIST_PREFIX).trim()
                    val jsonCandidate = if (rest.startsWith("!")) rest.substring(1).trim() else rest
                    if (jsonCandidate.startsWith("[")) {
                        return try {
                            JSONArray(jsonCandidate)
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    return decodeJavaSerializedList(rest)
                }
                if (trimmed.startsWith("[")) {
                    return try {
                        JSONArray(trimmed)
                    } catch (_: Throwable) {
                        null
                    }
                }
                return null
            }
            is Collection<*> -> {
                val arr = JSONArray()
                raw.forEach { item ->
                    if (item != null) arr.put(item)
                }
                return arr
            }
            else -> return null
        }
    }

    private fun decodeJsonObjectFromPref(
        repo: BookRepository,
        primaryKey: String,
        fallbackKey: String,
        snapshot: Map<String, *>? = null,
    ): JSONObject? {
        val raw = readPrefRaw(repo, primaryKey, fallbackKey, snapshot) as? String ?: return null
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        return try {
            JSONObject(trimmed)
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeJavaSerializedList(base64Payload: String): JSONArray? {
        return try {
            val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
            val list = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() as? List<*> }
                ?: return null
            val arr = JSONArray()
            for (item in list) {
                if (item != null) {
                    val s = item.toString().trim()
                    if (s.startsWith("{") && s.endsWith("}")) {
                        try {
                            arr.put(JSONObject(s))
                        } catch (_: Throwable) {
                            arr.put(s)
                        }
                    } else {
                        arr.put(s)
                    }
                }
            }
            arr
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateCloudSyncKey(): SecretKey {
        val keyStore = KeyStore.getInstance(BookRepository.KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(BookRepository.CLOUD_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, BookRepository.KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            BookRepository.CLOUD_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptCloudPassword(plain: String): String {
        if (plain.isEmpty() || plain.startsWith(BookRepository.CLOUD_PASSWORD_ENC_PREFIX)) return plain
        return try {
            val secretKey = getOrCreateCloudSyncKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            BookRepository.CLOUD_PASSWORD_ENC_PREFIX + java.util.Base64.getEncoder().encodeToString(combined)
        } catch (_: Throwable) {
            plain
        }
    }

    private fun decryptCloudPassword(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(BookRepository.CLOUD_PASSWORD_ENC_PREFIX)) return stored
        return try {
            val encoded = stored.removePrefix(BookRepository.CLOUD_PASSWORD_ENC_PREFIX)
            val combined = java.util.Base64.getDecoder().decode(encoded)
            if (combined.size <= BookRepository.GCM_IV_BYTES) return ""
            val iv = combined.copyOfRange(0, BookRepository.GCM_IV_BYTES)
            val cipherBytes = combined.copyOfRange(BookRepository.GCM_IV_BYTES, combined.size)
            val keyStore = KeyStore.getInstance(BookRepository.KEYSTORE_PROVIDER).apply { load(null) }
            val secretKey = keyStore.getKey(BookRepository.CLOUD_KEY_ALIAS, null) as? SecretKey ?: return ""
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(BookRepository.GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }

    private fun resolvePerBookMetaFile(
        repo: BookRepository,
        bookId: String,
        bookDirHint: String,
        fileName: String,
    ): File {
        val dir = bookDirHint.trim().takeIf { it.isNotEmpty() }?.let(::File)
            ?: File(repo.booksRootDir, bookId)
        return File(dir, fileName)
    }

    private fun writeTextAtomically(target: File, content: String) {
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(content, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
