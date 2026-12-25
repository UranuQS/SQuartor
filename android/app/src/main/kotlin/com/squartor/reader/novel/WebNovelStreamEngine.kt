package com.squartor.reader.novel

import android.content.Context
import android.graphics.Bitmap
import com.squartor.reader.data.AppContentResolverHolder
import com.squartor.reader.data.EpubBlock
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.ui.reader.ReaderBlockItem
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Streaming online light novel engine (`sq-webnovel://` & `sq-webnovel-img://`) bridging
 * [LegadoSourceRepository] directly into SQuartor's native pagination, inline illustration
 * hardware decoding, TTS audiobook, annotations, bookmarks, and per-book layout override pipeline.
 */
object WebNovelStreamEngine {

    private const val CHAPTER_SCHEME = "sq-webnovel://"
    private const val ILLUSTRATION_SCHEME = "sq-webnovel-img://"
    internal const val LOAD_ERROR_PREFIX = "加载章节失败："
    private const val MAX_UNCACHED_GALLERY_ILLUST_FETCHES = 4

    fun isTransientLoadError(blocks: List<ReaderBlockItem>): Boolean =
        blocks.size == 1 && blocks[0].text.startsWith(LOAD_ERROR_PREFIX)

    private fun resolveRepo(context: Context? = null): LegadoSourceRepository? {
        val ctx = context?.applicationContext ?: AppContentResolverHolder.contextOrNull()?.applicationContext ?: return null
        return LegadoSourceRepository.getInstance(ctx)
    }

    fun buildChapterUri(sourceUrl: String, chapterUrl: String): String {
        val sEnc = URLEncoder.encode(sourceUrl, "UTF-8")
        val cEnc = URLEncoder.encode(chapterUrl, "UTF-8")
        return "$CHAPTER_SCHEME$sEnc|$cEnc"
    }

    fun parseChapterUri(uri: String): Pair<String, String>? {
        if (!uri.startsWith(CHAPTER_SCHEME, ignoreCase = true)) return null
        val payload = uri.substring(CHAPTER_SCHEME.length)
        val sep = payload.indexOf('|')
        if (sep <= 0 || sep >= payload.lastIndex) return null
        return runCatching {
            URLDecoder.decode(payload.substring(0, sep), "UTF-8") to
                URLDecoder.decode(payload.substring(sep + 1), "UTF-8")
        }.getOrNull()
    }

    fun buildIllustrationUri(sourceUrl: String, imageUrl: String): String {
        val sEnc = URLEncoder.encode(sourceUrl, "UTF-8")
        val iEnc = URLEncoder.encode(imageUrl, "UTF-8")
        return "$ILLUSTRATION_SCHEME$sEnc|$iEnc"
    }

    fun parseIllustrationUri(uri: String): Pair<String, String>? {
        if (!uri.startsWith(ILLUSTRATION_SCHEME, ignoreCase = true)) return null
        val payload = uri.substring(ILLUSTRATION_SCHEME.length)
        val sep = payload.indexOf('|')
        if (sep <= 0 || sep >= payload.lastIndex) return null
        return runCatching {
            URLDecoder.decode(payload.substring(0, sep), "UTF-8") to
                URLDecoder.decode(payload.substring(sep + 1), "UTF-8")
        }.getOrNull()
    }

    fun readChapterBlocks(
        book: BookEntry,
        chapter: ReaderChapter,
        context: Context? = null,
    ): List<EpubBlock> {
        val repo = resolveRepo(context)
            ?: return listOf(EpubBlock(kind = "paragraph", text = "在线轻小说引擎未就绪，请返回重试。"))
        val parsed = parseChapterUri(chapter.filePath)
            ?: parseChapterUri(chapter.href)
            ?: book.remoteNovelMeta?.let { it.sourceUrl to chapter.href }
            ?: return listOf(EpubBlock(kind = "paragraph", text = "章节地址无效。"))
        val (sourceUrl, chapterUrl) = parsed
        if (sourceUrl.isBlank() || chapterUrl.isBlank()) {
            return listOf(EpubBlock(kind = "paragraph", text = "该条目为分卷标题，请选择下一章节阅读。"))
        }
        return runCatching {
            runBlocking { repo.loadChapterBlocks(sourceUrl, chapterUrl) }
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            listOf(
                EpubBlock(
                    kind = "paragraph",
                    text = "加载章节失败：${err.message ?: "请检查网络或书源状态"}",
                ),
            )
        }.ifEmpty {
            listOf(EpubBlock(kind = "paragraph", text = "本章正文为空或被站点防爬拦截，可尝试切换书源。"))
        }
    }

