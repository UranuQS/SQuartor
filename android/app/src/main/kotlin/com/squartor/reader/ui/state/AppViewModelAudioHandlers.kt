package com.squartor.reader.ui.state

import android.os.SystemClock
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.viewModelScope
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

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
    restartReadingBooksImpl(setOf(bookId))
}

internal fun AppViewModel.restartReadingBooksImpl(bookIds: Set<String>) {
    val cleanIds = bookIds.filterTo(LinkedHashSet()) { it.isNotBlank() }
    if (cleanIds.isEmpty()) return
    val nowMillis = System.currentTimeMillis()
    val activeId = _activeBookId.value
    if (activeId != null && activeId in cleanIds) {
        activeBookPreviewOnly = false
        activeBookLastReadEarned = true
    }
    if (lastClosedBookId != null && lastClosedBookId in cleanIds) {
        lastClosedBookWasPreviewOnly = false
    }
    synchronized(patchLock) {
        var removedAny = false
        for (id in cleanIds) {
            if (pendingBookPatches.remove(id) != null) removedAny = true
        }
        if (removedAny) syncPendingChapterOverlayLocked()
    }
    val current = _books.value
    var changed = false
    val updated = current.map { book ->
        if (book.id in cleanIds) {
            changed = true
            val isSingleRestart = cleanIds.size == 1
            val resetAtMillis = maxOf(
                nowMillis,
                (book.finishedAtMillis ?: 0L) + 1L,
                (book.lastReadAtMillis ?: 0L) + 1L,
                (book.readingResetAtMillis ?: 0L) + 1L,
            )
            book.copy(
                currentChapterIndex = 0,
                currentPage = 0,
                progress = 0.0,
                finishedAtMillis = null,
                readingResetAtMillis = resetAtMillis,
                lastReadAtMillis = if (isSingleRestart || book.id == activeId) resetAtMillis else null,
                startedAtMillis = if (isSingleRestart || book.id == activeId) (book.startedAtMillis ?: resetAtMillis) else book.startedAtMillis,
                isShelved = false,
                metaUpdatedAtMillis = resetAtMillis,
            )
        } else {
            book
        }
    }
    if (!changed) return
    _books.value = updated
    persistBooksDebounced(updated, delayMs = 200L)
    markLocalCloudStateDirty()
}

internal fun AppViewModel.markBookFinishedImpl(bookId: String) {
    if (bookId.isBlank()) return
    markBooksFinishedImpl(setOf(bookId))
}

internal fun AppViewModel.markBooksFinishedImpl(bookIds: Set<String>) {
    val cleanIds = bookIds.filterTo(LinkedHashSet()) { it.isNotBlank() }
    if (cleanIds.isEmpty()) return
    val nowMillis = System.currentTimeMillis()
    synchronized(patchLock) {
        var removedAny = false
        for (id in cleanIds) {
            if (pendingBookPatches.remove(id) != null) removedAny = true
        }
        if (removedAny) syncPendingChapterOverlayLocked()
    }
    val current = _books.value
    var changed = false
    val updated = current.map { book ->
        if (book.id in cleanIds) {
            changed = true
            val lastChapterIdx = (book.chapters.size - 1).coerceAtLeast(book.currentChapterIndex).coerceAtLeast(0)
            val lastPageIdx = (book.pageCount - 1).coerceAtLeast(book.currentPage).coerceAtLeast(0)
            // Keep existing `lastReadAtMillis` untouched on unread books so batch-marking imported library books
            // as finished updates completion counts without hijacking the Tab-0 "Continue Reading" hero card.
            val finishedAt = maxOf(
                book.finishedAtMillis ?: 0L,
                book.readingResetAtMillis ?: 0L,
                nowMillis,
            )
            book.copy(
                currentChapterIndex = lastChapterIdx,
                currentPage = lastPageIdx,
                progress = 1.0,
                finishedAtMillis = finishedAt,
                startedAtMillis = book.startedAtMillis ?: book.lastReadAtMillis,
                isShelved = false,
                metaUpdatedAtMillis = maxOf(nowMillis, finishedAt),
            )
        } else {
            book
        }
    }
    if (!changed) return
    _books.value = updated
    persistBooksDebounced(updated, delayMs = 200L)
    markLocalCloudStateDirty()
}

