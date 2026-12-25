package com.squartor.reader.ui.state

import androidx.lifecycle.viewModelScope
import com.squartor.reader.data.CloudBookBatchStatus
import com.squartor.reader.data.CloudBookFileSyncManager
import com.squartor.reader.data.CloudBookTransferKind
import com.squartor.reader.data.CloudBookTransferState
import com.squartor.reader.data.CloudSyncBackendFactory
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.CoverAssetCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal fun AppViewModel.setBookTransferState(bookId: String, state: CloudBookTransferState?) {
    val cur = _cloudBookTransferProgress.value
    val next = LinkedHashMap<String, CloudBookTransferState>(cur)
    if (state == null) {
        if (next.remove(bookId) == null) return
    } else {
        next[bookId] = state
    }
    _cloudBookTransferProgress.value = next
}

/**
 * Uploads selected (or all pending eligible) local books to configured cloud storage using
 * content-addressed SHA-256 keys (`books/<sha256>.<ext>` + `covers/<sha256>.jpg`) with `HEAD`
 * instant dedup.
 *
 * When [respectWifiAndLimit] is true (background auto-upload mode):
 * - Enforces `settings.syncBookFiles`;
 * - Enforces `settings.syncBookFilesWifiOnly` via `ConnectivityManager` Wi-Fi check;
 * - Skips books larger than `settings.syncBookFilesMaxSizeMb`.
 */
