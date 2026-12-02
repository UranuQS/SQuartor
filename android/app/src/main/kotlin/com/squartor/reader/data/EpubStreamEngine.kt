package com.squartor.reader.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.cleanBookTitle
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.util.zip.ZipEntry
import kotlin.math.max
import kotlin.math.min

enum class InlineStyleKind {
    BOLD,
    ITALIC,
    UNDERLINE,
    STRIKETHROUGH,
    CODE,
    COLOR,
    FONT_SCALE,
    FOOTNOTE_REF,
}

data class InlineStyleSpan(
    val start: Int,
    val end: Int,
    val kind: InlineStyleKind,
    val noteLabel: String? = null,
    val noteContent: String? = null,
    val colorArgb: Int? = null,
    val fontScale: Float? = null,
)

enum class CssLengthUnit {
    PX,
    PERCENT,
    EM,
    VW,
    VH,
    AUTO,
    NONE,
}

data class CssLength(
    val value: Float,
    val unit: CssLengthUnit,
) {
    companion object {
        val AUTO = CssLength(0f, CssLengthUnit.AUTO)
        val NONE = CssLength(0f, CssLengthUnit.NONE)
    }
}

data class ImageSizeHint(
    val width: CssLength? = null,
    val height: CssLength? = null,
    val maxWidth: CssLength? = null,
    val maxHeight: CssLength? = null,
)

data class EpubBlock(
    val kind: String,
    val text: String,
    val imageSrc: String? = null,
    val inlineSpans: List<InlineStyleSpan> = emptyList(),
    val align: String? = null,
    val noIndent: Boolean = false,
    val imageSizeHint: ImageSizeHint? = null,
)

object EpubStreamEngine {

    private data class SpineItem(
        val idref: String,
        val linear: Boolean,
        val properties: String,
    )

    private data class TocItem(
        val title: String,
        val href: String,
        val depth: Int,
    )

    private data class TocResult(
        val items: List<TocItem>,
        val docTitle: String? = null,
    )

    private data class ChapterBoundary(
        val spineIndex: Int,
        val title: String,
        val href: String,
        val anchor: String? = null,
        val depth: Int = 0,
        val order: Int = 0,
    )

    private data class HrefParts(
        val path: String,
        val fragment: String?,
    )

    private val chapterNumRegex = Regex("""(\d+)""")

    internal data class CssDeclarations(
        var colorArgb: Int? = null,
        var align: String? = null,
        var bold: Boolean? = null,
        var italic: Boolean? = null,
        var underline: Boolean? = null,
        var strikethrough: Boolean? = null,
        var fontScale: Float? = null,
        var noIndent: Boolean? = null,
        var displayNone: Boolean? = null,
        var backgroundImageHref: String? = null,
        var width: CssLength? = null,
        var height: CssLength? = null,
        var maxWidth: CssLength? = null,
        var maxHeight: CssLength? = null,
    )

    internal data class CssRule(
        val selectorChain: List<String>,
        val specificity: Int,
        val order: Int,
        val decl: CssDeclarations,
    )

    fun clearCache() {
        SafZipReader.evictAll()
        EpubMediaAndResourceReader.clearZipIndexCache()
        EpubHtmlBlockParser.clearCssCache()
    }

    internal fun findExistingBookCover(bookDir: File): File? =
        EpubMediaAndResourceReader.findExistingBookCover(bookDir)

    internal fun compressAndSaveCover(
        rawBytes: ByteArray,
        bookDir: File,
        maxDimensionPx: Int = 900,
        deleteLegacyOnSuccess: Boolean = true,
    ): String? = EpubMediaAndResourceReader.compressAndSaveCover(
        rawBytes = rawBytes,
        bookDir = bookDir,
        maxDimensionPx = maxDimensionPx,
        deleteLegacyOnSuccess = deleteLegacyOnSuccess,
    )

    fun importEpub(
        sourceFile: File,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
        displayNameOverride: String? = null,
    ): BookEntry {
        bookDir.mkdirs()
        val persistentFile = File(bookDir, "book.epub")
        val canLinkDirectly = storageMode == BookStorageMode.LINKED_URI &&
            sourceFile.exists() &&
            sourceFile.isFile &&
            sourceFile.canRead()
        val targetEpub = if (canLinkDirectly) {
            sourceFile
        } else {
            if (sourceFile.canonicalPath != persistentFile.canonicalPath) {
                sourceFile.copyTo(persistentFile, overwrite = true)
            }
            if (!persistentFile.exists() || persistentFile.length() <= 0L) {
                throw IllegalStateException("Failed to copy EPUB into managed book directory")
            }
            persistentFile
        }
        val resolvedStorageMode = if (
            runCatching { targetEpub.canonicalPath == persistentFile.canonicalPath }.getOrDefault(false)
        ) {
            BookStorageMode.MANAGED_COPY
        } else {
            BookStorageMode.LINKED_URI
        }
        val fallbackName = displayNameOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?.substringBeforeLast('.')
            ?: sourceFile.nameWithoutExtension

        return SafZipReader.open(targetEpub).use { reader ->
            importEpubFromReader(
                reader = reader,
                epubSourcePath = targetEpub.absolutePath,
                fallbackNameWithoutExt = fallbackName,
                bookDir = bookDir,
                id = id,
                resolvedStorageMode = resolvedStorageMode,
                sourceUri = sourceUri,
                fileSizeBytes = targetEpub.length().coerceAtLeast(0L),
            )
        }
    }

