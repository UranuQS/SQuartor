package com.squartor.reader.ui.state

import android.os.SystemClock
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.viewModelScope
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingSessionSource
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ReadingTimerPolicy
import com.squartor.reader.model.ThemeColorSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Monotonic-clock (`elapsedRealtime`) reading session accumulator that tracks active reading spans
 * down to millisecond granularity so short 1~9s sessions, pause/background transitions, and book
 * switches are accurately flushed with zero double-counting or dropped seconds.
 */
internal class ActiveReadingSessionTracker(
    private val flushIntervalSec: Int = ReadingTimerPolicy.FLUSH_INTERVAL_SEC,
) {
    private val lock = Any()
    private var activeBookId: String? = null
    private var sliceStartEpochMs: Long = 0L
    private var lastTickElapsedMs: Long = 0L
    private var accumulatedActiveMs: Long = 0L

    fun beginOrResume(
        bookId: String,
        nowElapsedMs: Long,
        nowEpochMs: Long,
    ): ReadingSession? = synchronized(lock) {
        if (bookId.isBlank()) return@synchronized null
        val previous = if (activeBookId != null && activeBookId != bookId) {
            flushLocked(
                nowElapsedMs = nowElapsedMs,
                nowEpochMs = nowEpochMs,
                isUserActive = false,
                endSession = true,
            )
        } else {
            null
        }
        if (activeBookId != bookId) {
            activeBookId = bookId
            sliceStartEpochMs = nowEpochMs
            lastTickElapsedMs = nowElapsedMs
            accumulatedActiveMs = 0L
        } else {
            if (nowElapsedMs > lastTickElapsedMs) {
                lastTickElapsedMs = nowElapsedMs
            }
            if (accumulatedActiveMs == 0L) {
                sliceStartEpochMs = nowEpochMs
            }
        }
        previous
    }

    fun advance(
        nowElapsedMs: Long,
        nowEpochMs: Long,
        isUserActive: Boolean,
    ): ReadingSession? = synchronized(lock) {
        val bookId = activeBookId ?: return@synchronized null
        val rawDeltaMs = (nowElapsedMs - lastTickElapsedMs).coerceIn(0L, MAX_SINGLE_DELTA_MS)
        if (nowElapsedMs > lastTickElapsedMs) {
            lastTickElapsedMs = nowElapsedMs
        }
        if (!isUserActive) {
            return@synchronized emitWholeSecondsLocked(bookId, nowEpochMs, resetRemainder = true)
        }
        if (accumulatedActiveMs == 0L && rawDeltaMs > 0L) {
            sliceStartEpochMs = (nowEpochMs - rawDeltaMs).coerceAtLeast(1L)
        }
        accumulatedActiveMs += rawDeltaMs
        if (accumulatedActiveMs >= flushIntervalSec * 1000L) {
            emitWholeSecondsLocked(bookId, nowEpochMs, resetRemainder = false)
        } else {
            null
        }
    }

    fun flush(
        nowElapsedMs: Long,
        nowEpochMs: Long,
        isUserActive: Boolean,
        endSession: Boolean = false,
    ): ReadingSession? = synchronized(lock) {
        flushLocked(nowElapsedMs, nowEpochMs, isUserActive, endSession)
    }

    private fun flushLocked(
        nowElapsedMs: Long,
        nowEpochMs: Long,
        isUserActive: Boolean,
        endSession: Boolean,
    ): ReadingSession? {
        val bookId = activeBookId ?: return null
        val rawDeltaMs = (nowElapsedMs - lastTickElapsedMs).coerceIn(0L, MAX_SINGLE_DELTA_MS)
        if (nowElapsedMs > lastTickElapsedMs) {
            lastTickElapsedMs = nowElapsedMs
        }
        if (isUserActive && rawDeltaMs > 0L) {
            if (accumulatedActiveMs == 0L) {
                sliceStartEpochMs = (nowEpochMs - rawDeltaMs).coerceAtLeast(1L)
            }
            accumulatedActiveMs += rawDeltaMs
        }
        val emitted = emitWholeSecondsLocked(bookId, nowEpochMs, resetRemainder = endSession)
        if (endSession) {
            activeBookId = null
            accumulatedActiveMs = 0L
            sliceStartEpochMs = 0L
        }
        return emitted
    }

    private fun emitWholeSecondsLocked(
        bookId: String,
        nowEpochMs: Long,
        resetRemainder: Boolean,
    ): ReadingSession? {
        val wholeSec = (accumulatedActiveMs / 1000L).toInt()
        if (wholeSec <= 0) {
            if (resetRemainder) {
                accumulatedActiveMs = 0L
                sliceStartEpochMs = nowEpochMs
            }
            return null
        }
        val safeStart = sliceStartEpochMs.coerceAtLeast(1L)
        val safeEnd = maxOf(nowEpochMs, safeStart)
        accumulatedActiveMs = if (resetRemainder) 0L else (accumulatedActiveMs - wholeSec * 1000L)
        sliceStartEpochMs = if (accumulatedActiveMs > 0L) (nowEpochMs - accumulatedActiveMs).coerceAtLeast(1L) else nowEpochMs
        return ReadingSession(
            bookId = bookId,
            startEpochMs = safeStart,
            endEpochMs = safeEnd,
            durationSec = wholeSec,
            source = ReadingSessionSource.READ,
        )
    }

    companion object {
        private const val MAX_SINGLE_DELTA_MS = 10_000L
    }
}