    suspend fun resolveCachedIllustrationFile(uri: String, context: Context? = null): File? {
        val repo = resolveRepo(context) ?: return null
        val (sourceUrl, imageUrl) = parseIllustrationUri(uri) ?: return null
        return runCatching {
            repo.fetchInlineIllustrationFile(sourceUrl, imageUrl)
        }.getOrNull()
    }

    internal fun isDedicatedIllustrationChapterTitle(rawTitle: String): Boolean {
        val low = rawTitle.trim().lowercase()
        if (low.isEmpty()) return false
        return low.contains("插图") ||
            low.contains("插圖") ||
            low.contains("彩插") ||
            low.contains("彩页") ||
            low.contains("彩頁") ||
            low.contains("画廊") ||
            low.contains("畫廊") ||
            low.contains("图集") ||
            low.contains("圖集") ||
            low.contains("illustration")
    }

    /**
     * Collects book illustrations for a streaming online light novel (`BookFormat.webNovel`):
     * - Instantly scans all already-cached chapters (memory + disk) for inline images
     * - Concurrently fetches dedicated illustration chapters (e.g. Wenku8's per-volume `插图`
     *   chapters) plus the active chapter with bounded concurrency so the "书内插图" gallery
     *   displays full-book illustrations even before reading every volume.
     */
    suspend fun listWebNovelGalleryImages(
        book: BookEntry,
        context: Context? = null,
        repoOverride: LegadoSourceRepository? = null,
    ): List<BookImageItem> = streamWebNovelGalleryImages(
        book = book,
        context = context,
        repoOverride = repoOverride,
        onBatchUpdate = {},
    )

