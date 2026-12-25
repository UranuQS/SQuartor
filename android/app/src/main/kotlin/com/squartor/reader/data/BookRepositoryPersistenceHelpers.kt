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
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ReaderChapter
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
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.max
import org.json.JSONArray
import org.json.JSONObject

internal fun BookRepositoryPersistence.serializeBookForCloudSync(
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
    if (book.readingResetAtMillis != null) {
        item.put("readingResetAt", formatIso8601(book.readingResetAtMillis))
    }
    item.put("shelfName", book.shelfName ?: JSONObject.NULL)
    if (book.extraShelfNames.isNotEmpty()) {
        item.put("extraShelfNames", JSONArray().apply { book.extraShelfNames.forEach { put(it) } })
    }
    item.put("seriesOverride", book.seriesOverride ?: JSONObject.NULL)
    item.put("seriesOrder", book.seriesOrder ?: JSONObject.NULL)
    item.put("rating", book.rating?.toDouble() ?: JSONObject.NULL)
    item.put("isFavorite", book.isFavorite)
    item.put("isShelved", book.isShelved)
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
    } else if (!book.cloudBlobKey.isNullOrBlank()) {
        item.put("cloudBlobKey", book.cloudBlobKey)
    }
    if (!book.cloudCoverKey.isNullOrBlank()) {
        item.put("cloudCoverKey", book.cloudCoverKey)
    }
    if (!CloudAssetsSyncManager.isCustomCloudCoverKey(book.cloudCoverKey)) {
        encodeCustomCoverBase64IfUserEdited(book.coverPath)?.let { b64 ->
            item.put("customCoverJpegBase64", b64)
        }
    }
    return item
}

internal fun BookRepositoryPersistence.isUserEditedCustomCoverPath(coverPath: String?): Boolean {
    val path = coverPath?.trim().orEmpty()
    if (path.isEmpty()) return false
    val name = File(path).name.lowercase()
    return name.startsWith("custom_cover")
}

