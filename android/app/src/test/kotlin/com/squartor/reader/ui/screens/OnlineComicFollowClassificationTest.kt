package com.squartor.reader.ui.screens

import com.squartor.reader.comic.RemoteComicMeta
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineComicFollowClassificationTest {

    private fun makeWebComic(
        chapterCount: Int,
        currentChapterIndex: Int = 0,
        lastReadAtMillis: Long? = null,
        progress: Double = 0.0,
        finishedAtMillis: Long? = null,
    ): BookEntry = BookEntry(
        id = "webcomic_komiic_1001",
        title = "测试漫画",
        author = "作者",
        format = BookFormat.webComic,
        bookDir = "/tmp/book",
        sourcePath = "/tmp/book/comic.json",
        importedAtMillis = 1_700_000_000_000L,
        chapters = (1..chapterCount).map { i ->
            ReaderChapter(title = "第${i}话", href = "ep_$i", filePath = "")
        },
        currentChapterIndex = currentChapterIndex,
        progress = progress,
        lastReadAtMillis = lastReadAtMillis,
        finishedAtMillis = finishedAtMillis,
        remoteComicMeta = RemoteComicMeta(
            sourceKey = "komiic",
            sourceName = "Komiic",
            comicId = "1001",
            coverUrl = "",
        ),
    )

    @Test
    fun unreadShelfComicIsClassifiedAsNotStartedRatherThanCaughtUp() {
        val book = makeWebComic(chapterCount = 61)
        val record = OnlineComicUpdateRecord(
            bookId = book.id,
            newChapters = 0,
            remoteChapterCount = 61,
            latestChapterTitle = "61",
            checkedAtMillis = 1_700_000_010_000L,
        )

        val res = classifyComicFollowProgress(book, record)
        assertEquals(ComicFollowBucket.NotStarted, res.bucket)
        assertFalse(res.hasReadActivity)
        assertEquals(61, res.totalChapters)
        assertEquals(61, res.remainingChapters)
    }

    @Test
    fun partiallyReadComicIsClassifiedAsCatchingUpWithRemainingCount() {
        val book = makeWebComic(
            chapterCount = 61,
            currentChapterIndex = 11, // 12th chapter (1-based)
            lastReadAtMillis = 1_700_000_005_000L,
            progress = 0.20,
        )

        val res = classifyComicFollowProgress(book, record = null)
        assertEquals(ComicFollowBucket.CatchingUp, res.bucket)
        assertTrue(res.hasReadActivity)
        assertEquals(12, res.readChapterNumber)
        assertEquals(49, res.remainingChapters)
    }

    @Test
    fun comicReadToLatestChapterIsClassifiedAsCaughtUp() {
        val book = makeWebComic(
            chapterCount = 61,
            currentChapterIndex = 60,
            lastReadAtMillis = 1_700_000_005_000L,
            progress = 0.99,
        )
        val record = OnlineComicUpdateRecord(
            bookId = book.id,
            newChapters = 0,
            remoteChapterCount = 61,
            latestChapterTitle = "61",
            checkedAtMillis = 1_700_000_010_000L,
        )

        val res = classifyComicFollowProgress(book, record)
        assertEquals(ComicFollowBucket.CaughtUp, res.bucket)
        assertEquals(0, res.remainingChapters)
    }

    @Test
    fun remoteNewChapterMovesCaughtUpComicToHasUpdatesThenCatchingUpAfterSeen() {
        val book = makeWebComic(
            chapterCount = 61,
            currentChapterIndex = 60,
            lastReadAtMillis = 1_700_000_005_000L,
            progress = 1.0,
            finishedAtMillis = 1_700_000_005_000L,
        )
        val newUpdateRecord = OnlineComicUpdateRecord(
            bookId = book.id,
            newChapters = 2,
            remoteChapterCount = 63,
            latestChapterTitle = "63",
            checkedAtMillis = 1_700_000_020_000L,
        )
        val updatedRes = classifyComicFollowProgress(book, newUpdateRecord)
        assertEquals(ComicFollowBucket.HasUpdates, updatedRes.bucket)
        assertEquals(2, updatedRes.newChapters)

        // After opening Detail (synced badge cleared) before reading the 2 new chapters:
        val seenRecord = newUpdateRecord.copy(newChapters = 0, syncedChapterCount = 63)
        val afterSeenRes = classifyComicFollowProgress(book, seenRecord)
        assertEquals(ComicFollowBucket.CatchingUp, afterSeenRes.bucket)
        assertEquals(2, afterSeenRes.remainingChapters)
    }
}
