package com.squartor.reader.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import java.io.File
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicLong
import org.json.JSONObject

data class StorageMigrationResult(
    val updatedBooks: List<BookEntry>,
    val booksChanged: Boolean,
    val reclaimedBytes: Long,
    val oldCoversToDelete: List<File> = emptyList(),
)

data class ReclaimManagedCopiesResult(
    val updatedBooks: List<BookEntry>,
    val reclaimedBookCount: Int,
    val reclaimedBytes: Long,
    val localCopiesToDelete: List<File> = emptyList(),
)

data class RelinkSafTreeResult(
    val updatedBooks: List<BookEntry>,
    val matchedCount: Int,
    val unmatchedCount: Int,
    val totalManagedTargets: Int,
    val reclaimedBytes: Long,
    val localCopiesToDelete: List<File> = emptyList(),
)

data class AutoReleaseManagedResult(
    val updatedBooks: List<BookEntry>,
    val relinkedCount: Int,
    val movedToPublicCount: Int,
    val unmatchedCount: Int,
    val totalManagedTargets: Int,
    val reclaimedBytes: Long,
    val localCopiesToDelete: List<File> = emptyList(),
    val publicFolderLabel: String = "Documents/SQuartor",
)

data class CloudSyncMergeResult(
    val shelves: List<String>,
    val shelvesChanged: Boolean,
    val books: List<BookEntry>,
    val booksChanged: Boolean,
    val readingStats: Map<String, Map<String, Int>>,
    val readingStatsChanged: Boolean,
    val style: ReadingStyle? = null,
    val styleChanged: Boolean = false,
    val styleUpdatedAtMillis: Long = 0L,
    val styleFieldTimestamps: Map<String, Long> = emptyMap(),
    val ttsSettings: TtsSettings? = null,
    val ttsSettingsChanged: Boolean = false,
    val ttsSettingsUpdatedAtMillis: Long = 0L,
    val recentTransientBooks: List<BookEntry>? = null,
    val recentTransientBooksChanged: Boolean = false,
    val onlineBrowsePrefs: JSONObject? = null,
    val shouldApplyOnlineBrowsePrefs: Boolean = true,
    val remotePayloadUpdatedAtMillis: Long = 0L,
    val comicUpdatesSeenWatermarks: JSONObject? = null,
    val renderPerfLabPrefs: JSONObject? = null,
    val veneraSourcesSnapshot: JSONObject? = null,
    val legadoSourcesSnapshot: JSONObject? = null,
    val unmatchedRemoteLocalBooks: List<JSONObject> = emptyList(),
    val addedOnlineBookIds: Set<String> = emptySet(),
    val addedCloudOnlyBookIds: Set<String> = emptySet(),
    val deletedBookTombstones: Map<String, Long> = emptyMap(),
    val deletedBookTombstonesChanged: Boolean = false,
    val recentRemovedTombstones: Map<String, Long> = emptyMap(),
    val recentRemovedTombstonesChanged: Boolean = false,
    val recentHiddenBookIds: Set<String>? = null,
    val recentHiddenBookIdsChanged: Boolean = false,
    val recentHiddenBeforeMillis: Long = 0L,
    val recentHiddenBeforeMillisChanged: Boolean = false,
    val updatedCustomCoverBookIds: Set<String> = emptySet(),
    val fonts: List<ImportedFont>? = null,
    val fontsChanged: Boolean = false,
    val deletedLocalFonts: List<ImportedFont> = emptyList(),
    val remoteFontsToHydrate: List<CloudSyncedFontMeta> = emptyList(),
    val deletedFontTombstones: Map<String, Long> = emptyMap(),
    val deletedFontTombstonesChanged: Boolean = false,
    val deletedBookmarkTombstones: Map<String, Long> = emptyMap(),
    val deletedBookmarkTombstonesChanged: Boolean = false,
    val shouldApplyRemoteAppFont: Boolean = false,
    val pendingRemoteAppFontCloudKey: String? = null,
    val pendingRemoteAppFontName: String? = null,
    val shouldApplyRemoteReaderFont: Boolean = false,
    val pendingRemoteReaderFontCloudKey: String? = null,
    val pendingRemoteReaderFontName: String? = null,
)

data class CloudBackfillResult(
    val books: List<BookEntry>,
    val matchedCount: Int,
    val readingStats: Map<String, Map<String, Int>>,
    val readingStatsChanged: Boolean,
    val discoveredShelves: List<String>,
)

class BookRepository(internal val context: Context) {

    init {
        AppContentResolverHolder.init(context)
    }

    internal val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val rootDir: File
        get() {
            val flutterAppDir = File(context.dataDir, "app_flutter")
            val flutterSquartorDir = File(flutterAppDir, "squartor")
            if (flutterSquartorDir.exists() || flutterAppDir.exists()) {
                flutterSquartorDir.mkdirs()
                return flutterSquartorDir
            }
            return File(context.filesDir, "squartor").apply { mkdirs() }
        }

