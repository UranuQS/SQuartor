package com.squartor.reader.ui.state

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.squartor.reader.data.AppContentResolverHolder
import com.squartor.reader.data.BookRepository
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.screens.cleanFolderSeriesName
import com.squartor.reader.ui.screens.normalizeSeriesBaseTitle
import com.squartor.reader.ui.screens.normalizeSeriesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.exp

internal fun AppViewModel.runStartupBookRepairAndMigrationV2Impl(
    initialBooks: List<BookEntry>,
    loadSucceeded: Boolean,
    booksPrefValid: Boolean,
) {
    AppViewModel._managedCopyStatsFlow.value = runCatching {
        repository.countManagedCopiesOnDisk(initialBooks)
    }.getOrDefault(0 to 0L)
    val initialBooksById = initialBooks.associateBy { it.id }
    var workingBooks = initialBooks
    var repairChanged = false
    if (booksPrefValid && workingBooks.isNotEmpty()) {
        val repaired = runCatching {
            repository.repairBookPathsIfNeeded(workingBooks, persistIfChanged = false)
        }.getOrNull()
        if (repaired != null && repaired != workingBooks) {
            workingBooks = repaired
            repairChanged = true
        }
    }
    if (loadSucceeded && booksPrefValid) {
        runCatching { repository.cleanupTransientPickerCaches(maxAgeMillis = 10 * 60 * 1000L) }
        val migration = runCatching {
            repository.runStorageMigrationV2IfNeeded(workingBooks, commitInPlace = false)
        }.getOrNull()
        val sourceForMerge = migration?.updatedBooks ?: workingBooks
        val needsBookMerge = repairChanged || (migration?.booksChanged == true)
        if (needsBookMerge) {
            val sourceById = sourceForMerge.associateBy { it.id }
            val verifiedOldCovers = mutableListOf<File>()
            val mergedBooks = synchronized(patchLock) {
                val patchedCurrent = consumePendingPatchesLocked(_books.value)
                patchedCurrent.map { current ->
                    val updated = sourceById[current.id] ?: return@map current
                    val initialCover = initialBooksById[current.id]?.coverPath
                    val userChangedCoverDuringStartup = current.coverPath != initialCover
                    val nextCoverPath = if (userChangedCoverDuringStartup) {
                        current.coverPath
                    } else {
                        updated.coverPath
                    }
                    if (!userChangedCoverDuringStartup &&
                        migration != null &&
                        !initialCover.isNullOrBlank() &&
                        nextCoverPath != initialCover
                    ) {
                        val oldFile = File(initialCover)
                        if (oldFile in migration.oldCoversToDelete) {
                            verifiedOldCovers.add(oldFile)
                        }
                    }
                    current.copy(
                        sourcePath = if (current.sourcePath.isBlank() || !File(current.sourcePath).exists()) {
                            updated.sourcePath
                        } else {
                            current.sourcePath
                        },
                        storageMode = if (current.sourcePath.isBlank() || !File(current.sourcePath).exists()) {
                            updated.storageMode
                        } else {
                            current.storageMode
                        },
                        coverPath = nextCoverPath,
                        fileSizeBytes = if (current.fileSizeBytes > 0L) current.fileSizeBytes else updated.fileSizeBytes,
                    )
                }.also { _books.value = it }
            }
            booksSaveJob?.cancel()
            pendingBooksToSave = null
            val saved = repository.saveBooksSync(mergedBooks)
            if (saved && migration != null) {
                repository.finalizeStorageMigrationV2(verifiedOldCovers)
            }
        } else if (migration != null) {
            repository.finalizeStorageMigrationV2(emptyList())
        }
    }
    val storage = runCatching { repository.calculateStorageStats(_books.value) }.getOrNull()
    if (storage != null) {
        _storageStats.value = storage
    }
}

internal fun AppViewModel.updateBookRatingAndFavoriteImpl(
    bookId: String,
    rating: Float?,
    isFavorite: Boolean?,
) {
    if (bookId.isBlank()) return
    if (rating == null && isFavorite == null) return
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return
        val stored = currentBooks[index]
        val nextRating = rating?.coerceIn(0f, 5f) ?: stored.rating
        val nextFavorite = isFavorite ?: stored.isFavorite
        if (nextRating == stored.rating && nextFavorite == stored.isFavorite) return
        val updatedBook = stored.copy(rating = nextRating, isFavorite = nextFavorite)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.cacheBookExtendedMetaImpl(bookId: String, meta: BookExtendedMeta) {
    if (bookId.isBlank()) return
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return
        val stored = currentBooks[index]
        val nextSynopsis = meta.synopsis ?: stored.synopsis
        val nextPublisher = meta.publisher ?: stored.publisher
        val nextPublishDate = meta.publishDate ?: stored.publishDate
        val nextLanguage = meta.language ?: stored.language
        val nextTags = if (meta.tags.isNotEmpty()) meta.tags else stored.tags
        val nextWordCount = if (meta.totalCharCount > 0) meta.totalCharCount else stored.wordCount
        val nextPureCount = if (meta.pureTextCharCount > 0) meta.pureTextCharCount else stored.pureTextCharCount
        if (nextSynopsis == stored.synopsis &&
            nextPublisher == stored.publisher &&
            nextPublishDate == stored.publishDate &&
            nextLanguage == stored.language &&
            nextTags == stored.tags &&
            nextWordCount == stored.wordCount &&
            nextPureCount == stored.pureTextCharCount
        ) {
            return
        }
        val updatedBook = stored.copy(
            synopsis = nextSynopsis,
            publisher = nextPublisher,
            publishDate = nextPublishDate,
            language = nextLanguage,
            tags = nextTags,
            wordCount = nextWordCount,
            pureTextCharCount = nextPureCount,
        )
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    persistBooksDebounced(nextBooks)
}

internal fun AppViewModel.importFolderImpl(directory: File) {
    if (!directory.exists() || !directory.isDirectory) return
    val collected = directory.walkTopDown().maxDepth(6)
        .filter { file ->
            val lower = file.name.lowercase()
            file.isFile && file.length() > 0L &&
                (lower.endsWith(".epub") || lower.endsWith(".cbz") || lower.endsWith(".mobi") ||
                    lower.endsWith(".prc") || lower.endsWith(".azw") || lower.endsWith(".pdf") || lower.endsWith(".txt"))
        }
        .map { it.absolutePath }
        .toList()
    importFiles(collected, sourceFolderName = directory.name)
}

internal fun AppViewModel.notifyPreparingImportImpl(detail: String) {
    importClearJob?.cancel()
    importSessionSeq.incrementAndGet()
    _importJustCompleted.value = false
    _importInProgress.value = true
    _importProgress.value = 0.04f
    _importActivity.value = ImportActivity(
        title = "正在导入",
        detail = detail,
        active = true,
        failed = false,
        current = 0,
        total = 0,
        smoothProgress = 0.04f,
    )
}

internal fun AppViewModel.cancelPreparingImportImpl() {
    if (importJob?.isActive == true) return
    importClearJob?.cancel()
    _importInProgress.value = false
    _importJustCompleted.value = false
    _importProgress.value = 0f
    _importActivity.value = null
}

internal fun AppViewModel.importFilesImpl(
    paths: List<String>,
    sourceFolderName: String?,
    sourceUrisByPath: Map<String, String>,
    displayNamesByPath: Map<String, String>,
    forceManagedCopyPaths: Set<String>,
) {
    val validSources = mutableListOf<String>()
    val rejectedLocalFiles = mutableListOf<File>()
    for (rawPath in paths) {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) continue
        if (AppContentResolverHolder.isContentUri(trimmed)) {
            validSources.add(trimmed)
        } else {
            val file = File(trimmed)
            val lower = file.name.lowercase()
            if (file.exists() && file.isFile &&
                (lower.endsWith(".epub") || lower.endsWith(".cbz") || lower.endsWith(".mobi") ||
                    lower.endsWith(".prc") || lower.endsWith(".azw") || lower.endsWith(".pdf") || lower.endsWith(".txt"))
            ) {
                validSources.add(file.absolutePath)
            } else {
                rejectedLocalFiles.add(file)
            }
        }
    }
    if (validSources.isEmpty()) {
        for (f in rejectedLocalFiles) {
            if (repository.isTransientPickerCacheFile(f)) {
                runCatching {
                    f.delete()
                    f.parentFile?.takeIf { it.isDirectory && it.listFiles()?.isEmpty() == true }?.delete()
                }
            }
        }
        cancelPreparingImport()
        if (paths.isNotEmpty()) {
            _errorMessage.value = "未找到可导入的 EPUB、PDF、CBZ、MOBI 或 TXT 书籍文件"
        }
        return
    }

    val preferredStorageMode = _style.value.defaultBookStorageMode
    val targetCustomShelf = activeImportCustomShelf.get()?.takeIf {
        it.isNotBlank() && it != DEFAULT_SHELF_NAME && it in _shelves.value
    }
    val previousImportJob = importJob
    importClearJob?.cancel()
    val sessionToken = importSessionSeq.incrementAndGet()
    val total = validSources.size
    val firstDisplayName = displayNamesByPath[validSources.first()]
        ?: if (AppContentResolverHolder.isContentUri(validSources.first())) {
            Uri.parse(validSources.first()).lastPathSegment ?: "所选书籍"
        } else {
            File(validSources.first()).name
        }
    _importJustCompleted.value = false
    _importInProgress.value = true
    _importProgress.value = 0.05f
    _importActivity.value = ImportActivity(
        title = "正在导入 (0/$total)",
        detail = firstDisplayName,
        active = true,
        failed = false,
        current = 0,
        total = total,
        smoothProgress = 0.05f,
    )

    importJob = viewModelScope.launch(Dispatchers.IO) {
        // 等待冷启动书库索引加载完成，避免外部应用（如 QQ）拉起导入时被 initialLoad 覆盖或落盘丢失
        initialLoadJob?.join()
        previousImportJob?.join()
        if (importSessionSeq.get() != sessionToken) return@launch
        val importedCount = AtomicInteger(0)
        val completedFiles = AtomicInteger(0)
        val batchExpectedMs = (420.0 + total * 240.0).coerceIn(480.0, 4200.0)
        val batchStartNs = System.nanoTime()
        val progressTickerJob = launch(Dispatchers.Default) {
            while (isActive && importSessionSeq.get() == sessionToken) {
                delay(45L)
                val done = completedFiles.get()
                val floor = 0.06f + (done.toFloat() / total.toFloat()) * 0.86f
                val nextCap = (0.06f + ((done + 1).coerceAtMost(total).toFloat() / total.toFloat()) * 0.86f)
                    .coerceAtMost(0.94f)
                val elapsedMs = (System.nanoTime() - batchStartNs) / 1_000_000.0
                val curve = (1.0 - exp(-elapsedMs / batchExpectedMs)).toFloat().coerceIn(0f, 0.96f)
                val smoothTarget = (floor + (nextCap - floor) * curve).coerceIn(0.06f, 0.94f)
                if (smoothTarget > _importProgress.value) {
                    _importProgress.value = smoothTarget
                    _importActivity.value = _importActivity.value?.copy(smoothProgress = smoothTarget)
                }
            }
        }
        try {
            val gate = Semaphore(3)
            val parsedBooks = Collections.synchronizedList(mutableListOf<BookEntry>())
            coroutineScope {
                validSources.map { source ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            val isContentUri = AppContentResolverHolder.isContentUri(source)
                            val localFile = if (isContentUri) null else File(source)
                            val effectiveMode = if (source in forceManagedCopyPaths) {
                                BookStorageMode.MANAGED_COPY
                            } else {
                                preferredStorageMode
                            }
                            val displayName = displayNamesByPath[source]
                                ?: localFile?.name
                                ?: Uri.parse(source).lastPathSegment
                                ?: "书籍"
                            val importedBook = try {
                                repository.importBookSource(
                                    sourcePathOrUri = source,
                                    storageMode = effectiveMode,
                                    sourceUri = sourceUrisByPath[source] ?: if (isContentUri) source else null,
                                    displayName = displayName,
                                )
                            } finally {
                                if (localFile != null && repository.isTransientPickerCacheFile(localFile)) {
                                    try {
                                        localFile.delete()
                                        localFile.parentFile?.takeIf {
                                            it.isDirectory && it.listFiles()?.isEmpty() == true
                                        }?.delete()
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                            if (importedBook != null) {
                                parsedBooks.add(importedBook)
                            }
                            val done = completedFiles.incrementAndGet()
                            val progress = (0.08f + (done.toFloat() / total.toFloat()) * 0.88f).coerceIn(0.08f, 0.96f)
                            if (progress > _importProgress.value) {
                                _importProgress.value = progress
                            }
                            _importActivity.value = ImportActivity(
                                title = "正在导入 ($done/$total)",
                                detail = displayName,
                                active = true,
                                failed = false,
                                current = done,
                                total = total,
                                smoothProgress = maxOf(progress, _importProgress.value),
                            )
                        }
                    }
                }.awaitAll()
            }
            progressTickerJob.cancel()
            val accepted = storeImportedBooksBatchImpl(
                books = parsedBooks,
                sessionToken = sessionToken,
                sourceFolderName = sourceFolderName,
                targetShelfName = targetCustomShelf,
            )
            val finalAdded = accepted.size
            importedCount.set(finalAdded)
            if (finalAdded > 0) {
                val snapshotToSave = synchronized(patchLock) {
                    consumePendingPatchesLocked(_books.value)
                }
                booksSaveJob?.cancel()
                pendingBooksToSave = null
                repository.saveBooksSync(snapshotToSave)
            }
            runCatching { repository.cleanupTransientPickerCaches(maxAgeMillis = 0L) }
            val latestBooks = _books.value
            _storageStats.value = repository.calculateStorageStats(latestBooks)
            AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
            val detailMsg = if (finalAdded == 0) {
                "所选书籍已存在"
            } else {
                "已导入 $finalAdded 本书"
            }
            finishImportBannerImpl(detailMsg, failed = false, total = total, sessionToken = sessionToken)
        } catch (t: Throwable) {
            progressTickerJob.cancel()
            finishImportBannerImpl("导入失败", failed = true, total = total, sessionToken = sessionToken)
            _errorMessage.value = "导入书籍失败：${t.message ?: "未知错误"}"
        }
    }
}

internal fun AppViewModel.deleteBooksImpl(ids: Set<String>) {
    if (ids.isEmpty()) return
    lateinit var remainingBooks: List<BookEntry>
    lateinit var toDelete: List<BookEntry>
    synchronized(patchLock) {
        for (id in ids) {
            pendingBookPatches.remove(id)
        }
        syncPendingChapterOverlayLocked()
        val currentBooks = consumePendingPatchesLocked(_books.value)
        toDelete = currentBooks.filter { it.id in ids }
        if (toDelete.isEmpty()) return
        remainingBooks = currentBooks.filterNot { it.id in ids }
        _books.value = remainingBooks
    }

    val nextStats = LinkedHashMap<String, Map<String, Int>>(_readingStats.value)
    var statsChanged = false
    for (id in ids) {
        if (nextStats.remove(id) != null) {
            statsChanged = true
        }
    }
    if (statsChanged) {
        _readingStats.value = nextStats
        _dailyReadingTotals.value = AppViewModel.computeDailyTotals(nextStats)
    }

    booksSaveJob?.cancel()
    pendingBooksToSave = null
    val remainingDirs = remainingBooks.mapNotNullTo(HashSet()) { b ->
        b.bookDir.takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() }
    }
    viewModelScope.launch(Dispatchers.IO) {
        repository.saveBooks(remainingBooks)
        if (statsChanged) {
            repository.saveReadingStats(nextStats)
        }
        for (book in toDelete) {
            val dirCanon = book.bookDir.takeIf { it.isNotBlank() }?.let {
                runCatching { File(it).canonicalPath }.getOrNull()
            }
            if (dirCanon == null || dirCanon !in remainingDirs) {
                repository.deleteBookFiles(book)
            }
        }
        _storageStats.value = repository.calculateStorageStats(remainingBooks)
        AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(remainingBooks)
    }
}

