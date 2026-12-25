package com.squartor.reader.comic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.squartor.reader.data.AppContentResolverHolder
import com.squartor.reader.data.EpubBlock
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.ui.glass.decodeHardwareImageFile
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

/**
 * Streaming online comic engine (`sq-webcomic://`) bridging [VeneraSourceRepository] directly
 * into SQuartor's existing 144Hz Manga Reader (RTL/LTR paged, vertical scroll, dual-page spread,
 * pinch-zoom, page wheel, Hero cover flight, and Storage stats cache accounting).
 */
object WebComicStreamEngine {

    private const val SCHEME = "sq-webcomic://"
    private val SAFE_SEGMENT_REGEX = Regex("[^a-zA-Z0-9._-]")
    private val episodeUrlsCache = ConcurrentHashMap<String, List<String>>()
    private val inFlightEpisodeUrlRefresh = ConcurrentHashMap<String, CompletableDeferred<List<String>>>()
    private val refreshedUrlOverrides = ConcurrentHashMap<String, String>()
    private val prefetchedFirstPageBitmaps = ConcurrentHashMap<String, Bitmap>()

    private suspend fun refreshEpisodeImageUrls(
        repo: VeneraSourceRepository,
        sourceKey: String,
        comicId: String,
        epId: String,
    ): List<String> {
        val rawEpId = if (epId == "default") "" else epId
        val cacheKey = "$sourceKey::$comicId::$rawEpId"
        val owned = CompletableDeferred<List<String>>()
        val existing = inFlightEpisodeUrlRefresh.putIfAbsent(cacheKey, owned)
        if (existing != null) {
            return existing.await()
        }
        var refreshed: List<String> = emptyList()
        return try {
            episodeUrlsCache.remove(cacheKey)
            refreshed = runCatching {
                repo.loadEpisodeImages(sourceKey, comicId, rawEpId.ifBlank { null })
            }.getOrDefault(emptyList())
            if (refreshed.isNotEmpty()) {
                if (episodeUrlsCache.size > 64) episodeUrlsCache.clear()
                episodeUrlsCache[cacheKey] = refreshed
            }
            refreshed
        } finally {
            inFlightEpisodeUrlRefresh.remove(cacheKey, owned)
            if (!owned.isCompleted) {
                owned.complete(refreshed)
            }
        }
    }

    fun getPrefetchedFirstPageBitmap(
        sourceKey: String,
        comicId: String,
        epId: String? = null,
    ): Bitmap? {
        if (!epId.isNullOrBlank()) {
            val exact = prefetchedFirstPageBitmaps["$sourceKey::$comicId::$epId"]
            if (exact != null && !exact.isRecycled) return exact
        }
        val prefix = "$sourceKey::$comicId::"
        val fallback = prefetchedFirstPageBitmaps.entries.firstOrNull { (k, v) ->
            k.startsWith(prefix) && !v.isRecycled
        }?.value
        return fallback
    }

    suspend fun prefetchChapterFirstPage(
        sourceKey: String,
        comicId: String,
        epId: String,
        context: Context? = null,
    ): Bitmap? {
        val repo = resolveRepo(context) ?: return null
        val cacheKey = "$sourceKey::$comicId::$epId"
        prefetchedFirstPageBitmaps[cacheKey]?.takeIf { !it.isRecycled }?.let { return it }
        val urls = episodeUrlsCache[cacheKey]?.takeIf { it.isNotEmpty() } ?: runCatching {
            repo.loadEpisodeImages(sourceKey, comicId, epId.ifBlank { null })
        }.getOrDefault(emptyList()).also { list ->
            if (list.isNotEmpty()) {
                if (episodeUrlsCache.size > 64) episodeUrlsCache.clear()
                episodeUrlsCache[cacheKey] = list
            }
        }
        val firstUrl = urls.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val display = runCatching {
            repo.fetchComicPageForDisplay(
                sourceKey = sourceKey,
                comicId = comicId,
                epId = epId.ifBlank { "default" },
                pageIndex = 0,
                imageUrl = firstUrl,
            )
        }.getOrNull() ?: return null
        val decoded = display.hardwareBitmap?.takeIf { !it.isRecycled } ?: runCatching {
            decodeHardwareImageFile(file = display.file, maxEdgePx = 1600)
        }.getOrNull() ?: return null
        if (prefetchedFirstPageBitmaps.size >= 8) {
            prefetchedFirstPageBitmaps.keys.firstOrNull()?.let { prefetchedFirstPageBitmaps.remove(it) }
        }
        prefetchedFirstPageBitmaps[cacheKey] = decoded
        return decoded
    }

