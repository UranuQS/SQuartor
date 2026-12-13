package com.squartor.reader.comic

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.squartor.reader.data.SafZipEntry
import com.squartor.reader.data.SafZipReader
import com.squartor.reader.model.BookEntry
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/** Dart VM `String.hashCode` used by Venera's persisted `ComicType` integer. */
internal object VeneraDartStringHash {
    fun hash(value: String): Int {
        var hash = 0
        for (char in value) {
            hash += char.code
            hash += hash shl 10
            hash = hash xor (hash ushr 6)
        }
        hash += hash shl 3
        hash = hash xor (hash ushr 11)
        hash += hash shl 15
        hash = hash and 0x3fffffff
        return if (hash == 0) 1 else hash
    }
}

internal fun extractVeneraSourceKey(scriptText: String): String? {
    val patterns = listOf(
        Regex("""(?m)^\s*(?:static\s+)?key\s*=\s*["']([A-Za-z0-9_]+)["']"""),
        Regex("""(?m)^\s*(?:static\s+)?key\s*:\s*["']([A-Za-z0-9_]+)["']"""),
    )
    return patterns.firstNotNullOfOrNull { pattern ->
        pattern.find(scriptText)?.groupValues?.getOrNull(1)
    }
}

internal data class VeneraImportOptions(
    val importSources: Boolean = true,
    val importFavorites: Boolean = true,
    val importHistory: Boolean = true,
    val importLoginData: Boolean = false,
)

internal data class VeneraImportPreview(
    val sourceCount: Int,
    val sourceDataCount: Int,
    val folderCount: Int,
    val comicCount: Int,
    val localComicCount: Int,
    val unresolvedComicCount: Int,
    val cookieCount: Int,
    val historyCount: Int,
    val hasAppData: Boolean,
)

internal enum class VeneraImportStage {
    Sources,
    LoginData,
    Favorites,
    History,
    Finished,
}

internal data class VeneraImportProgress(
    val stage: VeneraImportStage,
    val current: Int,
    val total: Int,
    val message: String,
)

internal data class VeneraImportResult(
    val sourcesImported: Int = 0,
    val sourcesSkipped: Int = 0,
    val sourcesFailed: Int = 0,
    val cookiesImported: Int = 0,
    val cookiesSkipped: Int = 0,
    val cookiesExpired: Int = 0,
    val sourceDataImported: Int = 0,
    val sourceDataSkipped: Int = 0,
    val sourceDataFailed: Int = 0,
    val loginValidated: Int = 0,
    val loginFailed: Int = 0,
    val favoritesImported: Int = 0,
    val favoritesExisting: Int = 0,
    val favoritesFallback: Int = 0,
    val favoritesSkipped: Int = 0,
    val favoritesFailed: Int = 0,
    val historyImported: Int = 0,
    val historySkipped: Int = 0,
)

internal data class StagedVeneraSource(
    val originalName: String,
    val file: File,
    val sourceKey: String?,
)

internal data class StagedVeneraSourceData(
    val originalName: String,
    val file: File,
    val sourceKey: String,
)

internal data class VeneraFavoriteComic(
    val id: String,
    val title: String,
    val author: String,
    val type: Int,
    val tags: List<String>,
    val coverPath: String,
    val favoriteTime: String,
    val folders: LinkedHashSet<String>,
)

internal data class VeneraHistoryEntry(
    val id: String,
    val type: Int,
    val title: String,
    val subtitle: String,
    val cover: String,
    val timeMillis: Long,
    val ep: Int,
    val page: Int,
    val maxPage: Int,
)

internal class VeneraImportSession(
    val preview: VeneraImportPreview,
    val sources: List<StagedVeneraSource>,
    val sourceData: List<StagedVeneraSourceData>,
    val folderNames: List<String>,
    val favoriteComics: List<VeneraFavoriteComic>,
    val cookies: List<VeneraCookie>,
    private val stagingDir: File,
    val historyEntries: List<VeneraHistoryEntry> = emptyList(),
) : Closeable {
    @Volatile
    private var closed = false

    override fun close() {
        if (closed) return
        closed = true
        stagingDir.deleteRecursively()
    }
}

