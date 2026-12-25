package com.squartor.reader.ui.state

import com.squartor.reader.ui.state.AppViewModel.Companion.computeDailyTotals
import com.squartor.reader.ui.state.AppViewModel.Companion.computeReadingProgress
import com.squartor.reader.ui.state.AppViewModel.Companion.selectHeroBook
import com.squartor.reader.ui.state.AppViewModel.Companion.sortRecentBooks
import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BOOK_FINISHED_PROGRESS_THRESHOLD
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.screens.selectWaterfallBookIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

internal fun AppViewModel.loadInitialStateImpl() {
    initialLoadJob = viewModelScope.launch(Dispatchers.IO) {
        _loading.value = true
        var initialBooks: List<BookEntry> = emptyList()
        var loadSucceeded = false
        var booksPrefValid = false
        var deferredPrefsSnapshot: Map<String, *>? = null
        try {
            coroutineScope {
                val app = getApplication<Application>()
                val prefsSnapshot = repository.prefsSnapshot()
                deferredPrefsSnapshot = prefsSnapshot
                val styleDef = async { repository.loadStyle(prefsSnapshot) }
                val fontsDef = async { repository.loadFonts(prefsSnapshot) }
                val shelvesDef = async { repository.loadShelves(prefsSnapshot) }
                val statsDef = async { repository.loadReadingStats(prefsSnapshot) }
                val cloudDef = async { repository.loadCloudSyncSettings(prefsSnapshot) }
                val booksDef = async { repository.loadBooksWithStatus(prefsSnapshot) }
                val recentTransientDef = async { loadRecentTransientBooksFromPrefs(app) }
                val recentHiddenBeforeDef = async { loadRecentHiddenBeforeMillis(app) }
                val recentHiddenIdsDef = async { loadRecentHiddenBookIds(app) }

                val loadedStyle = styleDef.await()
                // Pre-populate ConcurrentHashMap custom UI font cache on Dispatchers.IO while books/stats
                // finish decoding so Frame-0 `rememberSquartorUiFontFamily` hits RAM in <0.1ms!
                val fontPrewarmDef = async {
                    val customPath = loadedStyle.appFontPath?.trim()?.takeIf { it.isNotEmpty() }
                    if (customPath != null) {
                        runCatching { com.squartor.reader.ui.theme.buildCustomUiFontFamilyOrNull(customPath) }
                    }
                }
                val loadedFonts = fontsDef.await()
                val loadedShelves = shelvesDef.await()
                var loadedStats = statsDef.await()
                val loadedCloud = cloudDef.await()
                val loadedRecentTransient = recentTransientDef.await()
                val loadedRecentHiddenBefore = recentHiddenBeforeDef.await()
                val loadedRecentHiddenIds = recentHiddenIdsDef.await()
                val (rawBooks, rawPrefValid) = booksDef.await()
                booksPrefValid = rawPrefValid
                booksIndexValid = rawPrefValid
                val (dedupedBooks, mergedStats) = if (rawPrefValid) {
                    deduplicateBooksWithStatsImpl(rawBooks, loadedStats)
                } else {
                    rawBooks to loadedStats
                }
                loadedStats = mergedStats
                var healedWebComicProgress = false
                val normalizedBooks = dedupedBooks.map { book ->
                    if (book.format == BookFormat.webComic &&
                        !book.isFinished &&
                        book.chapters.size >= 2 &&
                        (book.currentChapterIndex > 0 || book.currentPage > 0)
                    ) {
                        val healed = AppViewModel.computeReadingProgress(
                            chapterCount = book.chapters.size,
                            chapterIndex = book.currentChapterIndex,
                            page = book.currentPage,
                            pageCount = book.pageCount.coerceAtLeast(1),
                            chapters = book.chapters,
                            scopeByComicTrack = true,
                        )
                        if (kotlin.math.abs(healed - book.progress) >= 0.015) {
                            healedWebComicProgress = true
                            book.copy(
                                progress = healed,
                                finishedAtMillis = if (healed >= BOOK_FINISHED_PROGRESS_THRESHOLD) {
                                    book.finishedAtMillis ?: book.lastReadAtMillis ?: System.currentTimeMillis()
                                } else {
                                    book.finishedAtMillis
                                },
                            )
                        } else {
                            book
                        }
                    } else {
                        book
                    }
                }
                if (healedWebComicProgress && rawPrefValid) {
                    runCatching { repository.saveBooks(normalizedBooks) }
                }
                initialBooks = normalizedBooks
                loadSucceeded = true

                // Ensure custom UI font cache finishes warming off-thread before publishing style
                fontPrewarmDef.await()

                _seriesDrawerGridMode.value = loadedStyle.seriesDrawerGridMode
                _statsGroupBySeries.value = loadedStyle.statsGroupBySeries
                _style.value = loadedStyle
                val mergedFonts = mergeActiveFontsIntoLibrary(loadedFonts, loadedStyle)
                if (mergedFonts != loadedFonts) {
                    runCatching { repository.saveFonts(mergedFonts) }
                }
                _fonts.value = mergedFonts
                _shelves.value = loadedShelves
                _readingStats.value = loadedStats
                _dailyReadingTotals.value = computeDailyTotals(loadedStats)
                _cloudSyncSettings.value = loadedCloud
                if (_recentTransientBooks.value.isEmpty() && loadedRecentTransient.isNotEmpty()) {
                    _recentTransientBooks.value = loadedRecentTransient
                }
                if (_recentHiddenBeforeMillis.value == 0L && loadedRecentHiddenBefore != 0L) {
                    _recentHiddenBeforeMillis.value = loadedRecentHiddenBefore
                }
                if (_recentHiddenBookIds.value.isEmpty() && loadedRecentHiddenIds.isNotEmpty()) {
                    _recentHiddenBookIds.value = loadedRecentHiddenIds
                }
                repository.loadCachedStorageStats(prefsSnapshot)?.let { cachedStorage ->
                    _storageStats.value = cachedStorage
                }
                _books.value = normalizedBooks
                _errorMessage.value = if (rawPrefValid) null else "书籍索引格式异常，已跳过自动清理以保护数据"
            }
        } catch (t: Throwable) {
            _errorMessage.value = "加载数据失败：${t.message ?: "未知错误"}"
        } finally {
            _loading.value = false
        }
        if (loadSucceeded) {
            autoDownloadFromCloudOnColdStartImpl()
        }
        val startupStyle = _style.value
        val heroTarget = selectHeroBook(initialBooks)
        val recentCovers = sortRecentBooks(initialBooks)
            .asSequence()
            .filter { !it.coverPath.isNullOrBlank() && it.id != heroTarget?.id }
            .take(24)
            .toList()
        // Preload top 12 recent covers during Splash Stage 1 so the ENTIRE first screen of
        // Home, Shelf (`在读`), AND weekly Stats hits 100% RAM cache before Frame 0 draws!
        val visibleRecentTargets = recentCovers.take(12)
        val booksByIdForPrewarm = initialBooks.associateBy { it.id }
        val waterfallIds = selectWaterfallBookIds(
            initialBooks,
            maxCount = 48,
            hideR18 = startupStyle.hideR18InWaterfall,
        )
        val waterfallTargets = buildList {
            val seen = HashSet<String>(56)
            if (heroTarget != null && !heroTarget.coverPath.isNullOrBlank() && seen.add(heroTarget.id)) {
                add(heroTarget)
            }
            for (id in waterfallIds) {
                val b = booksByIdForPrewarm[id]
                if (b != null && !b.coverPath.isNullOrBlank() && seen.add(b.id)) {
                    add(b)
                }
            }
        }
        if (waterfallTargets.isEmpty() && visibleRecentTargets.isEmpty()) {
            _startupPrewarmReady.value = true
        } else {
            val sysDark = (getApplication<Application>().resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val initLight = startupStyle.isEffectiveLight(sysDark)
            val initFilter = startupStyle.activeWaterfallFilter(initLight)
            var armedPrimary = Color.Unspecified
            withTimeoutOrNull(1800L) {
                runCatching {
                    CoverAssetCache.preloadStartupStage1(
                        heroBook = heroTarget,
                        visibleRecentBooks = visibleRecentTargets,
                        waterfallBooks = waterfallTargets,
                        onHeroLoaded = {
                            val wallpaperFallbackSeed = com.squartor.reader.resolveSystemWallpaperSeedColor(
                                getApplication(),
                                isLight = initLight,
                            ) ?: AppThemeId.wallpaper.seedColor
                            val initSeed = when (startupStyle.themeColorSource) {
                                ThemeColorSource.bookCover ->
                                    CoverAssetCache.getExtractedCoverColor(heroTarget) ?: wallpaperFallbackSeed
                                ThemeColorSource.custom ->
                                    startupStyle.customThemeColorValue?.let { Color(it) } ?: AppThemeId.wine.seedColor
                                ThemeColorSource.wallpaper -> wallpaperFallbackSeed
                            }
                            armedPrimary = buildPaletteFromSeed(
                                seed = initSeed,
                                isLight = initLight,
                                label = startupStyle.themeColorSource.label,
                                id = if (startupStyle.themeColorSource == ThemeColorSource.custom) AppThemeId.wine else AppThemeId.wallpaper,
                            ).primary
                            CoverAssetCache.setActiveWaterfallGradientTarget(armedPrimary, initFilter, initLight)
                        },
                    )
                    if (armedPrimary != Color.Unspecified &&
                        (initFilter == LightWaterfallFilter.duotone || initFilter == LightWaterfallFilter.tritone)
                    ) {
                        // Top up any tiles baked before onHeroLoaded (e.g. heroTarget itself) in parallel.
                        CoverAssetCache.prewarmWaterfallGradientTiles(
                            bookIds = waterfallIds,
                            washSeedColor = armedPrimary,
                            filterMode = initFilter,
                            isLight = initLight,
                        )
                    }
                    // Pre-blur the top Hero online comic's Detail header right inside Stage 1 (~3ms off-thread)
                    // so tapping the center Hero card immediately after Splash lifts hits a warm blurred header!
                    val topOnlineMeta = heroTarget?.remoteComicMeta
                    if (heroTarget != null && topOnlineMeta != null) {
                        val prewarmKey = "${topOnlineMeta.sourceKey}::${topOnlineMeta.comicId}"
                        if (com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.get(prewarmKey) == null) {
                            val bmp = CoverAssetCache.getRawCoverBitmap(heroTarget.id)
                            if (bmp != null && !bmp.isRecycled) {
                                com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.getOrCreate(prewarmKey, bmp)
                            }
                        }
                    }
                }
            }
            _startupPrewarmReady.value = true
            // Pre-warm EPUB fixed-layout metadata off-thread for the Hero & top visible recent EPUBs
            // so the very first Reader Hero tap hits RAM cache in 0ms (no main-thread ZIP/Jsoup parse!).
            val fixedLayoutPrewarmTargets = buildList {
                if (heroTarget != null) add(heroTarget)
                visibleRecentTargets.take(4).forEach { if (it.id != heroTarget?.id) add(it) }
            }.filter { b ->
                b.format == BookFormat.epub &&
                    b.sourcePath.isNotBlank() &&
                    !b.sourcePath.startsWith("content://")
            }
            if (fixedLayoutPrewarmTargets.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    delay(120L)
                    for (b in fixedLayoutPrewarmTargets) {
                        if (com.squartor.reader.data.EpubStreamEngine.getCachedFixedLayoutMetadata(b.sourcePath, b.bookDir) == null) {
                            runCatching {
                                if (java.io.File(b.sourcePath).exists()) {
                                    com.squartor.reader.data.EpubStreamEngine.inspectFixedLayout(b.sourcePath, b.bookDir)
                                }
                            }
                        }
                    }
                }
            }
            val remainingRecent = recentCovers.drop(12)
            if (remainingRecent.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    delay(2_800L)
                    var waited = 0
                    while (deferredReorderBusy && waited < 1_500) {
                        delay(80L)
                        waited += 80
                    }
                    runCatching {
                        CoverAssetCache.preloadBooks(
                            books = remainingRecent,
                            includeExtendedAssets = false,
                            coalesceBatchUpdates = true,
                            isHomeRelevant = false,
                        )
                    }
                }
            }
        }
        // Defer non-Frame-0 loaders (archived TTS KeyStore2 IPC + unused session jsonl scan)
        // strictly off the Splash critical path for both empty and non-empty libraries.
        val postStartPrefs = deferredPrefsSnapshot
        viewModelScope.launch(Dispatchers.IO) {
            delay(450L)
            runCatching {
                val loadedTtsSettings = repository.loadTtsSettings(postStartPrefs)
                _ttsSettings.value = loadedTtsSettings
                audiobookManager.applySettings(loadedTtsSettings)
            }
            runCatching {
                val loadedSessions = repository.loadReadingSessions()
                if (loadedSessions.isNotEmpty()) {
                    _readingSessions.value = loadedSessions
                }
            }
        }
        // Warm in-memory online comic history & updates caches off the UI thread ONLY when the
        // online comic extension is enabled, keeping pure local-reader cold start zero-overhead.
        if (_style.value.onlineComicExtensionEnabled) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { OnlineComicHistoryCache.warm(getApplication()) }
                runCatching { com.squartor.reader.ui.screens.OnlineComicUpdateStore.warm(getApplication()) }
            }
        }
        // Defer heavy disk repair, migration, and storage-stats scanning until cold-start
        // interaction settles so the user's very first tap never contends with 165-book disk I/O.
        viewModelScope.launch(Dispatchers.IO) {
            delay(3_200L)
            var waited = 0
            while (deferredReorderBusy && waited < 2_000) {
                delay(100L)
                waited += 100
            }
            runStartupBookRepairAndMigrationV2Impl(
                initialBooks = initialBooks,
                loadSucceeded = loadSucceeded,
                booksPrefValid = booksPrefValid,
            )
            val missingShelfCovers = _books.value.filter { it.hasMissingOnlineCover() }
            val missingTransientCovers = _recentTransientBooks.value.filter { it.hasMissingOnlineCover() }
            if (missingShelfCovers.isNotEmpty() || missingTransientCovers.isNotEmpty()) {
                restoreReconstructedOnlineCoversImpl(
                    books = missingShelfCovers,
                    transientBooks = missingTransientCovers,
                )
            }
        }
        backfillSourceFingerprintsImpl()
    }
}