    data class ParsedImageUri(
        val sourceKey: String,
        val comicId: String,
        val epId: String,
        val pageIndex: Int,
        val imageUrl: String,
    )

    fun buildImageUri(
        sourceKey: String,
        comicId: String,
        epId: String,
        pageIndex: Int,
        imageUrl: String,
    ): String {
        val encKey = URLEncoder.encode(sourceKey, "UTF-8")
        val encComic = URLEncoder.encode(comicId, "UTF-8")
        val encEp = URLEncoder.encode(epId, "UTF-8")
        val encUrl = URLEncoder.encode(imageUrl, "UTF-8")
        return "$SCHEME$encKey/$encComic/$encEp/$pageIndex?url=$encUrl"
    }

    fun parseImageUri(raw: String): ParsedImageUri? {
        if (!raw.startsWith(SCHEME, ignoreCase = true)) return null
        val rest = raw.substring(SCHEME.length)
        val qIdx = rest.indexOf("?url=")
        if (qIdx <= 0) return null
        val pathPart = rest.substring(0, qIdx)
        val encodedUrl = rest.substring(qIdx + "?url=".length)
        val segs = pathPart.split('/')
        if (segs.size < 4) return null
        return runCatching {
            ParsedImageUri(
                sourceKey = URLDecoder.decode(segs[0], "UTF-8"),
                comicId = URLDecoder.decode(segs[1], "UTF-8"),
                epId = URLDecoder.decode(segs[2], "UTF-8"),
                pageIndex = segs[3].toInt(),
                imageUrl = URLDecoder.decode(encodedUrl, "UTF-8"),
            )
        }.getOrNull()
    }

    private fun resolveRepo(context: Context? = null): VeneraSourceRepository? {
        val ctx = context ?: AppContentResolverHolder.contextOrNull() ?: return null
        return VeneraSourceRepository.getInstance(ctx)
    }

