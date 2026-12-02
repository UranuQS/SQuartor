package com.squartor.reader.data

import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED
import com.squartor.reader.ui.screens.buildShelfBookBlocks
import com.squartor.reader.ui.state.resolveCohesiveFolderSeriesOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookDeduplicationTest {

    private fun sampleBook(
        id: String,
        title: String = "魔女之旅 第一卷",
        author: String = "白石定規",
        chapterCount: Int = 12,
        wordCount: Int? = 85000,
        fileSizeBytes: Long = 1_500_000L,
        sourcePath: String = "/storage/emulated/0/Books/majo1.epub",
        sourceUri: String? = null,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
    ): BookEntry = BookEntry(
        id = id,
        title = title,
        author = author,
        format = BookFormat.epub,
        bookDir = "/tmp/books/$id",
        sourcePath = sourcePath,
        importedAtMillis = 1_700_000_000_000L,
        chapters = List(chapterCount) { i -> ReaderChapter("Ch $i", "ch$i.xhtml", "sq://ch$i") },
        wordCount = wordCount,
        fileSizeBytes = fileSizeBytes,
        sourceUri = sourceUri,
        storageMode = storageMode,
    )

    @Test
    fun areDuplicateBooks_matchesWhenWordCountMutatedAfterOpening() {
        val openedExisting = sampleBook(
            id = "b1",
            wordCount = 91_234, // refined by cacheBookExtendedMeta after opening
            sourcePath = "/data/user/0/com.squartor.reader/files/books/b1/source.epub",
            fileSizeBytes = 1_842_110L,
        )
        val reimportedFromSameFolder = sampleBook(
            id = "b2",
            wordCount = 87_500, // initial import estimate
            sourcePath = "/data/user/0/com.squartor.reader/files/books/b2/source.epub",
            fileSizeBytes = 1_842_110L,
        )

        assertEquals(BookRepository.duplicateKey(openedExisting), BookRepository.duplicateKey(reimportedFromSameFolder))
        assertTrue(BookRepository.areDuplicateBooks(openedExisting, reimportedFromSameFolder))
    }

    @Test
    fun areDuplicateBooks_matchesSameSourceUriEvenIfTitleEdited() {
        val editedExisting = sampleBook(
            id = "b1",
            title = "魔女之旅 01（精校）",
            author = "白石定规",
            sourceUri = "content://com.android.externalstorage.documents/tree/primary%3ABooks/document/primary%3ABooks%2Fmajo1.epub",
        )
        val reimported = sampleBook(
            id = "b2",
            title = "魔女之旅 第一卷",
            author = "白石定規",
            sourceUri = "content://com.android.externalstorage.documents/tree/primary%3ABooks/document/primary%3ABooks%2Fmajo1.epub",
        )

        assertTrue(BookRepository.areDuplicateBooks(editedExisting, reimported))
    }

    @Test
    fun areDuplicateBooks_distinguishesGenuinelyDifferentVolumesOrSizes() {
        val vol1 = sampleBook(id = "v1", title = "魔女之旅 第一卷", fileSizeBytes = 1_800_000L)
        val vol2 = sampleBook(id = "v2", title = "魔女之旅 第二卷", fileSizeBytes = 1_900_000L)
        val differentEdition = sampleBook(id = "v1b", title = "魔女之旅 第一卷", fileSizeBytes = 2_400_000L)

        assertFalse(BookRepository.areDuplicateBooks(vol1, vol2))
        assertFalse(BookRepository.areDuplicateBooks(vol1, differentEdition))
    }

    @Test
    fun resolveCohesiveFolderSeriesOverride_rejectsTwoUnrelatedBooksFromNonGenericFolder() {
        val majo = sampleBook(id = "1", title = "魔女之旅 第一卷", author = "白石定規")
        val makeine = sampleBook(id = "2", title = "败北女角太多了！ 1", author = "雨森焚火")

        // Previously `topTitleCount * 2 >= books.size` (1 * 2 >= 2) falsely returned "SQuartor"!
        assertNull(resolveCohesiveFolderSeriesOverride(listOf(majo, makeine), "SQuartor"))

        val majo2 = sampleBook(id = "3", title = "魔女之旅 第二卷", author = "白石定規")
        assertEquals("魔女之旅", resolveCohesiveFolderSeriesOverride(listOf(majo, majo2), "魔女之旅 1-26"))
    }

    @Test
    fun buildShelfBookBlocks_reunitesOrphanedStrayFolderOverrideIntoNaturalSeriesWhileRespectingUngrouped() {
        val vol1Stray = sampleBook(id = "v1", title = "魔女之旅 第一卷").copy(seriesOverride = "SQuartor")
        val vol2 = sampleBook(id = "v2", title = "魔女之旅 第二卷")
        val vol3 = sampleBook(id = "v3", title = "魔女之旅 第三卷")
        val vol4ManualUngrouped = sampleBook(id = "v4", title = "魔女之旅 第四卷").copy(
            seriesOverride = SERIES_OVERRIDE_UNGROUPED,
        )

        val blocks = buildShelfBookBlocks(listOf(vol1Stray, vol2, vol3, vol4ManualUngrouped))
        val seriesBlock = blocks.firstOrNull { it.books.size > 1 }
        assertTrue(seriesBlock != null)
        assertEquals(3, seriesBlock!!.books.size)
        assertEquals(listOf("v1", "v2", "v3"), seriesBlock.books.map { it.id })
        // Explicitly ungrouped book must remain separate
        val singleBlock = blocks.firstOrNull { it.books.size == 1 }
        assertEquals("v4", singleBlock?.books?.first()?.id)
    }
}