internal fun AppViewModel.setBooksShelvedImpl(bookIds: Set<String>, shelved: Boolean) {
    val cleanIds = bookIds.filterTo(LinkedHashSet()) { it.isNotBlank() }
    if (cleanIds.isEmpty()) return
    val nowMillis = System.currentTimeMillis()
    val current = _books.value
    var changed = false
    val updated = current.map { book ->
        if (book.id in cleanIds && book.isShelved != shelved) {
            changed = true
            book.copy(
                isShelved = shelved,
                metaUpdatedAtMillis = nowMillis,
            )
        } else {
            book
        }
    }
    if (!changed) return
    _books.value = updated
    persistBooksDebounced(updated, delayMs = 200L)
    markLocalCloudStateDirty()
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
        // Immediately persist pending progress to disk without mutating `_books.value` mid-Hero-close,
        // so even an instant process kill / `adb install -r` right after exiting preserves progress.
        scheduleActiveReadingDiskCheckpoint(immediate = true)
        scheduleDeferredBookPatchCommitImpl(minDelayMs = 0L, debounceDelayMs = 1200L)
    }
    if (earnedLastRead || hasUnsyncedCloudProgress) {
        hasUnsyncedCloudProgress = true
        scheduleSilentAutoCloudSyncImpl(delayMs = 1800L, minThrottleMs = 15_000L)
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

    val chapterChanged = latest.currentChapterIndex != safeChapterIndex
    if (positionChanged || earnedLastRead) {
        hasUnsyncedCloudProgress = true
    }
    if (isMajorTransition && !withinCloseCoalesceWindow) {
        progressCommitJob?.cancel()
        commitPendingBookPatches(bookId = null, immediateDiskWrite = chapterChanged)
    } else {
        if (isActiveOpen && positionChanged) {
            scheduleActiveReadingDiskCheckpoint(immediate = chapterChanged)
        }
        scheduleDeferredBookPatchCommitImpl(
            minDelayMs = if (isActiveOpen) 650L else 0L,
            debounceDelayMs = 1200L,
        )
    }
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

    if (hasUnsyncedCloudProgress) {
        scheduleSilentAutoCloudSyncImpl(delayMs = 250L, minThrottleMs = 20_000L)
    }
}

internal fun AppViewModel.updateTtsSettingsImpl(updated: TtsSettings) {
    _ttsSettings.value = updated
    audiobookManager.applySettings(updated)
    persistScope.launch {
        repository.saveTtsSettings(updated)
    }
    markLocalCloudStateDirty()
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
    var replacedBookmarks: List<BookBookmark> = emptyList()
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return@synchronized null
        val stored = currentBooks[index]
        val shouldReplace: (BookBookmark) -> Boolean = {
            it.id == bookmark.id ||
                (it.chapterIndex == bookmark.chapterIndex && it.page == bookmark.page) ||
                (bookmark.charOffset >= 0 && it.chapterIndex == bookmark.chapterIndex && it.charOffset == bookmark.charOffset)
        }
        replacedBookmarks = stored.bookmarks.filter { shouldReplace(it) && it.id != bookmark.id }
        val filtered = stored.bookmarks.filterNot(shouldReplace)
        val nextBookmarks = listOf(bookmark) + filtered
        val updatedBook = stored.copy(bookmarks = nextBookmarks)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    if (nextBooks != null) {
        persistBooksAsync(nextBooks)
        if (bookmark.id.isNotBlank()) clearLocalDeletedBookmarkTombstonesAsync(listOf(bookmark.id))
        if (replacedBookmarks.isNotEmpty()) {
            recordLocalDeletedBookmarkTombstonesAsync(replacedBookmarks, triggerSync = true)
        } else {
            markLocalCloudStateDirty()
        }
        return
    }
    val curTransient = _recentTransientBooks.value
    val tIdx = curTransient.indexOfFirst { it.id == bookId }
    if (tIdx >= 0) {
        val stored = curTransient[tIdx]
        val shouldReplace: (BookBookmark) -> Boolean = {
            it.id == bookmark.id ||
                (it.chapterIndex == bookmark.chapterIndex && it.page == bookmark.page) ||
                (bookmark.charOffset >= 0 && it.chapterIndex == bookmark.chapterIndex && it.charOffset == bookmark.charOffset)
        }
        val replaced = stored.bookmarks.filter { shouldReplace(it) && it.id != bookmark.id }
        val nextTransient = curTransient.toMutableList().apply {
            this[tIdx] = stored.copy(bookmarks = listOf(bookmark) + stored.bookmarks.filterNot(shouldReplace))
        }
        _recentTransientBooks.value = nextTransient
        persistRecentTransientBooks(nextTransient)
        if (bookmark.id.isNotBlank()) clearLocalDeletedBookmarkTombstonesAsync(listOf(bookmark.id))
        if (replaced.isNotEmpty()) {
            recordLocalDeletedBookmarkTombstonesAsync(replaced, triggerSync = true)
        } else {
            markLocalCloudStateDirty()
        }
    }
}