// ── Appearance, Layout Overrides & Reading Style ──────────────────────────

internal fun AppViewModel.persistDecoupledStylePreferences() {
    val snapshot = buildPersistableStyle()
    pendingStyleToSave = null
    styleSaveJob?.cancel()
    // SharedPreferences.apply() is asynchronous & non-blocking; commit immediately so discrete
    // toggles (series view mode, stats group-by-series) are never lost on rapid close.
    repository.saveStyle(snapshot)
    markLocalCloudStateDirty()
}

internal suspend fun AppViewModel.prepareWebComicForReadingImpl(
    details: com.squartor.reader.comic.VeneraComicDetails,
    initialChapterIndex: Int = 0,
): BookEntry = withContext(Dispatchers.IO) {
    val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(getApplication())
    val existingOnShelf = _books.value.firstOrNull {
        it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
    }
    if (existingOnShelf != null) {
        if (deferredReorderBusy) {
            val booksDir = File(getApplication<Application>().filesDir, "books").apply { mkdirs() }
            val existingPatch = synchronized(patchLock) { pendingBookPatches[existingOnShelf.id] }
            val effectiveExisting = if (existingPatch != null) {
                applyProgressPatch(existingOnShelf, existingPatch)
            } else {
                existingOnShelf
            }
            val built = com.squartor.reader.comic.WebComicStreamEngine.buildBookEntryFromDetails(
                details = details,
                booksRootDir = booksDir,
                repo = repo,
                existingBook = effectiveExisting,
                initialChapterIndex = initialChapterIndex,
                forceInitialChapter = true,
            ).let { b ->
                if (effectiveExisting.currentChapterIndex != b.currentChapterIndex) {
                    b.copy(currentPage = 0)
                } else {
                    b
                }
            }
            synchronized(patchLock) {
                val curList = _books.value
                val idx = curList.indexOfFirst { it.id == built.id }
                val curStored = if (idx >= 0) curList[idx] else existingOnShelf
                // Keep committed progress & lastReadAtMillis untouched in `_books` while Detail is open
                // over Shelf so `未读` / `在读` / Recent positions stay frozen until Detail Hero lands.
                val shelfMetaUpdated = curStored.copy(
                    title = built.title,
                    author = built.author,
                    chapters = built.chapters,
                    coverPath = built.coverPath ?: curStored.coverPath,
                    synopsis = built.synopsis ?: curStored.synopsis,
                    tags = built.tags,
                    remoteComicMeta = built.remoteComicMeta,
                )
                if (idx >= 0 && shelfMetaUpdated != curStored) {
                    _books.value = curList.toMutableList().apply { this[idx] = shelfMetaUpdated }
                }
                val prevPatch = pendingBookPatches[built.id]
                val sameChAsPatch = prevPatch != null && prevPatch.chapterIndex == built.currentChapterIndex
                pendingBookPatches[built.id] = PendingBookProgress(
                    chapterIndex = built.currentChapterIndex,
                    page = built.currentPage,
                    pageCount = if (sameChAsPatch) prevPatch.pageCount else built.pageCount,
                    progress = prevPatch?.progress ?: curStored.progress,
                    lastReadAtMillis = prevPatch?.lastReadAtMillis ?: curStored.lastReadAtMillis,
                    chapterPageCounts = prevPatch?.chapterPageCounts ?: emptyMap(),
                )
                syncPendingChapterOverlayLocked()
            }
            val cachedCoverBmp = repo.getCachedCoverBitmap(details.sourceKey, details.cover)
                ?: built.coverPath?.takeIf { it.isNotBlank() }?.let { path ->
                    runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()
                }
            if (cachedCoverBmp != null && !cachedCoverBmp.isRecycled) {
                built.coverPath?.takeIf { it.isNotBlank() }?.let { coverKey ->
                    com.squartor.reader.ui.screens.CoverBitmapCache.put(coverKey, cachedCoverBmp.asImageBitmap())
                }
            }
            return@withContext built
        }
        return@withContext upsertWebComicBook(
            details,
            initialChapterIndex = initialChapterIndex,
            forceInitialChapter = true,
        )
    }
    val sessionRoot = File(getApplication<Application>().filesDir, "transient_covers").apply { mkdirs() }
    val prevTransient = _transientOnlineBook.value?.takeIf {
        it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
    } ?: _recentTransientBooks.value.firstOrNull {
        it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
    }
    val savedProg = loadTransientComicProgress(details.sourceKey, details.id)
    val built = com.squartor.reader.comic.WebComicStreamEngine.buildBookEntryFromDetails(
        details = details,
        booksRootDir = sessionRoot,
        repo = repo,
        existingBook = prevTransient,
        initialChapterIndex = initialChapterIndex,
        forceInitialChapter = true,
    )
    val targetCh = initialChapterIndex.coerceIn(0, (built.chapters.size - 1).coerceAtLeast(0))
    val targetPage = if (savedProg != null && savedProg.first == targetCh) savedProg.second.coerceAtLeast(0) else 0
    val entry = built.copy(
        currentChapterIndex = targetCh,
        currentPage = targetPage,
        lastReadAtMillis = prevTransient?.lastReadAtMillis,
    )
    // Seed CoverBitmapCache immediately so Reader Hero open/close ALWAYS flies the real comic cover
    // on Frame 0 (never null -> never falls back to Chapter 1 Page 1 manga content!).
    val cachedCoverBmp = repo.getCachedCoverBitmap(details.sourceKey, details.cover)
        ?: entry.coverPath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()
        }
    if (cachedCoverBmp != null && !cachedCoverBmp.isRecycled) {
        val coverKey = entry.coverPath?.takeIf { it.isNotBlank() }
        if (coverKey != null) {
            com.squartor.reader.ui.screens.CoverBitmapCache.put(coverKey, cachedCoverBmp.asImageBitmap())
        }
    }
    _transientOnlineBook.value = entry
    entry
}