internal fun AppViewModel.addShelfImpl(name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty() || trimmed == DEFAULT_SHELF_NAME) return
    val current = _shelves.value
    if (current.contains(trimmed)) return

    val next = current + trimmed
    _shelves.value = next
    viewModelScope.launch(Dispatchers.IO) {
        repository.saveShelves(next)
    }
}

internal fun AppViewModel.renameShelfImpl(oldName: String, newName: String) {
    val trimmedOld = oldName.trim()
    val trimmedNew = newName.trim()
    if (trimmedOld.isEmpty() || trimmedOld == DEFAULT_SHELF_NAME) return
    if (trimmedNew.isEmpty() || trimmedNew == DEFAULT_SHELF_NAME || trimmedNew == trimmedOld) return
    val currentShelves = _shelves.value
    val oldIndex = currentShelves.indexOf(trimmedOld)
    if (oldIndex < 0 || currentShelves.contains(trimmedNew)) return

    val nextShelves = currentShelves.toMutableList().apply { this[oldIndex] = trimmedNew }
    _shelves.value = nextShelves
    if (activeImportCustomShelf.get() == trimmedOld) {
        activeImportCustomShelf.set(trimmedNew)
    }

    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        currentBooks.map { book ->
            val nextPrimary = if (book.shelfName == trimmedOld) trimmedNew else book.shelfName
            val nextExtras = book.extraShelfNames.map { if (it == trimmedOld) trimmedNew else it }.distinct()
            if (nextPrimary != book.shelfName || nextExtras != book.extraShelfNames) {
                book.copy(shelfName = nextPrimary, extraShelfNames = nextExtras.filterNot { it == nextPrimary })
            } else {
                book
            }
        }.also { _books.value = it }
    }

    booksSaveJob?.cancel()
    pendingBooksToSave = null
    viewModelScope.launch(Dispatchers.IO) {
        repository.saveShelves(nextShelves)
        repository.saveBooks(nextBooks)
    }
}

