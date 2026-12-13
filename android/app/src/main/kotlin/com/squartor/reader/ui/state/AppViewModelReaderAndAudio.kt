package com.squartor.reader.ui.state

import android.os.SystemClock
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.viewModelScope
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingSessionSource
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ReadingTimerPolicy
import com.squartor.reader.model.ThemeColorSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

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
    val newOverride = BookReadingOverride.fromGlobal(currentGlobal)
    // Option A (Session Global Baseline Rollback): if the user adjusted layout settings (e.g.,
    // switched to Scroll mode) BEFORE toggling「独立版式」ON, snapshot those adjusted settings
    // into this book's override and restore ONLY the overridable layout fields of global default
    // back to the pre-session baseline so other books cleanly keep the global default!
    val restoredGlobal = restoreGlobalBaseline
        ?.let { baseline -> currentGlobal.applyOverride(BookReadingOverride.fromGlobal(baseline)) }
        ?.takeIf { it != currentGlobal }
    val paginationChangedOnGlobalRestore = restoredGlobal != null && stylePaginationDiffers(currentGlobal, restoredGlobal)

    var updatedShelfBooks: List<BookEntry>? = null
    var matchedTransient: BookEntry? = null
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index >= 0) {
            val stored = currentBooks[index]
            if (stored.readingOverride != null) return
            val updatedBook = stored.copy(readingOverride = newOverride)
            updatedShelfBooks = currentBooks.mapIndexed { i, book ->
                when {
                    i == index -> updatedBook
                    paginationChangedOnGlobalRestore && book.readingOverride == null ->
                        book.copy(chapters = book.chapters.map { ch -> ch.copy(cachedPageCount = null) })
                    else -> book
                }
            }.also { _books.value = it }
        } else {
            val transientStored = findTransientBookById(bookId) ?: return
            if (transientStored.readingOverride != null) return
            matchedTransient = transientStored.copy(readingOverride = newOverride)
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
    if (restoredGlobal != null) {
        _style.value = restoredGlobal
        pendingStyleToSave = restoredGlobal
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
            val prevOverride = stored.readingOverride
            val baseOverride = prevOverride ?: BookReadingOverride.fromGlobal(global)
            val nextOverride = transform(baseOverride)
            if (prevOverride == nextOverride) return
            val paginationChanged = stylePaginationDiffers(
                global.applyOverride(prevOverride),
                global.applyOverride(nextOverride),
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
            val prevOverride = stored.readingOverride
            val baseOverride = prevOverride ?: BookReadingOverride.fromGlobal(global)
            val nextOverride = transform(baseOverride)
            if (prevOverride == nextOverride) return
            val paginationChanged = stylePaginationDiffers(
                global.applyOverride(prevOverride),
                global.applyOverride(nextOverride),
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
            val paginationChanged = stylePaginationDiffers(global.applyOverride(prevOverride), global)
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
            val paginationChanged = stylePaginationDiffers(global.applyOverride(prevOverride), global)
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
    var updatedShelfBooks: List<BookEntry>? = null
    var updatedTransient: BookEntry? = null
    synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val storedShelf = currentBooks.firstOrNull { it.id == bookId }
        if (storedShelf != null) {
            val override = storedShelf.readingOverride ?: return
            targetOverride = override
            val nextGlobal = prevGlobal.applyOverride(override)
            val paginationChanged = stylePaginationDiffers(prevGlobal, nextGlobal)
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
            val nextGlobal = prevGlobal.applyOverride(override)
            val paginationChanged = stylePaginationDiffers(prevGlobal, nextGlobal)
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
    val nextGlobal = prevGlobal.applyOverride(override)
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
    pendingStyleToSave = null
    styleSaveJob?.cancel()
    // Persist immediately via non-blocking SharedPreferences.apply() so discrete toggles
    // (e.g. mangaEnhancePreset, brightnessMode) are never lost on rapid exit or WebDAV sync.
    repository.saveStyle(mergedStyle)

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

private fun AppViewModel.stageEarnedLastReadTimestamp(bookId: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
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

internal fun AppViewModel.openBookImpl(bookId: String, previewOnly: Boolean = false) {
    if (bookId.isBlank()) return
    val nowElapsed = SystemClock.elapsedRealtime()
    notifyReaderUserActivity(nowElapsed)
    lastUiInteractionElapsedMs = nowElapsed
    activeBookOpenedAtElapsedMs = nowElapsed
    activeBookPageTurnCount = 0
    activeBookLastReadEarned = false
    activeBookPreviewOnly = previewOnly
    if (lastClosedBookId == bookId) {
        lastClosedBookWasPreviewOnly = false
    }
    _activeBookId.value = bookId
    checkBookSourceOnOpenImpl(bookId)

    // 3-second misclick guard: do NOT overwrite lastReadAtMillis on open Frame 0.
    // Only mark lastReadAtMillis earned after >= 3,000ms dwell (or >= 1 real page turn).
    // Preview-only opens (e.g. clicking an annotation card) never mutate progress or lastReadAtMillis.
    misclickDwellCommitJob?.cancel()
    misclickDwellCommitJob = if (previewOnly) {
        null
    } else {
        viewModelScope.launch {
            delay(HeroMotionSpec.MISCLICK_DWELL_THRESHOLD_MS)
            if (_activeBookId.value == bookId && !activeBookPreviewOnly) {
                activeBookLastReadEarned = true
                if (stageEarnedLastReadTimestamp(bookId)) {
                    scheduleDeferredBookPatchCommitImpl(minDelayMs = 0L, debounceDelayMs = 1200L)
                }
            }
        }
    }
}

internal fun AppViewModel.restartReadingBookImpl(bookId: String) {
    if (bookId.isBlank()) return
    val nowMillis = System.currentTimeMillis()
    if (_activeBookId.value == bookId) {
        activeBookPreviewOnly = false
        activeBookLastReadEarned = true
    }
    if (lastClosedBookId == bookId) {
        lastClosedBookWasPreviewOnly = false
    }
    synchronized(patchLock) {
        pendingBookPatches.remove(bookId)
        syncPendingChapterOverlayLocked()
    }
    val current = _books.value
    var changed = false
    val updated = current.map { book ->
        if (book.id == bookId) {
            changed = true
            book.copy(
                currentChapterIndex = 0,
                currentPage = 0,
                progress = 0.0,
                finishedAtMillis = null,
                lastReadAtMillis = nowMillis,
                startedAtMillis = book.startedAtMillis ?: nowMillis,
            )
        } else {
            book
        }
    }
    if (!changed) return
    _books.value = updated
    persistBooksDebounced(updated, delayMs = 200L)
}

internal fun AppViewModel.markBookFinishedImpl(bookId: String) {
    if (bookId.isBlank()) return
    val nowMillis = System.currentTimeMillis()
    synchronized(patchLock) {
        pendingBookPatches.remove(bookId)
        syncPendingChapterOverlayLocked()
    }
    val current = _books.value
    var changed = false
    val updated = current.map { book ->
        if (book.id == bookId) {
            changed = true
            val lastChapterIdx = (book.chapters.size - 1).coerceAtLeast(book.currentChapterIndex).coerceAtLeast(0)
            val lastPageIdx = (book.pageCount - 1).coerceAtLeast(book.currentPage).coerceAtLeast(0)
            book.copy(
                currentChapterIndex = lastChapterIdx,
                currentPage = lastPageIdx,
                progress = 1.0,
                finishedAtMillis = book.finishedAtMillis ?: nowMillis,
                lastReadAtMillis = nowMillis,
                startedAtMillis = book.startedAtMillis ?: nowMillis,
            )
        } else {
            book
        }
    }
    if (!changed) return
    _books.value = updated
    persistBooksDebounced(updated, delayMs = 200L)
}

internal fun AppViewModel.closeActiveBookImpl(bookId: String?) {
    val nowElapsed = SystemClock.elapsedRealtime()
    val nowMillis = System.currentTimeMillis()
    flushActiveReadingSessionIfAnyImpl(
        endSession = true,
        synchronousDiskWrite = false,
        nowElapsedMs = nowElapsed,
        nowEpochMs = nowMillis,
    )
    misclickDwellCommitJob?.cancel()
    misclickDwellCommitJob = null
    val targetId = bookId ?: _activeBookId.value
    val wasPreviewOnly = activeBookPreviewOnly && (targetId == null || _activeBookId.value == targetId)
    lastClosedBookId = targetId
    lastClosedBookWasPreviewOnly = wasPreviewOnly
    lastBookCloseNanoMs = System.nanoTime() / 1_000_000L
    lastUiInteractionElapsedMs = nowElapsed
    val dwellMs = (nowElapsed - activeBookOpenedAtElapsedMs).coerceAtLeast(0L)
    val earnedLastRead = !wasPreviewOnly && (
        activeBookLastReadEarned ||
            HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs, activeBookPageTurnCount)
        )
    if (bookId == null || _activeBookId.value == bookId) {
        _activeBookId.value = null
        activeBookPreviewOnly = false
        if (targetId == null || _missingSourceBookId.value == targetId) {
            _missingSourceBookId.value = null
        }
    }
    if (wasPreviewOnly) return
    if (targetId != null) {
        if (earnedLastRead) {
            stageEarnedLastReadTimestamp(targetId, nowMillis)
        } else {
            // Accidental quick-tap (< 3s dwell & 0 page turns): preserve original lastReadAtMillis
            // so Shelf 9-grid and ReadingNow NEVER shuffle on misclicks!
            synchronized(patchLock) {
                val existing = pendingBookPatches[targetId]
                val stored = _books.value.firstOrNull { it.id == targetId }
                if (existing != null && stored != null) {
                    val hasRealProgressOrCache = existing.chapterIndex != stored.currentChapterIndex ||
                        existing.page != stored.currentPage ||
                        existing.pageCount != stored.pageCount ||
                        abs(existing.progress - stored.progress) >= 0.001 ||
                        existing.chapterPageCounts.isNotEmpty()
                    if (hasRealProgressOrCache) {
                        pendingBookPatches[targetId] = existing.copy(lastReadAtMillis = stored.lastReadAtMillis)
                    } else {
                        pendingBookPatches.remove(targetId)
                    }
                    syncPendingChapterOverlayLocked()
                }
            }
        }
    }
    val hasPending = synchronized(patchLock) {
        if (targetId != null) {
            pendingBookPatches.containsKey(targetId) || pendingTransientRecentBooks.containsKey(targetId)
        } else {
            pendingBookPatches.isNotEmpty() || pendingTransientRecentBooks.isNotEmpty()
        }
    }
    if (hasPending) {
        scheduleDeferredBookPatchCommitImpl(minDelayMs = 0L, debounceDelayMs = 1200L)
    }
}

internal fun AppViewModel.updateBookProgressImpl(
    bookId: String,
    chapterIndex: Int,
    page: Int,
    pageCount: Int,
    progress: Double,
) {
    val nowElapsed = SystemClock.elapsedRealtime()
    notifyReaderUserActivity(nowElapsed)
    val isActiveOpenNow = _activeBookId.value == bookId
    val isPreviewSession = (isActiveOpenNow && activeBookPreviewOnly) || (
        !isActiveOpenNow &&
            lastClosedBookWasPreviewOnly &&
            lastClosedBookId == bookId &&
            ((System.nanoTime() / 1_000_000L) - lastBookCloseNanoMs) in 0L..2500L
        )
    if (isPreviewSession) return
    val currentBooks = _books.value
    val stored = currentBooks.firstOrNull { it.id == bookId }
    if (stored == null) {
        // Ephemeral online comic not added to Shelf: track chapter/page progress lightly without inserting into Shelf!
        val transient = _transientOnlineBook.value?.takeIf { it.id == bookId }
            ?: _recentTransientBooks.value.firstOrNull { it.id == bookId }
            ?: return
        val safePgCount = pageCount.coerceAtLeast(1)
        val safeChIdx = if (transient.chapters.isEmpty()) 0 else chapterIndex.coerceIn(0, transient.chapters.size - 1)
        val safePg = page.coerceIn(0, safePgCount - 1)
        val resolvedProg = if (progress >= 0.0 && !progress.isNaN()) {
            progress.coerceIn(0.0, 1.0)
        } else {
            AppViewModel.computeReadingProgress(
                chapterCount = transient.chapters.size,
                chapterIndex = safeChIdx,
                page = safePg,
                pageCount = safePgCount,
                chapters = transient.chapters,
                scopeByComicTrack = transient.format == BookFormat.webComic,
            )
        }
        val dwellMs = if (isActiveOpenNow && activeBookOpenedAtElapsedMs > 0L) {
            (nowElapsed - activeBookOpenedAtElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        // Ignore initial <1000ms Scroll-mode image hydration / layout settle shifts so quick open+exit
        // NEVER counts as a real page turn or hijacks ReadingNow's center Hero Card!
        val movedPosition = safeChIdx != transient.currentChapterIndex || safePg != transient.currentPage
        if (isActiveOpenNow && movedPosition && dwellMs >= 1000L) {
            activeBookPageTurnCount += 1
        }
        val earnedNow = activeBookLastReadEarned ||
            (isActiveOpenNow && HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs, activeBookPageTurnCount))
        if (earnedNow && isActiveOpenNow) {
            activeBookLastReadEarned = true
        }
        val updatedTransient = transient.copy(
            currentChapterIndex = safeChIdx,
            currentPage = safePg,
            pageCount = safePgCount,
            progress = resolvedProg,
            lastReadAtMillis = if (earnedNow) System.currentTimeMillis() else transient.lastReadAtMillis,
        )
        _transientOnlineBook.value = updatedTransient
        synchronized(patchLock) { syncPendingChapterOverlayLocked() }
        val chapterChanged = safeChIdx != transient.currentChapterIndex
        if (earnedNow) {
            stageOrRecordRecentTransientBook(updatedTransient)
            transient.remoteComicMeta?.let { meta ->
                saveTransientComicProgress(meta.sourceKey, meta.comicId, safeChIdx, safePg)
            }
        } else if (chapterChanged) {
            // User explicitly jumped to another chapter inside Reader: persist chapter/page immediately
            // and refresh any existing Recent Reading entry in-place without reordering!
            transient.remoteComicMeta?.let { meta ->
                saveTransientComicProgress(meta.sourceKey, meta.comicId, safeChIdx, safePg)
            }
            val curRecent = _recentTransientBooks.value
            if (curRecent.any { it.id == updatedTransient.id }) {
                val refreshed = curRecent.map { existing ->
                    if (existing.id == updatedTransient.id) {
                        updatedTransient.copy(lastReadAtMillis = existing.lastReadAtMillis)
                    } else {
                        existing
                    }
                }
                _recentTransientBooks.value = refreshed
                persistRecentTransientBooks(refreshed)
            }
        }
        return
    }
    val existingPatch = synchronized(patchLock) { pendingBookPatches[bookId] }
    val latest = if (existingPatch != null) applyProgressPatch(stored, existingPatch) else stored

    val safePageCount = pageCount.coerceAtLeast(1)
    val safeChapterIndex = if (latest.chapters.isEmpty()) {
        0
    } else {
        chapterIndex.coerceIn(0, latest.chapters.size - 1)
    }
    val safePage = page.coerceIn(0, safePageCount - 1)

    val resolvedProgress = if (progress >= 0.0 && !progress.isNaN()) {
        progress.coerceIn(0.0, 1.0)
    } else {
        AppViewModel.computeReadingProgress(
            chapterCount = latest.chapters.size,
            chapterIndex = safeChapterIndex,
            page = safePage,
            pageCount = safePageCount,
            chapters = latest.chapters,
            scopeByComicTrack = latest.format == BookFormat.webComic,
        )
    }

    val cachedPageCountChanged = latest.chapters.isNotEmpty() &&
        latest.chapters[safeChapterIndex].cachedPageCount != safePageCount
    val progressChanged = abs(latest.progress - resolvedProgress) >= 0.001 ||
        (resolvedProgress >= 1.0 && latest.progress < 1.0)
    val positionChanged = latest.currentChapterIndex != safeChapterIndex || latest.currentPage != safePage
    val nowMillis = System.currentTimeMillis()
    val maxKnownLastRead = currentBooks.maxOfOrNull { it.lastReadAtMillis ?: 0L } ?: 0L
    val isCurrentlyTopRecent = latest.lastReadAtMillis != null && latest.lastReadAtMillis >= maxKnownLastRead
    val samePosition =
        !positionChanged &&
            latest.pageCount == safePageCount &&
            !progressChanged &&
            !cachedPageCountChanged
    val lastReadFresh = latest.lastReadAtMillis != null &&
        (nowMillis - latest.lastReadAtMillis) < 15_000L
    if (samePosition && lastReadFresh && isCurrentlyTopRecent) return

    val isActiveOpen = _activeBookId.value == bookId
    val dwellMs = (nowElapsed - activeBookOpenedAtElapsedMs).coerceAtLeast(0L)
    if (isActiveOpen && positionChanged && dwellMs >= 1000L) {
        activeBookPageTurnCount++
    }
    val earnedLastRead = if (isActiveOpen) {
        if (activeBookLastReadEarned || HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs, activeBookPageTurnCount)) {
            activeBookLastReadEarned = true
            true
        } else {
            false
        }
    } else {
        val withinCloseCoalesce = (lastClosedBookId == null || lastClosedBookId == bookId) &&
            ((System.nanoTime() / 1_000_000L) - lastBookCloseNanoMs) in 0L..2500L
        if (withinCloseCoalesce) {
            activeBookLastReadEarned || HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs, activeBookPageTurnCount)
        } else {
            true
        }
    }
    if (samePosition && !earnedLastRead) return

    val withinCloseCoalesceWindow = !isActiveOpen &&
        (lastClosedBookId == null || lastClosedBookId == bookId) &&
        ((System.nanoTime() / 1_000_000L) - lastBookCloseNanoMs) in 0L..2500L
    val isMajorTransition =
        !isActiveOpen && earnedLastRead && !deferredReorderBusy && (
            latest.currentChapterIndex != safeChapterIndex ||
                stored.lastReadAtMillis == null ||
                !isCurrentlyTopRecent
            )
    synchronized(patchLock) {
        val prev = pendingBookPatches[bookId]
        val prevCounts = prev?.chapterPageCounts ?: emptyMap()
        val nextCounts = if (cachedPageCountChanged) {
            prevCounts + (safeChapterIndex to safePageCount)
        } else {
            prevCounts
        }
        val effectiveLastReadAt = if (earnedLastRead) {
            maxOf(nowMillis, prev?.lastReadAtMillis ?: 0L)
        } else {
            prev?.lastReadAtMillis ?: stored.lastReadAtMillis
        }
        pendingBookPatches[bookId] = PendingBookProgress(
            chapterIndex = safeChapterIndex,
            page = safePage,
            pageCount = safePageCount,
            progress = resolvedProgress,
            lastReadAtMillis = effectiveLastReadAt,
            chapterPageCounts = nextCounts,
        )
        syncPendingChapterOverlayLocked()
    }

    if (isMajorTransition && !withinCloseCoalesceWindow) {
        progressCommitJob?.cancel()
        commitPendingBookPatches(bookId = null, immediateDiskWrite = false)
    } else {
        scheduleDeferredBookPatchCommitImpl(
            minDelayMs = if (isActiveOpen) 650L else 0L,
            debounceDelayMs = 1200L,
        )
    }
}

internal fun AppViewModel.cacheChapterPageCountImpl(
    bookId: String,
    chapterIndex: Int,
    pageCount: Int,
) {
    val currentBooks = _books.value
    val stored = currentBooks.firstOrNull { it.id == bookId } ?: return
    if (chapterIndex !in stored.chapters.indices) return
    val safePageCount = pageCount.coerceAtLeast(1)

    val changed = synchronized(patchLock) {
        val prev = pendingBookPatches[bookId]
        val latest = if (prev != null) applyProgressPatch(stored, prev) else stored
        if (latest.chapters[chapterIndex].cachedPageCount == safePageCount) {
            false
        } else {
            val baseCounts = prev?.chapterPageCounts ?: emptyMap()
            pendingBookPatches[bookId] = PendingBookProgress(
                chapterIndex = prev?.chapterIndex ?: stored.currentChapterIndex,
                page = prev?.page ?: stored.currentPage,
                pageCount = prev?.pageCount ?: stored.pageCount,
                progress = prev?.progress ?: stored.progress,
                lastReadAtMillis = prev?.lastReadAtMillis ?: stored.lastReadAtMillis,
                chapterPageCounts = baseCounts + (chapterIndex to safePageCount),
            )
            syncPendingChapterOverlayLocked()
            true
        }
    }
    if (!changed) return

    scheduleDeferredBookPatchCommitImpl(minDelayMs = 500L, debounceDelayMs = 1200L)
}

internal fun AppViewModel.flushPendingPersistenceImpl() {
    flushActiveReadingSessionIfAnyImpl(
        endSession = false,
        synchronousDiskWrite = true,
        nowElapsedMs = SystemClock.elapsedRealtime(),
        nowEpochMs = System.currentTimeMillis(),
    )
    val statsToCommit = synchronized(readingStatsLock) {
        if (pendingStatsDirty) {
            pendingStatsDirty = false
            _readingStats.value
        } else {
            null
        }
    }
    if (statsToCommit != null) {
        repository.saveReadingStats(statsToCommit, synchronous = true)
    }

    progressCommitJob?.cancel()
    commitPendingBookPatches(bookId = null, immediateDiskWrite = true)

    val styleSnapshot = pendingStyleToSave
    if (styleSnapshot != null) {
        pendingStyleToSave = null
        styleSaveJob?.cancel()
        persistScope.launch {
            repository.saveStyle(styleSnapshot)
        }
    }

    val booksSnapshot = pendingBooksToSave
    if (booksSnapshot != null) {
        pendingBooksToSave = null
        booksSaveJob?.cancel()
        persistScope.launch {
            repository.saveBooks(booksSnapshot)
        }
    }
}

internal fun AppViewModel.updateTtsSettingsImpl(updated: TtsSettings) {
    _ttsSettings.value = updated
    audiobookManager.applySettings(updated)
    persistScope.launch {
        repository.saveTtsSettings(updated)
    }
}

internal fun AppViewModel.startBookAudiobookAndOpenPlayerImpl(
    book: BookEntry,
    chapterIndex: Int,
    startCharOffset: Int,
    preloadedLogicalText: String?,
    autoPlay: Boolean,
    anchorBoundsInRoot: Rect?,
) {
    if (anchorBoundsInRoot != null) {
        _audiobookMorphAnchorRect.value = anchorBoundsInRoot
    }
    audiobookManager.startBook(
        book = book,
        chapterIndex = chapterIndex,
        startCharOffset = startCharOffset,
        preloadedLogicalText = preloadedLogicalText,
        autoPlay = autoPlay,
    )
    _audiobookPlayerExpanded.value = true
}

internal fun AppViewModel.openBookAudiobookPlayerImpl(
    book: BookEntry,
    chapterIndex: Int,
    startCharOffset: Int,
    preloadedLogicalText: String?,
    anchorBoundsInRoot: Rect?,
) {
    if (anchorBoundsInRoot != null) {
        _audiobookMorphAnchorRect.value = anchorBoundsInRoot
    }
    val cur = audiobookState.value
    if (cur.active && cur.book?.id == book.id) {
        _audiobookPlayerExpanded.value = true
        return
    }
    audiobookManager.startBook(
        book = book,
        chapterIndex = chapterIndex,
        startCharOffset = startCharOffset,
        preloadedLogicalText = preloadedLogicalText,
        autoPlay = false,
    )
    _audiobookPlayerExpanded.value = true
}

internal fun AppViewModel.prepareBookAudiobookInPlaceImpl(
    book: BookEntry,
    chapterIndex: Int,
    startCharOffset: Int,
    preloadedLogicalText: String?,
    autoPlay: Boolean,
) {
    val cur = audiobookState.value
    if (cur.active && cur.book?.id == book.id) {
        if (autoPlay && !cur.isPlaying) {
            audiobookManager.play()
        }
        return
    }
    audiobookManager.startBook(
        book = book,
        chapterIndex = chapterIndex,
        startCharOffset = startCharOffset,
        preloadedLogicalText = preloadedLogicalText,
        autoPlay = autoPlay,
    )
}

internal fun AppViewModel.openAudiobookPlayerImpl(anchorBoundsInRoot: Rect?) {
    if (anchorBoundsInRoot != null) {
        _audiobookMorphAnchorRect.value = anchorBoundsInRoot
    }
    if (audiobookState.value.active) {
        _audiobookPlayerExpanded.value = true
    }
}

internal fun AppViewModel.onAudiobookCollapseMorphFinishedImpl() {
    val cur = audiobookState.value
    // If user opened the listen page to inspect it without ever starting playback,
    // return cleanly to the idle chapter + 🎧 capsule once the collapse morph settles.
    if (!_audiobookPlayerExpanded.value && cur.active && !cur.isPlaying && !cur.hasStartedPlayback) {
        audiobookManager.stop()
    }
}

internal fun AppViewModel.setAudiobookSpeechRateImpl(rate: Float) {
    val clamped = rate.coerceIn(0.5f, 3.0f)
    audiobookManager.setSpeechRate(clamped)
    val next = _ttsSettings.value.copy(defaultSpeechRate = clamped)
    _ttsSettings.value = next
    persistScope.launch { repository.saveTtsSettings(next) }
}

internal fun AppViewModel.selectAudiobookVoiceImpl(voiceName: String?) {
    audiobookManager.selectVoice(voiceName)
    val next = _ttsSettings.value.copy(selectedVoiceName = voiceName)
    _ttsSettings.value = next
    persistScope.launch { repository.saveTtsSettings(next) }
}

internal fun AppViewModel.setAudiobookFollowHighlightImpl(enabled: Boolean) {
    audiobookManager.setFollowHighlight(enabled)
    val next = _ttsSettings.value.copy(followHighlight = enabled)
    _ttsSettings.value = next
    persistScope.launch { repository.saveTtsSettings(next) }
}

internal fun AppViewModel.cycleAudiobookSpeechRateImpl() {
    val presets = listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f)
    val cur = audiobookState.value.speechRate
    val next = presets.firstOrNull { it > cur + 0.05f } ?: presets.first()
    setAudiobookSpeechRate(next)
}

internal fun AppViewModel.addBookmarkImpl(bookId: String, bookmark: BookBookmark) {
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return
        val stored = currentBooks[index]
        val filtered = stored.bookmarks.filterNot {
            it.id == bookmark.id ||
                (it.chapterIndex == bookmark.chapterIndex && it.page == bookmark.page) ||
                (bookmark.charOffset >= 0 && it.chapterIndex == bookmark.chapterIndex && it.charOffset == bookmark.charOffset)
        }
        val nextBookmarks = listOf(bookmark) + filtered
        val updatedBook = stored.copy(bookmarks = nextBookmarks)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.renameBookmarkImpl(bookId: String, bookmarkId: String, customTitle: String?) {
    if (bookId.isBlank() || bookmarkId.isBlank()) return
    val normalizedTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return
        val stored = currentBooks[index]
        var changed = false
        val nextBookmarks = stored.bookmarks.map { bm ->
            if (bm.id == bookmarkId && bm.customTitle != normalizedTitle) {
                changed = true
                bm.copy(customTitle = normalizedTitle)
            } else {
                bm
            }
        }
        if (!changed) return
        val updatedBook = stored.copy(bookmarks = nextBookmarks)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.removeBookmarkImpl(bookId: String, bookmarkId: String) {
    if (bookmarkId.isBlank()) return
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return
        val stored = currentBooks[index]
        val nextBookmarks = stored.bookmarks.filterNot { it.id == bookmarkId }
        if (nextBookmarks.size == stored.bookmarks.size) return
        val updatedBook = stored.copy(bookmarks = nextBookmarks)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    persistBooksAsync(nextBooks)
}

internal fun AppViewModel.loadBookAnnotationsImpl(bookId: String): List<ReaderAnnotation> {
    if (bookId.isBlank()) return emptyList()
    synchronized(annotationsLock) {
        annotationsByBook[bookId]?.let { return it }
        val bookDirHint = _books.value.firstOrNull { it.id == bookId }?.bookDir.orEmpty()
        return repository.loadBookAnnotations(bookId, bookDirHint).also {
            annotationsByBook[bookId] = it
        }
    }
}

internal fun AppViewModel.upsertBookAnnotationImpl(annotation: ReaderAnnotation) {
    if (annotation.bookId.isBlank() || annotation.id.isBlank()) return
    val bookDirHint = _books.value.firstOrNull { it.id == annotation.bookId }?.bookDir.orEmpty()
    val updated = synchronized(annotationsLock) {
        val existing = annotationsByBook[annotation.bookId]
            ?: repository.loadBookAnnotations(annotation.bookId, bookDirHint)
        val next = (existing.filterNot { it.id == annotation.id } + annotation)
            .sortedWith(compareBy<ReaderAnnotation>({ it.chapterIndex }, { it.startCharOffset }, { it.createdAtMillis }))
        annotationsByBook[annotation.bookId] = next
        next
    }
    persistScope.launch {
        repository.saveBookAnnotations(annotation.bookId, updated, bookDirHint)
    }
}

internal fun AppViewModel.deleteBookAnnotationImpl(bookId: String, annotationId: String) {
    if (bookId.isBlank() || annotationId.isBlank()) return
    val bookDirHint = _books.value.firstOrNull { it.id == bookId }?.bookDir.orEmpty()
    val updated = synchronized(annotationsLock) {
        val existing = annotationsByBook[bookId]
            ?: repository.loadBookAnnotations(bookId, bookDirHint)
        val next = existing.filterNot { it.id == annotationId }
        if (next.size == existing.size) return
        annotationsByBook[bookId] = next
        next
    }
    persistScope.launch {
        repository.saveBookAnnotations(bookId, updated, bookDirHint)
    }
}

internal fun AppViewModel.loadCharacterNotesImpl(bookId: String): List<CharacterNote> {
    if (bookId.isBlank()) return emptyList()
    synchronized(annotationsLock) {
        characterNotesByBook[bookId]?.let { return it }
        val bookDirHint = _books.value.firstOrNull { it.id == bookId }?.bookDir.orEmpty()
        return repository.loadCharacterNotes(bookId, bookDirHint).also {
            characterNotesByBook[bookId] = it
        }
    }
}

internal fun AppViewModel.upsertCharacterNoteImpl(note: CharacterNote) {
    if (note.bookId.isBlank() || note.id.isBlank() || note.name.isBlank()) return
    val bookDirHint = _books.value.firstOrNull { it.id == note.bookId }?.bookDir.orEmpty()
    val updated = synchronized(annotationsLock) {
        val existing = characterNotesByBook[note.bookId]
            ?: repository.loadCharacterNotes(note.bookId, bookDirHint)
        val next = (existing.filterNot { it.id == note.id } + note)
            .sortedBy { it.createdAtMillis }
        characterNotesByBook[note.bookId] = next
        next
    }
    persistScope.launch {
        repository.saveCharacterNotes(note.bookId, updated, bookDirHint)
    }
}

internal fun AppViewModel.deleteCharacterNoteImpl(bookId: String, noteId: String) {
    if (bookId.isBlank() || noteId.isBlank()) return
    val bookDirHint = _books.value.firstOrNull { it.id == bookId }?.bookDir.orEmpty()
    val updated = synchronized(annotationsLock) {
        val existing = characterNotesByBook[bookId]
            ?: repository.loadCharacterNotes(bookId, bookDirHint)
        val next = existing.filterNot { it.id == noteId }
        if (next.size == existing.size) return
        characterNotesByBook[bookId] = next
        next
    }
    persistScope.launch {
        repository.saveCharacterNotes(bookId, updated, bookDirHint)
    }
}

internal fun AppViewModel.loadColorSemanticsImpl(): Map<Int, String> {
    synchronized(annotationsLock) {
        colorSemanticsCache?.let { return it }
        return repository.loadColorSemantics().also {
            colorSemanticsCache = it
        }
    }
}

internal fun AppViewModel.updateColorSemanticImpl(colorArgb: Int, label: String) {
    val clean = label.trim()
    if (clean.isEmpty()) return
    val updated = synchronized(annotationsLock) {
        val current = colorSemanticsCache ?: repository.loadColorSemantics()
        val next = LinkedHashMap(current).apply { this[colorArgb] = clean }
        colorSemanticsCache = next
        next
    }
    persistScope.launch {
        repository.saveColorSemantics(updated)
    }
}

internal fun AppViewModel.exportBookAnnotationsMarkdownImpl(bookId: String): String {
    val book = _books.value.firstOrNull { it.id == bookId } ?: BookEntry(
        id = bookId,
        title = "未命名书籍",
        author = "",
        format = BookFormat.txt,
        bookDir = "",
        sourcePath = "",
        importedAtMillis = System.currentTimeMillis(),
        chapters = emptyList(),
    )
    val annotations = loadBookAnnotations(bookId)
    val semantics = loadColorSemantics()
    val characters = loadCharacterNotes(bookId)
    return repository.exportBookAnnotationsMarkdown(
        book = book,
        annotations = annotations,
        colorSemantics = semantics,
        characterNotes = characters,
    )
}

internal fun AppViewModel.importFontFileImpl(file: File) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val imported = repository.importFontFile(file)
            if (imported == null) {
                _errorMessage.value = "不支持的字体文件格式（仅支持 TTF/OTF）"
                return@launch
            }
            val existing = _fonts.value.filterNot {
                it.path == imported.path || it.name.equals(imported.name, ignoreCase = true)
            }
            val nextFonts = existing + imported
            _fonts.value = nextFonts
            repository.saveFonts(nextFonts)

            val nextStyle = buildPersistableStyle(
                _style.value.copy(
                    fontName = imported.name,
                    fontPath = imported.path,
                ),
            )
            pendingStyleToSave = null
            styleSaveJob?.cancel()
            _style.value = nextStyle
            repository.saveStyle(nextStyle)
            _errorMessage.value = null
        } catch (t: Throwable) {
            _errorMessage.value = "导入字体失败：${t.message ?: "未知错误"}"
        } finally {
            if (repository.isTransientPickerCacheFile(file)) {
                runCatching {
                    file.delete()
                    file.parentFile?.takeIf { it.isDirectory && it.listFiles()?.isEmpty() == true }?.delete()
                }
            }
            _storageStats.value = repository.calculateStorageStats(_books.value)
        }
    }
}

internal fun AppViewModel.deleteFontImpl(font: ImportedFont) {
    val nextFonts = _fonts.value.filterNot { it.path == font.path && it.name == font.name }
    _fonts.value = nextFonts

    var currentStyle = _style.value
    var styleChanged = false
    if (currentStyle.fontPath == font.path || currentStyle.fontName == font.name) {
        currentStyle = currentStyle.copy(fontName = null, fontPath = null)
        styleChanged = true
    }
    if (currentStyle.appFontPath == font.path || currentStyle.appFontName == font.name) {
        currentStyle = currentStyle.copy(appFontName = null, appFontPath = null)
        styleChanged = true
    }
    if (styleChanged) {
        pendingStyleToSave = null
        styleSaveJob?.cancel()
        _style.value = currentStyle
    }

    viewModelScope.launch(Dispatchers.IO) {
        repository.saveFonts(nextFonts)
        if (styleChanged) {
            repository.saveStyle(currentStyle)
        }
        repository.deleteFontFile(font)
    }
}