    /**
     * Progressive streaming gallery scanner for online light novels:
     * - Emits already-cached chapter images immediately (t = 0ms) via [onBatchUpdate].
     * - Fetches uncached current & illustration chapters one-by-one (preserving HTTP 429 breaker)
     *   and emits an updated list the instant EACH chapter finishes so cards render immediately
     *   instead of blocking on all chapters over slow hosts.
     */
    suspend fun streamWebNovelGalleryImages(
        book: BookEntry,
        context: Context? = null,
        repoOverride: LegadoSourceRepository? = null,
        onBatchUpdate: suspend (List<BookImageItem>) -> Unit,
    ): List<BookImageItem> = withContext(Dispatchers.IO) {
        val repo = repoOverride ?: resolveRepo(context) ?: return@withContext emptyList()
        if (book.chapters.isEmpty()) return@withContext emptyList()

        data class ChapterSourceInfo(
            val index: Int,
            val title: String,
            val volumeTitle: String?,
            val sourceUrl: String,
            val chapterUrl: String,
            val isIllustrationChapter: Boolean,
        )

        val chapterInfos = book.chapters.mapIndexedNotNull { idx, ch ->
            val parsed = parseChapterUri(ch.filePath)
                ?: parseChapterUri(ch.href)
                ?: book.remoteNovelMeta?.let { it.sourceUrl to ch.href }
                ?: return@mapIndexedNotNull null
            val (srcUrl, chUrl) = parsed
            if (srcUrl.isBlank() || chUrl.isBlank()) return@mapIndexedNotNull null
            val cleanTitle = ch.title.trim().let { t ->
                val vol = ch.anchor?.trim().orEmpty()
                if (vol.isNotEmpty() && t.startsWith("$vol · ")) t.removePrefix("$vol · ").trim() else t
            }
            ChapterSourceInfo(
                index = idx,
                title = cleanTitle.ifBlank { "第 ${idx + 1} 章" },
                volumeTitle = ch.anchor?.trim()?.takeIf { it.isNotEmpty() },
                sourceUrl = srcUrl,
                chapterUrl = chUrl,
                isIllustrationChapter = isDedicatedIllustrationChapterTitle(cleanTitle) ||
                    isDedicatedIllustrationChapterTitle(ch.title),
            )
        }
        if (chapterInfos.isEmpty()) return@withContext emptyList()

        fun buildOrderedGalleryItems(blocksByChapter: Map<Int, List<EpubBlock>>): List<BookImageItem> {
            val out = ArrayList<BookImageItem>()
            val seenUris = HashSet<String>()
            for (info in chapterInfos) {
                val blocks = blocksByChapter[info.index] ?: continue
                var charOffset = 0
                var imgIdxInChapter = 0
                val galleryChapterLabel = if (!info.volumeTitle.isNullOrBlank()) {
                    "${info.volumeTitle} · ${info.title}"
                } else {
                    info.title
                }
                for (block in blocks) {
                    if (block.kind == "image" && !block.imageSrc.isNullOrBlank()) {
                        val uri = block.imageSrc
                        if (seenUris.add(uri)) {
                            val lowTitle = info.title.lowercase()
                            val isColor = lowTitle.contains("彩插") ||
                                lowTitle.contains("彩页") ||
                                lowTitle.contains("彩頁") ||
                                (info.isIllustrationChapter && imgIdxInChapter < 2)
                            out.add(
                                BookImageItem(
                                    index = out.size,
                                    imageSrc = uri,
                                    chapterIndex = info.index,
                                    chapterTitle = galleryChapterLabel,
                                    altText = block.text,
                                    estimatedCharOffset = charOffset,
                                    isColorPage = isColor,
                                ),
                            )
                            imgIdxInChapter++
                        }
                        charOffset += 1
                    } else {
                        charOffset += block.text.length
                    }
                }
            }
            return out
        }

        val blocksByChapter = HashMap<Int, List<EpubBlock>>()
        val uncachedIllustChapters = ArrayList<ChapterSourceInfo>()
        var uncachedCurrentChapter: ChapterSourceInfo? = null
        for (info in chapterInfos) {
            val cached = repo.peekCachedChapterBlocks(info.sourceUrl, info.chapterUrl)
            if (cached != null) {
                blocksByChapter[info.index] = cached
            } else if (info.isIllustrationChapter) {
                uncachedIllustChapters.add(info)
            } else if (info.index == book.currentChapterIndex) {
                uncachedCurrentChapter = info
            }
        }

        var latestItems = buildOrderedGalleryItems(blocksByChapter)
        if (latestItems.isNotEmpty()) {
            onBatchUpdate(latestItems)
        }

        // Prioritize illustration chapters closest to the user's current reading position (same volume
        // first!), cap live uncached network fetches per open, and execute sequentially with an
        // HTTP 429 circuit-breaker so multi-volume books never trigger host rate limits.
        val prioritizedIllust = uncachedIllustChapters
            .sortedBy { abs(it.index - book.currentChapterIndex) }
            .take(MAX_UNCACHED_GALLERY_ILLUST_FETCHES)
        val toFetch = buildList {
            if (uncachedCurrentChapter != null) add(uncachedCurrentChapter)
            addAll(prioritizedIllust)
        }

        if (toFetch.isNotEmpty()) {
            val rateLimited = AtomicBoolean(false)
            val emitMutex = Mutex()
            suspend fun fetchAndEmit(info: ChapterSourceInfo) {
                if (rateLimited.get()) return
                val loadRes = runCatching {
                    repo.loadChapterBlocks(info.sourceUrl, info.chapterUrl)
                }
                val blocks = loadRes.getOrNull()
                if (!blocks.isNullOrEmpty()) {
                    emitMutex.withLock {
                        blocksByChapter[info.index] = blocks
                        val nextItems = buildOrderedGalleryItems(blocksByChapter)
                        if (nextItems.size != latestItems.size) {
                            latestItems = nextItems
                            onBatchUpdate(latestItems)
                        }
                    }
                } else {
                    val errMsg = loadRes.exceptionOrNull()?.message.orEmpty()
                    if (errMsg.contains("429")) {
                        // Trip circuit-breaker immediately so remaining chapters don't extend cooldown.
                        rateLimited.set(true)
                    }
                }
            }

            // Fetch the highest-priority chapter (current chapter / nearest volume) first for lowest
            // time-to-first-image and immediate 429 probing, then stream remaining chapters 3-way parallel.
            fetchAndEmit(toFetch.first())
            val remaining = toFetch.drop(1)
            if (remaining.isNotEmpty() && !rateLimited.get()) {
                val scanGate = Semaphore(3)
                coroutineScope {
                    remaining.map { info ->
                        async(Dispatchers.IO) {
                            if (rateLimited.get()) return@async
                            scanGate.withPermit {
                                fetchAndEmit(info)
                            }
                        }
                    }.awaitAll()
                }
            }
        }

        latestItems
    }

    fun stableBookId(sourceUrl: String, bookUrl: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$sourceUrl::$bookUrl".toByteArray(Charsets.UTF_8))
        val hex = digest.take(10).joinToString("") { "%02x".format(it) }
        return "webnovel_$hex"
    }