internal fun AppViewModel.deleteShelfImpl(name: String) {
    val trimmed = name.trim()
    val currentShelves = _shelves.value
    if (trimmed.isEmpty() || !currentShelves.contains(trimmed)) return

    val nextShelves = currentShelves.filterNot { it == trimmed }
    _shelves.value = nextShelves

    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        currentBooks.map { book ->
            val remaining = book.allCustomShelfNames.filterNot { it == trimmed }
            if (remaining.size != book.allCustomShelfNames.size) {
                book.copy(
                    shelfName = remaining.firstOrNull(),
                    extraShelfNames = remaining.drop(1),
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }

    booksSaveJob?.cancel()
    pendingBooksToSave = null
    viewModelScope.launch(Dispatchers.IO) {
        repository.saveShelves(nextShelves)
        repository.saveBooks(nextBooks)
    }
}

internal fun AppViewModel.moveBooksToShelfImpl(ids: Set<String>, shelfName: String?) {
    if (ids.isEmpty()) return
    val normalizedShelf = shelfName?.trim()?.takeIf {
        it.isNotEmpty() && it != DEFAULT_SHELF_NAME
    }
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            if (book.id in ids) book.copy(shelfName = normalizedShelf, extraShelfNames = emptyList()) else book
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.groupBooksAsSeriesImpl(ids: Set<String>, seriesName: String) {
    if (ids.isEmpty()) return
    val trimmed = seriesName.trim().takeIf { it.isNotEmpty() }
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            if (book.id in ids) {
                book.copy(seriesOverride = trimmed)
            } else {
                book
            }
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.removeBookFromSeriesImpl(bookId: String) {
    if (bookId.isBlank()) return
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            if (book.id == bookId) {
                book.copy(
                    seriesOverride = com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED,
                    seriesOrder = null,
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.reorderSeriesBooksImpl(orderedIds: List<String>) {
    if (orderedIds.isEmpty()) return
    val orderMap = orderedIds.withIndex().associate { (index, id) -> id to index }
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            val newOrder = orderMap[book.id]
            if (newOrder != null) book.copy(seriesOrder = newOrder) else book
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.updateBookMetaImpl(
    bookId: String,
    title: String,
    author: String,
    coverFile: File?,
) {
    val trimmedTitle = title.trim()
    if (trimmedTitle.isEmpty()) return
    val trimmedAuthor = author.trim().ifEmpty { "未知作者" }

    viewModelScope.launch(Dispatchers.IO) {
        val currentBooks = _books.value
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return@launch
        val stored = currentBooks[index]

        val newCoverPath = if (coverFile != null && coverFile.exists()) {
            repository.saveCustomCover(stored.bookDir, coverFile) ?: stored.coverPath
        } else {
            stored.coverPath
        }
        if (coverFile != null && coverFile.absolutePath.contains("picked_covers")) {
            runCatching { coverFile.delete() }
        }

        var updatedEntry: BookEntry? = null
        val nextBooksToSave = synchronized(patchLock) {
            val baseBooks = consumePendingPatchesLocked(_books.value).toMutableList()
            val targetIdx = baseBooks.indexOfFirst { it.id == bookId }
            if (targetIdx >= 0) {
                val updated = baseBooks[targetIdx].copy(
                    title = trimmedTitle,
                    author = trimmedAuthor,
                    coverPath = newCoverPath,
                    metaUpdatedAtMillis = System.currentTimeMillis(),
                )
                baseBooks[targetIdx] = updated
                updatedEntry = updated
                _books.value = baseBooks
                baseBooks
            } else {
                null
            }
        }
        if (nextBooksToSave != null) {
            booksSaveJob?.cancel()
            pendingBooksToSave = null
            repository.saveBooks(nextBooksToSave)
        }
        val changedCover = newCoverPath != stored.coverPath
        if (changedCover) {
            stored.coverPath?.takeIf { it.isNotBlank() }?.let {
                com.squartor.reader.ui.screens.CoverBitmapCache.remove(it)
            }
            com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(bookId, stored.coverPath)
            updatedEntry?.let { entry ->
                com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(entry)
            }
        }
    }
}

private val hasAutoDownloadedWebDavThisProcess = java.util.concurrent.atomic.AtomicBoolean(false)

/**
 * Silently pulls and safely merges WebDAV cloud snapshot once per process cold start after initial
 * local state & first-frame cover prewarm settle. Never blocks UI, never overwrites newer local
 * progress/settings/login state, and stays silent when offline.
 */
internal fun AppViewModel.autoDownloadFromCloudOnColdStartImpl() {
    if ("robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) return
    val initialSettings = _cloudSyncSettings.value
    if (!initialSettings.configured || !initialSettings.autoDownloadOnStartup) return
    if (!hasAutoDownloadedWebDavThisProcess.compareAndSet(false, true)) return
    if (_isSyncing.value) return

    // Mark syncing immediately so the top-right WebDAV indicator starts spinning on Frame 0.
    _isSyncing.value = true
    _cloudSyncFailed.value = false
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val settings = _cloudSyncSettings.value
            if (!settings.configured || !settings.autoDownloadOnStartup) return@launch
            val app = getApplication<android.app.Application>()
            val payload = kotlinx.coroutines.withTimeoutOrNull(18_000L) {
                runCatching { repository.downloadCloudSync(settings) }.getOrNull()
            }
            if (payload == null) {
                _cloudSyncFailed.value = true
                return@launch
            }

            val fallbackSyncBaseline = maxOf(settings.lastUploadAtMillis ?: 0L, settings.lastDownloadAtMillis ?: 0L)
            val localStyleUpdatedAt = repository.loadStyleUpdatedAtMillis().let { ts ->
                if (ts > 0L) ts else if (repository.hasSavedStyle()) fallbackSyncBaseline else 0L
            }
            val localTtsUpdatedAt = repository.loadTtsUpdatedAtMillis().let { ts ->
                if (ts > 0L) ts else if (repository.hasSavedTtsSettings()) fallbackSyncBaseline else 0L
            }
            val localBooks = consumePendingPatchesInto(_books.value)
            val currentStats = synchronized(readingStatsLock) { _readingStats.value }
            val mergeResult = repository.mergeCloudSyncPayload(
                payload = payload,
                localBooks = localBooks,
                localShelves = _shelves.value,
                localReadingStats = currentStats,
                localStyle = _style.value,
                localTtsSettings = _ttsSettings.value,
                localRecentTransientBooks = _recentTransientBooks.value,
                localStyleUpdatedAtMillis = localStyleUpdatedAt,
                localTtsUpdatedAtMillis = localTtsUpdatedAt,
                preferRemoteSettings = false,
            )

            if (mergeResult.veneraSourcesSnapshot != null) {
                runCatching {
                    com.squartor.reader.comic.VeneraSourceRepository
                        .getInstance(app)
                        .importCloudSyncSnapshot(mergeResult.veneraSourcesSnapshot, overwriteExisting = false)
                }
            }
            if (mergeResult.legadoSourcesSnapshot != null) {
                runCatching {
                    com.squartor.reader.novel.LegadoSourceRepository
                        .getInstance(app)
                        .importCloudSyncSnapshot(mergeResult.legadoSourcesSnapshot, overwriteExisting = false)
                }
            }
            if (mergeResult.shouldApplyOnlineBrowsePrefs) {
                importOnlineBrowsePrefsJson(app, mergeResult.onlineBrowsePrefs)
            }
            // If the user is currently mid-flight in their first Hero/Detail/Tab transition,
            // wait briefly until landing so StateFlow commits never stall the animation frame!
            if (mergeResult.styleChanged || mergeResult.shelvesChanged || mergeResult.booksChanged || mergeResult.readingStatsChanged) {
                var waited = 0
                while (deferredReorderBusy && waited < 900) {
                    delay(45L)
                    waited += 45
                }
            }
            if (mergeResult.styleChanged && mergeResult.style != null) {
                styleSaveJob?.cancel()
                pendingStyleToSave = null
                _style.value = mergeResult.style
                val appliedTs = mergeResult.styleUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                repository.saveStyle(mergeResult.style, updatedAtMillis = appliedTs, touchTimestamp = true)
            }
            if (mergeResult.ttsSettingsChanged && mergeResult.ttsSettings != null) {
                _ttsSettings.value = mergeResult.ttsSettings
                val appliedTs = mergeResult.ttsSettingsUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                repository.saveTtsSettings(mergeResult.ttsSettings, updatedAtMillis = appliedTs, touchTimestamp = true)
            }
            if (mergeResult.shelvesChanged) {
                _shelves.value = mergeResult.shelves
                repository.saveShelves(mergeResult.shelves)
            }
            if (mergeResult.booksChanged) {
                val prevCoversById = localBooks.associate { it.id to it.coverPath }
                booksSaveJob?.cancel()
                pendingBooksToSave = null
                _books.value = mergeResult.books
                repository.saveBooksSync(mergeResult.books)
                for (b in mergeResult.books) {
                    val prevPath = prevCoversById[b.id]
                    if (b.coverPath != prevPath && !b.coverPath.isNullOrBlank()) {
                        com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(b.id, prevPath)
                        runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(b) }
                    }
                }
            }
            if (mergeResult.readingStatsChanged) {
                synchronized(readingStatsLock) {
                    _readingStats.value = mergeResult.readingStats
                    _dailyReadingTotals.value = AppViewModel.computeDailyTotals(mergeResult.readingStats)
                }
                repository.saveReadingStats(mergeResult.readingStats, synchronous = true)
            }
            if (mergeResult.recentTransientBooksChanged && mergeResult.recentTransientBooks != null) {
                _recentTransientBooks.value = mergeResult.recentTransientBooks
                persistRecentTransientBooks(mergeResult.recentTransientBooks)
            }
            if (mergeResult.unmatchedRemoteLocalBooks.isNotEmpty()) {
                repository.mergeAndSavePendingCloudBooks(mergeResult.unmatchedRemoteLocalBooks)
            }
            val missingShelfOnlineBooks = mergeResult.books.filter { book ->
                (book.id in mergeResult.addedOnlineBookIds || book.hasMissingOnlineCover())
            }
            val missingTransientOnlineBooks = _recentTransientBooks.value.filter { it.hasMissingOnlineCover() }
            if (missingShelfOnlineBooks.isNotEmpty() || missingTransientOnlineBooks.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    restoreReconstructedOnlineCoversImpl(
                        books = missingShelfOnlineBooks,
                        transientBooks = missingTransientOnlineBooks,
                    )
                }
            }
            val updatedSettings = _cloudSyncSettings.value.copy(
                enabled = true,
                lastDownloadAtMillis = System.currentTimeMillis(),
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            markCloudSyncSucceeded()
        } catch (_: Throwable) {
            // Surface failure cleanly via the top-right sync exclamation badge without flashing banners.
            _cloudSyncFailed.value = true
        } finally {
            _isSyncing.value = false
        }
    }
}

internal fun AppViewModel.syncBidirectionalImpl() {
    if (_isSyncing.value) return
    val settings = _cloudSyncSettings.value
    if (!settings.configured) {
        _errorMessage.value = "请先填写 WebDAV 地址、账号和密码"
        return
    }
    _isSyncing.value = true
    _cloudSyncFailed.value = false
    _syncFeedbackMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val app = getApplication<android.app.Application>()
            val veneraRepo = runCatching { com.squartor.reader.comic.VeneraSourceRepository.getInstance(app) }.getOrNull()
            val legadoRepo = runCatching { com.squartor.reader.novel.LegadoSourceRepository.getInstance(app) }.getOrNull()

            // Step 1: Pull and merge remote cloud snapshot if one exists (404 / empty treated as first sync)
            val remotePayload = runCatching { repository.downloadCloudSync(settings) }.getOrNull()
            var downloadAtMillis = settings.lastDownloadAtMillis
            val fallbackSyncBaseline = maxOf(settings.lastUploadAtMillis ?: 0L, settings.lastDownloadAtMillis ?: 0L)
            val localStyleUpdatedAt = repository.loadStyleUpdatedAtMillis().let { ts ->
                if (ts > 0L) ts else if (repository.hasSavedStyle()) fallbackSyncBaseline else 0L
            }
            val localTtsUpdatedAt = repository.loadTtsUpdatedAtMillis().let { ts ->
                if (ts > 0L) ts else if (repository.hasSavedTtsSettings()) fallbackSyncBaseline else 0L
            }
            var effectiveStyleUpdatedAt = localStyleUpdatedAt
            var effectiveTtsUpdatedAt = localTtsUpdatedAt
            if (remotePayload != null) {
                val localBooks = consumePendingPatchesInto(_books.value)
                val currentStats = synchronized(readingStatsLock) { _readingStats.value }
                val mergeResult = repository.mergeCloudSyncPayload(
                    payload = remotePayload,
                    localBooks = localBooks,
                    localShelves = _shelves.value,
                    localReadingStats = currentStats,
                    localStyle = _style.value,
                    localTtsSettings = _ttsSettings.value,
                    localRecentTransientBooks = _recentTransientBooks.value,
                    localStyleUpdatedAtMillis = localStyleUpdatedAt,
                    localTtsUpdatedAtMillis = localTtsUpdatedAt,
                    preferRemoteSettings = false,
                )
                runCatching { veneraRepo?.importCloudSyncSnapshot(mergeResult.veneraSourcesSnapshot, overwriteExisting = false) }
                runCatching { legadoRepo?.importCloudSyncSnapshot(mergeResult.legadoSourcesSnapshot, overwriteExisting = false) }
                if (mergeResult.shouldApplyOnlineBrowsePrefs) {
                    importOnlineBrowsePrefsJson(app, mergeResult.onlineBrowsePrefs)
                }
                if (mergeResult.styleChanged && mergeResult.style != null) {
                    styleSaveJob?.cancel()
                    pendingStyleToSave = null
                    _style.value = mergeResult.style
                    val appliedTs = mergeResult.styleUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                    repository.saveStyle(mergeResult.style, updatedAtMillis = appliedTs, touchTimestamp = true)
                    effectiveStyleUpdatedAt = appliedTs
                }
                if (mergeResult.ttsSettingsChanged && mergeResult.ttsSettings != null) {
                    _ttsSettings.value = mergeResult.ttsSettings
                    val appliedTs = mergeResult.ttsSettingsUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                    repository.saveTtsSettings(mergeResult.ttsSettings, updatedAtMillis = appliedTs, touchTimestamp = true)
                    effectiveTtsUpdatedAt = appliedTs
                }
                if (mergeResult.shelvesChanged) {
                    _shelves.value = mergeResult.shelves
                    repository.saveShelves(mergeResult.shelves)
                }
                if (mergeResult.booksChanged) {
                    val prevCoversById = localBooks.associate { it.id to it.coverPath }
                    booksSaveJob?.cancel()
                    pendingBooksToSave = null
                    _books.value = mergeResult.books
                    repository.saveBooksSync(mergeResult.books)
                    for (b in mergeResult.books) {
                        val prevPath = prevCoversById[b.id]
                        if (b.coverPath != prevPath && !b.coverPath.isNullOrBlank()) {
                            com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(b.id, prevPath)
                            runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(b) }
                        }
                    }
                }
                if (mergeResult.readingStatsChanged) {
                    synchronized(readingStatsLock) {
                        _readingStats.value = mergeResult.readingStats
                        _dailyReadingTotals.value = AppViewModel.computeDailyTotals(mergeResult.readingStats)
                    }
                    repository.saveReadingStats(mergeResult.readingStats, synchronous = true)
                }
                if (mergeResult.recentTransientBooksChanged && mergeResult.recentTransientBooks != null) {
                    _recentTransientBooks.value = mergeResult.recentTransientBooks
                    persistRecentTransientBooks(mergeResult.recentTransientBooks)
                }
                if (mergeResult.unmatchedRemoteLocalBooks.isNotEmpty()) {
                    repository.mergeAndSavePendingCloudBooks(mergeResult.unmatchedRemoteLocalBooks)
                }
                val missingShelfOnlineBooks = mergeResult.books.filter { book ->
                    (book.id in mergeResult.addedOnlineBookIds || book.hasMissingOnlineCover())
                }
                val missingTransientOnlineBooks = _recentTransientBooks.value.filter { it.hasMissingOnlineCover() }
                if (missingShelfOnlineBooks.isNotEmpty() || missingTransientOnlineBooks.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        restoreReconstructedOnlineCoversImpl(
                            books = missingShelfOnlineBooks,
                            transientBooks = missingTransientOnlineBooks,
                        )
                    }
                }
                downloadAtMillis = System.currentTimeMillis()
            }

            // Step 2: Push the unified merged state back to WebDAV
            val styleSnapshot = buildPersistableStyle(_style.value)
            val ttsSnapshot = _ttsSettings.value
            pendingStyleToSave = null
            styleSaveJob?.cancel()
            val booksSnapshot = synchronized(patchLock) {
                consumePendingPatchesLocked(_books.value).also { _books.value = it }
            }
            booksSaveJob?.cancel()
            pendingBooksToSave = null
            val statsSnapshot = synchronized(readingStatsLock) { _readingStats.value }
            val shelvesSnapshot = _shelves.value
            val transientSnapshot = _recentTransientBooks.value

            repository.saveStyle(styleSnapshot, touchTimestamp = false)
            repository.saveTtsSettings(ttsSnapshot, touchTimestamp = false)
            repository.saveBooks(booksSnapshot)
            repository.saveReadingStats(statsSnapshot)
            repository.saveShelves(shelvesSnapshot)

            val nowMs = System.currentTimeMillis()
            val uploadStyleTs = effectiveStyleUpdatedAt.takeIf { it > 0L } ?: nowMs
            val uploadTtsTs = effectiveTtsUpdatedAt.takeIf { it > 0L } ?: nowMs
            repository.saveStyleUpdatedAtMillis(uploadStyleTs)
            repository.saveTtsUpdatedAtMillis(uploadTtsTs)

            val onlineBrowsePrefs = exportOnlineBrowsePrefsJson(app)
            val veneraSnapshot = runCatching { veneraRepo?.exportCloudSyncSnapshot() }.getOrNull()
            val legadoSnapshot = runCatching { legadoRepo?.exportCloudSyncSnapshot() }.getOrNull()
            val pendingLocalBooks = repository.loadPendingCloudBooks()

            repository.uploadCloudSync(
                settings = settings,
                books = booksSnapshot,
                shelves = shelvesSnapshot,
                readingStats = statsSnapshot,
                style = styleSnapshot,
                ttsSettings = ttsSnapshot,
                styleUpdatedAtMillis = uploadStyleTs,
                ttsSettingsUpdatedAtMillis = uploadTtsTs,
                recentTransientBooks = transientSnapshot,
                onlineBrowsePrefs = onlineBrowsePrefs,
                veneraSourcesSnapshot = veneraSnapshot,
                legadoSourcesSnapshot = legadoSnapshot,
                pendingRemoteLocalBooks = pendingLocalBooks,
            )
            val updatedSettings = settings.copy(
                enabled = true,
                lastUploadAtMillis = nowMs,
                lastDownloadAtMillis = downloadAtMillis,
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            markCloudSyncSucceeded()
            _errorMessage.value = null
            _syncFeedbackMessage.value = if (remotePayload != null) "已完成双向同步" else "已首次同步至云端"
        } catch (t: Throwable) {
            _cloudSyncFailed.value = true
            _errorMessage.value = t.message ?: "双向同步失败"
        } finally {
            _isSyncing.value = false
        }
    }
}

internal fun AppViewModel.syncToCloudImpl() {
    if (_isSyncing.value) return
    val settings = _cloudSyncSettings.value
    if (!settings.configured) {
        _errorMessage.value = "请先填写 WebDAV 地址、账号和密码"
        return
    }
    _isSyncing.value = true
    _cloudSyncFailed.value = false
    _syncFeedbackMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val app = getApplication<android.app.Application>()
            val styleSnapshot = buildPersistableStyle(_style.value)
            val ttsSnapshot = _ttsSettings.value
            pendingStyleToSave = null
            styleSaveJob?.cancel()

            val booksSnapshot = synchronized(patchLock) {
                consumePendingPatchesLocked(_books.value).also { _books.value = it }
            }
            booksSaveJob?.cancel()
            pendingBooksToSave = null

            val statsSnapshot = synchronized(readingStatsLock) { _readingStats.value }
            val shelvesSnapshot = _shelves.value
            val transientSnapshot = _recentTransientBooks.value

            val nowMs = System.currentTimeMillis()
            val forceUploadStyleTs = maxOf(repository.loadStyleUpdatedAtMillis(), nowMs)
            val forceUploadTtsTs = maxOf(repository.loadTtsUpdatedAtMillis(), nowMs)
            repository.saveStyle(styleSnapshot, updatedAtMillis = forceUploadStyleTs, touchTimestamp = true)
            repository.saveTtsSettings(ttsSnapshot, updatedAtMillis = forceUploadTtsTs, touchTimestamp = true)
            repository.saveStyleUpdatedAtMillis(forceUploadStyleTs)
            repository.saveTtsUpdatedAtMillis(forceUploadTtsTs)
            repository.saveBooks(booksSnapshot)
            repository.saveReadingStats(statsSnapshot)
            repository.saveShelves(shelvesSnapshot)

            val onlineBrowsePrefs = exportOnlineBrowsePrefsJson(app)
            val veneraSnapshot = runCatching {
                com.squartor.reader.comic.VeneraSourceRepository.getInstance(app).exportCloudSyncSnapshot()
            }.getOrNull()
            val legadoSnapshot = runCatching {
                com.squartor.reader.novel.LegadoSourceRepository.getInstance(app).exportCloudSyncSnapshot()
            }.getOrNull()
            val pendingLocalBooks = repository.loadPendingCloudBooks()

            repository.uploadCloudSync(
                settings = settings,
                books = booksSnapshot,
                shelves = shelvesSnapshot,
                readingStats = statsSnapshot,
                style = styleSnapshot,
                ttsSettings = ttsSnapshot,
                styleUpdatedAtMillis = forceUploadStyleTs,
                ttsSettingsUpdatedAtMillis = forceUploadTtsTs,
                recentTransientBooks = transientSnapshot,
                onlineBrowsePrefs = onlineBrowsePrefs,
                veneraSourcesSnapshot = veneraSnapshot,
                legadoSourcesSnapshot = legadoSnapshot,
                pendingRemoteLocalBooks = pendingLocalBooks,
            )
            val updatedSettings = settings.copy(
                enabled = true,
                lastUploadAtMillis = System.currentTimeMillis(),
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            markCloudSyncSucceeded()
            _errorMessage.value = null
            _syncFeedbackMessage.value = "已上传全部进度、统计、设置、书源与 Cookie 至云端"
        } catch (t: Throwable) {
            _cloudSyncFailed.value = true
            _errorMessage.value = t.message ?: "上传同步数据失败"
        } finally {
            _isSyncing.value = false
        }
    }
}

internal fun AppViewModel.syncFromCloudImpl() {
    if (_isSyncing.value) return
    val settings = _cloudSyncSettings.value
    if (!settings.configured) {
        _errorMessage.value = "请先填写 WebDAV 地址、账号和密码"
        return
    }
    _isSyncing.value = true
    _cloudSyncFailed.value = false
    _syncFeedbackMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val app = getApplication<android.app.Application>()
            val payload = repository.downloadCloudSync(settings)
            val localBooks = consumePendingPatchesInto(_books.value)
            val currentStats = synchronized(readingStatsLock) { _readingStats.value }
            val mergeResult = repository.mergeCloudSyncPayload(
                payload = payload,
                localBooks = localBooks,
                localShelves = _shelves.value,
                localReadingStats = currentStats,
                localStyle = _style.value,
                localTtsSettings = _ttsSettings.value,
                localRecentTransientBooks = _recentTransientBooks.value,
                preferRemoteSettings = true,
            )

            // 1. Restore comic & novel sources + configs + cookies BEFORE refreshing online book covers
            val veneraRestored = runCatching {
                com.squartor.reader.comic.VeneraSourceRepository
                    .getInstance(app)
                    .importCloudSyncSnapshot(mergeResult.veneraSourcesSnapshot, overwriteExisting = true)
            }.getOrDefault(0)
            val legadoRestored = runCatching {
                com.squartor.reader.novel.LegadoSourceRepository
                    .getInstance(app)
                    .importCloudSyncSnapshot(mergeResult.legadoSourcesSnapshot, overwriteExisting = true)
            }.getOrDefault(0)

            // 2. Restore online browse preferences & search history
            importOnlineBrowsePrefsJson(app, mergeResult.onlineBrowsePrefs)

            // 3. Restore ReadingStyle & TtsSettings
            if (mergeResult.styleChanged && mergeResult.style != null) {
                styleSaveJob?.cancel()
                pendingStyleToSave = null
                _style.value = mergeResult.style
                val appliedTs = mergeResult.styleUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                repository.saveStyle(mergeResult.style, updatedAtMillis = appliedTs, touchTimestamp = true)
            }
            if (mergeResult.ttsSettingsChanged && mergeResult.ttsSettings != null) {
                _ttsSettings.value = mergeResult.ttsSettings
                val appliedTs = mergeResult.ttsSettingsUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                repository.saveTtsSettings(mergeResult.ttsSettings, updatedAtMillis = appliedTs, touchTimestamp = true)
            }

            // 4. Restore shelves, books (including reconstructed online books), and reading stats
            if (mergeResult.shelvesChanged) {
                _shelves.value = mergeResult.shelves
                repository.saveShelves(mergeResult.shelves)
            }
            if (mergeResult.booksChanged) {
                val prevCoversById = localBooks.associate { it.id to it.coverPath }
                booksSaveJob?.cancel()
                pendingBooksToSave = null
                _books.value = mergeResult.books
                repository.saveBooksSync(mergeResult.books)
                for (b in mergeResult.books) {
                    val prevPath = prevCoversById[b.id]
                    if (b.coverPath != prevPath && !b.coverPath.isNullOrBlank()) {
                        com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(b.id, prevPath)
                        runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(b) }
                    }
                }
            }
            if (mergeResult.readingStatsChanged) {
                synchronized(readingStatsLock) {
                    _readingStats.value = mergeResult.readingStats
                    _dailyReadingTotals.value = AppViewModel.computeDailyTotals(mergeResult.readingStats)
                }
                repository.saveReadingStats(mergeResult.readingStats, synchronous = true)
            }
            if (mergeResult.recentTransientBooksChanged && mergeResult.recentTransientBooks != null) {
                _recentTransientBooks.value = mergeResult.recentTransientBooks
                persistRecentTransientBooks(mergeResult.recentTransientBooks)
            }

            // 5. Persist unmatched remote local books so re-importing local books later automatically
            //    backfills their reading progress, 在读/已读完 state, shelves, and readingStats!
            val pendingBackfillCount = if (mergeResult.unmatchedRemoteLocalBooks.isNotEmpty()) {
                repository.mergeAndSavePendingCloudBooks(mergeResult.unmatchedRemoteLocalBooks)
            } else {
                repository.loadPendingCloudBooks().size
            }

            // 6. Lazily hydrate covers for newly reconstructed / missing-cover online books (shelf + recent transient)
            val missingShelfOnlineBooks = mergeResult.books.filter { book ->
                (book.id in mergeResult.addedOnlineBookIds || book.hasMissingOnlineCover())
            }
            val missingTransientOnlineBooks = _recentTransientBooks.value.filter { it.hasMissingOnlineCover() }
            if (missingShelfOnlineBooks.isNotEmpty() || missingTransientOnlineBooks.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    restoreReconstructedOnlineCoversImpl(
                        books = missingShelfOnlineBooks,
                        transientBooks = missingTransientOnlineBooks,
                    )
                }
            }

            val updatedSettings = _cloudSyncSettings.value.copy(
                enabled = true,
                lastDownloadAtMillis = System.currentTimeMillis(),
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            markCloudSyncSucceeded()
            _errorMessage.value = null

            val summaryParts = mutableListOf<String>()
            if (mergeResult.styleChanged || mergeResult.ttsSettingsChanged) summaryParts.add("应用设置")
            if (veneraRestored > 0 || legadoRestored > 0) summaryParts.add("书源与 Cookie")
            if (mergeResult.booksChanged || mergeResult.readingStatsChanged) summaryParts.add("进度与统计")
            val baseMsg = if (summaryParts.isNotEmpty()) {
                "已从云端同步：${summaryParts.joinToString("、")}"
            } else {
                "已从云端同步最新数据"
            }
            _syncFeedbackMessage.value = if (pendingBackfillCount > 0) {
                "$baseMsg（另有 $pendingBackfillCount 本本地书进度待导入后自动回填）"
            } else {
                baseMsg
            }
        } catch (t: Throwable) {
            _cloudSyncFailed.value = true
            _errorMessage.value = t.message ?: "下载同步数据失败"
        } finally {
            _isSyncing.value = false
        }
    }
}

