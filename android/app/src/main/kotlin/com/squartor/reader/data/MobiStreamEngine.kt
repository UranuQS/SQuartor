package com.squartor.reader.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.cleanBookTitle
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.Charset

class MobiDrmException(message: String) : IOException(message)

/**
 * Pure-Kotlin streaming MOBI / PRC / AZW (unencrypted Kindle Mobipocket) reader engine:
 * - Zero external dependencies; parses PalmDB, PalmDOC (uncompressed & LZ77), HUFF/CDIC,
 *   MOBI header (encoding, full name, extra-data trailing flags, first image index), and EXTH
 *   metadata (title, author, publisher, synopsis, publishDate, language, cover/thumbnail offset).
 * - Rejects DRM-encrypted MOBI cleanly with [MobiDrmException].
 * - Extracts embedded cover art into `bookDir/cover.jpg` and resolves inline `<img recindex="N">`
 *   to lazy `sq-mobi://<source>?rec=<recordIndex>` URIs loaded directly by record offset.
 * - Splits chapters on `<mbp:pagebreak/>`, `<h1>`/`<h2>`, or paragraph-aligned chunks and reuses
 *   [EpubHtmlBlockParser] so MOBI inherits full rich typography, search, gallery, annotations & TTS.
 */
object MobiStreamEngine {

    private const val COVER_MAX_SIDE_PX = 720
    private const val MAX_CACHED_PARSED_BOOKS = 4
    private const val MAX_CHAPTER_CHUNK_CHARS = 18_000
    private const val COMPRESSION_NONE = 1
    private const val COMPRESSION_PALMDOC = 2
    private const val COMPRESSION_HUFFCDIC = 17480