internal fun AppViewModel.toggleDayNightImpl(isSystemDark: Boolean) {
    _temporaryAppearanceOverride.value = AppearanceOverride.none
    val current = _style.value
    val nextMode = current.nextCycleBrightnessMode(isSystemDark)
    updateStyle(current.copy(brightnessMode = nextMode))
}

internal fun AppViewModel.cycleQuickAppearanceOverrideImpl(currentlyDark: Boolean) {
    val currentOverride = _temporaryAppearanceOverride.value
    _temporaryAppearanceOverride.value = when {
        currentOverride == AppearanceOverride.none ->
            if (currentlyDark) AppearanceOverride.light else AppearanceOverride.dark
        (currentOverride == AppearanceOverride.light && !currentlyDark) ||
            (currentOverride == AppearanceOverride.dark && currentlyDark) ->
            AppearanceOverride.none
        else -> if (currentlyDark) AppearanceOverride.light else AppearanceOverride.dark
    }
}

internal fun AppViewModel.setThemeColorSourceImpl(source: ThemeColorSource) {
    val current = _style.value
    val nextStyle = when (source) {
        ThemeColorSource.bookCover -> current.copy(
            themeColorSource = ThemeColorSource.bookCover,
            ambientGlowSource = AmbientGlowSource.bookCover,
            appTheme = AppThemeId.wallpaper,
        )
        ThemeColorSource.wallpaper -> current.copy(
            themeColorSource = ThemeColorSource.wallpaper,
            ambientGlowSource = AmbientGlowSource.appTheme,
            appTheme = AppThemeId.wallpaper,
        )
        ThemeColorSource.custom -> {
            val fallbackArgb = current.customThemeColorValue
                ?: current.recentCustomColors.firstOrNull()
                ?: AppThemeId.wine.seedColor.toArgb()
            val nextRecent = (listOf(fallbackArgb) + current.recentCustomColors.filterNot { it == fallbackArgb }).take(6)
            current.copy(
                themeColorSource = ThemeColorSource.custom,
                ambientGlowSource = AmbientGlowSource.appTheme,
                customThemeColorValue = fallbackArgb,
                recentCustomColors = nextRecent,
            )
        }
    }
    updateStyle(nextStyle)
}

internal fun AppViewModel.setCustomThemeColorImpl(argb: Int) {
    val current = _style.value
    val nextRecent = (listOf(argb) + current.recentCustomColors.filterNot { it == argb }).take(6)
    updateStyle(
        current.copy(
            themeColorSource = ThemeColorSource.custom,
            customThemeColorValue = argb,
            recentCustomColors = nextRecent,
            ambientGlowSource = AmbientGlowSource.appTheme,
        ),
    )
}

private fun AppViewModel.findTransientBookById(bookId: String): BookEntry? =
    _transientOnlineBook.value?.takeIf { it.id == bookId }

        ?: _recentTransientBooks.value.firstOrNull { it.id == bookId }

        ?: synchronized(patchLock) { pendingTransientRecentBooks[bookId] }