    /**
     * Zero-copy SAF `content://` EPUB import.
     * When [storageMode] is [BookStorageMode.LINKED_URI] and [uri] is seekable via
     * `ContentResolver.openFileDescriptor`, reads metadata/TOC/cover directly from [uri]
     * without copying `book.epub` into app internal storage (0 bytes of book payload stored).
     * Falls back to streaming into `bookDir/book.epub` (`MANAGED_COPY`) only when requested
     * or when the content provider does not support seekable file descriptors.
     */
    fun importEpubFromUri(
        uri: Uri,
        displayName: String,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.LINKED_URI,
        contentResolver: ContentResolver? = AppContentResolverHolder.getContentResolver(),
    ): BookEntry {
        val resolver = contentResolver
            ?: throw IllegalStateException("ContentResolver not initialized for SAF EPUB import")
        bookDir.mkdirs()
        val uriString = uri.toString()
        val fallbackName = displayName.substringBeforeLast('.').ifBlank { displayName.ifBlank { "未命名书籍" } }

        if (storageMode == BookStorageMode.LINKED_URI) {
            val directEntry = runCatching {
                SafZipReader.open(resolver, uri).use { reader ->
                    importEpubFromReader(
                        reader = reader,
                        epubSourcePath = uriString,
                        fallbackNameWithoutExt = fallbackName,
                        bookDir = bookDir,
                        id = id,
                        resolvedStorageMode = BookStorageMode.LINKED_URI,
                        sourceUri = uriString,
                        fileSizeBytes = reader.fileSize.coerceAtLeast(0L),
                    )
                }
            }.getOrNull()
            if (directEntry != null) {
                return directEntry
            }
        }

        // Managed copy path or non-seekable content URI fallback: stream directly into bookDir/book.epub
        val persistentFile = File(bookDir, "book.epub")
        resolver.openInputStream(uri)?.use { input ->
            persistentFile.outputStream().use { out ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("Failed to open InputStream for SAF URI: $uriString")
        if (!persistentFile.exists() || persistentFile.length() <= 0L) {
            throw IllegalStateException("Copied EPUB from SAF URI is empty: $uriString")
        }
        return importEpub(
            sourceFile = persistentFile,
            bookDir = bookDir,
            id = id,
            storageMode = BookStorageMode.MANAGED_COPY,
            sourceUri = uriString,
            displayNameOverride = displayName,
        )
    }

    private fun importEpubFromReader(
        reader: SafZipReader,
        epubSourcePath: String,
        fallbackNameWithoutExt: String,
        bookDir: File,
        id: String,
        resolvedStorageMode: BookStorageMode,
        sourceUri: String?,
        fileSizeBytes: Long,
    ): BookEntry {
        val zipIndex = EpubMediaAndResourceReader.getOrBuildZipIndex(reader)
        val entries = reader.entries.filter { !it.isDirectory }
        val containerEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, "META-INF/container.xml")
            ?: throw IllegalArgumentException("Invalid EPUB: missing META-INF/container.xml")
        val containerXml = Jsoup.parse(EpubMediaAndResourceReader.readEntryString(reader, containerEntry), "", Parser.xmlParser())
        val rootFilePath = containerXml.select("rootfile")
            .mapNotNull { it.attr("full-path").takeIf(String::isNotBlank) }
            .firstOrNull()
            ?: throw IllegalArgumentException("Invalid EPUB: missing rootfile full-path")

        val opfEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, rootFilePath)
            ?: throw IllegalArgumentException("Invalid EPUB: OPF file not found: $rootFilePath")
        val opfXml = Jsoup.parse(EpubMediaAndResourceReader.readEntryString(reader, opfEntry), "", Parser.xmlParser())
        val opfDir = EpubMediaAndResourceReader.posixDirname(rootFilePath)

        val rawTitle = firstTextByLocalName(opfXml, "title")?.trim()
        val rawAuthor = firstTextByLocalName(opfXml, "creator")?.trim()
        val opfExtendedMeta = extractOpfExtendedMeta(opfXml)
        val fallbackTitle = cleanBookTitle(fallbackNameWithoutExt)
        val bookTitle = cleanBookTitle(if (!rawTitle.isNullOrEmpty()) rawTitle else fallbackTitle)
        val bookAuthor = if (!rawAuthor.isNullOrEmpty()) rawAuthor else "未知作者"

        val manifest = EpubMediaAndResourceReader.parseOpfManifest(opfXml, opfDir)

        val spine = opfXml.getElementsByTag("itemref")
            .map { item ->
                SpineItem(
                    idref = item.attr("idref").trim(),
                    linear = !item.attr("linear").trim().equals("no", ignoreCase = true),
                    properties = item.attr("properties").trim(),
                )
            }
            .filter { item ->
                val manifestItem = manifest[item.idref]
                item.linear && manifestItem != null && isReadableDocument(manifestItem.mediaType)
            }

        val tocResult = readTocFromSafZip(reader, entries, manifest)

        val guideTocHref = opfXml.getElementsByTag("reference")
            .firstOrNull { it.attr("type").equals("toc", ignoreCase = true) }
            ?.attr("href")
            ?.takeIf { it.isNotBlank() }
        val normalizedGuideTocHref = guideTocHref?.let {
            normalizeEpubHref(EpubMediaAndResourceReader.posixJoin(opfDir, it.substringBefore('#')))
        }

        var coverPath: String? = null
        val coverEntryHref = EpubMediaAndResourceReader.findCoverEntryHref(opfXml, manifest)
        if (coverEntryHref != null) {
            val coverEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, coverEntryHref)
            if (coverEntry != null) {
                try {
                    val rawCoverBytes = reader.readEntryBytes(coverEntry)
                    coverPath = compressAndSaveCover(rawCoverBytes, bookDir)
                } catch (_: Throwable) {
                }
            }
        }

