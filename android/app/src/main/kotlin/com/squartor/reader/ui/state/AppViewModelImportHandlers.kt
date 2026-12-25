package com.squartor.reader.ui.state

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.squartor.reader.data.BookRepository
import com.squartor.reader.data.BookRepositoryPersistence
import com.squartor.reader.data.CloudAssetsSyncManager
import com.squartor.reader.data.isUserEditedCustomCoverPath
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.screens.cleanFolderSeriesName
import com.squartor.reader.ui.screens.normalizeSeriesBaseTitle
import com.squartor.reader.ui.screens.normalizeSeriesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

internal fun AppViewModel.syncFromCloudImpl() {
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
            val payload = repository.downloadCloudSync(settings)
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
                preferRemoteSettings = true,
                localDeletedBookTombstones = localTombstones,
                localRecentRemovedTombstones = localRecentRemovedTombstones,
                localRecentHiddenBookIds = _recentHiddenBookIds.value,
                localRecentHiddenBeforeMillis = _recentHiddenBeforeMillis.value,
                localFonts = _fonts.value,
                localDeletedFontTombstones = localFontTombstones,
                localDeletedBookmarkTombstones = localBookmarkTombstones,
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

            // 2. Restore online browse preferences, search history, update seen watermarks & render lab preferences
            importOnlineBrowsePrefsJson(
                context = app,
                prefsObj = mergeResult.onlineBrowsePrefs,
                preferRemote = true,
                fallbackRemoteUpdatedAtMillis = mergeResult.remotePayloadUpdatedAtMillis,
            )
            runCatching {
                com.squartor.reader.ui.screens.OnlineComicUpdateStore.importCloudSyncSeenWatermarksJson(
                    app,
                    mergeResult.comicUpdatesSeenWatermarks,
                )
            }
            val labChanged = runCatching {
                com.squartor.reader.ui.glass.RenderPerfLabState.importCloudSyncJson(
                    app,
                    mergeResult.renderPerfLabPrefs,
                    overwriteAll = true,
                )
            }.getOrDefault(false)

            // 3-6. Apply merged settings, shelves, books, stats, pending local-book backfill, and online covers
            val applyOutcome = applyMergedCloudSyncResultImpl(
                mergeResult = mergeResult,
                localBooks = localBooks,
                countPendingBackfill = true,
            )
            val pendingBackfillCount = applyOutcome.pendingBackfillCount

            val updatedSettings = _cloudSyncSettings.value.copy(
                enabled = true,
                lastDownloadAtMillis = System.currentTimeMillis(),
            )
            _cloudSyncSettings.value = updatedSettings
            repository.saveCloudSyncSettings(updatedSettings)
            markCloudSyncSucceeded()
            _errorMessage.value = null

            val summaryParts = mutableListOf<String>()
            if (mergeResult.styleChanged || mergeResult.ttsSettingsChanged || labChanged) summaryParts.add("应用设置")
            if (veneraRestored > 0 || legadoRestored > 0) summaryParts.add("书源与 Cookie")
            if (mergeResult.booksChanged ||
                mergeResult.readingStatsChanged ||
                mergeResult.recentTransientBooksChanged ||
                mergeResult.recentHiddenBookIdsChanged ||
                mergeResult.recentHiddenBeforeMillisChanged
            ) {
                summaryParts.add("进度与统计")
            }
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

internal data class CloudSyncApplyOutcome(
    val appliedStyleUpdatedAtMillis: Long? = null,
    val appliedTtsUpdatedAtMillis: Long? = null,
    val pendingBackfillCount: Int = 0,
)

/**
 * Single source of truth for committing a merged WebDAV cloud sync result into in-memory
 * StateFlows, disk persistence, pending local-book backfill storage, and lazy online cover hydration.
 */
internal suspend fun AppViewModel.applyMergedCloudSyncResultImpl(
    mergeResult: com.squartor.reader.data.CloudSyncMergeResult,
    localBooks: List<BookEntry>,
    countPendingBackfill: Boolean = false,
): CloudSyncApplyOutcome {
    var appliedStyleTs: Long? = null
    var appliedTtsTs: Long? = null

    if (mergeResult.styleChanged && mergeResult.style != null) {
        styleSaveJob?.cancel()
        pendingStyleToSave = null
        _seriesDrawerGridMode.value = mergeResult.style.seriesDrawerGridMode
        _statsGroupBySeries.value = mergeResult.style.statsGroupBySeries
        _style.value = mergeResult.style
        val ts = mergeResult.styleUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        repository.saveStyle(
            mergeResult.style,
            updatedAtMillis = ts,
            touchTimestamp = true,
            fieldTimestampsOverride = mergeResult.styleFieldTimestamps.takeIf { it.isNotEmpty() },
        )
        appliedStyleTs = ts
    } else if (mergeResult.styleFieldTimestamps.isNotEmpty()) {
        repository.saveStyleFieldTimestamps(mergeResult.styleFieldTimestamps)
    }
    if (mergeResult.ttsSettingsChanged && mergeResult.ttsSettings != null) {
        _ttsSettings.value = mergeResult.ttsSettings
        val ts = mergeResult.ttsSettingsUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        repository.saveTtsSettings(mergeResult.ttsSettings, updatedAtMillis = ts, touchTimestamp = true)
        appliedTtsTs = ts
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
    // Backfill OnlineComicHistoryCache for merged online comics (both shelf & transient) so
    // tapping an online comic card shows synced chapter/page history immediately on Frame 0.
    runCatching {
        val app = getApplication<android.app.Application>()
        val allOnlineComics = buildList {
            for (b in mergeResult.books) {
                if (b.remoteComicMeta != null) add(b)
            }
            for (b in (mergeResult.recentTransientBooks ?: _recentTransientBooks.value)) {
                if (b.remoteComicMeta != null) add(b)
            }
        }
        for (book in allOnlineComics) {
            val meta = book.remoteComicMeta ?: continue
            if (book.currentChapterIndex > 0 || book.currentPage > 0 || (book.lastReadAtMillis ?: 0L) > 0L) {
                val existing = OnlineComicHistoryCache.loadProgress(app, meta.sourceKey, meta.comicId)
                val shouldUpdate = existing == null ||
                    book.currentChapterIndex > existing.first ||
                    (book.currentChapterIndex == existing.first && book.currentPage > existing.second)
                if (shouldUpdate) {
                    OnlineComicHistoryCache.saveProgress(
                        context = app,
                        sourceKey = meta.sourceKey,
                        comicId = meta.comicId,
                        chapterIndex = book.currentChapterIndex,
                        page = book.currentPage,
                    )
                }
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
    if (mergeResult.deletedBookTombstonesChanged) {
        repository.saveDeletedBookTombstones(mergeResult.deletedBookTombstones)
    }
    if (mergeResult.deletedFontTombstonesChanged) {
        repository.saveDeletedFontTombstones(mergeResult.deletedFontTombstones)
    }
    if (mergeResult.deletedBookmarkTombstonesChanged) {
        repository.saveDeletedBookmarkTombstones(mergeResult.deletedBookmarkTombstones)
        synchronized(deletedBookmarkTombstonesOverlayLock) {
            deletedBookmarkTombstonesOverlay.clear()
            deletedBookmarkTombstonesClearedIds.clear()
        }
    }
    if (mergeResult.fontsChanged && mergeResult.fonts != null) {
        _fonts.value = mergeResult.fonts
        repository.saveFonts(mergeResult.fonts)
        for (removedFont in mergeResult.deletedLocalFonts) {
            com.squartor.reader.ui.theme.evictCachedUiFontFamily(removedFont.path)
            repository.deleteFontFile(removedFont)
        }
    }
    if (mergeResult.recentRemovedTombstonesChanged) {
        repository.saveRecentRemovedTombstones(mergeResult.recentRemovedTombstones)
        synchronized(recentRemovedTombstonesOverlayLock) {
            recentRemovedTombstonesOverlay.clear()
            recentRemovedTombstonesClearedKeys.clear()
        }
    }
    if (mergeResult.recentHiddenBookIdsChanged && mergeResult.recentHiddenBookIds != null) {
        _recentHiddenBookIds.value = mergeResult.recentHiddenBookIds
        persistRecentHiddenBookIds(mergeResult.recentHiddenBookIds)
    }
    if (mergeResult.recentHiddenBeforeMillisChanged) {
        _recentHiddenBeforeMillis.value = mergeResult.recentHiddenBeforeMillis
        persistRecentHiddenBeforeMillis(mergeResult.recentHiddenBeforeMillis)
    }
    if (mergeResult.recentTransientBooksChanged && mergeResult.recentTransientBooks != null) {
        _recentTransientBooks.value = mergeResult.recentTransientBooks
        persistRecentTransientBooks(mergeResult.recentTransientBooks)
    }

    val pendingBackfillCount = when {
        mergeResult.unmatchedRemoteLocalBooks.isNotEmpty() ->
            repository.mergeAndSavePendingCloudBooks(mergeResult.unmatchedRemoteLocalBooks)
        countPendingBackfill -> repository.loadPendingCloudBooks().size
        else -> 0
    }

    val missingShelfOnlineBooks = mergeResult.books.filter { book ->
        !com.squartor.reader.data.CloudAssetsSyncManager.isCustomCloudCoverKey(book.cloudCoverKey) &&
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

    val missingCloudOnlyCoverBooks = mergeResult.books.filter { book ->
        book.isCloudOnly &&
            !book.cloudCoverKey.isNullOrBlank() &&
            !com.squartor.reader.data.CloudAssetsSyncManager.isCustomCloudCoverKey(book.cloudCoverKey) &&
            (book.id in mergeResult.addedCloudOnlyBookIds ||
                book.coverPath.isNullOrBlank() ||
                !File(book.coverPath).exists())
    }
    if (missingCloudOnlyCoverBooks.isNotEmpty()) {
        viewModelScope.launch(Dispatchers.IO) {
            hydrateCloudOnlyCoversImpl(missingCloudOnlyCoverBooks)
        }
    }

    val needsCustomCoverOrFontHydration =
        mergeResult.updatedCustomCoverBookIds.isNotEmpty() ||
            mergeResult.remoteFontsToHydrate.isNotEmpty() ||
            mergeResult.shouldApplyRemoteAppFont ||
            mergeResult.shouldApplyRemoteReaderFont ||
            mergeResult.books.any { book ->
                com.squartor.reader.data.CloudAssetsSyncManager.isCustomCloudCoverKey(book.cloudCoverKey) &&
                    (book.coverPath.isNullOrBlank() ||
                        !File(book.coverPath).isFile ||
                        !with(BookRepositoryPersistence) {
                            isUserEditedCustomCoverPath(book.coverPath)
                        })
            }
    if (needsCustomCoverOrFontHydration) {
        viewModelScope.launch(Dispatchers.IO) {
            hydrateSyncedCustomCoversAndFontsImpl(mergeResult)
        }
    }

    return CloudSyncApplyOutcome(
        appliedStyleUpdatedAtMillis = appliedStyleTs,
        appliedTtsUpdatedAtMillis = appliedTtsTs,
        pendingBackfillCount = pendingBackfillCount,
    )
}

internal fun exportOnlineBrowsePrefsJson(context: android.content.Context): org.json.JSONObject {
    val timestamps = com.squartor.reader.ui.screens.loadOnlineBrowsePrefTimestamps(context)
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
        if (timestamps.isNotEmpty()) {
            val tsObj = org.json.JSONObject()
            for ((k, v) in timestamps) {
                if (v > 0L) tsObj.put(k, v)
            }
            if (tsObj.length() > 0) {
                put("fieldTimestamps", tsObj)
            }
        }
    }
}

internal fun importOnlineBrowsePrefsJson(
    context: android.content.Context,
    prefsObj: org.json.JSONObject?,
    preferRemote: Boolean = false,
    fallbackRemoteUpdatedAtMillis: Long = 0L,
): Boolean {
    if (prefsObj == null || prefsObj.length() == 0) return false
    var anyChanged = false
    runCatching {
        val localTs = com.squartor.reader.ui.screens.loadOnlineBrowsePrefTimestamps(context)
        val remoteTsObj = prefsObj.optJSONObject("fieldTimestamps")
        fun remoteFieldTs(fieldKey: String): Long {
            val explicit = remoteTsObj?.optLong(fieldKey, 0L)?.takeIf { it > 0L }
            return explicit ?: fallbackRemoteUpdatedAtMillis.coerceAtLeast(1L)
        }
        fun shouldApplyField(fieldKey: String): Boolean {
            if (preferRemote) return true
            val rTs = remoteFieldTs(fieldKey)
            val lTs = localTs[fieldKey] ?: 0L
            if (lTs <= 0L) {
                // Local never recorded an explicit edit for this field: adopt remote value cleanly.
                return !com.squartor.reader.ui.screens.hasSavedOnlineBrowsePrefValue(context, fieldKey) || rTs > 0L
            }
            return rTs > lTs
        }

        val browseModeRaw = prefsObj.optString("browseMode", "")
        if (browseModeRaw.isNotEmpty() && shouldApplyField("browseMode")) {
            val targetMode = when (browseModeRaw) {
                com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel.name ->
                    com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel
                com.squartor.reader.ui.screens.OnlineBrowseMode.Comic.name ->
                    com.squartor.reader.ui.screens.OnlineBrowseMode.Comic
                else -> null
            }
            if (targetMode != null) {
                val curMode = com.squartor.reader.ui.screens.loadSavedOnlineBrowseMode(context)
                com.squartor.reader.ui.screens.saveOnlineBrowseMode(
                    context = context,
                    mode = targetMode,
                    updatedAtMillis = remoteFieldTs("browseMode"),
                    fromCloudSync = true,
                )
                if (curMode != targetMode) anyChanged = true
            }
        }

        val viewModeRaw = prefsObj.optString("viewMode", "")
        if (viewModeRaw.isNotEmpty() && shouldApplyField("viewMode")) {
            val targetView = when (viewModeRaw) {
                com.squartor.reader.ui.screens.OnlineComicViewMode.List.name ->
                    com.squartor.reader.ui.screens.OnlineComicViewMode.List
                com.squartor.reader.ui.screens.OnlineComicViewMode.Grid3.name ->
                    com.squartor.reader.ui.screens.OnlineComicViewMode.Grid3
                else -> null
            }
            if (targetView != null) {
                val curView = com.squartor.reader.ui.screens.loadSavedOnlineViewMode(context)
                com.squartor.reader.ui.screens.saveOnlineViewMode(
                    context = context,
                    mode = targetView,
                    updatedAtMillis = remoteFieldTs("viewMode"),
                    fromCloudSync = true,
                )
                if (curView != targetView) anyChanged = true
            }
        }

        val flowRaw = prefsObj.optString("browseFlow", "")
        if (flowRaw.isNotEmpty() && shouldApplyField("browseFlow")) {
            val targetFlow = when (flowRaw) {
                com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll.name ->
                    com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll
                com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged.name ->
                    com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged
                else -> null
            }
            if (targetFlow != null) {
                val curFlow = com.squartor.reader.ui.screens.loadSavedOnlineFeedBrowseFlow(context)
                com.squartor.reader.ui.screens.saveOnlineFeedBrowseFlow(
                    context = context,
                    flow = targetFlow,
                    updatedAtMillis = remoteFieldTs("browseFlow"),
                    fromCloudSync = true,
                )
                if (curFlow != targetFlow) anyChanged = true
            }
        }

        val comicKey = prefsObj.optString("comicSourceKey", "").trim()
        if (comicKey.isNotEmpty() && shouldApplyField("comicSourceKey")) {
            val curKey = com.squartor.reader.ui.screens.loadSavedComicSourceKey(context)
            com.squartor.reader.ui.screens.saveComicSourceKey(
                context = context,
                sourceKey = comicKey,
                updatedAtMillis = remoteFieldTs("comicSourceKey"),
                fromCloudSync = true,
            )
            if (curKey != comicKey) anyChanged = true
        }

        val novelUrl = prefsObj.optString("novelSourceUrl", "").trim()
        if (novelUrl.isNotEmpty() && shouldApplyField("novelSourceUrl")) {
            val curUrl = com.squartor.reader.ui.screens.loadSavedNovelSourceUrl(context)
            com.squartor.reader.ui.screens.saveNovelSourceUrl(
                context = context,
                sourceUrl = novelUrl,
                updatedAtMillis = remoteFieldTs("novelSourceUrl"),
                fromCloudSync = true,
            )
            if (curUrl != novelUrl) anyChanged = true
        }

        val histArr = prefsObj.optJSONArray("searchHistory")
        if (histArr != null && histArr.length() > 0) {
            val localHist = com.squartor.reader.ui.screens.loadOnlineSearchHistory(context)
            val remoteFirst = shouldApplyField("searchHistory")
            val merged = buildList {
                if (remoteFirst) {
                    for (i in 0 until histArr.length()) {
                        val s = histArr.optString(i, "").trim()
                        if (s.isNotEmpty() && !contains(s)) add(s)
                    }
                    for (local in localHist) {
                        if (local.isNotBlank() && !contains(local)) add(local)
                    }
                } else {
                    for (local in localHist) {
                        if (local.isNotBlank() && !contains(local)) add(local)
                    }
                    for (i in 0 until histArr.length()) {
                        val s = histArr.optString(i, "").trim()
                        if (s.isNotEmpty() && !contains(s)) add(s)
                    }
                }
            }.take(12)
            if (merged != localHist) {
                com.squartor.reader.ui.screens.saveOnlineSearchHistory(
                    context = context,
                    list = merged,
                    updatedAtMillis = maxOf(remoteFieldTs("searchHistory"), localTs["searchHistory"] ?: 0L),
                    fromCloudSync = true,
                )
                anyChanged = true
            }
        }
    }
    if (anyChanged) {
        com.squartor.reader.ui.screens.OnlineBrowsePrefsSyncBus.notifySyncedFromCloud()
    }
    return anyChanged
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
                val keepUserCustom = with(BookRepositoryPersistence) {
                    isUserEditedCustomCoverPath(b.coverPath)
                } || CloudAssetsSyncManager.isCustomCloudCoverKey(b.cloudCoverKey)
                if (path != null && !keepUserCustom && (b.coverPath.isNullOrBlank() || !File(b.coverPath).isFile)) {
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

internal fun AppViewModel.storeImportedBooksBatchImpl(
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
    val cloudHydrationReplacements = LinkedHashMap<String, BookEntry>()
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
            if (existingMatch != null && existingMatch.isCloudOnly && existingMatch.id !in cloudHydrationReplacements) {
                val safeChapterIdx = if (book.chapters.isNotEmpty()) {
                    existingMatch.currentChapterIndex.coerceIn(0, book.chapters.lastIndex)
                } else {
                    existingMatch.currentChapterIndex.coerceAtLeast(0)
                }
                val resolvedCover = existingMatch.coverPath?.takeIf { it.isNotBlank() && File(it).exists() }
                    ?: book.coverPath
                val hydrated = existingMatch.copy(
                    bookDir = book.bookDir,
                    sourcePath = book.sourcePath,
                    chapters = book.chapters,
                    coverPath = resolvedCover,
                    currentChapterIndex = safeChapterIdx,
                    wordCount = existingMatch.wordCount ?: book.wordCount,
                    storageMode = book.storageMode,
                    sourceUri = book.sourceUri,
                    fileSizeBytes = book.fileSizeBytes.takeIf { it > 0L } ?: existingMatch.fileSizeBytes,
                    sourceSha256 = book.sourceSha256 ?: existingMatch.sourceSha256,
                    shelfName = existingMatch.shelfName ?: normalizedTargetShelf,
                    isCloudOnly = false,
                )
                cloudHydrationReplacements[existingMatch.id] = hydrated
                acceptedByContentKey.getOrPut(contentKey) { mutableListOf() }.add(hydrated)
                acceptedSourceKeys.addAll(srcKeys)
            } else if (existingMatch == null && !duplicateInBatch) {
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
    if (acceptedRaw.isEmpty() && reassignedExistingIds.isEmpty() && cloudHydrationReplacements.isEmpty()) return emptyList()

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
            val hydrated = cloudHydrationReplacements[book.id]
            when {
                hydrated != null -> hydrated.also { updatedExisting.add(it) }
                normalizedTargetShelf != null && book.id in reassignedExistingIds ->
                    book.copy(shelfName = normalizedTargetShelf).also { updatedExisting.add(it) }
                else -> book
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

internal fun AppViewModel.finishImportBannerImpl(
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