private fun AppViewModel.applyTransientBookOverrideUpdate(
    bookId: String,
    updatedBook: BookEntry,
) {
    if (_transientOnlineBook.value?.id == bookId) {
        _transientOnlineBook.value = updatedBook
    }
    val curRecent = _recentTransientBooks.value
    val recentIdx = curRecent.indexOfFirst { it.id == bookId }
    val nextRecent = if (recentIdx >= 0) {
        curRecent.toMutableList().apply { this[recentIdx] = updatedBook }
    } else {
        (listOf(updatedBook) + curRecent).take(40)
    }
    _recentTransientBooks.value = nextRecent
    synchronized(patchLock) {
        if (pendingTransientRecentBooks.containsKey(bookId)) {
            pendingTransientRecentBooks[bookId] = updatedBook
        }
    }
    persistRecentTransientBooks(nextRecent)
}

internal fun AppViewModel.enableBookLayoutOverrideImpl(
    bookId: String,
    restoreGlobalBaseline: ReadingStyle? = null,
) {
    if (bookId.isBlank()) return
    val currentGlobal = _style.value
    var isMangaBook = false
    var restoredGlobal: ReadingStyle? = null
    var updatedShelfBooks: List<BookEntry>? = null
    var matchedTransient: BookEntry? = null
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        val targetBook = if (index >= 0) currentBooks[index] else findTransientBookById(bookId)
        if (targetBook == null || targetBook.readingOverride != null) return
        isMangaBook = targetBook.format == com.squartor.reader.model.BookFormat.pdf ||
            com.squartor.reader.data.BookMangaDetector.isMangaBook(targetBook)
        val newOverride = BookReadingOverride.fromGlobal(currentGlobal, isManga = isMangaBook)
        // Option A (Session Global Baseline Rollback): if the user adjusted layout settings (e.g.,
        // switched to Scroll mode) BEFORE toggling「独立版式」ON, snapshot those adjusted settings
        // into this book's override and restore ONLY the overridable layout fields of global default
        // back to the pre-session baseline so other books cleanly keep the global default!
        val restored = restoreGlobalBaseline
            ?.let { baseline ->
                currentGlobal
                    .applyOverride(BookReadingOverride.fromGlobal(baseline, isManga = false))
                    .copy(
                        mangaReadingFlow = baseline.mangaReadingFlow,
                        mangaReaderBackground = baseline.mangaReaderBackground,
                    )
            }
            ?.takeIf { it != currentGlobal }
        restoredGlobal = restored
        val paginationChangedOnGlobalRestore = restored != null &&
            stylePaginationDiffers(currentGlobal, restored)
        if (index >= 0) {
            val updatedBook = targetBook.copy(readingOverride = newOverride)
            updatedShelfBooks = currentBooks.mapIndexed { i, book ->
                when {
                    i == index -> updatedBook
                    paginationChangedOnGlobalRestore && book.readingOverride == null ->
                        book.copy(chapters = book.chapters.map { ch -> ch.copy(cachedPageCount = null) })
                    else -> book
                }
            }.also { _books.value = it }
        } else {
            matchedTransient = targetBook.copy(readingOverride = newOverride)
            if (paginationChangedOnGlobalRestore) {
                updatedShelfBooks = currentBooks.map { book ->
                    if (book.readingOverride == null) {
                        book.copy(chapters = book.chapters.map { ch -> ch.copy(cachedPageCount = null) })
                    } else {
                        book
                    }
                }.also { _books.value = it }
            }
        }
    }
    restoredGlobal?.let { nextRestored ->
        _style.value = nextRestored
        pendingStyleToSave = nextRestored
        styleSaveJob?.cancel()
        styleSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(150L)
            val snapshot = pendingStyleToSave ?: return@launch
            pendingStyleToSave = null
            repository.saveStyle(snapshot)
        }
    }
    matchedTransient?.let { applyTransientBookOverrideUpdate(bookId, it) }
    updatedShelfBooks?.let { persistBooksAsync(it) }
}