    fun readChapterBlocks(
        book: BookEntry,
        chapter: ReaderChapter,
        context: Context? = null,
    ): List<EpubBlock> {
        val meta = book.remoteComicMeta ?: return emptyList()
        val repo = resolveRepo(context) ?: return emptyList()
        val epId = chapter.href
        val cacheKey = "${meta.sourceKey}::${meta.comicId}::$epId"
        val urls = episodeUrlsCache[cacheKey]?.takeIf { it.isNotEmpty() } ?: run {
            val isMainThread = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
            val fetched = runCatching {
                runBlocking {
                    var res = repo.loadEpisodeImages(meta.sourceKey, meta.comicId, epId.ifBlank { null })
                    if (res.isEmpty() && !isMainThread) {
                        kotlinx.coroutines.delay(120L)
                        res = repo.loadEpisodeImages(meta.sourceKey, meta.comicId, epId.ifBlank { null })
                    }
                    res
                }
            }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                if (episodeUrlsCache.size > 64) episodeUrlsCache.clear()
                episodeUrlsCache[cacheKey] = fetched
            }
            fetched
        }
        if (urls.isEmpty()) return emptyList()
        return urls.mapIndexed { idx, imgUrl ->
            EpubBlock(
                kind = "image",
                text = "",
                imageSrc = buildImageUri(
                    sourceKey = meta.sourceKey,
                    comicId = meta.comicId,
                    epId = epId.ifBlank { "default" },
                    pageIndex = idx,
                    imageUrl = imgUrl,
                ),
            )
        }
    }

    /**
     * Zero-copy display resolver for `sq-webcomic://` pages: returns either a direct GPU-resident
     * unscrambled `Bitmap.Config.HARDWARE` copy (0ms JPEG re-decode) or the cached disk [File].
     */
    internal suspend fun resolveComicPageForDisplay(
        imageUri: String,
        context: Context? = null,
        forceRefresh: Boolean = false,
    ): VeneraSourceRepository.ComicPageDisplayResult? {
        val parsed = parseImageUri(imageUri) ?: return null
        val repo = resolveRepo(context) ?: return null
        val effectiveUrl = refreshedUrlOverrides[imageUri]?.takeIf { it.isNotBlank() } ?: parsed.imageUrl
        val first = runCatching {
            repo.fetchComicPageForDisplay(
                sourceKey = parsed.sourceKey,
                comicId = parsed.comicId,
                epId = parsed.epId,
                pageIndex = parsed.pageIndex,
                imageUrl = effectiveUrl,
                forceRefresh = forceRefresh,
            )
        }.getOrNull()
        if (first != null) return first
        // If the embedded/cached CDN URL expired (e.g. rotated signed token), refresh episode image URLs
        // once (single-flight per chapter) and retry with the fresh URL for this page index.
        val freshUrls = refreshEpisodeImageUrls(
            repo = repo,
            sourceKey = parsed.sourceKey,
            comicId = parsed.comicId,
            epId = parsed.epId,
        )
        val refreshedUrl = freshUrls.getOrNull(parsed.pageIndex)?.takeIf { it.isNotBlank() } ?: return null
        if (refreshedUrl == effectiveUrl) return null
        if (refreshedUrlOverrides.size > 256) refreshedUrlOverrides.clear()
        refreshedUrlOverrides[imageUri] = refreshedUrl
        return runCatching {
            repo.fetchComicPageForDisplay(
                sourceKey = parsed.sourceKey,
                comicId = parsed.comicId,
                epId = parsed.epId,
                pageIndex = parsed.pageIndex,
                imageUrl = refreshedUrl,
                forceRefresh = forceRefresh,
            )
        }.getOrNull()
    }

    /**
     * Pure suspend disk-file resolver for `sq-webcomic://` pages (zero `runBlocking`, zero
     * intermediate `file.readBytes()` heap copy so Reader can decode directly from File via
     * `ImageDecoder` into GPU-resident `Bitmap.Config.HARDWARE`).
     */
    suspend fun resolveCachedComicPageFile(imageUri: String, context: Context? = null): File? {
        val parsed = parseImageUri(imageUri) ?: return null
        val repo = resolveRepo(context) ?: return null
        return runCatching {
            repo.fetchAndCacheComicPage(
                sourceKey = parsed.sourceKey,
                comicId = parsed.comicId,
                epId = parsed.epId,
                pageIndex = parsed.pageIndex,
                imageUrl = parsed.imageUrl,
            )
        }.getOrNull()
    }

    fun peekCachedComicPageFile(imageUri: String, context: Context? = null): File? {
        val parsed = parseImageUri(imageUri) ?: return null
        val ctx = context ?: AppContentResolverHolder.contextOrNull() ?: return null
        val safeKey = parsed.sourceKey.replace(SAFE_SEGMENT_REGEX, "_").take(64).ifBlank { "x" }
        val safeComic = parsed.comicId.replace(SAFE_SEGMENT_REGEX, "_").take(64).ifBlank { "x" }
        val safeEp = parsed.epId.replace(SAFE_SEGMENT_REGEX, "_").take(64).ifBlank { "x" }
        val effectiveUrl = refreshedUrlOverrides[imageUri]?.takeIf { it.isNotBlank() } ?: parsed.imageUrl
        val hash = VeneraCryptoBridge.hexEncode(
            VeneraCryptoBridge.digest("SHA-1", effectiveUrl.toByteArray(Charsets.UTF_8)),
        ).take(10)
        val cachedFile = File(
            File(ctx.cacheDir, "web_comics/$safeKey/$safeComic/$safeEp"),
            "p_${parsed.pageIndex}_$hash.img",
        )
        return cachedFile.takeIf { it.exists() && it.length() > 64L }
    }

    fun readWebComicImageBytes(imageUri: String, context: Context? = null): ByteArray? {
        val parsed = parseImageUri(imageUri) ?: return null
        val repo = resolveRepo(context) ?: return null
        val file = runCatching {
            runBlocking {
                repo.fetchAndCacheComicPage(
                    sourceKey = parsed.sourceKey,
                    comicId = parsed.comicId,
                    epId = parsed.epId,
                    pageIndex = parsed.pageIndex,
                    imageUrl = parsed.imageUrl,
                )
            }
        }.getOrNull() ?: return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    fun readWebComicImageBounds(imageUri: String, context: Context? = null): Pair<Int, Int>? {
        val cachedFile = peekCachedComicPageFile(imageUri, context) ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(cachedFile.absolutePath, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
    }

    fun buildBookEntryFromDetails(
        details: VeneraComicDetails,
        booksRootDir: File,
        repo: VeneraSourceRepository,
        existingBook: BookEntry? = null,
        initialChapterIndex: Int = 0,
        forceInitialChapter: Boolean = false,
    ): BookEntry {
        val safeSrc = details.sourceKey.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(24)
        val safeComic = details.id.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40)
        val bookId = existingBook?.id ?: "webcomic_${safeSrc}_$safeComic"
        val bookDir = File(booksRootDir, bookId).apply { mkdirs() }
        val freshCoverUrl = details.cover.trim()
        val expectedCoverName = com.squartor.reader.ui.state.onlineCoverFileNameForUrl(freshCoverUrl)
        val existingCoverFile = existingBook?.coverPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        val targetCoverFile = File(bookDir, expectedCoverName)
        val coverUrlMatchesExisting = existingCoverFile != null &&
            existingCoverFile.isFile &&
            existingCoverFile.length() > 64L &&
            (freshCoverUrl.isBlank() || existingCoverFile.name == expectedCoverName)
        val resolvedCoverPath = if (coverUrlMatchesExisting) {
            existingCoverFile.absolutePath
        } else if (targetCoverFile.isFile && targetCoverFile.length() > 64L) {
            targetCoverFile.absolutePath
        } else if (freshCoverUrl.isNotBlank() && repo.downloadCoverToFile(details.sourceKey, freshCoverUrl, targetCoverFile)) {
            if (existingCoverFile != null && existingCoverFile.absolutePath != targetCoverFile.absolutePath) {
                runCatching { existingCoverFile.delete() }
            }
            targetCoverFile.absolutePath
        } else {
            existingBook?.coverPath?.takeIf { File(it).isFile }
        }
        val chapters = if (details.chapters.isNotEmpty()) {
            details.chapters.map { ch ->
                ReaderChapter(
                    title = ch.title.ifBlank { "第 ${ch.index + 1} 话" },
                    href = ch.id,
                    filePath = "sq-webcomic-ep://${details.sourceKey}/${details.id}/${ch.id}",
                )
            }
        } else {
            listOf(
                ReaderChapter(
                    title = details.title.ifBlank { "正篇" },
                    href = "",
                    filePath = "sq-webcomic-ep://${details.sourceKey}/${details.id}/default",
                ),
            )
        }
        val flatTags = details.tags.values.flatten().distinct().take(12)
        val safeIdx = initialChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
        val meta = RemoteComicMeta(
            sourceKey = details.sourceKey,
            sourceName = details.sourceName,
            comicId = details.id,
            coverUrl = details.cover,
            comicUrl = details.url,
            description = details.description,
            tags = flatTags,
            lastSyncedAtMillis = System.currentTimeMillis(),
        )
        val authorFromTags = details.tags.entries
            .firstOrNull { (k, _) ->
                k.contains("作者") || k.equals("author", ignoreCase = true) || k.equals("authors", ignoreCase = true)
            }
            ?.value
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.joinToString(" / ")
            .orEmpty()
        val resolvedAuthor = details.subtitle.trim()
            .ifBlank { authorFromTags }
            .ifBlank { details.uploader?.trim().orEmpty() }
            .ifBlank {
                existingBook?.author?.trim()
                    ?.takeIf { it.isNotEmpty() && !it.equals(details.sourceName, ignoreCase = true) }
                    .orEmpty()
            }
            .ifBlank { details.sourceName }
        val resolvedChapterIndex = if (!forceInitialChapter && existingBook != null && initialChapterIndex == 0) {
            existingBook.currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
        } else {
            safeIdx
        }
        val (reconciledFinishedAt, reconciledProgress) = existingBook
            ?.reconcileOnlineChapterExpansion(
                newChapterCount = chapters.size,
                nextChapterIndex = resolvedChapterIndex,
                newChapters = chapters,
            )
            ?: (null to 0.0)
        return (existingBook ?: BookEntry(
            id = bookId,
            title = details.title.ifBlank { "未命名漫画" },
            author = resolvedAuthor,
            format = BookFormat.webComic,
            bookDir = bookDir.absolutePath,
            sourcePath = "sq-webcomic-book://${details.sourceKey}/${details.id}",
            importedAtMillis = System.currentTimeMillis(),
            chapters = chapters,
            coverPath = resolvedCoverPath,
            currentChapterIndex = safeIdx,
            storageMode = BookStorageMode.LINKED_URI,
            synopsis = details.description.takeIf { it.isNotBlank() },
            tags = flatTags,
            remoteComicMeta = meta,
        )).copy(
            title = details.title.ifBlank { existingBook?.title ?: "未命名漫画" },
            author = resolvedAuthor,
            chapters = chapters,
            coverPath = resolvedCoverPath ?: existingBook?.coverPath,
            currentChapterIndex = resolvedChapterIndex,
            progress = reconciledProgress,
            finishedAtMillis = reconciledFinishedAt,
            synopsis = details.description.takeIf { it.isNotBlank() } ?: existingBook?.synopsis,
            tags = if (flatTags.isNotEmpty()) flatTags else existingBook?.tags.orEmpty(),
            remoteComicMeta = meta,
        )
    }
}
