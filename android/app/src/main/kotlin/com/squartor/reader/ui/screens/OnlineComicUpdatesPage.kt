package com.squartor.reader.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.OnlineNovelSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal data class OnlineComicUpdateRecord(
    val bookId: String,
    val newChapters: Int,
    val remoteChapterCount: Int,
    val latestChapterTitle: String,
    val checkedAtMillis: Long,
    val syncedChapterCount: Int = 0,
)

internal enum class ComicFollowBucket {
    HasUpdates,
    CatchingUp,
    CaughtUp,
    NotStarted,
}

internal data class ComicFollowProgress(
    val bucket: ComicFollowBucket,
    val newChapters: Int,
    val totalChapters: Int,
    val readChapterNumber: Int,
    val remainingChapters: Int,
    val hasReadActivity: Boolean,
)

/**
 * Classifies a collected online comic strictly by BOTH remote update delta AND real user reading
 * progress so unread shelf additions are never mislabeled as「已追平」:
 * - [ComicFollowBucket.HasUpdates]: remote published newer chapters than local/synced baseline.
 * - [ComicFollowBucket.CatchingUp]: user has started reading, still has unread chapters behind latest.
 * - [ComicFollowBucket.CaughtUp]: user has actually read up to the latest chapter & no pending updates.
 * - [ComicFollowBucket.NotStarted]: collected on shelf only, never opened for reading yet.
 */
internal fun classifyComicFollowProgress(
    book: BookEntry,
    record: OnlineComicUpdateRecord?,
): ComicFollowProgress {
    val delta = (record?.newChapters ?: 0).coerceAtLeast(0)
    val remoteCount = record?.remoteChapterCount ?: 0
    val totalChapters = maxOf(remoteCount, book.chapters.size)
    val hasReadActivity = book.lastReadAtMillis != null ||
        book.startedAtMillis != null ||
        book.progress > 0.001 ||
        book.currentChapterIndex > 0 ||
        book.isFinished
    val clampedIdx = if (totalChapters > 0) {
        book.currentChapterIndex.coerceIn(0, totalChapters - 1)
    } else {
        0
    }
    val readChapterNum = if (hasReadActivity && totalChapters > 0) clampedIdx + 1 else 0
    val remoteAheadOfLocal = remoteCount > book.chapters.size
    val finishedWithoutNewRemote = book.isFinished && !remoteAheadOfLocal
    val remaining = when {
        totalChapters <= 0 -> 0
        !hasReadActivity -> totalChapters
        finishedWithoutNewRemote -> 0
        else -> (totalChapters - readChapterNum).coerceAtLeast(0)
    }
    val isAtLatest = hasReadActivity && (
        finishedWithoutNewRemote || (totalChapters > 0 && clampedIdx >= totalChapters - 1)
    )
    val bucket = when {
        delta > 0 -> ComicFollowBucket.HasUpdates
        !hasReadActivity -> ComicFollowBucket.NotStarted
        isAtLatest -> ComicFollowBucket.CaughtUp
        else -> ComicFollowBucket.CatchingUp
    }
    return ComicFollowProgress(
        bucket = bucket,
        newChapters = delta,
        totalChapters = totalChapters,
        readChapterNumber = readChapterNum,
        remainingChapters = remaining,
        hasReadActivity = hasReadActivity,
    )
}

internal object OnlineComicUpdateStore {
    private const val PREFS_NAME = "squartor_comic_updates_v1"
    private val cacheLock = Any()
    @Volatile
    private var cachedRecords: Map<String, OnlineComicUpdateRecord>? = null

    private val _recordsVersion = MutableStateFlow(0)
    val recordsVersion: StateFlow<Int> = _recordsVersion.asStateFlow()

    fun peekCached(): Map<String, OnlineComicUpdateRecord>? = cachedRecords

    fun warm(context: Context): Map<String, OnlineComicUpdateRecord> {
        cachedRecords?.let { return it }
        return loadAll(context)
    }