internal fun AppViewModel.updateBookLayoutOverrideImpl(
    bookId: String,
    transform: (BookReadingOverride) -> BookReadingOverride,
) {
    if (bookId.isBlank()) return
    val global = _style.value
    var updatedShelfBooks: List<BookEntry>? = null
    var updatedTransient: BookEntry? = null
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index >= 0) {
            val stored = currentBooks[index]
            val isManga = stored.format == com.squartor.reader.model.BookFormat.pdf ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(stored)
            val prevOverride = stored.readingOverride
            val baseOverride = prevOverride ?: BookReadingOverride.fromGlobal(global, isManga = isManga)
            val nextOverride = transform(baseOverride)
            if (prevOverride == nextOverride) return
            val paginationChanged = stylePaginationDiffers(
                global.effectiveStyleForMedia(isManga, prevOverride),
                global.effectiveStyleForMedia(isManga, nextOverride),
            )
            val nextChapters = if (paginationChanged) {
                stored.chapters.map { ch -> ch.copy(cachedPageCount = null) }
            } else {
                stored.chapters
            }
            val updatedBook = stored.copy(
                readingOverride = nextOverride,
                chapters = nextChapters,
            )
            updatedShelfBooks = currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
        } else {
            val stored = findTransientBookById(bookId) ?: return
            val isManga = stored.format == com.squartor.reader.model.BookFormat.pdf ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(stored)
            val prevOverride = stored.readingOverride
            val baseOverride = prevOverride ?: BookReadingOverride.fromGlobal(global, isManga = isManga)
            val nextOverride = transform(baseOverride)
            if (prevOverride == nextOverride) return
            val paginationChanged = stylePaginationDiffers(
                global.effectiveStyleForMedia(isManga, prevOverride),
                global.effectiveStyleForMedia(isManga, nextOverride),
            )
            val nextChapters = if (paginationChanged) {
                stored.chapters.map { ch -> ch.copy(cachedPageCount = null) }
            } else {
                stored.chapters
            }
            updatedTransient = stored.copy(
                readingOverride = nextOverride,
                chapters = nextChapters,
            )
        }
    }
    updatedTransient?.let { applyTransientBookOverrideUpdate(bookId, it) }
    updatedShelfBooks?.let { persistBooksDebounced(it, delayMs = 200L) }
}

internal fun AppViewModel.resetBookLayoutOverrideToGlobalImpl(bookId: String) {
    if (bookId.isBlank()) return
    val global = _style.value
    var updatedShelfBooks: List<BookEntry>? = null
    var updatedTransient: BookEntry? = null
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index >= 0) {
            val stored = currentBooks[index]
            val prevOverride = stored.readingOverride ?: return
            val isManga = stored.format == com.squartor.reader.model.BookFormat.pdf ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(stored)
            val paginationChanged = stylePaginationDiffers(
                global.effectiveStyleForMedia(isManga, prevOverride),
                global.effectiveStyleForMedia(isManga, null),
            )
            val nextChapters = if (paginationChanged) {
                stored.chapters.map { ch -> ch.copy(cachedPageCount = null) }
            } else {
                stored.chapters
            }
            val updatedBook = stored.copy(
                readingOverride = null,
                chapters = nextChapters,
            )
            updatedShelfBooks = currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
        } else {
            val stored = findTransientBookById(bookId) ?: return
            val prevOverride = stored.readingOverride ?: return
            val isManga = stored.format == com.squartor.reader.model.BookFormat.pdf ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(stored)
            val paginationChanged = stylePaginationDiffers(
                global.effectiveStyleForMedia(isManga, prevOverride),
                global.effectiveStyleForMedia(isManga, null),
            )
            val nextChapters = if (paginationChanged) {
                stored.chapters.map { ch -> ch.copy(cachedPageCount = null) }
            } else {
                stored.chapters
            }
            updatedTransient = stored.copy(
                readingOverride = null,
                chapters = nextChapters,
            )
        }
    }
    updatedTransient?.let { applyTransientBookOverrideUpdate(bookId, it) }
    updatedShelfBooks?.let { persistBooksAsync(it) }
}