/**
 * Prepares an online light novel (Legado JSON source) for seamless streaming reading:
 * - Reuses existing Shelf entry if collected (preserving progress, bookmarks & independent layout)
 * - Otherwise creates a transient [BookEntry] with cached cover art so Hero flights & reading
 *   progress work identically to local EPUBs without cluttering the Shelf!
 */

internal suspend fun AppViewModel.prepareWebNovelForReadingImpl(
    details: com.squartor.reader.novel.OnlineNovelDetails,
    initialChapterIndex: Int = 0,
): BookEntry = withContext(Dispatchers.IO) {
    val app = getApplication<Application>()
    val repo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(app)
    val existingOnShelf = _books.value.firstOrNull {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    if (existingOnShelf != null) {
        if (deferredReorderBusy) {
            val existingPatch = synchronized(patchLock) { pendingBookPatches[existingOnShelf.id] }
            val effectiveExisting = if (existingPatch != null) {
                applyProgressPatch(existingOnShelf, existingPatch)
            } else {
                existingOnShelf
            }
            val coverBmp = repo.getCachedCoverBitmap(details.summary.sourceUrl, details.coverUrl)
                ?: runCatching { repo.loadCoverBitmap(details.summary.sourceUrl, details.coverUrl) }.getOrNull()
            val built = com.squartor.reader.novel.WebNovelStreamEngine.buildBookEntry(
                context = app,
                details = details,
                existingBook = effectiveExisting,
                initialChapterIndex = initialChapterIndex,
                forceInitialChapter = true,
                coverBitmap = coverBmp,
            ).let { b ->
                if (effectiveExisting.currentChapterIndex != b.currentChapterIndex) {
                    b.copy(currentPage = 0)
                } else {
                    b
                }
            }
            synchronized(patchLock) {
                val curList = _books.value
                val idx = curList.indexOfFirst { it.id == built.id }
                val curStored = if (idx >= 0) curList[idx] else existingOnShelf
                val shelfMetaUpdated = curStored.copy(
                    title = built.title,
                    author = built.author,
                    chapters = built.chapters,
                    coverPath = built.coverPath ?: curStored.coverPath,
                    synopsis = built.synopsis ?: curStored.synopsis,
                    tags = built.tags,
                    remoteNovelMeta = built.remoteNovelMeta,
                )
                if (idx >= 0 && shelfMetaUpdated != curStored) {
                    _books.value = curList.toMutableList().apply { this[idx] = shelfMetaUpdated }
                }
                val prevPatch = pendingBookPatches[built.id]
                val sameChAsPatch = prevPatch != null && prevPatch.chapterIndex == built.currentChapterIndex
                pendingBookPatches[built.id] = PendingBookProgress(
                    chapterIndex = built.currentChapterIndex,
                    page = built.currentPage,
                    pageCount = if (sameChAsPatch) prevPatch.pageCount else built.pageCount,
                    progress = prevPatch?.progress ?: curStored.progress,
                    lastReadAtMillis = prevPatch?.lastReadAtMillis ?: curStored.lastReadAtMillis,
                    chapterPageCounts = prevPatch?.chapterPageCounts ?: emptyMap(),
                )
                syncPendingChapterOverlayLocked()
            }
            if (coverBmp != null && !coverBmp.isRecycled) {
                built.coverPath?.takeIf { it.isNotBlank() }?.let { coverKey ->
                    com.squartor.reader.ui.screens.CoverBitmapCache.put(coverKey, coverBmp.asImageBitmap())
                }
            }
            return@withContext built
        }
        return@withContext upsertWebNovelBook(
            details = details,
            initialChapterIndex = initialChapterIndex,
            forceInitialChapter = true,
        )
    }
    val prevTransient = _transientOnlineBook.value?.takeIf {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    } ?: _recentTransientBooks.value.firstOrNull {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    val coverBmp = repo.getCachedCoverBitmap(details.summary.sourceUrl, details.coverUrl)
        ?: runCatching { repo.loadCoverBitmap(details.summary.sourceUrl, details.coverUrl) }.getOrNull()
    val entry = com.squartor.reader.novel.WebNovelStreamEngine.buildBookEntry(
        context = app,
        details = details,
        existingBook = prevTransient,
        initialChapterIndex = initialChapterIndex,
        forceInitialChapter = true,
        coverBitmap = coverBmp,
    ).copy(lastReadAtMillis = prevTransient?.lastReadAtMillis)
    if (coverBmp != null && !coverBmp.isRecycled) {
        entry.coverPath?.takeIf { it.isNotBlank() }?.let { coverKey ->
            com.squartor.reader.ui.screens.CoverBitmapCache.put(coverKey, coverBmp.asImageBitmap())
        }
    }
    _transientOnlineBook.value = entry
    entry
}

internal suspend fun AppViewModel.upsertWebNovelBookImpl(
    details: com.squartor.reader.novel.OnlineNovelDetails,
    initialChapterIndex: Int = 0,
    forceInitialChapter: Boolean = false,
    customShelfNames: Set<String>? = null,
): BookEntry = withContext(Dispatchers.IO) {
    val app = getApplication<Application>()
    val repo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(app)
    val rawExisting = _books.value.firstOrNull {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    val existing = rawExisting?.let { stored ->
        val patch = synchronized(patchLock) { pendingBookPatches[stored.id] }
        if (patch != null) applyProgressPatch(stored, patch) else stored
    }
    val prevTransient = _transientOnlineBook.value?.takeIf {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    } ?: _recentTransientBooks.value.firstOrNull {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    val coverBmp = repo.getCachedCoverBitmap(details.summary.sourceUrl, details.coverUrl)
        ?: runCatching { repo.loadCoverBitmap(details.summary.sourceUrl, details.coverUrl) }.getOrNull()
    val built = com.squartor.reader.novel.WebNovelStreamEngine.buildBookEntry(
        context = app,
        details = details,
        existingBook = existing ?: prevTransient,
        initialChapterIndex = initialChapterIndex,
        forceInitialChapter = forceInitialChapter,
        coverBitmap = coverBmp,
    )
    val normalizedShelves = customShelfNames
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() && it != com.squartor.reader.model.DEFAULT_SHELF_NAME }
        ?.distinct()
    val stampedBuilt = if (existing == null) {
        built.copy(importedAtMillis = maxOf(built.importedAtMillis, System.currentTimeMillis()))
    } else {
        built
    }
    val finalEntry = if (normalizedShelves != null) {
        stampedBuilt.copy(
            shelfName = normalizedShelves.firstOrNull(),
            extraShelfNames = normalizedShelves.drop(1),
        )
    } else {
        stampedBuilt
    }
    val nextBooks = synchronized(patchLock) {
        val current = consumePendingPatchesLocked(_books.value)
        val idx = current.indexOfFirst { it.id == finalEntry.id }
        val updated = if (idx >= 0) {
            current.toMutableList().apply { this[idx] = finalEntry }
        } else {
            listOf(finalEntry) + current
        }
        _books.value = updated
        updated
    }
    repository.clearDeletedBookTombstones(listOf(finalEntry))
    repository.saveBooks(nextBooks)
    removeRecentTransientBook(finalEntry.id)
    if (_transientOnlineBook.value?.id == finalEntry.id) {
        _transientOnlineBook.value = null
    }
    if (coverBmp != null && !coverBmp.isRecycled) {
        finalEntry.coverPath?.takeIf { it.isNotBlank() }?.let { coverKey ->
            com.squartor.reader.ui.screens.CoverBitmapCache.put(coverKey, coverBmp.asImageBitmap())
        }
    }
    finalEntry
}

/**
 * Non-destructively syncs newly fetched online light novel chapters/metadata back to any
 * tracked library or transient [BookEntry] so opening the Reader directly shows the latest TOC.
 */

internal fun onlineCoverFileNameForUrl(coverUrl: String): String {
    val clean = coverUrl.trim()
    if (clean.isEmpty()) return "cover.jpg"
    val digest = java.security.MessageDigest.getInstance("SHA-1")
        .digest(clean.toByteArray(Charsets.UTF_8))
    val hex = digest.take(4).joinToString("") { "%02x".format(it) }
    return "cover_$hex.jpg"
}

private fun persistBitmapToHashedCoverFile(
    targetDir: File,
    freshCoverUrl: String,
    oldCoverPath: String?,
    bitmap: android.graphics.Bitmap,
): String? {
    if (bitmap.isRecycled) return null
    val outFile = File(targetDir, onlineCoverFileNameForUrl(freshCoverUrl))
    return runCatching {
        targetDir.mkdirs()
        val sw = if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE) {
            bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        if (sw != null) {
            outFile.outputStream().use { out ->
                sw.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (sw !== bitmap) sw.recycle()
            if (outFile.isFile && outFile.length() > 64L) {
                if (!oldCoverPath.isNullOrBlank() && oldCoverPath != outFile.absolutePath) {
                    runCatching { File(oldCoverPath).delete() }
                }
                outFile.absolutePath
            } else {
                null
            }
        } else {
            null
        }
    }.getOrNull()
}

private fun needsOnlineCoverRefresh(
    existingCoverPath: String?,
    storedCoverUrl: String?,
    freshCoverUrl: String,
): Boolean {
    if (freshCoverUrl.isBlank()) return false
    val curFile = existingCoverPath?.takeIf { it.isNotBlank() }?.let { File(it) }
    if (curFile == null || !curFile.isFile || curFile.length() <= 64L) return true
    if (freshCoverUrl != storedCoverUrl?.trim().orEmpty()) return true
    return curFile.name != onlineCoverFileNameForUrl(freshCoverUrl)
}

internal suspend fun AppViewModel.syncExistingWebNovelDetailsIfTrackedImpl(
    details: com.squartor.reader.novel.OnlineNovelDetails,
) = withContext(Dispatchers.IO) {
    val app = getApplication<Application>()
    val repo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(app)
    val freshCoverUrl = details.coverUrl.ifBlank { details.summary.coverUrl }.trim()
    val detailHeaderKey = "novel::${details.summary.sourceUrl}::${details.summary.bookUrl}"
    var cachedFreshBitmap: android.graphics.Bitmap? = null
    suspend fun loadFreshNovelCoverIfNeeded(): android.graphics.Bitmap? {
        if (freshCoverUrl.isBlank()) return null
        cachedFreshBitmap?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            repo.loadCoverBitmap(details.summary.sourceUrl, freshCoverUrl)
        }.getOrNull()?.also { cachedFreshBitmap = it }
    }

    val rawShelf = _books.value.firstOrNull {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    if (rawShelf != null) {
        val shelfNeedsCover = needsOnlineCoverRefresh(
            existingCoverPath = rawShelf.coverPath,
            storedCoverUrl = rawShelf.remoteNovelMeta?.coverUrl,
            freshCoverUrl = freshCoverUrl,
        )
        val refreshedShelfCoverPath = if (shelfNeedsCover) {
            val bmp = loadFreshNovelCoverIfNeeded()
            if (bmp != null) {
                val bookDir = File(File(app.filesDir, "books"), rawShelf.id)
                persistBitmapToHashedCoverFile(
                    targetDir = bookDir,
                    freshCoverUrl = freshCoverUrl,
                    oldCoverPath = rawShelf.coverPath,
                    bitmap = bmp,
                )
            } else {
                null
            }
        } else {
            null
        }
        val built = com.squartor.reader.novel.WebNovelStreamEngine.buildBookEntry(
            context = app,
            details = details,
            existingBook = rawShelf,
            initialChapterIndex = rawShelf.currentChapterIndex,
            forceInitialChapter = false,
            coverBitmap = null,
        )
        val effectiveCoverPath = refreshedShelfCoverPath ?: rawShelf.coverPath
        val coverChanged = refreshedShelfCoverPath != null && refreshedShelfCoverPath != rawShelf.coverPath
        val metaCoverChanged = freshCoverUrl.isNotBlank() && freshCoverUrl != rawShelf.remoteNovelMeta?.coverUrl?.trim().orEmpty()
        val chaptersOrMetaChanged = built.chapters.isNotEmpty() && (
            built.chapters != rawShelf.chapters ||
                built.remoteNovelMeta?.lastChapter != rawShelf.remoteNovelMeta?.lastChapter ||
                (!built.synopsis.isNullOrBlank() && built.synopsis != rawShelf.synopsis)
            )
        if (chaptersOrMetaChanged || coverChanged || metaCoverChanged) {
            var booksToSave: List<BookEntry>? = null
            var updatedShelfEntry: BookEntry? = null
            val previousCoverPath = rawShelf.coverPath
            synchronized(patchLock) {
                val current = consumePendingPatchesLocked(_books.value)
                val idx = current.indexOfFirst { it.id == rawShelf.id }
                if (idx >= 0) {
                    val stored = current[idx]
                    val nextChapters = if (built.chapters.isNotEmpty()) built.chapters else stored.chapters
                    val nextChIdx = stored.currentChapterIndex.coerceIn(0, (nextChapters.size - 1).coerceAtLeast(0))
                    val (reconciledFinishedAt, reconciledProgress) = if (built.chapters.isNotEmpty()) {
                        stored.reconcileOnlineChapterExpansion(
                            newChapterCount = nextChapters.size,
                            nextChapterIndex = nextChIdx,
                        )
                    } else {
                        stored.finishedAtMillis to stored.progress
                    }
                    val nextMeta = (built.remoteNovelMeta ?: stored.remoteNovelMeta)?.let { meta ->
                        if (freshCoverUrl.isNotBlank()) meta.copy(coverUrl = freshCoverUrl) else meta
                    }
                    val merged = stored.copy(
                        title = built.title,
                        author = built.author,
                        chapters = nextChapters,
                        coverPath = effectiveCoverPath,
                        synopsis = built.synopsis ?: stored.synopsis,
                        tags = if (built.tags.isNotEmpty()) built.tags else stored.tags,
                        remoteNovelMeta = nextMeta,
                        currentChapterIndex = nextChIdx,
                        finishedAtMillis = reconciledFinishedAt,
                        progress = reconciledProgress,
                    )
                    if (merged != stored) {
                        val updated = current.toMutableList().apply { this[idx] = merged }
                        _books.value = updated
                        booksToSave = updated
                        updatedShelfEntry = merged
                    }
                }
            }
            booksToSave?.let { repository.saveBooks(it) }
            if (coverChanged) {
                previousCoverPath?.takeIf { it.isNotBlank() }?.let {
                    com.squartor.reader.ui.screens.CoverBitmapCache.remove(it)
                }
                com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.invalidate(detailHeaderKey)
                updatedShelfEntry?.let { entry ->
                    runCatching {
                        com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(entry.id, previousCoverPath)
                        com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(entry)
                    }
                }
            }
        }
    }
    val activeTransient = _transientOnlineBook.value?.takeIf {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    val recentTransient = _recentTransientBooks.value.firstOrNull {
        repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
    }
    val targetTransient = activeTransient ?: recentTransient
    if (targetTransient != null) {
        val needsCover = needsOnlineCoverRefresh(
            existingCoverPath = targetTransient.coverPath,
            storedCoverUrl = targetTransient.remoteNovelMeta?.coverUrl,
            freshCoverUrl = freshCoverUrl,
        )
        val persistedCoverPath = if (needsCover) {
            val bmp = loadFreshNovelCoverIfNeeded()
            if (bmp != null) {
                val transientDir = File(File(app.filesDir, "transient_covers"), targetTransient.id)
                persistBitmapToHashedCoverFile(
                    targetDir = transientDir,
                    freshCoverUrl = freshCoverUrl,
                    oldCoverPath = targetTransient.coverPath,
                    bitmap = bmp,
                )
            } else {
                null
            }
        } else {
            targetTransient.coverPath
        }
        val built = com.squartor.reader.novel.WebNovelStreamEngine.buildBookEntry(
            context = app,
            details = details,
            existingBook = targetTransient,
            initialChapterIndex = targetTransient.currentChapterIndex,
            forceInitialChapter = false,
            coverBitmap = null,
        )
        val chaptersChanged = built.chapters.isNotEmpty() && built.chapters != targetTransient.chapters
        val coverChanged = persistedCoverPath != null && persistedCoverPath != targetTransient.coverPath
        val metaCoverChanged = freshCoverUrl.isNotBlank() && freshCoverUrl != targetTransient.remoteNovelMeta?.coverUrl?.trim().orEmpty()
        if (chaptersChanged || coverChanged || metaCoverChanged) {
            val previousCoverPath = targetTransient.coverPath
            val effectiveChapters = if (built.chapters.isNotEmpty()) built.chapters else targetTransient.chapters
            val nextChIdx = targetTransient.currentChapterIndex.coerceIn(0, (effectiveChapters.size - 1).coerceAtLeast(0))
            val (reconciledFinishedAt, reconciledProgress) = if (chaptersChanged) {
                targetTransient.reconcileOnlineChapterExpansion(
                    newChapterCount = effectiveChapters.size,
                    nextChapterIndex = nextChIdx,
                )
            } else {
                targetTransient.finishedAtMillis to targetTransient.progress
            }
            val nextMeta = (built.remoteNovelMeta ?: targetTransient.remoteNovelMeta)?.let { meta ->
                if (freshCoverUrl.isNotBlank()) meta.copy(coverUrl = freshCoverUrl) else meta
            }
            val merged = targetTransient.copy(
                title = built.title,
                author = built.author,
                chapters = effectiveChapters,
                coverPath = persistedCoverPath ?: targetTransient.coverPath,
                synopsis = built.synopsis ?: targetTransient.synopsis,
                tags = if (built.tags.isNotEmpty()) built.tags else targetTransient.tags,
                remoteNovelMeta = nextMeta,
                currentChapterIndex = nextChIdx,
                finishedAtMillis = reconciledFinishedAt,
                progress = reconciledProgress,
            )
            if (coverChanged) {
                previousCoverPath?.takeIf { it.isNotBlank() }?.let {
                    com.squartor.reader.ui.screens.CoverBitmapCache.remove(it)
                }
                com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.invalidate(detailHeaderKey)
                runCatching {
                    com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(merged.id, previousCoverPath)
                    com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(merged)
                }
            }
            if (activeTransient != null && _transientOnlineBook.value?.id == merged.id) {
                _transientOnlineBook.value = merged
            }
            if (recentTransient != null) {
                val updatedList = _recentTransientBooks.value.map { if (it.id == merged.id) merged else it }
                _recentTransientBooks.value = updatedList
                persistRecentTransientBooks(updatedList)
            } else if (activeTransient != null) {
                recordRecentTransientBook(merged)
            }
        }
    }
}

/**
 * Non-destructively syncs newly fetched online comic chapters/metadata/cover back to any
 * tracked library or transient [BookEntry] so Shelf, Recent Reading, Stats, and Reader stay fresh.
 */

internal suspend fun AppViewModel.syncExistingWebComicDetailsIfTrackedImpl(
    details: com.squartor.reader.comic.VeneraComicDetails,
) = withContext(Dispatchers.IO) {
    val app = getApplication<Application>()
    val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(app)
    val booksDir = File(app.filesDir, "books").apply { mkdirs() }
    val freshCoverUrl = details.cover.trim()
    val detailHeaderKey = "${details.sourceKey}::${details.id}"
    val rawShelf = _books.value.firstOrNull {
        it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
    }
    if (rawShelf != null) {
        val built = com.squartor.reader.comic.WebComicStreamEngine.buildBookEntryFromDetails(
            details = details,
            booksRootDir = booksDir,
            repo = repo,
            existingBook = rawShelf,
            initialChapterIndex = rawShelf.currentChapterIndex,
            forceInitialChapter = false,
        )
        val effectiveCoverPath = built.coverPath?.takeIf { it.isNotBlank() && File(it).isFile }
            ?: rawShelf.coverPath
        val coverChanged = effectiveCoverPath != null && effectiveCoverPath != rawShelf.coverPath
        val metaCoverChanged = freshCoverUrl.isNotBlank() && freshCoverUrl != rawShelf.remoteComicMeta?.coverUrl?.trim().orEmpty()
        val chaptersOrMetaChanged = built.chapters.isNotEmpty() && (
            built.chapters != rawShelf.chapters ||
                (!built.synopsis.isNullOrBlank() && built.synopsis != rawShelf.synopsis)
            )
        if (chaptersOrMetaChanged || coverChanged || metaCoverChanged) {
            var booksToSave: List<BookEntry>? = null
            var updatedShelfEntry: BookEntry? = null
            val previousCoverPath = rawShelf.coverPath
            synchronized(patchLock) {
                val current = consumePendingPatchesLocked(_books.value)
                val idx = current.indexOfFirst { it.id == rawShelf.id }
                if (idx >= 0) {
                    val stored = current[idx]
                    val nextChapters = if (built.chapters.isNotEmpty()) built.chapters else stored.chapters
                    val nextChIdx = stored.currentChapterIndex.coerceIn(0, (nextChapters.size - 1).coerceAtLeast(0))
                    val (reconciledFinishedAt, reconciledProgress) = if (built.chapters.isNotEmpty()) {
                        stored.reconcileOnlineChapterExpansion(
                            newChapterCount = nextChapters.size,
                            nextChapterIndex = nextChIdx,
                            newChapters = nextChapters,
                        )
                    } else {
                        stored.finishedAtMillis to stored.progress
                    }
                    val merged = stored.copy(
                        title = built.title,
                        author = built.author,
                        chapters = nextChapters,
                        coverPath = effectiveCoverPath,
                        synopsis = built.synopsis ?: stored.synopsis,
                        tags = if (built.tags.isNotEmpty()) built.tags else stored.tags,
                        remoteComicMeta = built.remoteComicMeta ?: stored.remoteComicMeta,
                        currentChapterIndex = nextChIdx,
                        finishedAtMillis = reconciledFinishedAt,
                        progress = reconciledProgress,
                    )
                    if (merged != stored) {
                        val updated = current.toMutableList().apply { this[idx] = merged }
                        _books.value = updated
                        booksToSave = updated
                        updatedShelfEntry = merged
                    }
                }
            }
            booksToSave?.let { repository.saveBooks(it) }
            if (coverChanged) {
                previousCoverPath?.takeIf { it.isNotBlank() }?.let {
                    com.squartor.reader.ui.screens.CoverBitmapCache.remove(it)
                }
                com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.invalidate(detailHeaderKey)
                updatedShelfEntry?.let { entry ->
                    runCatching {
                        com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(entry.id, previousCoverPath)
                        com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(entry)
                    }
                }
            }
        }
    }
    val activeTransient = _transientOnlineBook.value?.takeIf {
        val meta = it.remoteComicMeta
        meta != null && meta.sourceKey == details.sourceKey && meta.comicId == details.id
    }
    val recentTransient = _recentTransientBooks.value.firstOrNull {
        val meta = it.remoteComicMeta
        meta != null && meta.sourceKey == details.sourceKey && meta.comicId == details.id
    }
    val targetTransient = activeTransient ?: recentTransient
    if (targetTransient != null) {
        val transientCoversRoot = File(app.filesDir, "transient_covers").apply { mkdirs() }
        val built = com.squartor.reader.comic.WebComicStreamEngine.buildBookEntryFromDetails(
            details = details,
            booksRootDir = transientCoversRoot,
            repo = repo,
            existingBook = targetTransient,
            initialChapterIndex = targetTransient.currentChapterIndex,
            forceInitialChapter = false,
        )
        val resolvedCoverPath = built.coverPath?.takeIf { it.isNotBlank() && File(it).isFile }
            ?: targetTransient.coverPath?.takeIf { it.isNotBlank() && File(it).isFile }
        val chaptersChanged = built.chapters.isNotEmpty() && built.chapters != targetTransient.chapters
        val coverChanged = resolvedCoverPath != null && resolvedCoverPath != targetTransient.coverPath
        val metaCoverChanged = freshCoverUrl.isNotBlank() && freshCoverUrl != targetTransient.remoteComicMeta?.coverUrl?.trim().orEmpty()
        if (chaptersChanged || coverChanged || metaCoverChanged) {
            val previousCoverPath = targetTransient.coverPath
            val effectiveChapters = if (built.chapters.isNotEmpty()) built.chapters else targetTransient.chapters
            val nextChIdx = targetTransient.currentChapterIndex.coerceIn(0, (effectiveChapters.size - 1).coerceAtLeast(0))
            val (reconciledFinishedAt, reconciledProgress) = if (chaptersChanged) {
                targetTransient.reconcileOnlineChapterExpansion(
                    newChapterCount = effectiveChapters.size,
                    nextChapterIndex = nextChIdx,
                    newChapters = effectiveChapters,
                )
            } else {
                targetTransient.finishedAtMillis to targetTransient.progress
            }
            val merged = targetTransient.copy(
                title = built.title,
                author = built.author,
                chapters = effectiveChapters,
                coverPath = resolvedCoverPath ?: targetTransient.coverPath,
                synopsis = built.synopsis ?: targetTransient.synopsis,
                tags = if (built.tags.isNotEmpty()) built.tags else targetTransient.tags,
                remoteComicMeta = built.remoteComicMeta ?: targetTransient.remoteComicMeta,
                currentChapterIndex = nextChIdx,
                finishedAtMillis = reconciledFinishedAt,
                progress = reconciledProgress,
            )
            if (coverChanged) {
                previousCoverPath?.takeIf { it.isNotBlank() }?.let {
                    com.squartor.reader.ui.screens.CoverBitmapCache.remove(it)
                }
                com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.invalidate(detailHeaderKey)
                runCatching {
                    com.squartor.reader.ui.glass.CoverAssetCache.invalidateBook(merged.id, previousCoverPath)
                    com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(merged)
                }
            }
            if (activeTransient != null && _transientOnlineBook.value?.id == merged.id) {
                _transientOnlineBook.value = merged
            }
            if (recentTransient != null) {
                val updatedList = _recentTransientBooks.value.map { if (it.id == merged.id) merged else it }
                _recentTransientBooks.value = updatedList
                persistRecentTransientBooks(updatedList)
            } else if (activeTransient != null) {
                recordRecentTransientBook(merged)
            }
        }
    }
}

internal suspend fun AppViewModel.applyImportedComicReadingProgressImpl(
    bookId: String,
    chapterIndex: Int,
    page: Int,
    pageCount: Int,
    lastReadAtMillis: Long,
) = withContext(Dispatchers.IO) {
    val nextBooks = synchronized(patchLock) {
        val current = consumePendingPatchesLocked(_books.value)
        val idx = current.indexOfFirst { it.id == bookId }
        if (idx < 0) return@synchronized null
        val existing = current[idx]
        val existingLastRead = existing.lastReadAtMillis ?: 0L
        if (existingLastRead > lastReadAtMillis && (existing.currentChapterIndex > 0 || existing.currentPage > 0)) {
            return@synchronized null
        }
        val safeCh = if (existing.chapters.isNotEmpty()) {
            chapterIndex.coerceIn(0, existing.chapters.lastIndex)
        } else {
            chapterIndex.coerceAtLeast(0)
        }
        val safePgCount = pageCount.coerceAtLeast(1)
        val safePg = page.coerceIn(0, safePgCount - 1)
        val prog = AppViewModel.computeReadingProgress(
            chapterCount = existing.chapters.size.coerceAtLeast(safeCh + 1),
            chapterIndex = safeCh,
            page = safePg,
            pageCount = safePgCount,
            chapters = existing.chapters,
            scopeByComicTrack = existing.format == BookFormat.webComic,
        )
        val updated = existing.copy(
            currentChapterIndex = safeCh,
            currentPage = safePg,
            pageCount = safePgCount,
            progress = maxOf(existing.progress, prog),
            lastReadAtMillis = maxOf(existingLastRead, lastReadAtMillis),
            startedAtMillis = existing.startedAtMillis ?: lastReadAtMillis,
        )
        current.toMutableList().apply { this[idx] = updated }.also { _books.value = it }
    }
    if (nextBooks != null) {
        repository.saveBooks(nextBooks)
    }
}

internal suspend fun AppViewModel.recordImportedTransientComicHistoryImpl(
    sourceKey: String,
    sourceName: String,
    comicId: String,
    title: String,
    subtitle: String,
    cover: String,
    chapterIndex: Int,
    page: Int,
    pageCount: Int,
    lastReadAtMillis: Long,
) = withContext(Dispatchers.IO) {
    val existingShelf = _books.value.firstOrNull {
        val m = it.remoteComicMeta
        m != null && m.sourceKey == sourceKey && m.comicId == comicId
    }
    if (existingShelf != null) {
        applyImportedComicReadingProgress(
            bookId = existingShelf.id,
            chapterIndex = chapterIndex,
            page = page,
            pageCount = pageCount,
            lastReadAtMillis = lastReadAtMillis,
        )
        return@withContext
    }
    val app = getApplication<Application>()
    val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(app)
    val transientCoversDir = File(app.filesDir, "transient_covers").apply { mkdirs() }
    val safeCh = chapterIndex.coerceAtLeast(0)
    val safePgCount = pageCount.coerceAtLeast(1)
    val safePg = page.coerceIn(0, safePgCount - 1)
    val details = com.squartor.reader.comic.VeneraComicDetails(
        sourceKey = sourceKey,
        sourceName = sourceName,
        id = comicId,
        title = title.ifBlank { "未命名漫画" },
        subtitle = subtitle,
        cover = cover,
    )
    val existingTransient = _recentTransientBooks.value.firstOrNull {
        val m = it.remoteComicMeta
        m != null && m.sourceKey == sourceKey && m.comicId == comicId
    }
    val entry = com.squartor.reader.comic.WebComicStreamEngine.buildBookEntryFromDetails(
        details = details,
        booksRootDir = transientCoversDir,
        repo = repo,
        existingBook = existingTransient,
        initialChapterIndex = safeCh,
        forceInitialChapter = true,
    ).copy(
        currentChapterIndex = safeCh,
        currentPage = safePg,
        pageCount = safePgCount,
        lastReadAtMillis = lastReadAtMillis,
        startedAtMillis = lastReadAtMillis,
    )
    val prev = _recentTransientBooks.value
    val existingEntry = prev.firstOrNull { it.id == entry.id }
    if (existingEntry != null && (existingEntry.lastReadAtMillis ?: 0L) > lastReadAtMillis) {
        return@withContext
    }
    val merged = (listOf(entry) + prev.filterNot { it.id == entry.id })
        .sortedByDescending { it.lastReadAtMillis ?: 0L }
        .take(40)
    _recentTransientBooks.value = merged
    persistRecentTransientBooks(merged)
}

internal fun AppViewModel.persistRecentHiddenBeforeMillis(value: Long) {
    runCatching {
        getApplication<Application>()
            .getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
            .edit()
            .putLong("hidden_before_v1", value)
            .apply()
    }
}

internal fun AppViewModel.loadRecentHiddenBeforeMillis(app: Application): Long = runCatching {
    app.getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
        .getLong("hidden_before_v1", 0L)
}.getOrDefault(0L)

internal fun AppViewModel.persistRecentHiddenBookIds(value: Set<String>) {
    runCatching {
        getApplication<Application>()
            .getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
            .edit()
            .putStringSet("hidden_book_ids_v1", value.toSet())
            .apply()
    }
}

internal fun AppViewModel.loadRecentHiddenBookIds(app: Application): Set<String> = runCatching {
    app.getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
        .getStringSet("hidden_book_ids_v1", emptySet())
        ?.toSet()
        .orEmpty()
}.getOrDefault(emptySet())

internal fun AppViewModel.loadRecentTransientBooksFromPrefs(app: Application): List<BookEntry> = runCatching {
    val raw = app.getSharedPreferences("squartor_recent_transient_books", android.content.Context.MODE_PRIVATE)
        .getString("entries_v1", null) ?: return@runCatching emptyList()
    val arr = org.json.JSONArray(raw)
    buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            add(BookEntry.fromJson(obj))
        }
    }
}.getOrElse { emptyList() }

/**
 * Inserts or updates a Venera online comic in the user's library (downloading its cover into
 * `booksDir/<id>/cover.jpg`), returning the persisted [BookEntry] ready for immediate reading.
 */

internal suspend fun AppViewModel.upsertWebComicBookImpl(
    details: com.squartor.reader.comic.VeneraComicDetails,
    initialChapterIndex: Int = 0,
    customShelfNames: Set<String>? = null,
    mergeWithExistingCustomShelves: Boolean = false,
    forceInitialChapter: Boolean = false,
): BookEntry = withContext(Dispatchers.IO) {
    val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(getApplication())
    val booksDir = File(getApplication<Application>().filesDir, "books").apply { mkdirs() }
    val rawExisting = _books.value.firstOrNull {
        it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
    }
    val existing = rawExisting?.let { stored ->
        val patch = synchronized(patchLock) { pendingBookPatches[stored.id] }
        if (patch != null) applyProgressPatch(stored, patch) else stored
    }
    val inheritedTransientOverride = if (existing == null) {
        (_transientOnlineBook.value?.takeIf {
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
        } ?: _recentTransientBooks.value.firstOrNull {
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta.comicId == details.id
        })?.readingOverride
    } else {
        null
    }
    val savedTransient = if (existing == null) loadTransientComicProgress(details.sourceKey, details.id) else null
    val resolvedInitCh = if (existing == null && initialChapterIndex == 0 && savedTransient != null) {
        savedTransient.first
    } else {
        initialChapterIndex
    }
    val built = com.squartor.reader.comic.WebComicStreamEngine.buildBookEntryFromDetails(
        details = details,
        booksRootDir = booksDir,
        repo = repo,
        existingBook = existing,
        initialChapterIndex = resolvedInitCh,
        forceInitialChapter = forceInitialChapter,
    ).let { b ->
        val withPage = if (existing == null && savedTransient != null && b.currentChapterIndex == savedTransient.first) {
            b.copy(currentPage = savedTransient.second.coerceAtLeast(0))
        } else if (forceInitialChapter && existing != null && existing.currentChapterIndex != b.currentChapterIndex) {
            b.copy(currentPage = 0)
        } else {
            b
        }
        if (existing == null && inheritedTransientOverride != null && withPage.readingOverride == null) {
            withPage.copy(readingOverride = inheritedTransientOverride)
        } else {
            withPage
        }
    }
    val stampedBuilt = if (existing == null) {
        built.copy(importedAtMillis = maxOf(built.importedAtMillis, System.currentTimeMillis()))
    } else {
        built
    }
    val entry = if (customShelfNames != null) {
        val requested = customShelfNames
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != com.squartor.reader.model.DEFAULT_SHELF_NAME }
            .distinct()
        val cleaned = if (mergeWithExistingCustomShelves && existing != null) {
            (existing.allCustomShelfNames + requested).distinct()
        } else {
            requested
        }
        stampedBuilt.copy(
            shelfName = cleaned.firstOrNull(),
            extraShelfNames = cleaned.drop(1),
        )
    } else {
        stampedBuilt
    }
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val idx = currentBooks.indexOfFirst { it.id == entry.id }
        val updated = if (idx >= 0) {
            currentBooks.toMutableList().apply { this[idx] = entry }
        } else {
            listOf(entry) + currentBooks
        }
        _books.value = updated
        updated
    }
    repository.clearDeletedBookTombstones(listOf(entry))
    persistBooksAsync(nextBooks)
    removeRecentTransientBook(entry.id)
    entry
}
