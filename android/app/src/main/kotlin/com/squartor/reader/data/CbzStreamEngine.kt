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
import org.jsoup.parser.Parser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Pure-Kotlin streaming CBZ comic archive engine powered by [SafZipReader]:
 * - Zero external dependencies, zero-copy SAF `content://` support (`LINKED_URI`) with managed copy fallback.
 * - Natural numeric path sorting (`ch1/page2.jpg` before `ch1/page10.jpg`), skipping `__MACOSX/`, dotfiles, and non-image files.
 * - Optional `ComicInfo.xml` metadata extraction (title / series / author / publisher / summary).
 * - Automatic cover extraction from the first sorted page into `bookDir/cover.jpg` (capped at 720px).
 * - Emits per-page image-only [EpubBlock]s so CBZ plugs natively into SQuartor's 144Hz Manga Engine
 *   (direct full-book scroll stream, paged RTL/LTR, dual-page spread, pinch-zoom, loupe, and gallery).
 */
object CbzStreamEngine {

    private const val COVER_MAX_SIDE_PX = 720
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    data class ComicInfoMeta(
        val title: String? = null,
        val series: String? = null,
        val author: String? = null,
        val publisher: String? = null,
        val summary: String? = null,
    )

    fun isImageEntryName(rawName: String): Boolean {
        val norm = rawName.replace('\\', '/').trim()
        if (norm.isEmpty() || norm.endsWith("/")) return false
        val segments = norm.split('/')
        for (seg in segments) {
            if (seg.equals("__MACOSX", ignoreCase = true) || seg.startsWith(".")) {
                return false
            }
        }
        val base = segments.lastOrNull().orEmpty()
        if (base.equals("thumbs.db", ignoreCase = true) || base.equals("desktop.ini", ignoreCase = true)) {
            return false
        }
        val dot = base.lastIndexOf('.')
        if (dot <= 0 || dot >= base.lastIndex) return false
        val ext = base.substring(dot + 1).lowercase()
        return ext in IMAGE_EXTENSIONS
    }

    /**
     * Natural numeric comparator for archive entry paths so `vol1/2.jpg` sorts before `vol1/10.jpg`
     * and `001.png` sorts before `002.png`, matching comic page ordering.
     */
    fun naturalComparePath(a: String, b: String): Int {
        val segA = a.replace('\\', '/').trim('/').split('/')
        val segB = b.replace('\\', '/').trim('/').split('/')
        val minSeg = minOf(segA.size, segB.size)
        for (i in 0 until minSeg) {
            val cmp = naturalCompareSegment(segA[i], segB[i])
            if (cmp != 0) return cmp
        }
        return segA.size.compareTo(segB.size)
    }