        val readableItems = spine
            .mapNotNull { manifest[it.idref] }
            .filter { EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, it.fullHref) != null }
            .ifEmpty {
                manifest.values.filter {
                    isReadableDocument(it.mediaType) &&
                        EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, it.fullHref) != null
                }
            }

        val indexByHref = HashMap<String, Int>(readableItems.size)
        for (i in readableItems.indices) {
            indexByHref[readableItems[i].fullHref] = i
        }

        val boundaries = mutableListOf<ChapterBoundary>()
        if (tocResult.items.isNotEmpty() && readableItems.isNotEmpty()) {
            // When a manga/comic EPUB mixes genuine episode headings (e.g. "第1話 ...", "Chapter 1")
            // alongside redundant per-page entries ("第 001 頁", "Page 001"), drop the redundant
            // per-page boilerplate so each episode automatically spans all of its pages.
            val perPageTocRegex = Regex("^(?:第\\s*\\d+\\s*[页頁]|page\\s*\\d+|p\\.?\\s*\\d+|\\d{1,4})$", RegexOption.IGNORE_CASE)
            val perPageCount = tocResult.items.count { perPageTocRegex.matches(it.title.trim()) }
            val realChapterCount = tocResult.items.size - perPageCount
            val effectiveTocItems = if (perPageCount >= 10 && realChapterCount >= 2) {
                tocResult.items.filterNot { perPageTocRegex.matches(it.title.trim()) }
            } else {
                tocResult.items
            }
            val resolvedIndices = MutableList<Int?>(effectiveTocItems.size) { null }
            for (i in effectiveTocItems.indices) {
                val item = effectiveTocItems[i]
                val parts = splitEpubHref(item.href)
                var index = indexByHref[parts.path]
                if (index == null) {
                    val normalizedPath = parts.path.lowercase().replace('\\', '/')
                    for ((entryKey, entryIdx) in indexByHref) {
                        val entryNorm = entryKey.lowercase().replace('\\', '/')
                        if (entryNorm.endsWith(normalizedPath) || normalizedPath.endsWith(entryNorm)) {
                            index = entryIdx
                            break
                        }
                    }
                }
                if (index == null) {
                    val targetBase = EpubMediaAndResourceReader.posixBasename(parts.path).lowercase()
                    if (targetBase.isNotEmpty()) {
                        for ((entryKey, entryIdx) in indexByHref) {
                            if (EpubMediaAndResourceReader.posixBasename(entryKey).lowercase() == targetBase) {
                                index = entryIdx
                                break
                            }
                        }
                    }
                }
                if (index == null) {
                    val titleLower = item.title.lowercase()
                    if (titleLower.contains("封面") || titleLower.contains("表紙") || titleLower.contains("cover")) {
                        val firstBase = EpubMediaAndResourceReader.posixBasename(readableItems.first().fullHref).lowercase()
                        if (firstBase.contains("cover") || firstBase.contains("title") || firstBase.startsWith("c0")) {
                            index = 0
                        }
                    }
                }
                resolvedIndices[i] = index
            }

            for (i in effectiveTocItems.indices) {
                if (resolvedIndices[i] == null) {
                    var prevIndex: Int? = null
                    for (p in i - 1 downTo 0) {
                        if (resolvedIndices[p] != null) {
                            prevIndex = resolvedIndices[p]
                            break
                        }
                    }
                    var nextIndex: Int? = null
                    for (n in i + 1 until effectiveTocItems.size) {
                        if (resolvedIndices[n] != null) {
                            nextIndex = resolvedIndices[n]
                            break
                        }
                    }
                    resolvedIndices[i] = when {
                        prevIndex == null && nextIndex != null -> 0
                        prevIndex != null && nextIndex == null -> min(prevIndex + 1, readableItems.size - 1)
                        prevIndex != null && nextIndex != null -> {
                            if (nextIndex > prevIndex + 1) prevIndex + 1 else prevIndex
                        }
                        else -> min(i, readableItems.size - 1)
                    }
                }
            }

            for (i in effectiveTocItems.indices) {
                val item = effectiveTocItems[i]
                val parts = splitEpubHref(item.href)
                val index = (resolvedIndices[i] ?: 0).coerceIn(0, readableItems.size - 1)
                boundaries.add(
                    ChapterBoundary(
                        spineIndex = index,
                        title = item.title,
                        href = item.href,
                        anchor = parts.fragment,
                        depth = item.depth,
                        order = boundaries.size,
                    )
                )
            }

            boundaries.sortWith(compareBy<ChapterBoundary> { it.spineIndex }.thenBy { it.order })

            if (boundaries.isNotEmpty() && boundaries.first().spineIndex > 0) {
                val firstItem = readableItems.first()
                val firstEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, firstItem.fullHref)
                val raw = if (firstEntry != null) EpubMediaAndResourceReader.readEntryString(reader, firstEntry) else ""
                val doc = Jsoup.parse(raw)
                val heading = doc.selectFirst("h1, h2, h3, h4, h5, h6")?.text()?.trim()
                val docTitle = doc.selectFirst("title")?.text()?.trim()
                val chapterTitle = when {
                    !tocResult.docTitle.isNullOrEmpty() -> tocResult.docTitle
                    !heading.isNullOrEmpty() -> heading
                    !docTitle.isNullOrEmpty() -> docTitle
                    bookTitle.isNotEmpty() -> bookTitle
                    else -> "封面"
                }
                boundaries.add(
                    0,
                    ChapterBoundary(
                        spineIndex = 0,
                        title = chapterTitle,
                        href = firstItem.fullHref,
                        depth = 0,
                        order = -1,
                    )
                )
            }
        }

        if (boundaries.isEmpty() && readableItems.isNotEmpty()) {
            for (i in readableItems.indices) {
                val item = readableItems[i]
                if (normalizedGuideTocHref != null && item.fullHref == normalizedGuideTocHref) {
                    continue
                }
                val entry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, item.fullHref)
                val raw = if (entry != null) EpubMediaAndResourceReader.readEntryString(reader, entry) else ""
                val doc = Jsoup.parse(raw)
                val heading = doc.selectFirst("h1, h2, h3, h4, h5, h6")?.text()?.trim()
                val docTitle = doc.selectFirst("title")?.text()?.trim()
                val chapterTitle = when {
                    !heading.isNullOrEmpty() -> heading
                    !docTitle.isNullOrEmpty() -> docTitle
                    else -> "第 ${i + 1} 节"
                }
                boundaries.add(
                    ChapterBoundary(
                        spineIndex = i,
                        title = chapterTitle,
                        href = item.fullHref,
                        depth = 0,
                        order = boundaries.size,
                    )
                )
            }
        }

        val wordCountByHref = HashMap<String, Int>(readableItems.size)
        var totalEstimatedWords = 0
        for (item in readableItems) {
            val entry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, item.fullHref)
            if (entry != null) {
                val raw = EpubMediaAndResourceReader.readEntryString(reader, entry)
                val count = EpubHtmlBlockParser.estimateHtmlWordCount(raw)
                wordCountByHref[item.fullHref] = count
                totalEstimatedWords += count
            }
        }
        // Pure-image manga/artbook EPUBs genuinely have 0 text words; never synthesize a bogus
        // word count from compressed image archive bytes (`fileSizeBytes * 0.38` turned a 145MB manga into 5803.5万字).

        val dedupedBoundaries = mutableListOf<ChapterBoundary>()
        for (b in boundaries) {
            val prev = dedupedBoundaries.lastOrNull()
            if (prev != null && prev.spineIndex == b.spineIndex) {
                val prevAnchor = prev.anchor?.trim().orEmpty()
                val currAnchor = b.anchor?.trim().orEmpty()
                if (currAnchor.isNotEmpty() && prevAnchor == currAnchor) {
                    continue
                }
                if (currAnchor.isEmpty() && prevAnchor.isEmpty()) {
                    val trimmedTitle = b.title.trim()
                    if (trimmedTitle.isEmpty() || trimmedTitle == prev.title.trim()) {
                        continue
                    }
                    dedupedBoundaries.add(b.copy(anchor = "@title:$trimmedTitle"))
                    continue
                }
            }
            dedupedBoundaries.add(b)
        }
        val chapters = mutableListOf<ReaderChapter>()
        for (i in dedupedBoundaries.indices) {
            val boundary = dedupedBoundaries[i]
            val nextBoundary = dedupedBoundaries.getOrNull(i + 1)
            val endAnchor = if (nextBoundary?.spineIndex == boundary.spineIndex) {
                nextBoundary.anchor ?: nextBoundary.title.trim().takeIf { it.isNotEmpty() }?.let { "@title:$it" }
            } else {
                null
            }

            val startSpine = boundary.spineIndex
            val endSpine = when {
                nextBoundary == null -> readableItems.size
                nextBoundary.spineIndex == boundary.spineIndex -> boundary.spineIndex + 1
                else -> max(boundary.spineIndex + 1, nextBoundary.spineIndex)
            }

            val safeStart = startSpine.coerceIn(0, readableItems.size)
            val safeEnd = endSpine.coerceIn(safeStart, readableItems.size)
            val chapterSpineItems = readableItems.subList(safeStart, safeEnd)
            val spineHrefs = if (chapterSpineItems.isNotEmpty()) {
                chapterSpineItems.joinToString("|") { it.fullHref }
            } else if (readableItems.isNotEmpty()) {
                readableItems[boundary.spineIndex.coerceIn(0, readableItems.size - 1)].fullHref
            } else {
                boundary.href.substringBefore('#')
            }

            val chapterWords = if (chapterSpineItems.isNotEmpty()) {
                chapterSpineItems.sumOf { wordCountByHref[it.fullHref] ?: 0 }
            } else if (readableItems.isNotEmpty()) {
                wordCountByHref[readableItems[boundary.spineIndex.coerceIn(0, readableItems.size - 1)].fullHref] ?: 0
            } else {
                0
            }
            chapters.add(
                ReaderChapter(
                    title = boundary.title.ifBlank { "第 ${i + 1} 章" },
                    href = boundary.href,
                    filePath = "sq-epub://$epubSourcePath#$spineHrefs",
                    anchor = boundary.anchor,
                    endAnchor = endAnchor,
                    tocDepth = boundary.depth,
                    wordCount = chapterWords.takeIf { it > 0 },
                )
            )
        }

        return BookEntry(
            id = id,
            title = bookTitle,
            author = bookAuthor,
            format = BookFormat.epub,
            bookDir = bookDir.absolutePath,
            sourcePath = epubSourcePath,
            importedAtMillis = System.currentTimeMillis(),
            chapters = chapters,
            coverPath = coverPath,
            wordCount = totalEstimatedWords.takeIf { it > 0 },
            pureTextCharCount = if (readableItems.isNotEmpty()) totalEstimatedWords else null,
            storageMode = resolvedStorageMode,
            sourceUri = sourceUri,
            fileSizeBytes = fileSizeBytes,
            synopsis = opfExtendedMeta.synopsis,
            publisher = opfExtendedMeta.publisher,
            publishDate = opfExtendedMeta.publishDate,
            language = opfExtendedMeta.language,
            tags = opfExtendedMeta.tags,
        )
    }

    fun importEpubDirect(
        sourceFile: File,
        bookDir: File,
        id: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry = importEpub(sourceFile, bookDir, id, storageMode, sourceUri)

    fun extractCoverIfMissing(epubPath: String, bookDir: File): String? =
        EpubMediaAndResourceReader.extractCoverIfMissing(epubPath, bookDir)

    /**
     * 轻量提取待导入 EPUB 的封面字节（支持本地路径与 SAF `content://` URI），供目录选书封面宫格异步渲染。
     */
    fun extractCoverThumbnailBytes(
        context: Context,
        localPath: String?,
        documentUri: String?,
    ): ByteArray? = EpubMediaAndResourceReader.extractCoverThumbnailBytes(context, localPath, documentUri)

    fun readChapterBlocks(
        chapter: ReaderChapter,
        fallbackEpubPath: String = "",
    ): List<EpubBlock> {
        val rawFilePath = chapter.filePath.trim()
        // Handle legacy extracted HTML files on disk if present
        if (!rawFilePath.startsWith("sq-epub://") && rawFilePath.isNotEmpty()) {
            val directFile = File(rawFilePath)
            if (directFile.exists() && directFile.isFile && !rawFilePath.endsWith(".epub", ignoreCase = true)) {
                return try {
                    val html = directFile.readText(Charsets.UTF_8)
                    val blocks = parseHtmlToBlocks(
                        html = html,
                        epubPath = fallbackEpubPath,
                        entryHref = chapter.href.substringBefore('#'),
                        startAnchor = chapter.anchor,
                        endAnchor = chapter.endAnchor,
                    )
                    blocks.ifEmpty { listOf(EpubBlock(kind = "heading", text = chapter.title)) }
                } catch (_: Throwable) {
                    listOf(EpubBlock(kind = "heading", text = chapter.title))
                }
            }
        }

        val (parsedEpubPath, parsedHrefs) = EpubMediaAndResourceReader.parseChapterFilePath(chapter, fallbackEpubPath)
        val resolvedEpubPath = resolveEpubSource(parsedEpubPath)
            ?: fallbackEpubPath.takeIf { it.isNotBlank() }?.let { resolveEpubSource(it) }
            ?: parsedEpubPath
        val blocks = readChapterBlocks(
            epubPath = resolvedEpubPath,
            entryHref = parsedHrefs,
            startAnchor = chapter.anchor,
            endAnchor = chapter.endAnchor,
        )
        return blocks.ifEmpty {
            listOf(EpubBlock(kind = "heading", text = chapter.title))
        }
    }

    fun readChapterBlocks(
        epubPath: String,
        chapter: ReaderChapter,
    ): List<EpubBlock> = readChapterBlocks(chapter = chapter, fallbackEpubPath = epubPath)

    fun loadChapterBlocks(
        chapter: ReaderChapter,
        fallbackEpubPath: String = "",
    ): List<EpubBlock> = readChapterBlocks(chapter = chapter, fallbackEpubPath = fallbackEpubPath)

    fun loadChapterBlocks(
        book: BookEntry,
        chapterIndex: Int,
    ): List<EpubBlock> {
        if (book.chapters.isEmpty()) return emptyList()
        val chapter = book.chapters[chapterIndex.coerceIn(0, book.chapters.size - 1)]
        val fallback = book.sourcePath.ifBlank { book.sourceUri.orEmpty() }
        return readChapterBlocks(chapter = chapter, fallbackEpubPath = fallback)
    }

    fun parseChapterBlocks(
        chapter: ReaderChapter,
        fallbackEpubPath: String = "",
    ): List<EpubBlock> = readChapterBlocks(chapter = chapter, fallbackEpubPath = fallbackEpubPath)

    fun readChapterBlocks(
        epubPath: String,
        entryHref: String,
        startAnchor: String? = null,
        endAnchor: String? = null,
    ): List<EpubBlock> {
        val resolvedSource = resolveEpubSource(epubPath) ?: return emptyList()
        val hrefList = entryHref.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (hrefList.isEmpty()) return emptyList()

        val result = mutableListOf<EpubBlock>()
        val crossFileNotesCache = HashMap<String, Map<String, String>>()
        try {
            SafZipReader.withReader(resolvedSource) { reader ->
                val zipIndex = EpubMediaAndResourceReader.getOrBuildZipIndex(reader)
                val resolveCrossFileFootnote = buildCrossFileFootnoteResolver(reader, zipIndex, crossFileNotesCache)
                val epubKey = "${reader.sourceKey}:${reader.fileSize}"
                for ((idx, targetHref) in hrefList.withIndex()) {
                    val zipEntry = resolveChapterZipEntry(reader, zipIndex, targetHref, hrefList.size) ?: continue
                    val rawHtml = EpubMediaAndResourceReader.readEntryString(reader, zipEntry)
                    val entryDir = EpubMediaAndResourceReader.posixDirname(zipEntry.name.substringBefore('#'))
                    val externalCssRules = EpubHtmlBlockParser.loadCssRulesForHtml(
                        epubKey = epubKey,
                        html = rawHtml,
                        entryDir = entryDir,
                        reader = reader,
                        zipIndex = zipIndex,
                    )
                    val effectiveStartAnchor = if (idx == 0) startAnchor else null
                    val effectiveEndAnchor = if (idx == hrefList.lastIndex) endAnchor else null
                    val entryBlocks = parseHtmlToBlocks(
                        html = rawHtml,
                        epubPath = resolvedSource,
                        entryHref = zipEntry.name,
                        startAnchor = effectiveStartAnchor,
                        endAnchor = effectiveEndAnchor,
                        footnoteResolver = resolveCrossFileFootnote,
                        externalCssRules = externalCssRules,
                    )
                    result.addAll(entryBlocks)
                }
            }
        } catch (_: Throwable) {
        }
        return result
    }

    private fun buildCrossFileFootnoteResolver(
        reader: SafZipReader,
        zipIndex: EpubZipIndex,
        crossFileNotesCache: HashMap<String, Map<String, String>>,
    ): (String, String) -> String? = { targetHref, fragmentId ->
        val normalizedTarget = normalizeEpubHref(targetHref.substringBefore('#'))
        val fragKey = EpubMediaAndResourceReader.decodeLooseUriComponent(fragmentId).trim()
        if (normalizedTarget.isEmpty() || fragKey.isEmpty()) {
            null
        } else {
            val notesMap = crossFileNotesCache.getOrPut(normalizedTarget) {
                val targetEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, normalizedTarget)
                if (targetEntry != null) {
                    val targetDoc = Jsoup.parse(EpubMediaAndResourceReader.readEntryString(reader, targetEntry))
                    EpubHtmlBlockParser.extractFootnoteDefinitions(targetDoc.body())
                } else {
                    emptyMap()
                }
            }
            notesMap[fragKey] ?: notesMap[fragKey.lowercase()]
        }
    }

    private fun resolveChapterZipEntry(
        reader: SafZipReader,
        zipIndex: EpubZipIndex,
        targetHref: String,
        hrefListSize: Int,
    ): SafZipEntry? {
        var zipEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, targetHref)
        if (zipEntry == null) {
            val xhtmlNames = zipIndex.xhtmlRawNames
            val num = chapterNumRegex.find(targetHref)?.groupValues?.getOrNull(1)?.toIntOrNull()
            var fallbackName: String? = null
            if (num != null) {
                fallbackName = xhtmlNames.getOrNull(num) ?: xhtmlNames.getOrNull(num - 1)
            }
            if (fallbackName == null && xhtmlNames.isNotEmpty() && hrefListSize == 1) {
                fallbackName = xhtmlNames.first()
            }
            if (fallbackName != null) {
                zipEntry = reader.getEntry(fallbackName)
            }
        }
        return zipEntry
    }

    fun readChapterText(
        chapter: ReaderChapter,
        fallbackEpubPath: String = "",
    ): String {
        return readChapterBlocks(chapter, fallbackEpubPath)
            .mapNotNull { block ->
                when (block.kind) {
                    "image" -> null
                    else -> block.text.takeIf { it.isNotBlank() }
                }
            }
            .joinToString("\n\n")
    }

    fun readChapterText(
        epubPath: String,
        chapter: ReaderChapter,
    ): String = readChapterText(chapter = chapter, fallbackEpubPath = epubPath)

    fun readEpubImageBounds(imageUri: String): Pair<Int, Int>? =
        EpubMediaAndResourceReader.readEpubImageBounds(imageUri)

    fun readEpubImageBoundsRatio(imageUri: String): Float? =
        EpubMediaAndResourceReader.readEpubImageBoundsRatio(imageUri)

    fun readEpubImageBytes(epubPath: String, entryHref: String): ByteArray? =
        EpubMediaAndResourceReader.readEpubImageBytes(epubPath, entryHref)

    fun readEpubImageBytes(imageUri: String): ByteArray? =
        readEpubImageBytes(imageUri, "")

    fun getCachedFixedLayoutMetadata(epubPath: String, bookDirHint: String = ""): EpubFixedLayoutMetadata? =
        EpubMediaAndResourceReader.getCachedFixedLayoutMetadata(epubPath, bookDirHint)

    fun inspectFixedLayout(epubPath: String, bookDirHint: String = ""): EpubFixedLayoutMetadata? =
        EpubMediaAndResourceReader.inspectFixedLayout(epubPath, bookDirHint)

    fun readEpubEntryBytes(epubPath: String, entryHref: String, bookDirHint: String = ""): ByteArray? =
        EpubMediaAndResourceReader.readEpubEntryBytes(epubPath, entryHref, bookDirHint)

    fun resolveEpubResourceMimeType(path: String): String =
        EpubMediaAndResourceReader.resolveEpubResourceMimeType(path)

    fun parseFixedLayoutViewport(html: String): Pair<Int, Int>? =
        EpubMediaAndResourceReader.parseFixedLayoutViewport(html)

    fun estimateWordCount(text: String): Int =
        EpubHtmlBlockParser.estimateWordCount(text)

    internal fun parseHtmlToBlocks(
        html: String,
        epubPath: String,
        entryHref: String,
        startAnchor: String?,
        endAnchor: String?,
        footnoteResolver: ((targetHref: String, fragmentId: String) -> String?)? = null,
        externalCssRules: List<CssRule> = emptyList(),
    ): List<EpubBlock> = EpubHtmlBlockParser.parseHtmlToBlocks(
        html = html,
        epubPath = epubPath,
        entryHref = entryHref,
        startAnchor = startAnchor,
        endAnchor = endAnchor,
        footnoteResolver = footnoteResolver,
        externalCssRules = externalCssRules,
    )

    internal fun parseCssStylesheet(cssText: String, orderOffset: Int = 0): List<CssRule> =
        EpubHtmlBlockParser.parseCssStylesheet(cssText, orderOffset)

    internal fun parseCssColor(rawValue: String): Int? =
        EpubHtmlBlockParser.parseCssColor(rawValue)

    internal fun mergeStyleSpans(spans: List<InlineStyleSpan>): List<InlineStyleSpan> =
        EpubHtmlBlockParser.mergeStyleSpans(spans)

    private fun readTocFromSafZip(
        reader: SafZipReader,
        entries: List<SafZipEntry>,
        manifest: Map<String, EpubManifestItem>,
    ): TocResult {
        val navItem = manifest.values.firstOrNull { item ->
            item.properties.split(Regex("""\s+""")).contains("nav")
        }
        if (navItem != null) {
            val entry = findSafZipEntry(entries, navItem.fullHref)
            if (entry != null) {
                val document = Jsoup.parse(EpubMediaAndResourceReader.readEntryString(reader, entry))
                val navDocTitle = document.selectFirst("title")?.text()?.trim()
                val base = EpubMediaAndResourceReader.posixDirname(navItem.fullHref)
                val nav = document.selectFirst("nav[epub\\:type=toc], nav[type=toc], nav")
                val scope = nav ?: document
                val links = scope.select("a[href]")
                val items = links.map { anchor ->
                    var depth = 0
                    var parent = anchor.parent()
                    while (parent != null && parent != nav) {
                        val tag = parent.tagName().lowercase()
                        if (tag == "ol" || tag == "ul") {
                            depth += 1
                        }
                        parent = parent.parent()
                    }
                    val rawHref = anchor.attr("href").trim()
                    val title = anchor.text().trim().replace(Regex("""\s+"""), " ").ifEmpty { "章节" }
                    TocItem(
                        title = title,
                        href = resolveEpubHref(base, rawHref),
                        depth = (depth - 1).coerceIn(0, 99),
                    )
                }
                if (items.isNotEmpty()) {
                    return TocResult(items = items, docTitle = navDocTitle)
                }
            }
        }

        val ncxItem = manifest.values.firstOrNull { item ->
            item.mediaType.lowercase().contains("ncx") || item.href.lowercase().endsWith(".ncx")
        }
        if (ncxItem != null) {
            val entry = findSafZipEntry(entries, ncxItem.fullHref)
            if (entry != null) {
                val xml = Jsoup.parse(EpubMediaAndResourceReader.readEntryString(reader, entry), "", Parser.xmlParser())
                val docTitleEl = xml.getElementsByTag("docTitle").firstOrNull()
                val ncxDocTitle = docTitleEl?.let { firstTextByLocalName(it, "text")?.trim() }
                val base = EpubMediaAndResourceReader.posixDirname(ncxItem.fullHref)
                val items = xml.getElementsByTag("navPoint").mapNotNull { point ->
                    val labelEl = point.children().firstOrNull { it.tagName().substringAfterLast(':').equals("navLabel", ignoreCase = true) }
                    val text = (labelEl?.let { firstTextByLocalName(it, "text") }
                        ?: firstTextByLocalName(point, "text")
                        ?: "章节").trim().ifEmpty { "章节" }
                    val contentEl = point.children().firstOrNull { it.tagName().substringAfterLast(':').equals("content", ignoreCase = true) }
                        ?: point.getElementsByTag("content").firstOrNull()
                    val src = contentEl?.attr("src")?.trim() ?: ""
                    if (src.isEmpty()) return@mapNotNull null
                    var depth = 0
                    var p = point.parent()
                    while (p != null) {
                        if (p.tagName().substringAfterLast(':').equals("navPoint", ignoreCase = true)) {
                            depth += 1
                        }
                        p = p.parent()
                    }
                    TocItem(
                        title = text,
                        href = resolveEpubHref(base, src),
                        depth = depth,
                    )
                }
                if (items.isNotEmpty()) {
                    return TocResult(items = items, docTitle = ncxDocTitle)
                }
            }
        }

        return TocResult(items = emptyList())
    }

    internal fun findSafZipEntry(entries: List<SafZipEntry>, relativeHref: String): SafZipEntry? =
        EpubMediaAndResourceReader.findSafZipEntry(entries, relativeHref)

    internal fun findZipEntry(entries: List<ZipEntry>, relativeHref: String): ZipEntry? =
        EpubMediaAndResourceReader.findZipEntry(entries, relativeHref)

    internal fun resolveEpubSource(epubPath: String, bookDirHint: String = ""): String? =
        EpubMediaAndResourceReader.resolveEpubSource(epubPath, bookDirHint)

    private fun firstTextByLocalName(root: Element, localName: String): String? {
        for (el in root.allElements) {
            if (el === root) continue
            val tagLocal = el.tagName().substringAfterLast(':')
            if (tagLocal.equals(localName, ignoreCase = true)) {
                val text = el.text().trim()
                if (text.isNotEmpty()) return text
            }
        }
        return null
    }

    private fun isReadableDocument(mediaType: String): Boolean {
        val lower = mediaType.lowercase()
        return lower.contains("xhtml") || lower == "text/html" || lower == "application/xml"
    }

    fun normalizeEpubHref(href: String): String =
        EpubMediaAndResourceReader.normalizeEpubHref(href)

    fun resolveEpubHref(baseDir: String, href: String): String =
        EpubMediaAndResourceReader.resolveEpubHref(baseDir, href)

    private fun splitEpubHref(href: String): HrefParts {
        val pathPart = normalizeEpubHref(href.substringBefore('#'))
        val fragment = if (href.contains('#')) {
            EpubMediaAndResourceReader.decodeLooseUriComponent(href.substringAfter('#')).takeIf { it.isNotEmpty() }
        } else {
            null
        }
        return HrefParts(path = pathPart, fragment = fragment)
    }

    internal fun normalizeFootnoteBadgeLabel(raw: String): String =
        EpubHtmlBlockParser.normalizeFootnoteBadgeLabel(raw)

    internal fun normalizeReaderPunctuation(input: String): String =
        EpubHtmlBlockParser.normalizeReaderPunctuation(input)

    internal fun openResolvedEpubFile(epubPath: String, bookDirHint: String = ""): File? =
        EpubMediaAndResourceReader.resolveEpubFile(epubPath, bookDirHint)

    internal fun extractOpfExtendedMeta(opfXml: Element): BookExtendedMeta {
        val rawDesc = opfXml.allElements.firstOrNull {
            it !== opfXml && it.tagName().substringAfterLast(':').equals("description", ignoreCase = true)
        }?.let { el ->
            val inner = el.text().trim()
            if (inner.isEmpty()) el.html().trim() else inner
        }
        val cleanSynopsis = rawDesc?.takeIf { it.isNotEmpty() }?.let { desc ->
            val doc = Jsoup.parse(desc)
            doc.select("br").append("\\n")
            doc.select("p, div, li").prepend("\\n")
            val text = doc.text()
                .replace("\\n", "\n")
                .replace(Regex("""[ \t\u00A0]+"""), " ")
                .replace(Regex(""" *\n *"""), "\n")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
            text.takeIf { it.isNotEmpty() }
        }
        val publisher = firstTextByLocalName(opfXml, "publisher")
        val publishDate = firstTextByLocalName(opfXml, "date")?.take(32)
        val language = firstTextByLocalName(opfXml, "language")
        val tags = buildList {
            for (el in opfXml.allElements) {
                if (el === opfXml) continue
                if (!el.tagName().substringAfterLast(':').equals("subject", ignoreCase = true)) continue
                val raw = el.text().trim()
                if (raw.isEmpty()) continue
                for (part in raw.split(',', '，', ';', '；')) {
                    val clean = part.trim()
                    if (clean.isNotEmpty() && !contains(clean)) {
                        add(clean)
                        if (size >= 16) break
                    }
                }
                if (size >= 16) break
            }
        }
        return BookExtendedMeta(
            synopsis = cleanSynopsis,
            publisher = publisher,
            publishDate = publishDate,
            language = language,
            tags = tags,
        )
    }

    internal fun readOpfExtendedMeta(epubSource: String): BookExtendedMeta? {
        val resolved = resolveEpubSource(epubSource) ?: return null
        return try {
            SafZipReader.withReader(resolved) { reader ->
                val zipIndex = EpubMediaAndResourceReader.getOrBuildZipIndex(reader)
                val containerEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(
                    reader,
                    zipIndex,
                    "META-INF/container.xml",
                ) ?: return@withReader null
                val containerXml = Jsoup.parse(
                    EpubMediaAndResourceReader.readEntryString(reader, containerEntry),
                    "",
                    Parser.xmlParser(),
                )
                val rootFilePath = containerXml.select("rootfile")
                    .mapNotNull { it.attr("full-path").takeIf(String::isNotBlank) }
                    .firstOrNull() ?: return@withReader null
                val opfEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, rootFilePath)
                    ?: return@withReader null
                val opfXml = Jsoup.parse(
                    EpubMediaAndResourceReader.readEntryString(reader, opfEntry),
                    "",
                    Parser.xmlParser(),
                )
                extractOpfExtendedMeta(opfXml)
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun readOpfExtendedMeta(epubFile: File): BookExtendedMeta? =
        readOpfExtendedMeta(epubFile.absolutePath)

    internal fun scanBookHtmlTextCounts(
        epubSource: String,
        chapters: List<ReaderChapter>,
    ): Pair<Int, Int> = EpubHtmlBlockParser.scanBookHtmlTextCounts(epubSource, chapters)

    internal fun scanBookHtmlTextCounts(
        epubFile: File,
        chapters: List<ReaderChapter>,
    ): Pair<Int, Int> = scanBookHtmlTextCounts(epubFile.absolutePath, chapters)

    internal suspend fun streamBookChapterBlocks(
        book: BookEntry,
        onChapter: suspend (chapterIndex: Int, chapter: ReaderChapter, blocks: List<EpubBlock>) -> Unit,
    ) {
        val fallbackSrc = book.sourcePath.ifBlank { book.sourceUri.orEmpty() }
        val firstParsed = book.chapters.firstOrNull()?.let {
            EpubMediaAndResourceReader.parseChapterFilePath(it, fallbackSrc).first
        }.orEmpty()
        val resolvedSource = resolveEpubSource(firstParsed.ifBlank { fallbackSrc }, book.bookDir)
            ?: resolveEpubSource(fallbackSrc, book.bookDir)
            ?: return
        val crossFileNotesCache = HashMap<String, Map<String, String>>()
        SafZipReader.withReaderSuspend(resolvedSource) { reader ->
            val zipIndex = EpubMediaAndResourceReader.getOrBuildZipIndex(reader)
            val resolveCrossFileFootnote = buildCrossFileFootnoteResolver(reader, zipIndex, crossFileNotesCache)
            val epubKey = "${reader.sourceKey}:${reader.fileSize}"
            for ((chapterIndex, chapter) in book.chapters.withIndex()) {
                val (_, entryHref) = EpubMediaAndResourceReader.parseChapterFilePath(chapter, resolvedSource)
                val hrefList = entryHref.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                val blocks = mutableListOf<EpubBlock>()
                for ((idx, targetHref) in hrefList.withIndex()) {
                    val zipEntry = resolveChapterZipEntry(reader, zipIndex, targetHref, hrefList.size) ?: continue
                    val rawHtml = EpubMediaAndResourceReader.readEntryString(reader, zipEntry)
                    val entryDir = EpubMediaAndResourceReader.posixDirname(zipEntry.name.substringBefore('#'))
                    val externalCssRules = EpubHtmlBlockParser.loadCssRulesForHtml(
                        epubKey = epubKey,
                        html = rawHtml,
                        entryDir = entryDir,
                        reader = reader,
                        zipIndex = zipIndex,
                    )
                    val effectiveStartAnchor = if (idx == 0) chapter.anchor else null
                    val effectiveEndAnchor = if (idx == hrefList.lastIndex) chapter.endAnchor else null
                    blocks.addAll(
                        parseHtmlToBlocks(
                            html = rawHtml,
                            epubPath = resolvedSource,
                            entryHref = zipEntry.name,
                            startAnchor = effectiveStartAnchor,
                            endAnchor = effectiveEndAnchor,
                            footnoteResolver = resolveCrossFileFootnote,
                            externalCssRules = externalCssRules,
                        ),
                    )
                }
                onChapter(chapterIndex, chapter, blocks)
            }
        }
    }

    internal fun inspectBookImageDimensions(
        epubSource: String,
        imageUris: Collection<String>,
    ): Map<String, Pair<Long, Pair<Int, Int>>> =
        EpubMediaAndResourceReader.inspectBookImageDimensions(epubSource, imageUris)

    internal fun inspectBookImageDimensions(
        epubFile: File,
        imageUris: Collection<String>,
    ): Map<String, Pair<Long, Pair<Int, Int>>> = inspectBookImageDimensions(epubFile.absolutePath, imageUris)
}
