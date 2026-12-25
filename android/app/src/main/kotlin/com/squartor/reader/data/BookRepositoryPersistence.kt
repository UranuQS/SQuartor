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
        fieldTimestampsOverride: Map<String, Long>? = null,
    ) {
        val nextJsonObj = style.toJson()
        val nextJson = nextJsonObj.toString()
        val prevJson = repo.prefs.getString(BookRepository.KEY_STYLE, null)
        val editor = repo.prefs.edit().putString(BookRepository.KEY_STYLE, nextJson)
        val safeTs = updatedAtMillis.coerceAtLeast(1L)
        if (fieldTimestampsOverride != null) {
            val tsObj = JSONObject()
            for ((k, v) in fieldTimestampsOverride) {
                if (k.isNotBlank() && v > 0L) tsObj.put(k, v)
            }
            editor.putString(BookRepository.KEY_STYLE_FIELD_TIMESTAMPS, tsObj.toString())
            val maxFieldTs = fieldTimestampsOverride.values.maxOrNull() ?: 0L
            if (touchTimestamp) {
                editor.putLong(BookRepository.KEY_STYLE_UPDATED_AT, maxOf(maxFieldTs, safeTs))
            }
        } else if (touchTimestamp) {
            val prevObj = prevJson?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: ReadingStyle().toJson()
            val mergedFieldTs = LinkedHashMap<String, Long>(loadStyleFieldTimestamps(repo))
            var anyFieldChanged = false
            val keys = nextJsonObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k == "statsEchoCoverFilterSchemaVersion") continue
                val prevVal = if (prevObj.has(k)) prevObj.opt(k)?.toString() else null
                val nextVal = if (nextJsonObj.has(k)) nextJsonObj.opt(k)?.toString() else null
                if (prevVal != nextVal) {
                    mergedFieldTs[k] = safeTs
                    anyFieldChanged = true
                }
            }
            if (anyFieldChanged || prevJson != nextJson || repo.prefs.getLong(BookRepository.KEY_STYLE_UPDATED_AT, 0L) <= 0L) {
                editor.putLong(BookRepository.KEY_STYLE_UPDATED_AT, safeTs)
            }
            if (mergedFieldTs.isNotEmpty()) {
                val tsObj = JSONObject()
                for ((k, v) in mergedFieldTs) {
                    if (k.isNotBlank() && v > 0L) tsObj.put(k, v)
                }
                editor.putString(BookRepository.KEY_STYLE_FIELD_TIMESTAMPS, tsObj.toString())
            }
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

    fun loadStyleFieldTimestamps(repo: BookRepository): Map<String, Long> {
        val raw = repo.prefs.getString(BookRepository.KEY_STYLE_FIELD_TIMESTAMPS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val v = obj.optLong(k, 0L)
                if (k.isNotEmpty() && v > 0L) result[k] = v
            }
            result
        }.getOrElse { emptyMap() }
    }

    fun saveStyleFieldTimestamps(repo: BookRepository, timestamps: Map<String, Long>) {
        val obj = JSONObject()
        for ((k, v) in timestamps) {
            if (k.isNotBlank() && v > 0L) obj.put(k, v)
        }
        repo.prefs.edit().putString(BookRepository.KEY_STYLE_FIELD_TIMESTAMPS, obj.toString()).apply()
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
        return raw.copy(
            password = decryptCloudPassword(raw.password),
            s3SecretAccessKey = decryptCloudPassword(raw.s3SecretAccessKey),
        )
    }

    fun saveCloudSyncSettings(repo: BookRepository, settings: CloudSyncSettings) {
        val encrypted = settings.copy(
            password = encryptCloudPassword(settings.password),
            s3SecretAccessKey = encryptCloudPassword(settings.s3SecretAccessKey),
        )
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
        ifMatchEtag: String? = null,
    ): String? {
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        return CloudSyncBackendFactory.create(settings).putObject(
            relativePath = BookRepository.SYNC_FILE_NAME,
            bytes = bytes,
            contentType = "application/json",
            ifMatchEtag = ifMatchEtag,
        )
    }

    fun downloadCloudSyncWithEtag(settings: CloudSyncSettings): CloudSyncDownloadResult {
        val downloaded = CloudSyncBackendFactory.create(settings).getObject(BookRepository.SYNC_FILE_NAME)
            ?: throw IllegalStateException("远端还没有同步数据，请先上传本机数据")
        val body = downloaded.bytes.toString(Charsets.UTF_8)
        val payload = try {
            JSONObject(body)
        } catch (_: Throwable) {
            throw IllegalStateException("远端同步文件格式不正确")
        }
        return CloudSyncDownloadResult(payload = payload, etag = downloaded.etag)
    }

    fun downloadCloudSync(settings: CloudSyncSettings): JSONObject =
        downloadCloudSyncWithEtag(settings).payload

    fun testCloudSyncConnection(settings: CloudSyncSettings): CloudConnectionTestResult =
        CloudSyncBackendFactory.testConnection(settings)

    fun buildCloudSyncPayload(
        books: List<BookEntry>,
        shelves: List<String>,
        readingStats: Map<String, Map<String, Int>>,
        nowMillis: Long = System.currentTimeMillis(),
        style: ReadingStyle? = null,
        ttsSettings: TtsSettings? = null,
        styleUpdatedAtMillis: Long = 0L,
        styleFieldTimestamps: Map<String, Long> = emptyMap(),
        ttsSettingsUpdatedAtMillis: Long = 0L,
        recentTransientBooks: List<BookEntry> = emptyList(),
        onlineBrowsePrefs: JSONObject? = null,
        comicUpdatesSeenWatermarks: JSONObject? = null,
        renderPerfLabPrefs: JSONObject? = null,
        veneraSourcesSnapshot: JSONObject? = null,
        legadoSourcesSnapshot: JSONObject? = null,
        pendingRemoteLocalBooks: List<JSONObject> = emptyList(),
        deletedBookTombstones: Map<String, Long> = emptyMap(),
        recentRemovedTombstones: Map<String, Long> = emptyMap(),
        recentHiddenBeforeMillis: Long = 0L,
        fonts: List<ImportedFont> = emptyList(),
        deletedFontTombstones: Map<String, Long> = emptyMap(),
        deletedBookmarkTombstones: Map<String, Long> = emptyMap(),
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
            if (styleFieldTimestamps.isNotEmpty()) {
                val tsObj = JSONObject()
                for ((k, v) in styleFieldTimestamps) {
                    if (k.isNotBlank() && v > 0L) tsObj.put(k, v)
                }
                if (tsObj.length() > 0) {
                    payload.put("styleFieldTimestamps", tsObj)
                }
            }
            fun resolveFontByPathOrName(path: String?, name: String?): ImportedFont? {
                val cleanPath = path?.trim().orEmpty()
                if (cleanPath.isNotEmpty()) {
                    fonts.firstOrNull { it.path == cleanPath }?.let { return it }
                    val canon = runCatching { File(cleanPath).canonicalPath }.getOrNull()
                    if (canon != null) {
                        fonts.firstOrNull { runCatching { File(it.path).canonicalPath }.getOrNull() == canon }
                            ?.let { return it }
                    }
                }
                val cleanName = name?.trim().orEmpty()
                if (cleanName.isNotEmpty()) {
                    return fonts.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                }
                return null
            }
            val activeAppFont = resolveFontByPathOrName(style.appFontPath, style.appFontName)
            val activeAppKey = activeAppFont?.cloudKey?.trim()?.takeIf { CloudAssetsSyncManager.isValidCloudFontKey(it) }
            if (activeAppKey != null) {
                payload.put("activeAppFontCloudKey", activeAppKey)
                payload.put("activeAppFontName", style.appFontName?.takeIf { it.isNotBlank() } ?: activeAppFont.name)
            }
            val activeReaderFont = resolveFontByPathOrName(style.fontPath, style.fontName)
            val activeReaderKey = activeReaderFont?.cloudKey?.trim()?.takeIf { CloudAssetsSyncManager.isValidCloudFontKey(it) }
            if (activeReaderKey != null) {
                payload.put("activeReaderFontCloudKey", activeReaderKey)
                payload.put("activeReaderFontName", style.fontName?.takeIf { it.isNotBlank() } ?: activeReaderFont.name)
            }
        }
        if (ttsSettings != null) {
            payload.put("ttsSettings", ttsSettings.toJson())
            payload.put("ttsSettingsUpdatedAtMillis", if (ttsSettingsUpdatedAtMillis > 0L) ttsSettingsUpdatedAtMillis else nowMillis)
        }
        if (onlineBrowsePrefs != null && onlineBrowsePrefs.length() > 0) {
            payload.put("onlineBrowsePrefs", onlineBrowsePrefs)
        }
        if (comicUpdatesSeenWatermarks != null && comicUpdatesSeenWatermarks.length() > 0) {
            payload.put("comicUpdatesSeenWatermarks", comicUpdatesSeenWatermarks)
        }
        if (renderPerfLabPrefs != null && renderPerfLabPrefs.length() > 0) {
            payload.put("renderPerfLabPrefs", renderPerfLabPrefs)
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
        // device yet, so syncing upward from a partially-restored device never wipes cloud history,
        // while still honoring newer local deletion tombstones.
        if (pendingRemoteLocalBooks.isNotEmpty()) {
            val liveIndex = indexRemoteBooks(booksArr)
            for (pending in pendingRemoteLocalBooks) {
                val pendingKeys = deletionTombstoneKeysForRemote(pending)
                val alreadyRepresented = matchKeysForRemote(pending).any { liveIndex.containsKey(it) }
                val deletedAt = pendingKeys.mapNotNull { deletedBookTombstones[it] }.maxOrNull()
                val shadowedByTombstone = deletedAt != null && deletedAt >= remoteBookActivityMillis(pending)
                if (!alreadyRepresented && !shadowedByTombstone) {
                    booksArr.put(JSONObject(pending.toString()))
                }
            }
        }
        payload.put("books", booksArr)

        val prunedTombstones = pruneDeletedBookTombstones(deletedBookTombstones, nowMillis)
        if (prunedTombstones.isNotEmpty()) {
            val tombObj = JSONObject()
            for ((k, ts) in prunedTombstones) {
                tombObj.put(k, ts)
            }
            payload.put("deletedBooks", tombObj)
        }

        val prunedRecentRemoved = pruneDeletedBookTombstones(recentRemovedTombstones, nowMillis)
        if (prunedRecentRemoved.isNotEmpty()) {
            val recentRemovedObj = JSONObject()
            for ((k, ts) in prunedRecentRemoved) {
                recentRemovedObj.put(k, ts)
            }
            payload.put("recentRemovedBooks", recentRemovedObj)
        }
        if (recentHiddenBeforeMillis > 0L) {
            payload.put("recentHiddenBeforeMillis", recentHiddenBeforeMillis)
        }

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

        if (fonts.isNotEmpty()) {
            val fontsArr = JSONArray()
            val seenFontKeys = HashSet<String>(fonts.size)
            for (font in fonts) {
                val key = font.cloudKey?.trim().orEmpty()
                if (!CloudAssetsSyncManager.isValidCloudFontKey(key) || !seenFontKeys.add(key)) continue
                val file = File(font.path)
                val isDir = file.isDirectory || key.endsWith(".zip", ignoreCase = true)
                val sizeBytes = CloudAssetsSyncManager.computeFontStorageSizeBytes(font.path)
                fontsArr.put(
                    CloudSyncedFontMeta(
                        name = font.name,
                        cloudKey = key,
                        isDirectory = isDir,
                        fileSizeBytes = sizeBytes,
                        importedAtMillis = font.importedAtMillis,
                    ).toJson(),
                )
            }
            if (fontsArr.length() > 0) {
                payload.put("fonts", fontsArr)
            }
        }

        val prunedFontTombstones = pruneDeletedBookTombstones(deletedFontTombstones, nowMillis)
        if (prunedFontTombstones.isNotEmpty()) {
            val fontTombObj = JSONObject()
            for ((k, ts) in prunedFontTombstones) {
                fontTombObj.put(k, ts)
            }
            payload.put("deletedFonts", fontTombObj)
        }

        val prunedBookmarkTombstones = pruneDeletedBookTombstones(deletedBookmarkTombstones, nowMillis)
        if (prunedBookmarkTombstones.isNotEmpty()) {
            val bmTombObj = JSONObject()
            for ((k, ts) in prunedBookmarkTombstones) {
                bmTombObj.put(k, ts)
            }
            payload.put("deletedBookmarks", bmTombObj)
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
        localStyleFieldTimestamps: Map<String, Long> = emptyMap(),
        localTtsUpdatedAtMillis: Long = 0L,
        preferRemoteSettings: Boolean = false,
        localDeletedBookTombstones: Map<String, Long> = emptyMap(),
        localRecentRemovedTombstones: Map<String, Long> = emptyMap(),
        localRecentHiddenBookIds: Set<String> = emptySet(),
        localRecentHiddenBeforeMillis: Long = 0L,
        localFonts: List<ImportedFont> = emptyList(),
        localDeletedFontTombstones: Map<String, Long> = emptyMap(),
        localDeletedBookmarkTombstones: Map<String, Long> = emptyMap(),
    ): CloudSyncMergeResult {
        val remoteBookmarkTombstones = LinkedHashMap<String, Long>()
        payload.optJSONObject("deletedBookmarks")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val ts = obj.optLong(k, 0L)
                if (k.isNotEmpty() && ts > 0L) {
                    remoteBookmarkTombstones[k] = ts
                }
            }
        }
        val mergedBookmarkTombstones = LinkedHashMap<String, Long>(localDeletedBookmarkTombstones)
        for ((k, ts) in remoteBookmarkTombstones) {
            val existingTs = mergedBookmarkTombstones[k] ?: 0L
            if (ts > existingTs) {
                mergedBookmarkTombstones[k] = ts
            }
        }
        val remoteTombstones = LinkedHashMap<String, Long>()
        payload.optJSONObject("deletedBooks")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val ts = obj.optLong(k, 0L)
                if (k.isNotEmpty() && ts > 0L) {
                    remoteTombstones[k] = ts
                }
            }
        }
        val mergedTombstones = LinkedHashMap<String, Long>(localDeletedBookTombstones)
        for ((k, ts) in remoteTombstones) {
            val existingTs = mergedTombstones[k] ?: 0L
            if (ts > existingTs) {
                mergedTombstones[k] = ts
            }
        }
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
        val addedCloudOnlyBookIds = LinkedHashSet<String>()
        val updatedCustomCoverBookIds = LinkedHashSet<String>()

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
                val isLocalOnline = book.format == BookFormat.webComic || book.format == BookFormat.webNovel
                val remoteDeletedAt = if ((isLocalOnline || book.isCloudOnly) && remoteTombstones.isNotEmpty()) {
                    deletionTombstoneKeysForBook(book).mapNotNull { remoteTombstones[it] }.maxOrNull()
                } else {
                    null
                }
                if (remoteDeletedAt != null && remoteDeletedAt > localBookActivityMillis(book)) {
                    // Propagate intentional cross-device online book removal when remote deletion
                    // is strictly newer than this device's import/read/meta activity.
                    if (remote != null) matchedRemoteSet.add(remote)
                    booksChanged = true
                    continue
                }
                if (remote != null) {
                    matchedRemoteSet.add(remote)
                    val (mergedBook, changed) = mergeSingleBook(
                        book = book,
                        remote = remote,
                        isBackfillOrRestore = preferRemoteSettings,
                        booksRootDir = booksRootDirForOnline,
                        deletedBookmarkTombstones = mergedBookmarkTombstones,
                    )
                    if (changed) booksChanged = true
                    if (mergedBook.cloudCoverKey != book.cloudCoverKey &&
                        CloudAssetsSyncManager.isCustomCloudCoverKey(mergedBook.cloudCoverKey)
                    ) {
                        updatedCustomCoverBookIds.add(mergedBook.id)
                    }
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
                    if (mergedBookmarkTombstones.isNotEmpty() && book.bookmarks.isNotEmpty()) {
                        val kept = book.bookmarks.filter { bm ->
                            val delAt = mergedBookmarkTombstones[bm.id]
                            delAt == null || delAt < bm.createdAtMillis
                        }
                        if (kept.size != book.bookmarks.size) {
                            booksChanged = true
                            updatedBooks.add(book.copy(bookmarks = kept))
                        } else {
                            updatedBooks.add(book)
                        }
                    } else {
                        updatedBooks.add(book)
                    }
                }
            }

            // Reconstruct missing online books (webComic / webNovel) directly, and stage unmatched
            // local books (epub/txt/pdf/cbz/mobi) for automatic backfill upon future local import —
            // skipping any entry shadowed by a newer local or remote deletion tombstone so deleted
            // online comics/novels NEVER resurrect on cold-start WebDAV sync!
            for (remote in remoteList) {
                if (matchedRemoteSet.contains(remote)) continue
                val remoteDeletedAt = deletionTombstoneKeysForRemote(remote)
                    .mapNotNull { mergedTombstones[it] }
                    .maxOrNull()
                if (remoteDeletedAt != null && remoteDeletedAt >= remoteBookActivityMillis(remote)) {
                    continue
                }
                val remoteFormat = BookFormat.fromName(remote.optString("format", ""))
                val isOnlineBook = remoteFormat == BookFormat.webComic || remoteFormat == BookFormat.webNovel
                if (isOnlineBook) {
                    val reconstructed = reconstructOnlineBookFromCloud(
                        remote = remote,
                        booksRootDir = booksRootDirForOnline,
                        deletedBookmarkTombstones = mergedBookmarkTombstones,
                    )
                    if (reconstructed != null) {
                        updatedBooks.add(reconstructed)
                        addedOnlineBookIds.add(reconstructed.id)
                        if (CloudAssetsSyncManager.isCustomCloudCoverKey(reconstructed.cloudCoverKey)) {
                            updatedCustomCoverBookIds.add(reconstructed.id)
                        }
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
                    val reconstructedCloudBook = reconstructCloudOnlyBookFromCloud(
                        remote = remote,
                        booksRootDir = booksRootDirForOnline,
                        deletedBookmarkTombstones = mergedBookmarkTombstones,
                    )
                    if (reconstructedCloudBook != null) {
                        updatedBooks.add(reconstructedCloudBook)
                        addedCloudOnlyBookIds.add(reconstructedCloudBook.id)
                        if (CloudAssetsSyncManager.isCustomCloudCoverKey(reconstructedCloudBook.cloudCoverKey)) {
                            updatedCustomCoverBookIds.add(reconstructedCloudBook.id)
                        }
                        booksChanged = true
                        val remoteBookStats = extractRemoteBookStats(remote, topLevelStats)
                        if (remoteBookStats.isNotEmpty()) {
                            val existingBookStats = mergedStats[reconstructedCloudBook.id] ?: emptyMap()
                            val combined = mergeDayStats(existingBookStats, remoteBookStats)
                            if (combined != existingBookStats) {
                                mergedStats[reconstructedCloudBook.id] = combined
                                readingStatsChanged = true
                            }
                        }
                        for (shelfName in reconstructedCloudBook.allCustomShelfNames) {
                            if (shelfName !in shelves) {
                                shelves = shelves + shelfName
                                shelvesChanged = true
                            }
                        }
                    } else {
                        unmatchedRemoteLocalBooks.add(normalizePendingRemoteBookRecord(remote, topLevelStats))
                    }
                }
            }
            books = updatedBooks
        }

        // Clear any stale tombstones for surviving live books that are newer than the tombstone
        // (e.g. user intentionally re-added an online comic after previously removing it).
        for (liveBook in books) {
            val activityTs = localBookActivityMillis(liveBook)
            for (k in deletionTombstoneKeysForBook(liveBook)) {
                val tombTs = mergedTombstones[k]
                if (tombTs != null && activityTs > tombTs) {
                    mergedTombstones.remove(k)
                }
            }
        }
        val finalTombstones = pruneDeletedBookTombstones(mergedTombstones)
        val tombstonesChanged = finalTombstones != localDeletedBookTombstones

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

        // Merge custom fonts & font deletion tombstones BEFORE resolving ReadingStyle font paths
        // so active UI/reader font sync can immediately bind already-installed cloud fonts or
        // request async hydration for newly synced fonts.
        val remoteFontTombstones = LinkedHashMap<String, Long>()
        payload.optJSONObject("deletedFonts")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val ts = obj.optLong(k, 0L)
                if (k.isNotEmpty() && ts > 0L) {
                    remoteFontTombstones[k] = ts
                }
            }
        }
        val mergedFontTombstones = LinkedHashMap<String, Long>(localDeletedFontTombstones)
        for ((k, ts) in remoteFontTombstones) {
            val existingTs = mergedFontTombstones[k] ?: 0L
            if (ts > existingTs) {
                mergedFontTombstones[k] = ts
            }
        }

        val survivingLocalFonts = ArrayList<ImportedFont>(localFonts.size)
        val deletedLocalFonts = ArrayList<ImportedFont>()
        for (font in localFonts) {
            val deletedAt = if (remoteFontTombstones.isNotEmpty()) {
                CloudAssetsSyncManager.fontDeletionTombstoneKeys(font)
                    .mapNotNull { remoteFontTombstones[it] }
                    .maxOrNull()
            } else {
                null
            }
            if (deletedAt != null && deletedAt > font.importedAtMillis) {
                deletedLocalFonts.add(font)
            } else {
                survivingLocalFonts.add(font)
            }
        }
        val localFontsChanged = deletedLocalFonts.isNotEmpty()
        for (liveFont in survivingLocalFonts) {
            if (liveFont.importedAtMillis <= 0L) continue
            for (k in CloudAssetsSyncManager.fontDeletionTombstoneKeys(liveFont)) {
                val tombTs = mergedFontTombstones[k]
                if (tombTs != null && liveFont.importedAtMillis > tombTs) {
                    mergedFontTombstones.remove(k)
                }
            }
        }
        val finalFontTombstones = pruneDeletedBookTombstones(mergedFontTombstones)
        val fontTombstonesChanged = finalFontTombstones != localDeletedFontTombstones

        val remoteFontsByKey = LinkedHashMap<String, CloudSyncedFontMeta>()
        val remoteFontsToHydrate = ArrayList<CloudSyncedFontMeta>()
        payload.optJSONArray("fonts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val meta = CloudSyncedFontMeta.fromJson(obj) ?: continue
                remoteFontsByKey[meta.cloudKey] = meta
                val deletedAt = CloudAssetsSyncManager.fontDeletionTombstoneKeys(meta)
                    .mapNotNull { finalFontTombstones[it] }
                    .maxOrNull()
                if (deletedAt != null && deletedAt >= meta.importedAtMillis) continue
                val alreadyInstalled = survivingLocalFonts.any { existing ->
                    existing.cloudKey == meta.cloudKey && File(existing.path).exists()
                }
                if (!alreadyInstalled) {
                    remoteFontsToHydrate.add(meta)
                }
            }
        }

        // Restore ReadingStyle using last-write-wins timestamp comparison during bidirectional sync
        // (while forced download always prefers remote; fresh installs with localStyleUpdatedAtMillis == 0L
        // also restore remote settings cleanly).
        val remotePayloadUpdatedAtMillis = payload.optLong("updatedAtMillis", 0L).takeIf { it > 0L }
            ?: parseIso8601(payload.optString("updatedAt", "")) ?: 0L
        val remoteStyleUpdatedAtMillis = payload.optLong("styleUpdatedAtMillis", 0L).takeIf { it > 0L }
            ?: remotePayloadUpdatedAtMillis
        val remoteTtsUpdatedAtMillis = payload.optLong("ttsSettingsUpdatedAtMillis", 0L).takeIf { it > 0L }
            ?: remotePayloadUpdatedAtMillis

        val remoteAppFontCloudKey = payload.optString("activeAppFontCloudKey", "").trim().takeIf {
            CloudAssetsSyncManager.isValidCloudFontKey(it) && !payload.isNull("activeAppFontCloudKey")
        }
        val remoteAppFontNameHint = payload.optString("activeAppFontName", "").trim().takeIf {
            it.isNotEmpty() && !payload.isNull("activeAppFontName")
        }
        val remoteReaderFontCloudKey = payload.optString("activeReaderFontCloudKey", "").trim().takeIf {
            CloudAssetsSyncManager.isValidCloudFontKey(it) && !payload.isNull("activeReaderFontCloudKey")
        }
        val remoteReaderFontNameHint = payload.optString("activeReaderFontName", "").trim().takeIf {
            it.isNotEmpty() && !payload.isNull("activeReaderFontName")
        }

        // Per-field Last-Write-Wins merge for ReadingStyle:
        // Toggling one unrelated setting on device B never blocks or clobbers settings changed on device A.
        val remoteFieldTimestamps = LinkedHashMap<String, Long>()
        payload.optJSONObject("styleFieldTimestamps")?.let { tsObj ->
            val tsKeys = tsObj.keys()
            while (tsKeys.hasNext()) {
                val k = tsKeys.next().trim()
                val v = tsObj.optLong(k, 0L)
                if (k.isNotEmpty() && v > 0L) remoteFieldTimestamps[k] = v
            }
        }
        val resolvedFieldTimestamps = LinkedHashMap<String, Long>(localStyleFieldTimestamps)
        var mergedStyle = localStyle
        var styleChanged = false
        var resolvedStyleUpdatedAtMillis = localStyleUpdatedAtMillis
        var shouldApplyRemoteAppFont = false
        var pendingRemoteAppFontCloudKey: String? = null
        var pendingRemoteAppFontName: String? = null
        var shouldApplyRemoteReaderFont = false
        var pendingRemoteReaderFontCloudKey: String? = null
        var pendingRemoteReaderFontName: String? = null
        val deletedLocalFontPaths = deletedLocalFonts.mapTo(HashSet()) { it.path }

        val remoteStyleObj = payload.optJSONObject("style")
        if (remoteStyleObj != null) {
            val baseJson = localStyle?.toJson() ?: JSONObject()
            val hasLocalFieldMap = localStyleFieldTimestamps.isNotEmpty()
            var readerFontWonRemote = false
            var appFontWonRemote = false
            val rKeys = remoteStyleObj.keys()
            while (rKeys.hasNext()) {
                val k = rKeys.next()
                if (k == "statsEchoCoverFilterSchemaVersion") continue
                val remoteVal = remoteStyleObj.opt(k) ?: JSONObject.NULL
                val remoteTs = remoteFieldTimestamps[k] ?: remoteStyleUpdatedAtMillis
                val localTs = localStyleFieldTimestamps[k]
                    ?: if (hasLocalFieldMap) 0L else localStyleUpdatedAtMillis
                val shouldTakeRemote = preferRemoteSettings ||
                    localStyle == null ||
                    localTs <= 0L ||
                    (remoteTs > 0L && remoteTs > localTs)
                if (shouldTakeRemote) {
                    if (k == "fontPath") readerFontWonRemote = true
                    if (k == "appFontPath") appFontWonRemote = true
                    baseJson.put(k, remoteVal)
                    val winnerTs = when {
                        preferRemoteSettings && remoteTs > 0L -> remoteTs
                        else -> maxOf(localTs, remoteTs)
                    }
                    if (winnerTs > 0L) resolvedFieldTimestamps[k] = winnerTs
                } else if (localTs > 0L) {
                    resolvedFieldTimestamps[k] = localTs
                }
            }
            val parsedStyle = runCatching { ReadingStyle.fromJson(baseJson) }.getOrNull()
            if (parsedStyle != null) {
                fun findSurvivingLocalFontByKey(cloudKey: String?): ImportedFont? {
                    if (cloudKey.isNullOrBlank()) return null
                    return survivingLocalFonts.firstOrNull {
                        it.cloudKey == cloudKey && File(it.path).exists()
                    }
                }
                fun findSurvivingLocalFontByName(name: String?): ImportedFont? {
                    val clean = name?.trim().orEmpty()
                    if (clean.isEmpty()) return null
                    return survivingLocalFonts.firstOrNull {
                        it.name.equals(clean, ignoreCase = true) && File(it.path).exists()
                    }
                }
                fun survivingLocalPath(path: String?): String? =
                    path?.takeIf { it.isNotBlank() && it !in deletedLocalFontPaths && File(it).exists() }

                val resolvedReaderFontPair: Pair<String?, String?> = if (readerFontWonRemote) {
                    val remoteReaderRawPath = parsedStyle.fontPath?.takeIf { it.isNotBlank() }
                    val remoteReaderName = remoteReaderFontNameHint ?: parsedStyle.fontName?.takeIf { it.isNotBlank() }
                    when {
                        remoteReaderRawPath == null && remoteReaderFontCloudKey == null -> null to null
                        remoteReaderFontCloudKey != null -> {
                            val localMatch = findSurvivingLocalFontByKey(remoteReaderFontCloudKey)
                            if (localMatch != null) {
                                localMatch.path to (remoteReaderName ?: localMatch.name)
                            } else {
                                shouldApplyRemoteReaderFont = true
                                pendingRemoteReaderFontCloudKey = remoteReaderFontCloudKey
                                pendingRemoteReaderFontName = remoteReaderName ?: remoteFontsByKey[remoteReaderFontCloudKey]?.name
                                if (remoteFontsToHydrate.none { it.cloudKey == remoteReaderFontCloudKey }) {
                                    remoteFontsByKey[remoteReaderFontCloudKey]?.let { remoteFontsToHydrate.add(it) }
                                }
                                val fallbackPath = survivingLocalPath(localStyle?.fontPath)
                                fallbackPath to if (fallbackPath != null) localStyle?.fontName else null
                            }
                        }
                        remoteReaderRawPath != null && File(remoteReaderRawPath).exists() ->
                            remoteReaderRawPath to remoteReaderName
                        else -> {
                            val byName = findSurvivingLocalFontByName(remoteReaderName)
                            if (byName != null) {
                                byName.path to (remoteReaderName ?: byName.name)
                            } else {
                                val fallbackPath = survivingLocalPath(localStyle?.fontPath)
                                fallbackPath to if (fallbackPath != null) localStyle?.fontName else null
                            }
                        }
                    }
                } else {
                    val keepPath = survivingLocalPath(localStyle?.fontPath)
                    keepPath to if (keepPath != null) localStyle?.fontName else null
                }

                val resolvedAppFontPair: Pair<String?, String?> = if (appFontWonRemote) {
                    val remoteAppRawPath = parsedStyle.appFontPath?.takeIf { it.isNotBlank() }
                    val remoteAppName = remoteAppFontNameHint ?: parsedStyle.appFontName?.takeIf { it.isNotBlank() }
                    when {
                        remoteAppRawPath == null && remoteAppFontCloudKey == null -> null to null
                        remoteAppFontCloudKey != null -> {
                            val localMatch = findSurvivingLocalFontByKey(remoteAppFontCloudKey)
                            if (localMatch != null) {
                                localMatch.path to (remoteAppName ?: localMatch.name)
                            } else {
                                shouldApplyRemoteAppFont = true
                                pendingRemoteAppFontCloudKey = remoteAppFontCloudKey
                                pendingRemoteAppFontName = remoteAppName ?: remoteFontsByKey[remoteAppFontCloudKey]?.name
                                if (remoteFontsToHydrate.none { it.cloudKey == remoteAppFontCloudKey }) {
                                    remoteFontsByKey[remoteAppFontCloudKey]?.let { remoteFontsToHydrate.add(it) }
                                }
                                val fallbackPath = survivingLocalPath(localStyle?.appFontPath)
                                fallbackPath to if (fallbackPath != null) localStyle?.appFontName else null
                            }
                        }
                        remoteAppRawPath != null && File(remoteAppRawPath).exists() ->
                            remoteAppRawPath to remoteAppName
                        else -> {
                            val byName = findSurvivingLocalFontByName(remoteAppName)
                            if (byName != null) {
                                byName.path to (remoteAppName ?: byName.name)
                            } else {
                                val fallbackPath = survivingLocalPath(localStyle?.appFontPath)
                                fallbackPath to if (fallbackPath != null) localStyle?.appFontName else null
                            }
                        }
                    }
                } else {
                    val keepPath = survivingLocalPath(localStyle?.appFontPath)
                    keepPath to if (keepPath != null) localStyle?.appFontName else null
                }

                val sanitized = parsedStyle.copy(
                    fontPath = resolvedReaderFontPair.first,
                    fontName = resolvedReaderFontPair.second,
                    appFontPath = resolvedAppFontPair.first,
                    appFontName = resolvedAppFontPair.second,
                )
                if (localStyle == null || sanitized != localStyle) {
                    mergedStyle = sanitized
                    styleChanged = true
                }
                val maxResolvedTs = resolvedFieldTimestamps.values.maxOrNull() ?: 0L
                resolvedStyleUpdatedAtMillis = maxOf(
                    resolvedStyleUpdatedAtMillis,
                    maxResolvedTs,
                    if (styleChanged) remoteStyleUpdatedAtMillis else 0L,
                )
            }
        } else if (deletedLocalFontPaths.isNotEmpty() && localStyle != null) {
            var nextLocalStyle = localStyle
            if (nextLocalStyle.fontPath in deletedLocalFontPaths) {
                nextLocalStyle = nextLocalStyle.copy(fontPath = null, fontName = null)
            }
            if (nextLocalStyle.appFontPath in deletedLocalFontPaths) {
                nextLocalStyle = nextLocalStyle.copy(appFontPath = null, appFontName = null)
            }
            if (nextLocalStyle != localStyle) {
                mergedStyle = nextLocalStyle
                styleChanged = true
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
        val shouldApplyOnlineBrowsePrefs = payload.optJSONObject("onlineBrowsePrefs") != null

        // Merge recent-reading removal tombstones & "clear all recent" watermark
        val remoteRecentRemoved = LinkedHashMap<String, Long>()
        payload.optJSONObject("recentRemovedBooks")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val ts = obj.optLong(k, 0L)
                if (k.isNotEmpty() && ts > 0L) {
                    remoteRecentRemoved[k] = ts
                }
            }
        }
        val mergedRecentRemoved = LinkedHashMap<String, Long>(localRecentRemovedTombstones)
        for ((k, ts) in remoteRecentRemoved) {
            val existingTs = mergedRecentRemoved[k] ?: 0L
            if (ts > existingTs) {
                mergedRecentRemoved[k] = ts
            }
        }
        val remoteRecentHiddenBeforeMillis = payload.optLong("recentHiddenBeforeMillis", 0L).coerceAtLeast(0L)
        val mergedRecentHiddenBeforeMillis = maxOf(
            localRecentHiddenBeforeMillis.coerceAtLeast(0L),
            remoteRecentHiddenBeforeMillis,
        )
        val recentHiddenBeforeMillisChanged =
            mergedRecentHiddenBeforeMillis != localRecentHiddenBeforeMillis.coerceAtLeast(0L)

        // Restore & reconcile recentTransientBooks (online browsing history not yet added to shelf),
        // respecting local & remote recent-removal tombstones and clear-all watermark so deleted items
        // NEVER resurrect upon WebDAV download or bidirectional sync.
        var mergedTransient: List<BookEntry>? = null
        var transientChanged = false
        val remoteTransientArr = payload.optJSONArray("recentTransientBooks")
        val shouldReconcileTransient = (remoteTransientArr != null && remoteTransientArr.length() > 0) ||
            mergedRecentRemoved.isNotEmpty() ||
            mergedRecentHiddenBeforeMillis > 0L ||
            mergedBookmarkTombstones.isNotEmpty()
        if (shouldReconcileTransient) {
            val byId = LinkedHashMap<String, BookEntry>()
            for (b in localRecentTransientBooks) {
                if (b.id in liveBookIds) continue
                val localActivity = recentTransientActivityMillis(b)
                val removedAt = recentRemovedTombstoneKeysForBook(b)
                    .mapNotNull { mergedRecentRemoved[it] }
                    .maxOrNull()
                if ((removedAt != null && removedAt >= localActivity) ||
                    (mergedRecentHiddenBeforeMillis > 0L && mergedRecentHiddenBeforeMillis >= localActivity)
                ) {
                    continue
                }
                val filteredBook = if (mergedBookmarkTombstones.isNotEmpty() && b.bookmarks.isNotEmpty()) {
                    val kept = b.bookmarks.filter { bm ->
                        val delAt = mergedBookmarkTombstones[bm.id]
                        delAt == null || delAt < bm.createdAtMillis
                    }
                    if (kept.size != b.bookmarks.size) b.copy(bookmarks = kept) else b
                } else {
                    b
                }
                byId[filteredBook.id] = filteredBook
            }
            if (remoteTransientArr != null && remoteTransientArr.length() > 0) {
                for (i in 0 until remoteTransientArr.length()) {
                    val obj = remoteTransientArr.optJSONObject(i) ?: continue
                    val remoteActivity = remoteBookActivityMillis(obj)
                    val removedAt = deletionTombstoneKeysForRemote(obj)
                        .mapNotNull { mergedRecentRemoved[it] }
                        .maxOrNull()
                    if ((removedAt != null && removedAt >= remoteActivity) ||
                        (mergedRecentHiddenBeforeMillis > 0L && mergedRecentHiddenBeforeMillis >= remoteActivity)
                    ) {
                        continue
                    }
                    val reconstructed = reconstructOnlineBookFromCloud(
                        remote = obj,
                        booksRootDir = booksRootDirForOnline,
                        deletedBookmarkTombstones = mergedBookmarkTombstones,
                    ) ?: continue
                    if (reconstructed.id in liveBookIds) continue
                    val reconstructedRemovedAt = recentRemovedTombstoneKeysForBook(reconstructed)
                        .mapNotNull { mergedRecentRemoved[it] }
                        .maxOrNull()
                    if (reconstructedRemovedAt != null && reconstructedRemovedAt >= remoteActivity) {
                        continue
                    }
                    val existing = byId[reconstructed.id]
                    if (existing == null || (reconstructed.lastReadAtMillis ?: 0L) > (existing.lastReadAtMillis ?: 0L)) {
                        byId[reconstructed.id] = reconstructed
                    }
                }
            }
            val nextTransient = byId.values.sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }.take(30)
            for (tb in nextTransient) {
                val activityTs = recentTransientActivityMillis(tb)
                for (k in recentRemovedTombstoneKeysForBook(tb)) {
                    val tombTs = mergedRecentRemoved[k]
                    if (tombTs != null && activityTs > tombTs) {
                        mergedRecentRemoved.remove(k)
                    }
                }
            }
            if (nextTransient != localRecentTransientBooks) {
                mergedTransient = nextTransient
                transientChanged = true
            }
        }

        // Reconcile shelf books hidden from "Recent Reading" across devices.
        val localBooksById = localBooks.associateBy { it.id }
        val nextHiddenBookIds = LinkedHashSet<String>()
        for (book in books) {
            val bookReadTs = book.lastReadAtMillis ?: 0L
            val removedAt = recentRemovedTombstoneKeysForBook(book)
                .mapNotNull { mergedRecentRemoved[it] }
                .maxOrNull()
            if (removedAt != null) {
                if (removedAt > bookReadTs) {
                    nextHiddenBookIds.add(book.id)
                } else {
                    for (k in recentRemovedTombstoneKeysForBook(book)) {
                        val tombTs = mergedRecentRemoved[k]
                        if (tombTs != null && bookReadTs >= tombTs) {
                            mergedRecentRemoved.remove(k)
                        }
                    }
                }
            } else if (book.id in localRecentHiddenBookIds) {
                val prevLocalReadTs = localBooksById[book.id]?.lastReadAtMillis ?: 0L
                if (bookReadTs <= prevLocalReadTs) {
                    nextHiddenBookIds.add(book.id)
                }
            }
        }
        val finalRecentRemoved = pruneDeletedBookTombstones(mergedRecentRemoved)
        val recentRemovedChanged = finalRecentRemoved != localRecentRemovedTombstones
        val hiddenBookIdsChanged = nextHiddenBookIds != localRecentHiddenBookIds

        // Clear any stale bookmark tombstone if a surviving live bookmark has a strictly newer timestamp.
        for (liveBook in books) {
            for (bm in liveBook.bookmarks) {
                val tombTs = mergedBookmarkTombstones[bm.id]
                if (tombTs != null && bm.createdAtMillis > tombTs) {
                    mergedBookmarkTombstones.remove(bm.id)
                }
            }
        }
        val finalBookmarkTombstones = pruneDeletedBookTombstones(mergedBookmarkTombstones)
        val bookmarkTombstonesChanged = finalBookmarkTombstones != localDeletedBookmarkTombstones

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
            styleFieldTimestamps = resolvedFieldTimestamps,
            ttsSettings = mergedTts,
            ttsSettingsChanged = ttsChanged,
            ttsSettingsUpdatedAtMillis = resolvedTtsUpdatedAtMillis,
            recentTransientBooks = mergedTransient,
            recentTransientBooksChanged = transientChanged,
            onlineBrowsePrefs = payload.optJSONObject("onlineBrowsePrefs"),
            shouldApplyOnlineBrowsePrefs = shouldApplyOnlineBrowsePrefs,
            remotePayloadUpdatedAtMillis = remotePayloadUpdatedAtMillis,
            comicUpdatesSeenWatermarks = payload.optJSONObject("comicUpdatesSeenWatermarks"),
            renderPerfLabPrefs = payload.optJSONObject("renderPerfLabPrefs"),
            veneraSourcesSnapshot = payload.optJSONObject("veneraSources"),
            legadoSourcesSnapshot = payload.optJSONObject("legadoSources"),
            unmatchedRemoteLocalBooks = unmatchedRemoteLocalBooks,
            addedOnlineBookIds = addedOnlineBookIds,
            addedCloudOnlyBookIds = addedCloudOnlyBookIds,
            deletedBookTombstones = finalTombstones,
            deletedBookTombstonesChanged = tombstonesChanged,
            recentRemovedTombstones = finalRecentRemoved,
            recentRemovedTombstonesChanged = recentRemovedChanged,
            recentHiddenBookIds = if (hiddenBookIdsChanged) nextHiddenBookIds else null,
            recentHiddenBookIdsChanged = hiddenBookIdsChanged,
            recentHiddenBeforeMillis = mergedRecentHiddenBeforeMillis,
            recentHiddenBeforeMillisChanged = recentHiddenBeforeMillisChanged,
            updatedCustomCoverBookIds = updatedCustomCoverBookIds,
            fonts = if (localFontsChanged) survivingLocalFonts else null,
            fontsChanged = localFontsChanged,
            deletedLocalFonts = deletedLocalFonts,
            remoteFontsToHydrate = remoteFontsToHydrate,
            deletedFontTombstones = finalFontTombstones,
            deletedFontTombstonesChanged = fontTombstonesChanged,
            deletedBookmarkTombstones = finalBookmarkTombstones,
            deletedBookmarkTombstonesChanged = bookmarkTombstonesChanged,
            shouldApplyRemoteAppFont = shouldApplyRemoteAppFont,
            pendingRemoteAppFontCloudKey = pendingRemoteAppFontCloudKey,
            pendingRemoteAppFontName = pendingRemoteAppFontName,
            shouldApplyRemoteReaderFont = shouldApplyRemoteReaderFont,
            pendingRemoteReaderFontCloudKey = pendingRemoteReaderFontCloudKey,
            pendingRemoteReaderFontName = pendingRemoteReaderFontName,
        )
    }

    fun loadDeletedBookTombstones(repo: BookRepository): Map<String, Long> {
        val file = File(repo.rootDir, BookRepository.DELETED_CLOUD_BOOKS_FILE_NAME)
        if (!file.exists() || !file.isFile) return emptyMap()
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val raw = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val ts = obj.optLong(k, 0L)
                if (k.isNotEmpty() && ts > 0L) {
                    raw[k] = ts
                }
            }
            pruneDeletedBookTombstones(raw)
        }.getOrElse { emptyMap() }
    }

    fun saveDeletedBookTombstones(repo: BookRepository, tombstones: Map<String, Long>) {
        val file = File(repo.rootDir, BookRepository.DELETED_CLOUD_BOOKS_FILE_NAME)
        val pruned = pruneDeletedBookTombstones(tombstones)
        if (pruned.isEmpty()) {
            runCatching { if (file.exists()) file.delete() }
            return
        }
        val obj = JSONObject()
        for ((k, ts) in pruned) {
            obj.put(k, ts)
        }
        writeTextAtomically(file, obj.toString())
    }

    fun recordDeletedBookTombstones(
        repo: BookRepository,
        deletedBooks: List<BookEntry>,
        deletedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        if (deletedBooks.isEmpty()) return loadDeletedBookTombstones(repo)
        val merged = LinkedHashMap<String, Long>(loadDeletedBookTombstones(repo))
        val newlyDeletedKeys = HashSet<String>()
        for (book in deletedBooks) {
            val effectiveTs = maxOf(deletedAtMillis, localBookActivityMillis(book) + 1L)
            for (k in deletionTombstoneKeysForBook(book)) {
                val prev = merged[k] ?: 0L
                if (effectiveTs > prev) {
                    merged[k] = effectiveTs
                }
                newlyDeletedKeys.add(k)
            }
        }
        val pruned = pruneDeletedBookTombstones(merged, deletedAtMillis)
        saveDeletedBookTombstones(repo, pruned)
        if (newlyDeletedKeys.isNotEmpty()) {
            val existingPending = loadPendingCloudBooks(repo)
            if (existingPending.isNotEmpty()) {
                val remainingPending = existingPending.filterNot { pending ->
                    deletionTombstoneKeysForRemote(pending).any { it in newlyDeletedKeys }
                }
                if (remainingPending.size != existingPending.size) {
                    savePendingCloudBooks(repo, remainingPending)
                }
            }
        }
        return pruned
    }

    fun clearDeletedBookTombstones(repo: BookRepository, restoredBooks: List<BookEntry>) {
        if (restoredBooks.isEmpty()) return
        val existing = LinkedHashMap<String, Long>(loadDeletedBookTombstones(repo))
        if (existing.isEmpty()) return
        var changed = false
        for (book in restoredBooks) {
            for (k in deletionTombstoneKeysForBook(book)) {
                if (existing.remove(k) != null) {
                    changed = true
                }
            }
        }
        if (changed) {
            saveDeletedBookTombstones(repo, existing)
        }
    }

    fun loadDeletedFontTombstones(repo: BookRepository): Map<String, Long> {
        val file = File(repo.rootDir, BookRepository.DELETED_CLOUD_FONTS_FILE_NAME)
        if (!file.exists() || !file.isFile) return emptyMap()
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val raw = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val ts = obj.optLong(k, 0L)
                if (k.isNotEmpty() && ts > 0L) {
                    raw[k] = ts
                }
            }
            pruneDeletedBookTombstones(raw)
        }.getOrElse { emptyMap() }
    }

    fun saveDeletedFontTombstones(repo: BookRepository, tombstones: Map<String, Long>) {
        val file = File(repo.rootDir, BookRepository.DELETED_CLOUD_FONTS_FILE_NAME)
        val pruned = pruneDeletedBookTombstones(tombstones)
        if (pruned.isEmpty()) {
            runCatching { if (file.exists()) file.delete() }
            return
        }
        val obj = JSONObject()
        for ((k, ts) in pruned) {
            obj.put(k, ts)
        }
        writeTextAtomically(file, obj.toString())
    }

    fun recordDeletedFontTombstones(
        repo: BookRepository,
        deletedFonts: List<ImportedFont>,
        deletedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        if (deletedFonts.isEmpty()) return loadDeletedFontTombstones(repo)
        val merged = LinkedHashMap<String, Long>(loadDeletedFontTombstones(repo))
        for (font in deletedFonts) {
            val effectiveTs = maxOf(deletedAtMillis, font.importedAtMillis + 1L)
            for (k in CloudAssetsSyncManager.fontDeletionTombstoneKeys(font)) {
                val prev = merged[k] ?: 0L
                if (effectiveTs > prev) {
                    merged[k] = effectiveTs
                }
            }
        }
        val pruned = pruneDeletedBookTombstones(merged, deletedAtMillis)
        saveDeletedFontTombstones(repo, pruned)
        return pruned
    }

    fun clearDeletedFontTombstones(repo: BookRepository, restoredFonts: List<ImportedFont>) {
        if (restoredFonts.isEmpty()) return
        val existing = LinkedHashMap<String, Long>(loadDeletedFontTombstones(repo))
        if (existing.isEmpty()) return
        var changed = false
        for (font in restoredFonts) {
            for (k in CloudAssetsSyncManager.fontDeletionTombstoneKeys(font)) {
                if (existing.remove(k) != null) {
                    changed = true
                }
            }
        }
        if (changed) {
            saveDeletedFontTombstones(repo, existing)
        }
    }

    private val deletedBookmarkTombstonesLock = Any()

    fun loadDeletedBookmarkTombstones(repo: BookRepository): Map<String, Long> {
        return synchronized(deletedBookmarkTombstonesLock) {
            val file = File(repo.rootDir, BookRepository.DELETED_CLOUD_BOOKMARKS_FILE_NAME)
            if (!file.exists() || !file.isFile) {
                emptyMap()
            } else {
                runCatching {
                    val obj = JSONObject(file.readText(Charsets.UTF_8))
                    val raw = LinkedHashMap<String, Long>()
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next().trim()
                        val ts = obj.optLong(k, 0L)
                        if (k.isNotEmpty() && ts > 0L) {
                            raw[k] = ts
                        }
                    }
                    pruneDeletedBookTombstones(raw)
                }.getOrElse { emptyMap() }
            }
        }
    }

    fun saveDeletedBookmarkTombstones(repo: BookRepository, tombstones: Map<String, Long>) {
        synchronized(deletedBookmarkTombstonesLock) {
            val file = File(repo.rootDir, BookRepository.DELETED_CLOUD_BOOKMARKS_FILE_NAME)
            val pruned = pruneDeletedBookTombstones(tombstones)
            if (pruned.isEmpty()) {
                runCatching { if (file.exists()) file.delete() }
                return
            }
            val obj = JSONObject()
            for ((k, ts) in pruned) {
                obj.put(k, ts)
            }
            writeTextAtomically(file, obj.toString())
        }
    }

    fun recordDeletedBookmarkTombstones(
        repo: BookRepository,
        deletedBookmarks: List<com.squartor.reader.model.BookBookmark>,
        deletedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        if (deletedBookmarks.isEmpty()) return loadDeletedBookmarkTombstones(repo)
        return synchronized(deletedBookmarkTombstonesLock) {
            val merged = LinkedHashMap<String, Long>(loadDeletedBookmarkTombstones(repo))
            for (bm in deletedBookmarks) {
                val id = bm.id.trim()
                if (id.isEmpty()) continue
                val effectiveTs = maxOf(deletedAtMillis, bm.createdAtMillis + 1L)
                val prev = merged[id] ?: 0L
                if (effectiveTs > prev) {
                    merged[id] = effectiveTs
                }
            }
            val pruned = pruneDeletedBookTombstones(merged, deletedAtMillis)
            saveDeletedBookmarkTombstones(repo, pruned)
            pruned
        }
    }

    fun clearDeletedBookmarkTombstones(repo: BookRepository, bookmarkIds: Collection<String>) {
        if (bookmarkIds.isEmpty()) return
        synchronized(deletedBookmarkTombstonesLock) {
            val existing = LinkedHashMap<String, Long>(loadDeletedBookmarkTombstones(repo))
            if (existing.isEmpty()) return
            var changed = false
            for (rawId in bookmarkIds) {
                val id = rawId.trim()
                if (id.isNotEmpty() && existing.remove(id) != null) {
                    changed = true
                }
            }
            if (changed) {
                saveDeletedBookmarkTombstones(repo, existing)
            }
        }
    }

    private val recentRemovedTombstonesLock = Any()

    fun loadRecentRemovedTombstones(repo: BookRepository): Map<String, Long> {
        return synchronized(recentRemovedTombstonesLock) {
            val file = File(repo.rootDir, BookRepository.RECENT_REMOVED_CLOUD_BOOKS_FILE_NAME)
            if (!file.exists() || !file.isFile) {
                emptyMap()
            } else {
                runCatching {
                    val obj = JSONObject(file.readText(Charsets.UTF_8))
                    val raw = LinkedHashMap<String, Long>()
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next().trim()
                        val ts = obj.optLong(k, 0L)
                        if (k.isNotEmpty() && ts > 0L) {
                            raw[k] = ts
                        }
                    }
                    pruneDeletedBookTombstones(raw)
                }.getOrElse { emptyMap() }
            }
        }
    }

    fun saveRecentRemovedTombstones(repo: BookRepository, tombstones: Map<String, Long>) {
        synchronized(recentRemovedTombstonesLock) {
            val file = File(repo.rootDir, BookRepository.RECENT_REMOVED_CLOUD_BOOKS_FILE_NAME)
            val pruned = pruneDeletedBookTombstones(tombstones)
            if (pruned.isEmpty()) {
                runCatching { if (file.exists()) file.delete() }
                return
            }
            val obj = JSONObject()
            for ((k, ts) in pruned) {
                obj.put(k, ts)
            }
            writeTextAtomically(file, obj.toString())
        }
    }

    fun recordRecentRemovedTombstones(
        repo: BookRepository,
        removedBooks: List<BookEntry>,
        removedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        return synchronized(recentRemovedTombstonesLock) {
            if (removedBooks.isEmpty()) {
                loadRecentRemovedTombstones(repo)
            } else {
                val merged = LinkedHashMap<String, Long>(loadRecentRemovedTombstones(repo))
                for (book in removedBooks) {
                    val effectiveTs = maxOf(removedAtMillis, recentTransientActivityMillis(book) + 1L)
                    for (k in recentRemovedTombstoneKeysForBook(book)) {
                        val prev = merged[k] ?: 0L
                        if (effectiveTs > prev) {
                            merged[k] = effectiveTs
                        }
                    }
                }
                val pruned = pruneDeletedBookTombstones(merged, removedAtMillis)
                saveRecentRemovedTombstones(repo, pruned)
                pruned
            }
        }
    }

    fun clearRecentRemovedTombstones(repo: BookRepository, restoredBooks: List<BookEntry>) {
        synchronized(recentRemovedTombstonesLock) {
            if (restoredBooks.isEmpty()) return
            val existing = LinkedHashMap<String, Long>(loadRecentRemovedTombstones(repo))
            if (existing.isEmpty()) return
            var changed = false
            for (book in restoredBooks) {
                for (k in recentRemovedTombstoneKeysForBook(book)) {
                    if (existing.remove(k) != null) {
                        changed = true
                    }
                }
            }
            if (changed) {
                saveRecentRemovedTombstones(repo, existing)
            }
        }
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
                    deletedBookmarkTombstones = loadDeletedBookmarkTombstones(repo),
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
