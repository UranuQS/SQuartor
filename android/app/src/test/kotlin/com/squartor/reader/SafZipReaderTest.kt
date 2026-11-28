package com.squartor.reader

import com.squartor.reader.data.BookSearchAndGalleryEngine
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.SafZipReader
import com.squartor.reader.model.BookStorageMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafZipReaderTest {

    @After
    fun tearDown() {
        SafZipReader.evictAll()
    }

    private fun writeStoredEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }.value
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            this.crc = crc
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun writeDeflatedEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name).apply {
            method = ZipEntry.DEFLATED
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun readStreamFully(stream: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        stream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                if (read > 0) out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }

    @Test
    fun readsStoredAndDeflatedEntriesAndHandlesMissingEntry() {
        val dir = Files.createTempDirectory("saf_zip_basic").toFile()
        try {
            val zipFile = File(dir, "sample.epub")
            val storedMime = "application/epub+zip".toByteArray(Charsets.UTF_8)
            val deflatedHtml = "<html><body><h1>第一章</h1><p>窗外飘起了细雪。</p></body></html>".toByteArray(Charsets.UTF_8)
            val emptyData = ByteArray(0)

            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.setComment("SQuartor EPUB test archive comment — 测试注释 12345")
                writeStoredEntry(zos, "mimetype", storedMime)
                writeDeflatedEntry(zos, "OEBPS/ch1.xhtml", deflatedHtml)
                writeStoredEntry(zos, "OEBPS/empty.txt", emptyData)
            }

            SafZipReader.open(zipFile).use { reader ->
                assertEquals(3, reader.entries.size)
                assertEquals(SafZipReader.METHOD_STORED, reader.getEntry("mimetype")?.method)
                assertEquals(SafZipReader.METHOD_DEFLATED, reader.getEntry("OEBPS/ch1.xhtml")?.method)

                assertArrayEquals(storedMime, reader.readEntryBytes("mimetype"))
                assertArrayEquals(deflatedHtml, reader.readEntryBytes("OEBPS/ch1.xhtml"))
                assertArrayEquals(emptyData, reader.readEntryBytes("OEBPS/empty.txt"))

                // Stream reading matches byte-for-byte
                assertArrayEquals(storedMime, readStreamFully(reader.openEntryStream("mimetype")!!))
                assertArrayEquals(deflatedHtml, readStreamFully(reader.openEntryStream("OEBPS/ch1.xhtml")!!))

                // Missing entries return null
                assertNull(reader.getEntry("OEBPS/does_not_exist.xhtml"))
                assertNull(reader.readEntryBytes("OEBPS/does_not_exist.xhtml"))
                assertNull(reader.openEntryStream("OEBPS/does_not_exist.xhtml"))
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun supportsUtf8ChineseFilenamesAndMultiEntryEpubStructure() {
        val dir = Files.createTempDirectory("saf_zip_utf8").toFile()
        try {
            val epubFile = File(dir, "中文轻小说.epub")
            val containerXml = """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/目录.opf"/></rootfiles></container>"""
                .toByteArray(Charsets.UTF_8)
            val opfXml = """<?xml version="1.0"?><package><metadata><dc:title>药师少女的独语</dc:title></metadata></package>"""
                .toByteArray(Charsets.UTF_8)
            val ch1 = "<p>序章：后宫的试毒少女。</p>".toByteArray(Charsets.UTF_8)
            val ch2 = "<p>第二章：花园里的白粉。</p>".toByteArray(Charsets.UTF_8)
            val fakeImg = ByteArray(1024) { idx -> ((idx * 31) and 0xFF).toByte() }

            ZipOutputStream(epubFile.outputStream()).use { zos ->
                writeStoredEntry(zos, "mimetype", "application/epub+zip".toByteArray(Charsets.UTF_8))
                writeDeflatedEntry(zos, "META-INF/container.xml", containerXml)
                writeDeflatedEntry(zos, "OEBPS/目录.opf", opfXml)
                writeDeflatedEntry(zos, "OEBPS/正文/第一章_序幕.xhtml", ch1)
                writeDeflatedEntry(zos, "OEBPS/正文/第二章_花街.xhtml", ch2)
                writeStoredEntry(zos, "OEBPS/插画/彩页 01.jpg", fakeImg)
            }

            SafZipReader.open(epubFile).use { reader ->
                assertNotNull(reader.getEntry("META-INF/container.xml"))
                assertNotNull(reader.getEntry("OEBPS/目录.opf"))
                assertNotNull(reader.getEntry("OEBPS/正文/第一章_序幕.xhtml"))
                assertNotNull(reader.getEntry("OEBPS/正文/第二章_花街.xhtml"))
                assertNotNull(reader.getEntry("OEBPS/插画/彩页 01.jpg"))

                assertArrayEquals(containerXml, reader.readEntryBytes("META-INF/container.xml"))
                assertArrayEquals(opfXml, reader.readEntryBytes("OEBPS/目录.opf"))
                assertArrayEquals(ch1, reader.readEntryBytes("OEBPS/正文/第一章_序幕.xhtml"))
                assertArrayEquals(ch2, reader.readEntryBytes("OEBPS/正文/第二章_花街.xhtml"))
                assertArrayEquals(fakeImg, reader.readEntryBytes("OEBPS/插画/彩页 01.jpg"))
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun readsLargeDeflatedEntryAcrossMultipleDeflateBlocks() {
        val dir = Files.createTempDirectory("saf_zip_large").toFile()
        try {
            val zipFile = File(dir, "large.epub")
            // ~520 KB mixed compressible + pseudo-random payload crossing many deflate blocks
            val largePayload = ByteArray(520 * 1024)
            var state = 0x12345678
            for (i in largePayload.indices) {
                if ((i % 97) < 40) {
                    largePayload[i] = ('A'.code + (i % 26)).toByte()
                } else {
                    state = state * 1103515245 + 12345
                    largePayload[i] = ((state ushr 16) and 0xFF).toByte()
                }
            }

            ZipOutputStream(zipFile.outputStream()).use { zos ->
                writeDeflatedEntry(zos, "OEBPS/large_chapter.xhtml", largePayload)
            }

            SafZipReader.open(zipFile).use { reader ->
                val entry = reader.getEntry("OEBPS/large_chapter.xhtml")
                assertNotNull(entry)
                assertEquals(largePayload.size.toLong(), entry!!.uncompressedSize)

                val directBytes = reader.readEntryBytes(entry)
                assertEquals(largePayload.size, directBytes.size)
                assertArrayEquals(largePayload, directBytes)

                val streamBytes = readStreamFully(reader.openEntryStream(entry))
                assertEquals(largePayload.size, streamBytes.size)
                assertArrayEquals(largePayload, streamBytes)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun lruCacheReusesAndEvictsCleanlyAcrossManyArchives() {
        val dir = Files.createTempDirectory("saf_zip_lru").toFile()
        try {
            val files = (1..10).map { idx ->
                val f = File(dir, "book_$idx.epub")
                ZipOutputStream(f.outputStream()).use { zos ->
                    writeDeflatedEntry(zos, "ch.txt", "Book #$idx content".toByteArray(Charsets.UTF_8))
                }
                f
            }

            for ((i, f) in files.withIndex()) {
                val text = SafZipReader.withReader(f.absolutePath) { reader ->
                    String(reader.readEntryBytes("ch.txt")!!, Charsets.UTF_8)
                }
                assertEquals("Book #${i + 1} content", text)
            }

            // Re-reading evicted earlier archive transparently re-opens
            val firstAgain = SafZipReader.withReader(files.first().absolutePath) { reader ->
                String(reader.readEntryBytes("ch.txt")!!, Charsets.UTF_8)
            }
            assertEquals("Book #1 content", firstAgain)

            SafZipReader.evictAll()
            val afterEvict = SafZipReader.withReader(files.last().absolutePath) { reader ->
                assertTrue(reader.entries.isNotEmpty())
                String(reader.readEntryBytes("ch.txt")!!, Charsets.UTF_8)
            }
            assertEquals("Book #10 content", afterEvict)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun bookSearchAndGalleryEngine_extractsExtendedMetaAndImagesViaSafZipReader() = runBlocking {
        val dir = Files.createTempDirectory("saf_zip_gallery_meta").toFile()
        try {
            val epubFile = File(dir, "saf_gallery_book.epub")
            val bookDir = File(dir, "book_meta_only").apply { mkdirs() }
            val colorPageBytes = ByteArray(4800) { idx -> ((idx * 17 + 5) and 0xFF).toByte() }
            val inlineIllustBytes = ByteArray(5600) { idx -> ((idx * 29 + 3) and 0xFF).toByte() }

            ZipOutputStream(epubFile.outputStream()).use { zos ->
                writeStoredEntry(zos, "mimetype", "application/epub+zip".toByteArray(Charsets.UTF_8))
                writeDeflatedEntry(
                    zos,
                    "META-INF/container.xml",
                    """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                writeDeflatedEntry(
                    zos,
                    "OEBPS/content.opf",
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>星海旅人</dc:title>
                        <dc:creator>测试作者</dc:creator>
                        <dc:description>跨越星海与灯塔的奇幻旅程。</dc:description>
                        <dc:publisher>青空文库</dc:publisher>
                        <dc:subject>轻小说, 奇幻</dc:subject>
                      </metadata>
                      <manifest>
                        <item id="c0" href="Text/color.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="img0" href="Images/彩页01.jpg" media-type="image/jpeg"/>
                        <item id="img1" href="Images/插画02.png" media-type="image/png"/>
                      </manifest>
                      <spine>
                        <itemref idref="c0"/>
                        <itemref idref="c1"/>
                      </spine>
                    </package>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                writeDeflatedEntry(
                    zos,
                    "OEBPS/Text/color.xhtml",
                    """<html><head><title>彩页</title></head><body><img src="../Images/彩页01.jpg" alt="卷首彩页"/></body></html>"""
                        .toByteArray(Charsets.UTF_8),
                )
                writeDeflatedEntry(
                    zos,
                    "OEBPS/Text/ch1.xhtml",
                    """<html><head><title>第一章 启程</title></head><body><h1>第一章 启程</h1><p>海风拂过港口的灯塔，少年合上笔记本。</p><img src="../Images/插画02.png" alt="港口插画"/></body></html>"""
                        .toByteArray(Charsets.UTF_8),
                )
                writeStoredEntry(zos, "OEBPS/Images/彩页01.jpg", colorPageBytes)
                writeDeflatedEntry(zos, "OEBPS/Images/插画02.png", inlineIllustBytes)
            }

            val book = EpubStreamEngine.importEpub(
                sourceFile = epubFile,
                bookDir = bookDir,
                id = "saf-gallery-test",
                storageMode = BookStorageMode.LINKED_URI,
            )
            assertEquals(BookStorageMode.LINKED_URI, book.storageMode)

            BookSearchAndGalleryEngine.clearCache()
            val meta = BookSearchAndGalleryEngine.extractExtendedMeta(book)
            assertEquals("跨越星海与灯塔的奇幻旅程。", meta.synopsis)
            assertEquals("青空文库", meta.publisher)
            assertTrue(meta.tags.contains("轻小说"))
            assertTrue(meta.totalCharCount > 0)

            val gallery = BookSearchAndGalleryEngine.listBookImages(book)
            assertEquals(2, gallery.size)
            assertTrue(gallery[0].isColorPage)
            assertEquals("卷首彩页", gallery[0].altText)
            assertEquals("港口插画", gallery[1].altText)

            assertArrayEquals(colorPageBytes, EpubStreamEngine.readEpubImageBytes(gallery[0].imageSrc))
            assertArrayEquals(inlineIllustBytes, EpubStreamEngine.readEpubImageBytes(gallery[1].imageSrc))
        } finally {
            dir.deleteRecursively()
        }
    }
}