private fun exportOnlineBrowsePrefsJson(context: android.content.Context): org.json.JSONObject {
    return org.json.JSONObject().apply {
        put("browseMode", com.squartor.reader.ui.screens.loadSavedOnlineBrowseMode(context).name)
        put("viewMode", com.squartor.reader.ui.screens.loadSavedOnlineViewMode(context).name)
        put("browseFlow", com.squartor.reader.ui.screens.loadSavedOnlineFeedBrowseFlow(context).name)
        com.squartor.reader.ui.screens.loadSavedComicSourceKey(context)?.let { put("comicSourceKey", it) }
        com.squartor.reader.ui.screens.loadSavedNovelSourceUrl(context)?.let { put("novelSourceUrl", it) }
        val history = com.squartor.reader.ui.screens.loadOnlineSearchHistory(context)
        if (history.isNotEmpty()) {
            put("searchHistory", org.json.JSONArray(history))
        }
    }
}

private fun importOnlineBrowsePrefsJson(context: android.content.Context, prefsObj: org.json.JSONObject?) {
    if (prefsObj == null || prefsObj.length() == 0) return
    runCatching {
        val browseModeRaw = prefsObj.optString("browseMode", "")
        if (browseModeRaw == com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel.name) {
            com.squartor.reader.ui.screens.saveOnlineBrowseMode(
                context,
                com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel,
            )
        } else if (browseModeRaw == com.squartor.reader.ui.screens.OnlineBrowseMode.Comic.name) {
            com.squartor.reader.ui.screens.saveOnlineBrowseMode(
                context,
                com.squartor.reader.ui.screens.OnlineBrowseMode.Comic,
            )
        }
        val viewModeRaw = prefsObj.optString("viewMode", "")
        if (viewModeRaw == com.squartor.reader.ui.screens.OnlineComicViewMode.List.name) {
            com.squartor.reader.ui.screens.saveOnlineViewMode(
                context,
                com.squartor.reader.ui.screens.OnlineComicViewMode.List,
            )
        } else if (viewModeRaw == com.squartor.reader.ui.screens.OnlineComicViewMode.Grid3.name) {
            com.squartor.reader.ui.screens.saveOnlineViewMode(
                context,
                com.squartor.reader.ui.screens.OnlineComicViewMode.Grid3,
            )
        }
        val flowRaw = prefsObj.optString("browseFlow", "")
        if (flowRaw == com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll.name) {
            com.squartor.reader.ui.screens.saveOnlineFeedBrowseFlow(
                context,
                com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll,
            )
        } else if (flowRaw == com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged.name) {
            com.squartor.reader.ui.screens.saveOnlineFeedBrowseFlow(
                context,
                com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged,
            )
        }
        val comicKey = prefsObj.optString("comicSourceKey", "").trim()
        if (comicKey.isNotEmpty()) {
            com.squartor.reader.ui.screens.saveComicSourceKey(context, comicKey)
        }
        val novelUrl = prefsObj.optString("novelSourceUrl", "").trim()
        if (novelUrl.isNotEmpty()) {
            com.squartor.reader.ui.screens.saveNovelSourceUrl(context, novelUrl)
        }
        val histArr = prefsObj.optJSONArray("searchHistory")
        if (histArr != null && histArr.length() > 0) {
            val merged = buildList {
                for (i in 0 until histArr.length()) {
                    val s = histArr.optString(i, "").trim()
                    if (s.isNotEmpty() && !contains(s)) add(s)
                }
                for (local in com.squartor.reader.ui.screens.loadOnlineSearchHistory(context)) {
                    if (local.isNotBlank() && !contains(local)) add(local)
                }
            }.take(12)
            com.squartor.reader.ui.screens.saveOnlineSearchHistory(context, merged)
        }
    }
}