    val booksRootDir: File
        get() = File(rootDir, "books").apply { mkdirs() }

    val fontsRootDir: File
        get() = File(rootDir, "fonts").apply { mkdirs() }

    val statsRootDir: File
        get() = File(rootDir, "stats").apply { mkdirs() }

    internal val sessionLogLock = Any()

    fun prefsSnapshot(): Map<String, *> = prefs.all

    fun loadBooks(): List<BookEntry> = repairBookPathsIfNeeded(loadBooksFast())

    fun loadBooksFast(snapshot: Map<String, *>? = null): List<BookEntry> =
        loadBooksWithStatus(snapshot).first

    fun loadBooksWithStatus(snapshot: Map<String, *>? = null): Pair<List<BookEntry>, Boolean> =
        BookRepositoryPersistence.loadBooksWithStatus(this, snapshot)

    fun saveBooks(books: List<BookEntry>) =
        BookRepositoryPersistence.saveBooks(this, books)

    fun saveBooksSync(books: List<BookEntry>): Boolean =
        BookRepositoryPersistence.saveBooksSync(this, books)

    fun loadStyle(snapshot: Map<String, *>? = null): ReadingStyle =
        BookRepositoryPersistence.loadStyle(this, snapshot)

    fun saveStyle(
        style: ReadingStyle,
        updatedAtMillis: Long = System.currentTimeMillis(),
        touchTimestamp: Boolean = true,
        fieldTimestampsOverride: Map<String, Long>? = null,
    ) = BookRepositoryPersistence.saveStyle(this, style, updatedAtMillis, touchTimestamp, fieldTimestampsOverride)

    fun hasSavedStyle(): Boolean =
        BookRepositoryPersistence.hasSavedStyle(this)

    fun loadStyleUpdatedAtMillis(): Long =
        BookRepositoryPersistence.loadStyleUpdatedAtMillis(this)

    fun saveStyleUpdatedAtMillis(timestampMillis: Long) =
        BookRepositoryPersistence.saveStyleUpdatedAtMillis(this, timestampMillis)

    fun loadStyleFieldTimestamps(): Map<String, Long> =
        BookRepositoryPersistence.loadStyleFieldTimestamps(this)

    fun saveStyleFieldTimestamps(timestamps: Map<String, Long>) =
        BookRepositoryPersistence.saveStyleFieldTimestamps(this, timestamps)

    fun loadFonts(snapshot: Map<String, *>? = null): List<ImportedFont> =
        BookRepositoryPersistence.loadFonts(this, snapshot)

    fun saveFonts(fonts: List<ImportedFont>) =
        BookRepositoryPersistence.saveFonts(this, fonts)

    fun loadReadingStats(snapshot: Map<String, *>? = null): Map<String, Map<String, Int>> =
        BookRepositoryPersistence.loadReadingStats(this, snapshot)

    fun saveReadingStats(stats: Map<String, Map<String, Int>>, synchronous: Boolean = false) =
        BookRepositoryPersistence.saveReadingStats(this, stats, synchronous)

    fun appendReadingSession(session: ReadingSession) =
        BookRepositoryPersistence.appendReadingSession(this, session)

    fun loadReadingSessions(yearMonths: Set<YearMonth>? = null): List<ReadingSession> =
        BookRepositoryPersistence.loadReadingSessions(this, yearMonths)

    fun loadShelves(snapshot: Map<String, *>? = null): List<String> =
        BookRepositoryPersistence.loadShelves(this, snapshot)

    fun saveShelves(shelves: List<String>) =
        BookRepositoryPersistence.saveShelves(this, shelves)

    fun loadCloudSyncSettings(snapshot: Map<String, *>? = null): CloudSyncSettings =
        BookRepositoryPersistence.loadCloudSyncSettings(this, snapshot)

    fun saveCloudSyncSettings(settings: CloudSyncSettings) =
        BookRepositoryPersistence.saveCloudSyncSettings(this, settings)

    fun loadTtsSettings(snapshot: Map<String, *>? = null): TtsSettings =
        BookRepositoryPersistence.loadTtsSettings(this, snapshot)

    fun saveTtsSettings(
        settings: TtsSettings,
        updatedAtMillis: Long = System.currentTimeMillis(),
        touchTimestamp: Boolean = true,
    ) = BookRepositoryPersistence.saveTtsSettings(this, settings, updatedAtMillis, touchTimestamp)

    fun hasSavedTtsSettings(): Boolean =
        BookRepositoryPersistence.hasSavedTtsSettings(this)

    fun loadTtsUpdatedAtMillis(): Long =
        BookRepositoryPersistence.loadTtsUpdatedAtMillis(this)

    fun saveTtsUpdatedAtMillis(timestampMillis: Long) =
        BookRepositoryPersistence.saveTtsUpdatedAtMillis(this, timestampMillis)

    fun isTransientPickerCacheFile(file: File): Boolean =
        BookRepositoryImportAndStorage.isTransientPickerCacheFile(this, file)