internal fun AppViewModel.renameBookmarkImpl(bookId: String, bookmarkId: String, customTitle: String?) {
    if (bookId.isBlank() || bookmarkId.isBlank()) return
    val normalizedTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
    val now = System.currentTimeMillis()
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return@synchronized null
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
        if (!changed) return@synchronized null
        val updatedBook = stored.copy(bookmarks = nextBookmarks, metaUpdatedAtMillis = now)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    if (nextBooks != null) {
        persistBooksAsync(nextBooks)
        markLocalCloudStateDirty()
        return
    }
    val curTransient = _recentTransientBooks.value
    val tIdx = curTransient.indexOfFirst { it.id == bookId }
    if (tIdx >= 0) {
        val stored = curTransient[tIdx]
        var changed = false
        val nextBookmarks = stored.bookmarks.map { bm ->
            if (bm.id == bookmarkId && bm.customTitle != normalizedTitle) {
                changed = true
                bm.copy(customTitle = normalizedTitle)
            } else {
                bm
            }
        }
        if (changed) {
            val nextTransient = curTransient.toMutableList().apply {
                this[tIdx] = stored.copy(bookmarks = nextBookmarks, metaUpdatedAtMillis = now)
            }
            _recentTransientBooks.value = nextTransient
            persistRecentTransientBooks(nextTransient)
            markLocalCloudStateDirty()
        }
    }
}