/**
 * Reads a Venera `.venera` backup without extracting arbitrary paths, then imports selected
 * categories into SQuartor. Sensitive values are never logged or included in result objects.
 */
internal class VeneraBackupImporter(
    context: Context,
    private val repo: VeneraSourceRepository,
) {
    private val appContext = context.applicationContext ?: context

    suspend fun inspect(uri: Uri): VeneraImportSession = withContext(Dispatchers.IO) {
        val stagingDir = File(appContext.cacheDir, "venera_import/${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val staged = stageArchive(uri, stagingDir)
            val favoritesDb = staged.favoriteDb
            val favoriteData = if (favoritesDb != null) readFavorites(favoritesDb) else FavoriteReadResult()
            val cookies = staged.cookieDb?.let { readCookies(it) }.orEmpty()
            val historyEntries = staged.historyDb?.let { readHistoryEntries(it) }.orEmpty()
            val historyCount = historyEntries.size
            val sourceKeys = buildSet {
                staged.sources.forEach { it.sourceKey?.let(::add) }
                repo.sources.value.forEach { add(it.key) }
            }
            val typeToKey = sourceKeys.associateBy { VeneraDartStringHash.hash(it) }
            val unresolvedCount = favoriteData.comics.count { comic ->
                comic.type != 0 && typeToKey[comic.type] == null
            }
            VeneraImportSession(
                preview = VeneraImportPreview(
                    sourceCount = staged.sources.size,
                    sourceDataCount = staged.sourceData.size,
                    folderCount = favoriteData.folderNames.size,
                    comicCount = favoriteData.comics.size,
                    localComicCount = favoriteData.comics.count { it.type == 0 },
                    unresolvedComicCount = unresolvedCount,
                    cookieCount = cookies.count { it.expiresAtMillis == null || it.expiresAtMillis > System.currentTimeMillis() },
                    historyCount = historyCount,
                    hasAppData = staged.hasAppData,
                ),
                sources = staged.sources,
                sourceData = staged.sourceData,
                folderNames = favoriteData.folderNames,
                favoriteComics = favoriteData.comics,
                cookies = cookies,
                stagingDir = stagingDir,
                historyEntries = historyEntries,
            )
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            throw t
        }
    }

    suspend fun import(
        session: VeneraImportSession,
        options: VeneraImportOptions,
        existingBooks: List<BookEntry>,
        onEnsureShelves: (List<String>) -> Unit,
        onUpdateBookShelves: (bookId: String, shelfNames: Set<String>) -> Unit,
        onUpsertComic: suspend (details: VeneraComicDetails, shelfNames: Set<String>) -> BookEntry,
        onProgress: (VeneraImportProgress) -> Unit,
        onApplyHistoryProgress: (suspend (bookId: String, chapterIndex: Int, page: Int, pageCount: Int, lastReadAtMillis: Long) -> Unit)? = null,
        onRecordTransientHistory: (suspend (sourceKey: String, sourceName: String, comicId: String, title: String, subtitle: String, cover: String, chapterIndex: Int, page: Int, pageCount: Int, lastReadAtMillis: Long) -> Unit)? = null,
    ): VeneraImportResult {
        var result = VeneraImportResult()

        if (options.importSources) {
            val total = session.sources.size
            session.sources.forEachIndexed { index, staged ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    VeneraImportProgress(
                        stage = VeneraImportStage.Sources,
                        current = index + 1,
                        total = total,
                        message = "正在导入书源 ${index + 1}/$total",
                    ),
                )
                val key = staged.sourceKey
                if (key.isNullOrBlank()) {
                    result = result.copy(sourcesFailed = result.sourcesFailed + 1)
                    return@forEachIndexed
                }
                if (repo.sources.value.any { it.key == key }) {
                    result = result.copy(sourcesSkipped = result.sourcesSkipped + 1)
                    return@forEachIndexed
                }
                val imported = runCatching {
                    val script = withContext(Dispatchers.IO) { staged.file.readText(Charsets.UTF_8) }
                    repo.installFromScript(
                        scriptText = script,
                        repoUrl = "",
                        description = "从外部漫画备份导入",
                    )
                }
                result = if (imported.isSuccess) {
                    result.copy(sourcesImported = result.sourcesImported + 1)
                } else {
                    result.copy(sourcesFailed = result.sourcesFailed + 1)
                }
            }
        }

        if (options.importLoginData) {
            onProgress(
                VeneraImportProgress(
                    stage = VeneraImportStage.LoginData,
                    current = 0,
                    total = session.sourceData.size + 1,
                    message = "正在合并 Cookie",
                ),
            )
            val cookieResult = withContext(Dispatchers.IO) {
                repo.cookieStore.importCookies(session.cookies, overwriteExisting = false)
            }
            result = result.copy(
                cookiesImported = cookieResult.imported,
                cookiesSkipped = cookieResult.skipped,
                cookiesExpired = cookieResult.expired,
            )

            session.sourceData.forEachIndexed { index, staged ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    VeneraImportProgress(
                        stage = VeneraImportStage.LoginData,
                        current = index + 1,
                        total = session.sourceData.size + 1,
                        message = "正在合并书源数据 ${index + 1}/${session.sourceData.size}",
                    ),
                )
                val source = repo.sources.value.firstOrNull { it.key == staged.sourceKey }
                if (source == null) {
                    result = result.copy(sourceDataSkipped = result.sourceDataSkipped + 1)
                    return@forEachIndexed
                }
                val parsed = runCatching {
                    withContext(Dispatchers.IO) { JSONObject(staged.file.readText(Charsets.UTF_8)) }
                }.getOrElse {
                    result = result.copy(sourceDataFailed = result.sourceDataFailed + 1)
                    return@forEachIndexed
                }
                val settings = jsonObjectEntries(parsed.optJSONObject("settings"))
                val data = buildMap {
                    val keys = parsed.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key == "settings") continue
                        put(key, parsed.opt(key))
                    }
                }
                val hadAccount = repo.storage.loadData(source.key, "account") != null
                val wasLogged = repo.storage.isLogged(source.key)
                val settingsChanged = withContext(Dispatchers.IO) {
                    repo.storage.mergeSettings(source.key, settings, overwriteExisting = false)
                }
                val dataChanged = withContext(Dispatchers.IO) {
                    repo.storage.mergeData(source.key, data, overwriteExisting = false)
                }
                result = if (settingsChanged + dataChanged > 0 || !hadAccount && parsed.has("account")) {
                    result.copy(sourceDataImported = result.sourceDataImported + 1)
                } else {
                    result.copy(sourceDataSkipped = result.sourceDataSkipped + 1)
                }

                if (!hadAccount && !wasLogged) {
                    when (val account = parsed.opt("account")) {
                        is JSONArray -> {
                            val username = account.optString(0, "")
                            val password = account.optString(1, "")
                            if (username.isNotBlank() && password.isNotBlank() && source.hasPasswordLogin) {
                                val login = runCatching { repo.loginWithPassword(source.key, username, password) }
                                result = if (login.isSuccess) {
                                    result.copy(loginValidated = result.loginValidated + 1)
                                } else {
                                    result.copy(loginFailed = result.loginFailed + 1)
                                }
                            }
                        }
                        is String -> {
                            if (account.isNotBlank()) {
                                val label = when {
                                    source.hasCookieLogin -> "Cookie"
                                    source.hasWebviewLogin -> "WebView"
                                    else -> "已导入"
                                }
                                withContext(Dispatchers.IO) { repo.storage.setLogged(source.key, true, label) }
                            }
                        }
                    }
                }
                repo.refreshSourceAuthState(source.key)
            }
        }

        val knownBooks = existingBooks
            .filter { it.remoteComicMeta != null }
            .associateByTo(linkedMapOf()) {
                "${it.remoteComicMeta!!.sourceKey}\u0000${it.remoteComicMeta!!.comicId}"
            }

        if (options.importFavorites) {
            if (session.folderNames.isNotEmpty()) {
                withContext(Dispatchers.IO) { onEnsureShelves(session.folderNames) }
            }
            val sourceByHash = buildMap {
                session.sources.forEach { staged ->
                    staged.sourceKey?.let { putIfAbsent(VeneraDartStringHash.hash(it), it) }
                }
                repo.sources.value.forEach { putIfAbsent(VeneraDartStringHash.hash(it.key), it.key) }
            }
            val total = session.favoriteComics.size
            session.favoriteComics.forEachIndexed { index, comic ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    VeneraImportProgress(
                        stage = VeneraImportStage.Favorites,
                        current = index + 1,
                        total = total,
                        message = "正在导入收藏 ${index + 1}/$total",
                    ),
                )
                if (comic.type == 0) {
                    result = result.copy(favoritesSkipped = result.favoritesSkipped + 1)
                    return@forEachIndexed
                }
                val sourceKey = sourceByHash[comic.type]
                val source = sourceKey?.let { key -> repo.sources.value.firstOrNull { it.key == key } }
                if (source == null) {
                    result = result.copy(favoritesSkipped = result.favoritesSkipped + 1)
                    return@forEachIndexed
                }
                val bookKey = "${source.key}\u0000${comic.id}"
                val existing = knownBooks[bookKey]
                if (existing != null) {
                    val mergedShelves = existing.allCustomShelfNames + comic.folders
                    if (mergedShelves.size != existing.allCustomShelfNames.size) {
                        withContext(Dispatchers.IO) { onUpdateBookShelves(existing.id, mergedShelves) }
                        knownBooks[bookKey] = existing.copy(
                            shelfName = mergedShelves.firstOrNull(),
                            extraShelfNames = mergedShelves.drop(1),
                        )
                    }
                    result = result.copy(favoritesExisting = result.favoritesExisting + 1)
                    return@forEachIndexed
                }

                val networkDetails = try {
                    withTimeout(DETAILS_TIMEOUT_MS) { repo.loadComicDetails(source.key, comic.id) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                val details = networkDetails?.copy(
                    title = networkDetails.title.ifBlank { comic.title },
                    subtitle = networkDetails.subtitle.ifBlank { comic.author },
                    cover = networkDetails.cover.ifBlank { comic.coverPath },
                    tags = if (networkDetails.tags.isEmpty() && comic.tags.isNotEmpty()) {
                        mapOf("标签" to comic.tags)
                    } else {
                        networkDetails.tags
                    },
                ) ?: VeneraComicDetails(
                    sourceKey = source.key,
                    sourceName = source.name,
                    id = comic.id,
                    title = comic.title.ifBlank { "未命名漫画" },
                    subtitle = comic.author,
                    cover = comic.coverPath,
                    tags = if (comic.tags.isEmpty()) emptyMap() else mapOf("标签" to comic.tags),
                )
                val upserted = runCatching {
                    onUpsertComic(details, comic.folders.toSet())
                }
                if (upserted.isSuccess) {
                    knownBooks[bookKey] = upserted.getOrThrow()
                    result = result.copy(
                        favoritesImported = result.favoritesImported + 1,
                        favoritesFallback = result.favoritesFallback + if (networkDetails == null) 1 else 0,
                    )
                } else {
                    result = result.copy(favoritesFailed = result.favoritesFailed + 1)
                }
            }
        }

        if (options.importHistory && session.historyEntries.isNotEmpty()) {
            val sourceByHash = buildMap {
                session.sources.forEach { staged ->
                    staged.sourceKey?.let { putIfAbsent(VeneraDartStringHash.hash(it), it) }
                }
                repo.sources.value.forEach { putIfAbsent(VeneraDartStringHash.hash(it.key), it.key) }
            }
            val sortedHistory = session.historyEntries.sortedByDescending { it.timeMillis }
            val totalHist = sortedHistory.size
            sortedHistory.forEachIndexed { index, entry ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    VeneraImportProgress(
                        stage = VeneraImportStage.History,
                        current = index + 1,
                        total = totalHist,
                        message = "正在同步阅读历史与进度 ${index + 1}/$totalHist",
                    ),
                )
                if (entry.id.isBlank() || entry.type == 0) {
                    result = result.copy(historySkipped = result.historySkipped + 1)
                    return@forEachIndexed
                }
                val sourceKey = sourceByHash[entry.type]
                val source = sourceKey?.let { key -> repo.sources.value.firstOrNull { it.key == key } }
                if (source == null) {
                    result = result.copy(historySkipped = result.historySkipped + 1)
                    return@forEachIndexed
                }
                val chIdx = (entry.ep - 1).coerceAtLeast(0)
                val pageIdx = (entry.page - 1).coerceAtLeast(0)
                val pageCount = entry.maxPage.coerceAtLeast(pageIdx + 1).coerceAtLeast(1)
                val lastReadMs = if (entry.timeMillis in 1L..9_999_999_999L) {
                    entry.timeMillis * 1000L
                } else if (entry.timeMillis > 0L) {
                    entry.timeMillis
                } else {
                    System.currentTimeMillis()
                }
                runCatching {
                    com.squartor.reader.ui.state.OnlineComicHistoryCache.saveProgress(
                        context = appContext,
                        sourceKey = source.key,
                        comicId = entry.id,
                        chapterIndex = chIdx,
                        page = pageIdx,
                    )
                }
                val bookKey = "${source.key}\u0000${entry.id}"
                val shelfBook = knownBooks[bookKey]
                if (shelfBook != null && onApplyHistoryProgress != null) {
                    runCatching {
                        onApplyHistoryProgress(shelfBook.id, chIdx, pageIdx, pageCount, lastReadMs)
                    }
                } else if (onRecordTransientHistory != null) {
                    runCatching {
                        onRecordTransientHistory(
                            source.key,
                            source.name,
                            entry.id,
                            entry.title.ifBlank { "未命名漫画" },
                            entry.subtitle,
                            entry.cover,
                            chIdx,
                            pageIdx,
                            pageCount,
                            lastReadMs,
                        )
                    }
                }
                result = result.copy(historyImported = result.historyImported + 1)
            }
        }

        onProgress(
            VeneraImportProgress(
                stage = VeneraImportStage.Finished,
                current = 1,
                total = 1,
                message = "导入完成",
            ),
        )
        return result
    }

    private data class StagedArchive(
        val sources: List<StagedVeneraSource>,
        val sourceData: List<StagedVeneraSourceData>,
        val favoriteDb: File?,
        val cookieDb: File?,
        val historyDb: File?,
        val hasAppData: Boolean,
    )

    private fun stageArchive(uri: Uri, stagingDir: File): StagedArchive {
        val archiveCopy = File(stagingDir, "archive.venera")
        val reader = try {
            SafZipReader.open(appContext.contentResolver, uri)
        } catch (_: Throwable) {
            copyArchive(uri, archiveCopy)
            SafZipReader.open(archiveCopy)
        }
        try {
            val relevantEntries = reader.entries.mapNotNull { entry ->
                val normalized = normalizeEntryName(entry.name) ?: return@mapNotNull null
                when {
                    normalized.equals("local_favorite.db", ignoreCase = true) -> "favorite" to entry
                    normalized.equals("cookie.db", ignoreCase = true) -> "cookie" to entry
                    normalized.equals("history.db", ignoreCase = true) -> "history" to entry
                    normalized.equals("appdata.json", ignoreCase = true) -> "appdata" to entry
                    normalized.startsWith("comic_source/", ignoreCase = true) -> {
                        val name = normalized.substringAfter('/')
                        if (name.contains('/')) return@mapNotNull null
                        when {
                            name.endsWith(".js", ignoreCase = true) -> "source" to entry
                            name.endsWith(".data", ignoreCase = true) -> "sourceData" to entry
                            else -> null
                        }
                    }
                    else -> null
                }
            }
            var totalSize = 0L
            relevantEntries.forEach { (kind, entry) ->
                val maxEntrySize = when (kind) {
                    "favorite", "cookie", "history" -> MAX_DATABASE_BYTES
                    "source", "sourceData" -> MAX_SOURCE_BYTES
                    else -> MAX_APP_DATA_BYTES
                }
                val size = entry.uncompressedSize
                if (size < 0L || size > maxEntrySize) {
                    throw IOException("备份条目过大：${entry.name}")
                }
                totalSize = runCatching { Math.addExact(totalSize, size) }.getOrElse {
                    throw IOException("备份内容过大")
                }
                if (totalSize > MAX_TOTAL_BYTES) throw IOException("备份内容过大")
            }

            var favoriteDb: File? = null
            var cookieDb: File? = null
            var historyDb: File? = null
            var hasAppData = false
            val sources = mutableListOf<StagedVeneraSource>()
            val sourceData = mutableListOf<StagedVeneraSourceData>()
            val seenNames = HashSet<String>()
            relevantEntries.forEach { (kind, entry) ->
                val normalized = normalizeEntryName(entry.name) ?: return@forEach
                if (!seenNames.add("${kind.lowercase()}::${normalized.lowercase()}")) return@forEach
                val bytes = reader.readEntryBytes(entry)
                when (kind) {
                    "favorite" -> favoriteDb = writeStagedFile(stagingDir, "local_favorite.db", bytes)
                    "cookie" -> cookieDb = writeStagedFile(stagingDir, "cookie.db", bytes)
                    "history" -> historyDb = writeStagedFile(stagingDir, "history.db", bytes)
                    "appdata" -> hasAppData = true
                    "source" -> {
                        val originalName = normalized.substringAfter('/')
                        val file = writeStagedFile(stagingDir, "source_${sources.size}.js", bytes)
                        val key = extractVeneraSourceKey(String(bytes, Charsets.UTF_8))
                        sources += StagedVeneraSource(originalName, file, key)
                    }
                    "sourceData" -> {
                        val originalName = normalized.substringAfter('/')
                        val key = originalName.dropLast(".data".length)
                        if (key.isNotBlank()) {
                            val file = writeStagedFile(stagingDir, "source_data_${sourceData.size}.json", bytes)
                            sourceData += StagedVeneraSourceData(originalName, file, key)
                        }
                    }
                }
            }
            return StagedArchive(sources, sourceData, favoriteDb, cookieDb, historyDb, hasAppData)
        } finally {
            reader.close()
            archiveCopy.delete()
        }
    }

    private fun copyArchive(uri: Uri, destination: File) {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IOException("无法读取所选备份")
        input.use { source ->
            FileOutputStream(destination).use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_ARCHIVE_BYTES) throw IOException("备份文件过大")
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    private fun normalizeEntryName(raw: String): String? {
        val normalized = raw.replace('\\', '/').trim()
        if (normalized.isEmpty() || normalized.startsWith('/')) return null
        if (normalized.split('/').any { it == ".." }) return null
        return normalized
    }

    private fun writeStagedFile(stagingDir: File, name: String, bytes: ByteArray): File =
        File(stagingDir, name).apply { writeBytes(bytes) }

    private data class FavoriteReadResult(
        val folderNames: List<String> = emptyList(),
        val comics: List<VeneraFavoriteComic> = emptyList(),
    )

    private fun readFavorites(file: File): FavoriteReadResult {
        val db = openReadOnly(file)
        try {
            val tableNames = queryTableNames(db)
            val folderOrder = if (tableNames.any { it.equals("folder_order", ignoreCase = true) }) {
                db.rawQuery("SELECT folder_name, order_value FROM folder_order", null).use { cursor ->
                    buildMap {
                        while (cursor.moveToNext()) {
                            val name = cursor.getStringOrNull("folder_name") ?: continue
                            put(name, cursor.getLongOrDefault("order_value", Long.MAX_VALUE))
                        }
                    }
                }
            } else {
                emptyMap()
            }
            val folderCandidates = tableNames
                .filterNot { it.startsWith("sqlite_", ignoreCase = true) }
                .filterNot { it.equals("folder_order", ignoreCase = true) }
                .filterNot { it.equals("folder_sync", ignoreCase = true) }
                .filter { table ->
                    val columns = tableColumns(db, table)
                    columns.containsAll(setOf("id", "type", "name"))
                }
            val originalOrder = folderCandidates.withIndex().associate { it.value to it.index }
            val folderNames = folderCandidates
                .sortedWith(
                    compareBy<String> { folderOrder[it] ?: 0L }
                        .thenBy { originalOrder[it] ?: Int.MAX_VALUE },
                )

            var totalRows = 0L
            folderNames.forEach { folder ->
                totalRows += queryCount(db, folder)
                if (totalRows > MAX_FAVORITES) throw IOException("备份收藏数量过大")
            }
            val grouped = linkedMapOf<String, VeneraFavoriteComic>()
            folderNames.forEach { folder ->
                val columns = tableColumns(db, folder)
                val orderClause = if ("display_order" in columns) " ORDER BY display_order" else ""
                db.rawQuery("SELECT * FROM ${quoteIdentifier(folder)}$orderClause", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getStringOrNull("id")?.trim().orEmpty()
                        if (id.isEmpty()) continue
                        val type = cursor.getLongOrDefault("type", 0L).toInt()
                        val key = "$type\u0000$id"
                        val tags = cursor.getStringOrNull("tags")
                            ?.split(',')
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            .orEmpty()
                        val current = grouped[key]
                        if (current == null) {
                            grouped[key] = VeneraFavoriteComic(
                                id = id,
                                title = cursor.getStringOrNull("name").orEmpty(),
                                author = cursor.getStringOrNull("author").orEmpty(),
                                type = type,
                                tags = tags,
                                coverPath = cursor.getStringOrNull("cover_path").orEmpty(),
                                favoriteTime = cursor.getStringOrNull("time").orEmpty(),
                                folders = linkedSetOf(folder),
                            )
                        } else {
                            current.folders += folder
                            grouped[key] = current.copy(
                                title = current.title.ifBlank { cursor.getStringOrNull("name").orEmpty() },
                                author = current.author.ifBlank { cursor.getStringOrNull("author").orEmpty() },
                                tags = if (current.tags.isEmpty()) tags else current.tags,
                                coverPath = current.coverPath.ifBlank { cursor.getStringOrNull("cover_path").orEmpty() },
                                favoriteTime = current.favoriteTime.ifBlank { cursor.getStringOrNull("time").orEmpty() },
                            )
                        }
                    }
                }
            }
            return FavoriteReadResult(folderNames, grouped.values.toList())
        } finally {
            db.close()
        }
    }

    private fun readCookies(file: File): List<VeneraCookie> {
        val db = openReadOnly(file)
        try {
            if (!queryTableNames(db).any { it.equals("cookies", ignoreCase = true) }) return emptyList()
            if (queryCount(db, "cookies") > MAX_COOKIES) throw IOException("备份 Cookie 数量过大")
            val columns = tableColumns(db, "cookies")
            return db.rawQuery("SELECT * FROM cookies", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val name = cursor.getStringOrNull("name").orEmpty()
                        val domain = cursor.getStringOrNull("domain").orEmpty()
                        if (name.isBlank() || domain.isBlank()) continue
                        add(
                            VeneraCookie(
                                name = name,
                                value = cursor.getStringOrNull("value").orEmpty(),
                                domain = domain,
                                path = if ("path" in columns) cursor.getStringOrNull("path") ?: "/" else "/",
                                expiresAtMillis = if ("expires" in columns) {
                                    cursor.getLongOrNull("expires")
                                } else {
                                    null
                                },
                                secure = "secure" in columns && cursor.getLongOrDefault("secure", 0L) != 0L,
                                httpOnly = "httpOnly" in columns && cursor.getLongOrDefault("httpOnly", 0L) != 0L,
                                hostOnly = !domain.trim().startsWith("."),
                            ),
                        )
                    }
                }
            }
        } finally {
            db.close()
        }
    }

    private fun readHistoryEntries(file: File): List<VeneraHistoryEntry> {
        val db = openReadOnly(file)
        try {
            if (!queryTableNames(db).any { it.equals("history", ignoreCase = true) }) return emptyList()
            val columns = tableColumns(db, "history")
            if ("id" !in columns) return emptyList()
            val selectCols = buildList {
                add("id")
                if ("type" in columns) add("type")
                if ("title" in columns) add("title")
                if ("subtitle" in columns) add("subtitle")
                if ("cover" in columns) add("cover")
                if ("time" in columns) add("time")
                if ("ep" in columns) add("ep")
                if ("page" in columns) add("page")
                if ("max_page" in columns) add("max_page")
            }.joinToString(", ") { quoteIdentifier(it) }
            val orderBy = if ("time" in columns) " ORDER BY \"time\" DESC" else ""
            return buildList {
                db.rawQuery("SELECT $selectCols FROM \"history\"$orderBy LIMIT $MAX_FAVORITES", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getStringOrNull("id")?.trim().orEmpty()
                        if (id.isEmpty()) continue
                        add(
                            VeneraHistoryEntry(
                                id = id,
                                type = if ("type" in columns) cursor.getLongOrDefault("type", 0L).toInt() else 0,
                                title = if ("title" in columns) cursor.getStringOrNull("title").orEmpty() else "",
                                subtitle = if ("subtitle" in columns) cursor.getStringOrNull("subtitle").orEmpty() else "",
                                cover = if ("cover" in columns) cursor.getStringOrNull("cover").orEmpty() else "",
                                timeMillis = if ("time" in columns) cursor.getLongOrDefault("time", 0L) else 0L,
                                ep = if ("ep" in columns) cursor.getLongOrDefault("ep", 1L).toInt() else 1,
                                page = if ("page" in columns) cursor.getLongOrDefault("page", 1L).toInt() else 1,
                                maxPage = if ("max_page" in columns) cursor.getLongOrDefault("max_page", 1L).toInt() else 1,
                            ),
                        )
                    }
                }
            }
        } finally {
            db.close()
        }
    }

    private fun openReadOnly(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        )

    private fun queryTableNames(db: SQLiteDatabase): List<String> =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    cursor.getStringOrNull("name")?.let(::add)
                }
            }
        }

    private fun tableColumns(db: SQLiteDatabase, table: String): Set<String> =
        db.rawQuery("PRAGMA table_info(${quoteIdentifier(table)})", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) {
                    cursor.getStringOrNull("name")?.let(::add)
                }
            }
        }

    private fun queryCount(db: SQLiteDatabase, table: String): Long =
        db.rawQuery("SELECT COUNT(*) FROM ${quoteIdentifier(table)}", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }

    private fun quoteIdentifier(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private fun jsonObjectEntries(obj: JSONObject?): Map<String, Any?> {
        if (obj == null) return emptyMap()
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, obj.opt(key))
            }
        }
    }

    private fun Cursor.getStringOrNull(column: String): String? {
        val index = getColumnIndex(column)
        return if (index < 0 || isNull(index)) null else getString(index)
    }

    private fun Cursor.getLongOrNull(column: String): Long? {
        val index = getColumnIndex(column)
        return if (index < 0 || isNull(index)) null else getLong(index)
    }

    private fun Cursor.getLongOrDefault(column: String, defaultValue: Long): Long =
        getLongOrNull(column) ?: defaultValue

    companion object {
        private const val MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L
        private const val MAX_TOTAL_BYTES = 512L * 1024L * 1024L
        private const val MAX_DATABASE_BYTES = 256L * 1024L * 1024L
        private const val MAX_SOURCE_BYTES = 16L * 1024L * 1024L
        private const val MAX_APP_DATA_BYTES = 8L * 1024L * 1024L
        private const val MAX_FAVORITES = 100_000L
        private const val MAX_COOKIES = 50_000L
        private const val DETAILS_TIMEOUT_MS = 20_000L
    }
}