internal fun AppViewModel.uploadBookFilesToCloudImpl(
    bookIds: Set<String>? = null,
    respectWifiAndLimit: Boolean = false,
    silent: Boolean = false,
) {
    if (silent && "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) return
    val settings = _cloudSyncSettings.value
    if (!settings.configured) {
        if (!silent) _errorMessage.value = settings.missingConfigHint
        return
    }
    if (respectWifiAndLimit && !settings.syncBookFiles) return
    if (_cloudBookBatchStatus.value?.isRunning == true) {
        if (!silent) _syncFeedbackMessage.value = "书籍文件正在同步中，请稍候"
        return
    }
    val app = getApplication<android.app.Application>()
    val maxBytesLimit = if (respectWifiAndLimit) {
        settings.syncBookFilesMaxSizeMb.coerceIn(10, 2048).toLong() * 1024L * 1024L
    } else {
        null
    }
    val snapshot = _books.value
    val targets = if (bookIds != null) {
        snapshot.filter { it.id in bookIds && it.isLocalFileFormat && !it.isCloudOnly }
    } else {
        snapshot.filter { book ->
            book.isLocalFileFormat &&
                !book.isCloudOnly &&
                book.cloudBlobKey.isNullOrBlank() &&
                (maxBytesLimit == null || book.fileSizeBytes <= maxBytesLimit)
        }
    }
    if (targets.isEmpty()) {
        if (!silent) {
            val allLocalCount = snapshot.count { it.isLocalFileFormat }
            val syncedCount = snapshot.count { it.isLocalFileFormat && !it.cloudBlobKey.isNullOrBlank() }
            val msg = if (bookIds != null) {
                "所选书籍无需上传或已在云端"
            } else if (allLocalCount > 0 && syncedCount == allLocalCount) {
                "全部 $allLocalCount 本本地书籍均已备份至云端"
            } else {
                "当前没有符合条件的待上传书籍"
            }
            _cloudBookBatchStatus.value = CloudBookBatchStatus(
                isRunning = false,
                completed = syncedCount,
                total = allLocalCount,
                summaryMessage = msg,
            )
            _syncFeedbackMessage.value = msg
        }
        return
    }

    cloudBookUploadJob?.cancel()
    cloudBookUploadJob = viewModelScope.launch(Dispatchers.IO) {
        try {
            if (respectWifiAndLimit && settings.syncBookFilesWifiOnly && !CloudBookFileSyncManager.isOnUnmeteredWifi(app)) {
                return@launch
            }
            val backend = CloudSyncBackendFactory.create(settings)
            var uploadedCount = 0
            var deduplicatedCount = 0
            var skippedTooLargeCount = 0
            var failedCount = 0
            var lastError: String? = null
            val total = targets.size
            _cloudBookBatchStatus.value = CloudBookBatchStatus(
                isRunning = true,
                completed = 0,
                total = total,
                currentTitle = targets.first().title,
            )
            targets.forEachIndexed { idx, book ->
                if (respectWifiAndLimit &&
                    settings.syncBookFilesWifiOnly &&
                    !CloudBookFileSyncManager.isOnUnmeteredWifi(app)
                ) {
                    return@forEachIndexed
                }
                _cloudBookBatchStatus.value = CloudBookBatchStatus(
                    isRunning = true,
                    completed = idx,
                    total = total,
                    currentTitle = book.title,
                )
                setBookTransferState(book.id, CloudBookTransferState(CloudBookTransferKind.UPLOADING, 0.02f))
                try {
                    val outcome = CloudBookFileSyncManager.uploadBookFile(
                        repo = repository,
                        settings = settings,
                        book = book,
                        backend = backend,
                        maxBytesLimit = maxBytesLimit,
                        onProgress = { p ->
                            setBookTransferState(
                                book.id,
                                CloudBookTransferState(CloudBookTransferKind.UPLOADING, p.coerceIn(0f, 1f)),
                            )
                        },
                    )
                    if (outcome.deduplicated) deduplicatedCount++ else uploadedCount++
                    val updatedList = synchronized(patchLock) {
                        val cur = consumePendingPatchesLocked(_books.value)
                        cur.map { existing ->
                            if (existing.id != book.id) {
                                existing
                            } else {
                                existing.copy(
                                    sourceSha256 = outcome.sha256,
                                    fileSizeBytes = outcome.fileSizeBytes.takeIf { it > 0L } ?: existing.fileSizeBytes,
                                    cloudBlobKey = outcome.cloudBlobKey,
                                    cloudCoverKey = outcome.cloudCoverKey ?: existing.cloudCoverKey,
                                )
                            }
                        }.also { _books.value = it }
                    }
                    repository.saveBooksSync(updatedList)
                } catch (t: Throwable) {
                    val msg = t.message.orEmpty()
                    if (respectWifiAndLimit && msg.contains("超过自动上传单本上限")) {
                        skippedTooLargeCount++
                    } else {
                        failedCount++
                        lastError = msg.ifBlank { "上传《${book.title}》失败" }
                    }
                } finally {
                    setBookTransferState(book.id, null)
                }
            }
            val anySynced = uploadedCount > 0 || deduplicatedCount > 0
            if (anySynced) {
                hasUnsyncedCloudProgress = true
                // Push updated sync JSON (carrying new cloudBlobKey / cloudCoverKey) so other devices
                // immediately see these books as downloadable from cloud.
                scheduleSilentAutoCloudSyncImpl(delayMs = 500L, minThrottleMs = 1_500L)
            }
            val summary = buildString {
                val okTotal = uploadedCount + deduplicatedCount
                if (okTotal > 0) {
                    append("已同步 $okTotal 本书至云端")
                    if (deduplicatedCount > 0 && uploadedCount == 0) {
                        append("（云端秒传去重）")
                    } else if (deduplicatedCount > 0) {
                        append("（其中 $deduplicatedCount 本秒传）")
                    }
                } else if (failedCount > 0) {
                    append(lastError ?: "书籍文件上传失败")
                } else {
                    append("没有新的书籍需要上传")
                }
                if (skippedTooLargeCount > 0) {
                    append("，跳过 $skippedTooLargeCount 本超大文件")
                }
                if (failedCount > 0 && okTotal > 0) {
                    append("，$failedCount 本失败")
                }
            }
            _cloudBookBatchStatus.value = CloudBookBatchStatus(
                isRunning = false,
                completed = uploadedCount + deduplicatedCount,
                total = total,
                summaryMessage = summary,
            )
            if (!silent) {
                if (uploadedCount + deduplicatedCount == 0 && failedCount > 0) {
                    _errorMessage.value = lastError ?: "上传书籍文件失败"
                } else {
                    _errorMessage.value = null
                    _syncFeedbackMessage.value = summary
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (!silent) {
                _errorMessage.value = t.message?.takeIf { it.isNotBlank() } ?: "上传书籍文件失败"
            }
        } finally {
            if (_cloudBookBatchStatus.value?.isRunning == true) {
                _cloudBookBatchStatus.value = _cloudBookBatchStatus.value?.copy(isRunning = false)
            }
        }
    }
}

internal fun AppViewModel.triggerAutoUploadCloudBooksIfEligibleImpl() {
    val settings = _cloudSyncSettings.value
    if (!settings.configured || !settings.syncBookFiles) return
    uploadBookFilesToCloudImpl(
        bookIds = null,
        respectWifiAndLimit = true,
        silent = true,
    )
}

internal fun AppViewModel.downloadCloudBookAndOpenImpl(
    bookId: String,
    onReady: ((BookEntry) -> Unit)? = null,
) {
    if (bookId.isBlank()) return
    val currentBook = _books.value.firstOrNull { it.id == bookId } ?: return
    if (!currentBook.isCloudOnly) {
        onReady?.invoke(currentBook)
        return
    }
    if (_cloudBookTransferProgress.value.containsKey(bookId)) {
        return
    }
    val settings = _cloudSyncSettings.value
    if (!settings.configured) {
        _errorMessage.value = settings.missingConfigHint
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        setBookTransferState(bookId, CloudBookTransferState(CloudBookTransferKind.DOWNLOADING, 0.02f))
        try {
            val latestBook = _books.value.firstOrNull { it.id == bookId } ?: return@launch
            val hydrated = CloudBookFileSyncManager.downloadCloudBookAndHydrate(
                repo = repository,
                settings = settings,
                book = latestBook,
                onProgress = { p ->
                    setBookTransferState(
                        bookId,
                        CloudBookTransferState(CloudBookTransferKind.DOWNLOADING, p.coerceIn(0f, 1f)),
                    )
                },
            )
            val prevCover = latestBook.coverPath
            val updatedList = synchronized(patchLock) {
                val cur = consumePendingPatchesLocked(_books.value)
                cur.map { b -> if (b.id == hydrated.id) hydrated else b }.also { _books.value = it }
            }
            booksSaveJob?.cancel()
            pendingBooksToSave = null
            repository.saveBooksSync(updatedList)
            if (hydrated.coverPath != prevCover && !hydrated.coverPath.isNullOrBlank()) {
                CoverAssetCache.invalidateBook(hydrated.id, prevCover)
                runCatching { CoverAssetCache.ensureLoaded(hydrated) }
            }
            _storageStats.value = repository.calculateStorageStats(updatedList)
            AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(updatedList)
            _errorMessage.value = null
            setBookTransferState(bookId, null)
            if (onReady != null) {
                withContext(Dispatchers.Main) {
                    onReady(hydrated)
                }
            }
        } catch (t: Throwable) {
            setBookTransferState(bookId, null)
            _errorMessage.value = t.message?.takeIf { it.isNotBlank() } ?: "下载云端书籍失败"
        }
    }
}

internal fun AppViewModel.downloadCloudBooksImpl(bookIds: Set<String>) {
    val cleanIds = bookIds.filterTo(LinkedHashSet()) { it.isNotBlank() }
    if (cleanIds.isEmpty()) return
    val settings = _cloudSyncSettings.value
    if (!settings.configured) {
        _errorMessage.value = settings.missingConfigHint
        return
    }
    val targets = _books.value.filter { it.id in cleanIds && it.isCloudOnly && !it.cloudBlobKey.isNullOrBlank() }
    if (targets.isEmpty()) return

    viewModelScope.launch(Dispatchers.IO) {
        val backend = CloudSyncBackendFactory.create(settings)
        var okCount = 0
        var failCount = 0
        var lastErr: String? = null
        for (book in targets) {
            if (_cloudBookTransferProgress.value.containsKey(book.id)) continue
            setBookTransferState(book.id, CloudBookTransferState(CloudBookTransferKind.DOWNLOADING, 0.02f))
            try {
                val latest = _books.value.firstOrNull { it.id == book.id } ?: continue
                val hydrated = CloudBookFileSyncManager.downloadCloudBookAndHydrate(
                    repo = repository,
                    settings = settings,
                    book = latest,
                    backend = backend,
                    onProgress = { p ->
                        setBookTransferState(
                            book.id,
                            CloudBookTransferState(CloudBookTransferKind.DOWNLOADING, p.coerceIn(0f, 1f)),
                        )
                    },
                )
                val prevCover = latest.coverPath
                val updatedList = synchronized(patchLock) {
                    val cur = consumePendingPatchesLocked(_books.value)
                    cur.map { b -> if (b.id == hydrated.id) hydrated else b }.also { _books.value = it }
                }
                repository.saveBooksSync(updatedList)
                if (hydrated.coverPath != prevCover && !hydrated.coverPath.isNullOrBlank()) {
                    CoverAssetCache.invalidateBook(hydrated.id, prevCover)
                    runCatching { CoverAssetCache.ensureLoaded(hydrated) }
                }
                okCount++
            } catch (t: Throwable) {
                failCount++
                lastErr = t.message
            } finally {
                setBookTransferState(book.id, null)
            }
        }
        val latestBooks = _books.value
        _storageStats.value = repository.calculateStorageStats(latestBooks)
        AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
        if (okCount > 0) {
            _syncFeedbackMessage.value = if (failCount > 0) {
                "已下载 $okCount 本书至本地（$failCount 本失败）"
            } else {
                "已下载 $okCount 本书至本地"
            }
        } else if (failCount > 0) {
            _errorMessage.value = lastErr?.takeIf { it.isNotBlank() } ?: "下载云端书籍失败"
        }
    }
}

/**
 * Deletes heavy local book binaries while preserving cover art, reading progress, bookmarks,
 * shelves, and cloud blob pointers (`isCloudOnly = true`), freeing device storage safely.
 * Only operates on books that already have a verified `cloudBlobKey`.
 */
internal fun AppViewModel.evictLocalBookCopiesImpl(bookIds: Set<String>) {
    val cleanIds = bookIds.filterTo(LinkedHashSet()) { it.isNotBlank() }
    if (cleanIds.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val currentBooks = synchronized(patchLock) {
            consumePendingPatchesLocked(_books.value)
        }
        val eligible = currentBooks.filter {
            it.id in cleanIds && it.isLocalFileFormat && !it.isCloudOnly && !it.cloudBlobKey.isNullOrBlank()
        }
        if (eligible.isEmpty()) {
            _errorMessage.value = "请先将书籍上传至云端后再清理本地副本"
            return@launch
        }
        val activeId = _activeBookId.value
        var evictedCount = 0
        var freedBytes = 0L
        val evictedIds = HashSet<String>(eligible.size)
        for (book in eligible) {
            if (book.id == activeId) continue
            val beforeBytes = book.fileSizeBytes.takeIf { it > 0L }
                ?: book.bookDir.takeIf { it.isNotBlank() }
                    ?.let { File(it, book.format.managedFileName()).takeIf(File::exists)?.length() }
                ?: 0L
            repository.evictLocalBookFilesKeepingCover(book)
            evictedIds.add(book.id)
            evictedCount++
            freedBytes += beforeBytes
        }
        if (evictedIds.isEmpty()) return@launch
        val updatedList = synchronized(patchLock) {
            val cur = consumePendingPatchesLocked(_books.value)
            cur.map { book ->
                if (book.id in evictedIds) {
                    book.copy(
                        sourcePath = "",
                        sourceUri = null,
                        chapters = emptyList(),
                        isCloudOnly = true,
                    )
                } else {
                    book
                }
            }.also { _books.value = it }
        }
        booksSaveJob?.cancel()
        pendingBooksToSave = null
        repository.saveBooksSync(updatedList)
        _storageStats.value = repository.calculateStorageStats(updatedList)
        AppViewModel._managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(updatedList)
        val freedLabel = if (freedBytes > 0L) "，释放约 ${StorageStats.formatBytes(freedBytes)}" else ""
        _syncFeedbackMessage.value = "已清理 $evictedCount 本书的本地文件（已保留云端副本$freedLabel）"
    }
}

internal suspend fun AppViewModel.hydrateCloudOnlyCoversImpl(books: List<BookEntry>) {
    if (books.isEmpty()) return
    val settings = _cloudSyncSettings.value
    if (!settings.configured) return
    val backend = CloudSyncBackendFactory.create(settings)
    val updatedPaths = LinkedHashMap<String, String>()
    for (book in books) {
        if (!book.isCloudOnly || book.cloudCoverKey.isNullOrBlank()) continue
        val path = CloudBookFileSyncManager.downloadCloudCoverIfMissing(
            repo = repository,
            settings = settings,
            book = book,
            backend = backend,
        )
        if (!path.isNullOrBlank()) {
            updatedPaths[book.id] = path
        }
    }
    if (updatedPaths.isEmpty()) return
    val updatedList = synchronized(patchLock) {
        val cur = consumePendingPatchesLocked(_books.value)
        cur.map { book ->
            val newCover = updatedPaths[book.id]
            if (newCover != null && newCover != book.coverPath) {
                book.copy(coverPath = newCover)
            } else {
                book
            }
        }.also { _books.value = it }
    }
    repository.saveBooks(updatedList)
    for (book in updatedList) {
        if (book.id in updatedPaths) {
            CoverAssetCache.invalidateBook(book.id, null)
            runCatching { CoverAssetCache.ensureLoaded(book) }
        }
    }
}