internal fun BookEntry.hasMissingOnlineCover(): Boolean {
    val hasRemoteCoverUrl = !remoteComicMeta?.coverUrl.isNullOrBlank() || !remoteNovelMeta?.coverUrl.isNullOrBlank()
    if (!hasRemoteCoverUrl) return false
    val path = coverPath?.trim().orEmpty()
    return path.isEmpty() || !File(path).isFile
}

internal suspend fun AppViewModel.restoreReconstructedOnlineCoversImpl(
    books: List<BookEntry>,
    transientBooks: List<BookEntry> = emptyList(),
) {
    if (books.isEmpty() && transientBooks.isEmpty()) return
    val app = getApplication<android.app.Application>()
    val veneraRepo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(app)
    val legadoRepo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(app)
    val transientCoversRoot = File(app.filesDir, "transient_covers")

    suspend fun downloadCoverForBook(book: BookEntry, isTransient: Boolean): String? {
        if (!book.coverPath.isNullOrBlank() && File(book.coverPath).isFile) return null
        val dir = if (isTransient) {
            File(transientCoversRoot, book.id)
        } else {
            book.bookDir.takeIf { it.isNotBlank() }?.let { File(it) }
                ?: File(File(app.filesDir, "books"), book.id)
        }
        val coverFile = File(dir, "cover.jpg")
        if (coverFile.isFile && coverFile.length() > 64L) {
            return coverFile.absolutePath
        }
        val saved = when {
            book.remoteComicMeta != null && book.remoteComicMeta.coverUrl.isNotBlank() -> {
                runCatching {
                    veneraRepo.downloadCoverToFile(
                        sourceKey = book.remoteComicMeta.sourceKey,
                        coverUrl = book.remoteComicMeta.coverUrl,
                        destFile = coverFile,
                    )
                }.getOrDefault(false)
            }
            book.remoteNovelMeta != null && book.remoteNovelMeta.coverUrl.isNotBlank() -> {
                runCatching {
                    val bmp = legadoRepo.loadCoverBitmap(
                        sourceUrl = book.remoteNovelMeta.sourceUrl,
                        coverUrl = book.remoteNovelMeta.coverUrl,
                    )
                    if (bmp != null && !bmp.isRecycled) {
                        coverFile.parentFile?.mkdirs()
                        coverFile.outputStream().use { out ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        coverFile.exists() && coverFile.length() > 64L
                    } else {
                        false
                    }
                }.getOrDefault(false)
            }
            else -> false
        }
        return if (saved && coverFile.exists()) coverFile.absolutePath else null
    }

    val shelfCoverUpdates = HashMap<String, String>()
    for (book in books) {
        downloadCoverForBook(book, isTransient = false)?.let { path ->
            shelfCoverUpdates[book.id] = path
        }
    }
    if (shelfCoverUpdates.isNotEmpty()) {
        val updatedBooks = ArrayList<BookEntry>(shelfCoverUpdates.size)
        val updatedList = synchronized(patchLock) {
            val current = consumePendingPatchesLocked(_books.value)
            current.map { b ->
                val path = shelfCoverUpdates[b.id]
                if (path != null && (b.coverPath.isNullOrBlank() || !File(b.coverPath).isFile)) {
                    b.copy(coverPath = path).also { updatedBooks.add(it) }
                } else {
                    b
                }
            }.also { _books.value = it }
        }
        for (ub in updatedBooks) {
            runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(ub) }
        }
        persistBooksAsync(updatedList)
    }

    val transientCoverUpdates = HashMap<String, String>()
    for (book in transientBooks) {
        downloadCoverForBook(book, isTransient = true)?.let { path ->
            transientCoverUpdates[book.id] = path
        }
    }
    if (transientCoverUpdates.isNotEmpty()) {
        val updatedTransientEntries = ArrayList<BookEntry>(transientCoverUpdates.size)
        val currentTransient = _recentTransientBooks.value
        val nextTransient = currentTransient.map { b ->
            val path = transientCoverUpdates[b.id]
            if (path != null && (b.coverPath.isNullOrBlank() || !File(b.coverPath).isFile)) {
                b.copy(coverPath = path).also { updatedTransientEntries.add(it) }
            } else {
                b
            }
        }
        for (ut in updatedTransientEntries) {
            runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(ut) }
        }
        if (updatedTransientEntries.isNotEmpty()) {
            _recentTransientBooks.value = nextTransient
            persistRecentTransientBooks(nextTransient)
            val active = _transientOnlineBook.value
            val activePath = active?.id?.let { transientCoverUpdates[it] }
            if (active != null && activePath != null && (active.coverPath.isNullOrBlank() || !File(active.coverPath).isFile)) {
                _transientOnlineBook.value = active.copy(coverPath = activePath)
            }
        }
    }
}

