package com.squartor.reader.data

import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CbzStreamEngineTest {

    private fun createSampleCbz(file: File, includeComicInfo: Boolean = true) {
        // Minimal valid 1x1 PNG bytes for pure JVM unit test
        val png1x1 = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x02, 0x00, 0x00, 0x00, 0x90.toByte(), 0x77, 0x53, 0xDE.toByte(),
            0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41, 0x54,
            0x08, 0xD7.toByte(), 0x63, 0xF8.toByte(), 0xCF.toByte(), 0xC0.toByte(), 0x00, 0x00,
            0x03, 0x01, 0x01, 0x00, 0x18, 0xDD.toByte(), 0x8D.toByte(), 0xB0.toByte(),
            0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
            0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
        )
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            // Intentionally add out of order + macOS junk files to verify natural sort & filtering
            val entries = listOf(
                "__MACOSX/._page1.png" to byteArrayOf(1, 2, 3),
                "vol1/Thumbs.db" to byteArrayOf(4, 5, 6),
                "vol1/page10.png" to png1x1,
                "vol1/page2.png" to png1x1,
                "vol1/page1.png" to png1x1,
            )
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
            if (includeComicInfo) {
                zos.putNextEntry(ZipEntry("ComicInfo.xml"))
                zos.write(
                    """
                    <ComicInfo>
                      <Title>测试漫画 Vol.1</Title>
                      <Series>测试漫画</Series>
                      <Writer>SQuartor Studio</Writer>
                      <Publisher>Test Press</Publisher>
                      <Summary>一部用于测试 CBZ 引擎的示例漫画。</Summary>
                    </ComicInfo>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()
            }
        }
    }

    @Test
    fun naturalSortOrdersNumericPagesProperly() {
        val names = listOf("ch1/page10.jpg", "ch1/page2.jpg", "ch1/page1.jpg", "ch2/page1.jpg")
        val sorted = names.sortedWith(CbzStreamEngine::naturalComparePath)
        assertEquals(
            listOf("ch1/page1.jpg", "ch1/page2.jpg", "ch1/page10.jpg", "ch2/page1.jpg"),
            sorted,
        )
    }

    @Test
    fun imageEntryFilterExcludesMacOsxAndNonImages() {
        assertTrue(CbzStreamEngine.isImageEntryName("vol1/001.jpg"))
        assertTrue(CbzStreamEngine.isImageEntryName("002.WEBP"))
        assertFalse(CbzStreamEngine.isImageEntryName("__MACOSX/._001.jpg"))
        assertFalse(CbzStreamEngine.isImageEntryName(".DS_Store"))
        assertFalse(CbzStreamEngine.isImageEntryName("ComicInfo.xml"))
        assertFalse(CbzStreamEngine.isImageEntryName("vol1/"))
    }

    @Test
    fun importCbzParsesComicInfoAndIntegratesWithMangaDetector() {
        val tempDir = Files.createTempDirectory("cbz-test").toFile()
        try {
            val cbzFile = File(tempDir, "comic#special.cbz")
            createSampleCbz(cbzFile, includeComicInfo = true)
            val bookDir = File(tempDir, "book_cbz_1")

            val entry = CbzStreamEngine.importCbz(
                cbzFile = cbzFile,
                bookDir = bookDir,
                id = "cbz-1",
                storageMode = BookStorageMode.MANAGED_COPY,
            )

            assertEquals(BookFormat.cbz, entry.format)
            assertEquals("CBZ", entry.formatLabel)
            assertEquals("book.cbz", entry.format.managedFileName())
            assertEquals("测试漫画 Vol.1", entry.title)
            assertEquals("SQuartor Studio", entry.author)
            assertEquals("测试漫画", entry.seriesOverride)
            assertEquals(3, entry.chapters.size)
            assertEquals("vol1/page1.png", entry.chapters[0].href)
            assertEquals("vol1/page2.png", entry.chapters[1].href)
            assertEquals("vol1/page10.png", entry.chapters[2].href)
            assertNotNull(entry.coverPath)
            assertTrue(File(entry.coverPath!!).exists())

            // Must plug straight into the 144Hz Manga Engine!
            assertFalse(BookMangaDetector.isDefinitelyProseBook(entry))
            assertTrue(BookMangaDetector.isMangaBook(entry))
            assertTrue(BookMangaDetector.resolveRuntimeMangaMode(entry, emptyMap()))

            // Must decode chapter image blocks & bytes cleanly
            val blocks = CbzStreamEngine.readChapterBlocks(entry.chapters[1], entry.sourcePath, entry.bookDir)
            assertEquals(1, blocks.size)
            assertEquals("image", blocks[0].kind)
            val bytes = CbzStreamEngine.readCbzImageBytes(blocks[0].imageSrc!!)
            assertNotNull(bytes)
            assertTrue(bytes!!.isNotEmpty())

            // Verify file:// sourceUri under LINKED_URI resolves cleanly to local path
            val linkedDir = File(tempDir, "book_cbz_linked")
            val linkedEntry = CbzStreamEngine.importCbz(
                cbzFile = cbzFile,
                bookDir = linkedDir,
                id = "cbz-2",
                storageMode = BookStorageMode.LINKED_URI,
                sourceUri = cbzFile.toURI().toString(),
            )
            val linkedBlocks = CbzStreamEngine.readChapterBlocks(linkedEntry.chapters[0], linkedEntry.sourcePath, linkedEntry.bookDir)
            assertEquals(1, linkedBlocks.size)
            assertNotNull(CbzStreamEngine.readCbzImageBytes(linkedBlocks[0].imageSrc!!))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
