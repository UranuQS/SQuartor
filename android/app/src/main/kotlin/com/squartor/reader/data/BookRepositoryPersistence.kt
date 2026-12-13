package com.squartor.reader.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.squartor.reader.comic.RemoteComicMeta
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.formatIso8601
import com.squartor.reader.model.parseIso8601
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.RemoteNovelMeta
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

    fun saveStyle(
        repo: BookRepository,
        style: ReadingStyle,
        updatedAtMillis: Long = System.currentTimeMillis(),
        touchTimestamp: Boolean = true,
    ) {
        val nextJson = style.toJson().toString()
        val prevJson = repo.prefs.getString(BookRepository.KEY_STYLE, null)
        val editor = repo.prefs.edit().putString(BookRepository.KEY_STYLE, nextJson)
        if (touchTimestamp && (prevJson != nextJson || repo.prefs.getLong(BookRepository.KEY_STYLE_UPDATED_AT, 0L) <= 0L)) {
            editor.putLong(BookRepository.KEY_STYLE_UPDATED_AT, updatedAtMillis.coerceAtLeast(1L))
        }
        editor.apply()
    }

    fun hasSavedStyle(repo: BookRepository): Boolean =
        repo.prefs.contains(BookRepository.KEY_STYLE) || repo.prefs.contains(BookRepository.FALLBACK_KEY_STYLE)

    fun loadStyleUpdatedAtMillis(repo: BookRepository): Long =
        repo.prefs.getLong(BookRepository.KEY_STYLE_UPDATED_AT, 0L).coerceAtLeast(0L)

    fun saveStyleUpdatedAtMillis(repo: BookRepository, timestampMillis: Long) {
        if (timestampMillis > 0L) {
            repo.prefs.edit().putLong(BookRepository.KEY_STYLE_UPDATED_AT, timestampMillis).apply()
        }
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

    fun saveTtsSettings(
        repo: BookRepository,
        settings: TtsSettings,
        updatedAtMillis: Long = System.currentTimeMillis(),
        touchTimestamp: Boolean = true,
    ) {
        val encrypted = settings.copy(customApiKey = encryptCloudPassword(settings.customApiKey))
        val nextJson = encrypted.toJson().toString()
        val prevJson = repo.prefs.getString(BookRepository.KEY_TTS_SETTINGS, null)
        val editor = repo.prefs.edit().putString(BookRepository.KEY_TTS_SETTINGS, nextJson)
        if (touchTimestamp && (prevJson != nextJson || repo.prefs.getLong(BookRepository.KEY_TTS_UPDATED_AT, 0L) <= 0L)) {
            editor.putLong(BookRepository.KEY_TTS_UPDATED_AT, updatedAtMillis.coerceAtLeast(1L))
        }
        editor.apply()
    }

    fun hasSavedTtsSettings(repo: BookRepository): Boolean =
        repo.prefs.contains(BookRepository.KEY_TTS_SETTINGS)

    fun loadTtsUpdatedAtMillis(repo: BookRepository): Long =
        repo.prefs.getLong(BookRepository.KEY_TTS_UPDATED_AT, 0L).coerceAtLeast(0L)

    fun saveTtsUpdatedAtMillis(repo: BookRepository, timestampMillis: Long) {
        if (timestampMillis > 0L) {
            repo.prefs.edit().putLong(BookRepository.KEY_TTS_UPDATED_AT, timestampMillis).apply()
        }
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
        style: ReadingStyle? = null,
        ttsSettings: TtsSettings? = null,
        styleUpdatedAtMillis: Long = 0L,
        ttsSettingsUpdatedAtMillis: Long = 0L,
        recentTransientBooks: List<BookEntry> = emptyList(),
        onlineBrowsePrefs: JSONObject? = null,
        veneraSourcesSnapshot: JSONObject? = null,
        legadoSourcesSnapshot: JSONObject? = null,
        pendingRemoteLocalBooks: List<JSONObject> = emptyList(),
    ): JSONObject {
        val payload = JSONObject()
        payload.put("schema", 2)
        payload.put("updatedAt", formatIso8601(nowMillis))
        payload.put("updatedAtMillis", nowMillis)

        val shelvesArr = JSONArray()
        shelves.forEach { shelvesArr.put(it) }
        payload.put("shelves", shelvesArr)

        if (style != null) {
            payload.put("style", style.toJson())
            payload.put("styleUpdatedAtMillis", if (styleUpdatedAtMillis > 0L) styleUpdatedAtMillis else nowMillis)
        }
        if (ttsSettings != null) {
            payload.put("ttsSettings", ttsSettings.toJson())
            payload.put("ttsSettingsUpdatedAtMillis", if (ttsSettingsUpdatedAtMillis > 0L) ttsSettingsUpdatedAtMillis else nowMillis)
        }
        if (onlineBrowsePrefs != null && onlineBrowsePrefs.length() > 0) {
            payload.put("onlineBrowsePrefs", onlineBrowsePrefs)
        }
        if (veneraSourcesSnapshot != null) {
            payload.put("veneraSources", veneraSourcesSnapshot)
        }
        if (legadoSourcesSnapshot != null) {
            payload.put("legadoSources", legadoSourcesSnapshot)
        }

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
            booksArr.put(serializeBookForCloudSync(book, readingStats[book.id]))
        }
        // Preserve previously downloaded remote local books that have not been re-imported on this
        // device yet, so syncing upward from a partially-restored device never wipes cloud history.
        if (pendingRemoteLocalBooks.isNotEmpty()) {
            val liveIndex = indexRemoteBooks(booksArr)
            for (pending in pendingRemoteLocalBooks) {
                val pendingKeys = matchKeysForRemote(pending)
                val alreadyRepresented = pendingKeys.any { liveIndex.containsKey(it) }
                if (!alreadyRepresented) {
                    booksArr.put(JSONObject(pending.toString()))
                }
            }
        }
        payload.put("books", booksArr)

        if (recentTransientBooks.isNotEmpty()) {
            val recentArr = JSONArray()
            for (tb in recentTransientBooks) {
                if (tb.format == BookFormat.webComic || tb.format == BookFormat.webNovel) {
                    recentArr.put(serializeBookForCloudSync(tb, readingStats[tb.id]))
                }
            }
            if (recentArr.length() > 0) {
                payload.put("recentTransientBooks", recentArr)
            }
        }
        return payload
    }

    private fun serializeBookForCloudSync(
        book: BookEntry,
        bookStats: Map<String, Int>?,
    ): JSONObject {
        val item = JSONObject()
        item.put("id", book.id)
        item.put("identity", BookRepository.syncStrictKey(book))
        item.put("identityBase", BookRepository.syncBaseKey(book))
        item.put("sourceSha256", book.sourceSha256 ?: JSONObject.NULL)
        item.put("sourceFileName", BookRepository.extractSourceFileName(book) ?: JSONObject.NULL)
        item.put("fileSizeBytes", book.fileSizeBytes)

        val bookStatsObj = JSONObject()
        bookStats?.forEach { (dateKey, seconds) ->
            if (seconds > 0) bookStatsObj.put(dateKey, seconds)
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
        item.put("importedAt", formatIso8601(book.importedAtMillis))
        item.put("lastReadAt", book.lastReadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        item.put("startedAt", book.startedAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        item.put("finishedAt", book.finishedAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        item.put("shelfName", book.shelfName ?: JSONObject.NULL)
        if (book.extraShelfNames.isNotEmpty()) {
            item.put("extraShelfNames", JSONArray().apply { book.extraShelfNames.forEach { put(it) } })
        }
        item.put("seriesOverride", book.seriesOverride ?: JSONObject.NULL)
        item.put("seriesOrder", book.seriesOrder ?: JSONObject.NULL)
        item.put("rating", book.rating?.toDouble() ?: JSONObject.NULL)
        item.put("isFavorite", book.isFavorite)
        item.put("readingOverride", book.readingOverride?.toJson() ?: JSONObject.NULL)
        if (book.metaUpdatedAtMillis != null) {
            item.put("metaUpdatedAt", formatIso8601(book.metaUpdatedAtMillis))
        }
        if (!book.synopsis.isNullOrBlank()) {
            item.put("synopsis", book.synopsis)
        }
        if (book.tags.isNotEmpty()) {
            item.put("tags", JSONArray().apply { book.tags.forEach { put(it) } })
        }

        val bmArr = JSONArray()
        book.bookmarks.forEach { bmArr.put(it.toJson()) }
        item.put("bookmarks", bmArr)

        if (book.format == BookFormat.webComic || book.format == BookFormat.webNovel) {
            item.put("remoteComicMeta", book.remoteComicMeta?.toJson() ?: JSONObject.NULL)
            item.put("remoteNovelMeta", book.remoteNovelMeta?.toJson() ?: JSONObject.NULL)
            if (book.chapters.isNotEmpty()) {
                item.put("chapters", JSONArray().apply { book.chapters.forEach { put(it.toJson()) } })
            }
        } else {
            encodeCustomCoverBase64IfUserEdited(book.coverPath)?.let { b64 ->
                item.put("customCoverJpegBase64", b64)
            }
        }
        return item
    }

    private fun isUserEditedCustomCoverPath(coverPath: String?): Boolean {
        val path = coverPath?.trim().orEmpty()
        if (path.isEmpty()) return false
        val name = File(path).name.lowercase()
        return name.startsWith("custom_cover")
    }

    private fun encodeCustomCoverBase64IfUserEdited(coverPath: String?): String? {
        if (!isUserEditedCustomCoverPath(coverPath)) return null
        val file = File(coverPath!!.trim())
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val bytes = runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxSide / (sample * 2) >= 420) sample *= 2
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts)
                if (decoded != null) {
                    val scale = (420f / maxOf(decoded.width, decoded.height).coerceAtLeast(1)).coerceAtMost(1f)
                    val outBmp = if (scale < 0.99f) {
                        val tw = (decoded.width * scale).toInt().coerceAtLeast(1)
                        val th = (decoded.height * scale).toInt().coerceAtLeast(1)
                        android.graphics.Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                    val baos = java.io.ByteArrayOutputStream()
                    outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, baos)
                    outBmp.recycle()
                    baos.toByteArray().takeIf { it.isNotEmpty() && it.size <= 160_000 }
                } else {
                    null
                }
            } else {
                null
            }
        }.getOrNull() ?: runCatching {
            file.readBytes().takeIf { it.isNotEmpty() && it.size <= 160_000 }
        }.getOrNull() ?: return null
        return runCatching { java.util.Base64.getEncoder().encodeToString(bytes) }.getOrNull()
    }

    private fun restoreCustomCoverFromBase64(
        book: BookEntry,
        base64: String,
        booksRootDir: File?,
    ): String? {
        if (base64.isBlank()) return null
        val bytes = runCatching { java.util.Base64.getDecoder().decode(base64.trim()) }.getOrNull()
            ?.takeIf { it.isNotEmpty() && it.size <= 200_000 }
            ?: return null
        val dir = when {
            book.bookDir.isNotBlank() -> File(book.bookDir).apply { mkdirs() }
            booksRootDir != null -> File(File(booksRootDir, "custom_covers"), book.id).apply { mkdirs() }
            else -> return null
        }
        val target = File(dir, "custom_cover_synced.jpg")
        val tmp = File(dir, "custom_cover_synced.jpg.tmp")
        return runCatching {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            if (target.exists() && target.length() > 0L) target.absolutePath else null
        }.getOrNull()
    }

    fun mergeCloudSyncPayload(
        payload: JSONObject,
        localBooks: List<BookEntry>,
        localShelves: List<String>,
        localReadingStats: Map<String, Map<String, Int>>,
        localStyle: ReadingStyle? = null,
        localTtsSettings: TtsSettings? = null,
        localRecentTransientBooks: List<BookEntry> = emptyList(),
        booksRootDirForOnline: File? = null,
        localStyleUpdatedAtMillis: Long = 0L,
        localTtsUpdatedAtMillis: Long = 0L,
        preferRemoteSettings: Boolean = false,
    ): CloudSyncMergeResult {
        var shelves = localShelves
        var shelvesChanged = false
        val shelvesArr = payload.optJSONArray("shelves")
        if (shelvesArr != null) {
            val mergedShelves = mutableListOf<String>()
            for (i in 0 until shelvesArr.length()) {
                val s = shelvesArr.optString(i, "").trim()
                if (s.isNotEmpty() && s != DEFAULT_SHELF_NAME && !mergedShelves.contains(s)) {
                    mergedShelves.add(s)
                }
            }
            for (localShelf in localShelves) {
                val s = localShelf.trim()
                if (s.isNotEmpty() && s != DEFAULT_SHELF_NAME && !mergedShelves.contains(s)) {
                    mergedShelves.add(s)
                }
            }
            if (mergedShelves != localShelves) {
                shelves = mergedShelves
                shelvesChanged = true
            }
        }

        val topLevelStats = payload.optJSONObject("readingStats")?.let { parseReadingStatsObject(it) } ?: emptyMap()
        var books = localBooks
        var booksChanged = false
        val mergedStats = LinkedHashMap<String, Map<String, Int>>(localReadingStats)
        var readingStatsChanged = false
        val unmatchedRemoteLocalBooks = mutableListOf<JSONObject>()
        val addedOnlineBookIds = LinkedHashSet<String>()

        val remoteBooksArr = payload.optJSONArray("books")
        if (remoteBooksArr != null) {
            val remoteList = ArrayList<JSONObject>(remoteBooksArr.length())
            for (i in 0 until remoteBooksArr.length()) {
                remoteBooksArr.optJSONObject(i)?.let { remoteList.add(it) }
            }
            val remoteByKey = indexRemoteBooks(remoteBooksArr)
            val matchedRemoteSet = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<JSONObject, Boolean>())
            val updatedBooks = ArrayList<BookEntry>(localBooks.size + 16)

            for (book in localBooks) {
                val remote = findRemoteForBook(book, remoteByKey)
                if (remote != null) {
                    matchedRemoteSet.add(remote)
                    val (mergedBook, changed) = mergeSingleBook(
                        book = book,
                        remote = remote,
                        isBackfillOrRestore = preferRemoteSettings,
                        booksRootDir = booksRootDirForOnline,
                    )
                    if (changed) booksChanged = true
                    updatedBooks.add(mergedBook)

                    val remoteBookStats = extractRemoteBookStats(remote, topLevelStats)
                    if (remoteBookStats.isNotEmpty()) {
                        val existingBookStats = mergedStats[mergedBook.id] ?: emptyMap()
                        val combined = mergeDayStats(existingBookStats, remoteBookStats)
                        if (combined != existingBookStats) {
                            mergedStats[mergedBook.id] = combined
                            readingStatsChanged = true
                        }
                    }
                } else {
                    updatedBooks.add(book)
                }
            }

            // Reconstruct missing online books (webComic / webNovel) directly, and stage unmatched
            // local books (epub/txt/pdf/cbz/mobi) for automatic backfill upon future local import!
            for (remote in remoteList) {
                if (matchedRemoteSet.contains(remote)) continue
                val remoteFormat = BookFormat.fromName(remote.optString("format", ""))
                val isOnlineBook = remoteFormat == BookFormat.webComic || remoteFormat == BookFormat.webNovel
                if (isOnlineBook) {
                    val reconstructed = reconstructOnlineBookFromCloud(remote, booksRootDirForOnline)
                    if (reconstructed != null) {
                        updatedBooks.add(reconstructed)
                        addedOnlineBookIds.add(reconstructed.id)
                        booksChanged = true
                        val remoteBookStats = extractRemoteBookStats(remote, topLevelStats)
                        if (remoteBookStats.isNotEmpty()) {
                            val existingBookStats = mergedStats[reconstructed.id] ?: emptyMap()
                            val combined = mergeDayStats(existingBookStats, remoteBookStats)
                            if (combined != existingBookStats) {
                                mergedStats[reconstructed.id] = combined
                                readingStatsChanged = true
                            }
                        }
                        for (shelfName in reconstructed.allCustomShelfNames) {
                            if (shelfName !in shelves) {
                                shelves = shelves + shelfName
                                shelvesChanged = true
                            }
                        }
                    }
                } else {
                    unmatchedRemoteLocalBooks.add(normalizePendingRemoteBookRecord(remote, topLevelStats))
                }
            }
            books = updatedBooks
        }

        // Only merge top-level readingStats for book IDs that actually exist in the live book list
        // (avoids polluting StatsScreen with dead pre-reinstall UUIDs while remaining 100% compatible
        // with legacy Schema v1 payloads where local book IDs were unchanged).
        val liveBookIds = books.mapTo(HashSet(books.size * 2)) { it.id }
        for ((bookId, remoteDayMap) in topLevelStats) {
            if (bookId !in liveBookIds) continue
            val existing = mergedStats[bookId] ?: emptyMap()
            val combined = mergeDayStats(existing, remoteDayMap)
            if (combined != existing) {
                mergedStats[bookId] = combined
                readingStatsChanged = true
            }
        }

        // Restore ReadingStyle using last-write-wins timestamp comparison during bidirectional sync
        // (while forced download always prefers remote; fresh installs with localStyleUpdatedAtMillis == 0L
        // also restore remote settings cleanly). Preserves device-local fontPath if remote font is absent.
        val remotePayloadUpdatedAtMillis = payload.optLong("updatedAtMillis", 0L).takeIf { it > 0L }
            ?: parseIso8601(payload.optString("updatedAt", "")) ?: 0L
        val remoteStyleUpdatedAtMillis = payload.optLong("styleUpdatedAtMillis", 0L).takeIf { it > 0L }
            ?: remotePayloadUpdatedAtMillis
        val remoteTtsUpdatedAtMillis = payload.optLong("ttsSettingsUpdatedAtMillis", 0L).takeIf { it > 0L }
            ?: remotePayloadUpdatedAtMillis

        var mergedStyle = localStyle
        var styleChanged = false
        var resolvedStyleUpdatedAtMillis = localStyleUpdatedAtMillis
        val remoteStyleObj = payload.optJSONObject("style")
        val remoteStyleIsNewer = preferRemoteSettings ||
            localStyle == null ||
            localStyleUpdatedAtMillis <= 0L ||
            (remoteStyleUpdatedAtMillis > 0L && remoteStyleUpdatedAtMillis > localStyleUpdatedAtMillis)
        if (remoteStyleObj != null && remoteStyleIsNewer) {
            val parsedStyle = runCatching { ReadingStyle.fromJson(remoteStyleObj) }.getOrNull()
            if (parsedStyle != null) {
                val remoteFont = parsedStyle.fontPath?.takeIf { it.isNotBlank() }
                val safeFontPath = when {
                    remoteFont != null && File(remoteFont).isFile -> remoteFont
                    else -> localStyle?.fontPath?.takeIf { it.isNotBlank() && File(it).isFile }
                }
                val sanitized = parsedStyle.copy(fontPath = safeFontPath)
                if (localStyle == null || sanitized != localStyle) {
                    mergedStyle = sanitized
                    styleChanged = true
                }
                if (remoteStyleUpdatedAtMillis > resolvedStyleUpdatedAtMillis) {
                    resolvedStyleUpdatedAtMillis = remoteStyleUpdatedAtMillis
                }
            }
        }

        // Restore TtsSettings using the same last-write-wins timestamp policy
        var mergedTts = localTtsSettings
        var ttsChanged = false
        var resolvedTtsUpdatedAtMillis = localTtsUpdatedAtMillis
        val remoteTtsObj = payload.optJSONObject("ttsSettings")
        val remoteTtsIsNewer = preferRemoteSettings ||
            localTtsSettings == null ||
            localTtsUpdatedAtMillis <= 0L ||
            (remoteTtsUpdatedAtMillis > 0L && remoteTtsUpdatedAtMillis > localTtsUpdatedAtMillis)
        if (remoteTtsObj != null && remoteTtsIsNewer) {
            val parsedTts = runCatching { TtsSettings.fromJson(remoteTtsObj) }.getOrNull()
            if (parsedTts != null) {
                val resolvedTts = if (parsedTts.customApiKey.isBlank() && !localTtsSettings?.customApiKey.isNullOrBlank()) {
                    parsedTts.copy(customApiKey = localTtsSettings.customApiKey)
                } else {
                    parsedTts
                }
                if (localTtsSettings == null || resolvedTts != localTtsSettings) {
                    mergedTts = resolvedTts
                    ttsChanged = true
                }
                if (remoteTtsUpdatedAtMillis > resolvedTtsUpdatedAtMillis) {
                    resolvedTtsUpdatedAtMillis = remoteTtsUpdatedAtMillis
                }
            }
        }
        val shouldApplyOnlineBrowsePrefs = preferRemoteSettings ||
            localStyleUpdatedAtMillis <= 0L ||
            (remotePayloadUpdatedAtMillis > 0L && remotePayloadUpdatedAtMillis > localStyleUpdatedAtMillis)

        // Restore recentTransientBooks (online browsing history not yet added to shelf)
        var mergedTransient: List<BookEntry>? = null
        var transientChanged = false
        val remoteTransientArr = payload.optJSONArray("recentTransientBooks")
        if (remoteTransientArr != null && remoteTransientArr.length() > 0) {
            val byId = LinkedHashMap<String, BookEntry>()
            for (b in localRecentTransientBooks) {
                if (b.id !in liveBookIds) byId[b.id] = b
            }
            for (i in 0 until remoteTransientArr.length()) {
                val obj = remoteTransientArr.optJSONObject(i) ?: continue
                val reconstructed = reconstructOnlineBookFromCloud(obj, booksRootDirForOnline) ?: continue
                if (reconstructed.id in liveBookIds) continue
                val existing = byId[reconstructed.id]
                if (existing == null || (reconstructed.lastReadAtMillis ?: 0L) > (existing.lastReadAtMillis ?: 0L)) {
                    byId[reconstructed.id] = reconstructed
                }
            }
            val nextTransient = byId.values.sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }.take(30)
            if (nextTransient != localRecentTransientBooks) {
                mergedTransient = nextTransient
                transientChanged = true
            }
        }

        return CloudSyncMergeResult(
            shelves = shelves,
            shelvesChanged = shelvesChanged,
            books = books,
            booksChanged = booksChanged,
            readingStats = mergedStats,
            readingStatsChanged = readingStatsChanged,
            style = mergedStyle,
            styleChanged = styleChanged,
            styleUpdatedAtMillis = resolvedStyleUpdatedAtMillis,
            ttsSettings = mergedTts,
            ttsSettingsChanged = ttsChanged,
            ttsSettingsUpdatedAtMillis = resolvedTtsUpdatedAtMillis,
            recentTransientBooks = mergedTransient,
            recentTransientBooksChanged = transientChanged,
            onlineBrowsePrefs = payload.optJSONObject("onlineBrowsePrefs"),
            shouldApplyOnlineBrowsePrefs = shouldApplyOnlineBrowsePrefs,
            veneraSourcesSnapshot = payload.optJSONObject("veneraSources"),
            legadoSourcesSnapshot = payload.optJSONObject("legadoSources"),
            unmatchedRemoteLocalBooks = unmatchedRemoteLocalBooks,
            addedOnlineBookIds = addedOnlineBookIds,
        )
    }

    fun loadPendingCloudBooks(repo: BookRepository): List<JSONObject> {
        val file = File(repo.rootDir, BookRepository.PENDING_CLOUD_BOOKS_FILE_NAME)
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(it) }
                }
            }
        }.getOrElse { emptyList() }
    }

    fun savePendingCloudBooks(repo: BookRepository, entries: List<JSONObject>) {
        val file = File(repo.rootDir, BookRepository.PENDING_CLOUD_BOOKS_FILE_NAME)
        if (entries.isEmpty()) {
            runCatching { if (file.exists()) file.delete() }
            return
        }
        val arr = JSONArray()
        entries.forEach { arr.put(it) }
        writeTextAtomically(file, arr.toString())
    }

    fun mergeAndSavePendingCloudBooks(repo: BookRepository, incoming: List<JSONObject>): Int {
        if (incoming.isEmpty()) return loadPendingCloudBooks(repo).size
        val existing = loadPendingCloudBooks(repo)
        val merged = ArrayList<JSONObject>(existing.size + incoming.size)
        val incomingArr = JSONArray().apply { incoming.forEach { put(it) } }
        val incomingIndex = indexRemoteBooks(incomingArr)
        // Incoming cloud records take precedence over stale pending records for the same book
        for (old in existing) {
            val oldKeys = matchKeysForRemote(old)
            if (oldKeys.none { incomingIndex.containsKey(it) }) {
                merged.add(old)
            }
        }
        merged.addAll(incoming)
        savePendingCloudBooks(repo, merged)
        return merged.size
    }

    fun applyPendingCloudBackfill(
        repo: BookRepository,
        importedBooks: List<BookEntry>,
        currentStats: Map<String, Map<String, Int>>,
    ): CloudBackfillResult {
        if (importedBooks.isEmpty()) {
            return CloudBackfillResult(
                books = importedBooks,
                matchedCount = 0,
                readingStats = currentStats,
                readingStatsChanged = false,
                discoveredShelves = emptyList(),
            )
        }
        val pending = loadPendingCloudBooks(repo)
        if (pending.isEmpty()) {
            return CloudBackfillResult(
                books = importedBooks,
                matchedCount = 0,
                readingStats = currentStats,
                readingStatsChanged = false,
                discoveredShelves = emptyList(),
            )
        }
        val pendingArr = JSONArray().apply { pending.forEach { put(it) } }
        val pendingIndex = indexRemoteBooks(pendingArr)
        val consumed = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<JSONObject, Boolean>())
        val nextStats = LinkedHashMap<String, Map<String, Int>>(currentStats)
        var statsChanged = false
        var matchedCount = 0
        val discoveredShelves = LinkedHashSet<String>()

        val backfilled = importedBooks.map { book ->
            val remote = findRemoteForBook(book, pendingIndex)
            if (remote != null && !consumed.contains(remote)) {
                consumed.add(remote)
                matchedCount++
                val (mergedBook, _) = mergeSingleBook(
                    book = book,
                    remote = remote,
                    isBackfillOrRestore = true,
                    booksRootDir = repo.booksRootDir,
                )
                val remoteStats = extractRemoteBookStats(remote, emptyMap())
                if (remoteStats.isNotEmpty()) {
                    val existing = nextStats[mergedBook.id] ?: emptyMap()
                    val combined = mergeDayStats(existing, remoteStats)
                    if (combined != existing) {
                        nextStats[mergedBook.id] = combined
                        statsChanged = true
                    }
                }
                mergedBook.allCustomShelfNames.forEach { discoveredShelves.add(it) }
                mergedBook
            } else {
                book
            }
        }

        if (consumed.isNotEmpty()) {
            val remaining = pending.filterNot { consumed.contains(it) }
            savePendingCloudBooks(repo, remaining)
        }
        return CloudBackfillResult(
            books = backfilled,
            matchedCount = matchedCount,
            readingStats = nextStats,
            readingStatsChanged = statsChanged,
            discoveredShelves = discoveredShelves.toList(),
        )
    }

    private fun extractRemoteBookStats(
        remote: JSONObject,
        topLevelStats: Map<String, Map<String, Int>>,
    ): Map<String, Int> {
        val embedded = remote.optJSONObject("readingStats")?.let { parseSingleBookStats(it) } ?: emptyMap()
        val remoteId = remote.optString("id", "").trim()
        val fromTop = if (remoteId.isNotEmpty()) topLevelStats[remoteId].orEmpty() else emptyMap()
        return when {
            embedded.isEmpty() -> fromTop
            fromTop.isEmpty() -> embedded
            else -> mergeDayStats(embedded, fromTop)
        }
    }

    private fun normalizePendingRemoteBookRecord(
        remote: JSONObject,
        topLevelStats: Map<String, Map<String, Int>>,
    ): JSONObject {
        val copy = JSONObject(remote.toString())
        val mergedStats = extractRemoteBookStats(remote, topLevelStats)
        if (mergedStats.isNotEmpty()) {
            val statsObj = JSONObject()
            mergedStats.forEach { (k, v) -> if (v > 0) statsObj.put(k, v) }
            copy.put("readingStats", statsObj)
        }
        return copy
    }

    private fun reconstructOnlineBookFromCloud(
        remote: JSONObject,
        booksRootDir: File?,
    ): BookEntry? {
        val format = BookFormat.fromName(remote.optString("format", ""))
        val comicMeta = RemoteComicMeta.fromJson(remote.optJSONObject("remoteComicMeta"))
        val novelMeta = RemoteNovelMeta.fromJson(remote.optJSONObject("remoteNovelMeta"))
        if (format == BookFormat.webComic && comicMeta == null) return null
        if (format == BookFormat.webNovel && novelMeta == null) return null
        if (format != BookFormat.webComic && format != BookFormat.webNovel) return null

        val remoteId = remote.optString("id", "").trim().ifEmpty { BookRepository.newBookId() }
        val chaptersArr = remote.optJSONArray("chapters")
        val chapters = buildList {
            if (chaptersArr != null) {
                for (i in 0 until chaptersArr.length()) {
                    chaptersArr.optJSONObject(i)?.let { add(ReaderChapter.fromJson(it)) }
                }
            }
        }
        val bookmarksArr = remote.optJSONArray("bookmarks")
        val bookmarks = buildList {
            if (bookmarksArr != null) {
                for (i in 0 until bookmarksArr.length()) {
                    bookmarksArr.optJSONObject(i)?.let {
                        val bm = BookBookmark.fromJson(it)
                        if (bm.id.isNotEmpty()) add(bm)
                    }
                }
            }
        }.sortedByDescending { it.createdAtMillis }
        val extraShelves = buildList {
            val arr = remote.optJSONArray("extraShelfNames")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty() && s != DEFAULT_SHELF_NAME && !contains(s)) add(s)
                }
            }
        }
        val tags = buildList {
            val arr = remote.optJSONArray("tags")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val t = arr.optString(i, "").trim()
                    if (t.isNotEmpty() && !contains(t)) add(t)
                }
            }
        }
        val bookDirPath = booksRootDir?.let { File(it, remoteId).apply { mkdirs() }.absolutePath }.orEmpty()
        val sourcePath = when (format) {
            BookFormat.webComic -> "webcomic://${comicMeta!!.sourceKey}/${comicMeta.comicId}"
            BookFormat.webNovel -> "webnovel://${novelMeta!!.sourceUrl}/${novelMeta.bookUrl}"
            BookFormat.epub, BookFormat.txt, BookFormat.pdf, BookFormat.cbz, BookFormat.mobi -> ""
        }
        val rawOverride = BookReadingOverride.fromJson(remote.optJSONObject("readingOverride"))
        val safeOverride = rawOverride?.let { ov ->
            val fp = ov.fontPath?.takeIf { it.isNotBlank() && File(it).isFile }
            ov.copy(fontPath = fp)
        }
        return BookEntry(
            id = remoteId,
            title = remote.optString("title", "未命名书籍").ifBlank { "未命名书籍" },
            author = remote.optString("author", "未知作者").ifBlank { "未知作者" },
            format = format,
            bookDir = bookDirPath,
            sourcePath = sourcePath,
            importedAtMillis = parseIso8601(remote.optString("importedAt")) ?: System.currentTimeMillis(),
            chapters = chapters,
            coverPath = null,
            currentChapterIndex = remote.optInt("currentChapterIndex", 0).coerceAtLeast(0),
            currentPage = remote.optInt("currentPage", 0).coerceAtLeast(0),
            pageCount = remote.optInt("pageCount", 1).coerceAtLeast(1),
            progress = remote.optDouble("progress", 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, 1.0) },
            lastReadAtMillis = if (remote.isNull("lastReadAt")) null else parseIso8601(remote.optString("lastReadAt")),
            shelfName = remote.optString("shelfName").takeIf { it.isNotEmpty() && !remote.isNull("shelfName") },
            extraShelfNames = extraShelves,
            wordCount = if (remote.isNull("wordCount") || !remote.has("wordCount")) null else remote.optInt("wordCount"),
            seriesOverride = remote.optString("seriesOverride").takeIf { it.isNotEmpty() && !remote.isNull("seriesOverride") },
            seriesOrder = if (remote.isNull("seriesOrder") || !remote.has("seriesOrder")) null else remote.optInt("seriesOrder"),
            bookmarks = bookmarks,
            storageMode = BookStorageMode.MANAGED_COPY,
            readingOverride = safeOverride,
            synopsis = remote.optString("synopsis").takeIf { it.isNotEmpty() && !remote.isNull("synopsis") },
            tags = tags,
            rating = if (remote.isNull("rating") || !remote.has("rating")) {
                null
            } else {
                remote.optDouble("rating").let { if (it.isNaN()) null else it.toFloat().coerceIn(0f, 5f) }
            },
            isFavorite = remote.optBoolean("isFavorite", false),
            startedAtMillis = if (remote.isNull("startedAt") || !remote.has("startedAt")) null else parseIso8601(remote.optString("startedAt")),
            finishedAtMillis = if (remote.isNull("finishedAt") || !remote.has("finishedAt")) null else parseIso8601(remote.optString("finishedAt")),
            remoteComicMeta = comicMeta,
            remoteNovelMeta = novelMeta,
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

    private fun mergeSingleBook(
        book: BookEntry,
        remote: JSONObject,
        isBackfillOrRestore: Boolean = false,
        booksRootDir: File? = null,
    ): Pair<BookEntry, Boolean> {
        val remoteLastReadMillis = if (remote.isNull("lastReadAt")) {
            null
        } else {
            parseIso8601(remote.optString("lastReadAt"))
        }
        val remoteStartedAtMillis = if (remote.isNull("startedAt") || !remote.has("startedAt")) {
            null
        } else {
            parseIso8601(remote.optString("startedAt"))
        }
        val remoteFinishedAtMillis = if (remote.isNull("finishedAt") || !remote.has("finishedAt")) {
            null
        } else {
            parseIso8601(remote.optString("finishedAt"))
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

        val remoteExtraShelves = if (remote.has("extraShelfNames")) {
            buildList {
                val arr = remote.optJSONArray("extraShelfNames")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "").trim()
                        if (s.isNotEmpty() && s != DEFAULT_SHELF_NAME && s != remoteShelf && !contains(s)) add(s)
                    }
                }
            }
        } else {
            book.extraShelfNames
        }
        val shouldUpdateExtraShelves = remote.has("extraShelfNames") && remoteExtraShelves != book.extraShelfNames

        val remoteSeriesOverride = remote.optString("seriesOverride").takeIf {
            it.isNotEmpty() && !remote.isNull("seriesOverride")
        }
        val shouldUpdateSeries = remote.has("seriesOverride") &&
            remoteSeriesOverride != null &&
            remoteSeriesOverride != book.seriesOverride

        val remoteSeriesOrder = if (remote.has("seriesOrder") && !remote.isNull("seriesOrder")) {
            remote.optInt("seriesOrder")
        } else {
            null
        }
        val shouldUpdateSeriesOrder = remoteSeriesOrder != null && remoteSeriesOrder != book.seriesOrder

        val remoteRating = if (remote.has("rating") && !remote.isNull("rating")) {
            remote.optDouble("rating").let { if (it.isNaN()) null else it.toFloat().coerceIn(0f, 5f) }
        } else {
            null
        }
        val nextRating = remoteRating ?: book.rating
        val ratingChanged = nextRating != book.rating

        val nextFavorite = if (remote.has("isFavorite") && !remote.isNull("isFavorite")) {
            book.isFavorite || remote.optBoolean("isFavorite", false)
        } else {
            book.isFavorite
        }
        val favoriteChanged = nextFavorite != book.isFavorite

        val nextStartedAt = when {
            book.startedAtMillis == null -> remoteStartedAtMillis
            remoteStartedAtMillis == null -> book.startedAtMillis
            else -> minOf(book.startedAtMillis, remoteStartedAtMillis)
        }
        val startedChanged = nextStartedAt != book.startedAtMillis

        val nextFinishedAt = when {
            book.finishedAtMillis == null -> remoteFinishedAtMillis
            remoteFinishedAtMillis == null -> book.finishedAtMillis
            else -> maxOf(book.finishedAtMillis, remoteFinishedAtMillis)
        }
        val finishedChanged = nextFinishedAt != book.finishedAtMillis

        val parsedOverride = BookReadingOverride.fromJson(remote.optJSONObject("readingOverride"))
        val nextOverride = if (parsedOverride != null && book.readingOverride == null) {
            val safeFont = parsedOverride.fontPath?.takeIf { it.isNotBlank() && File(it).isFile }
            parsedOverride.copy(fontPath = safeFont)
        } else {
            book.readingOverride
        }
        val overrideChanged = nextOverride != book.readingOverride

        val remoteMetaUpdatedAtMillis = if (remote.isNull("metaUpdatedAt") || !remote.has("metaUpdatedAt")) {
            null
        } else {
            parseIso8601(remote.optString("metaUpdatedAt"))
        }
        val remoteMetaNewer = remoteMetaUpdatedAtMillis != null &&
            (book.metaUpdatedAtMillis == null || remoteMetaUpdatedAtMillis > book.metaUpdatedAtMillis)
        val preferRemoteMeta = isBackfillOrRestore || remoteMetaNewer

        val remoteTitle = remote.optString("title", "").trim().takeIf {
            it.isNotEmpty() && !remote.isNull("title") && it != "未命名书籍"
        }
        val nextTitle = if (preferRemoteMeta && remoteTitle != null && remoteTitle != book.title) {
            remoteTitle
        } else {
            book.title
        }
        val titleChanged = nextTitle != book.title

        val remoteAuthor = remote.optString("author", "").trim().takeIf {
            it.isNotEmpty() && !remote.isNull("author")
        }
        val localAuthorMissing = book.author.isBlank() || book.author == "未知作者"
        val nextAuthor = when {
            preferRemoteMeta && remoteAuthor != null && remoteAuthor != book.author -> remoteAuthor
            localAuthorMissing && remoteAuthor != null && remoteAuthor != "未知作者" -> remoteAuthor
            else -> book.author
        }
        val authorChanged = nextAuthor != book.author

        val remoteSynopsis = remote.optString("synopsis", "").trim().takeIf {
            it.isNotEmpty() && !remote.isNull("synopsis")
        }
        val nextSynopsis = when {
            preferRemoteMeta && remoteSynopsis != null -> remoteSynopsis
            book.synopsis.isNullOrBlank() && remoteSynopsis != null -> remoteSynopsis
            else -> book.synopsis
        }
        val synopsisChanged = nextSynopsis != book.synopsis

        val remoteTags = if (remote.has("tags") && !remote.isNull("tags")) {
            buildList {
                val arr = remote.optJSONArray("tags")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val t = arr.optString(i, "").trim()
                        if (t.isNotEmpty() && !contains(t)) add(t)
                    }
                }
            }
        } else {
            emptyList()
        }
        val nextTags = when {
            preferRemoteMeta && remoteTags.isNotEmpty() -> remoteTags
            book.tags.isEmpty() && remoteTags.isNotEmpty() -> remoteTags
            else -> book.tags
        }
        val tagsChanged = nextTags != book.tags

        val remoteCoverB64 = remote.optString("customCoverJpegBase64", "").trim().takeIf {
            it.isNotEmpty() && !remote.isNull("customCoverJpegBase64")
        }
        val shouldApplyRemoteCustomCover = remoteCoverB64 != null &&
            (preferRemoteMeta || !isUserEditedCustomCoverPath(book.coverPath))
        val restoredCustomCoverPath = if (shouldApplyRemoteCustomCover) {
            restoreCustomCoverFromBase64(book, remoteCoverB64, booksRootDir)
        } else {
            null
        }
        val nextCoverPath = restoredCustomCoverPath ?: book.coverPath
        val coverChanged = nextCoverPath != book.coverPath

        val nextMetaUpdatedAtMillis = when {
            remoteMetaUpdatedAtMillis == null -> book.metaUpdatedAtMillis
            book.metaUpdatedAtMillis == null -> remoteMetaUpdatedAtMillis
            else -> maxOf(book.metaUpdatedAtMillis, remoteMetaUpdatedAtMillis)
        }
        val metaTsChanged = nextMetaUpdatedAtMillis != book.metaUpdatedAtMillis

        if (!shouldUseRemotePosition &&
            !bookmarkChanged &&
            !shouldUpdateShelf &&
            !shouldUpdateExtraShelves &&
            !shouldUpdateSeries &&
            !shouldUpdateSeriesOrder &&
            !ratingChanged &&
            !favoriteChanged &&
            !startedChanged &&
            !finishedChanged &&
            !overrideChanged &&
            !titleChanged &&
            !authorChanged &&
            !synopsisChanged &&
            !tagsChanged &&
            !coverChanged &&
            !metaTsChanged
        ) {
            return book to false
        }

        // CRITICAL: Newly imported lazy books may have `chapters.isEmpty()` before first open;
        // NEVER clamp `currentChapterIndex` down to 0 when chapter list isn't populated yet!
        val safeRemoteChapter = if (remote.has("currentChapterIndex") && !remote.isNull("currentChapterIndex")) {
            val rawIdx = remote.optInt("currentChapterIndex", book.currentChapterIndex).coerceAtLeast(0)
            if (book.chapters.isNotEmpty()) rawIdx.coerceIn(0, book.chapters.size - 1) else rawIdx
        } else {
            book.currentChapterIndex
        }

        val updated = book.copy(
            title = nextTitle,
            author = nextAuthor,
            coverPath = nextCoverPath,
            synopsis = nextSynopsis,
            tags = nextTags,
            metaUpdatedAtMillis = nextMetaUpdatedAtMillis,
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
            startedAtMillis = nextStartedAt,
            finishedAtMillis = nextFinishedAt,
            shelfName = if (shouldUpdateShelf) remoteShelf else book.shelfName,
            extraShelfNames = if (shouldUpdateExtraShelves) remoteExtraShelves else book.extraShelfNames,
            seriesOverride = if (shouldUpdateSeries) remoteSeriesOverride else book.seriesOverride,
            seriesOrder = if (shouldUpdateSeriesOrder) remoteSeriesOrder else book.seriesOrder,
            rating = nextRating,
            isFavorite = nextFavorite,
            readingOverride = nextOverride,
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
        val candidates = ArrayList<String>(9)
        book.sourceSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
            candidates.add("sha256:$it")
        }
        book.remoteComicMeta?.let { cm ->
            if (cm.sourceKey.isNotBlank() && cm.comicId.isNotBlank()) {
                candidates.add("comic:${cm.sourceKey.lowercase()}|${cm.comicId}")
            }
        }
        book.remoteNovelMeta?.let { nm ->
            val bookUrl = nm.bookUrl.trim()
            if (bookUrl.isNotEmpty()) {
                val canonSrc = LegadoSourceRepository.canonicalSourceKey(nm.sourceUrl)
                if (canonSrc.isNotEmpty()) {
                    candidates.add("novel:$canonSrc|$bookUrl")
                }
                candidates.add("novelUrl:$bookUrl")
            }
        }
        candidates.add("strict:${BookRepository.syncStrictKey(book)}")
        candidates.add("base:${BookRepository.syncBaseKey(book)}")
        BookRepository.syncFileKey(book)?.let { candidates.add("file:$it") }
        candidates.add("title:${BookRepository.syncTitleKey(book)}")
        candidates.add("titleOnly:${BookRepository.syncTitleOnlyKey(book)}")
        for (key in candidates) {
            remoteByIdentity[key]?.let { return it }
        }
        return null
    }

    private fun matchKeysForRemote(remote: JSONObject): Set<String> {
        val keys = LinkedHashSet<String>()
        val sha256 = remote.optString("sourceSha256", "").trim().lowercase()
        if (sha256.isNotEmpty() && !remote.isNull("sourceSha256")) {
            keys.add("sha256:$sha256")
        }
        RemoteComicMeta.fromJson(remote.optJSONObject("remoteComicMeta"))?.let { cm ->
            if (cm.sourceKey.isNotBlank() && cm.comicId.isNotBlank()) {
                keys.add("comic:${cm.sourceKey.lowercase()}|${cm.comicId}")
            }
        }
        RemoteNovelMeta.fromJson(remote.optJSONObject("remoteNovelMeta"))?.let { nm ->
            val bookUrl = nm.bookUrl.trim()
            if (bookUrl.isNotEmpty()) {
                val canonSrc = LegadoSourceRepository.canonicalSourceKey(nm.sourceUrl)
                if (canonSrc.isNotEmpty()) {
                    keys.add("novel:$canonSrc|$bookUrl")
                }
                keys.add("novelUrl:$bookUrl")
            }
        }
        val strictIdentity = remote.optString("identity", "").trim()
        if (strictIdentity.isNotEmpty() && !remote.isNull("identity")) {
            keys.add("strict:${normalizeIdentityKeyFormatCase(strictIdentity)}")
        }
        val baseIdentity = remote.optString("identityBase", "").trim()
        if (baseIdentity.isNotEmpty() && !remote.isNull("identityBase")) {
            keys.add("base:${normalizeIdentityKeyFormatCase(baseIdentity)}")
        }
        val format = remote.optString("format", "").trim().lowercase()
        val sourceFileName = remote.optString("sourceFileName", "").trim().lowercase()
        val fileSizeBytes = remote.optLong("fileSizeBytes", 0L)
        if (format.isNotEmpty() && sourceFileName.isNotEmpty() && !remote.isNull("sourceFileName") && fileSizeBytes > 0L) {
            keys.add("file:$format|$sourceFileName|$fileSizeBytes")
        }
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
        keys.add("titleOnly:$format|$title")
        return keys
    }

    private fun normalizeIdentityKeyFormatCase(raw: String): String {
        val bar = raw.indexOf('|')
        return if (bar > 0) {
            raw.substring(0, bar).lowercase() + raw.substring(bar)
        } else {
            raw.lowercase()
        }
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