internal fun AppViewModel.clearCacheImpl() {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            var snapshotChanged = false
            val snapshot = synchronized(patchLock) {
                val current = _books.value
                val patched = consumePendingPatchesLocked(current)
                if (patched !== current) {
                    _books.value = patched
                    snapshotChanged = true
                }
                patched
            }
            val allowOrphanCleanup = !_loading.value && booksIndexValid && _errorMessage.value == null
            repository.clearCache(
                validBooks = snapshot,
                allowOrphanCleanup = allowOrphanCleanup,
                preservePickerCaches = _importInProgress.value,
            )
            // 顺手清理已经改成引用原文件但磁盘仍残留的旧副本，无需额外入口
            var reclaimedExtraBytes = 0L
            if (allowOrphanCleanup) {
                val reclaim = repository.reclaimRedundantManagedCopies(snapshot, commitInPlace = false)
                if (reclaim.reclaimedBookCount > 0) {
                    val updatedById = reclaim.updatedBooks.associateBy { it.id }
                    val merged = synchronized(patchLock) {
                        val latestPatched = consumePendingPatchesLocked(_books.value)
                        latestPatched.map { cur ->
                            val upd = updatedById[cur.id] ?: return@map cur
                            cur.copy(
                                sourcePath = upd.sourcePath,
                                sourceUri = upd.sourceUri,
                                storageMode = upd.storageMode,
                                fileSizeBytes = upd.fileSizeBytes,
                            )
                        }.also { _books.value = it }
                    }
                    booksSaveJob?.cancel()
                    pendingBooksToSave = null
                    if (repository.commitReclaimedCopiesAndDeleteFiles(merged, reclaim.localCopiesToDelete)) {
                        reclaimedExtraBytes = reclaim.reclaimedBytes
                    }
                } else if (snapshotChanged) {
                    persistBooksAsync(snapshot)
                }
            }
            val latestBooks = _books.value
            _storageStats.value = repository.calculateStorageStats(latestBooks)
            AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
            _errorMessage.value = null
            _storageFeedbackMessage.value = if (reclaimedExtraBytes > 0L) {
                "缓存已清理，额外释放 ${StorageStats.formatBytes(reclaimedExtraBytes)}"
            } else {
                "缓存已清理"
            }
        } catch (t: Throwable) {
            _errorMessage.value = "清理缓存失败：${t.message ?: "未知错误"}"
        }
    }
}

internal fun AppViewModel.relinkManagedCopiesFromSafTreeImpl(treeUri: Uri) {
    runManagedCopyOperationImpl(
        initialProgress = "正在扫描文件夹…",
        actionVerb = "找回",
        emptyMismatchHint = { remaining ->
            "这个文件夹里没找到对应的书（还剩 $remaining 本）"
        },
        errorPrefix = "扫描文件夹失败",
    ) { snapshot, onProgress ->
        repository.relinkManagedCopiesFromSafTree(
            books = snapshot,
            treeUri = treeUri,
            onProgress = onProgress,
        )
    }
}

internal fun AppViewModel.autoReleaseManagedCopiesAllFilesImpl() {
    if (AppViewModel._relinkInProgressFlow.value) return
    AppViewModel._relinkInProgressFlow.value = true
    AppViewModel._relinkProgressTextFlow.value = "正在全盘查找原书…"
    _storageFeedbackMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            var snapshotChanged = false
            val snapshot = synchronized(patchLock) {
                val current = _books.value
                val patched = consumePendingPatchesLocked(current)
                if (patched !== current) {
                    _books.value = patched
                    snapshotChanged = true
                }
                patched
            }
            val result = repository.autoReleaseManagedCopiesAllFiles(
                books = snapshot,
                onProgress = { msg -> AppViewModel._relinkProgressTextFlow.value = msg },
            )
            val totalReleased = result.relinkedCount + result.movedToPublicCount
            if (totalReleased > 0) {
                val updatedById = result.updatedBooks.associateBy { it.id }
                val merged = synchronized(patchLock) {
                    val latestPatched = consumePendingPatchesLocked(_books.value)
                    latestPatched.map { current ->
                        val updated = updatedById[current.id] ?: return@map current
                        val mergedChapters = if (current.chapters.size == updated.chapters.size) {
                            updated.chapters.mapIndexed { idx, ch ->
                                ch.copy(cachedPageCount = current.chapters[idx].cachedPageCount)
                            }
                        } else {
                            updated.chapters
                        }
                        current.copy(
                            sourcePath = updated.sourcePath,
                            sourceUri = updated.sourceUri,
                            storageMode = updated.storageMode,
                            fileSizeBytes = updated.fileSizeBytes,
                            chapters = mergedChapters,
                        )
                    }.also { _books.value = it }
                }
                booksSaveJob?.cancel()
                pendingBooksToSave = null
                val committed = repository.commitReclaimedCopiesAndDeleteFiles(
                    booksToSave = merged,
                    localCopiesToDelete = result.localCopiesToDelete,
                )
                if (committed) {
                    val detailParts = buildList {
                        if (result.relinkedCount > 0) add("找到 ${result.relinkedCount} 本原书")
                        if (result.movedToPublicCount > 0) add("${result.movedToPublicCount} 本已移至 ${result.publicFolderLabel}")
                    }.joinToString("，")
                    _storageFeedbackMessage.value =
                        "已释放 ${StorageStats.formatBytes(result.reclaimedBytes)}（$detailParts）"
                    _errorMessage.value = null
                } else {
                    _errorMessage.value = "保存书籍索引失败，已保留原文件"
                }
            } else {
                if (snapshotChanged) {
                    persistBooksAsync(snapshot)
                }
                _storageFeedbackMessage.value = if (result.totalManagedTargets == 0) {
                    "应用内已无待释放的书籍"
                } else {
                    "释放失败，请检查文件访问权限"
                }
                _errorMessage.value = null
            }
            val latestBooks = _books.value
            _storageStats.value = repository.calculateStorageStats(latestBooks)
            AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
        } catch (t: Throwable) {
            _errorMessage.value = "释放应用内书籍失败：${t.message ?: "未知错误"}"
        } finally {
            AppViewModel._relinkInProgressFlow.value = false
            AppViewModel._relinkProgressTextFlow.value = null
        }
    }
}