internal fun AppViewModel.promoteBookLayoutOverrideToGlobalImpl(bookId: String) {
    if (bookId.isBlank()) return
    val prevGlobal = _style.value
    var targetOverride: BookReadingOverride? = null
    var targetIsManga = false
    var updatedShelfBooks: List<BookEntry>? = null
    var updatedTransient: BookEntry? = null
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val storedShelf = currentBooks.firstOrNull { it.id == bookId }
        if (storedShelf != null) {
            val override = storedShelf.readingOverride ?: return
            targetOverride = override
            targetIsManga = storedShelf.format == com.squartor.reader.model.BookFormat.pdf ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(storedShelf)
            val nextGlobal = prevGlobal.applyOverrideForMedia(override, isManga = targetIsManga)
            val paginationChanged = !targetIsManga && stylePaginationDiffers(prevGlobal, nextGlobal)
            updatedShelfBooks = currentBooks.map { book ->
                when {
                    book.id == bookId -> book.copy(readingOverride = null)
                    book.readingOverride == null && paginationChanged ->
                        book.copy(chapters = book.chapters.map { ch -> ch.copy(cachedPageCount = null) })
                    else -> book
                }
            }.also { _books.value = it }
        } else {
            val storedTransient = findTransientBookById(bookId) ?: return
            val override = storedTransient.readingOverride ?: return
            targetOverride = override
            targetIsManga = storedTransient.format == com.squartor.reader.model.BookFormat.pdf ||
                com.squartor.reader.data.BookMangaDetector.isMangaBook(storedTransient)
            val nextGlobal = prevGlobal.applyOverrideForMedia(override, isManga = targetIsManga)
            val paginationChanged = !targetIsManga && stylePaginationDiffers(prevGlobal, nextGlobal)
            updatedTransient = storedTransient.copy(readingOverride = null)
            if (paginationChanged) {
                updatedShelfBooks = currentBooks.map { book ->
                    if (book.readingOverride == null) {
                        book.copy(chapters = book.chapters.map { ch -> ch.copy(cachedPageCount = null) })
                    } else {
                        book
                    }
                }.also { _books.value = it }
            }
        }
    }
    val override = targetOverride ?: return
    val nextGlobal = prevGlobal.applyOverrideForMedia(override, isManga = targetIsManga)
    if (nextGlobal != prevGlobal) {
        _style.value = nextGlobal
        pendingStyleToSave = nextGlobal
        styleSaveJob?.cancel()
        styleSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(150L)
            val snapshot = pendingStyleToSave ?: return@launch
            pendingStyleToSave = null
            repository.saveStyle(snapshot)
        }
    }
    updatedTransient?.let { applyTransientBookOverrideUpdate(bookId, it) }
    updatedShelfBooks?.let { persistBooksAsync(it) }
}

internal fun stylePaginationDiffers(a: ReadingStyle, b: ReadingStyle): Boolean =
    a.fontSize != b.fontSize ||
        a.fontWeightValue != b.fontWeightValue ||
        a.lineHeight != b.lineHeight ||
        a.paragraphSpacing != b.paragraphSpacing ||
        a.letterSpacing != b.letterSpacing ||
        a.pageMargin != b.pageMargin ||
        a.verticalMargin != b.verticalMargin ||
        a.firstLineIndent != b.firstLineIndent ||
        a.fontPath != b.fontPath

internal fun AppViewModel.updateStyleImpl(newStyle: ReadingStyle) {
    val previous = _style.value
    if (previous == newStyle) return

    val paginationChanged = stylePaginationDiffers(previous, newStyle)

    if (newStyle.seriesDrawerGridMode != previous.seriesDrawerGridMode) {
        _seriesDrawerGridMode.value = newStyle.seriesDrawerGridMode
    }
    if (newStyle.statsGroupBySeries != previous.statsGroupBySeries) {
        _statsGroupBySeries.value = newStyle.statsGroupBySeries
    }
    val mergedStyle = buildPersistableStyle(newStyle)
    _style.value = mergedStyle
    pendingStyleToSave = mergedStyle
    styleSaveJob?.cancel()
    // Persist off the Main thread immediately via persistScope (pendingStyleToSave is already
    // flushed synchronously on onStop & WebDAV sync) so discrete Aa toggles never block 144Hz UI
    // frames on JSON serialization or SharedPreferences lock contention.
    styleSaveJob = persistScope.launch {
        val snapshot = pendingStyleToSave ?: mergedStyle
        if (pendingStyleToSave === snapshot) {
            pendingStyleToSave = null
        }
        repository.saveStyle(snapshot)
    }
    markLocalCloudStateDirty()

    if (paginationChanged && _books.value.isNotEmpty()) {
        val baseBooks = consumePendingPatchesInto(_books.value)
        val resetBooks = baseBooks.map { book ->
            if (book.readingOverride != null) {
                book
            } else {
                book.copy(
                    chapters = book.chapters.map { ch -> ch.copy(cachedPageCount = null) }
                )
            }
        }
        _books.value = resetBooks
        persistBooksDebounced(resetBooks)
    }
}