    fun loadAll(context: Context): Map<String, OnlineComicUpdateRecord> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = linkedMapOf<String, OnlineComicUpdateRecord>()
        for ((k, v) in prefs.all) {
            val raw = v as? String ?: continue
            runCatching {
                val obj = JSONObject(raw)
                out[k] = OnlineComicUpdateRecord(
                    bookId = k,
                    newChapters = obj.optInt("newChapters", 0).coerceAtLeast(0),
                    remoteChapterCount = obj.optInt("remoteCount", 0).coerceAtLeast(0),
                    latestChapterTitle = obj.optString("latestTitle", ""),
                    checkedAtMillis = obj.optLong("checkedAt", 0L),
                    syncedChapterCount = obj.optInt("syncedCount", 0).coerceAtLeast(0),
                )
            }
        }
        val snapshot = out.toMap()
        synchronized(cacheLock) {
            cachedRecords = snapshot
        }
        return snapshot
    }

    fun saveRecord(context: Context, rec: OnlineComicUpdateRecord) {
        val obj = JSONObject().apply {
            put("newChapters", rec.newChapters)
            put("remoteCount", rec.remoteChapterCount)
            put("latestTitle", rec.latestChapterTitle)
            put("checkedAt", rec.checkedAtMillis)
            put("syncedCount", rec.syncedChapterCount)
        }
        synchronized(cacheLock) {
            cachedRecords = (cachedRecords ?: emptyMap()) + (rec.bookId to rec)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(rec.bookId, obj.toString())
            .apply()
        _recordsVersion.value += 1
    }

    fun markBookSynced(context: Context, bookId: String, syncedChapterCount: Int, latestTitle: String) {
        saveRecord(
            context,
            OnlineComicUpdateRecord(
                bookId = bookId,
                newChapters = 0,
                remoteChapterCount = syncedChapterCount,
                latestChapterTitle = latestTitle,
                checkedAtMillis = System.currentTimeMillis(),
                syncedChapterCount = syncedChapterCount,
            ),
        )
    }

    fun countPendingUpdates(
        context: Context,
        shelfBooks: List<BookEntry>,
        comicEnabled: Boolean = true,
        novelEnabled: Boolean = true,
    ): Int {
        if (!comicEnabled && !novelEnabled) return 0
        val records = loadAll(context)
        return shelfBooks.count { book ->
            val eligible = (comicEnabled && book.format == BookFormat.webComic) ||
                (novelEnabled && book.format == BookFormat.webNovel)
            eligible && (records[book.id]?.newChapters ?: 0) > 0
        }
    }

    suspend fun refreshCollectedUpdates(
        context: Context,
        shelfBooks: List<BookEntry>,
        comicEnabled: Boolean = true,
        novelEnabled: Boolean = true,
        onComicDetailsFetched: (suspend (com.squartor.reader.comic.VeneraComicDetails) -> Unit)? = null,
        onNovelDetailsFetched: (suspend (com.squartor.reader.novel.OnlineNovelDetails) -> Unit)? = null,
        onProgress: (suspend (checked: Int, total: Int, records: Map<String, OnlineComicUpdateRecord>) -> Unit)? = null,
    ): Map<String, OnlineComicUpdateRecord> {
        val targets = shelfBooks.filter { book ->
            (comicEnabled && book.format == BookFormat.webComic && book.remoteComicMeta != null) ||
                (novelEnabled && book.format == BookFormat.webNovel && book.remoteNovelMeta != null)
        }
        val nextMap = withContext(Dispatchers.IO) { loadAll(context).toMutableMap() }
        if (targets.isEmpty()) return nextMap.toMap()

        val comicRepo by lazy { VeneraSourceRepository.getInstance(context) }
        val novelRepo by lazy { LegadoSourceRepository.getInstance(context) }
        var checked = 0
        val total = targets.size

        for (book in targets) {
            when {
                book.format == BookFormat.webComic && book.remoteComicMeta != null -> {
                    val meta = book.remoteComicMeta
                    val details = withContext(Dispatchers.IO) {
                        withTimeoutOrNull(10_000L) {
                            runCatching { comicRepo.loadComicDetails(meta.sourceKey, meta.comicId) }.getOrNull()
                        }
                    }
                    if (details != null && details.chapters.isNotEmpty()) {
                        val remoteCount = details.chapters.size
                        val prevRec = nextMap[book.id]
                        val prevSynced = prevRec?.syncedChapterCount ?: 0
                        val baselineCount = if (prevRec != null && prevRec.newChapters > 0 && prevSynced > 0) {
                            prevSynced
                        } else {
                            maxOf(book.chapters.size, prevSynced)
                        }
                        val delta = (remoteCount - baselineCount).coerceAtLeast(0)
                        val latestTitle = details.chapters.lastOrNull()?.title.orEmpty()
                        val rec = OnlineComicUpdateRecord(
                            bookId = book.id,
                            newChapters = delta,
                            remoteChapterCount = remoteCount,
                            latestChapterTitle = latestTitle,
                            checkedAtMillis = System.currentTimeMillis(),
                            syncedChapterCount = if (delta > 0) baselineCount else prevSynced,
                        )
                        saveRecord(context, rec)
                        nextMap[book.id] = rec
                        if (remoteCount > book.chapters.size) {
                            runCatching { onComicDetailsFetched?.invoke(details) }
                        }
                    }
                }
                book.format == BookFormat.webNovel && book.remoteNovelMeta != null -> {
                    val meta = book.remoteNovelMeta
                    val fallbackSummary = OnlineNovelSummary(
                        sourceUrl = meta.sourceUrl,
                        sourceName = meta.sourceName,
                        bookUrl = meta.bookUrl,
                        title = book.title,
                        author = book.author,
                        coverUrl = meta.coverUrl,
                        intro = meta.description,
                        tags = meta.tags,
                        lastChapter = meta.lastChapter,
                    )
                    val details = withContext(Dispatchers.IO) {
                        withTimeoutOrNull(12_000L) {
                            runCatching {
                                novelRepo.loadNovelDetails(
                                    sourceUrl = meta.sourceUrl,
                                    bookUrl = meta.bookUrl,
                                    fallbackSummary = fallbackSummary,
                                    forceRefresh = true,
                                )
                            }.getOrNull()
                        }
                    }
                    if (details != null) {
                        val remoteCount = details.chapters.count { !it.isVolume }
                        if (remoteCount > 0) {
                            val prevRec = nextMap[book.id]
                            val prevSynced = prevRec?.syncedChapterCount ?: 0
                            val baselineCount = if (prevRec != null && prevRec.newChapters > 0 && prevSynced > 0) {
                                prevSynced
                            } else {
                                maxOf(book.chapters.size, prevSynced)
                            }
                            val delta = (remoteCount - baselineCount).coerceAtLeast(0)
                            val latestTitle = details.chapters.lastOrNull { !it.isVolume }?.title
                                ?.takeIf { it.isNotBlank() }
                                ?: details.lastChapter
                            val rec = OnlineComicUpdateRecord(
                                bookId = book.id,
                                newChapters = delta,
                                remoteChapterCount = remoteCount,
                                latestChapterTitle = latestTitle,
                                checkedAtMillis = System.currentTimeMillis(),
                                syncedChapterCount = if (delta > 0) baselineCount else prevSynced,
                            )
                            saveRecord(context, rec)
                            nextMap[book.id] = rec
                            if (remoteCount > book.chapters.size) {
                                runCatching { onNovelDetailsFetched?.invoke(details) }
                            }
                        }
                    }
                }
            }
            checked += 1
            onProgress?.invoke(checked, total, nextMap.toMap())
        }
        return nextMap.toMap()
    }
}

internal enum class UpdatesMediaTab(val label: String) {
    All("全部"),
    Comic("漫画"),
    Novel("轻小说"),
}

internal data class UpdatesSourceOption(
    val sourceKey: String,
    val label: String,
    val count: Int,
    val updatedCount: Int,
)

internal fun BookEntry.updatesCompositeSourceKey(): String? = when {
    format == BookFormat.webComic && remoteComicMeta != null ->
        "comic::${remoteComicMeta.sourceKey}"
    format == BookFormat.webNovel && remoteNovelMeta != null ->
        "novel::${remoteNovelMeta.sourceUrl}"
    else -> null
}

internal fun BookEntry.updatesSourceDisplayName(): String = when {
    format == BookFormat.webComic && remoteComicMeta != null ->
        remoteComicMeta.sourceName.ifBlank { remoteComicMeta.sourceKey }
    format == BookFormat.webNovel && remoteNovelMeta != null ->
        remoteNovelMeta.sourceName.ifBlank { remoteNovelMeta.sourceUrl }
    else -> ""
}
