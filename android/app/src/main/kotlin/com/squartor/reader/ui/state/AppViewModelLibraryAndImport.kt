package com.squartor.reader.ui.state

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.squartor.reader.data.AppContentResolverHolder
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.DEFAULT_SHELF_NAME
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

internal fun AppViewModel.cancelActiveImportImpl() {
    importSessionSeq.incrementAndGet()
    importJob?.cancel()
    importJob = null
    importClearJob?.cancel()
    importClearJob = null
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
                            if (importSessionSeq.get() != sessionToken) {
                                throw kotlinx.coroutines.CancellationException("Import cancelled")
                            }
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
            if (importSessionSeq.get() != sessionToken) {
                runCatching { repository.cleanupTransientPickerCaches(maxAgeMillis = 0L) }
                return@launch
            }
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
                repository.clearDeletedBookTombstones(accepted)
                repository.saveBooksSync(snapshotToSave)
                triggerAutoUploadCloudBooksIfEligibleImpl()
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
        } catch (ce: kotlinx.coroutines.CancellationException) {
            progressTickerJob.cancel()
            runCatching { repository.cleanupTransientPickerCaches(maxAgeMillis = 0L) }
            throw ce
        } catch (t: Throwable) {
            progressTickerJob.cancel()
            if (importSessionSeq.get() != sessionToken) return@launch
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
    val deletedAtMillis = System.currentTimeMillis()
    viewModelScope.launch(Dispatchers.IO) {
        repository.recordDeletedBookTombstones(toDelete, deletedAtMillis)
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
        hasUnsyncedCloudProgress = true
        scheduleSilentAutoCloudSyncImpl(delayMs = 1500L, minThrottleMs = 4_000L)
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
    markLocalCloudStateDirty()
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

    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        currentBooks.map { book ->
            val nextPrimary = if (book.shelfName == trimmedOld) trimmedNew else book.shelfName
            val nextExtras = book.extraShelfNames.map { if (it == trimmedOld) trimmedNew else it }.distinct()
            if (nextPrimary != book.shelfName || nextExtras != book.extraShelfNames) {
                book.copy(
                    shelfName = nextPrimary,
                    extraShelfNames = nextExtras.filterNot { it == nextPrimary },
                    metaUpdatedAtMillis = now,
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }

    activeProgressCheckpointJob?.cancel()
    booksSaveJob?.cancel()
    pendingBooksToSave = null
    val seq = booksDiskWriteSeq.incrementAndGet()
    booksSaveJob = viewModelScope.launch(Dispatchers.IO) {
        repository.saveShelves(nextShelves)
        synchronized(booksDiskWriteLock) {
            if (booksDiskWriteSeq.get() != seq) return@synchronized
            repository.saveBooksSync(nextBooks)
            lastProgressCheckpointElapsedMs = android.os.SystemClock.elapsedRealtime()
        }
    }
    markLocalCloudStateDirty()
}

internal fun AppViewModel.deleteShelfImpl(name: String) {
    val trimmed = name.trim()
    val currentShelves = _shelves.value
    if (trimmed.isEmpty() || !currentShelves.contains(trimmed)) return

    val nextShelves = currentShelves.filterNot { it == trimmed }
    _shelves.value = nextShelves

    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        currentBooks.map { book ->
            val remaining = book.allCustomShelfNames.filterNot { it == trimmed }
            if (remaining.size != book.allCustomShelfNames.size) {
                book.copy(
                    shelfName = remaining.firstOrNull(),
                    extraShelfNames = remaining.drop(1),
                    metaUpdatedAtMillis = now,
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }

    activeProgressCheckpointJob?.cancel()
    booksSaveJob?.cancel()
    pendingBooksToSave = null
    val seq = booksDiskWriteSeq.incrementAndGet()
    booksSaveJob = viewModelScope.launch(Dispatchers.IO) {
        repository.saveShelves(nextShelves)
        synchronized(booksDiskWriteLock) {
            if (booksDiskWriteSeq.get() != seq) return@synchronized
            repository.saveBooksSync(nextBooks)
            lastProgressCheckpointElapsedMs = android.os.SystemClock.elapsedRealtime()
        }
    }
    markLocalCloudStateDirty()
}

internal fun AppViewModel.moveBooksToShelfImpl(ids: Set<String>, shelfName: String?) {
    val normalizedShelf = shelfName?.trim()?.takeIf {
        it.isNotEmpty() && it != DEFAULT_SHELF_NAME
    }
    moveBooksToShelvesImpl(ids, if (normalizedShelf != null) setOf(normalizedShelf) else emptySet())
}

internal fun AppViewModel.moveBooksToShelvesImpl(ids: Set<String>, customShelves: Set<String>) {
    if (ids.isEmpty()) return
    val cleaned = customShelves
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
        .distinct()
    val primaryShelf = cleaned.firstOrNull()
    val extraShelves = cleaned.drop(1)
    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            if (book.id in ids) {
                book.copy(
                    shelfName = primaryShelf,
                    extraShelfNames = extraShelves,
                    metaUpdatedAtMillis = now,
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
    markLocalCloudStateDirty()
}

internal fun AppViewModel.groupBooksAsSeriesImpl(ids: Set<String>, seriesName: String) {
    if (ids.isEmpty()) return
    val trimmed = seriesName.trim().takeIf { it.isNotEmpty() }
    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            if (book.id in ids) {
                book.copy(
                    seriesOverride = trimmed,
                    metaUpdatedAtMillis = now,
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
    markLocalCloudStateDirty()
}

internal fun AppViewModel.removeBookFromSeriesImpl(bookId: String) {
    if (bookId.isBlank()) return
    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            if (book.id == bookId) {
                book.copy(
                    seriesOverride = com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED,
                    seriesOrder = null,
                    metaUpdatedAtMillis = now,
                )
            } else {
                book
            }
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
    markLocalCloudStateDirty()
}

internal fun AppViewModel.reorderSeriesBooksImpl(orderedIds: List<String>) {
    if (orderedIds.isEmpty()) return
    val orderMap = orderedIds.withIndex().associate { (index, id) -> id to index }
    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        consumePendingPatchesLocked(_books.value).map { book ->
            val newOrder = orderMap[book.id]
            if (newOrder != null) {
                book.copy(seriesOrder = newOrder, metaUpdatedAtMillis = now)
            } else {
                book
            }
        }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
    markLocalCloudStateDirty()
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

        val changedCover = newCoverPath != stored.coverPath
        var updatedEntry: BookEntry? = null
        val nextBooksToSave = synchronized(patchLock) {
            val baseBooks = consumePendingPatchesLocked(_books.value).toMutableList()
            val targetIdx = baseBooks.indexOfFirst { it.id == bookId }
            if (targetIdx >= 0) {
                val updated = baseBooks[targetIdx].copy(
                    title = trimmedTitle,
                    author = trimmedAuthor,
                    coverPath = newCoverPath,
                    cloudCoverKey = if (changedCover) null else baseBooks[targetIdx].cloudCoverKey,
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
            activeProgressCheckpointJob?.cancel()
            booksSaveJob?.cancel()
            pendingBooksToSave = null
            val seq = booksDiskWriteSeq.incrementAndGet()
            synchronized(booksDiskWriteLock) {
                if (booksDiskWriteSeq.get() != seq) return@synchronized
                repository.saveBooksSync(nextBooksToSave)
                lastProgressCheckpointElapsedMs = android.os.SystemClock.elapsedRealtime()
            }
            markLocalCloudStateDirty()
        }
        if (changedCover) {
            stored.coverPath?.takeIf { it.isNotBlank() }?.let {
                com.squartor.reader.ui.screens.CoverBitmapCache.remove(it)
            }
            com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(bookId, stored.coverPath)
            updatedEntry?.let { entry ->
                com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(entry)
            }
            val syncSettings = _cloudSyncSettings.value
            if (syncSettings.configured && !newCoverPath.isNullOrBlank()) {
                val uploadedCoverKey = runCatching {
                    com.squartor.reader.data.CloudAssetsSyncManager.uploadCustomCoverIfNeeded(
                        settings = syncSettings,
                        coverPath = newCoverPath,
                        existingCloudCoverKey = null,
                    )
                }.getOrNull()
                if (!uploadedCoverKey.isNullOrBlank()) {
                    val patched = synchronized(patchLock) {
                        val cur = consumePendingPatchesLocked(_books.value)
                        var hit = false
                        val mapped = cur.map { existing ->
                            if (existing.id == bookId && existing.coverPath == newCoverPath) {
                                hit = true
                                existing.copy(cloudCoverKey = uploadedCoverKey)
                            } else {
                                existing
                            }
                        }
                        if (hit) {
                            _books.value = mapped
                            mapped
                        } else {
                            null
                        }
                    }
                    if (patched != null) {
                        repository.saveBooksSync(patched)
                        markLocalCloudStateDirty()
                    }
                }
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
    val spinStartElapsedMs = android.os.SystemClock.elapsedRealtime()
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
            val localStyleFieldTimestamps = repository.loadStyleFieldTimestamps()
            val localBooks = consumePendingPatchesInto(_books.value)
            val currentStats = synchronized(readingStatsLock) { _readingStats.value }
            val localTombstones = repository.loadDeletedBookTombstones()
            val localFontTombstones = repository.loadDeletedFontTombstones()
            val localBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones()
            val localRecentRemovedTombstones = snapshotLocalRecentRemovedTombstones(localBooks)
            val mergeResult = repository.mergeCloudSyncPayload(
                payload = payload,
                localBooks = localBooks,
                localShelves = _shelves.value,
                localReadingStats = currentStats,
                localStyle = _style.value,
                localTtsSettings = _ttsSettings.value,
                localRecentTransientBooks = _recentTransientBooks.value,
                localStyleUpdatedAtMillis = localStyleUpdatedAt,
                localStyleFieldTimestamps = localStyleFieldTimestamps,
                localTtsUpdatedAtMillis = localTtsUpdatedAt,
                preferRemoteSettings = false,
                localDeletedBookTombstones = localTombstones,
                localRecentRemovedTombstones = localRecentRemovedTombstones,
                localRecentHiddenBookIds = _recentHiddenBookIds.value,
                localRecentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                localFonts = _fonts.value,
                localDeletedFontTombstones = localFontTombstones,
                localDeletedBookmarkTombstones = localBookmarkTombstones,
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
                importOnlineBrowsePrefsJson(
                    context = app,
                    prefsObj = mergeResult.onlineBrowsePrefs,
                    preferRemote = false,
                    fallbackRemoteUpdatedAtMillis = mergeResult.remotePayloadUpdatedAtMillis,
                )
            }
            runCatching {
                com.squartor.reader.ui.screens.OnlineComicUpdateStore.importCloudSyncSeenWatermarksJson(
                    app,
                    mergeResult.comicUpdatesSeenWatermarks,
                )
            }
            runCatching {
                com.squartor.reader.ui.glass.RenderPerfLabState.importCloudSyncJson(
                    app,
                    mergeResult.renderPerfLabPrefs,
                    overwriteAll = false,
                )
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
            val applyOutcome = applyMergedCloudSyncResultImpl(
                mergeResult = mergeResult,
                localBooks = localBooks,
            )
            val remotePayloadUpdatedAtMillis = payload.optLong("updatedAtMillis", 0L).takeIf { it > 0L }
                ?: com.squartor.reader.model.parseIso8601(payload.optString("updatedAt", ""))
                ?: 0L
            val localNewestReadAt = maxOf(
                mergeResult.books.maxOfOrNull { it.lastReadAtMillis ?: 0L } ?: 0L,
                mergeResult.books.maxOfOrNull { it.metaUpdatedAtMillis ?: 0L } ?: 0L,
                (mergeResult.recentTransientBooks ?: _recentTransientBooks.value)
                    .maxOfOrNull { it.lastReadAtMillis ?: 0L } ?: 0L,
                mergeResult.deletedBookTombstones.values.maxOrNull() ?: 0L,
                mergeResult.deletedFontTombstones.values.maxOrNull() ?: 0L,
                mergeResult.deletedBookmarkTombstones.values.maxOrNull() ?: 0L,
                mergeResult.books.maxOfOrNull { b -> b.bookmarks.maxOfOrNull { it.createdAtMillis } ?: 0L } ?: 0L,
                _fonts.value.maxOfOrNull { it.importedAtMillis } ?: 0L,
                mergeResult.recentRemovedTombstones.values.maxOrNull() ?: 0L,
                _recentHiddenBeforeMillis.value,
                localStyleUpdatedAt,
                localTtsUpdatedAt,
                com.squartor.reader.ui.screens.loadMaxOnlineBrowsePrefTimestamp(app),
            )
            var uploadedAtMillis = _cloudSyncSettings.value.lastUploadAtMillis
            if (localNewestReadAt > remotePayloadUpdatedAtMillis) {
                // Local device holds reading progress strictly newer than the cloud snapshot
                // (e.g. offline reading or sudden reinstall before last upload): push the merged
                // state back up silently so cloud stays in sync with this device.
                val nowPushMs = System.currentTimeMillis()
                val pushSuccess = runCatching {
                    runCatching { syncPendingCustomAssetsBeforeUploadImpl(settings) }
                    val pushStyle = buildPersistableStyle(_style.value)
                    val pushTts = _ttsSettings.value
                    val pushBooks = synchronized(patchLock) {
                        consumePendingPatchesLocked(_books.value).also { _books.value = it }
                    }
                    val pushStats = synchronized(readingStatsLock) { _readingStats.value }
                    val pushShelves = _shelves.value
                    val pushTransient = _recentTransientBooks.value
                    val uploadStyleTs = (applyOutcome.appliedStyleUpdatedAtMillis ?: localStyleUpdatedAt)
                        .takeIf { it > 0L } ?: nowPushMs
                    val uploadStyleFieldTs = mergeResult.styleFieldTimestamps.ifEmpty { localStyleFieldTimestamps }
                    val uploadTtsTs = (applyOutcome.appliedTtsUpdatedAtMillis ?: localTtsUpdatedAt)
                        .takeIf { it > 0L } ?: nowPushMs
                    val veneraSnap = runCatching {
                        com.squartor.reader.comic.VeneraSourceRepository.getInstance(app).exportCloudSyncSnapshot()
                    }.getOrNull()
                    val legadoSnap = runCatching {
                        com.squartor.reader.novel.LegadoSourceRepository.getInstance(app).exportCloudSyncSnapshot()
                    }.getOrNull()
                    repository.uploadCloudSync(
                        settings = settings,
                        books = pushBooks,
                        shelves = pushShelves,
                        readingStats = pushStats,
                        style = pushStyle,
                        ttsSettings = pushTts,
                        styleUpdatedAtMillis = uploadStyleTs,
                        styleFieldTimestamps = uploadStyleFieldTs,
                        ttsSettingsUpdatedAtMillis = uploadTtsTs,
                        recentTransientBooks = pushTransient,
                        onlineBrowsePrefs = exportOnlineBrowsePrefsJson(app),
                        comicUpdatesSeenWatermarks = runCatching {
                            com.squartor.reader.ui.screens.OnlineComicUpdateStore.exportCloudSyncSeenWatermarksJson(app)
                        }.getOrNull(),
                        renderPerfLabPrefs = runCatching {
                            com.squartor.reader.ui.glass.RenderPerfLabState.exportCloudSyncJson(app)
                        }.getOrNull(),
                        veneraSourcesSnapshot = veneraSnap,
                        legadoSourcesSnapshot = legadoSnap,
                        pendingRemoteLocalBooks = repository.loadPendingCloudBooks(),
                        deletedBookTombstones = repository.loadDeletedBookTombstones(),
                        recentRemovedTombstones = snapshotLocalRecentRemovedTombstones(pushBooks),
                        recentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                        fonts = _fonts.value,
                        deletedFontTombstones = repository.loadDeletedFontTombstones(),
                        deletedBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones(),
                    )
                    true
                }.getOrDefault(false)
                if (pushSuccess) {
                    uploadedAtMillis = nowPushMs
                    hasUnsyncedCloudProgress = false
                    lastAutoCloudSyncElapsedMs = android.os.SystemClock.elapsedRealtime()
                }
            }
            val updatedSettings = _cloudSyncSettings.value.copy(
                enabled = true,
                lastDownloadAtMillis = System.currentTimeMillis(),
                lastUploadAtMillis = uploadedAtMillis,
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            // Keep the top-right spinning indicator visible for at least 950ms so cold-start sync
            // feedback is clearly perceptible before morphing into the green checkmark, without
            // delaying actual book/progress data application above.
            val remainingSpinMs = 950L - (android.os.SystemClock.elapsedRealtime() - spinStartElapsedMs)
            if (remainingSpinMs > 0L) {
                delay(remainingSpinMs)
            }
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
        _errorMessage.value = settings.missingConfigHint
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
            val useEtagLock = settings.provider == com.squartor.reader.model.CloudSyncProvider.S3
            var hadRemoteSnapshot = false
            var downloadAtMillis = settings.lastDownloadAtMillis
            var completedUploadAtMillis = System.currentTimeMillis()

            var lastAttemptedEtag: String? = null
            for (attempt in 0..2) {
                // Step 1: Pull and merge remote cloud snapshot if one exists (404 / empty treated as first sync)
                val remoteDownload = runCatching { repository.downloadCloudSyncWithEtag(settings) }.getOrNull()
                val remotePayload = remoteDownload?.payload
                val normalizedRemoteEtag = if (useEtagLock) {
                    com.squartor.reader.data.normalizeStrongEtagForIfMatch(remoteDownload?.etag)
                } else {
                    null
                }
                val effectiveIfMatchEtag = if (
                    attempt > 0 &&
                    normalizedRemoteEtag != null &&
                    normalizedRemoteEtag == lastAttemptedEtag
                ) {
                    null
                } else {
                    normalizedRemoteEtag
                }
                if (remotePayload != null) hadRemoteSnapshot = true

                val fallbackSyncBaseline = maxOf(settings.lastUploadAtMillis ?: 0L, settings.lastDownloadAtMillis ?: 0L)
                val localStyleUpdatedAt = repository.loadStyleUpdatedAtMillis().let { ts ->
                    if (ts > 0L) ts else if (repository.hasSavedStyle()) fallbackSyncBaseline else 0L
                }
                val localStyleFieldTimestamps = repository.loadStyleFieldTimestamps()
                val localTtsUpdatedAt = repository.loadTtsUpdatedAtMillis().let { ts ->
                    if (ts > 0L) ts else if (repository.hasSavedTtsSettings()) fallbackSyncBaseline else 0L
                }
                var effectiveStyleUpdatedAt = localStyleUpdatedAt
                var effectiveStyleFieldTimestamps = localStyleFieldTimestamps
                var effectiveTtsUpdatedAt = localTtsUpdatedAt
                if (remotePayload != null) {
                    val localBooks = consumePendingPatchesInto(_books.value)
                    val currentStats = synchronized(readingStatsLock) { _readingStats.value }
                    val localTombstones = repository.loadDeletedBookTombstones()
                    val localFontTombstones = repository.loadDeletedFontTombstones()
                    val localBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones()
                    val localRecentRemovedTombstones = snapshotLocalRecentRemovedTombstones(localBooks)
                    val mergeResult = repository.mergeCloudSyncPayload(
                        payload = remotePayload,
                        localBooks = localBooks,
                        localShelves = _shelves.value,
                        localReadingStats = currentStats,
                        localStyle = _style.value,
                        localTtsSettings = _ttsSettings.value,
                        localRecentTransientBooks = _recentTransientBooks.value,
                        localStyleUpdatedAtMillis = localStyleUpdatedAt,
                        localStyleFieldTimestamps = localStyleFieldTimestamps,
                        localTtsUpdatedAtMillis = localTtsUpdatedAt,
                        preferRemoteSettings = false,
                        localDeletedBookTombstones = localTombstones,
                        localRecentRemovedTombstones = localRecentRemovedTombstones,
                        localRecentHiddenBookIds = _recentHiddenBookIds.value,
                        localRecentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                        localFonts = _fonts.value,
                        localDeletedFontTombstones = localFontTombstones,
                        localDeletedBookmarkTombstones = localBookmarkTombstones,
                    )
                    runCatching { veneraRepo?.importCloudSyncSnapshot(mergeResult.veneraSourcesSnapshot, overwriteExisting = false) }
                    runCatching { legadoRepo?.importCloudSyncSnapshot(mergeResult.legadoSourcesSnapshot, overwriteExisting = false) }
                    if (mergeResult.shouldApplyOnlineBrowsePrefs) {
                        importOnlineBrowsePrefsJson(
                            context = app,
                            prefsObj = mergeResult.onlineBrowsePrefs,
                            preferRemote = false,
                            fallbackRemoteUpdatedAtMillis = mergeResult.remotePayloadUpdatedAtMillis,
                        )
                    }
                    runCatching {
                        com.squartor.reader.ui.screens.OnlineComicUpdateStore.importCloudSyncSeenWatermarksJson(
                            app,
                            mergeResult.comicUpdatesSeenWatermarks,
                        )
                    }
                    runCatching {
                        com.squartor.reader.ui.glass.RenderPerfLabState.importCloudSyncJson(
                            app,
                            mergeResult.renderPerfLabPrefs,
                            overwriteAll = false,
                        )
                    }
                    val applyOutcome = applyMergedCloudSyncResultImpl(
                        mergeResult = mergeResult,
                        localBooks = localBooks,
                    )
                    applyOutcome.appliedStyleUpdatedAtMillis?.let { effectiveStyleUpdatedAt = it }
                    if (mergeResult.styleFieldTimestamps.isNotEmpty()) {
                        effectiveStyleFieldTimestamps = mergeResult.styleFieldTimestamps
                    }
                    applyOutcome.appliedTtsUpdatedAtMillis?.let { effectiveTtsUpdatedAt = it }
                    downloadAtMillis = System.currentTimeMillis()
                }

                // Step 2: Upload any pending custom covers / custom fonts, then push unified merged state
                if (attempt == 0) {
                    runCatching { syncPendingCustomAssetsBeforeUploadImpl(settings) }
                }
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
                val comicUpdatesSeenWatermarks = runCatching {
                    com.squartor.reader.ui.screens.OnlineComicUpdateStore.exportCloudSyncSeenWatermarksJson(app)
                }.getOrNull()
                val renderPerfLabPrefs = runCatching {
                    com.squartor.reader.ui.glass.RenderPerfLabState.exportCloudSyncJson(app)
                }.getOrNull()
                val veneraSnapshot = runCatching { veneraRepo?.exportCloudSyncSnapshot() }.getOrNull()
                val legadoSnapshot = runCatching { legadoRepo?.exportCloudSyncSnapshot() }.getOrNull()
                val pendingLocalBooks = repository.loadPendingCloudBooks()
                val deletedTombstones = repository.loadDeletedBookTombstones()
                val recentRemovedTombstones = snapshotLocalRecentRemovedTombstones(booksSnapshot)

                try {
                    repository.uploadCloudSync(
                        settings = settings,
                        books = booksSnapshot,
                        shelves = shelvesSnapshot,
                        readingStats = statsSnapshot,
                        style = styleSnapshot,
                        ttsSettings = ttsSnapshot,
                        styleUpdatedAtMillis = uploadStyleTs,
                        styleFieldTimestamps = effectiveStyleFieldTimestamps,
                        ttsSettingsUpdatedAtMillis = uploadTtsTs,
                        recentTransientBooks = transientSnapshot,
                        onlineBrowsePrefs = onlineBrowsePrefs,
                        comicUpdatesSeenWatermarks = comicUpdatesSeenWatermarks,
                        renderPerfLabPrefs = renderPerfLabPrefs,
                        veneraSourcesSnapshot = veneraSnapshot,
                        legadoSourcesSnapshot = legadoSnapshot,
                        pendingRemoteLocalBooks = pendingLocalBooks,
                        deletedBookTombstones = deletedTombstones,
                        recentRemovedTombstones = recentRemovedTombstones,
                        recentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                        fonts = _fonts.value,
                        deletedFontTombstones = repository.loadDeletedFontTombstones(),
                        deletedBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones(),
                        ifMatchEtag = effectiveIfMatchEtag,
                    )
                    completedUploadAtMillis = nowMs
                    break
                } catch (conflict: com.squartor.reader.data.CloudSyncConflictException) {
                    lastAttemptedEtag = effectiveIfMatchEtag
                    if (attempt == 2) throw conflict
                }
            }
            val updatedSettings = settings.copy(
                enabled = true,
                lastUploadAtMillis = completedUploadAtMillis,
                lastDownloadAtMillis = downloadAtMillis,
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            hasUnsyncedCloudProgress = false
            lastAutoCloudSyncElapsedMs = android.os.SystemClock.elapsedRealtime()
            markCloudSyncSucceeded()
            _errorMessage.value = null
            _syncFeedbackMessage.value = if (hadRemoteSnapshot) "已完成双向同步" else "已首次同步至云端"
            triggerAutoUploadCloudBooksIfEligibleImpl()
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
        _errorMessage.value = settings.missingConfigHint
        return
    }
    _isSyncing.value = true
    _cloudSyncFailed.value = false
    _syncFeedbackMessage.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val app = getApplication<android.app.Application>()
            runCatching { syncPendingCustomAssetsBeforeUploadImpl(settings) }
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
            val forceUploadFieldTs = LinkedHashMap<String, Long>(repository.loadStyleFieldTimestamps()).apply {
                val styleKeys = styleSnapshot.toJson().keys()
                while (styleKeys.hasNext()) {
                    val k = styleKeys.next()
                    if (k != "statsEchoCoverFilterSchemaVersion") {
                        put(k, forceUploadStyleTs)
                    }
                }
            }
            val forceUploadTtsTs = maxOf(repository.loadTtsUpdatedAtMillis(), nowMs)
            repository.saveStyle(
                styleSnapshot,
                updatedAtMillis = forceUploadStyleTs,
                touchTimestamp = true,
                fieldTimestampsOverride = forceUploadFieldTs,
            )
            repository.saveTtsSettings(ttsSnapshot, updatedAtMillis = forceUploadTtsTs, touchTimestamp = true)
            repository.saveStyleUpdatedAtMillis(forceUploadStyleTs)
            repository.saveTtsUpdatedAtMillis(forceUploadTtsTs)
            repository.saveBooks(booksSnapshot)
            repository.saveReadingStats(statsSnapshot)
            repository.saveShelves(shelvesSnapshot)

            val onlineBrowsePrefs = exportOnlineBrowsePrefsJson(app)
            val comicUpdatesSeenWatermarks = runCatching {
                com.squartor.reader.ui.screens.OnlineComicUpdateStore.exportCloudSyncSeenWatermarksJson(app)
            }.getOrNull()
            val renderPerfLabPrefs = runCatching {
                com.squartor.reader.ui.glass.RenderPerfLabState.exportCloudSyncJson(app)
            }.getOrNull()
            val veneraSnapshot = runCatching {
                com.squartor.reader.comic.VeneraSourceRepository.getInstance(app).exportCloudSyncSnapshot()
            }.getOrNull()
            val legadoSnapshot = runCatching {
                com.squartor.reader.novel.LegadoSourceRepository.getInstance(app).exportCloudSyncSnapshot()
            }.getOrNull()
            val pendingLocalBooks = repository.loadPendingCloudBooks()
            val deletedTombstones = repository.loadDeletedBookTombstones()
            val recentRemovedTombstones = snapshotLocalRecentRemovedTombstones(booksSnapshot)

            repository.uploadCloudSync(
                settings = settings,
                books = booksSnapshot,
                shelves = shelvesSnapshot,
                readingStats = statsSnapshot,
                style = styleSnapshot,
                ttsSettings = ttsSnapshot,
                styleUpdatedAtMillis = forceUploadStyleTs,
                styleFieldTimestamps = forceUploadFieldTs,
                ttsSettingsUpdatedAtMillis = forceUploadTtsTs,
                recentTransientBooks = transientSnapshot,
                onlineBrowsePrefs = onlineBrowsePrefs,
                comicUpdatesSeenWatermarks = comicUpdatesSeenWatermarks,
                renderPerfLabPrefs = renderPerfLabPrefs,
                veneraSourcesSnapshot = veneraSnapshot,
                legadoSourcesSnapshot = legadoSnapshot,
                pendingRemoteLocalBooks = pendingLocalBooks,
                deletedBookTombstones = deletedTombstones,
                recentRemovedTombstones = recentRemovedTombstones,
                recentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                fonts = _fonts.value,
                deletedFontTombstones = repository.loadDeletedFontTombstones(),
                deletedBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones(),
            )
            val updatedSettings = settings.copy(
                enabled = true,
                lastUploadAtMillis = System.currentTimeMillis(),
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            hasUnsyncedCloudProgress = false
            lastAutoCloudSyncElapsedMs = android.os.SystemClock.elapsedRealtime()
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

/**
 * Debounced, throttled silent bidirectional WebDAV sync (pull -> merge -> upload) triggered after
 * closing a book or backgrounding the app when local reading progress has changed.
 * Aborts without uploading if the remote GET fails for a non-404 network error so another device's
 * cloud snapshot is never overwritten blindly.
 */
internal fun AppViewModel.scheduleSilentAutoCloudSyncImpl(
    delayMs: Long = 1800L,
    minThrottleMs: Long = 15_000L,
) {
    if ("robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) return
    val initialSettings = _cloudSyncSettings.value
    if (!initialSettings.configured || !initialSettings.autoDownloadOnStartup) return
    if (!hasUnsyncedCloudProgress) return

    autoCloudSyncJob?.cancel()
    autoCloudSyncJob = viewModelScope.launch(Dispatchers.IO) {
        val elapsedSinceLast = (android.os.SystemClock.elapsedRealtime() - lastAutoCloudSyncElapsedMs)
            .coerceAtLeast(0L)
        val throttleRemain = (minThrottleMs - elapsedSinceLast).coerceAtLeast(0L)
        val totalDelay = maxOf(delayMs, throttleRemain)
        if (totalDelay > 0L) {
            delay(totalDelay)
        }
        val settings = _cloudSyncSettings.value
        if (!settings.configured || !settings.autoDownloadOnStartup) return@launch
        if (!hasUnsyncedCloudProgress) return@launch
        if (_isSyncing.value) return@launch

        _isSyncing.value = true
        _cloudSyncFailed.value = false
        try {
            val app = getApplication<android.app.Application>()
            val veneraRepo = runCatching { com.squartor.reader.comic.VeneraSourceRepository.getInstance(app) }.getOrNull()
            val legadoRepo = runCatching { com.squartor.reader.novel.LegadoSourceRepository.getInstance(app) }.getOrNull()

            // Step 1-2: Safe pull -> merge -> upload with S3 If-Match CAS retry & unchanged-ETag fallback
            val useEtagLock = settings.provider == com.squartor.reader.model.CloudSyncProvider.S3
            var downloadAtMillis = settings.lastDownloadAtMillis
            var completedUploadAtMillis = System.currentTimeMillis()
            var lastAttemptedEtag: String? = null
            for (attempt in 0..2) {
                var remoteNotFound = false
                val remoteDownload = try {
                    kotlinx.coroutines.withTimeout(15_000L) {
                        repository.downloadCloudSyncWithEtag(settings)
                    }
                } catch (t: Throwable) {
                    if (t.message?.contains("远端还没有同步数据") == true) {
                        remoteNotFound = true
                        null
                    } else {
                        return@launch
                    }
                }
                val remotePayload = remoteDownload?.payload
                val normalizedRemoteEtag = if (useEtagLock) {
                    com.squartor.reader.data.normalizeStrongEtagForIfMatch(remoteDownload?.etag)
                } else {
                    null
                }
                val effectiveIfMatchEtag = if (
                    attempt > 0 &&
                    normalizedRemoteEtag != null &&
                    normalizedRemoteEtag == lastAttemptedEtag
                ) {
                    null
                } else {
                    normalizedRemoteEtag
                }

                val fallbackSyncBaseline = maxOf(settings.lastUploadAtMillis ?: 0L, settings.lastDownloadAtMillis ?: 0L)
                val localStyleUpdatedAt = repository.loadStyleUpdatedAtMillis().let { ts ->
                    if (ts > 0L) ts else if (repository.hasSavedStyle()) fallbackSyncBaseline else 0L
                }
                val localStyleFieldTimestamps = repository.loadStyleFieldTimestamps()
                val localTtsUpdatedAt = repository.loadTtsUpdatedAtMillis().let { ts ->
                    if (ts > 0L) ts else if (repository.hasSavedTtsSettings()) fallbackSyncBaseline else 0L
                }
                var effectiveStyleUpdatedAt = localStyleUpdatedAt
                var effectiveStyleFieldTimestamps = localStyleFieldTimestamps
                var effectiveTtsUpdatedAt = localTtsUpdatedAt

                if (remotePayload != null) {
                    val localBooks = consumePendingPatchesInto(_books.value)
                    val currentStats = synchronized(readingStatsLock) { _readingStats.value }
                    val localTombstones = repository.loadDeletedBookTombstones()
                    val localFontTombstones = repository.loadDeletedFontTombstones()
                    val localBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones()
                    val localRecentRemovedTombstones = snapshotLocalRecentRemovedTombstones(localBooks)
                    val mergeResult = repository.mergeCloudSyncPayload(
                        payload = remotePayload,
                        localBooks = localBooks,
                        localShelves = _shelves.value,
                        localReadingStats = currentStats,
                        localStyle = _style.value,
                        localTtsSettings = _ttsSettings.value,
                        localRecentTransientBooks = _recentTransientBooks.value,
                        localStyleUpdatedAtMillis = localStyleUpdatedAt,
                        localStyleFieldTimestamps = localStyleFieldTimestamps,
                        localTtsUpdatedAtMillis = localTtsUpdatedAt,
                        preferRemoteSettings = false,
                        localDeletedBookTombstones = localTombstones,
                        localRecentRemovedTombstones = localRecentRemovedTombstones,
                        localRecentHiddenBookIds = _recentHiddenBookIds.value,
                        localRecentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                        localFonts = _fonts.value,
                        localDeletedFontTombstones = localFontTombstones,
                        localDeletedBookmarkTombstones = localBookmarkTombstones,
                    )
                    runCatching { veneraRepo?.importCloudSyncSnapshot(mergeResult.veneraSourcesSnapshot, overwriteExisting = false) }
                    runCatching { legadoRepo?.importCloudSyncSnapshot(mergeResult.legadoSourcesSnapshot, overwriteExisting = false) }
                    if (mergeResult.shouldApplyOnlineBrowsePrefs) {
                        importOnlineBrowsePrefsJson(
                            context = app,
                            prefsObj = mergeResult.onlineBrowsePrefs,
                            preferRemote = false,
                            fallbackRemoteUpdatedAtMillis = mergeResult.remotePayloadUpdatedAtMillis,
                        )
                    }
                    runCatching {
                        com.squartor.reader.ui.screens.OnlineComicUpdateStore.importCloudSyncSeenWatermarksJson(
                            app,
                            mergeResult.comicUpdatesSeenWatermarks,
                        )
                    }
                    val applyOutcome = applyMergedCloudSyncResultImpl(
                        mergeResult = mergeResult,
                        localBooks = localBooks,
                    )
                    applyOutcome.appliedStyleUpdatedAtMillis?.let { effectiveStyleUpdatedAt = it }
                    if (mergeResult.styleFieldTimestamps.isNotEmpty()) {
                        effectiveStyleFieldTimestamps = mergeResult.styleFieldTimestamps
                    }
                    applyOutcome.appliedTtsUpdatedAtMillis?.let { effectiveTtsUpdatedAt = it }
                    downloadAtMillis = System.currentTimeMillis()
                } else if (!remoteNotFound) {
                    return@launch
                }

                // Step 2: Upload pending custom covers/fonts, then push merged state without disturbing UI
                if (attempt == 0) {
                    runCatching {
                        kotlinx.coroutines.withTimeout(30_000L) {
                            syncPendingCustomAssetsBeforeUploadImpl(settings)
                        }
                    }
                }
                val styleSnapshot = buildPersistableStyle(_style.value)
                val ttsSnapshot = _ttsSettings.value
                val booksSnapshot = synchronized(patchLock) {
                    val cur = _books.value
                    if (pendingBookPatches.isEmpty()) {
                        cur
                    } else {
                        cur.map { b ->
                            val patch = pendingBookPatches[b.id]
                            if (patch != null) applyProgressPatch(b, patch) else b
                        }
                    }
                }
                val statsSnapshot = synchronized(readingStatsLock) { _readingStats.value }
                val shelvesSnapshot = _shelves.value
                val transientSnapshot = _recentTransientBooks.value

                val nowMs = System.currentTimeMillis()
                val uploadStyleTs = effectiveStyleUpdatedAt.takeIf { it > 0L } ?: nowMs
                val uploadTtsTs = effectiveTtsUpdatedAt.takeIf { it > 0L } ?: nowMs

                val veneraSnapshot = runCatching { veneraRepo?.exportCloudSyncSnapshot() }.getOrNull()
                val legadoSnapshot = runCatching { legadoRepo?.exportCloudSyncSnapshot() }.getOrNull()

                try {
                    kotlinx.coroutines.withTimeout(20_000L) {
                        repository.uploadCloudSync(
                            settings = settings,
                            books = booksSnapshot,
                            shelves = shelvesSnapshot,
                            readingStats = statsSnapshot,
                            style = styleSnapshot,
                            ttsSettings = ttsSnapshot,
                            styleUpdatedAtMillis = uploadStyleTs,
                            styleFieldTimestamps = effectiveStyleFieldTimestamps,
                            ttsSettingsUpdatedAtMillis = uploadTtsTs,
                            recentTransientBooks = transientSnapshot,
                            onlineBrowsePrefs = exportOnlineBrowsePrefsJson(app),
                            comicUpdatesSeenWatermarks = runCatching {
                                com.squartor.reader.ui.screens.OnlineComicUpdateStore.exportCloudSyncSeenWatermarksJson(app)
                            }.getOrNull(),
                            renderPerfLabPrefs = runCatching {
                                com.squartor.reader.ui.glass.RenderPerfLabState.exportCloudSyncJson(app)
                            }.getOrNull(),
                            veneraSourcesSnapshot = veneraSnapshot,
                            legadoSourcesSnapshot = legadoSnapshot,
                            pendingRemoteLocalBooks = repository.loadPendingCloudBooks(),
                            deletedBookTombstones = repository.loadDeletedBookTombstones(),
                            recentRemovedTombstones = snapshotLocalRecentRemovedTombstones(booksSnapshot),
                            recentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                            fonts = _fonts.value,
                            deletedFontTombstones = repository.loadDeletedFontTombstones(),
                            deletedBookmarkTombstones = snapshotLocalDeletedBookmarkTombstones(),
                            ifMatchEtag = effectiveIfMatchEtag,
                        )
                    }
                    completedUploadAtMillis = nowMs
                    break
                } catch (conflict: com.squartor.reader.data.CloudSyncConflictException) {
                    lastAttemptedEtag = effectiveIfMatchEtag
                    if (attempt == 2) throw conflict
                }
            }
            val updatedSettings = _cloudSyncSettings.value.copy(
                enabled = true,
                lastUploadAtMillis = completedUploadAtMillis,
                lastDownloadAtMillis = downloadAtMillis,
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            hasUnsyncedCloudProgress = false
            lastAutoCloudSyncElapsedMs = android.os.SystemClock.elapsedRealtime()
            markCloudSyncSucceeded()
        } catch (_: Throwable) {
            // Keep silent on background auto-sync failures; local progress remains marked unsynced
            // so the next book exit / pause / cold-start will retry cleanly.
        } finally {
            _isSyncing.value = false
        }
    }
}