internal fun AppViewModel.recordReadingDurationImpl(
    bookId: String,
    seconds: Int,
    dateKey: String,
    synchronousDiskWrite: Boolean = false,
) {
    if (!_style.value.trackReadingStats) return
    if (seconds <= 0 || bookId.isBlank()) return
    val nextStats = synchronized(readingStatsLock) {
        val currentStats = _readingStats.value
        val bookMap = LinkedHashMap<String, Int>(currentStats[bookId] ?: emptyMap())
        bookMap[dateKey] = (bookMap[dateKey] ?: 0) + seconds

        val updated = LinkedHashMap<String, Map<String, Int>>(currentStats)
        updated[bookId] = bookMap
        _readingStats.value = updated
        _dailyReadingTotals.value = AppViewModel.computeDailyTotals(updated)
        pendingStatsDirty = true
        updated
    }

    if (synchronousDiskWrite) {
        repository.saveReadingStats(nextStats, synchronous = true)
        synchronized(readingStatsLock) {
            if (_readingStats.value === nextStats) {
                pendingStatsDirty = false
            }
        }
    } else {
        persistScope.launch {
            repository.saveReadingStats(nextStats, synchronous = false)
            synchronized(readingStatsLock) {
                if (_readingStats.value === nextStats) {
                    pendingStatsDirty = false
                }
            }
        }
    }
}

internal fun AppViewModel.recordReadingSessionSliceImpl(
    bookId: String,
    startEpochMs: Long,
    endEpochMs: Long,
    durationSec: Int,
    source: ReadingSessionSource,
    synchronousDiskWrite: Boolean = false,
) {
    if (!_style.value.trackReadingStats) return
    if (durationSec <= 0 || bookId.isBlank()) return
    val safeStart = startEpochMs.coerceAtLeast(1L)
    val safeEnd = maxOf(endEpochMs, safeStart)
    val session = ReadingSession(
        bookId = bookId,
        startEpochMs = safeStart,
        endEpochMs = safeEnd,
        durationSec = durationSec,
        source = source,
    )
    val dateKey = AppViewModel.formatDateKey(session.localDate())
    recordReadingDurationImpl(
        bookId = bookId,
        seconds = durationSec,
        dateKey = dateKey,
        synchronousDiskWrite = synchronousDiskWrite,
    )
    synchronized(readingStatsLock) {
        _readingSessions.value = _readingSessions.value + session
    }
    persistScope.launch {
        repository.appendReadingSession(session)
    }
}

internal fun AppViewModel.beginActiveReadingSessionImpl(
    bookId: String,
    nowElapsedMs: Long,
    nowEpochMs: Long,
) {
    if (!_style.value.trackReadingStats || bookId.isBlank()) return
    val previousSlice = activeReadingTracker.beginOrResume(
        bookId = bookId,
        nowElapsedMs = nowElapsedMs,
        nowEpochMs = nowEpochMs,
    )
    if (previousSlice != null) {
        recordReadingSessionSliceImpl(
            bookId = previousSlice.bookId,
            startEpochMs = previousSlice.startEpochMs,
            endEpochMs = previousSlice.endEpochMs,
            durationSec = previousSlice.durationSec,
            source = previousSlice.source,
            synchronousDiskWrite = false,
        )
    }
}