    fun importBookFile(
        file: File,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry? = BookRepositoryImportAndStorage.importBookFile(
        repo = this,
        file = file,
        storageMode = storageMode,
        sourceUri = sourceUri,
    )

    fun importBookFile(
        filePath: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry? = importBookFile(File(filePath), storageMode = storageMode, sourceUri = sourceUri)

    /**
     * Zero-copy SAF `content://` URI import.
     * When [storageMode] is [BookStorageMode.LINKED_URI], imports directly from [uri] via
     * `SafZipReader` / `ContentResolver.openFileDescriptor`, writing only lightweight cover &
     * metadata (0 bytes of `book.epub` / `book.txt` copied to app storage).
     */
    fun importBookFromUri(
        uri: Uri,
        displayName: String = "",
        storageMode: BookStorageMode = BookStorageMode.LINKED_URI,
    ): BookEntry? = BookRepositoryImportAndStorage.importBookFromUri(
        repo = this,
        uri = uri,
        displayName = displayName,
        storageMode = storageMode,
    )

    fun importBookSource(
        sourcePathOrUri: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
        displayName: String? = null,
    ): BookEntry? = BookRepositoryImportAndStorage.importBookSource(
        repo = this,
        sourcePathOrUri = sourcePathOrUri,
        storageMode = storageMode,
        sourceUri = sourceUri,
        displayName = displayName,
    )

    fun saveCustomCover(bookDir: String, coverFile: File): String? =
        BookRepositoryImportAndStorage.saveCustomCover(this, bookDir, coverFile)

    fun saveCustomCover(book: BookEntry, coverFile: File): String? =
        saveCustomCover(book.bookDir, coverFile)

    fun importFontFile(file: File): ImportedFont? =
        BookRepositoryImportAndStorage.importFontFile(this, file)

    fun deleteFontFile(font: ImportedFont) =
        BookRepositoryImportAndStorage.deleteFontFile(font)

    fun evictLocalBookFilesKeepingCover(book: BookEntry): Boolean =
        BookRepositoryImportAndStorage.evictLocalBookFilesKeepingCover(this, book)

    fun deleteBookFiles(book: BookEntry) =
        BookRepositoryImportAndStorage.deleteBookFiles(this, book)

    fun countManagedCopiesOnDisk(books: List<BookEntry>? = null): Pair<Int, Long> =
        BookRepositoryImportAndStorage.countManagedCopiesOnDisk(this, books)

    fun calculateStorageStats(books: List<BookEntry>? = null): StorageStats =
        BookRepositoryImportAndStorage.calculateStorageStats(this, books)

    fun loadCachedStorageStats(snapshot: Map<String, *>? = null): StorageStats? =
        BookRepositoryImportAndStorage.loadCachedStorageStats(this, snapshot)

    fun clearCache(
        validBooks: List<BookEntry>? = null,
        allowOrphanCleanup: Boolean = true,
        preservePickerCaches: Boolean = false,
    ) = BookRepositoryImportAndStorage.clearCache(
        repo = this,
        validBooks = validBooks,
        allowOrphanCleanup = allowOrphanCleanup,
        preservePickerCaches = preservePickerCaches,
    )

    fun cleanupTransientPickerCaches(maxAgeMillis: Long = 10 * 60 * 1000L) =
        BookRepositoryImportAndStorage.cleanupTransientPickerCaches(this, maxAgeMillis)

    fun finalizeStorageMigrationV2(oldCoversToDelete: List<File>) =
        BookRepositoryImportAndStorage.finalizeStorageMigrationV2(this, oldCoversToDelete)

    fun runStorageMigrationV2IfNeeded(
        books: List<BookEntry>,
        commitInPlace: Boolean = true,
    ): StorageMigrationResult = BookRepositoryImportAndStorage.runStorageMigrationV2IfNeeded(
        repo = this,
        books = books,
        commitInPlace = commitInPlace,
    )

    fun commitReclaimedCopiesAndDeleteFiles(
        booksToSave: List<BookEntry>,
        localCopiesToDelete: List<File>,
    ): Boolean = BookRepositoryImportAndStorage.commitReclaimedCopiesAndDeleteFiles(
        repo = this,
        booksToSave = booksToSave,
        localCopiesToDelete = localCopiesToDelete,
    )

    fun reclaimRedundantManagedCopies(
        books: List<BookEntry>,
        commitInPlace: Boolean = true,
    ): ReclaimManagedCopiesResult = BookRepositoryImportAndStorage.reclaimRedundantManagedCopies(
        repo = this,
        books = books,
        commitInPlace = commitInPlace,
    )

    /**
     * Walks a user-selected SAF directory tree ([treeUri] with persisted read permission),
     * matches candidate `.epub` / `.txt` files against internal `MANAGED_COPY` books by exact
     * file size first and then full SHA-256 verification + direct readability check, and returns
     * updated `LINKED_URI` [BookEntry] records plus local copies to delete ONLY AFTER synchronous
     * index persistence succeeds.
     */
    fun relinkManagedCopiesFromSafTree(
        books: List<BookEntry>,
        treeUri: Uri,
        onProgress: (String) -> Unit = {},
    ): RelinkSafTreeResult = BookRepositoryImportAndStorage.relinkManagedCopiesFromSafTree(
        repo = this,
        books = books,
        treeUri = treeUri,
        onProgress = onProgress,
    )

    /**
     * Moon+ Reader / ReadEra style one-tap automatic release using All Files Access:
     * 1) Scans external storage to link existing original files in place (zero file moving);
     * 2) Moves any remaining copies whose originals cannot be found (e.g. QQ/WeChat opens)
     *    into `Documents/SQuartor/` and links them directly, preserving all progress & notes.
     */
    fun autoReleaseManagedCopiesAllFiles(
        books: List<BookEntry>,
        searchRoot: File = android.os.Environment.getExternalStorageDirectory(),
        publicOutputDir: File = File(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS),
            "SQuartor",
        ),
        onProgress: (String) -> Unit = {},
    ): AutoReleaseManagedResult = BookRepositoryImportAndStorage.autoReleaseManagedCopiesAllFiles(
        repo = this,
        books = books,
        searchRoot = searchRoot,
        publicOutputDir = publicOutputDir,
        onProgress = onProgress,
    )

    fun relinkBookToSafUri(
        book: BookEntry,
        safUri: String,
        fileSizeBytes: Long,
        sourceSha256: String? = book.sourceSha256,
    ): BookEntry = BookRepositoryImportAndStorage.relinkBookToSafUri(
        book = book,
        safUri = safUri,
        fileSizeBytes = fileSizeBytes,
        sourceSha256 = sourceSha256,
    )

    fun relinkBookToExternalFile(
        book: BookEntry,
        externalFile: File,
        fileSizeBytes: Long = externalFile.length().coerceAtLeast(0L),
        sourceSha256: String? = book.sourceSha256,
    ): BookEntry = BookRepositoryImportAndStorage.relinkBookToExternalFile(
        book = book,
        externalFile = externalFile,
        fileSizeBytes = fileSizeBytes,
        sourceSha256 = sourceSha256,
    )

    fun isBookSourceAccessible(book: BookEntry): Boolean =
        BookRepositoryImportAndStorage.isBookSourceAccessible(this, book)

    fun computeBookSourceSha256(book: BookEntry): String? =
        BookRepositoryImportAndStorage.computeBookSourceSha256(this, book)

    fun locateMovedBookSource(
        book: BookEntry,
        searchRoot: File? = null,
    ): BookEntry? = BookRepositoryImportAndStorage.locateMovedBookSource(
        repo = this,
        book = book,
        searchRoot = searchRoot,
    )

    fun relinkMovedBookToUri(
        book: BookEntry,
        uri: Uri,
        resolvedDirectFile: File? = null,
    ): BookEntry? = BookRepositoryImportAndStorage.relinkMovedBookToUri(
        repo = this,
        book = book,
        uri = uri,
        resolvedDirectFile = resolvedDirectFile,
    )

    fun hasShownAllFilesPrompt(): Boolean =
        runCatching { prefs.getBoolean(KEY_ALL_FILES_PROMPT_SHOWN, false) }.getOrDefault(false)

    fun markAllFilesPromptShown() {
        runCatching { prefs.edit().putBoolean(KEY_ALL_FILES_PROMPT_SHOWN, true).apply() }
    }

    fun savePendingLocateBookId(bookId: String?) {
        runCatching {
            val ed = prefs.edit()
            if (bookId.isNullOrBlank()) ed.remove(KEY_PENDING_LOCATE_BOOK_ID) else ed.putString(KEY_PENDING_LOCATE_BOOK_ID, bookId)
            ed.commit()
        }
    }

    fun consumePendingLocateBookId(): String? = runCatching {
        val id = prefs.getString(KEY_PENDING_LOCATE_BOOK_ID, null)?.takeIf { it.isNotBlank() }
        if (id != null) prefs.edit().remove(KEY_PENDING_LOCATE_BOOK_ID).commit()
        id
    }.getOrNull()

    fun savePendingAutoRelease(pending: Boolean) {
        runCatching {
            prefs.edit().putBoolean(KEY_PENDING_AUTO_RELEASE, pending).commit()
        }
    }

    fun consumePendingAutoRelease(): Boolean = runCatching {
        val pending = prefs.getBoolean(KEY_PENDING_AUTO_RELEASE, false)
        if (pending) prefs.edit().remove(KEY_PENDING_AUTO_RELEASE).commit()
        pending
    }.getOrDefault(false)

    fun uploadCloudSync(
        settings: CloudSyncSettings,
        books: List<BookEntry>,
        shelves: List<String>,
        readingStats: Map<String, Map<String, Int>>,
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
        ifMatchEtag: String? = null,
    ): String? {
        val payload = buildCloudSyncPayload(
            books = books,
            shelves = shelves,
            readingStats = readingStats,
            style = style,
            ttsSettings = ttsSettings,
            styleUpdatedAtMillis = styleUpdatedAtMillis,
            styleFieldTimestamps = styleFieldTimestamps,
            ttsSettingsUpdatedAtMillis = ttsSettingsUpdatedAtMillis,
            recentTransientBooks = recentTransientBooks,
            onlineBrowsePrefs = onlineBrowsePrefs,
            comicUpdatesSeenWatermarks = comicUpdatesSeenWatermarks,
            renderPerfLabPrefs = renderPerfLabPrefs,
            veneraSourcesSnapshot = veneraSourcesSnapshot,
            legadoSourcesSnapshot = legadoSourcesSnapshot,
            pendingRemoteLocalBooks = pendingRemoteLocalBooks,
            deletedBookTombstones = deletedBookTombstones,
            recentRemovedTombstones = recentRemovedTombstones,
            recentHiddenBeforeMillis = recentHiddenBeforeMillis,
            fonts = fonts,
            deletedFontTombstones = deletedFontTombstones,
            deletedBookmarkTombstones = deletedBookmarkTombstones,
        )
        return uploadCloudSync(settings, payload, ifMatchEtag = ifMatchEtag)
    }

    fun uploadCloudSync(settings: CloudSyncSettings = loadCloudSyncSettings()) {
        uploadCloudSync(
            settings = settings,
            books = loadBooks(),
            shelves = loadShelves(),
            readingStats = loadReadingStats(),
        )
    }

    fun uploadCloudSync(
        settings: CloudSyncSettings,
        payload: JSONObject,
        ifMatchEtag: String? = null,
    ): String? = BookRepositoryPersistence.uploadCloudSync(settings, payload, ifMatchEtag = ifMatchEtag)

    fun downloadCloudSyncWithEtag(settings: CloudSyncSettings = loadCloudSyncSettings()): CloudSyncDownloadResult =
        BookRepositoryPersistence.downloadCloudSyncWithEtag(settings)

    fun downloadCloudSync(settings: CloudSyncSettings = loadCloudSyncSettings()): JSONObject =
        BookRepositoryPersistence.downloadCloudSync(settings)

    fun testCloudSyncConnection(settings: CloudSyncSettings = loadCloudSyncSettings()): CloudConnectionTestResult =
        BookRepositoryPersistence.testCloudSyncConnection(settings)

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
    ): JSONObject = BookRepositoryPersistence.buildCloudSyncPayload(
        books = books,
        shelves = shelves,
        readingStats = readingStats,
        nowMillis = nowMillis,
        style = style,
        ttsSettings = ttsSettings,
        styleUpdatedAtMillis = styleUpdatedAtMillis,
        styleFieldTimestamps = styleFieldTimestamps,
        ttsSettingsUpdatedAtMillis = ttsSettingsUpdatedAtMillis,
        recentTransientBooks = recentTransientBooks,
        onlineBrowsePrefs = onlineBrowsePrefs,
        comicUpdatesSeenWatermarks = comicUpdatesSeenWatermarks,
        renderPerfLabPrefs = renderPerfLabPrefs,
        veneraSourcesSnapshot = veneraSourcesSnapshot,
        legadoSourcesSnapshot = legadoSourcesSnapshot,
        pendingRemoteLocalBooks = pendingRemoteLocalBooks,
        deletedBookTombstones = deletedBookTombstones,
        recentRemovedTombstones = recentRemovedTombstones,
        recentHiddenBeforeMillis = recentHiddenBeforeMillis,
        fonts = fonts,
        deletedFontTombstones = deletedFontTombstones,
        deletedBookmarkTombstones = deletedBookmarkTombstones,
    )

