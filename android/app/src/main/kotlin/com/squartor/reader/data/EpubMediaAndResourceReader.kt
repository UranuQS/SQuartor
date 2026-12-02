package com.squartor.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.squartor.reader.model.ReaderChapter
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

internal data class EpubManifestItem(
    val id: String,
    val href: String,
    val fullHref: String,
    val mediaType: String,
    val properties: String,
)

internal class EpubZipIndex(
    val exactMap: Map<String, String>,
    val normalizedPairs: List<Pair<String, String>>,
    val xhtmlRawNames: List<String>,
)

data class EpubFixedLayoutMetadata(
    val isFixedLayout: Boolean,
    val spineEntryHrefs: List<String>,
    val pageProgressionRtl: Boolean = false,
    val defaultViewportWidth: Int = 0,
    val defaultViewportHeight: Int = 0,
)

internal object EpubMediaAndResourceReader {

    private val zipIndexLock = Any()
    private val zipIndexCache = object : LinkedHashMap<String, EpubZipIndex>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EpubZipIndex>?): Boolean = size > 24
    }
    private val fixedLayoutLock = Any()
    private val fixedLayoutCache = object : LinkedHashMap<String, EpubFixedLayoutMetadata>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EpubFixedLayoutMetadata>?): Boolean = size > 32
    }

    private val metaViewportTagRegex = Regex("""<meta\b[^>]*\bname\s*=\s*["']viewport["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val viewportWidthRegex = Regex("""\bwidth\s*=\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val viewportHeightRegex = Regex("""\bheight\s*=\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    internal fun clearZipIndexCache() {
        synchronized(zipIndexLock) {
            zipIndexCache.clear()
        }
        synchronized(fixedLayoutLock) {
            fixedLayoutCache.clear()
        }
    }

    internal fun parseFixedLayoutViewport(html: String): Pair<Int, Int>? {
        val headLimit = html.indexOf("</head>", ignoreCase = true).let { if (it > 0) it else minOf(html.length, 4096) }
        val headSlice = html.substring(0, headLimit)
        val tag = metaViewportTagRegex.find(headSlice)?.value ?: return null
        val w = viewportWidthRegex.find(tag)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.roundToInt() ?: return null
        val h = viewportHeightRegex.find(tag)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.roundToInt() ?: return null
        if (w !in 100..20000 || h !in 100..20000) return null
        return w to h
    }

    internal fun resolveEpubResourceMimeType(path: String): String {
        val clean = path.substringBefore('#').substringBefore('?').lowercase()
        return when {
            clean.endsWith(".xhtml") -> "application/xhtml+xml"
            clean.endsWith(".html") || clean.endsWith(".htm") -> "text/html"
            clean.endsWith(".css") -> "text/css"
            clean.endsWith(".js") -> "application/javascript"
            clean.endsWith(".svg") -> "image/svg+xml"
            clean.endsWith(".png") -> "image/png"
            clean.endsWith(".jpg") || clean.endsWith(".jpeg") -> "image/jpeg"
            clean.endsWith(".webp") -> "image/webp"
            clean.endsWith(".gif") -> "image/gif"
            clean.endsWith(".ttf") -> "font/ttf"
            clean.endsWith(".otf") -> "font/otf"
            clean.endsWith(".woff") -> "font/woff"
            clean.endsWith(".woff2") -> "font/woff2"
            clean.endsWith(".xml") -> "application/xml"
            else -> "application/octet-stream"
        }
    }

    internal fun getCachedFixedLayoutMetadata(
        epubPath: String,
        bookDirHint: String = "",
    ): EpubFixedLayoutMetadata? {
        val key = "$epubPath|$bookDirHint"
        return synchronized(fixedLayoutLock) { fixedLayoutCache[key] }
    }

    internal fun inspectFixedLayout(
        epubPath: String,
        bookDirHint: String = "",
    ): EpubFixedLayoutMetadata? {
        if (epubPath.isBlank()) return null
        val cacheKey = "$epubPath|$bookDirHint"
        synchronized(fixedLayoutLock) {
            fixedLayoutCache[cacheKey]?.let { return it }
        }
        val resolvedSource = resolveEpubSource(epubPath, bookDirHint) ?: return null
        val result = runCatching {
            SafZipReader.withReader(resolvedSource) { reader ->
                val zipIndex = getOrBuildZipIndex(reader)
                val containerEntry = resolveZipEntryFromIndex(reader, zipIndex, "META-INF/container.xml")
                    ?: return@withReader null
                val containerXml = Jsoup.parse(readEntryString(reader, containerEntry), "", Parser.xmlParser())
                val opfPath = containerXml.select("rootfile")
                    .mapNotNull { it.attr("full-path").takeIf(String::isNotBlank) }
                    .firstOrNull() ?: return@withReader null
                val opfEntry = resolveZipEntryFromIndex(reader, zipIndex, opfPath) ?: return@withReader null
                val opfXml = Jsoup.parse(readEntryString(reader, opfEntry), "", Parser.xmlParser())
                val opfDir = posixDirname(opfPath)
                val manifest = parseOpfManifest(opfXml, opfDir)

                var declaresPrePaginated = false
                for (meta in opfXml.getElementsByTag("meta")) {
                    val prop = meta.attr("property").trim().lowercase()
                    val name = meta.attr("name").trim().lowercase()
                    val textVal = meta.text().trim().lowercase()
                    val contentVal = meta.attr("content").trim().lowercase()
                    if (prop == "rendition:layout" && textVal == "pre-paginated") {
                        declaresPrePaginated = true
                        break
                    }
                    if (name == "fixed-layout" && contentVal == "true") {
                        declaresPrePaginated = true
                        break
                    }
                }

                val spineEl = opfXml.getElementsByTag("spine").firstOrNull()
                val isRtl = spineEl?.attr("page-progression-direction")?.equals("rtl", ignoreCase = true) == true
                val spineRefs = spineEl?.getElementsByTag("itemref").orEmpty()
                val spineHrefs = ArrayList<String>(spineRefs.size)
                var prePaginatedItemCount = 0
                for (ref in spineRefs) {
                    val idref = ref.attr("idref").trim()
                    val item = manifest[idref] ?: continue
                    val linear = !ref.attr("linear").equals("no", ignoreCase = true)
                    if (!linear) continue
                    val props = ref.attr("properties").lowercase()
                    if (props.contains("rendition:layout-pre-paginated")) {
                        prePaginatedItemCount++
                    }
                    spineHrefs.add(item.fullHref)
                }
                if (!declaresPrePaginated && spineHrefs.isNotEmpty() && prePaginatedItemCount * 2 >= spineHrefs.size) {
                    declaresPrePaginated = true
                }

                if (!declaresPrePaginated || spineHrefs.isEmpty()) {
                    return@withReader EpubFixedLayoutMetadata(
                        isFixedLayout = false,
                        spineEntryHrefs = emptyList(),
                        pageProgressionRtl = isRtl,
                    )
                }

                // 区分「固定版式课本/画册/图文书」与「纯图漫画 EPUB」：
                // 纯图漫画 EPUB（仅有 img/svg 无正文文字）继续走原生 144Hz 漫画引擎，保留放大镜与画质增强。
                val sampleIndices = LinkedHashSet<Int>()
                val fractions = doubleArrayOf(0.08, 0.22, 0.40, 0.58, 0.76)
                for (f in fractions) {
                    val idx = ((spineHrefs.size - 1) * f).roundToInt().coerceIn(0, spineHrefs.lastIndex)
                    sampleIndices.add(idx)
                }
                var totalSampleWords = 0
                var maxSinglePageWords = 0
                var viewportW = 0
                var viewportH = 0
                for (idx in sampleIndices) {
                    val entry = resolveZipEntryFromIndex(reader, zipIndex, spineHrefs[idx]) ?: continue
                    val html = readEntryString(reader, entry)
                    if (viewportW == 0 || viewportH == 0) {
                        parseFixedLayoutViewport(html)?.let { (w, h) ->
                            viewportW = w
                            viewportH = h
                        }
                    }
                    val words = EpubHtmlBlockParser.estimateHtmlWordCount(html)
                    totalSampleWords += words
                    if (words > maxSinglePageWords) maxSinglePageWords = words
                }
                val hasPositionedTextContent = totalSampleWords >= 12 || maxSinglePageWords >= 6
                EpubFixedLayoutMetadata(
                    isFixedLayout = hasPositionedTextContent,
                    spineEntryHrefs = if (hasPositionedTextContent) spineHrefs else emptyList(),
                    pageProgressionRtl = isRtl,
                    defaultViewportWidth = viewportW,
                    defaultViewportHeight = viewportH,
                )
            }
        }.getOrNull()

        if (result != null) {
            synchronized(fixedLayoutLock) {
                fixedLayoutCache[cacheKey] = result
            }
        }
        return result
    }

    internal fun readEpubEntryBytes(
        epubPath: String,
        entryHref: String,
        bookDirHint: String = "",
    ): ByteArray? {
        if (epubPath.isBlank() || entryHref.isBlank()) return null
        return try {
            val epubSource = resolveEpubSource(epubPath, bookDirHint) ?: return null
            SafZipReader.withReader(epubSource) { reader ->
                val zipIndex = getOrBuildZipIndex(reader)
                val target = resolveZipEntryFromIndex(reader, zipIndex, entryHref) ?: return@withReader null
                reader.readEntryBytes(target)
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun getOrBuildZipIndex(reader: SafZipReader): EpubZipIndex {
        val key = "${reader.sourceKey}:${reader.fileSize}"
        synchronized(zipIndexLock) {
            zipIndexCache[key]?.let { return it }
        }
        val exactMap = HashMap<String, String>(256)
        val normalizedPairs = ArrayList<Pair<String, String>>(256)
        val xhtmlRawNames = ArrayList<String>(64)
        for (entry in reader.entries) {
            if (entry.isDirectory) continue
            val rawName = entry.name
            val entryNorm = normalizeEpubHref(rawName).lowercase()
            if (!exactMap.containsKey(entryNorm)) {
                exactMap[entryNorm] = rawName
            }
            normalizedPairs.add(entryNorm to rawName)
            if (entryNorm.endsWith(".xhtml") || entryNorm.endsWith(".html") || entryNorm.endsWith(".htm")) {
                xhtmlRawNames.add(rawName)
            }
        }
        val built = EpubZipIndex(exactMap, normalizedPairs, xhtmlRawNames)
        synchronized(zipIndexLock) {
            zipIndexCache[key] = built
        }
        return built
    }

    internal fun resolveZipEntryNameFromIndex(
        index: EpubZipIndex,
        relativeHref: String,
    ): String? {
        if (relativeHref.isEmpty()) return null
        val cleanHref = relativeHref.substringBefore('#').substringBefore('?')
        val decodedHref = decodeLooseUriComponent(cleanHref)
        val normalized = normalizeEpubHref(decodedHref).lowercase()
        if (normalized.isEmpty()) return null

        index.exactMap[normalized]?.let { return it }

        val slashNormalized = "/$normalized"
        var bestRawName: String? = null
        var bestDiff = Int.MAX_VALUE
        for ((entryNorm, rawName) in index.normalizedPairs) {
            if (entryNorm.endsWith(slashNormalized)) {
                val diff = entryNorm.length - normalized.length
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestRawName = rawName
                }
            } else if (normalized.endsWith("/$entryNorm")) {
                val diff = normalized.length - entryNorm.length
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestRawName = rawName
                }
            }
        }
        if (bestRawName != null) {
            return bestRawName
        }

        val base = posixBasename(normalized)
        if (base.isNotEmpty()) {
            val parentBase = posixBasename(posixDirname(normalized))
            var fallbackRawName: String? = null
            for ((entryNorm, rawName) in index.normalizedPairs) {
                if (posixBasename(entryNorm) == base) {
                    val entryParentBase = posixBasename(posixDirname(entryNorm))
                    if (parentBase.isNotEmpty() && entryParentBase == parentBase) {
                        return rawName
                    }
                    if (fallbackRawName == null) {
                        fallbackRawName = rawName
                    }
                }
            }
            if (fallbackRawName != null) {
                return fallbackRawName
            }
        }
        return null
    }

    internal fun resolveZipEntryFromIndex(
        reader: SafZipReader,
        index: EpubZipIndex,
        relativeHref: String,
    ): SafZipEntry? {
        val rawName = resolveZipEntryNameFromIndex(index, relativeHref) ?: return null
        return reader.getEntry(rawName)
    }

    internal fun parseOpfManifest(
        opfXml: Document,
        opfDir: String,
    ): LinkedHashMap<String, EpubManifestItem> {
        val manifest = LinkedHashMap<String, EpubManifestItem>()
        for (item in opfXml.getElementsByTag("item")) {
            val itemId = item.attr("id").trim()
            val href = item.attr("href").trim()
            if (itemId.isNotEmpty() && href.isNotEmpty()) {
                manifest[itemId] = EpubManifestItem(
                    id = itemId,
                    href = href,
                    fullHref = normalizeEpubHref(posixJoin(opfDir, href)),
                    mediaType = item.attr("media-type").trim(),
                    properties = item.attr("properties").trim(),
                )
            }
        }
        return manifest
    }

    internal fun findExistingBookCover(bookDir: File): File? {
        if (!bookDir.exists() || !bookDir.isDirectory) return null
        val customCover = bookDir.listFiles()
            ?.filter { it.isFile && it.name.lowercase().startsWith("custom_cover") && it.length() > 0L }
            ?.maxByOrNull { it.lastModified() }
        if (customCover != null) return customCover
        for (name in listOf("cover.webp", "cover.jpg", "cover.jpeg", "cover.png")) {
            val candidate = File(bookDir, name)
            if (candidate.exists() && candidate.isFile && candidate.length() > 0L) {
                return candidate
            }
        }
        return null
    }

    private fun writeRawCoverFallback(rawBytes: ByteArray, bookDir: File): String? {
        val fallbackFile = File(bookDir, "cover.jpg")
        return runCatching {
            val tmp = File(bookDir, "cover.jpg.tmp")
            tmp.writeBytes(rawBytes)
            if (fallbackFile.exists()) fallbackFile.delete()
            if (!tmp.renameTo(fallbackFile)) {
                tmp.copyTo(fallbackFile, overwrite = true)
                tmp.delete()
            }
            fallbackFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.getOrNull()
    }

    internal fun compressAndSaveCover(
        rawBytes: ByteArray,
        bookDir: File,
        maxDimensionPx: Int = 900,
        deleteLegacyOnSuccess: Boolean = true,
    ): String? {
        if (rawBytes.isEmpty()) return null
        bookDir.mkdirs()

        val bounds = runCatching {
            BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { opts ->
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            }
        }.getOrNull()

        if (bounds == null || bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return writeRawCoverFallback(rawBytes, bookDir)
        }

        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / (sampleSize * 2) >= maxDimensionPx) {
            sampleSize *= 2
        }

        var decoded: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return writeRawCoverFallback(rawBytes, bookDir)

            val curMax = max(decoded.width, decoded.height)
            val targetBitmap = if (curMax > maxDimensionPx && curMax > 0) {
                val ratio = maxDimensionPx.toFloat() / curMax.toFloat()
                val dstW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                val dstH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also {
                    if (it !== decoded) scaled = it
                }
            } else {
                decoded
            }

            val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            val webpTarget = File(bookDir, "cover.webp")
            val webpTmp = File(bookDir, "cover.webp.tmp")
            val webpOk = runCatching {
                webpTmp.outputStream().use { out ->
                    targetBitmap.compress(webpFormat, 82, out)
                } && webpTmp.exists() && webpTmp.length() > 0L
            }.getOrDefault(false)

            if (webpOk) {
                if (webpTarget.exists()) webpTarget.delete()
                if (!webpTmp.renameTo(webpTarget)) {
                    webpTmp.copyTo(webpTarget, overwrite = true)
                    webpTmp.delete()
                }
                if (webpTarget.exists() && webpTarget.length() > 0L) {
                    if (deleteLegacyOnSuccess) {
                        for (legacyName in listOf("cover.jpg", "cover.jpeg", "cover.png")) {
                            runCatching { File(bookDir, legacyName).takeIf { it.exists() }?.delete() }
                        }
                    }
                    return webpTarget.absolutePath
                }
            } else {
                runCatching { webpTmp.delete() }
            }

            val jpgTarget = File(bookDir, "cover.jpg")
            val jpgTmp = File(bookDir, "cover.jpg.tmp")
            val jpgOk = runCatching {
                jpgTmp.outputStream().use { out ->
                    targetBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                } && jpgTmp.exists() && jpgTmp.length() > 0L
            }.getOrDefault(false)

            if (jpgOk) {
                if (jpgTarget.exists()) jpgTarget.delete()
                if (!jpgTmp.renameTo(jpgTarget)) {
                    jpgTmp.copyTo(jpgTarget, overwrite = true)
                    jpgTmp.delete()
                }
                if (jpgTarget.exists() && jpgTarget.length() > 0L) {
                    if (deleteLegacyOnSuccess) {
                        runCatching { File(bookDir, "cover.webp").takeIf { it.exists() }?.delete() }
                    }
                    return jpgTarget.absolutePath
                }
            } else {
                runCatching { jpgTmp.delete() }
            }

            writeRawCoverFallback(rawBytes, bookDir)
        } catch (_: Throwable) {
            writeRawCoverFallback(rawBytes, bookDir)
        } finally {
            scaled?.let { if (!it.isRecycled) it.recycle() }
            decoded?.let { if (!it.isRecycled && it !== scaled) it.recycle() }
        }
    }

    internal fun findCoverEntryHref(
        opfXml: Document,
        manifest: Map<String, EpubManifestItem>,
    ): String? {
        for (meta in opfXml.getElementsByTag("meta")) {
            if (meta.attr("name").equals("cover", ignoreCase = true)) {
                val content = meta.attr("content").trim()
                if (content.isNotEmpty()) {
                    manifest[content]?.let { return it.fullHref }
                    manifest.values.firstOrNull { it.href == content || it.fullHref == content }?.let {
                        return it.fullHref
                    }
                }
            }
        }
        for (item in manifest.values) {
            if (item.properties.split(Regex("""\s+""")).contains("cover-image")) {
                return item.fullHref
            }
        }
        for (item in manifest.values) {
            val lower = item.href.lowercase()
            val idLower = item.id.lowercase()
            val isImageExt = lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".webp")
            if ((lower.contains("cover") || idLower.contains("cover")) && isImageExt) {
                return item.fullHref
            }
        }
        return null
    }

    internal fun extractCoverIfMissing(epubPath: String, bookDir: File): String? {
        try {
            findExistingBookCover(bookDir)?.let { return it.absolutePath }
            val resolvedSource = resolveEpubSource(epubPath, bookDir.absolutePath) ?: return null
            return SafZipReader.withReader(resolvedSource) { reader ->
                val entries = reader.entries.filter { !it.isDirectory }
                val containerEntry = findSafZipEntry(entries, "META-INF/container.xml") ?: return@withReader null
                val containerXml = Jsoup.parse(readEntryString(reader, containerEntry), "", Parser.xmlParser())
                val opfPath = containerXml.select("rootfile")
                    .mapNotNull { it.attr("full-path").takeIf(String::isNotBlank) }
                    .firstOrNull() ?: return@withReader null
                val opfEntry = findSafZipEntry(entries, opfPath) ?: return@withReader null
                val opfXml = Jsoup.parse(readEntryString(reader, opfEntry), "", Parser.xmlParser())
                val opfDir = posixDirname(opfPath)
                val manifest = parseOpfManifest(opfXml, opfDir)
                val coverHref = findCoverEntryHref(opfXml, manifest) ?: return@withReader null
                val imgEntry = findSafZipEntry(entries, coverHref) ?: return@withReader null
                val rawBytes = reader.readEntryBytes(imgEntry)
                compressAndSaveCover(rawBytes, bookDir)
            }
        } catch (_: Throwable) {
        }
        return null
    }

    /**
     * 轻量提取待导入 EPUB 的封面字节（支持本地路径与 SAF `content://` URI），供目录选书封面宫格异步渲染。
     */
    internal fun extractCoverThumbnailBytes(
        context: Context,
        localPath: String?,
        documentUri: String?,
    ): ByteArray? {
        fun extractCoverFromSafReader(reader: SafZipReader): ByteArray? {
            val entries = reader.entries.filter { !it.isDirectory }
            val containerEntry = findSafZipEntry(entries, "META-INF/container.xml") ?: return null
            val containerXml = Jsoup.parse(readEntryString(reader, containerEntry), "", Parser.xmlParser())
            val opfPath = containerXml.select("rootfile")
                .mapNotNull { it.attr("full-path").takeIf(String::isNotBlank) }
                .firstOrNull() ?: return null
            val opfEntry = findSafZipEntry(entries, opfPath) ?: return null
            val opfXml = Jsoup.parse(readEntryString(reader, opfEntry), "", Parser.xmlParser())
            val opfDir = posixDirname(opfPath)
            val manifest = parseOpfManifest(opfXml, opfDir)
            val coverHref = findCoverEntryHref(opfXml, manifest) ?: return null
            val imgEntry = findSafZipEntry(entries, coverHref) ?: return null
            return reader.readEntryBytes(imgEntry)
        }

        val local = localPath?.trim()?.takeIf { it.isNotEmpty() }
        if (local != null) {
            try {
                val file = File(local)
                if (file.exists() && file.isFile) {
                    SafZipReader.open(file).use { reader ->
                        extractCoverFromSafReader(reader)?.let { return it }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        val uriStr = documentUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Fast random-access path via SafZipReader (reads only EOCD + OPF + cover entry, <5ms)
        runCatching {
            SafZipReader.open(context.contentResolver, Uri.parse(uriStr)).use { reader ->
                extractCoverFromSafReader(reader)
            }
        }.getOrNull()?.let { return it }

        return try {
            val uri = Uri.parse(uriStr)
            var opfPath: String? = null
            var coverTargetHref: String? = null
            var fallbackCoverBytes: ByteArray? = null

            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    val buf = ByteArray(16 * 1024)
                    val out = ByteArrayOutputStream()
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val name = normalizeEpubHref(entry.name)
                        val lower = name.lowercase()
                        val isMeta = lower == "meta-inf/container.xml" || lower.endsWith(".opf")
                        val isImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                            lower.endsWith(".png") || lower.endsWith(".webp")
                        val mightBeCover = isImage && (coverTargetHref == null && lower.contains("cover"))
                        val isExactCover = coverTargetHref != null && lower == coverTargetHref!!.lowercase()
                        if (!isMeta && !isExactCover && !mightBeCover) continue

                        out.reset()
                        var total = 0
                        while (true) {
                            val read = zis.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > 8 * 1024 * 1024) break
                            out.write(buf, 0, read)
                        }
                        if (total > 8 * 1024 * 1024) continue
                        val bytes = out.toByteArray()

                        when {
                            lower == "meta-inf/container.xml" -> {
                                val containerXml = Jsoup.parse(bytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
                                opfPath = containerXml.select("rootfile")
                                    .mapNotNull { it.attr("full-path").takeIf(String::isNotBlank) }
                                    .firstOrNull()
                                    ?.let { normalizeEpubHref(it) }
                            }
                            lower.endsWith(".opf") && (opfPath == null || lower == opfPath!!.lowercase()) -> {
                                val opfXml = Jsoup.parse(bytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
                                val resolvedOpfDir = posixDirname(opfPath ?: name)
                                val manifest = parseOpfManifest(opfXml, resolvedOpfDir)
                                coverTargetHref = findCoverEntryHref(opfXml, manifest)
                            }
                            isExactCover -> return bytes
                            mightBeCover && fallbackCoverBytes == null -> fallbackCoverBytes = bytes
                        }
                    }
                }
            }
            // If cover entry appeared earlier in ZIP than OPF, do one focused pass for exact coverTargetHref
            val targetLower = coverTargetHref?.lowercase()
            if (targetLower != null) {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(raw.buffered()).use { zis ->
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            if (entry.isDirectory) continue
                            if (normalizeEpubHref(entry.name).lowercase() == targetLower) {
                                return zis.readBytes()
                            }
                        }
                    }
                }
            }
            fallbackCoverBytes
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseChapterFilePath(
        chapter: ReaderChapter,
        fallbackEpubPath: String,
    ): Pair<String, String> {
        val raw = chapter.filePath.trim()
        if (raw.startsWith("sq-epub://")) {
            val rest = raw.removePrefix("sq-epub://")
            return when {
                rest.contains("#") -> {
                    val pathPart = rest.substringBefore("#").ifEmpty { fallbackEpubPath }
                    val hrefPart = rest.substringAfter("#").ifEmpty { chapter.href.substringBefore('#') }
                    pathPart to hrefPart
                }
                rest.contains("?entry=") -> {
                    val pathPart = rest.substringBefore("?entry=").ifEmpty { fallbackEpubPath }
                    val hrefPart = decodeLooseUriComponent(rest.substringAfter("?entry="))
                    pathPart to hrefPart
                }
                else -> {
                    val pathPart = rest.ifEmpty { fallbackEpubPath }
                    pathPart to chapter.href.substringBefore('#')
                }
            }
        }
        return fallbackEpubPath.ifEmpty { raw } to chapter.href.substringBefore('#')
    }

    private fun resolveEpubImageSourceLocation(epubPath: String, entryHref: String): Pair<String, String>? {
        var actualEpubPath = epubPath
        var actualEntryHref = entryHref
        if (actualEpubPath.startsWith("sq-epub://")) {
            val stripped = actualEpubPath.removePrefix("sq-epub://")
            if (stripped.contains("?entry=")) {
                actualEpubPath = stripped.substringBeforeLast("?entry=")
                if (actualEntryHref.isEmpty()) {
                    actualEntryHref = decodeLooseUriComponent(
                        stripped.substringAfterLast("?entry=").substringBefore('#')
                    )
                }
            } else if (stripped.contains("#")) {
                actualEpubPath = stripped.substringBefore("#")
                if (actualEntryHref.isEmpty()) {
                    actualEntryHref = decodeLooseUriComponent(stripped.substringAfter("#"))
                }
            } else {
                actualEpubPath = stripped
            }
        }
        if (actualEntryHref.startsWith("sq-epub://")) {
            val stripped = actualEntryHref.removePrefix("sq-epub://")
            if (stripped.contains("?entry=")) {
                if (actualEpubPath.isEmpty()) {
                    actualEpubPath = stripped.substringBeforeLast("?entry=")
                }
                actualEntryHref = decodeLooseUriComponent(
                    stripped.substringAfterLast("?entry=").substringBefore('#')
                )
            } else if (stripped.contains("#")) {
                if (actualEpubPath.isEmpty()) {
                    actualEpubPath = stripped.substringBefore("#")
                }
                actualEntryHref = decodeLooseUriComponent(stripped.substringAfter("#"))
            }
        }
        actualEntryHref = actualEntryHref.substringBefore('#').trim()
        if (actualEntryHref.isEmpty()) return null
        val resolvedSource = resolveEpubSource(actualEpubPath) ?: return null
        return resolvedSource to actualEntryHref
    }

    internal fun readEpubImageBounds(imageUri: String): Pair<Int, Int>? {
        return try {
            val (epubSource, entryHref) = resolveEpubImageSourceLocation(imageUri, "") ?: return null
            SafZipReader.withReader(epubSource) { reader ->
                val zipIndex = getOrBuildZipIndex(reader)
                val target = resolveZipEntryFromIndex(reader, zipIndex, entryHref) ?: return@withReader null
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                // Loop-read up to 64KB header bytes instead of passing raw InflaterInputStream to
                // decodeStream (single deflate reads can return short chunks and fail header sniffing).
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
                    val fullBytes = reader.readEntryBytes(target)
                    if (fullBytes.isNotEmpty()) {
                        BitmapFactory.decodeByteArray(fullBytes, 0, fullBytes.size, opts)
                    }
                }
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    opts.outWidth to opts.outHeight
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun readEpubImageBoundsRatio(imageUri: String): Float? =
        readEpubImageBounds(imageUri)?.let { (w, h) -> w.toFloat() / h.toFloat() }

    internal fun readEpubImageBytes(epubPath: String, entryHref: String): ByteArray? {
        return try {
            val (epubSource, actualEntryHref) = resolveEpubImageSourceLocation(epubPath, entryHref) ?: return null
            SafZipReader.withReader(epubSource) { reader ->
                val zipIndex = getOrBuildZipIndex(reader)
                val target = resolveZipEntryFromIndex(reader, zipIndex, actualEntryHref) ?: return@withReader null
                reader.readEntryBytes(target)
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun inspectBookImageDimensions(
        epubSource: String,
        imageUris: Collection<String>,
    ): Map<String, Pair<Long, Pair<Int, Int>>> {
        if (imageUris.isEmpty()) return emptyMap()
        val resolved = resolveEpubSource(epubSource) ?: return emptyMap()
        val result = HashMap<String, Pair<Long, Pair<Int, Int>>>(imageUris.size)
        try {
            SafZipReader.withReader(resolved) { reader ->
                val zipIndex = getOrBuildZipIndex(reader)
                for (uri in imageUris) {
                    val entryHref = uri.substringAfterLast("?entry=", "").takeIf { it.isNotEmpty() }
                        ?.let { decodeLooseUriComponent(it) }
                        ?: uri
                    val entry = resolveZipEntryFromIndex(reader, zipIndex, entryHref) ?: continue
                    val bytes = runCatching { reader.readEntryBytes(entry) }.getOrNull()
                        ?: continue
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }
                    result[uri] = bytes.size.toLong() to (opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0))
                }
            }
        } catch (_: Throwable) {
        }
        return result
    }

    internal fun findSafZipEntry(entries: List<SafZipEntry>, relativeHref: String): SafZipEntry? {
        if (relativeHref.isEmpty()) return null
        val cleanHref = relativeHref.substringBefore('#').substringBefore('?')
        val decodedHref = decodeLooseUriComponent(cleanHref)
        val normalized = normalizeEpubHref(decodedHref).lowercase()
        if (normalized.isEmpty()) return null
        val base = posixBasename(normalized)
        val parentBase = posixBasename(posixDirname(normalized))

        for (entry in entries) {
            val entryNorm = normalizeEpubHref(entry.name).lowercase()
            if (entryNorm == normalized) {
                return entry
            }
        }

        var bestSegmentMatch: SafZipEntry? = null
        var bestSegmentDiff = Int.MAX_VALUE
        for (entry in entries) {
            val entryNorm = normalizeEpubHref(entry.name).lowercase()
            if (entryNorm.endsWith("/$normalized")) {
                val diff = entryNorm.length - normalized.length
                if (diff < bestSegmentDiff) {
                    bestSegmentDiff = diff
                    bestSegmentMatch = entry
                }
            } else if (normalized.endsWith("/$entryNorm")) {
                val diff = normalized.length - entryNorm.length
                if (diff < bestSegmentDiff) {
                    bestSegmentDiff = diff
                    bestSegmentMatch = entry
                }
            }
        }
        if (bestSegmentMatch != null) return bestSegmentMatch

        if (base.isNotEmpty()) {
            var fallbackBaseMatch: SafZipEntry? = null
            for (entry in entries) {
                val entryNorm = normalizeEpubHref(entry.name).lowercase()
                if (posixBasename(entryNorm) == base) {
                    val entryParentBase = posixBasename(posixDirname(entryNorm))
                    if (parentBase.isNotEmpty() && entryParentBase == parentBase) {
                        return entry
                    }
                    if (fallbackBaseMatch == null) {
                        fallbackBaseMatch = entry
                    }
                }
            }
            if (fallbackBaseMatch != null) return fallbackBaseMatch
        }
        return null
    }

    internal fun findZipEntry(entries: List<ZipEntry>, relativeHref: String): ZipEntry? {
        if (relativeHref.isEmpty()) return null
        val cleanHref = relativeHref.substringBefore('#').substringBefore('?')
        val decodedHref = decodeLooseUriComponent(cleanHref)
        val normalized = normalizeEpubHref(decodedHref).lowercase()
        if (normalized.isEmpty()) return null
        val base = posixBasename(normalized)
        val parentBase = posixBasename(posixDirname(normalized))

        for (entry in entries) {
            val entryNorm = normalizeEpubHref(entry.name).lowercase()
            if (entryNorm == normalized) {
                return entry
            }
        }

        var bestSegmentMatch: ZipEntry? = null
        var bestSegmentDiff = Int.MAX_VALUE
        for (entry in entries) {
            val entryNorm = normalizeEpubHref(entry.name).lowercase()
            if (entryNorm.endsWith("/$normalized")) {
                val diff = entryNorm.length - normalized.length
                if (diff < bestSegmentDiff) {
                    bestSegmentDiff = diff
                    bestSegmentMatch = entry
                }
            } else if (normalized.endsWith("/$entryNorm")) {
                val diff = normalized.length - entryNorm.length
                if (diff < bestSegmentDiff) {
                    bestSegmentDiff = diff
                    bestSegmentMatch = entry
                }
            }
        }
        if (bestSegmentMatch != null) return bestSegmentMatch

        if (base.isNotEmpty()) {
            var fallbackBaseMatch: ZipEntry? = null
            for (entry in entries) {
                val entryNorm = normalizeEpubHref(entry.name).lowercase()
                if (posixBasename(entryNorm) == base) {
                    val entryParentBase = posixBasename(posixDirname(entryNorm))
                    if (parentBase.isNotEmpty() && entryParentBase == parentBase) {
                        return entry
                    }
                    if (fallbackBaseMatch == null) {
                        fallbackBaseMatch = entry
                    }
                }
            }
            if (fallbackBaseMatch != null) return fallbackBaseMatch
        }
        return null
    }

    internal fun resolveEpubSource(epubPath: String, bookDirHint: String = ""): String? {
        val cleanPath = epubPath
            .removePrefix("sq-epub://")
            .substringBefore('#')
            .substringBeforeLast("?entry=")
            .trim()
        if (AppContentResolverHolder.isContentUri(cleanPath)) {
            if (AppContentResolverHolder.getContentResolver() != null) {
                return cleanPath
            }
            if (bookDirHint.isNotEmpty()) {
                val inBookDir = File(bookDirHint, "book.epub")
                if (inBookDir.exists() && inBookDir.isFile && inBookDir.canRead()) {
                    return inBookDir.absolutePath
                }
            }
            return null
        }
        return resolveEpubFile(cleanPath, bookDirHint)?.absolutePath
    }

    internal fun resolveEpubFile(epubPath: String, bookDirHint: String = ""): File? {
        val cleanPath = epubPath
            .removePrefix("sq-epub://")
            .substringBefore('#')
            .substringBeforeLast("?entry=")
            .trim()
        if (AppContentResolverHolder.isContentUri(cleanPath)) {
            if (bookDirHint.isNotEmpty()) {
                val inBookDir = File(bookDirHint, "book.epub")
                if (inBookDir.exists() && inBookDir.isFile && inBookDir.canRead()) return inBookDir
            }
            return null
        }
        if (cleanPath.isNotEmpty()) {
            val direct = File(cleanPath)
            if (direct.exists() && direct.isFile && direct.canRead()) return direct
            val siblingLocal = direct.parentFile?.let { File(it, "book.epub") }
            if (siblingLocal != null && siblingLocal.exists() && siblingLocal.isFile && siblingLocal.canRead()) return siblingLocal
        }
        if (bookDirHint.isNotEmpty()) {
            val inBookDir = File(bookDirHint, "book.epub")
            if (inBookDir.exists() && inBookDir.isFile && inBookDir.canRead()) return inBookDir
        }
        val fileName = File(cleanPath).name
        if (fileName.isNotEmpty() && !fileName.equals("book.epub", ignoreCase = true)) {
            val candidateDirs = listOf(
                "/storage/emulated/0/Download",
                "/sdcard/Download",
                "/storage/emulated/0/Books",
                "/storage/emulated/0/Documents",
                "/sdcard",
            )
            for (dir in candidateDirs) {
                val candidate = File(dir, fileName)
                if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                    return candidate
                }
            }
        }
        return null
    }

    internal fun readEntryString(reader: SafZipReader, entry: SafZipEntry): String {
        val bytes = reader.readEntryBytes(entry)
        return decodeTextBytes(bytes)
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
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
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        val utf8Text = String(bytes, Charsets.UTF_8)
        val replacementCount = utf8Text.count { it == '\uFFFD' }
        if (replacementCount > 0) {
            try {
                val gbkText = String(bytes, Charset.forName("GB18030"))
                val gbkReplacements = gbkText.count { it == '\uFFFD' }
                if (gbkReplacements < replacementCount) {
                    return gbkText
                }
            } catch (_: Throwable) {
            }
        }
        return utf8Text
    }

    internal fun normalizeEpubHref(href: String): String {
        val decoded = decodeLooseUriComponent(href).replace('\\', '/')
        val parts = decoded.split('/')
        val stack = ArrayDeque<String>()
        for (part in parts) {
            if (part.isEmpty() || part == ".") continue
            if (part == "..") {
                if (stack.isNotEmpty() && stack.last() != "..") {
                    stack.removeLast()
                }
            } else {
                stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    internal fun resolveEpubHref(baseDir: String, href: String): String {
        val pathPart = href.substringBefore('#')
        val fragmentPart = href.substringAfter('#', missingDelimiterValue = "")
        val joined = if (baseDir.isEmpty() || baseDir == ".") pathPart else "$baseDir/$pathPart"
        val normalized = normalizeEpubHref(joined)
        return if (fragmentPart.isEmpty()) normalized else "$normalized#$fragmentPart"
    }

    internal fun posixDirname(path: String): String {
        val normalized = path.replace('\\', '/').trimEnd('/')
        val idx = normalized.lastIndexOf('/')
        return if (idx <= 0) "" else normalized.substring(0, idx)
    }

    internal fun posixBasename(path: String): String {
        val normalized = path.replace('\\', '/').trimEnd('/')
        val idx = normalized.lastIndexOf('/')
        return if (idx < 0) normalized else normalized.substring(idx + 1)
    }

    internal fun posixJoin(dir: String, rel: String): String {
        if (dir.isEmpty() || dir == ".") return rel
        if (rel.isEmpty()) return dir
        return "${dir.trimEnd('/')}/${rel.trimStart('/')}"
    }

    internal fun decodeLooseUriComponent(value: String): String {
        if (!value.contains('%')) return value
        return try {
            URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
        } catch (_: Throwable) {
            val repaired = value.replace(Regex("""%(?![0-9A-Fa-f]{2})"""), "%25")
                .replace("+", "%2B")
            try {
                URLDecoder.decode(repaired, "UTF-8")
            } catch (_: Throwable) {
                value
            }
        }
    }

    internal fun encodeUriQueryComponent(value: String): String {
        return try {
            URLEncoder.encode(value, "UTF-8")
                .replace("+", "%20")
                .replace("%2F", "/")
        } catch (_: Throwable) {
            value
        }
    }
}
