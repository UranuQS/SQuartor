package com.squartor.reader.data

import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.formatIso8601
import com.squartor.reader.model.parseIso8601
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.YearMonth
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
                    remoteFont != null && File(remoteFont).exists() -> remoteFont
                    else -> localStyle?.fontPath?.takeIf { it.isNotBlank() && File(it).exists() }
                }
                val safeFontName = if (safeFontPath != null && safeFontPath == localStyle?.fontPath) {
                    localStyle.fontName
                } else if (safeFontPath != null) {
                    parsedStyle.fontName
                } else {
                    null
                }
                val remoteAppFont = parsedStyle.appFontPath?.takeIf { it.isNotBlank() }
                val safeAppFontPath = when {
                    remoteAppFont != null && File(remoteAppFont).exists() -> remoteAppFont
                    else -> localStyle?.appFontPath?.takeIf { it.isNotBlank() && File(it).exists() }
                }
                val safeAppFontName = if (safeAppFontPath != null && safeAppFontPath == localStyle?.appFontPath) {
                    localStyle.appFontName
                } else if (safeAppFontPath != null) {
                    parsedStyle.appFontName
                } else {
                    null
                }
                val sanitized = parsedStyle.copy(
                    fontName = safeFontName,
                    fontPath = safeFontPath,
                    appFontName = safeAppFontName,
                    appFontPath = safeAppFontPath,
                )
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
}
