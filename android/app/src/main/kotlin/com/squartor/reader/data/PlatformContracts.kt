package com.squartor.reader.data

import android.content.Context
import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReaderChapter
import java.io.File
import java.io.InputStream

/**
 * Abstraction over where a book binary/content lives (local file, SAF content URI, or future remote source).
 * Keeps storage-layer details decoupled from parsing and reader viewports.
 */
interface BookSourceAdapter {
    val sourceId: String
    val displayName: String
    val storageMode: BookStorageMode
    val isSeekable: Boolean

    fun isAvailable(): Boolean
    fun sizeBytes(): Long
    fun openInputStream(): InputStream?
    fun asLocalFile(): File? = null
}

class LocalFileBookSource(
    private val file: File,
    override val storageMode: BookStorageMode = BookStorageMode.LINKED_URI,
) : BookSourceAdapter {
    override val sourceId: String get() = file.absolutePath
    override val displayName: String get() = file.name
    override val isSeekable: Boolean get() = true

    override fun isAvailable(): Boolean = file.exists() && file.isFile && file.canRead()
    override fun sizeBytes(): Long = if (isAvailable()) file.length().coerceAtLeast(0L) else 0L
    override fun openInputStream(): InputStream? = if (isAvailable()) file.inputStream() else null
    override fun asLocalFile(): File = file
}

class SafUriBookSource(
    private val context: Context,
    private val uri: Uri,
    override val displayName: String,
    private val cachedSizeBytes: Long = 0L,
) : BookSourceAdapter {
    override val sourceId: String get() = uri.toString()
    override val storageMode: BookStorageMode get() = BookStorageMode.MANAGED_COPY
    override val isSeekable: Boolean get() = false

    override fun isAvailable(): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { true } ?: false
    }.getOrDefault(false)

    override fun sizeBytes(): Long = cachedSizeBytes.coerceAtLeast(0L)

    override fun openInputStream(): InputStream? = runCatching {
        context.contentResolver.openInputStream(uri)
    }.getOrNull()
}

/**
 * Format-level document engine boundary (currently implemented by EPUB/TXT; cleanly extensible to PDF/CBZ).
 */
interface BookDocumentEngine {
    val supportedFormats: Set<BookFormat>

    fun importBook(
        sourceFile: File,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry

    fun loadChapterBlocks(
        book: BookEntry,
        chapterIndex: Int,
    ): List<EpubBlock>

    fun readChapterPlainText(
        book: BookEntry,
        chapter: ReaderChapter,
    ): String
}

/**
 * Reader viewport rendering & interaction strategy boundary.
 * Current reflowable EPUB/TXT books use [ReflowText]; future PDF and CBZ/Manga modes plug in here
 * while sharing the same [BookEntry], TOC, bookmarks, progress, and Liquid Glass HUD shell.
 */
sealed interface ReaderViewportMode {
    data object ReflowText : ReaderViewportMode

    data class FixedPageRaster(
        val supportPinchZoom: Boolean = true,
        val initialFitWidth: Boolean = true,
    ) : ReaderViewportMode

    data class ComicStrip(
        val verticalWebtoon: Boolean = false,
        val rightToLeftManga: Boolean = false,
        val doublePageSpreadInLandscape: Boolean = true,
    ) : ReaderViewportMode
}