internal fun AppViewModel.removeBookmarkImpl(bookId: String, bookmarkId: String) {
    if (bookmarkId.isBlank()) return
    var removedBookmarks: List<BookBookmark> = emptyList()
    val nextBooks = synchronized(patchLock) {
        val currentBooks = consumePendingPatchesLocked(_books.value)
        val index = currentBooks.indexOfFirst { it.id == bookId }
        if (index < 0) return@synchronized null
        val stored = currentBooks[index]
        removedBookmarks = stored.bookmarks.filter { it.id == bookmarkId }
        if (removedBookmarks.isEmpty()) return@synchronized null
        val nextBookmarks = stored.bookmarks.filterNot { it.id == bookmarkId }
        val updatedBook = stored.copy(bookmarks = nextBookmarks)
        currentBooks.toMutableList().apply { this[index] = updatedBook }.also { _books.value = it }
    }
    if (nextBooks != null) {
        persistBooksAsync(nextBooks)
        recordLocalDeletedBookmarkTombstonesAsync(removedBookmarks, triggerSync = true)
        return
    }
    val curTransient = _recentTransientBooks.value
    val tIdx = curTransient.indexOfFirst { it.id == bookId }
    if (tIdx >= 0) {
        val stored = curTransient[tIdx]
        val removed = stored.bookmarks.filter { it.id == bookmarkId }
        if (removed.isNotEmpty()) {
            val nextTransient = curTransient.toMutableList().apply {
                this[tIdx] = stored.copy(bookmarks = stored.bookmarks.filterNot { it.id == bookmarkId })
            }
            _recentTransientBooks.value = nextTransient
            persistRecentTransientBooks(nextTransient)
            recordLocalDeletedBookmarkTombstonesAsync(removed, triggerSync = true)
        }
    }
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
            val importedRaw = repository.importFontFile(file)
            if (importedRaw == null) {
                _errorMessage.value = "不支持的字体文件格式（仅支持 TTF/OTF）"
                return@launch
            }
            val imported = importedRaw.copy(importedAtMillis = System.currentTimeMillis())
            val existing = _fonts.value.filterNot {
                it.path == imported.path || it.name.equals(imported.name, ignoreCase = true)
            }
            val nextFonts = existing + imported
            _fonts.value = nextFonts
            repository.saveFonts(nextFonts)
            repository.clearDeletedFontTombstones(listOf(imported))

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
            val syncSettings = _cloudSyncSettings.value
            if (syncSettings.configured) {
                val uploaded = runCatching {
                    com.squartor.reader.data.CloudAssetsSyncManager.uploadFontToCloud(
                        repo = repository,
                        font = imported,
                        backend = com.squartor.reader.data.CloudSyncBackendFactory.create(syncSettings),
                    )
                }.getOrNull()
                if (uploaded != null) {
                    val syncedFont = imported.copy(cloudKey = uploaded.cloudKey)
                    val updatedFonts = _fonts.value.map { cur ->
                        if (cur.path == imported.path) syncedFont else cur
                    }
                    _fonts.value = updatedFonts
                    repository.saveFonts(updatedFonts)
                    repository.clearDeletedFontTombstones(listOf(syncedFont))
                }
                markLocalCloudStateDirty()
            }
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

internal fun mergeActiveFontsIntoLibrary(
    loadedFonts: List<ImportedFont>,
    style: com.squartor.reader.model.ReadingStyle,
): List<ImportedFont> {
    val result = loadedFonts.toMutableList()
    fun ensureRegistered(path: String?, name: String?) {
        val cleanPath = path?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (result.any { it.path == cleanPath }) return
        val file = File(cleanPath)
        if (!file.exists()) return
        val resolvedName = name?.trim()?.takeIf { it.isNotEmpty() }
            ?: file.nameWithoutExtension.ifBlank { file.name }
        result += ImportedFont(name = resolvedName, path = cleanPath)
    }
    ensureRegistered(style.appFontPath, style.appFontName)
    ensureRegistered(style.fontPath, style.fontName)
    return result
}

internal fun AppViewModel.registerImportedFontImpl(
    font: ImportedFont,
    applyAsUiFont: Boolean,
    applyAsReaderFont: Boolean,
) {
    if (font.path.isBlank()) return
    val normalizedFont = if (font.importedAtMillis > 0L) {
        font
    } else {
        font.copy(importedAtMillis = System.currentTimeMillis())
    }
    val existing = _fonts.value.filterNot {
        it.path == normalizedFont.path || it.name.equals(normalizedFont.name, ignoreCase = true)
    }
    val replacedOld = _fonts.value.filter {
        it.path != normalizedFont.path && it.name.equals(normalizedFont.name, ignoreCase = true)
    }
    val nextFonts = existing + normalizedFont
    _fonts.value = nextFonts

    var nextStyle = _style.value
    var styleChanged = false
    if (applyAsUiFont) {
        nextStyle = nextStyle.copy(appFontName = normalizedFont.name, appFontPath = normalizedFont.path)
        styleChanged = true
    }
    if (applyAsReaderFont) {
        nextStyle = nextStyle.copy(fontName = normalizedFont.name, fontPath = normalizedFont.path)
        styleChanged = true
    }
    if (styleChanged) {
        val persistedStyle = buildPersistableStyle(nextStyle)
        pendingStyleToSave = null
        styleSaveJob?.cancel()
        _style.value = persistedStyle
        nextStyle = persistedStyle
    }

    viewModelScope.launch(Dispatchers.IO) {
        repository.saveFonts(nextFonts)
        repository.clearDeletedFontTombstones(listOf(normalizedFont))
        if (styleChanged) {
            repository.saveStyle(nextStyle)
        }
        replacedOld.forEach { oldFont ->
            com.squartor.reader.ui.theme.evictCachedUiFontFamily(oldFont.path)
            repository.deleteFontFile(oldFont)
        }
        _storageStats.value = repository.calculateStorageStats(_books.value)
        val syncSettings = _cloudSyncSettings.value
        if (syncSettings.configured) {
            val uploaded = runCatching {
                com.squartor.reader.data.CloudAssetsSyncManager.uploadFontToCloud(
                    repo = repository,
                    font = normalizedFont,
                    backend = com.squartor.reader.data.CloudSyncBackendFactory.create(syncSettings),
                )
            }.getOrNull()
            if (uploaded != null) {
                val syncedFont = normalizedFont.copy(cloudKey = uploaded.cloudKey)
                val updatedFonts = _fonts.value.map { cur ->
                    if (cur.path == normalizedFont.path) syncedFont else cur
                }
                _fonts.value = updatedFonts
                repository.saveFonts(updatedFonts)
                repository.clearDeletedFontTombstones(listOf(syncedFont))
            }
            markLocalCloudStateDirty()
        }
    }
}

internal fun AppViewModel.deleteFontImpl(font: ImportedFont) {
    com.squartor.reader.ui.theme.evictCachedUiFontFamily(font.path)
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
        repository.recordDeletedFontTombstones(listOf(font))
        if (styleChanged) {
            repository.saveStyle(currentStyle)
        }
        repository.deleteFontFile(font)
        _storageStats.value = repository.calculateStorageStats(_books.value)
        markLocalCloudStateDirty()
    }
}