internal fun BookRepositoryPersistence.encodeCustomCoverBase64IfUserEdited(coverPath: String?): String? {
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

internal fun BookRepositoryPersistence.restoreCustomCoverFromBase64(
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
    val sha12 = CloudAssetsSyncManager.sha256Hex(bytes).take(12)
    val targetName = "custom_cover_synced_$sha12.jpg"
    val target = File(dir, targetName)
    val tmp = File(dir, "$targetName.tmp")
    return runCatching {
        tmp.writeBytes(bytes)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        if (target.exists() && target.length() > 0L) {
            dir.listFiles()?.forEach { child ->
                if (child.isFile && child.name != targetName && child.name.lowercase().startsWith("custom_cover_synced")) {
                    runCatching { child.delete() }
                }
            }
            target.absolutePath
        } else {
            null
        }
    }.getOrNull()
}

internal fun BookRepositoryPersistence.extractRemoteBookStats(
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

internal fun BookRepositoryPersistence.normalizePendingRemoteBookRecord(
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

internal fun BookRepositoryPersistence.reconstructOnlineBookFromCloud(
    remote: JSONObject,
    booksRootDir: File?,
    deletedBookmarkTombstones: Map<String, Long> = emptyMap(),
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
                    val deletedAt = deletedBookmarkTombstones[bm.id]
                    if (bm.id.isNotEmpty() && (deletedAt == null || deletedAt < bm.createdAtMillis)) {
                        add(bm)
                    }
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
        val fp = ov.fontPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ov.copy(fontPath = fp)
    }
    val cloudCoverKey = remote.optString("cloudCoverKey", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("cloudCoverKey")
    }
    val base = BookEntry(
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
        isShelved = remote.optBoolean("isShelved", false),
        startedAtMillis = if (remote.isNull("startedAt") || !remote.has("startedAt")) null else parseIso8601(remote.optString("startedAt")),
        finishedAtMillis = if (remote.isNull("finishedAt") || !remote.has("finishedAt")) null else parseIso8601(remote.optString("finishedAt")),
        readingResetAtMillis = if (remote.isNull("readingResetAt") || !remote.has("readingResetAt")) {
            null
        } else {
            parseIso8601(remote.optString("readingResetAt"))
        },
        metaUpdatedAtMillis = if (remote.isNull("metaUpdatedAt") || !remote.has("metaUpdatedAt")) {
            null
        } else {
            parseIso8601(remote.optString("metaUpdatedAt"))
        },
        cloudCoverKey = cloudCoverKey,
        remoteComicMeta = comicMeta,
        remoteNovelMeta = novelMeta,
    )
    val customCoverB64 = remote.optString("customCoverJpegBase64", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("customCoverJpegBase64")
    }
    val restoredCustomCover = if (!CloudAssetsSyncManager.isCustomCloudCoverKey(cloudCoverKey)) {
        customCoverB64?.let { restoreCustomCoverFromBase64(base, it, booksRootDir) }
    } else {
        null
    }
    return if (restoredCustomCover != null) base.copy(coverPath = restoredCustomCover) else base
}

internal fun BookRepositoryPersistence.reconstructCloudOnlyBookFromCloud(
    remote: JSONObject,
    booksRootDir: File?,
    deletedBookmarkTombstones: Map<String, Long> = emptyMap(),
): BookEntry? {
    val format = BookFormat.fromName(remote.optString("format", ""))
    if (format == BookFormat.webComic || format == BookFormat.webNovel) return null
    val cloudBlobKey = remote.optString("cloudBlobKey", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("cloudBlobKey")
    } ?: return null
    val cloudCoverKey = remote.optString("cloudCoverKey", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("cloudCoverKey")
    }
    val remoteId = remote.optString("id", "").trim().ifEmpty { BookRepository.newBookId() }
    val bookmarksArr = remote.optJSONArray("bookmarks")
    val bookmarks = buildList {
        if (bookmarksArr != null) {
            for (i in 0 until bookmarksArr.length()) {
                bookmarksArr.optJSONObject(i)?.let {
                    val bm = BookBookmark.fromJson(it)
                    val deletedAt = deletedBookmarkTombstones[bm.id]
                    if (bm.id.isNotEmpty() && (deletedAt == null || deletedAt < bm.createdAtMillis)) {
                        add(bm)
                    }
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
    val rawOverride = BookReadingOverride.fromJson(remote.optJSONObject("readingOverride"))
    val safeOverride = rawOverride?.let { ov ->
        val fp = ov.fontPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ov.copy(fontPath = fp)
    }
    val base = BookEntry(
        id = remoteId,
        title = remote.optString("title", "未命名书籍").ifBlank { "未命名书籍" },
        author = remote.optString("author", "未知作者").ifBlank { "未知作者" },
        format = format,
        bookDir = bookDirPath,
        sourcePath = "",
        importedAtMillis = parseIso8601(remote.optString("importedAt")) ?: System.currentTimeMillis(),
        chapters = emptyList(),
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
        fileSizeBytes = remote.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
        readingOverride = safeOverride,
        synopsis = remote.optString("synopsis").takeIf { it.isNotEmpty() && !remote.isNull("synopsis") },
        tags = tags,
        rating = if (remote.isNull("rating") || !remote.has("rating")) {
            null
        } else {
            remote.optDouble("rating").let { if (it.isNaN()) null else it.toFloat().coerceIn(0f, 5f) }
        },
        isFavorite = remote.optBoolean("isFavorite", false),
        isShelved = remote.optBoolean("isShelved", false),
        startedAtMillis = if (remote.isNull("startedAt") || !remote.has("startedAt")) null else parseIso8601(remote.optString("startedAt")),
        finishedAtMillis = if (remote.isNull("finishedAt") || !remote.has("finishedAt")) null else parseIso8601(remote.optString("finishedAt")),
        readingResetAtMillis = if (remote.isNull("readingResetAt") || !remote.has("readingResetAt")) {
            null
        } else {
            parseIso8601(remote.optString("readingResetAt"))
        },
        sourceSha256 = remote.optString("sourceSha256").takeIf { it.isNotBlank() && !remote.isNull("sourceSha256") },
        metaUpdatedAtMillis = if (remote.isNull("metaUpdatedAt") || !remote.has("metaUpdatedAt")) {
            null
        } else {
            parseIso8601(remote.optString("metaUpdatedAt"))
        },
        cloudBlobKey = cloudBlobKey,
        cloudCoverKey = cloudCoverKey,
        isCloudOnly = true,
    )
    val customCoverB64 = remote.optString("customCoverJpegBase64", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("customCoverJpegBase64")
    }
    val restoredCustomCover = customCoverB64?.let { restoreCustomCoverFromBase64(base, it, booksRootDir) }
    return if (restoredCustomCover != null) base.copy(coverPath = restoredCustomCover) else base
}

internal fun BookRepositoryPersistence.mergeSingleBook(
    book: BookEntry,
    remote: JSONObject,
    isBackfillOrRestore: Boolean = false,
    booksRootDir: File? = null,
    deletedBookmarkTombstones: Map<String, Long> = emptyMap(),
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
    val remoteReadingResetAtMillis = if (remote.isNull("readingResetAt") || !remote.has("readingResetAt")) {
        null
    } else {
        parseIso8601(remote.optString("readingResetAt"))
    }
    val nextReadingResetAt = when {
        book.readingResetAtMillis == null -> remoteReadingResetAtMillis
        remoteReadingResetAtMillis == null -> book.readingResetAtMillis
        else -> maxOf(book.readingResetAtMillis, remoteReadingResetAtMillis)
    }
    val readingResetChanged = nextReadingResetAt != book.readingResetAtMillis
    val hasRemoteProgress = remote.has("progress") && !remote.isNull("progress")
    val remoteProgress = if (hasRemoteProgress) {
        remote.optDouble("progress", book.progress).let {
            if (it.isNaN()) book.progress else it.coerceIn(0.0, 1.0)
        }
    } else {
        null
    }

    val remoteIsAhead = remoteProgress != null && remoteProgress > book.progress + 0.001
    val localLastReadMillis = book.lastReadAtMillis
    val localPositionSupersededByReset = nextReadingResetAt != null &&
        (book.readingResetAtMillis == null || book.readingResetAtMillis < nextReadingResetAt) &&
        (localLastReadMillis ?: 0L) < nextReadingResetAt
    val remotePositionSupersededByReset = nextReadingResetAt != null &&
        (remoteReadingResetAtMillis == null || remoteReadingResetAtMillis < nextReadingResetAt) &&
        (remoteLastReadMillis ?: 0L) < nextReadingResetAt
    val shouldUseRemotePosition = when {
        // An explicit re-read reset strictly supersedes any older reading position or completion
        // from the pre-reset era (including legacy cloud snapshots without `readingResetAt` and
        // batch re-reads that clear `lastReadAtMillis` to null).
        remotePositionSupersededByReset && !localPositionSupersededByReset -> false
        localPositionSupersededByReset && !remotePositionSupersededByReset -> true
        // When both sides have real reading timestamps, strictly honor Last-Write-Wins
        // so newly-added online chapters (which shrink progress ratio) or intentional re-reads
        // NEVER get rolled back by an older cloud snapshot.
        remoteLastReadMillis != null && localLastReadMillis != null ->
            remoteLastReadMillis > localLastReadMillis ||
                (remoteLastReadMillis == localLastReadMillis && remoteIsAhead)
        remoteLastReadMillis != null -> true
        localLastReadMillis != null -> isBackfillOrRestore && remoteIsAhead
        else -> remoteIsAhead
    }

    val remoteMetaUpdatedAtMillis = if (remote.isNull("metaUpdatedAt") || !remote.has("metaUpdatedAt")) {
        null
    } else {
        parseIso8601(remote.optString("metaUpdatedAt"))
    }
    val localMetaUpdatedAtMillis = book.metaUpdatedAtMillis
    val remoteMetaNewer = remoteMetaUpdatedAtMillis != null &&
        (localMetaUpdatedAtMillis == null || remoteMetaUpdatedAtMillis > localMetaUpdatedAtMillis)
    val localMetaNewer = localMetaUpdatedAtMillis != null &&
        (remoteMetaUpdatedAtMillis == null || localMetaUpdatedAtMillis >= remoteMetaUpdatedAtMillis)
    val preferRemoteMeta = isBackfillOrRestore || remoteMetaNewer
    val allowRemoteOrgOverwrite = preferRemoteMeta || !localMetaNewer

    val remoteBookmarksArr = remote.optJSONArray("bookmarks")
    val bookmarksById = LinkedHashMap<String, BookBookmark>()
    for (bm in book.bookmarks) {
        if (bm.id.isEmpty()) continue
        val deletedAt = deletedBookmarkTombstones[bm.id]
        if (deletedAt != null && deletedAt >= bm.createdAtMillis) continue
        bookmarksById[bm.id] = bm
    }
    if (remoteBookmarksArr != null) {
        for (i in 0 until remoteBookmarksArr.length()) {
            val bmObj = remoteBookmarksArr.optJSONObject(i) ?: continue
            val bm = BookBookmark.fromJson(bmObj)
            if (bm.id.isEmpty()) continue
            val deletedAt = deletedBookmarkTombstones[bm.id]
            if (deletedAt != null && deletedAt >= bm.createdAtMillis) continue
            val existing = bookmarksById[bm.id]
            if (existing == null ||
                isBackfillOrRestore ||
                remoteMetaNewer ||
                (existing.customTitle == null && bm.customTitle != null)
            ) {
                bookmarksById[bm.id] = bm
            }
        }
    }
    val mergedBookmarks = bookmarksById.values.sortedByDescending { it.createdAtMillis }
    val bookmarkChanged = mergedBookmarks != book.bookmarks

    val remoteShelf = remote.optString("shelfName").takeIf {
        it.isNotEmpty() && !remote.isNull("shelfName")
    }
    val shouldUpdateShelf = allowRemoteOrgOverwrite && remote.has("shelfName") && remoteShelf != book.shelfName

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
    val shouldUpdateExtraShelves = allowRemoteOrgOverwrite && remote.has("extraShelfNames") && remoteExtraShelves != book.extraShelfNames

    val remoteSeriesOverride = remote.optString("seriesOverride").takeIf {
        it.isNotEmpty() && !remote.isNull("seriesOverride")
    }
    val shouldUpdateSeries = allowRemoteOrgOverwrite &&
        remote.has("seriesOverride") &&
        (remoteSeriesOverride != null || preferRemoteMeta) &&
        remoteSeriesOverride != book.seriesOverride

    val remoteSeriesOrder = if (remote.has("seriesOrder") && !remote.isNull("seriesOrder")) {
        remote.optInt("seriesOrder")
    } else {
        null
    }
    val shouldUpdateSeriesOrder = allowRemoteOrgOverwrite &&
        (remoteSeriesOrder != null || preferRemoteMeta) &&
        remoteSeriesOrder != book.seriesOrder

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

    val nextShelved = if (allowRemoteOrgOverwrite && remote.has("isShelved") && !remote.isNull("isShelved")) {
        remote.optBoolean("isShelved", false)
    } else {
        book.isShelved
    }
    val shelvedChanged = nextShelved != book.isShelved

    val nextStartedAt = when {
        book.startedAtMillis == null -> remoteStartedAtMillis
        remoteStartedAtMillis == null -> book.startedAtMillis
        else -> minOf(book.startedAtMillis, remoteStartedAtMillis)
    }
    val startedChanged = nextStartedAt != book.startedAtMillis

    val effectiveLocalFinishedAt = book.finishedAtMillis?.takeIf {
        nextReadingResetAt == null || it >= nextReadingResetAt
    }
    val effectiveRemoteFinishedAt = remoteFinishedAtMillis?.takeIf {
        nextReadingResetAt == null || it >= nextReadingResetAt
    }
    val nextFinishedAt = when {
        effectiveLocalFinishedAt == null -> effectiveRemoteFinishedAt
        effectiveRemoteFinishedAt == null -> effectiveLocalFinishedAt
        else -> maxOf(effectiveLocalFinishedAt, effectiveRemoteFinishedAt)
    }
    val finishedChanged = nextFinishedAt != book.finishedAtMillis

    val parsedOverride = BookReadingOverride.fromJson(remote.optJSONObject("readingOverride"))
    val nextOverride = if (parsedOverride != null && book.readingOverride == null) {
        val safeFont = parsedOverride.fontPath?.takeIf { it.isNotBlank() && File(it).exists() }
        parsedOverride.copy(fontPath = safeFont)
    } else {
        book.readingOverride
    }
    val overrideChanged = nextOverride != book.readingOverride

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

    val remoteCloudBlobKey = remote.optString("cloudBlobKey", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("cloudBlobKey")
    }
    val nextCloudBlobKey = remoteCloudBlobKey ?: book.cloudBlobKey
    val cloudBlobChanged = nextCloudBlobKey != book.cloudBlobKey

    val remoteCloudCoverKey = remote.optString("cloudCoverKey", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("cloudCoverKey")
    }
    val remoteIsCustomCover = CloudAssetsSyncManager.isCustomCloudCoverKey(remoteCloudCoverKey)
    val localHasCustomCoverFile = isUserEditedCustomCoverPath(book.coverPath)
    val localIsCustomCover = CloudAssetsSyncManager.isCustomCloudCoverKey(book.cloudCoverKey) || localHasCustomCoverFile
    val nextCloudCoverKey = when {
        remoteCloudCoverKey == null -> book.cloudCoverKey
        book.cloudCoverKey.isNullOrBlank() -> when {
            remoteIsCustomCover -> if (preferRemoteMeta || !localHasCustomCoverFile) remoteCloudCoverKey else null
            else -> if (localHasCustomCoverFile) null else remoteCloudCoverKey
        }
        remoteCloudCoverKey == book.cloudCoverKey -> book.cloudCoverKey
        remoteIsCustomCover && !localIsCustomCover -> remoteCloudCoverKey
        !remoteIsCustomCover && localIsCustomCover -> book.cloudCoverKey
        preferRemoteMeta -> remoteCloudCoverKey
        else -> book.cloudCoverKey
    }
    val cloudCoverChanged = nextCloudCoverKey != book.cloudCoverKey

    val remoteCoverB64 = remote.optString("customCoverJpegBase64", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("customCoverJpegBase64")
    }
    val shouldApplyRemoteCustomCover = remoteCoverB64 != null &&
        !CloudAssetsSyncManager.isCustomCloudCoverKey(nextCloudCoverKey) &&
        (preferRemoteMeta || !localHasCustomCoverFile)
    val restoredCustomCoverPath = if (shouldApplyRemoteCustomCover) {
        restoreCustomCoverFromBase64(book, remoteCoverB64, booksRootDir)
    } else {
        null
    }
    val nextCoverPath = restoredCustomCoverPath ?: book.coverPath
    val coverChanged = nextCoverPath != book.coverPath

    val remoteSha256 = remote.optString("sourceSha256", "").trim().takeIf {
        it.isNotEmpty() && !remote.isNull("sourceSha256")
    }
    val nextSourceSha256 = book.sourceSha256 ?: remoteSha256
    val sha256Changed = nextSourceSha256 != book.sourceSha256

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
        !shelvedChanged &&
        !startedChanged &&
        !finishedChanged &&
        !readingResetChanged &&
        !overrideChanged &&
        !titleChanged &&
        !authorChanged &&
        !synopsisChanged &&
        !tagsChanged &&
        !coverChanged &&
        !cloudBlobChanged &&
        !cloudCoverChanged &&
        !sha256Changed &&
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
        lastReadAtMillis = when {
            shouldUseRemotePosition && remoteLastReadMillis != null -> remoteLastReadMillis
            shouldUseRemotePosition && localPositionSupersededByReset -> null
            else -> book.lastReadAtMillis
        },
        startedAtMillis = nextStartedAt,
        finishedAtMillis = nextFinishedAt,
        readingResetAtMillis = nextReadingResetAt,
        shelfName = if (shouldUpdateShelf) remoteShelf else book.shelfName,
        extraShelfNames = if (shouldUpdateExtraShelves) remoteExtraShelves else book.extraShelfNames,
        seriesOverride = if (shouldUpdateSeries) remoteSeriesOverride else book.seriesOverride,
        seriesOrder = if (shouldUpdateSeriesOrder) remoteSeriesOrder else book.seriesOrder,
        rating = nextRating,
        isFavorite = nextFavorite,
        isShelved = nextShelved,
        readingOverride = nextOverride,
        bookmarks = mergedBookmarks,
        sourceSha256 = nextSourceSha256,
        cloudBlobKey = nextCloudBlobKey,
        cloudCoverKey = nextCloudCoverKey,
    )
    return updated to true
}

internal fun BookRepositoryPersistence.indexRemoteBooks(remoteBooksArr: JSONArray): Map<String, JSONObject> {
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

internal fun BookRepositoryPersistence.findRemoteForBook(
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

internal fun BookRepositoryPersistence.matchKeysForRemote(remote: JSONObject): Set<String> {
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

internal fun BookRepositoryPersistence.deletionTombstoneKeysForBook(book: BookEntry): Set<String> {
    val keys = LinkedHashSet<String>()
    book.remoteComicMeta?.let { cm ->
        if (cm.sourceKey.isNotBlank() && cm.comicId.isNotBlank()) {
            keys.add("comic:${cm.sourceKey.lowercase()}|${cm.comicId}")
        }
    }
    book.remoteNovelMeta?.let { nm ->
        val bookUrl = nm.bookUrl.trim()
        if (bookUrl.isNotEmpty()) {
            val canonSrc = LegadoSourceRepository.canonicalSourceKey(nm.sourceUrl)
            if (canonSrc.isNotEmpty()) {
                keys.add("novel:$canonSrc|$bookUrl")
            }
            keys.add("novelUrl:$bookUrl")
        }
    }
    book.sourceSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
        keys.add("sha256:$it")
    }
    if (book.format != BookFormat.webComic && book.format != BookFormat.webNovel) {
        keys.add("strict:${BookRepository.syncStrictKey(book)}")
    }
    if (keys.isEmpty()) {
        val idClean = book.id.trim()
        if (idClean.isNotEmpty()) {
            keys.add("id:$idClean")
        }
    }
    return keys
}

internal fun BookRepositoryPersistence.recentRemovedTombstoneKeysForBook(book: BookEntry): Set<String> {
    val keys = LinkedHashSet<String>(deletionTombstoneKeysForBook(book))
    val idClean = book.id.trim()
    if (idClean.isNotEmpty()) {
        keys.add("id:$idClean")
    }
    return keys
}

internal fun BookRepositoryPersistence.recentTransientActivityMillis(book: BookEntry): Long =
    maxOf(book.lastReadAtMillis ?: 0L, book.importedAtMillis)

internal fun BookRepositoryPersistence.deletionTombstoneKeysForRemote(remote: JSONObject): Set<String> {
    val keys = LinkedHashSet<String>(matchKeysForRemote(remote))
    val idClean = remote.optString("id", "").trim()
    if (idClean.isNotEmpty() && !remote.isNull("id")) {
        keys.add("id:$idClean")
    }
    return keys
}

internal fun BookRepositoryPersistence.remoteBookActivityMillis(remote: JSONObject): Long {
    val importedAt = if (remote.isNull("importedAt")) 0L else (parseIso8601(remote.optString("importedAt")) ?: 0L)
    val lastReadAt = if (remote.isNull("lastReadAt")) 0L else (parseIso8601(remote.optString("lastReadAt")) ?: 0L)
    val metaUpdatedAt = if (remote.isNull("metaUpdatedAt")) {
        remote.optLong("metaUpdatedAtMillis", 0L).coerceAtLeast(0L)
    } else {
        (parseIso8601(remote.optString("metaUpdatedAt")) ?: remote.optLong("metaUpdatedAtMillis", 0L)).coerceAtLeast(0L)
    }
    val readingResetAt = if (remote.isNull("readingResetAt") || !remote.has("readingResetAt")) {
        0L
    } else {
        (parseIso8601(remote.optString("readingResetAt")) ?: 0L).coerceAtLeast(0L)
    }
    return maxOf(importedAt, lastReadAt, metaUpdatedAt, readingResetAt)
}

internal fun BookRepositoryPersistence.localBookActivityMillis(book: BookEntry): Long =
    maxOf(
        book.importedAtMillis,
        book.lastReadAtMillis ?: 0L,
        book.metaUpdatedAtMillis ?: 0L,
        book.readingResetAtMillis ?: 0L,
    )

internal fun BookRepositoryPersistence.pruneDeletedBookTombstones(
    tombstones: Map<String, Long>,
    nowMillis: Long = System.currentTimeMillis(),
): Map<String, Long> {
    if (tombstones.isEmpty()) return emptyMap()
    val maxAgeMillis = 180L * 24L * 60L * 60L * 1000L
    val minAllowedTs = (nowMillis - maxAgeMillis).coerceAtLeast(1L)
    val filtered = tombstones.entries
        .filter { (k, ts) -> k.isNotBlank() && ts >= minAllowedTs }
        .sortedByDescending { it.value }
        .take(1000)
    val result = LinkedHashMap<String, Long>(filtered.size)
    for ((k, ts) in filtered) {
        result[k] = ts
    }
    return result
}

internal fun BookRepositoryPersistence.normalizeIdentityKeyFormatCase(raw: String): String {
    val bar = raw.indexOf('|')
    return if (bar > 0) {
        raw.substring(0, bar).lowercase() + raw.substring(bar)
    } else {
        raw.lowercase()
    }
}

internal fun BookRepositoryPersistence.mergeDayStats(
    local: Map<String, Int>,
    remote: Map<String, Int>,
): Map<String, Int> {
    val merged = LinkedHashMap<String, Int>(local)
    for ((day, seconds) in remote) {
        merged[day] = max(merged[day] ?: 0, seconds)
    }
    return merged
}

internal fun BookRepositoryPersistence.resolveWebDavFolderUrl(settings: CloudSyncSettings): URL {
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

internal fun BookRepositoryPersistence.ensureRemoteWebDavFolder(folderUrl: URL, settings: CloudSyncSettings) {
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

internal fun BookRepositoryPersistence.setWebDavRequestMethod(conn: HttpURLConnection, method: String): Boolean {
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

internal fun BookRepositoryPersistence.basicAuthHeader(settings: CloudSyncSettings): String {
    val raw = "${settings.username}:${settings.password}".toByteArray(Charsets.UTF_8)
    return "Basic ${Base64.encodeToString(raw, Base64.NO_WRAP)}"
}

internal fun BookRepositoryPersistence.buildHttpSyncException(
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

internal fun BookRepositoryPersistence.compactErrorDetail(detail: String): String {
    val text = detail
        .replace(Regex("""<[^>]*>"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    if (text.isEmpty()) return ""
    return if (text.length <= 90) text else "${text.substring(0, 90)}..."
}

internal fun BookRepositoryPersistence.parseReadingStatsObject(obj: JSONObject): Map<String, Map<String, Int>> {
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

internal fun BookRepositoryPersistence.parseSingleBookStats(obj: JSONObject): Map<String, Int> {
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

internal fun BookRepositoryPersistence.readPrefRaw(
    repo: BookRepository,
    primaryKey: String,
    fallbackKey: String,
    snapshot: Map<String, *>? = null,
): Any? {
    val all = snapshot ?: repo.prefs.all
    return all[primaryKey] ?: all[fallbackKey]
}

internal fun BookRepositoryPersistence.decodeJsonArrayFromPref(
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

internal fun BookRepositoryPersistence.decodeJsonObjectFromPref(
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

internal fun BookRepositoryPersistence.decodeJavaSerializedList(base64Payload: String): JSONArray? {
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

internal fun BookRepositoryPersistence.getOrCreateCloudSyncKey(): SecretKey {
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

internal fun BookRepositoryPersistence.encryptCloudPassword(plain: String): String {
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

internal fun BookRepositoryPersistence.decryptCloudPassword(stored: String): String {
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

internal fun BookRepositoryPersistence.resolvePerBookMetaFile(
    repo: BookRepository,
    bookId: String,
    bookDirHint: String,
    fileName: String,
): File {
    val dir = bookDirHint.trim().takeIf { it.isNotEmpty() }?.let(::File)
        ?: File(repo.booksRootDir, bookId)
    return File(dir, fileName)
}

internal fun BookRepositoryPersistence.writeTextAtomically(target: File, content: String) {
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
