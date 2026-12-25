package com.squartor.reader.ui.state

import android.app.Application
import com.squartor.reader.data.BookRepository
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FinishedProgressPersistenceTest {

    private fun sampleBook(
        id: String = "book-finish-1",
        title: String = "魔女之旅 第一卷",
        chapterIndex: Int = 4,
        page: Int = 9,
        progress: Double = 1.0,
        lastReadAtMillis: Long? = 1_700_000_500_000L,
        finishedAtMillis: Long? = 1_700_000_500_000L,
    ): BookEntry = BookEntry(
        id = id,
        title = title,
        author = "白石定规",
        format = BookFormat.epub,
        bookDir = "/tmp/$id",
        sourcePath = "/tmp/$id.epub",
        importedAtMillis = 1_700_000_000_000L,
        chapters = (0 until 5).map { idx ->
            ReaderChapter(title = "第 ${idx + 1} 章", href = "ch$idx.xhtml", filePath = "/tmp/$id/ch$idx.xhtml")
        },
        currentChapterIndex = chapterIndex,
        currentPage = page,
        pageCount = 10,
        progress = progress,
        lastReadAtMillis = lastReadAtMillis,
        startedAtMillis = 1_700_000_100_000L,
        finishedAtMillis = finishedAtMillis,
    )

    private fun awaitLoaded(vm: AppViewModel) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (vm.loading.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
    }

    @Test
    fun finishedBook_staysFinishedWhenBrowsingEarlierChapterAndResetsOnlyOnRestartReading() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val initial = sampleBook(
            id = "book-finished-persist",
            chapterIndex = 4,
            page = 9,
            progress = 0.90,
            finishedAtMillis = null,
        )
        repo.saveBooksSync(listOf(initial))

        val vm = AppViewModel(app)
        try {
            awaitLoaded(vm)
            val book0 = vm.books.value.first { it.id == initial.id }
            assertFalse(book0.isFinished)

            // Reaching 100% locks finishedAtMillis and progress = 1.0
            val finishedBook = vm.applyProgressPatch(
                book0,
                PendingBookProgress(
                    chapterIndex = 4,
                    page = 9,
                    pageCount = 10,
                    progress = 1.0,
                    lastReadAtMillis = 1_700_000_900_000L,
                ),
            )
            assertTrue(finishedBook.isFinished)
            assertNotNull(finishedBook.finishedAtMillis)
            assertEquals(1.0, finishedBook.progress, 0.0001)

            // Casually flipping back to chapter 1 (progress = 0.25) MUST preserve finishedAtMillis & progress = 1.0
            val afterBrowsingBack = vm.applyProgressPatch(
                finishedBook,
                PendingBookProgress(
                    chapterIndex = 1,
                    page = 2,
                    pageCount = 10,
                    progress = 0.25,
                    lastReadAtMillis = 1_700_001_200_000L,
                ),
            )
            assertTrue(afterBrowsingBack.isFinished)
            assertEquals(finishedBook.finishedAtMillis, afterBrowsingBack.finishedAtMillis)
            assertEquals(1.0, afterBrowsingBack.progress, 0.0001)

            // Explicit restartReadingBook clears finishedAtMillis and resets position to chapter 0 page 0
            vm.updateBookProgress(initial.id, chapterIndex = 4, page = 9, pageCount = 10, progress = 1.0)
            vm.flushPendingBookProgress(initial.id)
            assertTrue(vm.books.value.first { it.id == initial.id }.isFinished)

            vm.restartReadingBook(initial.id)
            val restarted = vm.books.value.first { it.id == initial.id }
            assertFalse(restarted.isFinished)
            assertNull(restarted.finishedAtMillis)
            assertEquals(0.0, restarted.progress, 0.0001)
            assertEquals(0, restarted.currentChapterIndex)
            assertEquals(0, restarted.currentPage)
        } finally {
            vm.shutdownForTest()
        }
    }

    @Test
    fun annotationPreviewOpen_doesNotOverwriteProgressOrLastReadForFinishedOrInProgressBook() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val finishedBook = sampleBook(
            id = "book-preview-finished",
            chapterIndex = 4,
            page = 9,
            progress = 1.0,
            lastReadAtMillis = 1_700_000_500_000L,
            finishedAtMillis = 1_700_000_500_000L,
        )
        val inProgressBook = sampleBook(
            id = "book-preview-mid",
            title = "败北女角太多了！ 1",
            chapterIndex = 3,
            page = 6,
            progress = 0.72,
            lastReadAtMillis = 1_700_000_400_000L,
            finishedAtMillis = null,
        )
        repo.saveBooksSync(listOf(finishedBook, inProgressBook))

        val vm = AppViewModel(app)
        try {
            awaitLoaded(vm)

            // Preview-only open of finished book at chapter 1 (annotation jump)
            vm.openBook(finishedBook, previewOnly = true)
            vm.updateBookProgress(finishedBook.id, chapterIndex = 1, page = 3, pageCount = 10, progress = 0.26)
            vm.closeActiveBook(finishedBook.id)
            // Trailing progress callback emitted during Hero close animation must also be ignored
            vm.updateBookProgress(finishedBook.id, chapterIndex = 1, page = 4, pageCount = 10, progress = 0.28)
            vm.flushPendingBookProgress(finishedBook.id)

            val afterFinished = vm.books.value.first { it.id == finishedBook.id }
            assertTrue(afterFinished.isFinished)
            assertEquals(1.0, afterFinished.progress, 0.0001)
            assertEquals(4, afterFinished.currentChapterIndex)
            assertEquals(9, afterFinished.currentPage)
            assertEquals(finishedBook.lastReadAtMillis, afterFinished.lastReadAtMillis)
            assertEquals(finishedBook.finishedAtMillis, afterFinished.finishedAtMillis)

            // Preview-only open of in-progress book at earlier annotation (chapter 0)
            vm.openBook(inProgressBook, previewOnly = true)
            vm.updateBookProgress(inProgressBook.id, chapterIndex = 0, page = 1, pageCount = 10, progress = 0.04)
            vm.closeActiveBook(inProgressBook.id)
            vm.flushPendingBookProgress(inProgressBook.id)

            val afterMid = vm.books.value.first { it.id == inProgressBook.id }
            assertFalse(afterMid.isFinished)
            assertEquals(0.72, afterMid.progress, 0.0001)
            assertEquals(3, afterMid.currentChapterIndex)
            assertEquals(6, afterMid.currentPage)
            assertEquals(inProgressBook.lastReadAtMillis, afterMid.lastReadAtMillis)
        } finally {
            vm.shutdownForTest()
        }
    }

    @Test
    fun longBookNearEnd_capsDisplayAt99AndDoesNotMarkFinishedUntilFinalPage() {
        val chapters = List(702) { idx ->
            com.squartor.reader.model.ReaderChapter(
                title = "第 ${idx + 1} 章",
                href = "ch_$idx",
                filePath = "",
                cachedPageCount = 58,
            )
        }
        // Page 37/58 of Chapter 702/702 (0-based chapter 701, page 36) still has 21 pages left!
        val nearEndProgress = com.squartor.reader.model.computeWeightedReadingProgress(
            chapters = chapters,
            chapterCountFallback = chapters.size,
            chapterIndex = 701,
            page = 36,
            pageCount = 58,
        )
        assertTrue("Expected near-end progress < 1.0, was $nearEndProgress", nearEndProgress < com.squartor.reader.model.BOOK_FINISHED_PROGRESS_THRESHOLD)
        assertEquals(99, com.squartor.reader.model.formatReadingProgressPercent(nearEndProgress, isFinished = false))

        // Final page 58/58 (0-based page 57) reaches exact 1.0 and 100%
        val finalPageProgress = com.squartor.reader.model.computeWeightedReadingProgress(
            chapters = chapters,
            chapterCountFallback = chapters.size,
            chapterIndex = 701,
            page = 57,
            pageCount = 58,
        )
        assertEquals(1.0, finalPageProgress, 0.000001)
        assertEquals(100, com.squartor.reader.model.formatReadingProgressPercent(finalPageProgress, isFinished = false))
    }

    @Test
    fun sparseWebComicCachedPageCountAndMixedVolumes_computesAccurateTrackProgress() {
        // 35 serial episodes + 2 appended tankobon volumes, only episode 32 has cachedPageCount = 26
        val episodes = List(35) { idx ->
            com.squartor.reader.model.ReaderChapter(
                title = String.format("%02d", idx + 1),
                href = "ep_${idx + 1}",
                filePath = "",
                cachedPageCount = if (idx == 31) 26 else null,
            )
        }
        val volumes = listOf(
            com.squartor.reader.model.ReaderChapter(title = "第1卷", href = "vol_1", filePath = ""),
            com.squartor.reader.model.ReaderChapter(title = "第2卷", href = "vol_2", filePath = ""),
        )
        val mixed = episodes + volumes

        // Reading chapter 32 (index 31) page 4/26 must be ~89%, NOT distorted down to ~57%
        val ch32Prog = com.squartor.reader.model.computeWeightedReadingProgress(
            chapters = mixed,
            chapterCountFallback = mixed.size,
            chapterIndex = 31,
            page = 4,
            pageCount = 26,
            scopeByComicTrack = true,
        )
        val ch32Pct = com.squartor.reader.model.formatReadingProgressPercent(ch32Prog, isFinished = false)
        assertTrue("Expected ~89% at episode 32/35, got $ch32Pct% ($ch32Prog)", ch32Pct in 88..91)

        // Finishing the last serial episode 35 (index 34, final page) cleanly reaches 100% even with volumes appended
        val ch35EndProg = com.squartor.reader.model.computeWeightedReadingProgress(
            chapters = mixed,
            chapterCountFallback = mixed.size,
            chapterIndex = 34,
            page = 25,
            pageCount = 26,
            scopeByComicTrack = true,
        )
        assertEquals(1.0, ch35EndProg, 0.000001)

        // Adding a reprint volume (vol_3) does NOT un-finish a completed serial track; adding episode 36 DOES!
        val finishedBook = BookEntry(
            id = "comic_mixed_1",
            title = "Mixed Comic",
            author = "Author",
            format = BookFormat.webComic,
            bookDir = "",
            sourcePath = "sq-webcomic-book://src/1",
            importedAtMillis = 1L,
            chapters = mixed,
            currentChapterIndex = 34,
            currentPage = 25,
            pageCount = 26,
            progress = 1.0,
            finishedAtMillis = 999L,
        )
        val withExtraVol = mixed + com.squartor.reader.model.ReaderChapter(title = "第3卷", href = "vol_3", filePath = "")
        val (volFinishedAt, volProg) = finishedBook.reconcileOnlineChapterExpansion(
            newChapterCount = withExtraVol.size,
            nextChapterIndex = 34,
            newChapters = withExtraVol,
        )
        assertEquals(999L, volFinishedAt)
        assertEquals(1.0, volProg, 0.000001)

        val withNewEp = episodes + com.squartor.reader.model.ReaderChapter(title = "36", href = "ep_36", filePath = "") + volumes
        val (epFinishedAt, epProg) = finishedBook.reconcileOnlineChapterExpansion(
            newChapterCount = withNewEp.size,
            nextChapterIndex = 34,
            newChapters = withNewEp,
        )
        assertEquals(null, epFinishedAt)
        assertTrue("Expected rescaled progress ~97%, got $epProg", epProg in 0.95..0.985)
    }

    @Test
    fun shelvedFlag_roundTripsInBookEntryJsonAndRepositoryPersistence() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val defaultBook = sampleBook(id = "book-shelved-default")
        assertFalse(defaultBook.isShelved)

        val shelvedBook = defaultBook.copy(id = "book-shelved-true", isShelved = true)
        val decoded = BookEntry.fromJson(shelvedBook.toJson())
        assertTrue("isShelved=true must survive BookEntry JSON roundtrip", decoded.isShelved)
        assertFalse("isShelved=false must survive BookEntry JSON roundtrip", BookEntry.fromJson(defaultBook.toJson()).isShelved)

        repo.saveBooksSync(listOf(defaultBook, shelvedBook))
        val reloaded = repo.loadBooks()
        assertFalse(reloaded.first { it.id == defaultBook.id }.isShelved)
        assertTrue(reloaded.first { it.id == shelvedBook.id }.isShelved)
    }

    @Test
    fun batchMarkFinishedShelvedAndRestart_preservesUnreadHeroOrderAndAutoUnshelvesOnActiveRead() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val unreadImported = sampleBook(
            id = "book-batch-unread",
            title = "刚导入旧书",
            chapterIndex = 0,
            page = 0,
            progress = 0.0,
            lastReadAtMillis = null,
            finishedAtMillis = null,
        ).copy(startedAtMillis = null, isShelved = false)
        val shelvedMid = sampleBook(
            id = "book-batch-shelved-mid",
            title = "已搁置半读",
            chapterIndex = 2,
            page = 3,
            progress = 0.45,
            lastReadAtMillis = 1_700_000_200_000L,
            finishedAtMillis = null,
        ).copy(isShelved = true)
        val activeMid = sampleBook(
            id = "book-batch-active-mid",
            title = "当前在读",
            chapterIndex = 1,
            page = 4,
            progress = 0.30,
            lastReadAtMillis = 1_700_000_500_000L,
            finishedAtMillis = null,
        ).copy(isShelved = false)
        repo.saveBooksSync(listOf(unreadImported, shelvedMid, activeMid))

        val vm = AppViewModel(app)
        try {
            awaitLoaded(vm)

            // 1. Batch mark finished: both books become finished & unshelved; unread book keeps lastReadAtMillis=null
            vm.markBooksFinished(setOf(unreadImported.id, shelvedMid.id))
            val unreadDone = vm.books.value.first { it.id == unreadImported.id }
            val shelvedDone = vm.books.value.first { it.id == shelvedMid.id }
            assertTrue(unreadDone.isFinished)
            assertEquals(1.0, unreadDone.progress, 0.0001)
            assertNotNull(unreadDone.finishedAtMillis)
            assertFalse(unreadDone.isShelved)
            assertNull("Batch marking unread imported book finished must NOT invent lastReadAtMillis or hijack ReadingNow hero", unreadDone.lastReadAtMillis)

            assertTrue(shelvedDone.isFinished)
            assertEquals(1.0, shelvedDone.progress, 0.0001)
            assertFalse("Marking a shelved book finished clears isShelved", shelvedDone.isShelved)
            assertEquals(1_700_000_200_000L, shelvedDone.lastReadAtMillis)

            // 2. Shelve active book: keeps progress & lastReadAtMillis intact
            vm.setBooksShelved(setOf(activeMid.id), shelved = true)
            val nowShelved = vm.books.value.first { it.id == activeMid.id }
            assertTrue(nowShelved.isShelved)
            assertEquals(0.30, nowShelved.progress, 0.0001)
            assertEquals(1_700_000_500_000L, nowShelved.lastReadAtMillis)

            // 3. Patch without earned lastReadAtMillis keeps shelved state; earned read patch auto-unshelves!
            val afterPassivePatch = vm.applyProgressPatch(
                nowShelved,
                PendingBookProgress(
                    chapterIndex = 1,
                    page = 4,
                    pageCount = 10,
                    progress = 0.30,
                    lastReadAtMillis = null,
                ),
            )
            assertTrue("Passive layout patch without earned read must keep isShelved=true", afterPassivePatch.isShelved)

            val afterActiveRead = vm.applyProgressPatch(
                nowShelved,
                PendingBookProgress(
                    chapterIndex = 1,
                    page = 6,
                    pageCount = 10,
                    progress = 0.34,
                    lastReadAtMillis = 1_700_000_900_000L,
                ),
            )
            assertFalse("Active earned page turn must automatically unshelve the book", afterActiveRead.isShelved)
            assertEquals(1_700_000_900_000L, afterActiveRead.lastReadAtMillis)

            // 4. Batch restart reading clears finished state & resets to chapter 0 page 0
            vm.restartReadingBooks(setOf(unreadImported.id, shelvedMid.id))
            val unreadRestarted = vm.books.value.first { it.id == unreadImported.id }
            val shelvedRestarted = vm.books.value.first { it.id == shelvedMid.id }
            assertFalse(unreadRestarted.isFinished)
            assertNull(unreadRestarted.finishedAtMillis)
            assertEquals(0.0, unreadRestarted.progress, 0.0001)
            assertFalse(shelvedRestarted.isFinished)
            assertNull(shelvedRestarted.finishedAtMillis)
            assertEquals(0, shelvedRestarted.currentChapterIndex)
            assertEquals(0, shelvedRestarted.currentPage)
        } finally {
            vm.shutdownForTest()
        }
    }
}