private fun AppViewModel.runManagedCopyOperationImpl(
    initialProgress: String,
    actionVerb: String,
    emptyMismatchHint: (remaining: Int) -> String,
    errorPrefix: String,
    operation: (snapshot: List<BookEntry>, onProgress: (String) -> Unit) -> com.squartor.reader.data.RelinkSafTreeResult,
) {
    if (AppViewModel._relinkInProgressFlow.value) return
    AppViewModel._relinkInProgressFlow.value = true
    AppViewModel._relinkProgressTextFlow.value = initialProgress
    _storageFeedbackMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            var snapshotChanged = false
            val snapshot = synchronized(patchLock) {
                val current = _books.value
                val patched = consumePendingPatchesLocked(current)
                if (patched !== current) {
                    _books.value = patched
                    snapshotChanged = true
                }
                patched
            }
            val result = operation(snapshot) { msg ->
                AppViewModel._relinkProgressTextFlow.value = msg
            }
            if (result.matchedCount > 0) {
                val updatedById = result.updatedBooks.associateBy { it.id }
                val merged = synchronized(patchLock) {
                    val latestPatched = consumePendingPatchesLocked(_books.value)
                    latestPatched.map { current ->
                        val updated = updatedById[current.id] ?: return@map current
                        val mergedChapters = if (current.chapters.size == updated.chapters.size) {
                            updated.chapters.mapIndexed { idx, ch ->
                                ch.copy(cachedPageCount = current.chapters[idx].cachedPageCount)
                            }
                        } else {
                            updated.chapters
                        }
                        current.copy(
                            sourcePath = updated.sourcePath,
                            sourceUri = updated.sourceUri,
                            storageMode = updated.storageMode,
                            fileSizeBytes = updated.fileSizeBytes,
                            chapters = mergedChapters,
                        )
                    }.also { _books.value = it }
                }
                booksSaveJob?.cancel()
                pendingBooksToSave = null
                val committed = repository.commitReclaimedCopiesAndDeleteFiles(
                    booksToSave = merged,
                    localCopiesToDelete = result.localCopiesToDelete,
                )
                if (committed) {
                    val suffix = if (result.unmatchedCount > 0) "；剩余 ${result.unmatchedCount} 本" else ""
                    _storageFeedbackMessage.value =
                        "已${actionVerb} ${result.matchedCount} 本书，释放 ${StorageStats.formatBytes(result.reclaimedBytes)} 空间$suffix"
                    _errorMessage.value = null
                } else {
                    _errorMessage.value = "保存书籍索引失败，已保留内部副本"
                }
            } else {
                if (snapshotChanged) {
                    persistBooksAsync(snapshot)
                }
                _storageFeedbackMessage.value = if (result.totalManagedTargets == 0) {
                    "当前没有需要释放的内部书籍副本"
                } else {
                    emptyMismatchHint(result.totalManagedTargets)
                }
                _errorMessage.value = null
            }
            val latestBooks = _books.value
            _storageStats.value = repository.calculateStorageStats(latestBooks)
            AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
        } catch (t: Throwable) {
            _errorMessage.value = "$errorPrefix：${t.message ?: "未知错误"}"
        } finally {
            AppViewModel._relinkInProgressFlow.value = false
            AppViewModel._relinkProgressTextFlow.value = null
        }
    }
}

internal fun AppViewModel.reclaimRedundantManagedCopiesImpl() {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            var snapshotChanged = false
            val snapshot = synchronized(patchLock) {
                val current = _books.value
                val patched = consumePendingPatchesLocked(current)
                if (patched !== current) {
                    _books.value = patched
                    snapshotChanged = true
                }
                patched
            }
            val result = repository.reclaimRedundantManagedCopies(snapshot, commitInPlace = false)
            if (result.reclaimedBookCount > 0) {
                val updatedById = result.updatedBooks.associateBy { it.id }
                val merged = synchronized(patchLock) {
                    val latestPatched = consumePendingPatchesLocked(_books.value)
                    latestPatched.map { current ->
                        val updated = updatedById[current.id] ?: return@map current
                        val mergedChapters = if (current.chapters.size == updated.chapters.size) {
                            updated.chapters.mapIndexed { idx, ch ->
                                ch.copy(cachedPageCount = current.chapters[idx].cachedPageCount)
                            }
                        } else {
                            updated.chapters
                        }
                        current.copy(
                            sourcePath = updated.sourcePath,
                            sourceUri = updated.sourceUri,
                            storageMode = updated.storageMode,
                            fileSizeBytes = updated.fileSizeBytes,
                            chapters = mergedChapters,
                        )
                    }.also { _books.value = it }
                }
                booksSaveJob?.cancel()
                pendingBooksToSave = null
                val committed = repository.commitReclaimedCopiesAndDeleteFiles(
                    booksToSave = merged,
                    localCopiesToDelete = result.localCopiesToDelete,
                )
                if (committed) {
                    _storageFeedbackMessage.value =
                        "已释放 ${result.reclaimedBookCount} 本冗余副本（${StorageStats.formatBytes(result.reclaimedBytes)}）"
                    _errorMessage.value = null
                } else {
                    _errorMessage.value = "保存书籍索引失败，已保留本地副本"
                }
            } else {
                if (snapshotChanged) {
                    persistBooksAsync(snapshot)
                }
                _storageFeedbackMessage.value = "未发现可直接释放的冗余副本，可使用上方「关联本地书库文件夹」批量释放"
                _errorMessage.value = null
            }
            val latestBooks = _books.value
            _storageStats.value = repository.calculateStorageStats(latestBooks)
            AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
        } catch (t: Throwable) {
            _errorMessage.value = "释放冗余副本失败：${t.message ?: "未知错误"}"
        }
    }
}

internal fun resolveCohesiveFolderSeriesOverride(
    books: List<BookEntry>,
    sourceFolderName: String?,
): String? {
    if (books.size < 2) return null
    val rawFolder = sourceFolderName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val lowerFolder = rawFolder.lowercase()
    val genericNames = setOf(
        "小说", "轻小说", "电子书", "书库", "书架", "书籍", "文档", "下载", "临时", "新建文件夹",
        "books", "book", "novel", "novels", "lightnovel", "lightnovels",
        "download", "downloads", "documents", "document", "epub", "txt",
        "files", "1", "所选文件夹", "sq_folder_preview",
    )
    if (lowerFolder in genericNames) return null
    val cleanedFolder = cleanFolderSeriesName(rawFolder)
    val folderKey = normalizeSeriesKey(cleanedFolder)
    if (folderKey.length < 2) return null

    val titleCounts = HashMap<String, Int>()
    val titleLabels = HashMap<String, String>()
    val authorCounts = HashMap<String, Int>()
    val folderPrefix = folderKey.take(4)
    var folderPrefixMatches = 0

    fun normalizeAuthorKey(raw: String): String =
        raw.lowercase()
            .replace("見", "见")
            .replace("書", "书")
            .replace("東", "东")
            .replace("國", "国")
            .replace(Regex("""[\s·・,，.。()（）\[\]【】]+"""), "")

    for (b in books) {
        val base = normalizeSeriesBaseTitle(b.title)
        val key = normalizeSeriesKey(base)
        if (key.isNotEmpty()) {
            titleCounts[key] = (titleCounts[key] ?: 0) + 1
            titleLabels.putIfAbsent(key, base)
            if (folderPrefix.length >= 2 && key.startsWith(folderPrefix)) {
                folderPrefixMatches++
            }
        }
        val aKey = normalizeAuthorKey(b.author)
        if (aKey.isNotEmpty() && aKey != "未知作者" && aKey != "佚名") {
            authorCounts[aKey] = (authorCounts[aKey] ?: 0) + 1
        }
    }

    val topTitleEntry = titleCounts.maxByOrNull { it.value }
    val topTitleCount = topTitleEntry?.value ?: 0
    val topAuthorCount = authorCounts.maxOfOrNull { it.value } ?: 0

    val isCohesive = (topTitleCount >= 2 && topTitleCount * 2 >= books.size) ||
        (topAuthorCount >= 2 && topAuthorCount * 5 >= books.size * 3) ||
        (folderPrefixMatches >= 2 && folderPrefixMatches * 2 >= books.size)
    if (!isCohesive) return null

    val candidateLabel = topTitleEntry?.key?.let { titleLabels[it] }
    return if (topTitleCount >= 2 && !candidateLabel.isNullOrBlank()) {
        candidateLabel
    } else {
        cleanedFolder
    }
}

