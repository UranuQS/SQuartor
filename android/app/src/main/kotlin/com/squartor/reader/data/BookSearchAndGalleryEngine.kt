package com.squartor.reader.data

import android.util.LruCache
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookSearchHit
import com.squartor.reader.model.WordBookContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import kotlin.math.min

/**
 * Full-book streaming search, spine-ordered image gallery extraction, OPF extended metadata parsing,
 * and sentence-boundary bookmark snippet / fingerprint extraction.
 */
object BookSearchAndGalleryEngine {

    private const val MAX_SEARCH_HITS = 500
    private const val MAX_BOOKMARK_CHARS = 42
    private const val FINGERPRINT_CHARS = 24
    private const val SHORT_LEADING_FRAGMENT_MAX = 14

    private val inlineImgTagRegex = Regex("""\[IMG:([^\]]+)\]""")
    private val htmlImgOrSvgRegex = Regex("""<(img|image)\b([^>]*?)/?>""", RegexOption.IGNORE_CASE)
    private val imgSrcAttrRegex = Regex("""\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val svgHrefAttrRegex = Regex("""\b(?:xlink:)?href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val altAttrRegex = Regex("""\balt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val sentenceEndChars = charArrayOf('。', '！', '？', '.', '!', '?')
    private val closingQuoteChars = charArrayOf('”', '」', '』', '"', '’', '\'')
    private val clausePauseChars = charArrayOf('，', '、', '；', ',', ';')

    private const val MIN_GALLERY_IMAGE_BYTES = 3072L

    private val metaCache = LruCache<String, BookExtendedMeta>(24)
    private val imageCache = LruCache<String, List<BookImageItem>>(24)

    fun clearCache() {
        metaCache.evictAll()
        imageCache.evictAll()
    }

    private fun bookCacheKey(book: BookEntry): String =
        "${book.id}:${book.sourcePath}:${book.chapters.size}"

    suspend fun extractExtendedMeta(book: BookEntry): BookExtendedMeta {
        val key = bookCacheKey(book)
        metaCache.get(key)?.let { return it }

        val computed = withContext(Dispatchers.IO) {
            when (book.format) {
                BookFormat.epub -> {
                    val primarySource = book.sourcePath.ifBlank { book.sourceUri.orEmpty() }
                    val chapterEpubHint = book.chapters.firstOrNull()?.filePath.orEmpty()
                    val epubSource = EpubStreamEngine.resolveEpubSource(primarySource, book.bookDir)
                        ?: chapterEpubHint.takeIf { it.isNotBlank() }?.let { EpubStreamEngine.resolveEpubSource(it, book.bookDir) }
                    val opfMeta = epubSource?.let { EpubStreamEngine.readOpfExtendedMeta(it) }
                    val didScanHtml = epubSource != null && book.chapters.isNotEmpty()
                    val (scannedTotal, scannedPure) = if (didScanHtml) {
                        EpubStreamEngine.scanBookHtmlTextCounts(epubSource, book.chapters)
                    } else {
                        0 to 0
                    }
                    val fallbackTotal = book.wordCount
                        ?: book.chapters.sumOf { it.wordCount ?: 0 }.takeIf { it > 0 }
                        ?: 0
                    // Trust scannedTotal even when 0 (pure-image manga) so previously saved
                    // archive-size-estimated word counts never pollute BookInfo.
                    val totalChars = if (didScanHtml) scannedTotal else fallbackTotal
                    val pureChars = when {
                        didScanHtml -> scannedPure
                        (book.pureTextCharCount ?: 0) > 0 -> book.pureTextCharCount ?: 0
                        else -> totalChars
                    }
                    BookExtendedMeta(
                        synopsis = opfMeta?.synopsis ?: book.synopsis,
                        publisher = opfMeta?.publisher ?: book.publisher,
                        publishDate = opfMeta?.publishDate ?: book.publishDate,
                        language = opfMeta?.language ?: book.language,
                        tags = opfMeta?.tags?.takeIf { it.isNotEmpty() } ?: book.tags,
                        totalCharCount = totalChars,
                        pureTextCharCount = pureChars,
                    )
                }

                BookFormat.txt -> {
                    val primarySource = book.sourcePath.ifBlank { book.sourceUri.orEmpty() }
                    val txtSource = TxtStreamEngine.resolveTxtSource(primarySource)
                    val (scannedTotal, scannedPure) = if (txtSource != null) {
                        TxtStreamEngine.countSourceTextChars(txtSource)
                    } else {
                        0 to 0
                    }
                    val fallbackTotal = book.wordCount
                        ?: book.chapters.sumOf { it.wordCount ?: 0 }.takeIf { it > 0 }
                        ?: 0
                    val totalChars = if (scannedTotal > 0) scannedTotal else fallbackTotal
                    val pureChars = when {
                        scannedPure > 0 -> scannedPure
                        (book.pureTextCharCount ?: 0) > 0 -> book.pureTextCharCount ?: 0
                        else -> totalChars
                    }
                    BookExtendedMeta(
                        synopsis = book.synopsis,
                        publisher = book.publisher,
                        publishDate = book.publishDate,
                        language = book.language,
                        tags = book.tags,
                        totalCharCount = totalChars,
                        pureTextCharCount = pureChars,
                    )
                }

                BookFormat.mobi -> {
                    val total = book.wordCount
                        ?: book.chapters.sumOf { it.wordCount ?: 0 }.takeIf { it > 0 }
                        ?: 0
                    val pure = book.pureTextCharCount?.takeIf { it > 0 } ?: total
                    BookExtendedMeta(
                        synopsis = book.synopsis,
                        publisher = book.publisher,
                        publishDate = book.publishDate,
                        language = book.language,
                        tags = book.tags,
                        totalCharCount = total,
                        pureTextCharCount = pure,
                    )
                }

                BookFormat.pdf, BookFormat.cbz, BookFormat.webComic, BookFormat.webNovel -> {
                    BookExtendedMeta(
                        synopsis = book.synopsis,
                        publisher = book.publisher,
                        publishDate = book.publishDate,
                        language = book.language,
                        tags = book.tags,
                        totalCharCount = book.wordCount ?: 0,
                        pureTextCharCount = book.pureTextCharCount ?: book.wordCount ?: 0,
                    )
                }
            }
        }
        metaCache.put(key, computed)
        return computed
    }

    suspend fun streamBookImages(
        book: BookEntry,
        onBatchUpdate: suspend (List<BookImageItem>) -> Unit,
    ): List<BookImageItem> {
        if (book.format == BookFormat.webNovel) {
            return com.squartor.reader.novel.WebNovelStreamEngine.streamWebNovelGalleryImages(
                book = book,
                onBatchUpdate = onBatchUpdate,
            )
        }
        val all = listBookImages(book)
        if (all.isNotEmpty()) {
            onBatchUpdate(all)
        }
        return all
    }

    suspend fun listBookImages(book: BookEntry): List<BookImageItem> {
        if (book.format == BookFormat.cbz) {
            return CbzStreamEngine.listCbzGalleryImages(book)
        }
        if (book.format == BookFormat.mobi) {
            return MobiStreamEngine.listMobiGalleryImages(book)
        }
        if (book.format == BookFormat.webNovel) {
            return com.squartor.reader.novel.WebNovelStreamEngine.listWebNovelGalleryImages(book)
        }
        if (book.format == BookFormat.pdf) {
            val pageCount = book.chapters.size
            if (pageCount <= 0) return emptyList()
            return List(pageCount) { idx ->
                BookImageItem(
                    index = idx,
                    imageSrc = PdfStreamEngine.buildThumbUri(book.id, book.sourcePath, idx),
                    chapterIndex = idx,
                    chapterTitle = "第 ${idx + 1} 页",
                    altText = "",
                    estimatedCharOffset = 0,
                    isColorPage = idx == 0,
                )
            }
        }
        if (book.format != BookFormat.epub) return emptyList()
        val key = bookCacheKey(book)
        imageCache.get(key)?.let { return it }

        val images = withContext(Dispatchers.IO) {
            val primarySource = book.sourcePath.ifBlank { book.sourceUri.orEmpty() }
            val chapterEpubHint = book.chapters.firstOrNull()?.filePath.orEmpty()
            val canonicalEpubSource = EpubStreamEngine.resolveEpubSource(primarySource, book.bookDir)
                ?: chapterEpubHint.takeIf { it.isNotBlank() }?.let { EpubStreamEngine.resolveEpubSource(it, book.bookDir) }
                ?: return@withContext emptyList()

            val rawItems = mutableListOf<BookImageItem>()
            val seenSources = HashSet<String>()
            val scannedHrefs = HashSet<String>()
            val chapterImageCounts = HashMap<Int, Int>()
            val chapterTextCounts = HashMap<Int, Int>()

            try {
                SafZipReader.withReader(canonicalEpubSource) { reader ->
                    val exactMap = HashMap<String, SafZipEntry>(256)
                    val normMap = HashMap<String, SafZipEntry>(256)
                    for (entry in reader.entries) {
                        if (entry.isDirectory) continue
                        exactMap[entry.name] = entry
                        val norm = EpubStreamEngine.normalizeEpubHref(entry.name).lowercase()
                        normMap.putIfAbsent(norm, entry)
                    }

                    fun findEntry(href: String): SafZipEntry? {
                        exactMap[href]?.let { return it }
                        val norm = EpubStreamEngine.normalizeEpubHref(href).lowercase()
                        normMap[norm]?.let { return it }
                        if (norm.isNotEmpty()) {
                            for ((k, v) in normMap) {
                                if (k.endsWith("/$norm") || k == norm) return v
                            }
                        }
                        return null
                    }

                    for ((chapterIndex, chapter) in book.chapters.withIndex()) {
                        val chapterTitle = chapter.title.ifBlank { "第 ${chapterIndex + 1} 章" }
                        val hrefRaw = chapter.filePath.trim().let { raw ->
                            when {
                                raw.startsWith("sq-epub://") && raw.contains("#") -> raw.substringAfter("#")
                                raw.startsWith("sq-epub://") && raw.contains("?entry=") -> raw.substringAfterLast("?entry=")
                                else -> chapter.href.substringBefore('#')
                            }
                        }
                        val hrefList = hrefRaw.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                        var imgInChapter = 0
                        var textCharsInChapter = 0
                        var logicalOffset = 0

                        for (href in hrefList) {
                            val cleanHref = EpubStreamEngine.normalizeEpubHref(href.substringBefore('#'))
                            if (!scannedHrefs.add(cleanHref)) continue
                            val xhtmlEntry = findEntry(cleanHref) ?: continue
                            val rawHtml = decodeFastUtfText(reader.readEntryBytes(xhtmlEntry))
                            if (rawHtml.isEmpty()) continue

                            val entryDir = posixDirnameFast(xhtmlEntry.name)
                            textCharsInChapter += countApproxVisibleHtmlChars(rawHtml)

                            var lastScannedPos = 0
                            for (match in htmlImgOrSvgRegex.findAll(rawHtml)) {
                                if (match.range.first > lastScannedPos) {
                                    logicalOffset += countApproxVisibleHtmlChars(rawHtml, lastScannedPos, match.range.first)
                                }
                                lastScannedPos = match.range.last + 1

                                val tag = match.groupValues[1].lowercase()
                                val attrs = match.groupValues[2]
                                val rawSrc = if (tag == "img") {
                                    imgSrcAttrRegex.find(attrs)?.groupValues?.getOrNull(1)
                                } else {
                                    svgHrefAttrRegex.find(attrs)?.groupValues?.getOrNull(1)
                                        ?: imgSrcAttrRegex.find(attrs)?.groupValues?.getOrNull(1)
                                }?.trim().orEmpty()
                                if (rawSrc.isEmpty()) continue

                                val altText = altAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                                val cleanRaw = rawSrc.substringBefore('#').substringBefore('?')
                                if (cleanRaw.isEmpty() || rawSrc.startsWith("data:", ignoreCase = true)) continue

                                val resolvedHref = if (rawSrc.startsWith("sq-epub://")) {
                                    rawSrc.substringAfterLast("?entry=", "")
                                } else if (cleanRaw.startsWith("/")) {
                                    EpubStreamEngine.normalizeEpubHref(cleanRaw.trimStart('/'))
                                } else {
                                    EpubStreamEngine.resolveEpubHref(entryDir, cleanRaw).substringBefore('#')
                                }
                                if (resolvedHref.isEmpty()) continue

                                val imgZipEntry = findEntry(resolvedHref)
                                val entrySize = imgZipEntry?.uncompressedSize ?: -1L
                                if (entrySize in 0L until MIN_GALLERY_IMAGE_BYTES) {
                                    continue
                                }
                                val lowerHref = resolvedHref.lowercase()
                                if (entrySize in 0L until 8192L && (
                                        lowerHref.contains("icon") ||
                                            lowerHref.contains("bullet") ||
                                            lowerHref.contains("spacer") ||
                                            lowerHref.contains("ornament") ||
                                            lowerHref.contains("divider")
                                        )
                                ) {
                                    continue
                                }

                                val canonicalEntryHref = imgZipEntry?.name ?: resolvedHref
                                val imageUri = "sq-epub://$canonicalEpubSource?entry=${encodeUriQueryComponentFast(canonicalEntryHref)}"
                                imgInChapter++
                                if (seenSources.add(imageUri)) {
                                    rawItems.add(
                                        BookImageItem(
                                            index = rawItems.size,
                                            imageSrc = imageUri,
                                            chapterIndex = chapterIndex,
                                            chapterTitle = chapterTitle,
                                            altText = altText,
                                            estimatedCharOffset = logicalOffset,
                                            isColorPage = false,
                                        ),
                                    )
                                }
                                logicalOffset += 1
                            }
                        }
                        chapterImageCounts[chapterIndex] = imgInChapter
                        chapterTextCounts[chapterIndex] = textCharsInChapter
                    }
                }
            } catch (_: Throwable) {
            }

            if (rawItems.isEmpty()) return@withContext emptyList()

            val firstProseChapterIdx = (0 until book.chapters.size).firstOrNull { chIdx ->
                (chapterTextCounts[chIdx] ?: 0) > 40
            } ?: Int.MAX_VALUE

            rawItems.mapIndexed { idx, item ->
                val chTitleLower = item.chapterTitle.lowercase()
                val srcLower = item.imageSrc.lowercase()
                val chImgs = chapterImageCounts[item.chapterIndex] ?: 0
                val chChars = chapterTextCounts[item.chapterIndex] ?: 0
                val frontMatterImageChapter = item.chapterIndex <= 2 &&
                    item.chapterIndex < firstProseChapterIdx &&
                    chImgs >= 1 &&
                    chChars <= 60
                val explicitColorHint = chTitleLower.contains("彩页") ||
                    chTitleLower.contains("插画") ||
                    chTitleLower.contains("封面") ||
                    chTitleLower.contains("扉页") ||
                    chTitleLower.contains("口絵") ||
                    chTitleLower.contains("color") ||
                    srcLower.contains("kuchie") ||
                    srcLower.contains("color") ||
                    (item.chapterIndex == 0 && (srcLower.contains("cover") || chChars <= 60))
                item.copy(
                    index = idx,
                    isColorPage = frontMatterImageChapter || explicitColorHint,
                )
            }
        }

        imageCache.put(key, images)
        return images
    }

    suspend fun findWordContextInBook(
        book: BookEntry,
        word: String,
    ): WordBookContext? {
        val cleanWord = word.trim()
        if (cleanWord.isEmpty() || book.chapters.isEmpty()) return null

        return withContext(Dispatchers.IO) {
            var occurrenceCount = 0
            var firstChapterIndex = -1
            var firstChapterTitle = ""
            var firstSnippet = ""
            val context = currentCoroutineContext()

            val scanBlocks: suspend (Int, String, List<EpubBlock>) -> Unit = { chIdx, rawTitle, blocks ->
                context.ensureActive()
                val chTitle = rawTitle.trim().ifEmpty { "第 ${chIdx + 1} 章" }
                val expanded = expandBlocksMatchingPager(chIdx, chTitle, blocks)
                for (block in expanded) {
                    val isImageOnly = block.kind.equals("image", ignoreCase = true) ||
                        (!block.imageSrc.isNullOrBlank() && block.text.isBlank())
                    if (isImageOnly) continue
                    val normalized = block.text.replace("\r\n", "\n").replace('\r', '\n')
                    for (rawPara in normalized.split('\n')) {
                        val trimmed = trimFullwidthAndWhitespace(rawPara)
                        if (trimmed.isEmpty()) continue
                        var from = 0
                        while (from < trimmed.length) {
                            val idx = trimmed.indexOf(cleanWord, startIndex = from, ignoreCase = true)
                            if (idx < 0) break
                            occurrenceCount++
                            if (firstChapterIndex < 0) {
                                firstChapterIndex = chIdx
                                firstChapterTitle = chTitle
                                val sStart = (idx - 16).coerceAtLeast(0)
                                val sEnd = (idx + cleanWord.length + 28).coerceAtMost(trimmed.length)
                                firstSnippet = trimmed.substring(sStart, sEnd).trim()
                            }
                            from = (idx + cleanWord.length).coerceAtLeast(idx + 1)
                        }
                    }
                }
            }

            when (book.format) {
                BookFormat.epub -> EpubStreamEngine.streamBookChapterBlocks(book) { idx, ch, blocks ->
                    scanBlocks(idx, ch.title, blocks)
                }
                BookFormat.txt -> TxtStreamEngine.streamBookChapterBlocks(book) { idx, ch, blocks ->
                    scanBlocks(idx, ch.title, blocks)
                }
                BookFormat.mobi -> MobiStreamEngine.streamBookChapterBlocks(book) { idx, ch, blocks ->
                    scanBlocks(idx, ch.title, blocks)
                }
                BookFormat.pdf, BookFormat.cbz, BookFormat.webComic, BookFormat.webNovel -> Unit
            }

            if (occurrenceCount <= 0 || firstChapterIndex < 0) {
                null
            } else {
                WordBookContext(
                    firstChapterIndex = firstChapterIndex,
                    firstChapterTitle = firstChapterTitle,
                    firstSnippet = firstSnippet,
                    occurrenceCount = occurrenceCount,
                )
            }
        }
    }

    private fun decodeFastUtfText(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun posixDirnameFast(path: String): String {
        val norm = path.replace('\\', '/').trimEnd('/')
        val idx = norm.lastIndexOf('/')
        return if (idx <= 0) "" else norm.substring(0, idx)
    }

    private fun encodeUriQueryComponentFast(value: String): String = try {
        URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("%2F", "/")
    } catch (_: Throwable) {
        value
    }

    private fun countApproxVisibleHtmlChars(
        html: String,
        start: Int = 0,
        end: Int = html.length,
    ): Int {
        var count = 0
        var i = start.coerceIn(0, html.length)
        val safeEnd = end.coerceIn(i, html.length)
        var skipUntilClose: String? = null
        while (i < safeEnd) {
            val ch = html[i]
            if (ch == '<') {
                val close = html.indexOf('>', i + 1)
                if (close < 0 || close >= safeEnd) break
                if (skipUntilClose != null) {
                    if (html.regionMatches(i + 1, skipUntilClose, 0, skipUntilClose.length, ignoreCase = true)) {
                        skipUntilClose = null
                    }
                } else {
                    if (html.regionMatches(i + 1, "head", 0, 4, ignoreCase = true)) skipUntilClose = "/head"
                    else if (html.regionMatches(i + 1, "script", 0, 6, ignoreCase = true)) skipUntilClose = "/script"
                    else if (html.regionMatches(i + 1, "style", 0, 5, ignoreCase = true)) skipUntilClose = "/style"
                }
                i = close + 1
                continue
            }
            if (skipUntilClose == null && !ch.isWhitespace() && ch != '\u00A0') {
                count++
            }
            i++
        }
        return count
    }

    fun searchBookFlow(
        book: BookEntry,
        query: String,
    ): Flow<List<BookSearchHit>> = flow {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || book.chapters.isEmpty()) {
            emit(emptyList())
            return@flow
        }

        val hits = ArrayList<BookSearchHit>()
        var lastEmittedSize = -1
        var chaptersSinceEmit = 0
        val context = currentCoroutineContext()

        val processChapter: (Int, String, List<EpubBlock>) -> Unit = { chapterIndex, rawTitle, blocks ->
            context.ensureActive()
            if (hits.size < MAX_SEARCH_HITS) {
                val chapterTitle = rawTitle.trim().ifEmpty { "第 ${chapterIndex + 1} 章" }
                val expanded = expandBlocksMatchingPager(chapterIndex, chapterTitle, blocks)
                var logicalOffset = 0
                for (block in expanded) {
                    val isImageOnly = block.kind.equals("image", ignoreCase = true) ||
                        (!block.imageSrc.isNullOrBlank() && block.text.isBlank())
                    if (isImageOnly) {
                        if (!block.imageSrc.isNullOrBlank()) logicalOffset += 1
                        continue
                    }

                    val normalized = block.text.replace("\r\n", "\n").replace('\r', '\n')
                    val rawParagraphs = if (!normalized.contains('\n')) listOf(normalized) else normalized.split('\n')
                    for (rawPara in rawParagraphs) {
                        val trimmed = trimFullwidthAndWhitespace(rawPara)
                        if (trimmed.isEmpty()) continue
                        val paraBaseOffset = logicalOffset
                        logicalOffset += trimmed.length + 1

                        var searchFrom = 0
                        while (searchFrom < trimmed.length && hits.size < MAX_SEARCH_HITS) {
                            val matchStart = trimmed.indexOf(cleanQuery, startIndex = searchFrom, ignoreCase = true)
                            if (matchStart < 0) break
                            val matchEnd = (matchStart + cleanQuery.length).coerceAtMost(trimmed.length)
                            val beforeStart = (matchStart - 18).coerceAtLeast(0)
                            val afterEnd = (matchEnd + 28).coerceAtMost(trimmed.length)
                            hits.add(
                                BookSearchHit(
                                    chapterIndex = chapterIndex,
                                    chapterTitle = chapterTitle,
                                    charOffset = paraBaseOffset + matchStart,
                                    matchLength = matchEnd - matchStart,
                                    beforeText = trimmed.substring(beforeStart, matchStart).trimStart(),
                                    matchText = trimmed.substring(matchStart, matchEnd),
                                    afterText = trimmed.substring(matchEnd, afterEnd).trimEnd(),
                                ),
                            )
                            searchFrom = matchEnd.coerceAtLeast(matchStart + 1)
                        }
                    }

                    if (!block.imageSrc.isNullOrBlank() && block.text.isNotBlank()) {
                        logicalOffset += 1
                    }
                }
            }
        }

        val emitProgressIfNeeded: suspend () -> Unit = {
            chaptersSinceEmit++
            if (hits.size != lastEmittedSize || chaptersSinceEmit >= 12) {
                lastEmittedSize = hits.size
                chaptersSinceEmit = 0
                emit(hits.toList())
            }
        }

        when (book.format) {
            BookFormat.epub -> {
                EpubStreamEngine.streamBookChapterBlocks(book) { chIdx, ch, blocks ->
                    context.ensureActive()
                    processChapter(chIdx, ch.title, blocks)
                    emitProgressIfNeeded()
                }
            }

            BookFormat.txt -> {
                TxtStreamEngine.streamBookChapterBlocks(book) { chIdx, ch, blocks ->
                    context.ensureActive()
                    processChapter(chIdx, ch.title, blocks)
                    emitProgressIfNeeded()
                }
            }
            BookFormat.mobi -> {
                MobiStreamEngine.streamBookChapterBlocks(book) { chIdx, ch, blocks ->
                    context.ensureActive()
                    processChapter(chIdx, ch.title, blocks)
                    emitProgressIfNeeded()
                }
            }
            BookFormat.pdf, BookFormat.cbz, BookFormat.webComic, BookFormat.webNovel -> Unit
        }

        if (lastEmittedSize != hits.size || lastEmittedSize < 0) {
            emit(hits.toList())
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Extracts a single clean sentence ending on natural punctuation (`.`, `!`, `?`, `。`, `！`, `？`, closing quotes),
     * skipping short unfinished leading page fragments, falling back to `，`/`、` /`；` when exceeding 42 chars,
     * and strictly NEVER appending `"..."` or `"…"` truncation markers.
     */
    fun extractCleanBookmarkSentence(pagePlainText: String): String {
        val normalized = pagePlainText
            .replace('\u3000', ' ')
            .replace('\u00A0', ' ')
            .replace(Regex("""[\r\n\t]+"""), " ")
            .replace(Regex(""" {2,}"""), " ")
            .trim()
        if (normalized.isEmpty()) return ""

        var startIdx = 0
        val firstTermIdx = findSentenceTerminatorEnd(normalized, 0)
        if (firstTermIdx > 0 && firstTermIdx <= SHORT_LEADING_FRAGMENT_MAX) {
            var nextStart = firstTermIdx + 1
            while (nextStart < normalized.length && normalized[nextStart].isWhitespace()) {
                nextStart++
            }
            if (normalized.length - nextStart >= 6) {
                startIdx = nextStart
            }
        }

        val working = normalized.substring(startIdx).trim()
        if (working.isEmpty()) return stripTrailingEllipsis(normalized.take(MAX_BOOKMARK_CHARS).trim())

        val endIdx = findSentenceTerminatorEnd(working, 0)
        if (endIdx >= 0) {
            val fullSentence = working.substring(0, endIdx + 1).trim()
            if (fullSentence.length <= MAX_BOOKMARK_CHARS) {
                return stripTrailingEllipsis(fullSentence)
            }
        }

        // Sentence is longer than 42 chars or lacks terminal punctuation: cut cleanly at latest clause pause <= 42
        val limit = min(working.length, MAX_BOOKMARK_CHARS)
        val window = working.substring(0, limit)
        var bestClauseIdx = -1
        for (i in window.indices.reversed()) {
            if (window[i] in clausePauseChars) {
                if (i >= 6) {
                    bestClauseIdx = i
                    break
                }
            }
        }
        if (bestClauseIdx > 0) {
            return stripTrailingEllipsis(window.substring(0, bestClauseIdx).trim())
        }

        // Fall back to hard limit <= 42, trimming mid-ASCII word when reasonable, never appending ellipsis
        if (working.length > MAX_BOOKMARK_CHARS && working[MAX_BOOKMARK_CHARS].isLetterOrDigit()) {
            val lastSpace = window.lastIndexOf(' ')
            if (lastSpace >= 18) {
                return stripTrailingEllipsis(window.substring(0, lastSpace).trim())
            }
        }
        return stripTrailingEllipsis(window.trim())
    }

    fun extractAnchorFingerprint(pagePlainText: String): String {
        if (pagePlainText.isEmpty()) return ""
        val sb = StringBuilder(FINGERPRINT_CHARS)
        for (ch in pagePlainText) {
            if (!ch.isWhitespace() && ch != '\u3000' && ch != '\u00A0') {
                sb.append(ch)
                if (sb.length >= FINGERPRINT_CHARS) break
            }
        }
        return sb.toString()
    }

    private fun findSentenceTerminatorEnd(text: String, fromIndex: Int): Int {
        var i = fromIndex.coerceAtLeast(0)
        while (i < text.length) {
            val ch = text[i]
            if (ch in sentenceEndChars) {
                // Do not treat "..." as a sentence boundary if multiple dots
                if (ch == '.' && i + 1 < text.length && text[i + 1] == '.') {
                    while (i + 1 < text.length && text[i + 1] == '.') i++
                    i++
                    continue
                }
                var end = i
                while (end + 1 < text.length && text[end + 1] in closingQuoteChars) {
                    end++
                }
                return end
            }
            i++
        }
        return -1
    }

    private fun stripTrailingEllipsis(text: String): String {
        var end = text.length
        while (end > 0) {
            val ch = text[end - 1]
            if (ch == '…' || ch == '.') {
                // Preserve a genuine single trailing ASCII period, strip ellipsis runs ("..." or "…")
                if (ch == '.' && (end == 1 || text[end - 2] != '.')) break
                end--
            } else if (ch.isWhitespace()) {
                end--
            } else {
                break
            }
        }
        return text.substring(0, end).trim()
    }

    private fun trimFullwidthAndWhitespace(text: String): String {
        var start = 0
        var end = text.length
        while (start < end && isBlankOrFullwidthSpace(text[start])) start++
        while (end > start && isBlankOrFullwidthSpace(text[end - 1])) end--
        return if (start == 0 && end == text.length) text else text.substring(start, end)
    }

    private fun isBlankOrFullwidthSpace(ch: Char): Boolean =
        ch.isWhitespace() || ch == '\u3000' || ch == '\u00A0'

    /**
     * Mirrors `NativeStaticLayoutPager.normalizeAndExpandBlocks` so search `charOffset`s
     * align directly with `NativeStaticLayoutPager.findPageIndexForCharOffset`.
     */
    private fun expandBlocksMatchingPager(
        chapterIndex: Int,
        chapterTitle: String,
        blocks: List<EpubBlock>,
    ): List<EpubBlock> {
        val out = mutableListOf<EpubBlock>()
        val cleanTitle = chapterTitle.trim()
        val normTitle = cleanTitle.replace(Regex("""[\s\u3000()（）\[\]【】]+"""), "")

        val isImageOnlyChapter = blocks.isNotEmpty() && blocks.all {
            it.kind.equals("image", ignoreCase = true) || (!it.imageSrc.isNullOrBlank() && it.text.isBlank())
        }
        val firstBlock = blocks.firstOrNull()
        val startsWithCoverImageOnCh0 = chapterIndex == 0 && firstBlock != null && (
            firstBlock.kind.equals("image", ignoreCase = true) ||
                (!firstBlock.imageSrc.isNullOrBlank() && firstBlock.text.isBlank())
            )

        if (cleanTitle.isNotBlank() && !isImageOnlyChapter && !startsWithCoverImageOnCh0) {
            out.add(EpubBlock(kind = "title", text = cleanTitle))
        }

        var skippedDuplicateTitle = false
        for ((idx, block) in blocks.withIndex()) {
            val text = block.text.trim()
            val normText = text.replace(Regex("""[\s\u3000()（）\[\]【】]+"""), "")
            if (!skippedDuplicateTitle && idx < 4 && normTitle.isNotEmpty() && normText == normTitle && block.imageSrc.isNullOrBlank()) {
                skippedDuplicateTitle = true
                continue
            }
            if (block.kind.equals("image", ignoreCase = true) || !block.imageSrc.isNullOrBlank()) {
                out.add(block)
                continue
            }
            val matches = inlineImgTagRegex.findAll(text).toList()
            if (matches.isEmpty()) {
                if (text.isNotEmpty()) out.add(block)
            } else {
                var cursor = 0
                for (match in matches) {
                    if (match.range.first > cursor) {
                        val before = text.substring(cursor, match.range.first).trim()
                        if (before.isNotEmpty()) {
                            out.add(EpubBlock(kind = block.kind, text = before, align = block.align, noIndent = block.noIndent))
                        }
                    }
                    val src = match.groupValues.getOrNull(1)?.trim().orEmpty()
                    if (src.isNotEmpty()) {
                        out.add(EpubBlock(kind = "image", text = "", imageSrc = src, align = block.align))
                    }
                    cursor = match.range.last + 1
                }
                if (cursor < text.length) {
                    val after = text.substring(cursor).trim()
                    if (after.isNotEmpty()) {
                        out.add(EpubBlock(kind = block.kind, text = after, align = block.align, noIndent = block.noIndent))
                    }
                }
            }
        }
        return out
    }
}
