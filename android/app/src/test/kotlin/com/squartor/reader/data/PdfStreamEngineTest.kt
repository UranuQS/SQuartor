package com.squartor.reader.data

import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfStreamEngineTest {

    @Test
    fun hasPdfMagic_detectsStandardAndPreamblePdfHeaders() {
        assertTrue(PdfStreamEngine.hasPdfMagic("%PDF-1.7\n...".toByteArray()))
        assertTrue(PdfStreamEngine.hasPdfMagic("   \r\n%PDF-1.4\n".toByteArray()))
        assertFalse(PdfStreamEngine.hasPdfMagic("PK\u0003\u0004epub".toByteArray()))
        assertFalse(PdfStreamEngine.hasPdfMagic("plain text".toByteArray()))
    }

    @Test
    fun stripSqPdfScheme_preservesHashesInsideFilename() {
        assertEquals(
            "/storage/emulated/0/Download/讲义#第一册.pdf",
            PdfStreamEngine.stripSqPdfScheme("sq-pdf:///storage/emulated/0/Download/讲义#第一册.pdf#12"),
        )
        assertEquals(
            "/storage/emulated/0/Download/讲义#第一册.pdf",
            PdfStreamEngine.stripSqPdfScheme("/storage/emulated/0/Download/讲义#第一册.pdf"),
        )
    }

    @Test
    fun bookFormat_roundTripsPdfAndResolvesManagedFileName() {
        assertEquals(BookFormat.pdf, BookFormat.fromName("pdf"))
        assertEquals(BookFormat.pdf, BookFormat.fromName("PDF"))
        assertEquals("book.pdf", BookFormat.pdf.managedFileName())
        assertEquals("book.epub", BookFormat.epub.managedFileName())
        assertEquals("book.txt", BookFormat.txt.managedFileName())
    }

    @Test
    fun buildPdfChapters_andEstimatePageCount_createExactPerPageIndex() {
        val samplePdfBytes = """
            %PDF-1.4
            1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj
            2 0 obj << /Type /Pages /Kids [3 0 R 4 0 R 5 0 R] /Count 3 >> endobj
            3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >> endobj
            4 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >> endobj
            5 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >> endobj
            %%EOF
        """.trimIndent().toByteArray(Charsets.ISO_8859_1)

        assertEquals(3, PdfStreamEngine.estimatePdfPageCountFromBytes(samplePdfBytes))

        val tempDir = Files.createTempDirectory("squartor_pdf_test").toFile()
        try {
            val srcPdf = File(tempDir, "高等数学讲义.pdf")
            srcPdf.writeBytes(samplePdfBytes)
            val bookDir = File(tempDir, "book_out")
            val entry = PdfStreamEngine.importPdf(
                sourceFile = srcPdf,
                bookDir = bookDir,
                id = "pdf_test_1",
                storageMode = BookStorageMode.MANAGED_COPY,
            )
            assertEquals(BookFormat.pdf, entry.format)
        assertEquals("PDF", entry.formatLabel)
            assertEquals("高等数学讲义", entry.title)
            assertEquals(3, entry.chapters.size)
            assertEquals("第 1 页", entry.chapters[0].title)
            assertEquals("第 3 页", entry.chapters[2].title)
            assertTrue(File(bookDir, "book.pdf").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
