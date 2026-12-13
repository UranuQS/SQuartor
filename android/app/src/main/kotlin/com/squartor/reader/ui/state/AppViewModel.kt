package com.squartor.reader.ui.state

import android.app.Application
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.data.AudiobookPlayerManager
import com.squartor.reader.data.BookRepository
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BOOK_FINISHED_PROGRESS_THRESHOLD
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingSessionSource
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ReadingTimerPolicy
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.computeWeightedReadingProgress
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.screens.selectWaterfallBookIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class BookImportArrival(
    val seq: Long = 0L,
    val bookIds: Set<String> = emptySet(),
)

data class ImportActivity(
    val title: String,
    val detail: String = "",
    val active: Boolean = true,
    val failed: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val smoothProgress: Float? = null,
) {
    val progress: Float
        get() = (smoothProgress ?: if (total > 0) (current.toFloat() / total.toFloat()) else 0f)
            .coerceIn(0f, 1f)
}

data class FolderScanCandidate(
    val id: String,
    val fileName: String,
    val displayTitle: String,
    val format: String,
    val sizeBytes: Long,
    val relativePath: String = "",
    val localPath: String? = null,
    val documentUri: String? = null,
)

data class FolderScanPreviewState(
    val folderName: String,
    val isScanning: Boolean,
    val candidates: List<FolderScanCandidate>,
)