    fun mergeCloudSyncPayload(
        payload: JSONObject,
        localBooks: List<BookEntry>,
        localShelves: List<String>,
        localReadingStats: Map<String, Map<String, Int>>,
        localStyle: ReadingStyle? = null,
        localTtsSettings: TtsSettings? = null,
        localRecentTransientBooks: List<BookEntry> = emptyList(),
        booksRootDirForOnline: File? = runCatching { File(context.filesDir, "books") }.getOrNull(),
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
    ): CloudSyncMergeResult = BookRepositoryPersistence.mergeCloudSyncPayload(
        payload = payload,
        localBooks = localBooks,
        localShelves = localShelves,
        localReadingStats = localReadingStats,
        localStyle = localStyle,
        localTtsSettings = localTtsSettings,
        localRecentTransientBooks = localRecentTransientBooks,
        booksRootDirForOnline = booksRootDirForOnline,
        localStyleUpdatedAtMillis = localStyleUpdatedAtMillis,
        localStyleFieldTimestamps = localStyleFieldTimestamps,
        localTtsUpdatedAtMillis = localTtsUpdatedAtMillis,
        preferRemoteSettings = preferRemoteSettings,
        localDeletedBookTombstones = localDeletedBookTombstones,
        localRecentRemovedTombstones = localRecentRemovedTombstones,
        localRecentHiddenBookIds = localRecentHiddenBookIds,
        localRecentHiddenBeforeMillis = localRecentHiddenBeforeMillis,
        localFonts = localFonts,
        localDeletedFontTombstones = localDeletedFontTombstones,
        localDeletedBookmarkTombstones = localDeletedBookmarkTombstones,
    )