private fun AppViewModel.storeImportedBooksBatchImpl(
    books: List<BookEntry>,
    sessionToken: Int,
    sourceFolderName: String? = null,
    targetShelfName: String? = null,
): List<BookEntry> {
    if (books.isEmpty()) return emptyList()
    val normalizedTargetShelf = targetShelfName?.trim()?.takeIf {
        it.isNotEmpty() && it != DEFAULT_SHELF_NAME
    }
    val acceptedRaw = mutableListOf<BookEntry>()
    val skippedDups = mutableListOf<BookEntry>()
    val reassignedExistingIds = mutableSetOf<String>()
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val existingByContentKey = HashMap<String, MutableList<BookEntry>>(currentBooks.size * 2)
        val existingBySourceKey = HashMap<String, BookEntry>(currentBooks.size * 2)
        for (existing in currentBooks) {
            existingByContentKey.getOrPut(BookRepository.duplicateKey(existing)) { mutableListOf() }.add(existing)
            for (srcKey in BookRepository.externalSourceLocationKeys(existing)) {
                existingBySourceKey.putIfAbsent(srcKey, existing)
            }
        }
        val acceptedByContentKey = HashMap<String, MutableList<BookEntry>>()
        val acceptedSourceKeys = HashSet<String>()
        for (book in books) {
            val contentKey = BookRepository.duplicateKey(book)
            val srcKeys = BookRepository.externalSourceLocationKeys(book)
            val existingMatch = srcKeys.firstNotNullOfOrNull { existingBySourceKey[it] }
                ?: existingByContentKey[contentKey]?.firstOrNull { BookRepository.areDuplicateBooks(it, book) }
            val duplicateInBatch = srcKeys.any { it in acceptedSourceKeys } ||
                acceptedByContentKey[contentKey]?.any { BookRepository.areDuplicateBooks(it, book) } == true
            if (existingMatch == null && !duplicateInBatch) {
                val staged = if (normalizedTargetShelf != null) book.copy(shelfName = normalizedTargetShelf) else book
                acceptedRaw.add(staged)
                acceptedByContentKey.getOrPut(contentKey) { mutableListOf() }.add(staged)
                acceptedSourceKeys.addAll(srcKeys)
            } else {
                skippedDups.add(book)
                if (existingMatch != null && normalizedTargetShelf != null && existingMatch.shelfName == null) {
                    reassignedExistingIds.add(existingMatch.id)
                }
            }
        }
    }
    val keptDirs = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).mapNotNullTo(HashSet()) { b ->
            b.bookDir.takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() }
        }
    }
    for (dup in skippedDups) {
        val dupDir = dup.bookDir.takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() }
        if (dupDir == null || dupDir !in keptDirs) {
            repository.deleteBookFiles(dup)
        }
    }
    if (acceptedRaw.isEmpty() && reassignedExistingIds.isEmpty()) return emptyList()

    val cohesiveSeries = resolveCohesiveFolderSeriesOverride(acceptedRaw, sourceFolderName)
    val acceptedGrouped = if (cohesiveSeries != null) {
        acceptedRaw.map { b ->
            if (b.seriesOverride.isNullOrBlank()) b.copy(seriesOverride = cohesiveSeries) else b
        }
    } else {
        acceptedRaw
    }

    // Automatically backfill reading progress, 在读/已读完 state, shelves, ratings, and readingStats
    // from any previously downloaded WebDAV cloud sync records waiting for local re-import!
    val statsBeforeBackfill = synchronized(readingStatsLock) { _readingStats.value }
    val backfill = runCatching {
        repository.applyPendingCloudBackfill(
            importedBooks = acceptedGrouped,
            currentStats = statsBeforeBackfill,
        )
    }.getOrNull()
    val accepted = backfill?.books ?: acceptedGrouped
    if (backfill != null && backfill.readingStatsChanged) {
        synchronized(readingStatsLock) {
            _readingStats.value = backfill.readingStats
            _dailyReadingTotals.value = AppViewModel.computeDailyTotals(backfill.readingStats)
        }
        repository.saveReadingStats(backfill.readingStats, synchronous = true)
    }
    if (backfill != null && backfill.discoveredShelves.isNotEmpty()) {
        ensureCustomShelves(backfill.discoveredShelves)
    }

    val updatedExisting = mutableListOf<BookEntry>()
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value).map { book ->
            if (normalizedTargetShelf != null && book.id in reassignedExistingIds) {
                book.copy(shelfName = normalizedTargetShelf).also { updatedExisting.add(it) }
            } else {
                book
            }
        }
        val arrSeq = importArrivalSeq.incrementAndGet()
        val arrivedIds = HashSet<String>(accepted.size + updatedExisting.size).apply {
            accepted.forEach { add(it.id) }
            updatedExisting.forEach { add(it.id) }
        }
        _recentImportArrival.value = BookImportArrival(
            seq = arrSeq,
            bookIds = arrivedIds,
        )
        _books.value = accepted + currentBooks
    }
    arrivalClearJob?.cancel()
    val clearSeq = _recentImportArrival.value.seq
    arrivalClearJob = viewModelScope.launch {
        delay(1800L)
        if (_recentImportArrival.value.seq == clearSeq && importSessionSeq.get() == sessionToken) {
            _recentImportArrival.value = BookImportArrival()
        }
    }
    return accepted + updatedExisting
}

internal fun AppViewModel.deduplicateBooksWithStatsImpl(
    books: List<BookEntry>,
    readingStats: Map<String, Map<String, Int>>,
): Pair<List<BookEntry>, Map<String, Map<String, Int>>> {
    if (books.size <= 1) return books to readingStats
    val parent = IntArray(books.size) { it }
    fun find(x: Int): Int {
        var cur = x
        while (parent[cur] != cur) {
            parent[cur] = parent[parent[cur]]
            cur = parent[cur]
        }
        return cur
    }
    fun union(a: Int, b: Int) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) {
            if (ra < rb) parent[rb] = ra else parent[ra] = rb
        }
    }
    val bySourceKey = HashMap<String, Int>(books.size * 2)
    val byContentKey = HashMap<String, MutableList<Int>>(books.size * 2)
    for (i in books.indices) {
        val book = books[i]
        for (srcKey in BookRepository.externalSourceLocationKeys(book)) {
            val prev = bySourceKey.putIfAbsent(srcKey, i)
            if (prev != null) union(prev, i)
        }
        val contentKey = BookRepository.duplicateKey(book)
        val bucket = byContentKey.getOrPut(contentKey) { mutableListOf() }
        for (prevIdx in bucket) {
            if (BookRepository.areDuplicateBooks(books[prevIdx], book)) {
                union(prevIdx, i)
            }
        }
        bucket.add(i)
    }
    val groupedIndices = LinkedHashMap<Int, MutableList<Int>>()
    for (i in books.indices) {
        groupedIndices.getOrPut(find(i)) { mutableListOf() }.add(i)
    }
    if (groupedIndices.size == books.size) {
        return books to readingStats
    }

    fun bookKeepScore(book: BookEntry): Long {
        var score = 0L
        val sourceReadable = book.sourcePath.isNotBlank() && File(book.sourcePath).let { it.exists() && it.canRead() }
        if (sourceReadable) score += 1_000_000_000L
        if (!book.coverPath.isNullOrBlank() && File(book.coverPath).exists()) {
            score += if (book.coverPath.contains("custom_cover")) 200_000_000L else 50_000_000L
        }
        if (book.storageMode == BookStorageMode.MANAGED_COPY) score += 10_000_000L
        if (book.lastReadAtMillis != null) score += 5_000_000L
        score += (book.progress * 1_000_000.0).toLong()
        score += book.bookmarks.size * 10_000L
        return score
    }

    val result = mutableListOf<BookEntry>()
    val dropped = mutableListOf<BookEntry>()
    val nextStats = LinkedHashMap<String, Map<String, Int>>(readingStats)
    var statsChanged = false

    for ((_, indices) in groupedIndices) {
        if (indices.size == 1) {
            result.add(books[indices[0]])
            continue
        }
        val group = indices.map { books[it] }
        val winner = group.maxWithOrNull(
            compareBy<BookEntry> { bookKeepScore(it) }
                .thenBy { it.lastReadAtMillis ?: 0L }
                .thenBy { it.progress },
        ) ?: group.first()

        val progressDonor = group.maxWithOrNull(
            compareBy<BookEntry> { it.progress }
                .thenBy { it.lastReadAtMillis ?: 0L },
        ) ?: winner

        val mergedBookmarks = LinkedHashMap<String, BookBookmark>()
        for (b in group) {
            for (bm in b.bookmarks) {
                if (bm.id.isNotEmpty()) mergedBookmarks[bm.id] = bm
            }
        }
        val resolvedCover = group.firstOrNull {
            !it.coverPath.isNullOrBlank() && it.coverPath.contains("custom_cover") && File(it.coverPath).exists()
        }?.coverPath ?: winner.coverPath ?: group.firstNotNullOfOrNull { b ->
            b.coverPath?.takeIf { File(it).exists() }
        }
        val resolvedShelf = winner.shelfName ?: group.firstNotNullOfOrNull { it.shelfName }
        val winnerNaturalKey = normalizeSeriesKey(normalizeSeriesBaseTitle(winner.title))
        val resolvedSeries = winner.seriesOverride?.takeIf {
            it.isNotBlank() && it != com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED
        } ?: group.firstNotNullOfOrNull { candidate ->
            candidate.seriesOverride?.trim()?.takeIf { s ->
                s.isNotEmpty() &&
                    s != com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED &&
                    (winnerNaturalKey.isEmpty() || normalizeSeriesKey(normalizeSeriesBaseTitle(s)) == winnerNaturalKey)
            }
        } ?: winner.seriesOverride
        val resolvedSeriesOrder = winner.seriesOrder ?: group.firstNotNullOfOrNull { it.seriesOrder }
        val resolvedLastRead = group.mapNotNull { it.lastReadAtMillis }.maxOrNull()

        val mergedWinner = winner.copy(
            coverPath = resolvedCover,
            currentChapterIndex = progressDonor.currentChapterIndex,
            currentPage = progressDonor.currentPage,
            pageCount = progressDonor.pageCount,
            progress = progressDonor.progress,
            lastReadAtMillis = resolvedLastRead,
            shelfName = resolvedShelf,
            seriesOverride = resolvedSeries,
            seriesOrder = resolvedSeriesOrder,
            bookmarks = mergedBookmarks.values.sortedByDescending { it.createdAtMillis },
        )
        result.add(mergedWinner)

        val winnerDayStats = LinkedHashMap<String, Int>(nextStats[mergedWinner.id] ?: emptyMap())
        for (b in group) {
            if (b.id != mergedWinner.id) {
                dropped.add(b)
                val dupDayStats = nextStats.remove(b.id)
                if (dupDayStats != null) {
                    for ((day, sec) in dupDayStats) {
                        winnerDayStats[day] = maxOf(winnerDayStats[day] ?: 0, sec)
                    }
                    statsChanged = true
                }
            }
        }
        if (winnerDayStats.isNotEmpty()) {
            nextStats[mergedWinner.id] = winnerDayStats
        }
    }

    if (dropped.isNotEmpty()) {
        val keptDirs = result.mapNotNullTo(HashSet()) { b ->
            b.bookDir.takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() }
        }
        repository.saveBooksSync(result)
        if (statsChanged) {
            repository.saveReadingStats(nextStats)
        }
        for (dup in dropped) {
            val dupDir = dup.bookDir.takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() }
            if (dupDir != null && dupDir !in keptDirs) {
                repository.deleteBookFiles(dup)
            }
        }
    }
    return result to nextStats
}

private fun AppViewModel.finishImportBannerImpl(
    detail: String,
    failed: Boolean,
    total: Int,
    sessionToken: Int,
) {
    if (importSessionSeq.get() != sessionToken) return
    importClearJob?.cancel()
    if (failed) {
        _importInProgress.value = false
        _importJustCompleted.value = false
        _importProgress.value = 0f
        _importActivity.value = ImportActivity(
            title = "导入失败",
            detail = detail,
            active = false,
            failed = true,
            current = total,
            total = total,
            smoothProgress = 0f,
        )
        importClearJob = viewModelScope.launch {
            delay(1800L)
            if (importSessionSeq.get() == sessionToken) {
                _importActivity.value = null
            }
        }
    } else {
        _importProgress.value = 1.0f
        _importActivity.value = ImportActivity(
            title = "导入完成",
            detail = detail,
            active = false,
            failed = false,
            current = total,
            total = total,
            smoothProgress = 1.0f,
        )
        importClearJob = viewModelScope.launch {
            delay(120L)
            if (importSessionSeq.get() != sessionToken) return@launch
            _importInProgress.value = false
            _importJustCompleted.value = true
            delay(1500L)
            if (importSessionSeq.get() == sessionToken) {
                _importJustCompleted.value = false
                _importProgress.value = 0f
                _importActivity.value = null
            }
        }
    }
}