internal fun AppViewModel.tickActiveReadingSessionImpl(
    nowElapsedMs: Long,
    nowEpochMs: Long,
) {
    if (!_style.value.trackReadingStats) {
        flushActiveReadingSessionIfAnyImpl(
            endSession = true,
            synchronousDiskWrite = false,
            nowElapsedMs = nowElapsedMs,
            nowEpochMs = nowEpochMs,
        )
        return
    }
    val emitted = activeReadingTracker.advance(
        nowElapsedMs = nowElapsedMs,
        nowEpochMs = nowEpochMs,
        isUserActive = isReaderUserActive(nowElapsedMs),
    )
    if (emitted != null) {
        if (deferredReorderBusy) {
            // While actively reading inside an opaque Reader or mid-Hero/Series/Tab transition,
            // buffer 10s reading slices so root StateFlows (`_readingStats` / `_dailyReadingTotals`)
            // never churn every 10s; flushed atomically on idle settle or synchronously on `onPause`.
            synchronized(readingStatsLock) {
                pendingDeferredSessionSlices.add(emitted)
            }
        } else {
            recordReadingSessionSliceImpl(
                bookId = emitted.bookId,
                startEpochMs = emitted.startEpochMs,
                endEpochMs = emitted.endEpochMs,
                durationSec = emitted.durationSec,
                source = emitted.source,
                synchronousDiskWrite = false,
            )
        }
    }
}

internal fun AppViewModel.commitDeferredSessionSlicesImpl(
    synchronousDiskWrite: Boolean = false,
) {
    val drained = synchronized(readingStatsLock) {
        if (pendingDeferredSessionSlices.isEmpty()) {
            null
        } else {
            ArrayList(pendingDeferredSessionSlices).also { pendingDeferredSessionSlices.clear() }
        }
    } ?: return
    if (!_style.value.trackReadingStats) return
    val validSlices = drained.filter { it.durationSec > 0 && it.bookId.isNotBlank() }
    if (validSlices.isEmpty()) return
    // Coalesce all buffered reading slices (e.g. 18~60 slices after reading several minutes) into
    // ONE single atomic StateFlow update + ONE single disk save, avoiding N root recompositions!
    val nextStats = synchronized(readingStatsLock) {
        val currentStats = _readingStats.value
        val updated = LinkedHashMap<String, Map<String, Int>>(currentStats)
        val mutableBookMaps = HashMap<String, LinkedHashMap<String, Int>>()
        for (emitted in validSlices) {
            val dateKey = AppViewModel.formatDateKey(emitted.localDate())
            val bookMap = mutableBookMaps.getOrPut(emitted.bookId) {
                LinkedHashMap<String, Int>(updated[emitted.bookId] ?: emptyMap()).also {
                    updated[emitted.bookId] = it
                }
            }
            bookMap[dateKey] = (bookMap[dateKey] ?: 0) + emitted.durationSec
        }
        _readingStats.value = updated
        _dailyReadingTotals.value = AppViewModel.computeDailyTotals(updated)
        _readingSessions.value = _readingSessions.value + validSlices
        pendingStatsDirty = true
        updated
    }
    if (synchronousDiskWrite) {
        repository.saveReadingStats(nextStats, synchronous = true)
        synchronized(readingStatsLock) {
            if (_readingStats.value === nextStats) {
                pendingStatsDirty = false
            }
        }
        persistScope.launch {
            for (session in validSlices) {
                repository.appendReadingSession(session)
            }
        }
    } else {
        persistScope.launch {
            repository.saveReadingStats(nextStats, synchronous = false)
            synchronized(readingStatsLock) {
                if (_readingStats.value === nextStats) {
                    pendingStatsDirty = false
                }
            }
            for (session in validSlices) {
                repository.appendReadingSession(session)
            }
        }
    }
}

internal fun AppViewModel.flushActiveReadingSessionIfAnyImpl(
    endSession: Boolean,
    synchronousDiskWrite: Boolean,
    nowElapsedMs: Long,
    nowEpochMs: Long,
) {
    val emitted = activeReadingTracker.flush(
        nowElapsedMs = nowElapsedMs,
        nowEpochMs = nowEpochMs,
        isUserActive = isReaderUserActive(nowElapsedMs),
        endSession = endSession,
    )
    if (emitted != null && _style.value.trackReadingStats) {
        // When closing a book during an active Hero/Reader/Series/Tab transition, defer StateFlow
        // mutation until post-transition idle commit so Frame 0 of closing suffers zero root recomposition.
        if (endSession && !synchronousDiskWrite && (deferredReorderBusy || _activeBookId.value != null)) {
            synchronized(readingStatsLock) {
                pendingDeferredSessionSlices.add(emitted)
            }
        } else {
            recordReadingSessionSliceImpl(
                bookId = emitted.bookId,
                startEpochMs = emitted.startEpochMs,
                endEpochMs = emitted.endEpochMs,
                durationSec = emitted.durationSec,
                source = emitted.source,
                synchronousDiskWrite = synchronousDiskWrite,
            )
        }
    }
    if (synchronousDiskWrite) {
        commitDeferredSessionSlicesImpl(synchronousDiskWrite = true)
    }
}