    private val pageBreakRegex = Regex("""<mbp:pagebreak\b[^>]*/?>""", RegexOption.IGNORE_CASE)
    private val imgTagRegex = Regex("""<img\b([^>]*?)/?>""", RegexOption.IGNORE_CASE)
    private val recIndexAttrRegex = Regex("""\b(?:recindex|mediaindex)\s*=\s*["']?(\d+)["']?""", RegexOption.IGNORE_CASE)
    private val srcAttrRegex = Regex("""\bsrc\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val headingSplitRegex = Regex("""(?=<h[12]\b[^>]*>)""", RegexOption.IGNORE_CASE)
    private val htmlTagStripRegex = Regex("""<[^>]+>""")
    private val headingExtractRegex = Regex("""<h[1-4]\b[^>]*>([\s\S]*?)</h[1-4]>""", RegexOption.IGNORE_CASE)
    private val chineseChapterRegex = Regex("""^(第[\s\u3000]*[0-9０-９一二三四五六七八九十百千万零〇两]+[章节回卷部篇节集][\s\u3000:：\-—·]*[^\n]{0,36})$""")

    internal data class PalmDbHeader(
        val dbName: String,
        val type: String,
        val creator: String,
        val recordOffsets: LongArray,
        val fileSize: Long,
    ) {
        val recordCount: Int get() = recordOffsets.size

        fun recordRange(index: Int): Pair<Long, Int>? {
            if (index !in 0 until recordOffsets.size) return null
            val start = recordOffsets[index]
            val end = if (index + 1 < recordOffsets.size) recordOffsets[index + 1] else fileSize
            val len = (end - start).toInt()
            if (start < 0L || len < 0 || start + len > fileSize) return null
            return start to len
        }
    }

    internal data class MobiMetadata(
        val title: String?,
        val author: String?,
        val publisher: String?,
        val synopsis: String?,
        val publishDate: String?,
        val language: String?,
        val compression: Int,
        val encryptionType: Int,
        val textRecordCount: Int,
        val textEncoding: Charset,
        val firstImageIndex: Int,
        val coverRecordIndex: Int?,
        val huffRecordOffset: Int,
        val huffRecordCount: Int,
        val extraDataFlags: Int,
    )

    internal data class ParsedMobiChapter(
        val title: String,
        val html: String,
        val wordCount: Int,
    )

    private data class ParsedMobiBook(
        val canonicalSource: String,
        val metadata: MobiMetadata,
        val chapters: List<ParsedMobiChapter>,
        val totalCharCount: Int,
        val pureTextCharCount: Int,
    )

    private val parsedCacheLock = Any()
    private val parsedBookCache = object : LinkedHashMap<String, ParsedMobiBook>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ParsedMobiBook>?): Boolean =
            size > MAX_CACHED_PARSED_BOOKS
    }

    fun clearCache() {
        synchronized(parsedCacheLock) {
            parsedBookCache.clear()
        }
    }

    fun hasMobiMagic(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length < 68 || bytes.size < 68) return false
        val typeCreator = String(bytes, 60, 8, Charsets.ISO_8859_1)
        return typeCreator == "BOOKMOBI" || typeCreator == "TEXtREAd"
    }

    fun hasMobiMagic(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 80L) return false
        return runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(68)
                var read = 0
                while (read < buf.size) {
                    val n = input.read(buf, read, buf.size - read)
                    if (n <= 0) break
                    read += n
                }
                read >= 68 && hasMobiMagic(buf, read)
            }
        }.getOrDefault(false)
    }

    fun hasMobiMagicUri(resolver: ContentResolver, uri: Uri): Boolean {
        return runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(68)
                var read = 0
                while (read < buf.size) {
                    val n = input.read(buf, read, buf.size - read)
                    if (n <= 0) break
                    read += n
                }
                read >= 68 && hasMobiMagic(buf, read)
            } ?: false
        }.getOrDefault(false)
    }

    fun importMobi(
        mobiFile: File,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry {
        if (!mobiFile.exists() || !mobiFile.isFile || mobiFile.length() < 80L) {
            throw IOException("MOBI file not found: ${mobiFile.absolutePath}")
        }
        bookDir.mkdirs()

        val managedFile = File(bookDir, BookFormat.mobi.managedFileName())
        val effectiveStorageMode: BookStorageMode
        val canonicalSource: String
        if (storageMode == BookStorageMode.LINKED_URI && AppContentResolverHolder.isContentUri(sourceUri)) {
            effectiveStorageMode = BookStorageMode.LINKED_URI
            canonicalSource = sourceUri!!.trim()
        } else if (storageMode == BookStorageMode.LINKED_URI) {
            effectiveStorageMode = BookStorageMode.LINKED_URI
            canonicalSource = mobiFile.absolutePath
        } else {
            effectiveStorageMode = BookStorageMode.MANAGED_COPY
            if (mobiFile.canonicalPath != managedFile.canonicalPath) {
                mobiFile.copyTo(managedFile, overwrite = true)
            }
            canonicalSource = managedFile.absolutePath
        }

        val fileSizeBytes = mobiFile.length().coerceAtLeast(0L)
        val fallbackBaseName = mobiFile.nameWithoutExtension.trim().ifBlank { "未命名电子书" }

        return parseAndBuildEntry(
            readSource = mobiFile.absolutePath,
            canonicalSource = canonicalSource,
            fallbackBaseName = fallbackBaseName,
            bookDir = bookDir,
            id = id,
            storageMode = effectiveStorageMode,
            sourceUri = sourceUri,
            fileSizeBytes = fileSizeBytes,
        )
    }

    fun importMobiFromUri(
        uri: Uri,
        displayName: String,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.LINKED_URI,
        contentResolver: ContentResolver,
    ): BookEntry {
        bookDir.mkdirs()
        val uriString = uri.toString()
        val rawName = displayName.trim().ifBlank { uri.lastPathSegment?.substringAfterLast('/') ?: "book.mobi" }
        val fallbackBaseName = rawName.substringBeforeLast('.', rawName).trim().ifBlank { "未命名电子书" }

        if (storageMode == BookStorageMode.LINKED_URI) {
            val linkedResult = runCatching {
                val size = queryUriSize(contentResolver, uri)
                parseAndBuildEntry(
                    readSource = uriString,
                    canonicalSource = uriString,
                    fallbackBaseName = fallbackBaseName,
                    bookDir = bookDir,
                    id = id,
                    storageMode = BookStorageMode.LINKED_URI,
                    sourceUri = uriString,
                    fileSizeBytes = size,
                    contentResolver = contentResolver,
                )
            }
            if (linkedResult.isSuccess) return linkedResult.getOrThrow()
            if (linkedResult.exceptionOrNull() is MobiDrmException) {
                throw linkedResult.exceptionOrNull()!!
            }
        }

        val managedFile = File(bookDir, BookFormat.mobi.managedFileName())
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(managedFile).use { output -> input.copyTo(output) }
        } ?: throw IOException("Unable to open MOBI stream for $uri")
        if (!managedFile.exists() || managedFile.length() < 80L) {
            throw IOException("Empty or invalid MOBI stream for $uri")
        }
        return importMobi(
            mobiFile = managedFile,
            bookDir = bookDir,
            id = id,
            storageMode = BookStorageMode.MANAGED_COPY,
            sourceUri = uriString,
        )
    }

    private fun parseAndBuildEntry(
        readSource: String,
        canonicalSource: String,
        fallbackBaseName: String,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode,
        sourceUri: String?,
        fileSizeBytes: Long,
        contentResolver: ContentResolver? = AppContentResolverHolder.getContentResolver(),
    ): BookEntry {
        val parsed = withChannel(readSource, contentResolver) { channel, size ->
            val pdb = parsePalmDbHeader(channel, size)
            val rec0 = readRecord(channel, pdb, 0) ?: throw IOException("Missing MOBI Record 0")
            val meta = parseMobiMetadata(pdb, rec0)
            if (meta.encryptionType != 0) {
                throw MobiDrmException("该 MOBI 电子书带有加密保护（DRM），暂不支持直接导入")
            }

            // Extract cover image if present
            val coverBytes = extractCoverBytes(channel, pdb, meta)
            val coverPath = if (coverBytes != null && coverBytes.isNotEmpty()) {
                saveCoverThumbnail(coverBytes, bookDir)
            } else {
                null
            }

            val parsedBook = decodeAndSplitBook(channel, pdb, meta, canonicalSource)
            parsedBook to coverPath
        }

        val (parsedBook, coverPath) = parsed
        val meta = parsedBook.metadata
        synchronized(parsedCacheLock) {
            parsedBookCache[canonicalSource] = parsedBook
        }

        val title = meta.title?.takeIf { it.isNotBlank() }
            ?: cleanBookTitle(fallbackBaseName).ifBlank { fallbackBaseName }
        val author = meta.author?.takeIf { it.isNotBlank() } ?: "未知作者"

        val chapters = parsedBook.chapters.mapIndexed { idx, ch ->
            ReaderChapter(
                title = ch.title,
                href = "chapter_$idx.html",
                filePath = "sq-mobi://$canonicalSource#$idx",
                wordCount = ch.wordCount,
            )
        }

        return BookEntry(
            id = id,
            title = title,
            author = author,
            format = BookFormat.mobi,
            bookDir = bookDir.absolutePath,
            sourcePath = canonicalSource,
            importedAtMillis = System.currentTimeMillis(),
            chapters = chapters,
            coverPath = coverPath,
            currentChapterIndex = 0,
            currentPage = 0,
            pageCount = 1,
            progress = 0.0,
            wordCount = parsedBook.totalCharCount,
            pureTextCharCount = parsedBook.pureTextCharCount,
            storageMode = storageMode,
            sourceUri = sourceUri,
            fileSizeBytes = fileSizeBytes,
            synopsis = meta.synopsis,
            publisher = meta.publisher,
            publishDate = meta.publishDate,
            language = meta.language,
        )
    }

    fun resolveMobiSource(
        primarySource: String,
        fallbackMobiPath: String = "",
        fallbackBookDir: String = "",
        fallbackSourceUri: String? = null,
    ): String? {
        val candidates = listOfNotNull(
            primarySource.trim().takeIf { it.isNotEmpty() },
            fallbackMobiPath.trim().takeIf { it.isNotEmpty() },
            fallbackBookDir.trim().takeIf { it.isNotEmpty() }?.let { File(it, BookFormat.mobi.managedFileName()).absolutePath },
            fallbackSourceUri?.trim()?.takeIf { it.isNotEmpty() },
        )
        for (cand in candidates) {
            if (AppContentResolverHolder.isContentUri(cand)) return cand
            val clean = if (cand.startsWith("file://", ignoreCase = true)) {
                runCatching { Uri.parse(cand).path }.getOrNull() ?: cand.removePrefix("file://")
            } else {
                cand
            }
            val f = File(clean)
            if (f.exists() && f.isFile && f.length() > 0L) return f.absolutePath
        }
        return null
    }

    private fun getOrParseBook(
        source: String,
        contentResolver: ContentResolver? = AppContentResolverHolder.getContentResolver(),
    ): ParsedMobiBook? {
        synchronized(parsedCacheLock) {
            parsedBookCache[source]?.let { return it }
        }
        return runCatching {
            withChannel(source, contentResolver) { channel, size ->
                val pdb = parsePalmDbHeader(channel, size)
                val rec0 = readRecord(channel, pdb, 0) ?: return@withChannel null
                val meta = parseMobiMetadata(pdb, rec0)
                if (meta.encryptionType != 0) return@withChannel null
                val parsed = decodeAndSplitBook(channel, pdb, meta, source)
                synchronized(parsedCacheLock) {
                    parsedBookCache[source] = parsed
                }
                parsed
            }
        }.getOrNull()
    }

    fun readChapterBlocks(
        chapter: ReaderChapter,
        fallbackMobiPath: String = "",
        fallbackBookDir: String = "",
        fallbackSourceUri: String? = null,
    ): List<EpubBlock> {
        val raw = chapter.filePath.trim()
        val (rawSource, rawIdx) = if (raw.startsWith("sq-mobi://", ignoreCase = true)) {
            val rest = raw.substring("sq-mobi://".length)
            val hashIdx = rest.lastIndexOf('#')
            if (hashIdx >= 0) {
                rest.substring(0, hashIdx) to (rest.substring(hashIdx + 1).toIntOrNull() ?: 0)
            } else {
                rest to 0
            }
        } else {
            fallbackMobiPath to 0
        }
        val source = resolveMobiSource(rawSource, fallbackMobiPath, fallbackBookDir, fallbackSourceUri)
            ?: return emptyList()
        val parsed = getOrParseBook(source) ?: return emptyList()
        val ch = parsed.chapters.getOrNull(rawIdx) ?: return emptyList()
        return EpubHtmlBlockParser.parseHtmlToBlocks(
            html = ch.html,
            epubPath = "",
            entryHref = "",
            startAnchor = null,
            endAnchor = null,
        )
    }

    suspend fun streamBookChapterBlocks(
        book: BookEntry,
        onChapter: suspend (chapterIndex: Int, chapter: ReaderChapter, blocks: List<EpubBlock>) -> Unit,
    ) {
        val source = resolveMobiSource(
            primarySource = book.sourcePath,
            fallbackMobiPath = "",
            fallbackBookDir = book.bookDir,
            fallbackSourceUri = book.sourceUri,
        ) ?: return
        val parsed = getOrParseBook(source) ?: return
        for ((idx, ch) in book.chapters.withIndex()) {
            val parsedCh = parsed.chapters.getOrNull(idx) ?: continue
            val blocks = EpubHtmlBlockParser.parseHtmlToBlocks(
                html = parsedCh.html,
                epubPath = "",
                entryHref = "",
                startAnchor = null,
                endAnchor = null,
            )
            onChapter(idx, ch, blocks)
        }
    }

    fun readMobiImageBytes(imageUri: String): ByteArray? {
        val (source, recIndex) = parseMobiImageUri(imageUri) ?: return null
        return runCatching {
            withChannel(source, AppContentResolverHolder.getContentResolver()) { channel, size ->
                val pdb = parsePalmDbHeader(channel, size)
                readRecord(channel, pdb, recIndex)?.takeIf { isValidImageBytes(it) }
            }
        }.getOrNull()
    }

    fun readMobiImageBounds(imageUri: String): Pair<Int, Int>? {
        val bytes = readMobiImageBytes(imageUri) ?: return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                opts.outWidth to opts.outHeight
            } else {
                null
            }
        }.getOrNull()
    }

    fun readMobiImageBoundsRatio(imageUri: String): Float? =
        readMobiImageBounds(imageUri)?.let { (w, h) -> (w.toFloat() / h.toFloat()).coerceIn(0.25f, 4.0f) }

    fun listMobiGalleryImages(book: BookEntry): List<BookImageItem> {
        if (book.format != BookFormat.mobi) return emptyList()
        val source = resolveMobiSource(
            primarySource = book.sourcePath,
            fallbackMobiPath = "",
            fallbackBookDir = book.bookDir,
            fallbackSourceUri = book.sourceUri,
        ) ?: return emptyList()
        val parsed = getOrParseBook(source) ?: return emptyList()
        val out = mutableListOf<BookImageItem>()
        val seen = HashSet<String>()
        for ((chIdx, ch) in parsed.chapters.withIndex()) {
            for (m in imgTagRegex.findAll(ch.html)) {
                val src = srcAttrRegex.find(m.groupValues[1])?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (src.startsWith("sq-mobi://", ignoreCase = true) && seen.add(src)) {
                    out.add(
                        BookImageItem(
                            index = out.size,
                            imageSrc = src,
                            chapterIndex = chIdx,
                            chapterTitle = ch.title,
                            altText = "",
                            estimatedCharOffset = 0,
                            isColorPage = chIdx == 0,
                        ),
                    )
                }
            }
        }
        return out
    }

    private fun parseMobiImageUri(imageUri: String): Pair<String, Int>? {
        val raw = imageUri.trim()
        if (!raw.startsWith("sq-mobi://", ignoreCase = true)) return null
        val rest = raw.substring("sq-mobi://".length)
        val qIdx = rest.lastIndexOf("?rec=")
        if (qIdx < 0) return null
        val rawSource = rest.substring(0, qIdx)
        val recIdx = rest.substring(qIdx + "?rec=".length).substringBefore('#').toIntOrNull() ?: return null
        if (recIdx < 0) return null
        val source = resolveMobiSource(rawSource) ?: return null
        return source to recIdx
    }

    // -------------------------------------------------------------------------
    // PalmDB / MOBI / EXTH Binary Parsers
    // -------------------------------------------------------------------------

    private fun <T> withChannel(
        source: String,
        contentResolver: ContentResolver?,
        block: (FileChannel, Long) -> T,
    ): T {
        if (AppContentResolverHolder.isContentUri(source)) {
            val resolver = contentResolver ?: throw IOException("ContentResolver not available for $source")
            val pfd = resolver.openFileDescriptor(Uri.parse(source), "r")
                ?: throw IOException("Unable to open ParcelFileDescriptor for $source")
            return pfd.use {
                FileInputStream(it.fileDescriptor).use { fis ->
                    val ch = fis.channel
                    val size = runCatching { ch.size() }.getOrDefault(-1L).takeIf { s -> s > 0L } ?: it.statSize
                    if (size < 80L) throw IOException("Invalid MOBI content URI size: $size")
                    block(ch, size)
                }
            }
        }
        val cleanPath = if (source.startsWith("file://", ignoreCase = true)) {
            runCatching { Uri.parse(source).path }.getOrNull() ?: source.removePrefix("file://")
        } else {
            source
        }
        return RandomAccessFile(File(cleanPath), "r").use { raf ->
            val ch = raf.channel
            block(ch, ch.size())
        }
    }

    private fun readFullyAt(channel: FileChannel, offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val out = ByteArray(length)
        val buf = ByteBuffer.wrap(out)
        var pos = offset
        while (buf.hasRemaining()) {
            val n = channel.read(buf, pos)
            if (n <= 0) throw IOException("Unexpected EOF reading MOBI at $pos (wanted $length)")
            pos += n
        }
        return out
    }

    internal fun parsePalmDbHeader(channel: FileChannel, fileSize: Long): PalmDbHeader {
        if (fileSize < 80L) throw IOException("File too small for PalmDB header ($fileSize bytes)")
        val header = readFullyAt(channel, 0L, 78)
        val dbName = decodeNullTerminated(header, 0, 32, Charsets.UTF_8)
        val type = String(header, 60, 4, Charsets.ISO_8859_1)
        val creator = String(header, 64, 4, Charsets.ISO_8859_1)
        val numRecords = readU16BE(header, 76)
        if (numRecords <= 0 || numRecords > 65_535) {
            throw IOException("Invalid PalmDB record count: $numRecords")
        }
        val tableBytesLen = numRecords * 8
        if (78L + tableBytesLen > fileSize) {
            throw IOException("PalmDB record table exceeds file size")
        }
        val tableBytes = readFullyAt(channel, 78L, tableBytesLen)
        val offsets = LongArray(numRecords)
        for (i in 0 until numRecords) {
            offsets[i] = readU32BE(tableBytes, i * 8)
        }
        return PalmDbHeader(
            dbName = dbName,
            type = type,
            creator = creator,
            recordOffsets = offsets,
            fileSize = fileSize,
        )
    }

    private fun readRecord(channel: FileChannel, pdb: PalmDbHeader, index: Int): ByteArray? {
        val (start, len) = pdb.recordRange(index) ?: return null
        if (len <= 0) return ByteArray(0)
        return readFullyAt(channel, start, len)
    }

    internal fun parseMobiMetadata(pdb: PalmDbHeader, rec0: ByteArray): MobiMetadata {
        if (rec0.size < 16) throw IOException("MOBI Record 0 too short (${rec0.size} bytes)")
        val compression = readU16BE(rec0, 0)
        val textRecordCount = readU16BE(rec0, 8).coerceAtMost((pdb.recordCount - 1).coerceAtLeast(0))
        val encryptionType = readU16BE(rec0, 12)

        val hasMobiHeader = rec0.size >= 24 && String(rec0, 16, 4, Charsets.ISO_8859_1) == "MOBI"
        if (!hasMobiHeader) {
            return MobiMetadata(
                title = pdb.dbName.ifBlank { null },
                author = null,
                publisher = null,
                synopsis = null,
                publishDate = null,
                language = null,
                compression = compression,
                encryptionType = encryptionType,
                textRecordCount = textRecordCount,
                textEncoding = Charsets.UTF_8,
                firstImageIndex = -1,
                coverRecordIndex = null,
                huffRecordOffset = -1,
                huffRecordCount = 0,
                extraDataFlags = 0,
            )
        }

        val headerLength = readU32BE(rec0, 20).toInt().coerceAtLeast(0)
        val encodingCode = if (rec0.size >= 32) readU32BE(rec0, 28).toInt() else 65001
        val textEncoding = when (encodingCode) {
            65001 -> Charsets.UTF_8
            1252 -> runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
            else -> Charsets.UTF_8
        }

        var fullName: String? = null
        if (rec0.size >= 92) {
            val fnOffset = readU32BE(rec0, 84).toInt()
            val fnLen = readU32BE(rec0, 88).toInt()
            if (fnOffset >= 0 && fnLen > 0 && fnOffset + fnLen <= rec0.size) {
                fullName = String(rec0, fnOffset, fnLen, textEncoding).trim().ifEmpty { null }
            }
        }

        val rawFirstImg = if (rec0.size >= 112) readU32BE(rec0, 108) else 0xFFFFFFFFL
        val firstImageIndex = if (rawFirstImg in 1L until pdb.recordCount.toLong()) rawFirstImg.toInt() else -1

        val huffOffset = if (rec0.size >= 116) readU32BE(rec0, 112).toInt() else -1
        val huffCount = if (rec0.size >= 120) readU32BE(rec0, 116).toInt() else 0
        val exthFlags = if (rec0.size >= 132) readU32BE(rec0, 128).toInt() else 0
        val extraDataFlags = if (headerLength >= 228 && rec0.size >= 244) readU16BE(rec0, 242) else 0

        var author: String? = null
        var publisher: String? = null
        var synopsis: String? = null
        var publishDate: String? = null
        var language: String? = null
        var updatedTitle: String? = null
        var coverOffset: Int? = null
        var thumbOffset: Int? = null

        val exthStart = 16 + headerLength
        if ((exthFlags and 0x40) != 0 && exthStart + 12 <= rec0.size &&
            String(rec0, exthStart, 4, Charsets.ISO_8859_1) == "EXTH"
        ) {
            val exthCount = readU32BE(rec0, exthStart + 8).toInt().coerceIn(0, 4096)
            var pos = exthStart + 12
            for (i in 0 until exthCount) {
                if (pos + 8 > rec0.size) break
                val recType = readU32BE(rec0, pos).toInt()
                val recLen = readU32BE(rec0, pos + 4).toInt()
                if (recLen < 8 || pos + recLen > rec0.size) break
                val dataOffset = pos + 8
                val dataLen = recLen - 8
                when (recType) {
                    100 -> if (author == null) author = String(rec0, dataOffset, dataLen, textEncoding).trim().ifEmpty { null }
                    101 -> if (publisher == null) publisher = String(rec0, dataOffset, dataLen, textEncoding).trim().ifEmpty { null }
                    103 -> if (synopsis == null) synopsis = Jsoup.parse(String(rec0, dataOffset, dataLen, textEncoding)).text().trim().ifEmpty { null }
                    106 -> if (publishDate == null) publishDate = String(rec0, dataOffset, dataLen, textEncoding).trim().ifEmpty { null }
                    201 -> if (dataLen >= 4) coverOffset = readU32BE(rec0, dataOffset).toInt()
                    202 -> if (dataLen >= 4) thumbOffset = readU32BE(rec0, dataOffset).toInt()
                    503 -> updatedTitle = String(rec0, dataOffset, dataLen, textEncoding).trim().ifEmpty { null }
                    524 -> if (language == null) language = String(rec0, dataOffset, dataLen, textEncoding).trim().ifEmpty { null }
                }
                pos += recLen
            }
        }

        val chosenCoverOffset = coverOffset?.takeIf { it >= 0 } ?: thumbOffset?.takeIf { it >= 0 }
        val coverRecordIndex = if (firstImageIndex > 0 && chosenCoverOffset != null) {
            val idx = firstImageIndex + chosenCoverOffset
            if (idx in firstImageIndex until pdb.recordCount) idx else null
        } else {
            null
        }

        return MobiMetadata(
            title = updatedTitle ?: fullName ?: pdb.dbName.ifBlank { null },
            author = author,
            publisher = publisher,
            synopsis = synopsis,
            publishDate = publishDate,
            language = language,
            compression = compression,
            encryptionType = encryptionType,
            textRecordCount = textRecordCount,
            textEncoding = textEncoding,
            firstImageIndex = firstImageIndex,
            coverRecordIndex = coverRecordIndex,
            huffRecordOffset = huffOffset,
            huffRecordCount = huffCount,
            extraDataFlags = extraDataFlags,
        )
    }

    private fun extractCoverBytes(channel: FileChannel, pdb: PalmDbHeader, meta: MobiMetadata): ByteArray? {
        meta.coverRecordIndex?.let { idx ->
            readRecord(channel, pdb, idx)?.takeIf { isValidImageBytes(it) }?.let { return it }
        }
        if (meta.firstImageIndex > 0) {
            val scanLimit = minOf(pdb.recordCount, meta.firstImageIndex + 8)
            for (idx in meta.firstImageIndex until scanLimit) {
                val bytes = readRecord(channel, pdb, idx) ?: continue
                if (bytes.size >= 4096 && isValidImageBytes(bytes)) return bytes
            }
            for (idx in meta.firstImageIndex until scanLimit) {
                val bytes = readRecord(channel, pdb, idx) ?: continue
                if (isValidImageBytes(bytes)) return bytes
            }
        }
        return null
    }

    private fun decodeAndSplitBook(
        channel: FileChannel,
        pdb: PalmDbHeader,
        meta: MobiMetadata,
        canonicalSource: String,
    ): ParsedMobiBook {
        val huffDecoder = if (meta.compression == COMPRESSION_HUFFCDIC) {
            buildHuffCdicDecoder(channel, pdb, meta)
        } else {
            null
        }

        val textOut = ByteArrayOutputStream((meta.textRecordCount * 4096).coerceIn(4096, 32 * 1024 * 1024))
        for (i in 1..meta.textRecordCount) {
            val raw = readRecord(channel, pdb, i) ?: continue
            val usableLen = stripExtraTrailingBytesLength(raw, meta.extraDataFlags)
            if (usableLen <= 0) continue
            val chunk = when (meta.compression) {
                COMPRESSION_NONE -> if (usableLen == raw.size) raw else raw.copyOf(usableLen)
                COMPRESSION_PALMDOC -> decompressPalmDoc(raw, usableLen)
                COMPRESSION_HUFFCDIC -> huffDecoder?.decompress(raw, usableLen)
                    ?: throw IOException("Failed to initialize HUFF/CDIC tables")
                else -> throw IOException("Unsupported MOBI compression: ${meta.compression}")
            }
            textOut.write(chunk)
        }

        val rawHtml = textOut.toByteArray().toString(meta.textEncoding)
        val rewrittenHtml = rewriteMobiImageTags(rawHtml, canonicalSource, meta.firstImageIndex, pdb.recordCount)
        val chapters = splitMobiHtmlIntoChapters(rewrittenHtml)

        var totalChars = 0
        for (ch in chapters) {
            totalChars += ch.wordCount
        }
        return ParsedMobiBook(
            canonicalSource = canonicalSource,
            metadata = meta,
            chapters = chapters,
            totalCharCount = totalChars,
            pureTextCharCount = totalChars,
        )
    }

    // -------------------------------------------------------------------------
    // Decompressors: PalmDOC LZ77 & HUFF/CDIC
    // -------------------------------------------------------------------------

    internal fun stripExtraTrailingBytesLength(record: ByteArray, extraFlags: Int): Int {
        if (extraFlags == 0 || record.isEmpty()) return record.size
        var end = record.size
        var flags = extraFlags ushr 1
        while (flags != 0 && end > 0) {
            if ((flags and 1) != 0) {
                // Backward variable-width integer (MSB 0x80 marks the leftmost byte of the length)
                var size = 0
                var shift = 0
                var pos = end - 1
                var count = 0
                while (pos >= 0 && count < 4) {
                    val b = record[pos].toInt() and 0xFF
                    size = size or ((b and 0x7F) shl shift)
                    shift += 7
                    pos--
                    count++
                    if ((b and 0x80) != 0) break
                }
                end = (end - size).coerceAtLeast(0)
            }
            flags = flags ushr 1
        }
        if ((extraFlags and 1) != 0 && end > 0) {
            val overlap = (record[end - 1].toInt() and 0x03) + 1
            end = (end - overlap).coerceAtLeast(0)
        }
        return end.coerceIn(0, record.size)
    }

    internal fun decompressPalmDoc(input: ByteArray, length: Int = input.size): ByteArray {
        val out = ByteArrayOutputStream(length * 2)
        var i = 0
        while (i < length) {
            val b = input[i++].toInt() and 0xFF
            when {
                b == 0 -> out.write(0)
                b in 1..8 -> {
                    val count = minOf(b, length - i)
                    out.write(input, i, count)
                    i += count
                }
                b in 9..0x7F -> out.write(b)
                b in 0x80..0xBF -> {
                    if (i >= length) break
                    val next = input[i++].toInt() and 0xFF
                    val pair = (b shl 8) or next
                    val distance = (pair ushr 3) and 0x07FF
                    val copyLen = (pair and 0x07) + 3
                    val cur = out.toByteArray()
                    if (distance > 0 && distance <= cur.size) {
                        var srcPos = cur.size - distance
                        val appended = ByteArray(copyLen)
                        for (k in 0 until copyLen) {
                            val v = if (srcPos < cur.size) cur[srcPos] else appended[srcPos - cur.size]
                            appended[k] = v
                            srcPos++
                        }
                        out.write(appended)
                    }
                }
                else -> {
                    out.write(' '.code)
                    out.write(b xor 0x80)
                }
            }
        }
        return out.toByteArray()
    }

    private class HuffCdicDecoder(
        private val dict1CodeLen: IntArray,
        private val dict1Term: BooleanArray,
        private val dict1MaxCode: IntArray,
        private val minCode: LongArray,
        private val maxCode: LongArray,
        private val dictEntries: List<Pair<ByteArray, Boolean>>,
    ) {
        fun decompress(input: ByteArray, length: Int): ByteArray {
            val out = ByteArrayOutputStream(length * 2)
            unpackSlice(input, 0, length * 8, out, depth = 0)
            return out.toByteArray()
        }

        private fun unpackSlice(
            data: ByteArray,
            startBit: Int,
            totalBits: Int,
            out: ByteArrayOutputStream,
            depth: Int,
        ) {
            if (depth > 32) throw IOException("HUFF/CDIC recursion depth exceeded")
            var bitPos = startBit
            val endBit = startBit + totalBits
            while (bitPos < endBit) {
                val x = readBits64(data, bitPos)
                val top8 = ((x ushr 56) and 0xFFL).toInt()
                var codeLen = dict1CodeLen[top8]
                var maxC = dict1MaxCode[top8].toLong() and 0xFFFFFFFFL
                val term = dict1Term[top8]
                var code: Long
                if (!term) {
                    while (codeLen < 32) {
                        val candidate = x ushr (64 - codeLen)
                        if (candidate <= maxCode[codeLen]) break
                        codeLen++
                    }
                    maxC = maxCode[codeLen]
                }
                if (codeLen <= 0 || bitPos + codeLen > endBit) break
                code = x ushr (64 - codeLen)
                bitPos += codeLen
                val dictIdx = ((maxC - code) + minCode[codeLen]).toInt()
                if (dictIdx !in dictEntries.indices) break
                val (slice, isLeaf) = dictEntries[dictIdx]
                if (isLeaf) {
                    out.write(slice)
                } else {
                    unpackSlice(slice, 0, slice.size * 8, out, depth + 1)
                }
            }
        }

        private fun readBits64(data: ByteArray, bitPos: Int): Long {
            val byteIdx = bitPos ushr 3
            val bitOff = bitPos and 7
            var acc = 0L
            for (k in 0 until 9) {
                val b = if (byteIdx + k < data.size) (data[byteIdx + k].toLong() and 0xFFL) else 0L
                if (k < 8) {
                    acc = (acc shl 8) or b
                } else if (bitOff > 0) {
                    acc = (acc shl bitOff) or (b ushr (8 - bitOff))
                }
            }
            return if (bitOff == 0) acc else acc
        }
    }

    private fun buildHuffCdicDecoder(
        channel: FileChannel,
        pdb: PalmDbHeader,
        meta: MobiMetadata,
    ): HuffCdicDecoder {
        if (meta.huffRecordOffset <= 0 || meta.huffRecordCount < 2) {
            throw IOException("Missing HUFF/CDIC records")
        }
        val huffRec = readRecord(channel, pdb, meta.huffRecordOffset)
            ?: throw IOException("Unable to read HUFF record")
        if (huffRec.size < 24 || String(huffRec, 0, 4, Charsets.ISO_8859_1) != "HUFF") {
            throw IOException("Invalid HUFF header")
        }
        val off1 = readU32BE(huffRec, 16).toInt()
        val off2 = readU32BE(huffRec, 20).toInt()

        val dict1CodeLen = IntArray(256)
        val dict1Term = BooleanArray(256)
        val dict1MaxCode = IntArray(256)
        for (i in 0 until 256) {
            val v = readU32LE(huffRec, off1 + i * 4)
            dict1CodeLen[i] = (v and 0x1FL).toInt()
            dict1Term[i] = (v and 0x80L) != 0L
            dict1MaxCode[i] = (v ushr 8).toInt()
        }

        val minCode = LongArray(33)
        val maxCode = LongArray(33)
        for (k in 1..32) {
            val base = off2 + (k - 1) * 8
            val minV = readU32LE(huffRec, base)
            val maxV = readU32LE(huffRec, base + 4)
            minCode[k] = minV
            maxCode[k] = ((maxV + 1L) shl (32 - k)) - 1L
        }

        val dictEntries = ArrayList<Pair<ByteArray, Boolean>>(1024)
        for (r in 1 until meta.huffRecordCount) {
            val cdic = readRecord(channel, pdb, meta.huffRecordOffset + r) ?: continue
            if (cdic.size < 16 || String(cdic, 0, 4, Charsets.ISO_8859_1) != "CDIC") continue
            val phrases = readU32BE(cdic, 8).toInt()
            val bits = readU32BE(cdic, 12).toInt().coerceIn(1, 16)
            val n = minOf(1 shl bits, phrases - dictEntries.size)
            for (i in 0 until n) {
                val entryOff = 16 + readU16BE(cdic, 16 + i * 2)
                if (entryOff + 2 > cdic.size) break
                val blen = readU16BE(cdic, entryOff)
                val len = blen and 0x7FFF
                val isLeaf = (blen and 0x8000) != 0
                val payloadStart = entryOff + 2
                val payloadEnd = (payloadStart + len).coerceAtMost(cdic.size)
                dictEntries.add(cdic.copyOfRange(payloadStart, payloadEnd) to isLeaf)
            }
        }
        return HuffCdicDecoder(dict1CodeLen, dict1Term, dict1MaxCode, minCode, maxCode, dictEntries)
    }

    // -------------------------------------------------------------------------
    // HTML Image Rewriting & Chapter Splitting
    // -------------------------------------------------------------------------

    internal fun rewriteMobiImageTags(
        html: String,
        canonicalSource: String,
        firstImageIndex: Int,
        totalRecordCount: Int,
    ): String {
        if (firstImageIndex <= 0 || !html.contains("<img", ignoreCase = true)) return html
        return imgTagRegex.replace(html) { match ->
            val attrs = match.groupValues[1]
            val recMatch = recIndexAttrRegex.find(attrs) ?: return@replace match.value
            val oneBased = recMatch.groupValues[1].toIntOrNull() ?: return@replace match.value
            if (oneBased <= 0) return@replace match.value
            val targetRec = firstImageIndex + oneBased - 1
            if (targetRec !in firstImageIndex until totalRecordCount) return@replace match.value
            val uri = "sq-mobi://$canonicalSource?rec=$targetRec"
            val cleanedAttrs = srcAttrRegex.replace(attrs, "").trim()
            "<img src=\"$uri\" $cleanedAttrs />"
        }
    }

    internal fun splitMobiHtmlIntoChapters(html: String): List<ParsedMobiChapter> {
        val bodyHtml = extractBodyInnerHtml(html)
        val rawSections: List<String> = run {
            val byPageBreak = pageBreakRegex.split(bodyHtml)
                .map { it.trim() }
                .filter { sectionHasVisibleContent(it) }
            if (byPageBreak.size >= 2) {
                byPageBreak
            } else {
                val byHeading = headingSplitRegex.split(bodyHtml)
                    .map { it.trim() }
                    .filter { sectionHasVisibleContent(it) }
                if (byHeading.size >= 2) {
                    byHeading
                } else {
                    chunkLongHtmlSection(bodyHtml)
                }
            }
        }

        val finalSections = ArrayList<String>(rawSections.size)
        for (sec in rawSections) {
            if (sec.length > MAX_CHAPTER_CHUNK_CHARS * 3) {
                finalSections.addAll(chunkLongHtmlSection(sec))
            } else {
                finalSections.add(sec)
            }
        }

        if (finalSections.isEmpty()) {
            return listOf(
                ParsedMobiChapter(
                    title = "正文",
                    html = "<html><body>$bodyHtml</body></html>",
                    wordCount = countVisibleChars(bodyHtml),
                ),
            )
        }

        return finalSections.mapIndexed { idx, sec ->
            val title = deriveChapterTitle(sec, idx)
            val wordCount = countVisibleChars(sec)
            ParsedMobiChapter(
                title = title,
                html = "<html><body>$sec</body></html>",
                wordCount = wordCount,
            )
        }
    }

    private fun extractBodyInnerHtml(html: String): String {
        val bodyOpen = Regex("""<body\b[^>]*>""", RegexOption.IGNORE_CASE).find(html)
        if (bodyOpen != null) {
            val start = bodyOpen.range.last + 1
            val end = html.lastIndexOf("</body>", ignoreCase = true).let { if (it > start) it else html.length }
            return html.substring(start, end)
        }
        return html
    }

    private fun sectionHasVisibleContent(sec: String): Boolean {
        if (sec.isBlank()) return false
        if (sec.contains("<img", ignoreCase = true)) return true
        val plain = htmlTagStripRegex.replace(sec, "").replace("&nbsp;", " ").trim()
        return plain.isNotEmpty()
    }

    private fun chunkLongHtmlSection(html: String): List<String> {
        val trimmed = html.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.length <= MAX_CHAPTER_CHUNK_CHARS) return listOf(trimmed)
        val out = ArrayList<String>()
        var cursor = 0
        val n = trimmed.length
        while (cursor < n) {
            val idealEnd = (cursor + MAX_CHAPTER_CHUNK_CHARS).coerceAtMost(n)
            if (idealEnd >= n) {
                val tail = trimmed.substring(cursor).trim()
                if (sectionHasVisibleContent(tail)) out.add(tail)
                break
            }
            var splitAt = trimmed.indexOf("</p>", idealEnd, ignoreCase = true).let { if (it >= 0) it + 4 else -1 }
            if (splitAt < 0 || splitAt - cursor > MAX_CHAPTER_CHUNK_CHARS + 4096) {
                splitAt = trimmed.indexOf("</div>", idealEnd, ignoreCase = true).let { if (it >= 0) it + 6 else -1 }
            }
            if (splitAt < 0 || splitAt - cursor > MAX_CHAPTER_CHUNK_CHARS + 4096) {
                splitAt = trimmed.indexOf('\n', idealEnd).let { if (it >= 0) it + 1 else idealEnd }
            }
            val piece = trimmed.substring(cursor, splitAt).trim()
            if (sectionHasVisibleContent(piece)) out.add(piece)
            cursor = splitAt
        }
        return out
    }

    private fun deriveChapterTitle(sectionHtml: String, idx: Int): String {
        val hMatch = headingExtractRegex.find(sectionHtml)
        if (hMatch != null) {
            val clean = Jsoup.parse(hMatch.groupValues[1]).text().trim()
            if (clean.isNotEmpty() && clean.length <= 60) return clean
        }
        val plainLines = Jsoup.parse(sectionHtml).text()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val firstLine = plainLines.firstOrNull().orEmpty()
        if (firstLine.isNotEmpty() && chineseChapterRegex.matches(firstLine)) {
            return firstLine
        }
        if (plainLines.isEmpty() && sectionHtml.contains("<img", ignoreCase = true)) {
            return if (idx == 0) "封面" else "插图 ${idx + 1}"
        }
        if (firstLine.length in 2..28 && plainLines.size >= 2) {
            return firstLine
        }
        return "第 ${idx + 1} 章"
    }

    private fun countVisibleChars(html: String): Int {
        val text = htmlTagStripRegex.replace(html, "")
        var count = 0
        for (ch in text) {
            if (!ch.isWhitespace()) count++
        }
        return count
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun isValidImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true // JPEG
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true // PNG
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true // GIF
        if (b0 == 0x42 && b1 == 0x4D) return true // BMP
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte()
        ) return true // WEBP
        return false
    }

    private fun saveCoverThumbnail(bytes: ByteArray, bookDir: File): String? {
        if (bytes.isEmpty()) return null
        val coverFile = File(bookDir, "cover.jpg")
        val decoded: Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while (bounds.outWidth / sampleSize > COVER_MAX_SIDE_PX * 2 ||
                    bounds.outHeight / sampleSize > COVER_MAX_SIDE_PX * 2
                ) {
                    sampleSize *= 2
                }
            }
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }.getOrNull()

        if (decoded != null) {
            try {
                val maxSide = maxOf(decoded.width, decoded.height)
                val target = if (maxSide > COVER_MAX_SIDE_PX) {
                    val scale = COVER_MAX_SIDE_PX.toFloat() / maxSide.toFloat()
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    decoded
                }
                try {
                    FileOutputStream(coverFile).use { fos ->
                        target.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                    }
                } finally {
                    if (target !== decoded) target.recycle()
                }
                if (coverFile.exists() && coverFile.length() > 0L) return coverFile.absolutePath
            } finally {
                decoded.recycle()
            }
        }
        return runCatching {
            coverFile.writeBytes(bytes)
            coverFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.getOrNull()
    }

    private fun queryUriSize(resolver: ContentResolver, uri: Uri): Long {
        return runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }

    private fun decodeNullTerminated(bytes: ByteArray, offset: Int, maxLen: Int, charset: Charset): String {
        var len = 0
        while (len < maxLen && offset + len < bytes.size && bytes[offset + len].toInt() != 0) {
            len++
        }
        return String(bytes, offset, len, charset).trim()
    }

    private fun readU16BE(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    private fun readU32BE(buf: ByteArray, off: Int): Long =
        ((buf[off].toLong() and 0xFFL) shl 24) or
            ((buf[off + 1].toLong() and 0xFFL) shl 16) or
            ((buf[off + 2].toLong() and 0xFFL) shl 8) or
            (buf[off + 3].toLong() and 0xFFL)

    private fun readU32LE(buf: ByteArray, off: Int): Long =
        (buf[off].toLong() and 0xFFL) or
            ((buf[off + 1].toLong() and 0xFFL) shl 8) or
            ((buf[off + 2].toLong() and 0xFFL) shl 16) or
            ((buf[off + 3].toLong() and 0xFFL) shl 24)
}