internal data class PendingBookProgress(
    val chapterIndex: Int,
    val page: Int,
    val pageCount: Int,
    val progress: Double,
    val lastReadAtMillis: Long?,
    val chapterPageCounts: Map<Int, Int> = emptyMap(),
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    val repository: BookRepository = BookRepository(application.applicationContext)

    internal val _books = MutableStateFlow<List<BookEntry>>(emptyList())
    val books: StateFlow<List<BookEntry>> = _books.asStateFlow()

    /** Ephemeral online comic being read WITHOUT auto-adding it to the user's Shelf (`_books`). */
    internal val _transientOnlineBook = MutableStateFlow<BookEntry?>(null)
    val transientOnlineBook: StateFlow<BookEntry?> = _transientOnlineBook.asStateFlow()

    /** Recently-read online comics NOT on the Shelf, persisted lightly for Tab 0 `最近阅读`. */
    internal val _recentTransientBooks = MutableStateFlow<List<BookEntry>>(loadRecentTransientBooksFromPrefs(application))
    val recentTransientBooks: StateFlow<List<BookEntry>> = _recentTransientBooks.asStateFlow()

    /**
     * 「全部清除」水位线（毫秒）：书架书上 `lastReadAtMillis <= 该值` 的记录从「最近阅读」里隐藏。
     * 只隐藏记录，阅读进度 / 书架 / 统计一律不动；再次阅读会刷新 `lastReadAtMillis` 从而重新出现。
     */
    internal val _recentHiddenBeforeMillis = MutableStateFlow(loadRecentHiddenBeforeMillis(application))
    val recentHiddenBeforeMillis: StateFlow<Long> = _recentHiddenBeforeMillis.asStateFlow()

    /**
     * 「选择书籍删除」隐藏的书架书籍 ID。
     * 只影响「最近阅读」列表，不删除书籍、阅读进度、书架或统计；再次有效阅读后自动解除隐藏。
     */
    internal val _recentHiddenBookIds = MutableStateFlow(loadRecentHiddenBookIds(application))
    val recentHiddenBookIds: StateFlow<Set<String>> = _recentHiddenBookIds.asStateFlow()

    internal val _shelves = MutableStateFlow<List<String>>(emptyList())
    val shelves: StateFlow<List<String>> = _shelves.asStateFlow()

    internal val _style = MutableStateFlow(ReadingStyle())
    val style: StateFlow<ReadingStyle> = _style.asStateFlow()

    // Decoupled lightweight view-mode preference flows so toggling Series Modal grid/list
    // or Stats按系列/按单本 persists to disk WITHOUT emitting _style -> LocalReadingStyle
    // and recomposing the entire 4-Tab app root & every glass surface!
    internal val _seriesDrawerGridMode = MutableStateFlow(true)
    val seriesDrawerGridModeFlow: StateFlow<Boolean> = _seriesDrawerGridMode.asStateFlow()

    internal val _statsGroupBySeries = MutableStateFlow(false)
    val statsGroupBySeriesFlow: StateFlow<Boolean> = _statsGroupBySeries.asStateFlow()

    internal val _temporaryAppearanceOverride = MutableStateFlow(AppearanceOverride.none)
    val temporaryAppearanceOverride: StateFlow<AppearanceOverride> = _temporaryAppearanceOverride.asStateFlow()

    internal val _fonts = MutableStateFlow<List<ImportedFont>>(emptyList())
    val fonts: StateFlow<List<ImportedFont>> = _fonts.asStateFlow()

    internal val _readingStats = MutableStateFlow<Map<String, Map<String, Int>>>(emptyMap())
    val readingStats: StateFlow<Map<String, Map<String, Int>>> = _readingStats.asStateFlow()

    internal val _dailyReadingTotals = MutableStateFlow<Map<String, Int>>(emptyMap())
    val dailyReadingTotals: StateFlow<Map<String, Int>> = _dailyReadingTotals.asStateFlow()

    internal val _readingSessions = MutableStateFlow<List<ReadingSession>>(emptyList())
    val readingSessions: StateFlow<List<ReadingSession>> = _readingSessions.asStateFlow()

    internal val _ttsSettings = MutableStateFlow(TtsSettings())
    val ttsSettings: StateFlow<TtsSettings> = _ttsSettings.asStateFlow()

    internal val _audiobookPlayerExpanded = MutableStateFlow(false)
    val audiobookPlayerExpanded: StateFlow<Boolean> = _audiobookPlayerExpanded.asStateFlow()

    internal val _audiobookMorphAnchorRect = MutableStateFlow<Rect?>(null)
    val audiobookMorphAnchorRect: StateFlow<Rect?> = _audiobookMorphAnchorRect.asStateFlow()

    val audiobookManager: AudiobookPlayerManager = AudiobookPlayerManager(
        context = application.applicationContext,
        onRecordListeningSlice = { bookId, startMs, endMs, durationSec ->
            recordReadingSessionSlice(
                bookId = bookId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                durationSec = durationSec,
                source = ReadingSessionSource.LISTEN,
            )
        },
        onChapterProgressChanged = { bookId, chIdx ->
            val target = _books.value.firstOrNull { it.id == bookId } ?: return@AudiobookPlayerManager
            if (_activeBookId.value != bookId && target.currentChapterIndex != chIdx) {
                updateBookProgress(
                    bookId = bookId,
                    chapterIndex = chIdx,
                    page = 0,
                    pageCount = target.chapters.getOrNull(chIdx)?.cachedPageCount ?: 1,
                )
            }
        },
    )

    val audiobookState: StateFlow<AudiobookPlaybackState> = audiobookManager.state

    internal val lastReaderActivityElapsedMs = AtomicLong(0L)
    internal val activeImportCustomShelf = java.util.concurrent.atomic.AtomicReference<String?>(null)

    fun setActiveImportCustomShelf(shelfName: String?) {
        activeImportCustomShelf.set(
            shelfName?.trim()?.takeIf { it.isNotEmpty() && it != com.squartor.reader.model.DEFAULT_SHELF_NAME },
        )
    }

    internal val _cloudSyncSettings = MutableStateFlow(CloudSyncSettings())
    val cloudSyncSettings: StateFlow<CloudSyncSettings> = _cloudSyncSettings.asStateFlow()

    internal val _storageStats = MutableStateFlow(
        runCatching { repository.loadCachedStorageStats() }.getOrNull()
            ?: StorageStats(booksBytes = 0L, cacheBytes = 0L),
    )
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    internal val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    internal val _startupPrewarmReady = MutableStateFlow(false)
    val startupPrewarmReady: StateFlow<Boolean> = _startupPrewarmReady.asStateFlow()

    internal val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    internal val _importActivity = MutableStateFlow<ImportActivity?>(null)
    val importActivity: StateFlow<ImportActivity?> = _importActivity.asStateFlow()

    internal val _importInProgress = MutableStateFlow(false)
    val importInProgress: StateFlow<Boolean> = _importInProgress.asStateFlow()
    val isImporting: StateFlow<Boolean> = importInProgress

    internal val _importProgress = MutableStateFlow(0f)
    val importProgress: StateFlow<Float> = _importProgress.asStateFlow()

    internal val _importJustCompleted = MutableStateFlow(false)
    val importJustCompleted: StateFlow<Boolean> = _importJustCompleted.asStateFlow()

    internal val _activeBookId = MutableStateFlow<String?>(null)
    val activeBookId: StateFlow<String?> = _activeBookId.asStateFlow()

    internal val _pendingChapterIndexByBookId = MutableStateFlow<Map<String, Int>>(emptyMap())
    val pendingChapterIndexByBookId: StateFlow<Map<String, Int>> = _pendingChapterIndexByBookId.asStateFlow()

    internal val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    internal val _cloudSyncFailed = MutableStateFlow(false)
    val cloudSyncFailed: StateFlow<Boolean> = _cloudSyncFailed.asStateFlow()

    internal val _cloudSyncSuccessToken = MutableStateFlow(0L)
    val cloudSyncSuccessToken: StateFlow<Long> = _cloudSyncSuccessToken.asStateFlow()

    internal fun markCloudSyncSucceeded() {
        _cloudSyncFailed.value = false
        _cloudSyncSuccessToken.value = _cloudSyncSuccessToken.value + 1L
    }

    fun clearCloudSyncFailed() {
        _cloudSyncFailed.value = false
    }

    internal val _syncFeedbackMessage = MutableStateFlow<String?>(null)
    val syncFeedbackMessage: StateFlow<String?> = _syncFeedbackMessage.asStateFlow()

    internal val _storageFeedbackMessage = MutableStateFlow<String?>(null)
    val storageFeedbackMessage: StateFlow<String?> = _storageFeedbackMessage.asStateFlow()

    internal val _missingSourceBookId = MutableStateFlow<String?>(null)
    val missingSourceBookId: StateFlow<String?> = _missingSourceBookId.asStateFlow()

    internal val _sourceRecoveryInProgress = MutableStateFlow(false)
    val sourceRecoveryInProgress: StateFlow<Boolean> = _sourceRecoveryInProgress.asStateFlow()

    internal val _showAllFilesOnboardingPrompt = MutableStateFlow(false)
    val showAllFilesOnboardingPrompt: StateFlow<Boolean> = _showAllFilesOnboardingPrompt.asStateFlow()

    internal val _folderScanPreview = MutableStateFlow<FolderScanPreviewState?>(null)
    val folderScanPreview: StateFlow<FolderScanPreviewState?> = _folderScanPreview.asStateFlow()

    internal val importArrivalSeq = AtomicLong(0L)
    internal val _recentImportArrival = MutableStateFlow(BookImportArrival())
    val recentImportArrival: StateFlow<BookImportArrival> = _recentImportArrival.asStateFlow()
    internal var arrivalClearJob: Job? = null

    internal var importJob: Job? = null
    internal var importClearJob: Job? = null
    internal val importSessionSeq = AtomicInteger(0)
    internal var styleSaveJob: Job? = null
    internal var pendingStyleToSave: ReadingStyle? = null
    internal var progressCommitJob: Job? = null
    internal var misclickDwellCommitJob: Job? = null
    internal var booksSaveJob: Job? = null
    internal var pendingBooksToSave: List<BookEntry>? = null
    internal var lastClosedBookId: String? = null
    internal var lastBookCloseNanoMs: Long = 0L
    @Volatile
    internal var activeBookOpenedAtElapsedMs: Long = 0L
    @Volatile
    internal var activeBookPageTurnCount: Int = 0
    @Volatile
    internal var activeBookLastReadEarned: Boolean = false
    @Volatile
    internal var activeBookPreviewOnly: Boolean = false
    @Volatile
    internal var lastClosedBookWasPreviewOnly: Boolean = false
    @Volatile
    internal var deferredReorderBusy: Boolean = false
    @Volatile
    internal var lastUiInteractionElapsedMs: Long = 0L
    internal val patchLock = Any()
    internal val pendingBookPatches = LinkedHashMap<String, PendingBookProgress>()
    internal val pendingTransientRecentBooks = LinkedHashMap<String, BookEntry>()
    internal val readingStatsLock = Any()
    internal val activeReadingTracker = ActiveReadingSessionTracker()
    internal val pendingDeferredSessionSlices = ArrayList<ReadingSession>()
    @Volatile
    internal var pendingStatsDirty = false
    internal val annotationsLock = Any()
    internal val annotationsByBook = HashMap<String, List<ReaderAnnotation>>()
    internal val characterNotesByBook = HashMap<String, List<CharacterNote>>()
    internal var colorSemanticsCache: Map<Int, String>? = null
    internal val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    internal var booksIndexValid = false
    internal var initialLoadJob: Job? = null

    init {
        loadInitialState()
    }

    fun loadInitialState() {
        initialLoadJob = viewModelScope.launch(Dispatchers.IO) {
            _loading.value = true
            var initialBooks: List<BookEntry> = emptyList()
            var loadSucceeded = false
            var booksPrefValid = false
            try {
                coroutineScope {
                    val prefsSnapshot = repository.prefsSnapshot()
                    val styleDef = async { repository.loadStyle(prefsSnapshot) }
                    val fontsDef = async { repository.loadFonts(prefsSnapshot) }
                    val shelvesDef = async { repository.loadShelves(prefsSnapshot) }
                    val statsDef = async { repository.loadReadingStats(prefsSnapshot) }
                    val sessionsDef = async { repository.loadReadingSessions() }
                    val ttsSettingsDef = async { repository.loadTtsSettings(prefsSnapshot) }
                    val cloudDef = async { repository.loadCloudSyncSettings(prefsSnapshot) }
                    val booksDef = async { repository.loadBooksWithStatus(prefsSnapshot) }

                    val loadedStyle = styleDef.await()
                    val loadedFonts = fontsDef.await()
                    val loadedShelves = shelvesDef.await()
                    var loadedStats = statsDef.await()
                    val loadedSessions = sessionsDef.await()
                    val loadedTtsSettings = ttsSettingsDef.await()
                    val loadedCloud = cloudDef.await()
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

                    _seriesDrawerGridMode.value = loadedStyle.seriesDrawerGridMode
                    _statsGroupBySeries.value = loadedStyle.statsGroupBySeries
                    _style.value = loadedStyle
                    _fonts.value = loadedFonts
                    _shelves.value = loadedShelves
                    _readingStats.value = loadedStats
                    _dailyReadingTotals.value = computeDailyTotals(loadedStats)
                    _readingSessions.value = loadedSessions
                    _ttsSettings.value = loadedTtsSettings
                    audiobookManager.applySettings(loadedTtsSettings)
                    _cloudSyncSettings.value = loadedCloud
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
                val remainingRecent = recentCovers.drop(12)
                if (remainingRecent.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        delay(1_400L)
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

    fun toggleDayNight(isSystemDark: Boolean = false) = toggleDayNightImpl(isSystemDark)

    fun cycleQuickAppearanceOverride(currentlyDark: Boolean) = cycleQuickAppearanceOverrideImpl(currentlyDark)

    fun clearTemporaryAppearanceOverride() {
        _temporaryAppearanceOverride.value = AppearanceOverride.none
    }

    fun setBrightnessPolicy(mode: AppBrightnessMode) {
        _temporaryAppearanceOverride.value = AppearanceOverride.none
        val current = _style.value
        if (current.brightnessMode != mode) {
            updateStyle(current.copy(brightnessMode = mode))
        }
    }

    fun setThemeColorSource(source: ThemeColorSource) = setThemeColorSourceImpl(source)

    fun setCustomThemeColor(argb: Int) = setCustomThemeColorImpl(argb)

    fun setKeepScreenOn(enabled: Boolean) {
        val current = _style.value
        if (current.keepScreenOn != enabled) {
            updateStyle(current.copy(keepScreenOn = enabled))
        }
    }

    fun setTrackReadingStats(enabled: Boolean) {
        val current = _style.value
        if (current.trackReadingStats != enabled) {
            updateStyle(current.copy(trackReadingStats = enabled))
        }
    }

    fun setDefaultBookStorageMode(mode: BookStorageMode) {
        val current = _style.value
        if (current.defaultBookStorageMode != mode) {
            updateStyle(current.copy(defaultBookStorageMode = mode))
        }
    }

    fun enableBookLayoutOverride(
        bookId: String,
        restoreGlobalBaseline: ReadingStyle? = null,
    ) = enableBookLayoutOverrideImpl(bookId, restoreGlobalBaseline)

    fun updateBookLayoutOverride(
        bookId: String,
        transform: (BookReadingOverride) -> BookReadingOverride,
    ) = updateBookLayoutOverrideImpl(bookId, transform)

    fun resetBookLayoutOverrideToGlobal(bookId: String) = resetBookLayoutOverrideToGlobalImpl(bookId)

    fun promoteBookLayoutOverrideToGlobal(bookId: String) = promoteBookLayoutOverrideToGlobalImpl(bookId)

    fun updateShelfViewMode(modeName: String) {
        val current = _style.value
        if (current.shelfViewMode != modeName) {
            updateStyle(current.copy(shelfViewMode = modeName))
        }
    }

    fun updateShelfBrowseMode(modeName: String) {
        val current = _style.value
        if (current.shelfBrowseMode != modeName) {
            updateStyle(current.copy(shelfBrowseMode = modeName))
        }
    }

    fun updateSeriesDrawerGridMode(isGridMode: Boolean) {
        if (_seriesDrawerGridMode.value == isGridMode) return
        _seriesDrawerGridMode.value = isGridMode
        persistDecoupledStylePreferences()
    }

    fun updateStatsGroupBySeries(groupBySeries: Boolean) {
        if (_statsGroupBySeries.value == groupBySeries) return
        _statsGroupBySeries.value = groupBySeries
        persistDecoupledStylePreferences()
    }

    internal fun buildPersistableStyle(base: ReadingStyle = _style.value): ReadingStyle =
        base.copy(
            seriesDrawerGridMode = _seriesDrawerGridMode.value,
            statsGroupBySeries = _statsGroupBySeries.value,
        )

    private fun persistDecoupledStylePreferences() {
        val snapshot = buildPersistableStyle()
        pendingStyleToSave = null
        styleSaveJob?.cancel()
        // SharedPreferences.apply() is asynchronous & non-blocking; commit immediately so discrete
        // toggles (series view mode, stats group-by-series) are never lost on rapid close.
        repository.saveStyle(snapshot)
    }

    fun updateWaterfallFilter(isLight: Boolean, filter: LightWaterfallFilter) {
        val current = _style.value
        if (current.activeWaterfallFilter(isLight) != filter) {
            updateStyle(current.withActiveWaterfallFilter(isLight, filter))
        }
    }

    fun updateWaterfallTransitionStyle(isLight: Boolean, transitionStyle: LightWaterfallTransitionStyle) {
        val current = _style.value
        if (current.activeWaterfallTransitionStyle(isLight) != transitionStyle) {
            updateStyle(current.withActiveWaterfallTransitionStyle(isLight, transitionStyle))
        }
    }

    fun updateStyle(newStyle: ReadingStyle) = updateStyleImpl(newStyle)

    // ── Reading Stats, Sessions & Progress ────────────────────────────────────

    fun recordReadingDuration(
        bookId: String,
        seconds: Int,
        dateKey: String = todayKey(),
    ) = recordReadingDurationImpl(bookId, seconds, dateKey)

    fun notifyReaderUserActivity(elapsedMs: Long = SystemClock.elapsedRealtime()) {
        lastReaderActivityElapsedMs.set(elapsedMs)
    }

    fun isReaderUserActive(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Boolean =
        ReadingTimerPolicy.isActiveAt(nowElapsedMs, lastReaderActivityElapsedMs.get())

    fun beginActiveReadingSession(
        bookId: String,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowEpochMs: Long = System.currentTimeMillis(),
    ) = beginActiveReadingSessionImpl(bookId, nowElapsedMs, nowEpochMs)

    fun tickActiveReadingSession(
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowEpochMs: Long = System.currentTimeMillis(),
    ) = tickActiveReadingSessionImpl(nowElapsedMs, nowEpochMs)

    fun flushActiveReadingSessionIfAny(
        endSession: Boolean = false,
        synchronousDiskWrite: Boolean = false,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowEpochMs: Long = System.currentTimeMillis(),
    ) = flushActiveReadingSessionIfAnyImpl(endSession, synchronousDiskWrite, nowElapsedMs, nowEpochMs)

    fun recordReadingSessionSlice(
        bookId: String,
        startEpochMs: Long,
        endEpochMs: Long,
        durationSec: Int,
        source: ReadingSessionSource = ReadingSessionSource.READ,
    ) = recordReadingSessionSliceImpl(bookId, startEpochMs, endEpochMs, durationSec, source)

    fun addReadingSeconds(seconds: Int, bookId: String) {
        recordReadingDuration(bookId = bookId, seconds = seconds)
    }

    fun readingSecondsFor(date: LocalDate): Int {
        val key = formatDateKey(date)
        return _dailyReadingTotals.value[key] ?: 0
    }

    fun readingSecondsFor(date: LocalDate, bookId: String?): Int {
        if (bookId == null) return readingSecondsFor(date)
        val key = formatDateKey(date)
        return _readingStats.value[bookId]?.get(key) ?: 0
    }

    fun readingSecondsForBook(bookId: String): Long {
        return _readingStats.value[bookId]?.values?.sumOf { it.toLong() } ?: 0L
    }

    fun openBook(book: BookEntry, previewOnly: Boolean = false) {
        if (_books.value.none { it.id == book.id } &&
            (book.format == com.squartor.reader.model.BookFormat.webComic ||
                book.format == com.squartor.reader.model.BookFormat.webNovel)
        ) {
            // Do NOT stamp lastReadAtMillis or push into recentTransientBooks on Frame 0!
            // Honor the exact same 3s dwell / >=1 page-turn misclick guard as local shelf books.
            _transientOnlineBook.value = book
        }
        openBook(book.id, previewOnly = previewOnly)
    }

    fun openBook(bookId: String, previewOnly: Boolean = false) = openBookImpl(bookId, previewOnly = previewOnly)

    /**
     * 用户主动触发「重新阅读」：清空已读完标记并将阅读位置与进度重置到第 1 章第 1 页。
     */
    fun restartReadingBook(bookId: String) = restartReadingBookImpl(bookId)

    /**
     * 用户主动触发「标注为已读完」：写入已读完时间戳并将进度设为 100%。
     */
    fun markBookFinished(bookId: String) = markBookFinishedImpl(bookId)

    fun checkBookSourceOnOpen(bookId: String) = checkBookSourceOnOpenImpl(bookId)

    fun relocateAllMissingLinkedBooks() = relocateAllMissingLinkedBooksImpl()

    fun recoverMovedBookWithAllFiles(bookId: String) = recoverMovedBookWithAllFilesImpl(bookId)

    fun relinkMovedBookFromPickedUri(bookId: String, uri: Uri, resolvedDirectFile: File? = null) =
        relinkMovedBookFromPickedUriImpl(bookId, uri, resolvedDirectFile)

    fun removeMissingSourceBook(bookId: String) = removeMissingSourceBookImpl(bookId)

    fun dismissMissingSource(bookId: String) {
        if (_missingSourceBookId.value == bookId) _missingSourceBookId.value = null
    }

    fun evaluateFirstLaunchAllFilesPrompt(hasAllFilesAccess: Boolean) {
        AppViewModel.updateAllFilesAccessState(hasAllFilesAccess)
        if (hasAllFilesAccess) {
            if (!repository.hasShownAllFilesPrompt()) {
                repository.markAllFilesPromptShown()
            }
            _showAllFilesOnboardingPrompt.value = false
            return
        }
        if (!repository.hasShownAllFilesPrompt()) {
            _showAllFilesOnboardingPrompt.value = true
        }
    }

    fun dismissAllFilesOnboardingPrompt(openSettings: Boolean) {
        repository.markAllFilesPromptShown()
        _showAllFilesOnboardingPrompt.value = false
        if (openSettings) {
            AppViewModel.requestAllFilesPermissionOnlyGlobal()
        }
    }

    fun closeActiveBook(bookId: String? = null) = closeActiveBookImpl(bookId)

    fun setHeroOrSeriesTransitionBusy(busy: Boolean) = setHeroOrSeriesTransitionBusyImpl(busy)

    fun notifyUserInteractionForDeferredReorder(elapsedMs: Long = SystemClock.elapsedRealtime()) =
        notifyUserInteractionForDeferredReorderImpl(elapsedMs)

    fun updateBookProgress(
        bookId: String,
        chapterIndex: Int,
        page: Int,
        pageCount: Int,
        progress: Double = -1.0,
    ) = updateBookProgressImpl(bookId, chapterIndex, page, pageCount, progress)

    fun updateBookProgress(
        book: BookEntry,
        chapterIndex: Int,
        page: Int,
        pageCount: Int,
        progress: Double = -1.0,
    ) {
        updateBookProgress(
            bookId = book.id,
            chapterIndex = chapterIndex,
            page = page,
            pageCount = pageCount,
            progress = progress,
        )
    }

    fun cacheChapterPageCount(
        bookId: String,
        chapterIndex: Int,
        pageCount: Int,
    ) = cacheChapterPageCountImpl(bookId, chapterIndex, pageCount)

    fun flushPendingBookProgress(
        bookId: String? = null,
        debounceDelayMs: Long = 450L,
    ) {
        if (bookId == null) {
            progressCommitJob?.cancel()
        }
        // Keep in-memory _books immediately consistent for sorting/badges while coalescing heavy
        // JSON + SharedPreferences disk writes off rapid enter/exit critical paths (flushed eagerly on onPause).
        commitPendingBookPatches(
            bookId = bookId,
            immediateDiskWrite = false,
            debounceDelayMs = debounceDelayMs,
        )
    }

    fun flushPendingPersistence() = flushPendingPersistenceImpl()

    // ── Audiobook Player & TTS Settings ───────────────────────────────────────

    fun updateTtsSettings(updated: TtsSettings) = updateTtsSettingsImpl(updated)

    fun startBookAudiobookAndOpenPlayer(
        book: BookEntry,
        chapterIndex: Int,
        startCharOffset: Int = 0,
        preloadedLogicalText: String? = null,
        autoPlay: Boolean = true,
        anchorBoundsInRoot: Rect? = null,
    ) = startBookAudiobookAndOpenPlayerImpl(
        book = book,
        chapterIndex = chapterIndex,
        startCharOffset = startCharOffset,
        preloadedLogicalText = preloadedLogicalText,
        autoPlay = autoPlay,
        anchorBoundsInRoot = anchorBoundsInRoot,
    )

    /**
     * Opens the full-screen listen player from the Reader bottom chapter/listen capsule WITHOUT
     * auto-starting playback (the user taps Play inside the player). If this book's audiobook session
     * is already active, expands directly while preserving its current playing/paused state.
     */
    fun openBookAudiobookPlayer(
        book: BookEntry,
        chapterIndex: Int,
        startCharOffset: Int = 0,
        preloadedLogicalText: String? = null,
        anchorBoundsInRoot: Rect? = null,
    ) = openBookAudiobookPlayerImpl(
        book = book,
        chapterIndex = chapterIndex,
        startCharOffset = startCharOffset,
        preloadedLogicalText = preloadedLogicalText,
        anchorBoundsInRoot = anchorBoundsInRoot,
    )

    /**
     * Prepares (or starts) the book's audiobook session in-place WITHOUT expanding the full-screen
     * overlay, so the in-Reader Liquid Glass morphing TTS sheet handles control seamlessly.
     */
    fun prepareBookAudiobookInPlace(
        book: BookEntry,
        chapterIndex: Int,
        startCharOffset: Int = 0,
        preloadedLogicalText: String? = null,
        autoPlay: Boolean = false,
    ) = prepareBookAudiobookInPlaceImpl(
        book = book,
        chapterIndex = chapterIndex,
        startCharOffset = startCharOffset,
        preloadedLogicalText = preloadedLogicalText,
        autoPlay = autoPlay,
    )

    fun openAudiobookPlayer(anchorBoundsInRoot: Rect? = null) = openAudiobookPlayerImpl(anchorBoundsInRoot)

    fun minimizeAudiobookPlayer() {
        _audiobookPlayerExpanded.value = false
    }

    fun onAudiobookCollapseMorphFinished() = onAudiobookCollapseMorphFinishedImpl()

    fun stopAudiobook() {
        _audiobookPlayerExpanded.value = false
        audiobookManager.stop()
    }

    fun setAudiobookSpeechRate(rate: Float) = setAudiobookSpeechRateImpl(rate)

    fun selectAudiobookVoice(voiceName: String?) = selectAudiobookVoiceImpl(voiceName)

    fun setAudiobookFollowHighlight(enabled: Boolean) = setAudiobookFollowHighlightImpl(enabled)

    fun cycleAudiobookSpeechRate() = cycleAudiobookSpeechRateImpl()

    override fun onCleared() {
        audiobookManager.release()
        flushPendingPersistence()
        super.onCleared()
    }

    internal fun shutdownForTest() {
        runCatching { audiobookManager.release() }
        val vmJob = viewModelScope.coroutineContext[Job]
        val pJob = persistScope.coroutineContext[Job]
        vmJob?.cancel()
        pJob?.cancel()
        runBlocking {
            withTimeoutOrNull(2_000L) {
                vmJob?.join()
                pJob?.join()
            }
        }
    }

    // ── Bookmarks, Annotations & Character Notes ──────────────────────────────

    fun addBookmark(bookId: String, bookmark: BookBookmark) = addBookmarkImpl(bookId, bookmark)

    fun addBookmark(
        bookId: String,
        chapterIndex: Int,
        page: Int,
        pageCount: Int,
        progress: Double,
        snippet: String,
        charOffset: Int = -1,
        fingerprint: String = "",
    ) {
        val id = "bm-${System.currentTimeMillis()}-${importArrivalSeq.incrementAndGet()}"
        addBookmark(
            bookId = bookId,
            bookmark = BookBookmark(
                id = id,
                chapterIndex = chapterIndex,
                page = page,
                pageCount = pageCount.coerceAtLeast(1),
                progress = progress.coerceIn(0.0, 1.0),
                createdAtMillis = System.currentTimeMillis(),
                snippet = snippet,
                charOffset = charOffset,
                fingerprint = fingerprint,
            ),
        )
    }

    fun renameBookmark(bookId: String, bookmarkId: String, customTitle: String?) =
        renameBookmarkImpl(bookId, bookmarkId, customTitle)

    fun updateBookRatingAndFavorite(
        bookId: String,
        rating: Float? = null,
        isFavorite: Boolean? = null,
    ) = updateBookRatingAndFavoriteImpl(bookId, rating, isFavorite)

    fun cacheBookExtendedMeta(bookId: String, meta: BookExtendedMeta) = cacheBookExtendedMetaImpl(bookId, meta)

    fun removeBookmark(bookId: String, bookmarkId: String) = removeBookmarkImpl(bookId, bookmarkId)

    fun loadBookAnnotations(bookId: String): List<ReaderAnnotation> = loadBookAnnotationsImpl(bookId)

    fun upsertBookAnnotation(annotation: ReaderAnnotation) = upsertBookAnnotationImpl(annotation)

    fun deleteBookAnnotation(bookId: String, annotationId: String) = deleteBookAnnotationImpl(bookId, annotationId)

    fun loadCharacterNotes(bookId: String): List<CharacterNote> = loadCharacterNotesImpl(bookId)

    fun upsertCharacterNote(note: CharacterNote) = upsertCharacterNoteImpl(note)

    fun deleteCharacterNote(bookId: String, noteId: String) = deleteCharacterNoteImpl(bookId, noteId)

    fun loadColorSemantics(): Map<Int, String> = loadColorSemanticsImpl()

    fun updateColorSemantic(colorArgb: Int, label: String) = updateColorSemanticImpl(colorArgb, label)

    fun exportBookAnnotationsMarkdown(bookId: String): String = exportBookAnnotationsMarkdownImpl(bookId)

    // ── Library Import, Shelves, Series, Fonts, Sync & Storage ────────────────

    fun importBook(path: String) {
        importFiles(listOf(path))
    }

    fun importBooks(paths: List<String>) {
        importFiles(paths)
    }

    fun importFolder(directory: File) = importFolderImpl(directory)

    fun notifyPreparingImport(detail: String = "正在读取文件…") = notifyPreparingImportImpl(detail)

    fun cancelPreparingImport() = cancelPreparingImportImpl()

    fun openFolderScanPreview(folderName: String) {
        _folderScanPreview.value = FolderScanPreviewState(
            folderName = folderName.ifBlank { "所选文件夹" },
            isScanning = true,
            candidates = emptyList(),
        )
    }

    fun updateFolderScanCandidates(
        folderName: String,
        candidates: List<FolderScanCandidate>,
    ) {
        if (_folderScanPreview.value == null) return
        _folderScanPreview.value = FolderScanPreviewState(
            folderName = folderName.ifBlank { "所选文件夹" },
            isScanning = false,
            candidates = candidates,
        )
    }

    fun dismissFolderScanPreview() {
        _folderScanPreview.value = null
    }

    fun importFiles(
        paths: List<String>,
        sourceFolderName: String? = null,
        sourceUrisByPath: Map<String, String> = emptyMap(),
        displayNamesByPath: Map<String, String> = emptyMap(),
        forceManagedCopyPaths: Set<String> = emptySet(),
    ) = importFilesImpl(paths, sourceFolderName, sourceUrisByPath, displayNamesByPath, forceManagedCopyPaths)

    fun deleteBooks(ids: Set<String>) = deleteBooksImpl(ids)

    fun addShelf(name: String) = addShelfImpl(name)

    fun renameShelf(oldName: String, newName: String) = renameShelfImpl(oldName, newName)

    fun deleteShelf(name: String) = deleteShelfImpl(name)

    fun moveBooksToShelf(ids: Set<String>, shelfName: String?) = moveBooksToShelfImpl(ids, shelfName)

    fun groupBooksAsSeries(ids: Set<String>, seriesName: String) = groupBooksAsSeriesImpl(ids, seriesName)

    fun removeBookFromSeries(bookId: String) = removeBookFromSeriesImpl(bookId)

    fun reorderSeriesBooks(orderedIds: List<String>) = reorderSeriesBooksImpl(orderedIds)

    fun updateBookMeta(
        bookId: String,
        title: String,
        author: String,
        coverFile: File? = null,
    ) = updateBookMetaImpl(bookId, title, author, coverFile)

    internal fun loadTransientComicProgress(sourceKey: String, comicId: String): Pair<Int, Int>? =
        OnlineComicHistoryCache.loadProgress(getApplication(), sourceKey, comicId)

    internal fun saveTransientComicProgress(sourceKey: String, comicId: String, chapterIndex: Int, page: Int) {
        OnlineComicHistoryCache.saveProgress(getApplication(), sourceKey, comicId, chapterIndex, page)
    }

    /**
     * Prepares a Venera online comic for immediate reading WITHOUT adding it to the user's Shelf (`_books`).
     * - If the comic is ALREADY on the Shelf, refreshes its chapters/metadata and updates its chapter index.
     * - If NOT on the Shelf, stores an ephemeral [BookEntry] in [transientOnlineBook] with cached cover art
     *   so Hero cover flights & reading progress work 100% seamlessly while Shelf stays completely untouched!
     */
    suspend fun prepareWebComicForReading(
        details: com.squartor.reader.comic.VeneraComicDetails,
        initialChapterIndex: Int = 0,
    ): BookEntry = withContext(Dispatchers.IO) {
        val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(getApplication())
        val existingOnShelf = _books.value.firstOrNull {
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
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
                        pageCount = if (sameChAsPatch) prevPatch!!.pageCount else built.pageCount,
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
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
        } ?: _recentTransientBooks.value.firstOrNull {
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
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
    suspend fun prepareWebNovelForReading(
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
                        pageCount = if (sameChAsPatch) prevPatch!!.pageCount else built.pageCount,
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

    suspend fun upsertWebNovelBook(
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
        val finalEntry = if (normalizedShelves != null) {
            built.copy(
                shelfName = normalizedShelves.firstOrNull(),
                extraShelfNames = normalizedShelves.drop(1),
            )
        } else {
            built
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
    suspend fun syncExistingWebNovelDetailsIfTracked(
        details: com.squartor.reader.novel.OnlineNovelDetails,
    ) = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val repo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(app)
        val rawShelf = _books.value.firstOrNull {
            repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
        }
        if (rawShelf != null) {
            val built = com.squartor.reader.novel.WebNovelStreamEngine.buildBookEntry(
                context = app,
                details = details,
                existingBook = rawShelf,
                initialChapterIndex = rawShelf.currentChapterIndex,
                forceInitialChapter = false,
                coverBitmap = null,
            )
            if (built.chapters.isNotEmpty() && (
                    built.chapters != rawShelf.chapters ||
                        built.remoteNovelMeta?.lastChapter != rawShelf.remoteNovelMeta?.lastChapter ||
                        (!built.synopsis.isNullOrBlank() && built.synopsis != rawShelf.synopsis)
                    )
            ) {
                var booksToSave: List<BookEntry>? = null
                synchronized(patchLock) {
                    val current = consumePendingPatchesLocked(_books.value)
                    val idx = current.indexOfFirst { it.id == rawShelf.id }
                    if (idx >= 0) {
                        val stored = current[idx]
                        val nextChIdx = stored.currentChapterIndex.coerceIn(0, (built.chapters.size - 1).coerceAtLeast(0))
                        val (reconciledFinishedAt, reconciledProgress) = stored.reconcileOnlineChapterExpansion(
                            newChapterCount = built.chapters.size,
                            nextChapterIndex = nextChIdx,
                        )
                        val merged = stored.copy(
                            title = built.title,
                            author = built.author,
                            chapters = built.chapters,
                            synopsis = built.synopsis ?: stored.synopsis,
                            tags = if (built.tags.isNotEmpty()) built.tags else stored.tags,
                            remoteNovelMeta = built.remoteNovelMeta ?: stored.remoteNovelMeta,
                            currentChapterIndex = nextChIdx,
                            finishedAtMillis = reconciledFinishedAt,
                            progress = reconciledProgress,
                        )
                        if (merged != stored) {
                            val updated = current.toMutableList().apply { this[idx] = merged }
                            _books.value = updated
                            booksToSave = updated
                        }
                    }
                }
                booksToSave?.let { repository.saveBooks(it) }
            }
            return@withContext
        }
        val activeTransient = _transientOnlineBook.value?.takeIf {
            repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
        }
        val recentTransient = _recentTransientBooks.value.firstOrNull {
            repo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
        }
        val targetTransient = activeTransient ?: recentTransient
        if (targetTransient != null) {
            val needsCover = targetTransient.coverPath.isNullOrBlank() || !File(targetTransient.coverPath).isFile
            val persistedCoverPath = if (needsCover) {
                val resolvedCoverUrl = details.coverUrl.ifBlank { details.summary.coverUrl }
                if (resolvedCoverUrl.isNotBlank()) {
                    val coverFile = File(File(app.filesDir, "transient_covers"), "${targetTransient.id}/cover.jpg")
                    if (coverFile.isFile && coverFile.length() > 64L) {
                        coverFile.absolutePath
                    } else {
                        runCatching {
                            val bmp = repo.loadCoverBitmap(details.summary.sourceUrl, resolvedCoverUrl)
                            if (bmp != null && !bmp.isRecycled) {
                                coverFile.parentFile?.mkdirs()
                                coverFile.outputStream().use { out ->
                                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                                }
                                if (coverFile.exists() && coverFile.length() > 64L) coverFile.absolutePath else null
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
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
            if (chaptersChanged || coverChanged) {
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
                val merged = targetTransient.copy(
                    title = built.title,
                    author = built.author,
                    chapters = effectiveChapters,
                    coverPath = persistedCoverPath ?: targetTransient.coverPath,
                    synopsis = built.synopsis ?: targetTransient.synopsis,
                    tags = if (built.tags.isNotEmpty()) built.tags else targetTransient.tags,
                    remoteNovelMeta = built.remoteNovelMeta ?: targetTransient.remoteNovelMeta,
                    currentChapterIndex = nextChIdx,
                    finishedAtMillis = reconciledFinishedAt,
                    progress = reconciledProgress,
                )
                if (coverChanged) {
                    runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(merged) }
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
     * Non-destructively syncs newly fetched online comic chapters/metadata back to any
     * tracked library or transient [BookEntry] so opening the Reader directly shows the latest TOC.
     */
    suspend fun syncExistingWebComicDetailsIfTracked(
        details: com.squartor.reader.comic.VeneraComicDetails,
    ) = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(app)
        val booksDir = File(app.filesDir, "books").apply { mkdirs() }
        val rawShelf = _books.value.firstOrNull {
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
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
            if (built.chapters.isNotEmpty() && (
                    built.chapters != rawShelf.chapters ||
                        (!built.synopsis.isNullOrBlank() && built.synopsis != rawShelf.synopsis)
                    )
            ) {
                var booksToSave: List<BookEntry>? = null
                synchronized(patchLock) {
                    val current = consumePendingPatchesLocked(_books.value)
                    val idx = current.indexOfFirst { it.id == rawShelf.id }
                    if (idx >= 0) {
                        val stored = current[idx]
                        val nextChIdx = stored.currentChapterIndex.coerceIn(0, (built.chapters.size - 1).coerceAtLeast(0))
                        val (reconciledFinishedAt, reconciledProgress) = stored.reconcileOnlineChapterExpansion(
                            newChapterCount = built.chapters.size,
                            nextChapterIndex = nextChIdx,
                            newChapters = built.chapters,
                        )
                        val merged = stored.copy(
                            title = built.title,
                            author = built.author,
                            chapters = built.chapters,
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
                        }
                    }
                }
                booksToSave?.let { repository.saveBooks(it) }
            }
            return@withContext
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
            if (chaptersChanged || coverChanged) {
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
                    runCatching { com.squartor.reader.ui.glass.CoverAssetCache.ensureLoaded(merged) }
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

    suspend fun applyImportedComicReadingProgress(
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

    suspend fun recordImportedTransientComicHistory(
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

    internal fun stageOrRecordRecentTransientBook(entry: BookEntry) {
        if (_books.value.any { it.id == entry.id }) {
            synchronized(patchLock) { pendingTransientRecentBooks.remove(entry.id) }
            removeRecentTransientBook(entry.id)
            return
        }
        if (deferredReorderBusy) {
            synchronized(patchLock) {
                pendingTransientRecentBooks[entry.id] = entry
            }
            scheduleDeferredBookPatchCommitImpl(minDelayMs = 0L, debounceDelayMs = 1200L)
        } else {
            recordRecentTransientBook(entry)
        }
    }

    internal fun recordRecentTransientBook(entry: BookEntry) {
        if (_books.value.any { it.id == entry.id }) {
            removeRecentTransientBook(entry.id)
            return
        }
        val next = (listOf(entry) + _recentTransientBooks.value.filterNot { it.id == entry.id }).take(40)
        _recentTransientBooks.value = next
        persistRecentTransientBooks(next)
    }

    internal fun removeRecentTransientBook(bookId: String) {
        val prev = _recentTransientBooks.value
        val next = prev.filterNot { it.id == bookId }
        if (next.size != prev.size) {
            _recentTransientBooks.value = next
            persistRecentTransientBooks(next)
        }
    }

    internal fun clearRecentTransientBooks() {
        synchronized(patchLock) { pendingTransientRecentBooks.clear() }
        if (_recentTransientBooks.value.isNotEmpty()) {
            _recentTransientBooks.value = emptyList()
            persistRecentTransientBooks(emptyList())
        }
    }

    /**
     * 从「最近阅读」移除指定记录：
     * - 书架书：仅按 ID 隐藏，不删除书籍、进度、书架或统计；
     * - 未收藏在线漫画：仅移除最近阅读记录，不清除在线漫画进度。
     */
    internal fun removeRecentReadingBooks(bookIds: Set<String>) {
        if (bookIds.isEmpty()) return

        val shelfIds = _books.value.mapTo(HashSet()) { it.id }
        val hiddenShelfIds = bookIds.filterTo(LinkedHashSet()) { it in shelfIds }
        if (hiddenShelfIds.isNotEmpty()) {
            val nextHidden = _recentHiddenBookIds.value + hiddenShelfIds
            if (nextHidden.size != _recentHiddenBookIds.value.size) {
                _recentHiddenBookIds.value = nextHidden
                persistRecentHiddenBookIds(nextHidden)
            }
        }

        synchronized(patchLock) {
            bookIds.forEach { pendingTransientRecentBooks.remove(it) }
        }
        val previousTransient = _recentTransientBooks.value
        val nextTransient = previousTransient.filterNot { it.id in bookIds }
        if (nextTransient.size != previousTransient.size) {
            _recentTransientBooks.value = nextTransient
            persistRecentTransientBooks(nextTransient)
        }
    }

    /** 有效阅读后解除单本书籍的「最近阅读」隐藏状态。 */
    internal fun revealRecentReadingBook(bookId: String) {
        val previous = _recentHiddenBookIds.value
        if (bookId !in previous) return
        val next = previous - bookId
        _recentHiddenBookIds.value = next
        persistRecentHiddenBookIds(next)
    }

    /** 「全部清除」：清空未收藏的在线漫画记录，并把书架书在「最近阅读」里隐藏到当前时刻（不重置进度）。 */
    internal fun clearAllRecentReading() {
        val now = System.currentTimeMillis()
        _recentHiddenBeforeMillis.value = now
        persistRecentHiddenBeforeMillis(now)
        clearRecentTransientBooks()
    }

    private fun persistRecentHiddenBeforeMillis(value: Long) {
        runCatching {
            getApplication<Application>()
                .getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
                .edit()
                .putLong("hidden_before_v1", value)
                .apply()
        }
    }

    private fun loadRecentHiddenBeforeMillis(app: Application): Long = runCatching {
        app.getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
            .getLong("hidden_before_v1", 0L)
    }.getOrDefault(0L)

    private fun persistRecentHiddenBookIds(value: Set<String>) {
        runCatching {
            getApplication<Application>()
                .getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
                .edit()
                .putStringSet("hidden_book_ids_v1", value.toSet())
                .apply()
        }
    }

    private fun loadRecentHiddenBookIds(app: Application): Set<String> = runCatching {
        app.getSharedPreferences("squartor_recent_hidden", android.content.Context.MODE_PRIVATE)
            .getStringSet("hidden_book_ids_v1", emptySet())
            ?.toSet()
            .orEmpty()
    }.getOrDefault(emptySet())

    internal fun persistRecentTransientBooks(list: List<BookEntry>) {
        runCatching {
            val arr = org.json.JSONArray()
            list.forEach { arr.put(it.toJson()) }
            getApplication<Application>()
                .getSharedPreferences("squartor_recent_transient_books", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("entries_v1", arr.toString())
                .apply()
        }
    }

    private fun loadRecentTransientBooksFromPrefs(app: Application): List<BookEntry> = runCatching {
        val raw = app.getSharedPreferences("squartor_recent_transient_books", android.content.Context.MODE_PRIVATE)
            .getString("entries_v1", null) ?: return@runCatching emptyList()
        val arr = org.json.JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                BookEntry.fromJson(obj)?.let { add(it) }
            }
        }
    }.getOrElse { emptyList() }

    /**
     * Inserts or updates a Venera online comic in the user's library (downloading its cover into
     * `booksDir/<id>/cover.jpg`), returning the persisted [BookEntry] ready for immediate reading.
     */
    suspend fun upsertWebComicBook(
        details: com.squartor.reader.comic.VeneraComicDetails,
        initialChapterIndex: Int = 0,
        customShelfNames: Set<String>? = null,
        mergeWithExistingCustomShelves: Boolean = false,
        forceInitialChapter: Boolean = false,
    ): BookEntry = withContext(Dispatchers.IO) {
        val repo = com.squartor.reader.comic.VeneraSourceRepository.getInstance(getApplication())
        val booksDir = File(getApplication<Application>().filesDir, "books").apply { mkdirs() }
        val rawExisting = _books.value.firstOrNull {
            it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
        }
        val existing = rawExisting?.let { stored ->
            val patch = synchronized(patchLock) { pendingBookPatches[stored.id] }
            if (patch != null) applyProgressPatch(stored, patch) else stored
        }
        val inheritedTransientOverride = if (existing == null) {
            (_transientOnlineBook.value?.takeIf {
                it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
            } ?: _recentTransientBooks.value.firstOrNull {
                it.remoteComicMeta?.sourceKey == details.sourceKey && it.remoteComicMeta?.comicId == details.id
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
            built.copy(
                shelfName = cleaned.firstOrNull(),
                extraShelfNames = cleaned.drop(1),
            )
        } else {
            built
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
        persistBooksAsync(nextBooks)
        removeRecentTransientBook(entry.id)
        entry
    }

    fun updateBookCustomShelves(bookId: String, customShelfNames: Set<String>) {
        val cleaned = customShelfNames
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != com.squartor.reader.model.DEFAULT_SHELF_NAME }
            .distinct()
        val nextBooks = synchronized(patchLock) {
            consumePendingPatchesLocked(_books.value).map { book ->
                if (book.id == bookId) {
                    book.copy(
                        shelfName = cleaned.firstOrNull(),
                        extraShelfNames = cleaned.drop(1),
                    )
                } else {
                    book
                }
            }.also { _books.value = it }
        }
        persistBooksAsync(nextBooks)
    }

    /**
     * Appends missing custom shelves in the supplied order without renaming, removing, or
     * reordering any shelf that already exists. Used by importers that preserve source folders.
     */
    fun ensureCustomShelves(names: List<String>) {
        val incoming = names
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != com.squartor.reader.model.DEFAULT_SHELF_NAME }
        if (incoming.isEmpty()) return

        val next = synchronized(patchLock) {
            val current = _shelves.value
            val appended = current.toMutableList()
            incoming.forEach { name ->
                if (name !in appended) appended += name
            }
            if (appended == current) {
                null
            } else {
                _shelves.value = appended
                appended
            }
        } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveShelves(next)
        }
    }

    fun importFontFile(file: File) = importFontFileImpl(file)

    fun deleteFont(font: ImportedFont) = deleteFontImpl(font)

    fun updateCloudSyncSettings(settings: CloudSyncSettings) {
        _cloudSyncSettings.value = settings
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveCloudSyncSettings(settings)
        }
    }

    fun syncBidirectional() = syncBidirectionalImpl()

    fun syncToCloud() = syncToCloudImpl()

    fun syncFromCloud() = syncFromCloudImpl()

    fun clearCache() = clearCacheImpl()

    fun requestRelinkFolderPicker() {
        requestRelinkFolderPickerGlobal()
    }

    fun relinkManagedCopiesFromSafTree(treeUri: Uri) = relinkManagedCopiesFromSafTreeImpl(treeUri)

    fun autoReleaseManagedCopiesAllFiles() = autoReleaseManagedCopiesAllFilesImpl()

    fun reclaimRedundantManagedCopies() = reclaimRedundantManagedCopiesImpl()

    fun clearSyncFeedback() {
        _syncFeedbackMessage.value = null
    }

    fun clearStorageFeedback() {
        _storageFeedbackMessage.value = null
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val latestBooks = _books.value
            _storageStats.value = repository.calculateStorageStats(latestBooks)
            _managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
        }
    }

    suspend fun calculateStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val latestBooks = _books.value
        val stats = repository.calculateStorageStats(latestBooks)
        _storageStats.value = stats
        _managedCopyStatsFlow.value = repository.countManagedCopiesOnDisk(latestBooks)
        stats
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun todayKey(): String = formatDateKey(LocalDate.now())

    // ── Internal Pending-Patch & Debounced Persistence Primitives ─────────────

    internal fun applyProgressPatch(book: BookEntry, patch: PendingBookProgress): BookEntry {
        val updatedChapters = if (patch.chapterPageCounts.isEmpty() || book.chapters.isEmpty()) {
            book.chapters
        } else {
            var anyChanged = false
            val mapped = book.chapters.mapIndexed { idx, ch ->
                val targetCount = patch.chapterPageCounts[idx]
                if (targetCount != null && ch.cachedPageCount != targetCount) {
                    anyChanged = true
                    ch.copy(cachedPageCount = targetCount)
                } else {
                    ch
                }
            }
            if (anyChanged) mapped else book.chapters
        }
        val nextLastReadAt = patch.lastReadAtMillis ?: book.lastReadAtMillis
        val nextStartedAt = book.startedAtMillis ?: patch.lastReadAtMillis
        val alreadyFinished = book.isFinished
        val nextFinishedAt = book.finishedAtMillis ?: if (alreadyFinished || patch.progress >= com.squartor.reader.model.BOOK_FINISHED_PROGRESS_THRESHOLD) {
            nextLastReadAt ?: book.lastReadAtMillis ?: System.currentTimeMillis()
        } else {
            null
        }
        val effectiveProgress = if (alreadyFinished || nextFinishedAt != null) 1.0 else patch.progress
        return book.copy(
            chapters = updatedChapters,
            currentChapterIndex = patch.chapterIndex,
            currentPage = patch.page,
            pageCount = patch.pageCount,
            progress = effectiveProgress,
            lastReadAtMillis = nextLastReadAt,
            startedAtMillis = nextStartedAt,
            finishedAtMillis = nextFinishedAt,
        )
    }

    internal fun peekPendingBookProgress(bookId: String): PendingBookProgress? =
        synchronized(patchLock) { pendingBookPatches[bookId] }

    internal fun syncPendingChapterOverlayLocked() {
        val transient = _transientOnlineBook.value
        val next = if (pendingBookPatches.isEmpty() && transient == null) {
            emptyMap()
        } else {
            val map = LinkedHashMap<String, Int>(pendingBookPatches.size + 1)
            if (transient != null) {
                map[transient.id] = transient.currentChapterIndex
            }
            for ((id, patch) in pendingBookPatches) {
                map[id] = patch.chapterIndex
            }
            map
        }
        if (_pendingChapterIndexByBookId.value != next) {
            _pendingChapterIndexByBookId.value = next
        }
    }

    internal fun consumePendingPatchesLocked(baseBooks: List<BookEntry>, targetBookId: String? = null): List<BookEntry> {
        if (pendingBookPatches.isEmpty()) return baseBooks
        var changed = false
        val result = baseBooks.map { book ->
            val shouldApply = targetBookId == null || targetBookId == book.id
            val patch = if (shouldApply) pendingBookPatches.remove(book.id) else null
            if (patch != null) {
                changed = true
                applyProgressPatch(book, patch)
            } else {
                book
            }
        }
        if (targetBookId == null) {
            pendingBookPatches.clear()
        }
        syncPendingChapterOverlayLocked()
        return if (changed) result else baseBooks
    }

    internal fun consumePendingPatchesInto(baseBooks: List<BookEntry>): List<BookEntry> =
        synchronized(patchLock) { consumePendingPatchesLocked(baseBooks) }

    internal fun commitPendingBookPatches(
        bookId: String?,
        immediateDiskWrite: Boolean,
        debounceDelayMs: Long = 450L,
    ) {
        commitDeferredSessionSlicesImpl(synchronousDiskWrite = immediateDiskWrite)
        val pendingTransients = synchronized(patchLock) {
            if (pendingTransientRecentBooks.isEmpty()) {
                emptyList()
            } else if (bookId != null) {
                val hit = pendingTransientRecentBooks.remove(bookId)
                if (hit != null) listOf(hit) else emptyList()
            } else {
                val all = pendingTransientRecentBooks.values.toList()
                pendingTransientRecentBooks.clear()
                all
            }
        }
        for (entry in pendingTransients) {
            recordRecentTransientBook(entry)
        }
        val nextBooks = synchronized(patchLock) {
            val currentBooks = _books.value
            val patched = consumePendingPatchesLocked(currentBooks, targetBookId = bookId)
            if (patched === currentBooks) return
            _books.value = patched
            patched
        }
        if (immediateDiskWrite) {
            persistBooksAsync(nextBooks)
        } else {
            persistBooksDebounced(nextBooks, delayMs = debounceDelayMs)
        }
    }

    internal fun persistBooksDebounced(
        booksSnapshot: List<BookEntry>,
        delayMs: Long = 450L,
    ) {
        pendingBooksToSave = booksSnapshot
        booksSaveJob?.cancel()
        booksSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            val snapshot = pendingBooksToSave ?: return@launch
            pendingBooksToSave = null
            repository.saveBooks(snapshot)
        }
    }

    internal fun persistBooksAsync(booksSnapshot: List<BookEntry>) {
        pendingBooksToSave = null
        booksSaveJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveBooks(booksSnapshot)
        }
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        private val _relinkFolderRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val relinkFolderRequests: SharedFlow<Unit> = _relinkFolderRequests.asSharedFlow()

        private val _autoReleaseAllFilesRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val autoReleaseAllFilesRequests: SharedFlow<Unit> = _autoReleaseAllFilesRequests.asSharedFlow()

        private val _pickMovedBookFileRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val pickMovedBookFileRequests: SharedFlow<String> = _pickMovedBookFileRequests.asSharedFlow()

        private val _locateMovedBookWithPermissionRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val locateMovedBookWithPermissionRequests: SharedFlow<String> =
            _locateMovedBookWithPermissionRequests.asSharedFlow()

        private val _allFilesPermissionOnlyRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val allFilesPermissionOnlyRequests: SharedFlow<Unit> = _allFilesPermissionOnlyRequests.asSharedFlow()

        private val _hasAllFilesAccessFlow = MutableStateFlow(false)
        val hasAllFilesAccessFlow: StateFlow<Boolean> = _hasAllFilesAccessFlow.asStateFlow()

        fun updateAllFilesAccessState(granted: Boolean) {
            _hasAllFilesAccessFlow.value = granted
        }

        fun requestPickMovedBookFileGlobal(bookId: String) {
            _pickMovedBookFileRequests.tryEmit(bookId)
        }

        fun requestLocateMovedBookWithPermissionGlobal(bookId: String) {
            _locateMovedBookWithPermissionRequests.tryEmit(bookId)
        }

        fun requestAllFilesPermissionOnlyGlobal() {
            _allFilesPermissionOnlyRequests.tryEmit(Unit)
        }

        internal val _relinkInProgressFlow = MutableStateFlow(false)
        val relinkInProgressFlow: StateFlow<Boolean> = _relinkInProgressFlow.asStateFlow()

        internal val _relinkProgressTextFlow = MutableStateFlow<String?>(null)
        val relinkProgressTextFlow: StateFlow<String?> = _relinkProgressTextFlow.asStateFlow()

        internal val _managedCopyStatsFlow = MutableStateFlow(0 to 0L)
        val managedCopyStatsFlow: StateFlow<Pair<Int, Long>> = _managedCopyStatsFlow.asStateFlow()

        fun requestRelinkFolderPickerGlobal() {
            _relinkFolderRequests.tryEmit(Unit)
        }

        fun requestAutoReleaseManagedBooksGlobal() {
            _autoReleaseAllFilesRequests.tryEmit(Unit)
        }

        fun sortRecentBooks(books: List<BookEntry>): List<BookEntry> {
            return books.sortedWith { a, b ->
                val aTime = a.lastReadAtMillis ?: a.importedAtMillis
                val bTime = b.lastReadAtMillis ?: b.importedAtMillis
                val cmp = bTime.compareTo(aTime)
                if (cmp != 0) cmp else b.progress.compareTo(a.progress)
            }
        }

        fun selectHeroBook(books: List<BookEntry>): BookEntry? {
            if (books.isEmpty()) return null
            val sorted = sortRecentBooks(books)
            return sorted.firstOrNull { it.lastReadAtMillis != null }
                ?: sorted.firstOrNull { it.progress > 0.0 }
        }

        fun formatDateKey(date: LocalDate): String = date.format(DATE_FORMATTER)

        fun computeDailyTotals(stats: Map<String, Map<String, Int>>): Map<String, Int> {
            val totals = LinkedHashMap<String, Int>()
            for (bookStats in stats.values) {
                for ((dateKey, seconds) in bookStats) {
                    if (seconds > 0) {
                        totals[dateKey] = (totals[dateKey] ?: 0) + seconds
                    }
                }
            }
            return totals
        }

        fun computeReadingProgress(
            chapterCount: Int,
            chapterIndex: Int,
            page: Int,
            pageCount: Int,
            chapters: List<ReaderChapter> = emptyList(),
            scopeByComicTrack: Boolean = false,
        ): Double {
            return computeWeightedReadingProgress(
                chapters = chapters,
                chapterCountFallback = chapterCount,
                chapterIndex = chapterIndex,
                page = page,
                pageCount = pageCount,
                scopeByComicTrack = scopeByComicTrack,
            )
        }
    }
}

/**
 * In-memory cache over `squartor_online_comic_history` SharedPreferences, warmed off-thread during
 * app startup so Frame 0 of opening Online Comic Detail performs zero synchronous disk/XML I/O.
 */
internal object OnlineComicHistoryCache {
    private const val PREFS_NAME = "squartor_online_comic_history"
    private val map = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    @Volatile
    private var warmed = false

    fun warm(context: android.content.Context) {
        if (warmed) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        for ((k, v) in prefs.all) {
            val raw = v as? String ?: continue
            val colon = raw.indexOf(':')
            val ch = (if (colon >= 0) raw.substring(0, colon) else raw).toIntOrNull() ?: continue
            val pg = if (colon >= 0) raw.substring(colon + 1).toIntOrNull() ?: 0 else 0
            map[k] = ch to pg
        }
        warmed = true
    }

    fun isWarmed(): Boolean = warmed

    fun peekChapterIndex(summaryKey: String): Int? = map[summaryKey]?.first

    fun loadProgress(context: android.content.Context, sourceKey: String, comicId: String): Pair<Int, Int>? {
        val key = "$sourceKey::$comicId"
        if (!warmed) warm(context)
        return map[key]
    }

    fun saveProgress(context: android.content.Context, sourceKey: String, comicId: String, chapterIndex: Int, page: Int) {
        val key = "$sourceKey::$comicId"
        map[key] = chapterIndex to page
        context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(key, "$chapterIndex:$page")
            .apply()
    }
}