internal fun AppViewModel.setHeroOrSeriesTransitionBusyImpl(busy: Boolean) {
    val wasBusy = deferredReorderBusy
    deferredReorderBusy = busy
    if (wasBusy && !busy) {
        lastUiInteractionElapsedMs = SystemClock.elapsedRealtime()
        val hasPending = synchronized(patchLock) {
            pendingBookPatches.isNotEmpty() || pendingTransientRecentBooks.isNotEmpty()
        } ||
            synchronized(readingStatsLock) { pendingDeferredSessionSlices.isNotEmpty() }
        if (hasPending) {
            scheduleDeferredBookPatchCommitImpl()
        }
    }
}

internal fun AppViewModel.notifyUserInteractionForDeferredReorderImpl(
    elapsedMs: Long = SystemClock.elapsedRealtime(),
) {
    lastUiInteractionElapsedMs = elapsedMs
}

internal fun AppViewModel.scheduleDeferredBookPatchCommitImpl(
    minDelayMs: Long = 0L,
    debounceDelayMs: Long = 1200L,
) {
    progressCommitJob?.cancel()
    progressCommitJob = viewModelScope.launch {
        if (minDelayMs > 0L) {
            delay(minDelayMs)
        }
        while (true) {
            val hasPending = synchronized(patchLock) {
                pendingBookPatches.isNotEmpty() || pendingTransientRecentBooks.isNotEmpty()
            } ||
                synchronized(readingStatsLock) { pendingDeferredSessionSlices.isNotEmpty() }
            if (!hasPending) return@launch
            if (deferredReorderBusy) {
                delay(80L)
                continue
            }
            val nowEl = SystemClock.elapsedRealtime()
            val sinceUi = (nowEl - lastUiInteractionElapsedMs).coerceAtLeast(0L)
            val remaining = HeroMotionSpec.DEFERRED_REORDER_IDLE_MS - sinceUi
            if (remaining > 0L) {
                delay(remaining)
                continue
            }
            break
        }
        commitPendingBookPatches(bookId = null, immediateDiskWrite = false, debounceDelayMs = debounceDelayMs)
    }
}

internal fun AppViewModel.stageEarnedLastReadTimestamp(bookId: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
    val shelfHit = synchronized(patchLock) {
        val existingPatch = pendingBookPatches[bookId]
        val target = _books.value.firstOrNull { it.id == bookId } ?: return@synchronized false
        pendingBookPatches[bookId] = PendingBookProgress(
            chapterIndex = existingPatch?.chapterIndex ?: target.currentChapterIndex,
            page = existingPatch?.page ?: target.currentPage,
            pageCount = existingPatch?.pageCount ?: target.pageCount,
            progress = existingPatch?.progress ?: target.progress,
            lastReadAtMillis = maxOf(nowMillis, existingPatch?.lastReadAtMillis ?: 0L),
            chapterPageCounts = existingPatch?.chapterPageCounts ?: emptyMap(),
        )
        syncPendingChapterOverlayLocked()
        true
    }
    if (shelfHit) {
        revealRecentReadingBook(bookId)
        return true
    }
    // Transient online comic earned >= 3s dwell or >= 1 real page turn: NOW record into Recent Reading!
    val transient = _transientOnlineBook.value?.takeIf { it.id == bookId }
        ?: _recentTransientBooks.value.firstOrNull { it.id == bookId }
        ?: return false
    val earned = transient.copy(
        lastReadAtMillis = maxOf(nowMillis, transient.lastReadAtMillis ?: 0L),
    )
    _transientOnlineBook.value = earned
    stageOrRecordRecentTransientBook(earned)
    earned.remoteComicMeta?.let { meta ->
        saveTransientComicProgress(meta.sourceKey, meta.comicId, earned.currentChapterIndex, earned.currentPage)
    }
    return false
}