    fun buildBookEntry(
        context: Context,
        details: OnlineNovelDetails,
        existingBook: BookEntry? = null,
        initialChapterIndex: Int = 0,
        forceInitialChapter: Boolean = false,
        coverBitmap: Bitmap? = null,
    ): BookEntry {
        val bookId = existingBook?.id ?: stableBookId(details.summary.sourceUrl, details.summary.bookUrl)
        val bookDir = File(File(context.applicationContext.filesDir, "books"), bookId).apply { mkdirs() }
        val freshCoverUrl = details.coverUrl.ifBlank { details.summary.coverUrl }.trim()
        val expectedCoverName = com.squartor.reader.ui.state.onlineCoverFileNameForUrl(freshCoverUrl)
        val existingCoverFile = existingBook?.coverPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        val existingCoverStillValid = existingCoverFile != null &&
            existingCoverFile.isFile &&
            existingCoverFile.length() > 64L &&
            (freshCoverUrl.isBlank() || existingCoverFile.name == expectedCoverName)
        var resolvedCoverPath = if (existingCoverStillValid) existingCoverFile.absolutePath else null
        if (resolvedCoverPath == null && coverBitmap != null && !coverBitmap.isRecycled) {
            val outFile = File(bookDir, expectedCoverName)
            runCatching {
                val sw = if (coverBitmap.config == Bitmap.Config.HARDWARE) {
                    coverBitmap.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    coverBitmap
                }
                if (sw != null) {
                    outFile.outputStream().use { os -> sw.compress(Bitmap.CompressFormat.JPEG, 90, os) }
                    if (sw !== coverBitmap) sw.recycle()
                    if (outFile.exists() && outFile.length() > 64L) {
                        if (existingCoverFile != null && existingCoverFile.absolutePath != outFile.absolutePath) {
                            runCatching { existingCoverFile.delete() }
                        }
                        resolvedCoverPath = outFile.absolutePath
                    }
                }
            }
        }
        if (resolvedCoverPath == null) {
            resolvedCoverPath = existingBook?.coverPath?.takeIf { File(it).isFile }
        }
        val readableChapters = details.chapters.filter { !it.isVolume && it.url.isNotBlank() }
        val hasVolumes = readableChapters.any { !it.volumeTitle.isNullOrBlank() }
        val chapters = readableChapters.map { ch ->
            val chapterUri = buildChapterUri(details.summary.sourceUrl, ch.url)
            val volTitle = ch.volumeTitle?.trim()?.takeIf { it.isNotEmpty() }
            // Keep `title` strictly as the crisp chapter title (e.g. "序章", "第一章 外行人", "插图");
            // volume title lives in `anchor` so ReaderTocPanel renders collapsible volume groups
            // without truncating chapter titles or shifting readable chapter indices!
            val cleanChapterTitle = ch.title.trim().ifBlank { "未命名章节" }
            ReaderChapter(
                title = cleanChapterTitle,
                href = ch.url,
                filePath = chapterUri,
                anchor = volTitle,
                tocDepth = if (hasVolumes && volTitle != null) 1 else 0,
            )
        }
        val safeIdx = initialChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
        val meta = RemoteNovelMeta(
            sourceUrl = details.summary.sourceUrl,
            sourceName = details.summary.sourceName,
            bookUrl = details.summary.bookUrl,
            tocUrl = details.tocUrl,
            coverUrl = details.coverUrl,
            description = details.description,
            lastChapter = details.lastChapter,
            tags = details.tags,
            lastSyncedAtMillis = System.currentTimeMillis(),
        )
        val resolvedAuthor = details.summary.author.trim()
            .ifBlank { existingBook?.author?.trim().orEmpty() }
            .ifBlank { details.summary.sourceName }
        val resolvedChapterIndex = if (!forceInitialChapter && existingBook != null && initialChapterIndex == 0) {
            existingBook.currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
        } else {
            safeIdx
        }
        val (reconciledFinishedAt, reconciledProgress) = existingBook
            ?.reconcileOnlineChapterExpansion(
                newChapterCount = chapters.size,
                nextChapterIndex = resolvedChapterIndex,
            )
            ?: (null to 0.0)
        return (existingBook ?: BookEntry(
            id = bookId,
            title = details.summary.title.ifBlank { "未命名轻小说" },
            author = resolvedAuthor,
            format = BookFormat.webNovel,
            bookDir = bookDir.absolutePath,
            sourcePath = "sq-webnovel-book://${details.summary.bookUrl}",
            importedAtMillis = System.currentTimeMillis(),
            chapters = chapters,
            coverPath = resolvedCoverPath,
            currentChapterIndex = safeIdx,
            storageMode = BookStorageMode.LINKED_URI,
            synopsis = details.description.takeIf { it.isNotBlank() },
            tags = details.tags,
            remoteNovelMeta = meta,
        )).copy(
            title = details.summary.title.ifBlank { existingBook?.title ?: "未命名轻小说" },
            author = resolvedAuthor,
            chapters = chapters,
            coverPath = resolvedCoverPath ?: existingBook?.coverPath,
            currentChapterIndex = resolvedChapterIndex,
            progress = reconciledProgress,
            finishedAtMillis = reconciledFinishedAt,
            synopsis = details.description.takeIf { it.isNotBlank() } ?: existingBook?.synopsis,
            tags = if (details.tags.isNotEmpty()) details.tags else existingBook?.tags.orEmpty(),
            remoteNovelMeta = meta,
        )
    }
}
