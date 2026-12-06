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
}
