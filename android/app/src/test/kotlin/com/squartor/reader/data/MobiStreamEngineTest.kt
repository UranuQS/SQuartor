package com.squartor.reader.data

import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class MobiStreamEngineTest {

    private val minimalPng = byteArrayOf(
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

    private fun buildBinaryMobi(
        html: String,
        title: String,
        author: String,
        publisher: String = "SQuartor Press",
        encryptionType: Int = 0,
        compression: Int = 1,
        coverBytes: ByteArray? = minimalPng,
    ): ByteArray {
        val textBytes = html.toByteArray(Charsets.UTF_8)
        val textRecords = listOf(textBytes)
        val imageRecords = if (coverBytes != null) listOf(coverBytes) else emptyList()
        val firstImageIndex = if (imageRecords.isNotEmpty()) 1 + textRecords.size else 0xFFFFFFFFL.toInt()

        // Build EXTH header
        val exthRecords = mutableListOf<Pair<Int, ByteArray>>(
            100 to author.toByteArray(Charsets.UTF_8),
            101 to publisher.toByteArray(Charsets.UTF_8),
            503 to title.toByteArray(Charsets.UTF_8),
        )
        if (coverBytes != null) {
            val covBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(0).array()
            exthRecords.add(201 to covBuf)
        }
        val exthOut = ByteArrayOutputStream()
        val exthBody = ByteArrayOutputStream()
        for ((type, payload) in exthRecords) {
            exthBody.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(type).putInt(8 + payload.size).array())
            exthBody.write(payload)
        }
        val exthBodyBytes = exthBody.toByteArray()
        val exthLen = 12 + exthBodyBytes.size
        exthOut.write("EXTH".toByteArray(Charsets.ISO_8859_1))
        exthOut.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(exthLen).putInt(exthRecords.size).array())
        exthOut.write(exthBodyBytes)
        val exthBytes = exthOut.toByteArray()

        val mobiHeaderLen = 232
        val fullNameBytes = title.toByteArray(Charsets.UTF_8)
        val fullNameOffset = 16 + mobiHeaderLen + exthBytes.size
        val rec0 = ByteArray(fullNameOffset + fullNameBytes.size)
        val rec0Buf = ByteBuffer.wrap(rec0).order(ByteOrder.BIG_ENDIAN)
        // PalmDOC header (16 bytes)
        rec0Buf.putShort(0, compression.toShort())
        rec0Buf.putInt(4, textBytes.size)
        rec0Buf.putShort(8, textRecords.size.toShort())
        rec0Buf.putShort(10, 4096)
        rec0Buf.putShort(12, encryptionType.toShort())
        // MOBI header (at offset 16)
        "MOBI".toByteArray(Charsets.ISO_8859_1).copyInto(rec0, 16)
        rec0Buf.putInt(20, mobiHeaderLen)
        rec0Buf.putInt(28, 65001) // UTF-8
        rec0Buf.putInt(84, fullNameOffset)
        rec0Buf.putInt(88, fullNameBytes.size)
        rec0Buf.putInt(108, firstImageIndex)
        rec0Buf.putInt(128, 0x40) // EXTH flag
        exthBytes.copyInto(rec0, 16 + mobiHeaderLen)
        fullNameBytes.copyInto(rec0, fullNameOffset)

        val allRecords = mutableListOf(rec0)
        allRecords.addAll(textRecords)
        allRecords.addAll(imageRecords)

        val headerSize = 78 + allRecords.size * 8
        val out = ByteArrayOutputStream()
        val pdb = ByteArray(78)
        "TestMobi".toByteArray(Charsets.ISO_8859_1).copyInto(pdb, 0)
        "BOOKMOBI".toByteArray(Charsets.ISO_8859_1).copyInto(pdb, 60)
        ByteBuffer.wrap(pdb).order(ByteOrder.BIG_ENDIAN).putShort(76, allRecords.size.toShort())
        out.write(pdb)

        var cursor = headerSize
        for ((idx, rec) in allRecords.withIndex()) {
            out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(cursor).putInt(idx).array())
            cursor += rec.size
        }
        for (rec in allRecords) {
            out.write(rec)
        }
        return out.toByteArray()
    }

    @Test
    fun decompressPalmDocHandlesLiteralsSpacePairsAndBackreferences() {
        // "hello" (5 literals) + 0xC0|'w' (" w") + backreference? Let's encode "ab ab " via backreference:
        // 'a','b',' ' (3 literals) + backreference dist=3, len=3 => pair = 0x8000 | (3 << 3) | (3 - 3) = 0x8018
        val compressed = byteArrayOf(
            'a'.code.toByte(), 'b'.code.toByte(), ' '.code.toByte(),
            0x80.toByte(), 0x18.toByte(),
            0xE1.toByte(), // space + ('a' ^ 0x80 -> 0x61 | 0x80 = 0xE1)
        )
        val decoded = MobiStreamEngine.decompressPalmDoc(compressed)
        assertEquals("ab ab  a", String(decoded, Charsets.ISO_8859_1))
    }

    @Test
    fun importMobiParsesMetadataCoverChaptersAndInlineImage() {
        val tempDir = Files.createTempDirectory("mobi-test").toFile()
        try {
            val html = """
                <html><body>
                <h1>第一章 启程</h1>
                <p>清晨的微风拂过海港，远处的灯塔渐渐隐入薄雾。</p>
                <p><img recindex="00001" /></p>
                <mbp:pagebreak/>
                <h1>第二章 星海</h1>
                <p>夜色降临后，甲板上的星图闪耀出柔和的微光。</p>
                </body></html>
            """.trimIndent()

            val mobiFile = File(tempDir, "voyage.mobi")
            mobiFile.writeBytes(
                buildBinaryMobi(
                    html = html,
                    title = "星海航记",
                    author = "林清浅",
                ),
            )
            assertTrue(MobiStreamEngine.hasMobiMagic(mobiFile))

            val bookDir = File(tempDir, "book_mobi_1")
            val entry = MobiStreamEngine.importMobi(
                mobiFile = mobiFile,
                bookDir = bookDir,
                id = "mobi-1",
                storageMode = BookStorageMode.MANAGED_COPY,
            )

            assertEquals(BookFormat.mobi, entry.format)
            assertEquals("MOBI", entry.formatLabel)
            assertEquals("book.mobi", entry.format.managedFileName())
            assertEquals("星海航记", entry.title)
            assertEquals("林清浅", entry.author)
            assertEquals("SQuartor Press", entry.publisher)
            assertEquals(2, entry.chapters.size)
            assertEquals("第一章 启程", entry.chapters[0].title)
            assertEquals("第二章 星海", entry.chapters[1].title)
            assertNotNull(entry.coverPath)
            assertTrue(File(entry.coverPath!!).exists())

            val ch0Blocks = MobiStreamEngine.readChapterBlocks(entry.chapters[0], entry.sourcePath, entry.bookDir)
            assertTrue(ch0Blocks.any { it.text.contains("清晨的微风") })
            val imgBlock = ch0Blocks.firstOrNull { !it.imageSrc.isNullOrBlank() }
            assertNotNull(imgBlock)
            assertTrue(imgBlock!!.imageSrc!!.startsWith("sq-mobi://"))
            val imgBytes = MobiStreamEngine.readMobiImageBytes(imgBlock.imageSrc!!)
            assertNotNull(imgBytes)
            assertEquals(minimalPng.size, imgBytes!!.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test(expected = MobiDrmException::class)
    fun drmEncryptedMobiIsRejectedCleanly() {
        val tempDir = Files.createTempDirectory("mobi-drm-test").toFile()
        try {
            val mobiFile = File(tempDir, "locked.mobi")
            mobiFile.writeBytes(
                buildBinaryMobi(
                    html = "<p>encrypted</p>",
                    title = "加密测试",
                    author = "DRM",
                    encryptionType = 2,
                ),
            )
            MobiStreamEngine.importMobi(
                mobiFile = mobiFile,
                bookDir = File(tempDir, "book_drm"),
                id = "mobi-drm",
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
