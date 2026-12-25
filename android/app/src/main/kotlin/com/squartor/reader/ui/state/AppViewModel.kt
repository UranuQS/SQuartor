package com.squartor.reader.ui.state

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.data.AudiobookPlayerManager
import com.squartor.reader.data.BookRepository
import com.squartor.reader.data.BookRepositoryPersistence
import com.squartor.reader.data.recentRemovedTombstoneKeysForBook
import com.squartor.reader.data.recentTransientActivityMillis
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AppBrightnessMode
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
import com.squartor.reader.model.computeWeightedReadingProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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

    /** Recently-read online comics NOT on the Shelf, persisted lightly for Tab 0 `最近阅读` (hydrated on Dispatchers.IO during cold start). */

    internal val _recentTransientBooks = MutableStateFlow<List<BookEntry>>(emptyList())

    val recentTransientBooks: StateFlow<List<BookEntry>> = _recentTransientBooks.asStateFlow()

    /**
     * 「全部清除」水位线（毫秒）：书架书上 `lastReadAtMillis <= 该值` 的记录从「最近阅读」里隐藏。
     * 只隐藏记录，阅读进度 / 书架 / 统计一律不动；再次阅读会刷新 `lastReadAtMillis` 从而重新出现。
     */

    internal val _recentHiddenBeforeMillis = MutableStateFlow(0L)

    val recentHiddenBeforeMillis: StateFlow<Long> = _recentHiddenBeforeMillis.asStateFlow()

    /**
     * 「选择书籍删除」隐藏的书架书籍 ID。
     * 只影响「最近阅读」列表，不删除书籍、阅读进度、书架或统计；再次有效阅读后自动解除隐藏。
     */

    internal val _recentHiddenBookIds = MutableStateFlow<Set<String>>(emptySet())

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

    internal val _cloudBookTransferProgress =
        MutableStateFlow<Map<String, com.squartor.reader.data.CloudBookTransferState>>(emptyMap())

    val cloudBookTransferProgress: StateFlow<Map<String, com.squartor.reader.data.CloudBookTransferState>> =
        _cloudBookTransferProgress.asStateFlow()

    internal val _cloudBookBatchStatus =
        MutableStateFlow<com.squartor.reader.data.CloudBookBatchStatus?>(null)

    val cloudBookBatchStatus: StateFlow<com.squartor.reader.data.CloudBookBatchStatus?> =
        _cloudBookBatchStatus.asStateFlow()

    internal val _cloudStorageReport =
        MutableStateFlow<com.squartor.reader.data.CloudStorageUsageReport?>(null)

    val cloudStorageReport: StateFlow<com.squartor.reader.data.CloudStorageUsageReport?> =
        _cloudStorageReport.asStateFlow()

    internal val _cloudStorageBusy = MutableStateFlow(false)

    val cloudStorageBusy: StateFlow<Boolean> = _cloudStorageBusy.asStateFlow()

    internal var cloudBookUploadJob: Job? = null

    internal val _storageStats = MutableStateFlow(
        StorageStats(booksBytes = 0L, cacheBytes = 0L),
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

    internal var activeProgressCheckpointJob: Job? = null

    @Volatile
    internal var lastProgressCheckpointElapsedMs: Long = 0L

    @Volatile
    internal var hasUnsyncedCloudProgress: Boolean = false

    @Volatile
    internal var lastAutoCloudSyncElapsedMs: Long = 0L

    internal val recentRemovedTombstonesOverlayLock = Any()

    internal val recentRemovedTombstonesOverlay = LinkedHashMap<String, Long>()

    internal val recentRemovedTombstonesClearedKeys = HashSet<String>()

    internal val deletedBookmarkTombstonesOverlayLock = Any()

    internal val deletedBookmarkTombstonesOverlay = LinkedHashMap<String, Long>()

    internal val deletedBookmarkTombstonesClearedIds = HashSet<String>()

    internal var autoCloudSyncJob: Job? = null

    internal var misclickDwellCommitJob: Job? = null

    internal var booksSaveJob: Job? = null

    internal var pendingBooksToSave: List<BookEntry>? = null

    internal val booksDiskWriteLock = Any()

    internal val booksDiskWriteSeq = AtomicLong(0L)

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
        com.squartor.reader.ui.screens.OnlineBrowsePrefsSyncBus.onLocalPrefChanged = {
            markLocalCloudStateDirty()
        }
        loadInitialState()
    }

    internal fun markLocalCloudStateDirty(delayMs: Long = 3_500L, minThrottleMs: Long = 15_000L) {
        hasUnsyncedCloudProgress = true
        scheduleSilentAutoCloudSyncImpl(delayMs = delayMs, minThrottleMs = minThrottleMs)
    }

    fun loadInitialState() = loadInitialStateImpl()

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

    fun updateShelfSort(modeName: String, ascending: Boolean) {
        val current = _style.value
        if (current.shelfSortMode != modeName || current.shelfSortAscending != ascending) {
            updateStyle(
                current.copy(
                    shelfSortMode = modeName,
                    shelfSortAscending = ascending,
                ),
            )
        }
    }

    fun updateShelfManualOrder(shelfKey: String, orderedBlockKeys: List<String>) {
        val current = _style.value
        val existing = current.shelfManualOrders[shelfKey]
        if (existing == orderedBlockKeys) return
        val updated = current.shelfManualOrders.toMutableMap()
        if (orderedBlockKeys.isEmpty()) {
            updated.remove(shelfKey)
        } else {
            updated[shelfKey] = orderedBlockKeys
        }
        updateStyle(current.copy(shelfManualOrders = updated))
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

    fun restartReadingBooks(bookIds: Set<String>) = restartReadingBooksImpl(bookIds)

    /**
     * 用户主动触发「标注为已读完」：写入已读完时间戳并将进度设为 100%，同时移出搁置。
     */

    fun markBookFinished(bookId: String) = markBookFinishedImpl(bookId)

    fun markBooksFinished(bookIds: Set<String>) = markBooksFinishedImpl(bookIds)

    /**
     * 手动将书籍加入/移出书架「搁置」队列：保留原有阅读进度、时长与标注。
     */
    fun setBooksShelved(bookIds: Set<String>, shelved: Boolean) = setBooksShelvedImpl(bookIds, shelved)

    fun checkBookSourceOnOpen(bookId: String) = checkBookSourceOnOpenImpl(bookId)

    fun relocateAllMissingLinkedBooks() = relocateAllMissingLinkedBooksImpl()

    fun recoverMovedBookWithAllFiles(bookId: String) = recoverMovedBookWithAllFilesImpl(bookId)

    fun relinkMovedBookFromPickedUri(bookId: String, uri: Uri, resolvedDirectFile: File? = null) =
        relinkMovedBookFromPickedUriImpl(bookId, uri, resolvedDirectFile)

    fun removeMissingSourceBook(bookId: String) = removeMissingSourceBookImpl(bookId)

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

    /** Off-main-thread startup variant used by MainActivity.onCreate to avoid SharedPreferences disk lock on UI thread. */
    fun evaluateFirstLaunchAllFilesPromptAsync(hasAllFilesAccess: Boolean) {
        AppViewModel.updateAllFilesAccessState(hasAllFilesAccess)
        viewModelScope.launch(Dispatchers.IO) {
            if (hasAllFilesAccess) {
                if (!repository.hasShownAllFilesPrompt()) {
                    repository.markAllFilesPromptShown()
                }
                _showAllFilesOnboardingPrompt.value = false
            } else if (!repository.hasShownAllFilesPrompt()) {
                _showAllFilesOnboardingPrompt.value = true
            }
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

    /**
     * Returns true ONLY if [bookId] already has a committed or staged pending `lastReadAtMillis`
     * strictly newer than [baselineMillis] (respecting the 3-second misclick dwell guard and
     * Detail-only exits where no reading actually occurred).
     */
    fun hasEarnedRecentTimestampAdvance(bookId: String, baselineMillis: Long): Boolean {
        if (bookId.isBlank()) return false
        val committedTs = _books.value.firstOrNull { it.id == bookId }
            ?.let { it.lastReadAtMillis ?: it.importedAtMillis }
            ?: _recentTransientBooks.value.firstOrNull { it.id == bookId }
                ?.let { it.lastReadAtMillis ?: it.importedAtMillis }
            ?: 0L
        if (committedTs > baselineMillis) return true
        return synchronized(patchLock) {
            val stagedBookTs = pendingBookPatches[bookId]?.lastReadAtMillis ?: 0L
            val stagedTransientTs = pendingTransientRecentBooks[bookId]
                ?.let { it.lastReadAtMillis ?: it.importedAtMillis }
                ?: 0L
            stagedBookTs > baselineMillis || stagedTransientTs > baselineMillis
        }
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

    fun importFolder(directory: File) = importFolderImpl(directory)

    fun notifyPreparingImport(detail: String = "正在读取文件…") = notifyPreparingImportImpl(detail)

    fun cancelPreparingImport() = cancelPreparingImportImpl()

    fun cancelActiveImport() = cancelActiveImportImpl()

    fun currentImportSessionSeq(): Int = importSessionSeq.get()

    fun openFolderScanPreview(folderName: String) {
        _folderScanPreview.value = FolderScanPreviewState(
            folderName = folderName.ifBlank { "所选文件夹" },
            isScanning = true,
            candidates = emptyList(),
        )
    }

    fun openFolderScanPreviewReady(
        folderName: String,
        candidates: List<FolderScanCandidate>,
    ) {
        _folderScanPreview.value = FolderScanPreviewState(
            folderName = folderName.ifBlank { "所选文件夹" },
            isScanning = false,
            candidates = candidates,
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

    fun moveBooksToShelves(ids: Set<String>, customShelves: Set<String>) = moveBooksToShelvesImpl(ids, customShelves)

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
    ): BookEntry = prepareWebComicForReadingImpl(details, initialChapterIndex)

    suspend fun prepareWebNovelForReading(
        details: com.squartor.reader.novel.OnlineNovelDetails,
        initialChapterIndex: Int = 0,
    ): BookEntry = prepareWebNovelForReadingImpl(details, initialChapterIndex)

    suspend fun upsertWebNovelBook(
        details: com.squartor.reader.novel.OnlineNovelDetails,
        initialChapterIndex: Int = 0,
        forceInitialChapter: Boolean = false,
        customShelfNames: Set<String>? = null,
    ): BookEntry = upsertWebNovelBookImpl(details, initialChapterIndex, forceInitialChapter, customShelfNames)

    suspend fun syncExistingWebNovelDetailsIfTracked(
        details: com.squartor.reader.novel.OnlineNovelDetails,
    ) = syncExistingWebNovelDetailsIfTrackedImpl(details)

    suspend fun syncExistingWebComicDetailsIfTracked(
        details: com.squartor.reader.comic.VeneraComicDetails,
    ) = syncExistingWebComicDetailsIfTrackedImpl(details)

    suspend fun applyImportedComicReadingProgress(
        bookId: String,
        chapterIndex: Int,
        page: Int,
        pageCount: Int,
        lastReadAtMillis: Long,
    ) = applyImportedComicReadingProgressImpl(bookId, chapterIndex, page, pageCount, lastReadAtMillis)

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
    ) = recordImportedTransientComicHistoryImpl(sourceKey, sourceName, comicId, title, subtitle, cover, chapterIndex, page, pageCount, lastReadAtMillis)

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

    internal fun snapshotLocalRecentRemovedTombstones(
        booksForLegacyHidden: List<BookEntry> = _books.value,
    ): Map<String, Long> {
        val merged = LinkedHashMap<String, Long>(repository.loadRecentRemovedTombstones())
        synchronized(recentRemovedTombstonesOverlayLock) {
            for (k in recentRemovedTombstonesClearedKeys) {
                merged.remove(k)
            }
            for ((k, ts) in recentRemovedTombstonesOverlay) {
                val prev = merged[k] ?: 0L
                if (ts > prev) {
                    merged[k] = ts
                }
            }
        }
        val legacyHiddenIds = _recentHiddenBookIds.value
        if (legacyHiddenIds.isNotEmpty()) {
            for (book in booksForLegacyHidden) {
                if (book.id !in legacyHiddenIds) continue
                val keys = with(BookRepositoryPersistence) { recentRemovedTombstoneKeysForBook(book) }
                if (keys.none { it in merged }) {
                    val syntheticTs = (book.lastReadAtMillis ?: 0L).coerceAtLeast(1L) + 1L
                    for (k in keys) {
                        merged[k] = syntheticTs
                    }
                }
            }
        }
        return merged
    }

    internal fun recordLocalRecentRemovedTombstonesAsync(
        removedBooks: List<BookEntry>,
        removedAtMillis: Long = System.currentTimeMillis(),
        triggerSync: Boolean = true,
    ) {
        if (removedBooks.isNotEmpty()) {
            val stampedKeys = LinkedHashMap<String, Long>()
            for (book in removedBooks) {
                val effectiveTs = with(BookRepositoryPersistence) {
                    maxOf(removedAtMillis, recentTransientActivityMillis(book) + 1L)
                }
                val keys = with(BookRepositoryPersistence) { recentRemovedTombstoneKeysForBook(book) }
                for (k in keys) {
                    val prev = stampedKeys[k] ?: 0L
                    if (effectiveTs > prev) {
                        stampedKeys[k] = effectiveTs
                    }
                }
            }
            synchronized(recentRemovedTombstonesOverlayLock) {
                for ((k, ts) in stampedKeys) {
                    recentRemovedTombstonesClearedKeys.remove(k)
                    val prev = recentRemovedTombstonesOverlay[k] ?: 0L
                    if (ts > prev) {
                        recentRemovedTombstonesOverlay[k] = ts
                    }
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                repository.recordRecentRemovedTombstones(removedBooks, removedAtMillis)
                synchronized(recentRemovedTombstonesOverlayLock) {
                    for ((k, ts) in stampedKeys) {
                        if (recentRemovedTombstonesOverlay[k] == ts) {
                            recentRemovedTombstonesOverlay.remove(k)
                        }
                    }
                }
                if (triggerSync) {
                    hasUnsyncedCloudProgress = true
                    scheduleSilentAutoCloudSyncImpl(delayMs = 1500L, minThrottleMs = 4_000L)
                }
            }
        } else if (triggerSync) {
            hasUnsyncedCloudProgress = true
            scheduleSilentAutoCloudSyncImpl(delayMs = 1500L, minThrottleMs = 4_000L)
        }
    }

    internal fun clearLocalRecentRemovedTombstonesAsync(restoredBooks: List<BookEntry>) {
        if (restoredBooks.isEmpty()) return
        val keys = LinkedHashSet<String>()
        for (book in restoredBooks) {
            keys.addAll(with(BookRepositoryPersistence) { recentRemovedTombstoneKeysForBook(book) })
        }
        if (keys.isEmpty()) return
        synchronized(recentRemovedTombstonesOverlayLock) {
            for (k in keys) {
                recentRemovedTombstonesOverlay.remove(k)
                recentRemovedTombstonesClearedKeys.add(k)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearRecentRemovedTombstones(restoredBooks)
            synchronized(recentRemovedTombstonesOverlayLock) {
                recentRemovedTombstonesClearedKeys.removeAll(keys)
            }
        }
    }

    internal fun snapshotLocalDeletedBookmarkTombstones(): Map<String, Long> {
        val merged = LinkedHashMap<String, Long>(repository.loadDeletedBookmarkTombstones())
        synchronized(deletedBookmarkTombstonesOverlayLock) {
            for (id in deletedBookmarkTombstonesClearedIds) {
                merged.remove(id)
            }
            for ((id, ts) in deletedBookmarkTombstonesOverlay) {
                val prev = merged[id] ?: 0L
                if (ts > prev) {
                    merged[id] = ts
                }
            }
        }
        return merged
    }

    internal fun recordLocalDeletedBookmarkTombstonesAsync(
        removedBookmarks: List<BookBookmark>,
        deletedAtMillis: Long = System.currentTimeMillis(),
        triggerSync: Boolean = true,
    ) {
        val stamped = LinkedHashMap<String, Long>()
        for (bm in removedBookmarks) {
            val id = bm.id.trim()
            if (id.isEmpty()) continue
            val effectiveTs = maxOf(deletedAtMillis, bm.createdAtMillis + 1L)
            val prev = stamped[id] ?: 0L
            if (effectiveTs > prev) {
                stamped[id] = effectiveTs
            }
        }
        if (stamped.isNotEmpty()) {
            synchronized(deletedBookmarkTombstonesOverlayLock) {
                for ((id, ts) in stamped) {
                    deletedBookmarkTombstonesClearedIds.remove(id)
                    val prev = deletedBookmarkTombstonesOverlay[id] ?: 0L
                    if (ts > prev) {
                        deletedBookmarkTombstonesOverlay[id] = ts
                    }
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                repository.recordDeletedBookmarkTombstones(removedBookmarks, deletedAtMillis)
                synchronized(deletedBookmarkTombstonesOverlayLock) {
                    for ((id, ts) in stamped) {
                        if (deletedBookmarkTombstonesOverlay[id] == ts) {
                            deletedBookmarkTombstonesOverlay.remove(id)
                        }
                    }
                }
                if (triggerSync) {
                    hasUnsyncedCloudProgress = true
                    scheduleSilentAutoCloudSyncImpl(delayMs = 1500L, minThrottleMs = 4_000L)
                }
            }
        } else if (triggerSync) {
            hasUnsyncedCloudProgress = true
            scheduleSilentAutoCloudSyncImpl(delayMs = 1500L, minThrottleMs = 4_000L)
        }
    }

    internal fun clearLocalDeletedBookmarkTombstonesAsync(bookmarkIds: Collection<String>) {
        val cleanIds = bookmarkIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (cleanIds.isEmpty()) return
        synchronized(deletedBookmarkTombstonesOverlayLock) {
            for (id in cleanIds) {
                deletedBookmarkTombstonesOverlay.remove(id)
                deletedBookmarkTombstonesClearedIds.add(id)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearDeletedBookmarkTombstones(cleanIds)
            synchronized(deletedBookmarkTombstonesOverlayLock) {
                deletedBookmarkTombstonesClearedIds.removeAll(cleanIds)
            }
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
        clearLocalRecentRemovedTombstonesAsync(listOf(entry))
    }

    internal fun removeRecentTransientBook(
        bookId: String,
        recordTombstone: Boolean = false,
    ) {
        val prev = _recentTransientBooks.value
        val removed = prev.filter { it.id == bookId }
        val next = prev.filterNot { it.id == bookId }
        if (next.size != prev.size) {
            _recentTransientBooks.value = next
            persistRecentTransientBooks(next)
            if (recordTombstone && removed.isNotEmpty()) {
                recordLocalRecentRemovedTombstonesAsync(removed, triggerSync = true)
            }
        }
    }

    internal fun clearRecentTransientBooks(recordTombstones: Boolean = false) {
        val pendingRemoved = synchronized(patchLock) {
            val vals = pendingTransientRecentBooks.values.toList()
            pendingTransientRecentBooks.clear()
            vals
        }
        val prev = _recentTransientBooks.value
        if (prev.isNotEmpty()) {
            _recentTransientBooks.value = emptyList()
            persistRecentTransientBooks(emptyList())
        }
        if (recordTombstones) {
            val allRemoved = (prev + pendingRemoved).distinctBy { it.id }
            if (allRemoved.isNotEmpty()) {
                recordLocalRecentRemovedTombstonesAsync(allRemoved, triggerSync = true)
            }
        }
    }

    /**
     * 从「最近阅读」移除指定记录：
     * - 书架书：仅按 ID 隐藏，不删除书籍、进度、书架或统计；
     * - 未收藏在线漫画：仅移除最近阅读记录，不清除在线漫画进度。
     */

    internal fun removeRecentReadingBooks(bookIds: Set<String>) {
        if (bookIds.isEmpty()) return

        val currentBooks = _books.value
        val hiddenShelfBooks = currentBooks.filter { it.id in bookIds }
        val hiddenShelfIds = hiddenShelfBooks.mapTo(LinkedHashSet()) { it.id }
        if (hiddenShelfIds.isNotEmpty()) {
            val nextHidden = _recentHiddenBookIds.value + hiddenShelfIds
            if (nextHidden.size != _recentHiddenBookIds.value.size) {
                _recentHiddenBookIds.value = nextHidden
                persistRecentHiddenBookIds(nextHidden)
            }
        }

        val removedPendingTransient = synchronized(patchLock) {
            bookIds.mapNotNull { pendingTransientRecentBooks.remove(it) }
        }
        val previousTransient = _recentTransientBooks.value
        val removedTransient = previousTransient.filter { it.id in bookIds }
        val nextTransient = previousTransient.filterNot { it.id in bookIds }
        if (nextTransient.size != previousTransient.size) {
            _recentTransientBooks.value = nextTransient
            persistRecentTransientBooks(nextTransient)
        }

        val allRemoved = (hiddenShelfBooks + removedTransient + removedPendingTransient).distinctBy { it.id }
        if (allRemoved.isNotEmpty()) {
            recordLocalRecentRemovedTombstonesAsync(allRemoved, triggerSync = true)
        }
    }

    /** 有效阅读后解除单本书籍的「最近阅读」隐藏状态。 */

    internal fun revealRecentReadingBook(bookId: String) {
        val previous = _recentHiddenBookIds.value
        val targetBook = _books.value.firstOrNull { it.id == bookId }
        if (bookId in previous) {
            val next = previous - bookId
            _recentHiddenBookIds.value = next
            persistRecentHiddenBookIds(next)
        }
        if (targetBook != null) {
            clearLocalRecentRemovedTombstonesAsync(listOf(targetBook))
        }
    }

    /** 「全部清除」：清空未收藏的在线漫画记录，并把书架书在「最近阅读」里隐藏到当前时刻（不重置进度）。 */

    internal fun clearAllRecentReading() {
        val now = System.currentTimeMillis()
        val prevTransient = _recentTransientBooks.value
        _recentHiddenBeforeMillis.value = now
        persistRecentHiddenBeforeMillis(now)
        clearRecentTransientBooks(recordTombstones = false)
        recordLocalRecentRemovedTombstonesAsync(
            removedBooks = prevTransient,
            removedAtMillis = now,
            triggerSync = true,
        )
    }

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

    suspend fun upsertWebComicBook(
        details: com.squartor.reader.comic.VeneraComicDetails,
        initialChapterIndex: Int = 0,
        customShelfNames: Set<String>? = null,
        mergeWithExistingCustomShelves: Boolean = false,
        forceInitialChapter: Boolean = false,
    ): BookEntry = upsertWebComicBookImpl(details, initialChapterIndex, customShelfNames, mergeWithExistingCustomShelves, forceInitialChapter)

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

    fun registerImportedFont(
        font: ImportedFont,
        applyAsUiFont: Boolean = false,
        applyAsReaderFont: Boolean = false,
    ) = registerImportedFontImpl(
        font = font,
        applyAsUiFont = applyAsUiFont,
        applyAsReaderFont = applyAsReaderFont,
    )

    fun deleteFont(font: ImportedFont) = deleteFontImpl(font)

    fun updateCloudSyncSettings(settings: CloudSyncSettings) {
        val prev = _cloudSyncSettings.value
        val wasConfigured = prev.configured
        val providerSwitched = prev.provider != settings.provider
        val enabledBookFileSyncJustNow = !prev.syncBookFiles && settings.syncBookFiles
        _cloudSyncSettings.value = settings
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveCloudSyncSettings(settings)
        }
        if ((!wasConfigured || providerSwitched) &&
            settings.configured &&
            (providerSwitched || (settings.lastDownloadAtMillis == null && settings.lastUploadAtMillis == null))
        ) {
            syncBidirectional()
        } else if (enabledBookFileSyncJustNow && settings.configured) {
            triggerAutoUploadCloudBooksIfEligibleImpl()
        }
    }

    fun uploadBookFilesToCloud(bookIds: Set<String>) =
        uploadBookFilesToCloudImpl(bookIds = bookIds, respectWifiAndLimit = false, silent = false)

    fun uploadAllPendingCloudBookFiles() =
        uploadBookFilesToCloudImpl(bookIds = null, respectWifiAndLimit = false, silent = false)

    fun downloadCloudBookAndOpen(bookId: String, onReady: (BookEntry) -> Unit) =
        downloadCloudBookAndOpenImpl(bookId = bookId, onReady = onReady)

    fun downloadCloudBooks(bookIds: Set<String>) = downloadCloudBooksImpl(bookIds)

    fun evictLocalBookCopies(bookIds: Set<String>) = evictLocalBookCopiesImpl(bookIds)

    fun inspectCloudStorageUsage() = inspectCloudStorageUsageImpl()

    fun cleanCloudStorageOrphans() = cleanCloudStorageOrphansImpl()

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
            maxOf(
                nextLastReadAt ?: book.lastReadAtMillis ?: System.currentTimeMillis(),
                book.readingResetAtMillis ?: 0L,
            )
        } else {
            null
        }
        val effectiveProgress = if (alreadyFinished || nextFinishedAt != null) 1.0 else patch.progress
        val autoUnshelved = book.isShelved && patch.lastReadAtMillis != null
        return book.copy(
            chapters = updatedChapters,
            currentChapterIndex = patch.chapterIndex,
            currentPage = patch.page,
            pageCount = patch.pageCount,
            progress = effectiveProgress,
            lastReadAtMillis = nextLastReadAt,
            startedAtMillis = nextStartedAt,
            finishedAtMillis = nextFinishedAt,
            isShelved = if (autoUnshelved) false else book.isShelved,
            metaUpdatedAtMillis = if (autoUnshelved) nextLastReadAt else book.metaUpdatedAtMillis,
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

    internal fun scheduleActiveReadingDiskCheckpoint(immediate: Boolean = false) {
        // Non-starving background disk checkpoint during active reading / chapter turns / book close:
        // NEVER mutates `_books.value` (zero Home/Shelf recomposition or reorder), so continuous
        // reading flushes to disk every <= 2s and chapter changes / book exits flush immediately
        // so sudden SIGKILL / `adb install -r` won't lose progress.
        if (!immediate && activeProgressCheckpointJob?.isActive == true) return
        if (immediate) {
            activeProgressCheckpointJob?.cancel()
        }
        activeProgressCheckpointJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                val elapsedSinceLast = (android.os.SystemClock.elapsedRealtime() - lastProgressCheckpointElapsedMs)
                    .coerceAtLeast(0L)
                val waitMs = (2000L - elapsedSinceLast).coerceAtLeast(350L)
                delay(waitMs)
            }
            val snapshot = synchronized(patchLock) {
                if (pendingBookPatches.isEmpty()) return@synchronized null
                val current = _books.value
                current.map { b ->
                    val patch = pendingBookPatches[b.id]
                    if (patch != null) applyProgressPatch(b, patch) else b
                }
            } ?: return@launch
            val seq = booksDiskWriteSeq.incrementAndGet()
            synchronized(booksDiskWriteLock) {
                if (booksDiskWriteSeq.get() != seq) return@synchronized
                repository.saveBooksSync(snapshot)
                lastProgressCheckpointElapsedMs = android.os.SystemClock.elapsedRealtime()
            }
        }
    }

    internal fun persistBooksDebounced(
        booksSnapshot: List<BookEntry>,
        delayMs: Long = 450L,
    ) {
        activeProgressCheckpointJob?.cancel()
        pendingBooksToSave = booksSnapshot
        booksSaveJob?.cancel()
        val seq = booksDiskWriteSeq.incrementAndGet()
        booksSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            val snapshot = pendingBooksToSave ?: return@launch
            pendingBooksToSave = null
            synchronized(booksDiskWriteLock) {
                if (booksDiskWriteSeq.get() != seq) return@synchronized
                repository.saveBooksSync(snapshot)
                lastProgressCheckpointElapsedMs = android.os.SystemClock.elapsedRealtime()
            }
        }
    }

    internal fun persistBooksAsync(booksSnapshot: List<BookEntry>) {
        activeProgressCheckpointJob?.cancel()
        pendingBooksToSave = null
        booksSaveJob?.cancel()
        val seq = booksDiskWriteSeq.incrementAndGet()
        booksSaveJob = viewModelScope.launch(Dispatchers.IO) {
            synchronized(booksDiskWriteLock) {
                if (booksDiskWriteSeq.get() != seq) return@synchronized
                repository.saveBooksSync(booksSnapshot)
                lastProgressCheckpointElapsedMs = android.os.SystemClock.elapsedRealtime()
            }
        }
    }

    companion object {
        internal val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        internal val _relinkFolderRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val relinkFolderRequests: SharedFlow<Unit> = _relinkFolderRequests.asSharedFlow()

        internal val _autoReleaseAllFilesRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val autoReleaseAllFilesRequests: SharedFlow<Unit> = _autoReleaseAllFilesRequests.asSharedFlow()

        internal val _pickMovedBookFileRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val pickMovedBookFileRequests: SharedFlow<String> = _pickMovedBookFileRequests.asSharedFlow()

        internal val _locateMovedBookWithPermissionRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val locateMovedBookWithPermissionRequests: SharedFlow<String> =
            _locateMovedBookWithPermissionRequests.asSharedFlow()

        internal val _allFilesPermissionOnlyRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val allFilesPermissionOnlyRequests: SharedFlow<Unit> = _allFilesPermissionOnlyRequests.asSharedFlow()

        internal val _hasAllFilesAccessFlow = MutableStateFlow(false)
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

        fun filterVisibleRecentBooks(
            books: List<BookEntry>,
            hiddenBookIds: Set<String>,
            hiddenBeforeMillis: Long,
        ): List<BookEntry> {
            if (hiddenBookIds.isEmpty() && hiddenBeforeMillis <= 0L) return books
            return books.filter { book ->
                if (book.id in hiddenBookIds) return@filter false
                if (hiddenBeforeMillis > 0L) {
                    val ts = book.lastReadAtMillis ?: book.importedAtMillis
                    if (ts <= hiddenBeforeMillis) return@filter false
                }
                true
            }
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
    internal const val PREFS_NAME = "squartor_online_comic_history"
    internal val map = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    @Volatile
    internal var warmed = false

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