    private fun naturalCompareSegment(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        val na = a.length
        val nb = b.length
        while (ia < na && ib < nb) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                val startA = ia
                while (ia < na && a[ia].isDigit()) ia++
                val startB = ib
                while (ib < nb && b[ib].isDigit()) ib++

                var trimA = startA
                while (trimA < ia - 1 && a[trimA] == '0') trimA++
                var trimB = startB
                while (trimB < ib - 1 && b[trimB] == '0') trimB++

                val lenA = ia - trimA
                val lenB = ib - trimB
                if (lenA != lenB) return lenA.compareTo(lenB)
                for (k in 0 until lenA) {
                    val d = a[trimA + k].compareTo(b[trimB + k])
                    if (d != 0) return d
                }
                // Tie-break on leading zero count for deterministic order
                val rawLenA = ia - startA
                val rawLenB = ib - startB
                if (rawLenA != rawLenB) return rawLenA.compareTo(rawLenB)
            } else {
                val la = ca.lowercaseChar()
                val lb = cb.lowercaseChar()
                if (la != lb) return la.compareTo(lb)
                ia++
                ib++
            }
        }
        return (na - ia).compareTo(nb - ib)
    }

    fun listSortedImageEntries(reader: SafZipReader): List<SafZipEntry> {
        return reader.entries
            .asSequence()
            .filter { !it.isDirectory && isImageEntryName(it.name) }
            .sortedWith { a, b -> naturalComparePath(a.name, b.name) }
            .toList()
    }

    fun parseComicInfoXml(xmlText: String): ComicInfoMeta? {
        if (xmlText.isBlank()) return null
        return runCatching {
            val doc = Jsoup.parse(xmlText, "", Parser.xmlParser())
            fun firstText(vararg tags: String): String? {
                for (tag in tags) {
                    val v = doc.getElementsByTag(tag).firstOrNull()?.text()?.trim()
                    if (!v.isNullOrBlank()) return v
                }
                return null
            }
            val title = firstText("Title", "title")
            val series = firstText("Series", "series")
            val author = firstText("Writer", "Penciller", "Author", "Artist", "writer", "author")
            val publisher = firstText("Publisher", "Imprint", "publisher")
            val summary = firstText("Summary", "Notes", "summary")
            if (title == null && series == null && author == null && publisher == null && summary == null) {
                null
            } else {
                ComicInfoMeta(
                    title = title,
                    series = series,
                    author = author,
                    publisher = publisher,
                    summary = summary,
                )
            }
        }.getOrNull()
    }

    private fun readComicInfo(reader: SafZipReader): ComicInfoMeta? {
        val entry = reader.entries.firstOrNull { !it.isDirectory && it.name.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true) }
            ?: return null
        if (entry.uncompressedSize <= 0L || entry.uncompressedSize > 512 * 1024L) return null
        val bytes = runCatching { reader.readEntryBytes(entry) }.getOrNull() ?: return null
        val text = bytes.toString(Charsets.UTF_8)
        return parseComicInfoXml(text)
    }

    fun importCbz(
        cbzFile: File,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry {
        if (!cbzFile.exists() || !cbzFile.isFile || cbzFile.length() <= 0L) {
            throw IOException("CBZ file not found: ${cbzFile.absolutePath}")
        }
        bookDir.mkdirs()

        val managedFile = File(bookDir, BookFormat.cbz.managedFileName())
        val effectiveStorageMode: BookStorageMode
        val canonicalSource: String
        if (storageMode == BookStorageMode.LINKED_URI && AppContentResolverHolder.isContentUri(sourceUri)) {
            effectiveStorageMode = BookStorageMode.LINKED_URI
            canonicalSource = sourceUri!!.trim()
        } else if (storageMode == BookStorageMode.LINKED_URI) {
            effectiveStorageMode = BookStorageMode.LINKED_URI
            canonicalSource = cbzFile.absolutePath
        } else {
            effectiveStorageMode = BookStorageMode.MANAGED_COPY
            if (cbzFile.canonicalPath != managedFile.canonicalPath) {
                cbzFile.copyTo(managedFile, overwrite = true)
            }
            canonicalSource = managedFile.absolutePath
        }

        val fileSizeBytes = cbzFile.length().coerceAtLeast(0L)
        val fallbackBaseName = cbzFile.nameWithoutExtension.trim().ifBlank { "未命名漫画" }

        return SafZipReader.open(cbzFile).use { reader ->
            buildBookEntryFromReader(
                reader = reader,
                canonicalSource = canonicalSource,
                fallbackBaseName = fallbackBaseName,
                bookDir = bookDir,
                id = id,
                storageMode = effectiveStorageMode,
                sourceUri = sourceUri,
                fileSizeBytes = fileSizeBytes,
            )
        }
    }

    fun importCbzFromUri(
        uri: Uri,
        displayName: String,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.LINKED_URI,
        contentResolver: ContentResolver,
    ): BookEntry {
        bookDir.mkdirs()
        val uriString = uri.toString()
        val rawName = displayName.trim().ifBlank { uri.lastPathSegment?.substringAfterLast('/') ?: "comic.cbz" }
        val fallbackBaseName = rawName.substringBeforeLast('.', rawName).trim().ifBlank { "未命名漫画" }

        if (storageMode == BookStorageMode.LINKED_URI) {
            val linkedEntry = runCatching {
                SafZipReader.open(contentResolver, uri).use { reader ->
                    buildBookEntryFromReader(
                        reader = reader,
                        canonicalSource = uriString,
                        fallbackBaseName = fallbackBaseName,
                        bookDir = bookDir,
                        id = id,
                        storageMode = BookStorageMode.LINKED_URI,
                        sourceUri = uriString,
                        fileSizeBytes = reader.fileSize.coerceAtLeast(0L),
                    )
                }
            }.getOrNull()
            if (linkedEntry != null) return linkedEntry
        }

        // Managed copy fallback when SAF URI is non-seekable or managed copy was requested
        val managedFile = File(bookDir, BookFormat.cbz.managedFileName())
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(managedFile).use { output -> input.copyTo(output) }
        } ?: throw IOException("Unable to open CBZ stream for $uri")
        if (!managedFile.exists() || managedFile.length() <= 0L) {
            throw IOException("Empty CBZ stream for $uri")
        }
        return importCbz(
            cbzFile = managedFile,
            bookDir = bookDir,
            id = id,
            storageMode = BookStorageMode.MANAGED_COPY,
            sourceUri = uriString,
        )
    }

    private fun buildBookEntryFromReader(
        reader: SafZipReader,
        canonicalSource: String,
        fallbackBaseName: String,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode,
        sourceUri: String?,
        fileSizeBytes: Long,
    ): BookEntry {
        val imageEntries = listSortedImageEntries(reader)
        if (imageEntries.isEmpty()) {
            throw IOException("CBZ archive contains no supported images")
        }
        val comicInfo = readComicInfo(reader)
        val rawTitle = comicInfo?.title?.takeIf { it.isNotBlank() }
            ?: cleanBookTitle(fallbackBaseName).ifBlank { fallbackBaseName }
        val author = comicInfo?.author?.takeIf { it.isNotBlank() } ?: "CBZ 漫画"

        val coverPath = runCatching {
            val firstBytes = reader.readEntryBytes(imageEntries.first())
            saveCoverThumbnail(firstBytes, bookDir)
        }.getOrNull()

        val chapters = imageEntries.mapIndexed { idx, entry ->
            ReaderChapter(
                title = "第 ${idx + 1} 页",
                href = entry.name,
                filePath = buildCbzImageUri(canonicalSource, entry.name),
                wordCount = 0,
            )
        }

        return BookEntry(
            id = id,
            title = rawTitle,
            author = author,
            format = BookFormat.cbz,
            bookDir = bookDir.absolutePath,
            sourcePath = canonicalSource,
            importedAtMillis = System.currentTimeMillis(),
            chapters = chapters,
            coverPath = coverPath,
            currentChapterIndex = 0,
            currentPage = 0,
            pageCount = 1,
            progress = 0.0,
            wordCount = 0,
            pureTextCharCount = 0,
            storageMode = storageMode,
            sourceUri = sourceUri,
            fileSizeBytes = fileSizeBytes,
            synopsis = comicInfo?.summary,
            publisher = comicInfo?.publisher,
            seriesOverride = comicInfo?.series?.takeIf { it.isNotBlank() },
        )
    }

    private fun saveCoverThumbnail(bytes: ByteArray, bookDir: File): String? {
        if (bytes.isEmpty()) return null
        val coverFile = File(bookDir, "cover.jpg")
        // In pure JVM unit tests Android's BitmapFactory may not decode; fall back to writing raw bytes safely.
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
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()

        if (decoded != null) {
            try {
                val maxSide = maxOf(decoded.width, decoded.height)
                val target = if (maxSide > COVER_MAX_SIDE_PX) {
                    val scale = COVER_MAX_SIDE_PX.toFloat() / maxSide.toFloat()
                    val tw = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val th = (decoded.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, tw, th, true)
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
                if (coverFile.exists() && coverFile.length() > 0L) {
                    return coverFile.absolutePath
                }
            } finally {
                decoded.recycle()
            }
        }
        return runCatching {
            coverFile.writeBytes(bytes)
            coverFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.getOrNull()
    }

    fun buildCbzImageUri(canonicalSource: String, entryName: String): String {
        val encoded = runCatching { URLEncoder.encode(entryName, "UTF-8").replace("+", "%20") }
            .getOrDefault(entryName)
        return "sq-cbz://$canonicalSource?entry=$encoded"
    }

    fun parseCbzImageUri(
        imageUri: String,
        fallbackCbzPath: String = "",
        fallbackBookDir: String = "",
        fallbackSourceUri: String? = null,
    ): Pair<String, String>? {
        val raw = imageUri.trim()
        if (!raw.startsWith("sq-cbz://", ignoreCase = true)) return null
        val rest = raw.substring("sq-cbz://".length)
        val rawSource: String
        val rawEntry: String
        val qIdx = rest.lastIndexOf("?entry=")
        if (qIdx >= 0) {
            rawSource = rest.substring(0, qIdx)
            rawEntry = decodeLooseComponent(rest.substring(qIdx + "?entry=".length))
        } else {
            val hashIdx = rest.lastIndexOf('#')
            if (hashIdx >= 0) {
                rawSource = rest.substring(0, hashIdx)
                rawEntry = decodeLooseComponent(rest.substring(hashIdx + 1))
            } else {
                rawSource = rest
                rawEntry = ""
            }
        }
        if (rawEntry.isBlank()) return null
        val resolvedSource = resolveCbzSource(rawSource, fallbackCbzPath, fallbackBookDir, fallbackSourceUri)
            ?: return null
        return resolvedSource to rawEntry
    }

    fun resolveCbzSource(
        primarySource: String,
        fallbackCbzPath: String = "",
        fallbackBookDir: String = "",
        fallbackSourceUri: String? = null,
    ): String? {
        val candidates = listOfNotNull(
            primarySource.trim().takeIf { it.isNotEmpty() },
            fallbackCbzPath.trim().takeIf { it.isNotEmpty() },
            fallbackBookDir.trim().takeIf { it.isNotEmpty() }?.let { File(it, BookFormat.cbz.managedFileName()).absolutePath },
            fallbackSourceUri?.trim()?.takeIf { it.isNotEmpty() },
        )
        for (cand in candidates) {
            if (AppContentResolverHolder.isContentUri(cand)) return cand
            val cleanPath = if (cand.startsWith("file://", ignoreCase = true)) {
                runCatching { Uri.parse(cand).path }.getOrNull() ?: cand.removePrefix("file://")
            } else {
                cand
            }
            val f = File(cleanPath)
            if (f.exists() && f.isFile && f.length() > 0L) return f.absolutePath
        }
        return null
    }

    fun readChapterBlocks(
        chapter: ReaderChapter,
        fallbackCbzPath: String = "",
        fallbackBookDir: String = "",
        fallbackSourceUri: String? = null,
    ): List<EpubBlock> {
        val parsed = parseCbzImageUri(
            imageUri = chapter.filePath,
            fallbackCbzPath = fallbackCbzPath,
            fallbackBookDir = fallbackBookDir,
            fallbackSourceUri = fallbackSourceUri,
        )
        val imageSrc = if (parsed != null) {
            buildCbzImageUri(parsed.first, parsed.second)
        } else {
            val resolved = resolveCbzSource(fallbackCbzPath, "", fallbackBookDir, fallbackSourceUri)
            val entryName = chapter.href.trim()
            if (resolved != null && entryName.isNotEmpty()) {
                buildCbzImageUri(resolved, entryName)
            } else {
                return emptyList()
            }
        }
        return listOf(
            EpubBlock(
                kind = "image",
                text = "",
                imageSrc = imageSrc,
            ),
        )
    }

    fun readCbzImageBytes(imageUri: String): ByteArray? {
        val (source, entryName) = parseCbzImageUri(imageUri) ?: return null
        return runCatching {
            SafZipReader.withReader(source) { reader ->
                val target = resolveCbzEntry(reader, entryName) ?: return@withReader null
                reader.readEntryBytes(target)
            }
        }.getOrNull()
    }

    fun readCbzImageBounds(imageUri: String): Pair<Int, Int>? {
        val (source, entryName) = parseCbzImageUri(imageUri) ?: return null
        return runCatching {
            SafZipReader.withReader(source) { reader ->
                val target = resolveCbzEntry(reader, entryName) ?: return@withReader null
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val headerBuf = ByteArray(65_536)
                var headerLen = 0
                reader.openEntryStream(target).use { raw ->
                    while (headerLen < headerBuf.size) {
                        val n = raw.read(headerBuf, headerLen, headerBuf.size - headerLen)
                        if (n <= 0) break
                        headerLen += n
                    }
                }
                if (headerLen > 0) {
                    BitmapFactory.decodeByteArray(headerBuf, 0, headerLen, opts)
                }
                if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                    val full = reader.readEntryBytes(target)
                    if (full.isNotEmpty()) {
                        BitmapFactory.decodeByteArray(full, 0, full.size, opts)
                    }
                }
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    opts.outWidth to opts.outHeight
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun readCbzImageBoundsRatio(imageUri: String): Float? =
        readCbzImageBounds(imageUri)?.let { (w, h) -> (w.toFloat() / h.toFloat()).coerceIn(0.25f, 4.0f) }

    fun listCbzGalleryImages(book: BookEntry): List<BookImageItem> {
        if (book.format != BookFormat.cbz || book.chapters.isEmpty()) return emptyList()
        val resolvedSource = resolveCbzSource(
            primarySource = book.sourcePath,
            fallbackCbzPath = "",
            fallbackBookDir = book.bookDir,
            fallbackSourceUri = book.sourceUri,
        )
        return book.chapters.mapIndexedNotNull { idx, ch ->
            val src = when {
                ch.filePath.startsWith("sq-cbz://", ignoreCase = true) -> ch.filePath
                resolvedSource != null && ch.href.isNotBlank() -> buildCbzImageUri(resolvedSource, ch.href)
                else -> null
            } ?: return@mapIndexedNotNull null
            BookImageItem(
                index = idx,
                imageSrc = src,
                chapterIndex = idx,
                chapterTitle = ch.title.ifBlank { "第 ${idx + 1} 页" },
                altText = "",
                estimatedCharOffset = 0,
                isColorPage = idx == 0,
            )
        }
    }

    private fun resolveCbzEntry(reader: SafZipReader, entryName: String): SafZipEntry? {
        reader.getEntry(entryName)?.let { return it }
        val norm = entryName.replace('\\', '/').trimStart('/')
        reader.getEntry(norm)?.let { return it }
        return reader.entries.firstOrNull {
            !it.isDirectory && it.name.replace('\\', '/').trimStart('/').equals(norm, ignoreCase = true)
        }
    }

    private fun decodeLooseComponent(encoded: String): String {
        return runCatching {
            URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(encoded)
    }
}