    fun loadDeletedBookTombstones(): Map<String, Long> =
        BookRepositoryPersistence.loadDeletedBookTombstones(this)

    fun saveDeletedBookTombstones(tombstones: Map<String, Long>) =
        BookRepositoryPersistence.saveDeletedBookTombstones(this, tombstones)

    fun recordDeletedBookTombstones(
        deletedBooks: List<BookEntry>,
        deletedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> = BookRepositoryPersistence.recordDeletedBookTombstones(
        repo = this,
        deletedBooks = deletedBooks,
        deletedAtMillis = deletedAtMillis,
    )

    fun clearDeletedBookTombstones(restoredBooks: List<BookEntry>) =
        BookRepositoryPersistence.clearDeletedBookTombstones(this, restoredBooks)

    fun loadDeletedFontTombstones(): Map<String, Long> =
        BookRepositoryPersistence.loadDeletedFontTombstones(this)

    fun saveDeletedFontTombstones(tombstones: Map<String, Long>) =
        BookRepositoryPersistence.saveDeletedFontTombstones(this, tombstones)

    fun recordDeletedFontTombstones(
        deletedFonts: List<ImportedFont>,
        deletedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> = BookRepositoryPersistence.recordDeletedFontTombstones(
        repo = this,
        deletedFonts = deletedFonts,
        deletedAtMillis = deletedAtMillis,
    )

    fun clearDeletedFontTombstones(restoredFonts: List<ImportedFont>) =
        BookRepositoryPersistence.clearDeletedFontTombstones(this, restoredFonts)

    fun loadDeletedBookmarkTombstones(): Map<String, Long> =
        BookRepositoryPersistence.loadDeletedBookmarkTombstones(this)

    fun saveDeletedBookmarkTombstones(tombstones: Map<String, Long>) =
        BookRepositoryPersistence.saveDeletedBookmarkTombstones(this, tombstones)

    fun recordDeletedBookmarkTombstones(
        deletedBookmarks: List<com.squartor.reader.model.BookBookmark>,
        deletedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> = BookRepositoryPersistence.recordDeletedBookmarkTombstones(
        repo = this,
        deletedBookmarks = deletedBookmarks,
        deletedAtMillis = deletedAtMillis,
    )

    fun clearDeletedBookmarkTombstones(bookmarkIds: Collection<String>) =
        BookRepositoryPersistence.clearDeletedBookmarkTombstones(this, bookmarkIds)

    fun loadRecentRemovedTombstones(): Map<String, Long> =
        BookRepositoryPersistence.loadRecentRemovedTombstones(this)

    fun saveRecentRemovedTombstones(tombstones: Map<String, Long>) =
        BookRepositoryPersistence.saveRecentRemovedTombstones(this, tombstones)

    fun recordRecentRemovedTombstones(
        removedBooks: List<BookEntry>,
        removedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, Long> = BookRepositoryPersistence.recordRecentRemovedTombstones(
        repo = this,
        removedBooks = removedBooks,
        removedAtMillis = removedAtMillis,
    )

    fun clearRecentRemovedTombstones(restoredBooks: List<BookEntry>) =
        BookRepositoryPersistence.clearRecentRemovedTombstones(this, restoredBooks)

    fun loadPendingCloudBooks(): List<JSONObject> =
        BookRepositoryPersistence.loadPendingCloudBooks(this)

    fun savePendingCloudBooks(entries: List<JSONObject>) =
        BookRepositoryPersistence.savePendingCloudBooks(this, entries)

    fun mergeAndSavePendingCloudBooks(incoming: List<JSONObject>): Int =
        BookRepositoryPersistence.mergeAndSavePendingCloudBooks(this, incoming)

    fun applyPendingCloudBackfill(
        importedBooks: List<BookEntry>,
        currentStats: Map<String, Map<String, Int>>,
    ): CloudBackfillResult = BookRepositoryPersistence.applyPendingCloudBackfill(
        repo = this,
        importedBooks = importedBooks,
        currentStats = currentStats,
    )

    fun repairBookPathsIfNeeded(
        books: List<BookEntry>,
        persistIfChanged: Boolean = true,
    ): List<BookEntry> = BookRepositoryImportAndStorage.repairBookPathsIfNeeded(
        repo = this,
        books = books,
        persistIfChanged = persistIfChanged,
    )

    fun loadBookAnnotations(bookId: String, bookDirHint: String = ""): List<ReaderAnnotation> =
        BookRepositoryPersistence.loadBookAnnotations(this, bookId, bookDirHint)

    fun saveBookAnnotations(
        bookId: String,
        annotations: List<ReaderAnnotation>,
        bookDirHint: String = "",
    ) = BookRepositoryPersistence.saveBookAnnotations(this, bookId, annotations, bookDirHint)

    fun loadCharacterNotes(bookId: String, bookDirHint: String = ""): List<CharacterNote> =
        BookRepositoryPersistence.loadCharacterNotes(this, bookId, bookDirHint)

    fun saveCharacterNotes(
        bookId: String,
        notes: List<CharacterNote>,
        bookDirHint: String = "",
    ) = BookRepositoryPersistence.saveCharacterNotes(this, bookId, notes, bookDirHint)

    fun loadColorSemantics(): Map<Int, String> =
        BookRepositoryPersistence.loadColorSemantics(this)

    fun saveColorSemantics(semantics: Map<Int, String>) =
        BookRepositoryPersistence.saveColorSemantics(this, semantics)

    fun exportBookAnnotationsMarkdown(
        book: BookEntry,
        annotations: List<ReaderAnnotation>,
        colorSemantics: Map<Int, String> = loadColorSemantics(),
        characterNotes: List<CharacterNote> = emptyList(),
    ): String = BookRepositoryPersistence.exportBookAnnotationsMarkdown(
        book = book,
        annotations = annotations,
        colorSemantics = colorSemantics,
        characterNotes = characterNotes,
    )

    companion object {
        internal const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        internal const val CLOUD_KEY_ALIAS = "squartor_cloud_sync_aes_v1"
        internal const val CLOUD_PASSWORD_ENC_PREFIX = "enc:v1:"
        internal const val GCM_IV_BYTES = 12
        internal const val GCM_TAG_BITS = 128
        private val lastBookIdSeq = AtomicLong(0L)

        const val PREFS_NAME = "FlutterSharedPreferences"
        const val FLUTTER_LIST_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu"

        const val KEY_BOOKS = "flutter.books.v1"
        const val KEY_STYLE = "flutter.style.v1"
        internal const val KEY_STYLE_UPDATED_AT = "squartor.style_updated_at.v1"
        internal const val KEY_STYLE_FIELD_TIMESTAMPS = "squartor.style_field_timestamps.v1"
        const val KEY_FONTS = "flutter.fonts.v1"
        const val KEY_READING_STATS = "flutter.reading_stats.v1"
        const val KEY_TTS_SETTINGS = "squartor.tts_settings.v1"
        internal const val KEY_TTS_UPDATED_AT = "squartor.tts_updated_at.v1"
        const val KEY_SHELVES = "flutter.shelves.v1"
        const val KEY_CLOUD_SYNC = "flutter.cloud_sync_settings.v1"
        internal const val KEY_STORAGE_MIGRATION_V2_DONE = "squartor.storage_migration_v2_done"
        internal const val KEY_ALL_FILES_PROMPT_SHOWN = "squartor.all_files_prompt_shown.v1"
        internal const val KEY_PENDING_LOCATE_BOOK_ID = "squartor.pending_locate_book_id.v1"
        internal const val KEY_PENDING_AUTO_RELEASE = "squartor.pending_auto_release.v1"

        internal const val FALLBACK_KEY_BOOKS = "books.v1"
        internal const val FALLBACK_KEY_STYLE = "style.v1"
        internal const val FALLBACK_KEY_FONTS = "fonts.v1"
        internal const val FALLBACK_KEY_READING_STATS = "reading_stats.v1"
        internal const val FALLBACK_KEY_SHELVES = "shelves.v1"
        internal const val FALLBACK_KEY_CLOUD_SYNC = "cloud_sync_settings.v1"

        const val SYNC_FOLDER_NAME = "SQuartor"
        const val SYNC_FILE_NAME = "squartor-sync-v1.json"
        internal const val PENDING_CLOUD_BOOKS_FILE_NAME = "pending_cloud_books_v2.json"
        internal const val DELETED_CLOUD_BOOKS_FILE_NAME = "deleted_cloud_books_v1.json"
        internal const val DELETED_CLOUD_FONTS_FILE_NAME = "deleted_cloud_fonts_v1.json"
        internal const val DELETED_CLOUD_BOOKMARKS_FILE_NAME = "deleted_cloud_bookmarks_v1.json"
        internal const val RECENT_REMOVED_CLOUD_BOOKS_FILE_NAME = "recent_removed_cloud_books_v1.json"

        internal const val ANNOTATIONS_FILE_NAME = "annotations.json"
        internal const val CHARACTERS_FILE_NAME = "characters.json"
        internal const val COLOR_SEMANTICS_FILE_NAME = "color_semantics.json"

        val DEFAULT_COLOR_SEMANTICS: Map<Int, String> = linkedMapOf(
            0xFFE8B04B.toInt() to "金句",
            0xFF8DB580.toInt() to "共鸣",
            0xFF6FA8DC.toInt() to "伏笔",
            0xFFE39AAE.toInt() to "喜爱",
            0xFFA59BD8.toInt() to "存疑",
        )

        internal fun newBookId(): String {
            val candidate = System.currentTimeMillis() * 1000L + (System.nanoTime() % 1000L).coerceAtLeast(0L)
            return lastBookIdSeq.updateAndGet { prev -> maxOf(prev + 1L, candidate) }.toString()
        }

        fun normalizeIdentityText(value: String): String {
            return value.lowercase().replace(Regex("""\s+"""), "").trim()
        }

        /**
         * Stable content identity key intentionally EXCLUDING mutable [BookEntry.wordCount]
         * (which `cacheBookExtendedMeta` refines after first open) so re-importing the same
         * folder into another shelf never creates duplicate copies of already-opened books.
         */
        fun duplicateKey(book: BookEntry): String {
            return listOf(
                book.format.name,
                normalizeIdentityText(book.title),
                normalizeIdentityText(book.author),
                book.chapters.size.toString(),
            ).joinToString("|")
        }

        internal fun externalSourceLocationKeys(book: BookEntry): List<String> {
            val keys = ArrayList<String>(2)
            val uri = book.sourceUri?.trim()?.takeIf { it.isNotEmpty() }
            if (uri != null) {
                keys.add("uri:$uri")
            }
            val rawPath = book.sourcePath.trim()
            if (rawPath.isNotEmpty() &&
                !rawPath.startsWith("content://") &&
                book.storageMode == BookStorageMode.LINKED_URI
            ) {
                val canonical = runCatching { File(rawPath).canonicalPath }.getOrDefault(rawPath)
                keys.add("path:$canonical")
            }
            return keys
        }

        /**
         * Authoritative duplicate predicate used by both folder/file import and startup dedup:
         * 1. Same persisted SAF `sourceUri` or same external linked file path -> always same book
         *    (even if the user later edited title/author or opened the book).
         * 2. Same `(format, normalizedTitle, normalizedAuthor, chapters.size)` with matching
         *    `fileSizeBytes` (within 4 KiB, or when either entry predates `fileSizeBytes`).
         */
        fun areDuplicateBooks(a: BookEntry, b: BookEntry): Boolean {
            if (a.id == b.id) return true
            val uriA = a.sourceUri?.trim()?.takeIf { it.isNotEmpty() }
            val uriB = b.sourceUri?.trim()?.takeIf { it.isNotEmpty() }
            if (uriA != null && uriB != null && uriA == uriB) return true

            if (a.storageMode == BookStorageMode.LINKED_URI &&
                b.storageMode == BookStorageMode.LINKED_URI &&
                a.sourcePath.isNotBlank() &&
                b.sourcePath.isNotBlank() &&
                !a.sourcePath.startsWith("content://") &&
                !b.sourcePath.startsWith("content://")
            ) {
                val pathA = runCatching { File(a.sourcePath).canonicalPath }.getOrDefault(a.sourcePath.trim())
                val pathB = runCatching { File(b.sourcePath).canonicalPath }.getOrDefault(b.sourcePath.trim())
                if (pathA == pathB) return true
            }

            if (duplicateKey(a) != duplicateKey(b)) return false
            if (a.fileSizeBytes > 0L && b.fileSizeBytes > 0L) {
                return kotlin.math.abs(a.fileSizeBytes - b.fileSizeBytes) <= 4096L
            }
            return true
        }

        fun syncStrictKey(book: BookEntry): String {
            return listOf(
                book.format.name.lowercase(),
                normalizeIdentityText(book.title),
                normalizeIdentityText(book.author),
                book.chapters.size.toString(),
                (book.wordCount ?: -1).toString(),
            ).joinToString("|")
        }

        fun syncBaseKey(book: BookEntry): String {
            return listOf(
                book.format.name.lowercase(),
                normalizeIdentityText(book.title),
                normalizeIdentityText(book.author),
                book.chapters.size.toString(),
            ).joinToString("|")
        }

        fun syncTitleKey(book: BookEntry): String {
            return listOf(
                book.format.name.lowercase(),
                normalizeIdentityText(book.title),
                normalizeIdentityText(book.author),
            ).joinToString("|")
        }

        fun syncTitleOnlyKey(book: BookEntry): String {
            return listOf(
                book.format.name.lowercase(),
                normalizeIdentityText(book.title),
            ).joinToString("|")
        }

        fun syncFileKey(book: BookEntry): String? {
            val fileName = extractSourceFileName(book) ?: return null
            if (book.fileSizeBytes <= 0L) return null
            return "${book.format.name.lowercase()}|${fileName.lowercase()}|${book.fileSizeBytes}"
        }

        internal fun extractSourceFileName(book: BookEntry): String? {
            val raw = book.sourcePath.trim()
            if (raw.isEmpty() || raw.startsWith("webcomic://") || raw.startsWith("webnovel://")) return null
            val candidate = if (raw.startsWith("content://")) {
                raw.substringAfterLast('/').substringAfterLast("%2F").substringAfterLast("%2f")
            } else {
                File(raw).name
            }.trim()
            return candidate.takeIf { it.isNotEmpty() && !it.equals(book.format.managedFileName(), ignoreCase = true) }
        }
    }
}
