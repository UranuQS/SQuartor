package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.OnlineNovelSummary
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unifiedScrollEdgeBlurFade
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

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

private enum class UpdatesMediaTab(val label: String) {
    All("全部"),
    Comic("漫画"),
    Novel("轻小说"),
}

private data class UpdatesSourceOption(
    val sourceKey: String,
    val label: String,
    val count: Int,
    val updatedCount: Int,
)

private fun BookEntry.updatesCompositeSourceKey(): String? = when {
    format == BookFormat.webComic && remoteComicMeta != null ->
        "comic::${remoteComicMeta.sourceKey}"
    format == BookFormat.webNovel && remoteNovelMeta != null ->
        "novel::${remoteNovelMeta.sourceUrl}"
    else -> null
}

private fun BookEntry.updatesSourceDisplayName(): String = when {
    format == BookFormat.webComic && remoteComicMeta != null ->
        remoteComicMeta.sourceName.ifBlank { remoteComicMeta.sourceKey }
    format == BookFormat.webNovel && remoteNovelMeta != null ->
        remoteNovelMeta.sourceName.ifBlank { remoteNovelMeta.sourceUrl }
    else -> ""
}

/**
 * Full-screen open-canvas「追更更新」page (1:1 aligned with UI_DESIGN_SPEC §5.5, §6.2, §6.4, §6.5, §6.6, §7, §9.1 & §11):
 * - Pure unified canvas + 220dp top skylight atmosphere + [StatusBarEdgeVeil];
 * - Floating pure [Ios27GlassVariant.Chrome] Liquid Glass top bar (`← 追更更新` + `↻ 检查`);
 * - Scheme 1 open-canvas underline bar: fixed 3 media tabs (`全部 · 漫画 · 轻小说`) with
 *   shared spring-gliding `2.6.dp` underline (`spring(0.76f, 440f)`), `0.8.dp` hairline,
 *   and right-aligned `全部书源 ⌄` / `<书源名> ⌄` live Liquid Glass [VitroGlassPopoverMenu]
 *   with §11 continuous 180° chevron rotation and §6.2 C¹ kinetic landing rebound;
 * - Accurate 4-state follow classification (`有新章节 / 追更中 / 已追平 / 未开始`) for both
 *   online comics (`+N 话`) and online light novels (`+N 章`), with Hero flight into unified Detail.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineComicUpdatesFullScreenPage(
    shelfBooks: List<BookEntry>,
    palette: AppPalette,
    flipHost: HomeSearchFlipHost,
    onBack: () -> Unit,
    onOpenBook: ((BookEntry, Rect?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val fallbackLaunchTracker = LocalBookLaunchTracker.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val canvasBg = palette.unifiedCanvasBackground
    val accent = if (isLight) palette.primary else palette.primarySoft
    val accentText = if (isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.20f)
    val dividerColor = palette.text.copy(alpha = if (isLight) 0.08f else 0.09f)

    val topInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val comicEnabled = flipHost.onlineComicEnabledState.value
    val novelEnabled = flipHost.onlineNovelEnabledState.value

    val collectedBooks = remember(shelfBooks, comicEnabled, novelEnabled) {
        shelfBooks.filter { book ->
            (comicEnabled && book.format == BookFormat.webComic && book.remoteComicMeta != null) ||
                (novelEnabled && book.format == BookFormat.webNovel && book.remoteNovelMeta != null)
        }.sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
    }

    val comicBooks = remember(collectedBooks) {
        collectedBooks.filter { it.format == BookFormat.webComic }
    }
    val novelBooks = remember(collectedBooks) {
        collectedBooks.filter { it.format == BookFormat.webNovel }
    }

    var records by remember { mutableStateOf(OnlineComicUpdateStore.peekCached() ?: emptyMap()) }
    val storeVersion by OnlineComicUpdateStore.recordsVersion.collectAsState()
    LaunchedEffect(context, storeVersion) {
        val loaded = OnlineComicUpdateStore.peekCached()
            ?: withContext(Dispatchers.IO) { OnlineComicUpdateStore.loadAll(context) }
        records = loaded
    }

    var isChecking by remember { mutableStateOf(false) }
    var checkedProgress by remember { mutableIntStateOf(0) }
    var checkedTotal by remember { mutableIntStateOf(0) }
    var selectedMediaTab by remember { mutableStateOf(UpdatesMediaTab.All) }
    var selectedSourceKey by remember { mutableStateOf<String?>(null) }
    var showSourceMenu by remember { mutableStateOf(false) }
    var activeNovelDetailLaunch by remember { mutableStateOf<ActiveOnlineComicLaunch?>(null) }

    fun syncBadgeCount(map: Map<String, OnlineComicUpdateRecord>) {
        flipHost.comicUpdatesCountState.intValue = collectedBooks.count { (map[it.id]?.newChapters ?: 0) > 0 }
    }

    fun runCheckTargets(targets: List<BookEntry>) {
        if (isChecking || targets.isEmpty()) return
        isChecking = true
        checkedProgress = 0
        checkedTotal = targets.size
        scope.launch {
            try {
                val finalRecords = OnlineComicUpdateStore.refreshCollectedUpdates(
                    context = context,
                    shelfBooks = targets,
                    comicEnabled = comicEnabled,
                    novelEnabled = novelEnabled,
                    onComicDetailsFetched = flipHost.onSyncLoadedComicDetails,
                    onNovelDetailsFetched = flipHost.onSyncLoadedNovelDetails,
                    onProgress = { checked, _, updatedMap ->
                        checkedProgress = checked
                        records = updatedMap
                        syncBadgeCount(updatedMap)
                    },
                )
                records = finalRecords
                syncBadgeCount(finalRecords)
            } finally {
                isChecking = false
            }
        }
    }

    LaunchedEffect(collectedBooks) {
        val loaded = withContext(Dispatchers.IO) { OnlineComicUpdateStore.loadAll(context) }
        records = loaded
        syncBadgeCount(loaded)
    }

    val mediaFilteredBooks = remember(collectedBooks, comicBooks, novelBooks, selectedMediaTab) {
        when (selectedMediaTab) {
            UpdatesMediaTab.All -> collectedBooks
            UpdatesMediaTab.Comic -> comicBooks
            UpdatesMediaTab.Novel -> novelBooks
        }
    }

    val availableSourcesForTab = remember(mediaFilteredBooks, records) {
        mediaFilteredBooks
            .groupBy { it.updatesCompositeSourceKey().orEmpty() }
            .entries
            .filter { it.key.isNotBlank() }
            .map { (srcKey, booksInSource) ->
                val rawName = booksInSource.firstNotNullOfOrNull {
                    it.updatesSourceDisplayName().takeIf { n -> n.isNotBlank() }
                } ?: srcKey
                UpdatesSourceOption(
                    sourceKey = srcKey,
                    label = rawName,
                    count = booksInSource.size,
                    updatedCount = booksInSource.count { (records[it.id]?.newChapters ?: 0) > 0 },
                )
            }
            .sortedWith(
                compareByDescending<UpdatesSourceOption> { it.updatedCount > 0 }
                    .thenByDescending { it.updatedCount }
                    .thenByDescending { it.count }
                    .thenBy { it.label },
            )
    }

    LaunchedEffect(selectedMediaTab, availableSourcesForTab) {
        if (selectedSourceKey != null && availableSourcesForTab.none { it.sourceKey == selectedSourceKey }) {
            selectedSourceKey = null
        }
    }

    val activeSourceOption = remember(availableSourcesForTab, selectedSourceKey) {
        if (selectedSourceKey == null) null else availableSourcesForTab.firstOrNull { it.sourceKey == selectedSourceKey }
    }

    val activeBooksForCheck = remember(mediaFilteredBooks, activeSourceOption) {
        if (activeSourceOption == null) {
            mediaFilteredBooks
        } else {
            mediaFilteredBooks.filter { it.updatesCompositeSourceKey() == activeSourceOption.sourceKey }
        }
    }

    val lastCheckedMillis = remember(records, activeBooksForCheck) {
        activeBooksForCheck.maxOfOrNull { records[it.id]?.checkedAtMillis ?: 0L } ?: 0L
    }
    val statusTrailText = remember(isChecking, lastCheckedMillis) {
        when {
            isChecking -> "正在检查更新…"
            lastCheckedMillis > 0L -> formatUpdateCheckedTime(lastCheckedMillis)
            else -> "点右上角检查"
        }
    }
    val checkProgressFraction by animateFloatAsState(
        targetValue = if (isChecking && checkedTotal > 0) {
            (checkedProgress.toFloat() / checkedTotal.toFloat()).coerceIn(0.04f, 1f)
        } else {
            0f
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "comicUpdateCheckProgress",
    )

    val pageBackdrop = rememberGlassBackdrop()
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val effectiveBackdrop = if (useRealtimeBackdrop) pageBackdrop else null
    val isolatedHeaderBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val updatesPopoverHost = rememberVitroPopoverHostState()

    val topSkylightBrush = remember(palette.primary, isLight) {
        val peakAlpha = if (isLight) 0.085f else 0.10f
        Brush.verticalGradient(
            0.00f to palette.primary.copy(alpha = peakAlpha),
            0.48f to palette.primary.copy(alpha = peakAlpha * 0.34f),
            1.00f to Color.Transparent,
        )
    }

    // Shared spring-gliding underline state for the fixed 3-tab media bar (UI_DESIGN_SPEC §6.4)
    val tabScrollState = rememberScrollState()
    val tabBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val indLeft = remember { Animatable(0f) }
    val indWidth = remember { Animatable(0f) }
    var indInitialized by remember { mutableStateOf(false) }
    val activeTabIdx = selectedMediaTab.ordinal

    LaunchedEffect(activeTabIdx, powerSave) {
        snapshotFlow { tabBounds[activeTabIdx] }.collectLatest { bounds ->
            if (bounds == null || bounds.second <= 0f) return@collectLatest
            val (tLeft, tW) = bounds
            val barW = (tW * 0.66f).coerceIn(28f, tW)
            val barLeft = tLeft + (tW - barW) * 0.5f
            if (!indInitialized || powerSave) {
                indLeft.snapTo(barLeft)
                indWidth.snapTo(barW)
                indInitialized = true
            } else {
                coroutineScope {
                    launch {
                        indLeft.animateTo(barLeft, spring(dampingRatio = 0.76f, stiffness = 440f))
                    }
                    launch {
                        indWidth.animateTo(barW, spring(dampingRatio = 0.76f, stiffness = 440f))
                    }
                }
            }
            val viewport = tabScrollState.viewportSize
            if (viewport > 0) {
                val centerTarget = (tLeft + tW * 0.5f - viewport * 0.5f)
                    .roundToInt()
                    .coerceIn(0, tabScrollState.maxValue)
                if (powerSave) {
                    tabScrollState.scrollTo(centerTarget)
                } else {
                    tabScrollState.animateScrollTo(centerTarget)
                }
            }
        }
    }

    // Source dropdown anchor state + §6.2 C¹-continuous kinetic landing rebound + §11 chevron rotation
    var sourceAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    var sourceAnchorVisibility by remember { mutableFloatStateOf(1f) }
    var sourceAnchorWasHidden by remember { mutableStateOf(false) }
    val sourceAnchorLanded = sourceAnchorVisibility >= 0.15f
    val sourceLandScale = remember { Animatable(1f) }
    val sourceLandOffsetX = remember { Animatable(0f) }
    val sourceLandOffsetY = remember { Animatable(0f) }

    LaunchedEffect(sourceAnchorLanded, powerSave) {
        if (sourceAnchorLanded) {
            if (sourceAnchorWasHidden && !powerSave) {
                coroutineScope {
                    launch {
                        sourceLandScale.snapTo(1f)
                        sourceLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                            initialVelocity = -1.35f,
                        )
                    }
                    launch {
                        sourceLandOffsetX.snapTo(0f)
                        sourceLandOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = 76f,
                        )
                    }
                    launch {
                        sourceLandOffsetY.snapTo(0f)
                        sourceLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -80f,
                        )
                    }
                }
            } else {
                sourceLandScale.snapTo(1f)
                sourceLandOffsetX.snapTo(0f)
                sourceLandOffsetY.snapTo(0f)
            }
            sourceAnchorWasHidden = false
        } else {
            sourceAnchorWasHidden = true
        }
    }

    val sourceChevronRotation by animateFloatAsState(
        targetValue = if (showSourceMenu) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "updatesSourceChevronRotation",
    )
    val sourceAnchorLabel = activeSourceOption?.label?.displayAppZh() ?: "全部书源"
    val sourceAnchorActive = activeSourceOption != null || showSourceMenu
    val sourceAnchorColor by animateColorAsState(
        targetValue = when {
            availableSourcesForTab.isEmpty() -> palette.muted.copy(alpha = 0.42f)
            sourceAnchorActive -> accentText
            else -> palette.muted
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "updatesSourceAnchorColor",
    )

    val sourceAnchorInlineContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 11.dp),
        ) {
            Text(
                text = sourceAnchorLabel,
                color = sourceAnchorColor,
                fontSize = 13.5.sp,
                fontWeight = if (sourceAnchorActive) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.widthIn(max = 112.dp),
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "切换书源",
                tint = sourceAnchorColor,
                modifier = Modifier
                    .size(17.dp)
                    .graphicsLayer { rotationZ = sourceChevronRotation },
            )
        }
    }

    val mediaTabCounts = remember(collectedBooks, comicBooks, novelBooks, records) {
        listOf(
            Triple(
                UpdatesMediaTab.All,
                collectedBooks.size,
                collectedBooks.count { (records[it.id]?.newChapters ?: 0) > 0 },
            ),
            Triple(
                UpdatesMediaTab.Comic,
                comicBooks.size,
                comicBooks.count { (records[it.id]?.newChapters ?: 0) > 0 },
            ),
            Triple(
                UpdatesMediaTab.Novel,
                novelBooks.size,
                novelBooks.count { (records[it.id]?.newChapters ?: 0) > 0 },
            ),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // Layer 0: Open-Canvas Content (recorded into pageBackdrop for live top glass refraction)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(pageBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            // Subtle skylight atmosphere matching ReadingNow & RecentReadingFullScreenPage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(topSkylightBrush),
            )

            if (collectedBooks.isEmpty()) {
                val emptyTitle = when {
                    comicEnabled && novelEnabled -> "暂无收藏的在线作品"
                    novelEnabled -> "暂无收藏的在线轻小说"
                    else -> "暂无收藏的在线漫画"
                }
                val emptySubtitle = when {
                    comicEnabled && novelEnabled -> "将在线漫画或轻小说加入书架后，可在此一键追更"
                    novelEnabled -> "将在线轻小说加入书架后，可在此一键追更"
                    else -> "将在线漫画加入书架后，可在此一键追更"
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = palette.muted.copy(alpha = 0.48f),
                        modifier = Modifier.size(38.dp),
                    )
                    Text(
                        text = emptyTitle,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = emptySubtitle,
                        color = palette.muted,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topInset + 10.dp + 44.dp + 12.dp),
                ) {
                    // ── Scheme 1 Open-Canvas Underline Bar: Fixed 3 Media Tabs + Right Source Dropdown (§6.4 + §6.2 + §11) ──
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                val padPx = 20.dp.toPx()
                                drawLine(
                                    color = dividerColor,
                                    start = Offset(padPx, size.height - 0.5.dp.toPx()),
                                    end = Offset((size.width - padPx).coerceAtLeast(padPx), size.height - 0.5.dp.toPx()),
                                    strokeWidth = 0.8.dp.toPx(),
                                )
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(tabScrollState)
                                    .drawBehind {
                                        if (indInitialized && indWidth.value > 1f) {
                                            val hPx = 2.6.dp.toPx()
                                            drawRoundRect(
                                                color = accent,
                                                topLeft = Offset(indLeft.value, size.height - hPx),
                                                size = Size(indWidth.value, hPx),
                                                cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                                            )
                                        }
                                    },
                            ) {
                                mediaTabCounts.forEachIndexed { idx, (tab, count, updatedCount) ->
                                    val isSel = idx == activeTabIdx
                                    val labelColor by animateColorAsState(
                                        targetValue = if (isSel) palette.text else palette.muted,
                                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                        label = "updatesMediaTabLabelColor",
                                    )
                                    val countColor by animateColorAsState(
                                        targetValue = when {
                                            isSel -> accentText
                                            updatedCount > 0 -> accentText.copy(alpha = 0.86f)
                                            else -> palette.muted.copy(alpha = 0.72f)
                                        },
                                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                        label = "updatesMediaTabCountColor",
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .onPlaced { coords ->
                                                tabBounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                                            }
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                if (idx != activeTabIdx) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedMediaTab = tab
                                                }
                                            }
                                            .padding(top = 4.dp, bottom = 11.dp),
                                    ) {
                                        Text(
                                            text = tab.label,
                                            color = labelColor,
                                            fontSize = 15.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        )
                                        Text(
                                            text = "$count",
                                            color = countColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            style = TextStyle(
                                                fontFeatureSettings = "tnum",
                                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            ),
                                        )
                                        if (updatedCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(accent),
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Right-aligned open-canvas source dropdown anchor (`全部书源 ⌄` / `<书源名> ⌄`)
                            Box(
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) sourceAnchorBounds = coords.boundsInRoot()
                                    }
                                    .graphicsLayer {
                                        alpha = sourceAnchorVisibility
                                        val s = sourceLandScale.value
                                        scaleX = s
                                        scaleY = s
                                        translationX = sourceLandOffsetX.value * density
                                        translationY = sourceLandOffsetY.value * density
                                    }
                                    .clickable(
                                        enabled = availableSourcesForTab.isNotEmpty(),
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showSourceMenu = true
                                    },
                            ) {
                                sourceAnchorInlineContent()
                            }
                        }
                    }

                    // ── Directional AnimatedContent List below Hairline (UI_DESIGN_SPEC §6.4 + §7 + §11) ──
                    AnimatedContent(
                        targetState = activeTabIdx to activeSourceOption?.sourceKey,
                        transitionSpec = {
                            if (powerSave) {
                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                            } else if (targetState.first != initialState.first) {
                                val dir = if (targetState.first > initialState.first) 1 else -1
                                (slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                    initialOffsetX = { w -> dir * (w / 7) },
                                ) + fadeIn(tween(200, easing = FastOutSlowInEasing)))
                                    .togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = tween(160, easing = FastOutSlowInEasing),
                                            targetOffsetX = { w -> -dir * (w / 7) },
                                        ) + fadeOut(tween(140)),
                                    )
                            } else {
                                fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(130, easing = FastOutSlowInEasing))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = "comicUpdatesSourceTabContent",
                    ) { (tabIndex, sourceKeyFilter) ->
                        val tabBooks = remember(collectedBooks, comicBooks, novelBooks, tabIndex) {
                            when (UpdatesMediaTab.entries.getOrElse(tabIndex) { UpdatesMediaTab.All }) {
                                UpdatesMediaTab.All -> collectedBooks
                                UpdatesMediaTab.Comic -> comicBooks
                                UpdatesMediaTab.Novel -> novelBooks
                            }
                        }
                        val filteredBooks = remember(tabBooks, sourceKeyFilter) {
                            if (sourceKeyFilter == null) {
                                tabBooks
                            } else {
                                tabBooks.filter { it.updatesCompositeSourceKey() == sourceKeyFilter }
                            }
                        }
                        val classified = remember(filteredBooks, records) {
                            filteredBooks.map { book ->
                                book to classifyComicFollowProgress(book, records[book.id])
                            }
                        }
                        val updatedItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.HasUpdates }
                                .sortedByDescending { it.second.newChapters }
                        }
                        val catchingUpItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.CatchingUp }
                        }
                        val caughtUpItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.CaughtUp }
                        }
                        val notStartedItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.NotStarted }
                        }
                        val showSourceInMeta = sourceKeyFilter == null
                        val listState = rememberLazyListState()
                        val overscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                        val topEdgeStrength by animateFloatAsState(
                            targetValue = if (listState.canScrollBackward && !powerSave) 1f else 0f,
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                            label = "updatesListTopEdgeStrength",
                        )

                        fun openUpdateRow(book: BookEntry, rect: Rect, bmp: Bitmap?, clearPendingDelta: Boolean) {
                            if (clearPendingDelta) {
                                records[book.id]?.let { rec ->
                                    OnlineComicUpdateStore.markBookSynced(
                                        context,
                                        book.id,
                                        rec.remoteChapterCount,
                                        rec.latestChapterTitle,
                                    )
                                    val next = records.toMutableMap().apply {
                                        put(
                                            book.id,
                                            rec.copy(
                                                newChapters = 0,
                                                syncedChapterCount = rec.remoteChapterCount,
                                            ),
                                        )
                                    }
                                    records = next
                                    syncBadgeCount(next)
                                }
                            }
                            if (book.format == BookFormat.webNovel && book.remoteNovelMeta != null) {
                                val meta = book.remoteNovelMeta
                                val novelSummary = OnlineNovelSummary(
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
                                val unifiedSummary = novelSummary.toUnifiedFeedSummary()
                                val cachedCover = bmp?.takeIf { !it.isRecycled }
                                    ?: LegadoSourceRepository.getInstance(context)
                                        .getCachedCoverBitmap(meta.sourceUrl, meta.coverUrl)
                                activeNovelDetailLaunch = ActiveOnlineComicLaunch(
                                    summary = unifiedSummary,
                                    originRect = rect,
                                    initialCoverBitmap = cachedCover,
                                    skipOpenHeroAnimation = false,
                                    sourceBookId = book.id,
                                    sourceSlotKind = HeroLandingSlotKind.Other,
                                    novelSummary = novelSummary,
                                )
                                return
                            }
                            val summary = book.toOnlineComicSummary() ?: return
                            flipHost.pendingOpenDetailSummaryState.value = summary
                            flipHost.pendingOpenDetailOriginRectState.value = rect
                            flipHost.pendingOpenDetailSourceBookIdState.value = book.id
                            flipHost.pendingOpenDetailInitialCoverState.value = bmp
                            flipHost.pendingOpenDetailInstantState.value = false
                            flipHost.pendingOpenDetailTokenState.intValue += 1
                        }

                        if (filteredBooks.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 32.dp),
                            ) {
                                Text(
                                    text = when (UpdatesMediaTab.entries.getOrElse(tabIndex) { UpdatesMediaTab.All }) {
                                        UpdatesMediaTab.Comic -> "暂无收藏的在线漫画"
                                        UpdatesMediaTab.Novel -> "暂无收藏的在线轻小说"
                                        UpdatesMediaTab.All -> "暂无追更作品"
                                    },
                                    color = palette.muted,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        } else {
                            var firstSectionClaimed = false
                            fun claimFirstSection(): Boolean {
                                if (!firstSectionClaimed) {
                                    firstSectionClaimed = true
                                    return true
                                }
                                return false
                            }

                            val hasUpdatedFirst = updatedItems.isNotEmpty() && claimFirstSection()
                            val hasCatchingUpFirst = catchingUpItems.isNotEmpty() && claimFirstSection()
                            val hasCaughtUpFirst = caughtUpItems.isNotEmpty() && claimFirstSection()
                            val hasNotStartedFirst = notStartedItems.isNotEmpty() && claimFirstSection()

                            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(
                                        top = 14.dp,
                                        bottom = navBottom + 28.dp,
                                        start = 20.dp,
                                        end = 20.dp,
                                    ),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .unifiedScrollEdgeBlurFade(
                                            enableTop = true,
                                            topFadeStart = 2.dp,
                                            topFadeEnd = 22.dp,
                                            enableBottom = false,
                                            bottomFadeSpan = ScrollEdgeTokens.SheetTop.bottomFadeSpan,
                                            bottomFadeInset = ScrollEdgeTokens.SheetTop.bottomFadeInset,
                                            maxBlur = ScrollEdgeTokens.SheetTop.maxBlur,
                                            enabled = !powerSave,
                                            topStrengthProvider = { topEdgeStrength },
                                            bottomStrengthProvider = { 0f },
                                            keepEffectMounted = !powerSave,
                                        )
                                        .then(overscrollMod),
                                ) {
                                    if (updatedItems.isNotEmpty()) {
                                        item(key = "hdr_updated") {
                                            ComicUpdatesSectionHeader(
                                                title = "有新章节",
                                                count = updatedItems.size,
                                                accentDot = accent,
                                                countColor = accentText,
                                                trailingStatus = if (hasUpdatedFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasUpdatedFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = palette,
                                                topPadding = 0.dp,
                                            )
                                        }
                                        itemsIndexed(updatedItems, key = { _, (book, _) -> "upd_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < updatedItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = palette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = true) },
                                            )
                                        }
                                    }

                                    if (catchingUpItems.isNotEmpty()) {
                                        item(key = "hdr_catching_up") {
                                            ComicUpdatesSectionHeader(
                                                title = "追更中",
                                                count = catchingUpItems.size,
                                                accentDot = null,
                                                countColor = accentText,
                                                trailingStatus = if (hasCatchingUpFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasCatchingUpFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = palette,
                                                topPadding = if (hasCatchingUpFirst) 0.dp else 18.dp,
                                            )
                                        }
                                        itemsIndexed(catchingUpItems, key = { _, (book, _) -> "ing_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < catchingUpItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = palette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                            )
                                        }
                                    }

                                    if (caughtUpItems.isNotEmpty()) {
                                        item(key = "hdr_caught_up") {
                                            ComicUpdatesSectionHeader(
                                                title = "已追平",
                                                count = caughtUpItems.size,
                                                accentDot = null,
                                                countColor = palette.muted,
                                                trailingStatus = if (hasCaughtUpFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasCaughtUpFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = palette,
                                                topPadding = if (hasCaughtUpFirst) 0.dp else 18.dp,
                                            )
                                        }
                                        itemsIndexed(caughtUpItems, key = { _, (book, _) -> "done_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < caughtUpItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = palette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                            )
                                        }
                                    }

                                    if (notStartedItems.isNotEmpty()) {
                                        item(key = "hdr_not_started") {
                                            ComicUpdatesSectionHeader(
                                                title = "未开始",
                                                count = notStartedItems.size,
                                                accentDot = null,
                                                countColor = palette.muted,
                                                trailingStatus = if (hasNotStartedFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasNotStartedFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = palette,
                                                topPadding = if (hasNotStartedFirst) 0.dp else 18.dp,
                                            )
                                        }
                                        itemsIndexed(notStartedItems, key = { _, (book, _) -> "new_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < notStartedItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = palette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Layer 1: Unified Status Bar Soft Edge Veil (1:1 RecentReadingFullScreenPage)
        StatusBarEdgeVeil(
            topInset = topInset,
            palette = palette,
            extraFadeDp = 36.dp,
            surfaceColor = if (isLight) Color.Black else canvasBg,
            peakAlphaOverride = if (isLight) 0.22f else 0.38f,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Layer 2: Floating Pure Liquid Glass Top Bar (`[ ← 追更更新 ]` + `[ ↻ 检查 ]`)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp)
                .height(44.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxHeight()
                    .drawBehind {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = isolatedHeaderBackdrop,
                        disableVitroBackdrop = isolatedHeaderBackdrop == null,
                        verticalOnly = false,
                        maxPullDp = 20.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = 1.06f,
                        showFingerHighlight = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    )
                    .padding(start = 12.dp, end = 15.5.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.text,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "追更更新",
                    color = palette.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .drawBehind {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = isolatedHeaderBackdrop,
                        disableVitroBackdrop = isolatedHeaderBackdrop == null,
                        verticalOnly = false,
                        maxPullDp = 20.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = 1.06f,
                        showFingerHighlight = true,
                        onClick = {
                            if (!isChecking && activeBooksForCheck.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                runCheckTargets(activeBooksForCheck)
                            }
                        },
                    )
                    .padding(horizontal = 14.dp),
            ) {
                AnimatedContent(
                    targetState = isChecking,
                    transitionSpec = {
                        fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(130, easing = FastOutSlowInEasing))
                    },
                    label = "updatesCheckActionContent",
                ) { checking ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (checking) {
                            CircularProgressIndicator(
                                color = accentText,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (checkedTotal > 0) "$checkedProgress/$checkedTotal" else "检查中",
                                color = accentText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(
                                    fontFeatureSettings = "tnum",
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                                maxLines = 1,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "检查更新",
                                tint = if (activeBooksForCheck.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = "检查",
                                color = if (activeBooksForCheck.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Layer 3: Sibling-isolated live Liquid Glass source dropdown popover (UI_DESIGN_SPEC §6.5 & §6.6)
        val sourceMenuItems = remember(availableSourcesForTab, mediaFilteredBooks.size, activeSourceOption, accentText) {
            if (availableSourcesForTab.isEmpty()) {
                emptyList()
            } else {
                buildList {
                    add(
                        VitroGlassPopoverItem(
                            label = "全部书源 (${mediaFilteredBooks.size})",
                            selected = activeSourceOption == null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSourceKey = null
                            },
                        ),
                    )
                    availableSourcesForTab.forEach { opt ->
                        val hasNew = opt.updatedCount > 0
                        val displayName = if (readingStyle.convertAppTraditionalToSimplified) {
                            com.squartor.reader.data.TraditionalSimplifiedConverter.toSimplified(opt.label)
                        } else {
                            opt.label
                        }
                        add(
                            VitroGlassPopoverItem(
                                label = if (hasNew) "• $displayName (${opt.count})" else "$displayName (${opt.count})",
                                selected = activeSourceOption?.sourceKey == opt.sourceKey,
                                tint = if (hasNew) accentText else Color.Unspecified,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedSourceKey = opt.sourceKey
                                },
                            ),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                },
        ) {
            CompositionLocalProvider(LocalVitroPopoverHost provides updatesPopoverHost) {
                VitroGlassPopoverMenu(
                    visible = showSourceMenu && sourceMenuItems.isNotEmpty(),
                    anchorBoundsInRoot = sourceAnchorBounds,
                    items = sourceMenuItems,
                    palette = palette,
                    onDismiss = { showSourceMenu = false },
                    backdrop = isolatedHeaderBackdrop,
                    width = 218.dp,
                    anchorCornerDp = 14.dp,
                    anchorContent = sourceAnchorInlineContent,
                    placement = VitroPopoverPlacement.AdjacentVertical,
                    anchorGapDp = 6.dp,
                    bottomClearanceDp = navBottom + 20.dp,
                    onOrbVisibilityChanged = { sourceAnchorVisibility = it },
                )
            }
            VitroPopoverOverlayHost(
                hostState = updatesPopoverHost,
                fallbackBackdrop = isolatedHeaderBackdrop,
            )
        }
    }

    // Unified Detail Page host for Online Light Novel rows opened from Updates (publishes into MainOnlineComicDetailSlot z=65f)
    val comicRepoForDetail = remember(context) { VeneraSourceRepository.getInstance(context) }
    val novelRepoForDetail = remember(context) { LegadoSourceRepository.getInstance(context) }
    OnlineComicDetailFullScreenHost(
        launch = activeNovelDetailLaunch,
        isReaderOpen = flipHost.isReaderOpenState.value,
        flipHost = flipHost,
        repo = comicRepoForDetail,
        novelRepo = novelRepoForDetail,
        palette = palette,
        libraryBooks = shelfBooks,
        pendingChapterIndexByBookId = flipHost.pendingChapterIndexByBookIdState.value,
        availableShelves = flipHost.availableShelvesState.value,
        onHeroSlotStateChanged = { key, _ ->
            flipHost.detailHeroBookIdState.value = if (key != null) activeNovelDetailLaunch?.sourceBookId else null
        },
        onOpenChapterInReader = { details, chIdx, detailCoverRect ->
            val handler = flipHost.onUpsertAndOpenComic
            if (handler != null) {
                val entry = handler(details, chIdx, true)
                flipHost.detailHeroBookIdState.value = null
                if (onOpenBook != null) {
                    onOpenBook(entry, detailCoverRect)
                } else {
                    fallbackLaunchTracker?.invoke(entry, detailCoverRect, HeroLandingSlotKind.Other)
                }
            }
        },
        onOpenNovelChapterInReader = { novelDetails, chIdx, detailCoverRect ->
            val handler = flipHost.onUpsertAndOpenNovel
            if (handler != null) {
                val entry = handler(novelDetails, chIdx)
                flipHost.detailHeroBookIdState.value = null
                if (onOpenBook != null) {
                    onOpenBook(entry, detailCoverRect)
                } else {
                    fallbackLaunchTracker?.invoke(entry, detailCoverRect, HeroLandingSlotKind.Other)
                }
            }
        },
        onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
            flipHost.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
        },
        onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
            flipHost.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
        },
        onCreateShelf = { name ->
            flipHost.onCreateShelf?.invoke(name)
        },
        onSearchByTag = { sourceKey, namespace, tag ->
            val isNovelTag = namespace == "__light_novel__"
            activeNovelDetailLaunch = null
            onBack()
            flipHost.triggerTagSearch(
                tag = tag,
                sourceKey = sourceKey,
                namespace = if (isNovelTag) "" else namespace,
                isLightNovel = isNovelTag,
            )
        },
        onDismissFinished = {
            activeNovelDetailLaunch = null
            flipHost.detailHeroBookIdState.value = null
            flipHost.detailHeroBackdropDepthState.floatValue = 0f
        },
    )
}

@Composable
private fun ComicUpdatesSectionHeader(
    title: String,
    count: Int,
    accentDot: Color?,
    countColor: Color,
    trailingStatus: String?,
    trailingStatusColor: Color,
    showCheckingBar: Boolean,
    checkingProgress: Float,
    palette: AppPalette,
    topPadding: androidx.compose.ui.unit.Dp,
) {
    val isLight = palette.isLight
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (accentDot != null) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(accentDot),
                    )
                }
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                Text(
                    text = "$count 本",
                    color = countColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                )
            }
            if (!trailingStatus.isNullOrBlank()) {
                Text(
                    text = trailingStatus,
                    color = trailingStatusColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }

        AnimatedVisibility(
            visible = showCheckingBar,
            enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
            exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            modifier = Modifier.clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(palette.text.copy(alpha = if (isLight) 0.08f else 0.11f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(checkingProgress.coerceIn(0.04f, 1f))
                        .clip(CircleShape)
                        .background(if (isLight) palette.primary else palette.primarySoft),
                )
            }
        }
    }
}

@Composable
private fun ComicUpdateListRow(
    book: BookEntry,
    record: OnlineComicUpdateRecord?,
    follow: ComicFollowProgress,
    showSourceInMeta: Boolean,
    showDivider: Boolean,
    dividerColor: Color,
    palette: AppPalette,
    accentText: Color,
    powerSave: Boolean,
    onOpen: (Rect, Bitmap?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val coverCorner = 8.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val rimColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.085f)
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current(book.id)

    val coverRectRef = remember(book.id) { arrayOf(Rect.Zero) }
    val coverTick = CoverAssetCache.observeBookVersion(book.id)
    val thumb = remember(book.id, book.coverPath, coverTick) {
        CoverAssetCache.getThumb(book.id)
    }
    val rawBmp = remember(book.id, book.coverPath, coverTick) {
        CoverAssetCache.getRawCoverBitmap(book.id)
    }
    val rawImageBmp = remember(rawBmp) {
        rawBmp?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val glowColor = remember(book.id, book.coverPath, coverTick, palette.primary) {
        CoverAssetCache.getAmbientColor(book, palette.primary)
    }
    val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
    val glowColorFilter = remember(glowColor) { ColorFilter.tint(glowColor) }
    val glowPeakAlpha = if (isLight) 0.14f else 0.25f

    val isNovel = book.format == BookFormat.webNovel || (book.remoteNovelMeta != null && book.remoteComicMeta == null)
    val unit = if (isNovel) "章" else "话"
    val delta = follow.newChapters
    val sourceName = book.updatesSourceDisplayName().displayAppZh()
    val latestLabel = (record?.latestChapterTitle?.takeIf { it.isNotBlank() }
        ?: book.chapters.lastOrNull()?.title.orEmpty()).displayAppZh()
    val currentChapterTitle = book.chapters
        .getOrNull(book.currentChapterIndex.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0)))
        ?.title
        ?.takeIf { it.isNotBlank() }
        ?.displayAppZh()
        ?: if (follow.readChapterNumber > 0) "第 ${follow.readChapterNumber} $unit" else ""

    val statusSubtitle = when (follow.bucket) {
        ComicFollowBucket.HasUpdates -> {
            if (latestLabel.isNotBlank()) "更新至 $latestLabel" else "新增 $delta $unit"
        }
        ComicFollowBucket.CatchingUp -> {
            val readPart = if (currentChapterTitle.isNotBlank()) "读至 $currentChapterTitle" else "阅读中"
            if (follow.remainingChapters > 0) "$readPart · 余 ${follow.remainingChapters} $unit" else readPart
        }
        ComicFollowBucket.CaughtUp -> {
            if (latestLabel.isNotBlank()) "已追平 · 最新 $latestLabel" else "已读至最新$unit"
        }
        ComicFollowBucket.NotStarted -> {
            if (latestLabel.isNotBlank()) "最新 · $latestLabel" else "暂未开始阅读"
        }
    }

    val metaLine = remember(sourceName, showSourceInMeta, follow, currentChapterTitle, latestLabel, unit) {
        buildList {
            if (showSourceInMeta && sourceName.isNotBlank()) add(sourceName)
            when (follow.bucket) {
                ComicFollowBucket.HasUpdates -> {
                    if (follow.hasReadActivity && currentChapterTitle.isNotBlank()) {
                        add("读至 $currentChapterTitle")
                    } else if (!follow.hasReadActivity) {
                        add("未开始")
                    }
                }
                ComicFollowBucket.CatchingUp -> {
                    if (latestLabel.isNotBlank()) add("最新 $latestLabel")
                }
                ComicFollowBucket.NotStarted -> add("未开始")
                ComicFollowBucket.CaughtUp -> Unit
            }
            if (follow.totalChapters > 0) add("共 ${follow.totalChapters} $unit")
        }.joinToString(" · ")
    }

    val rowInteraction = remember(book.id) { MutableInteractionSource() }
    val coverPressScaleAnim = remember(book.id) { Animatable(1f) }
    LaunchedEffect(rowInteraction) {
        var pressCount = 0
        rowInteraction.interactions.collect { interaction ->
            val wasPressed = pressCount > 0
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> pressCount++
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    coverPressScaleAnim.animateTo(
                        targetValue = if (nowPressed) 0.968f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 1:1 OnlineComicListRow / RecentReadingListRow: ZERO card box, ZERO gray press rectangle!
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = rowInteraction,
                    indication = null,
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpen(coverRectRef[0], rawBmp)
                }
                .padding(vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 78.dp)
                    .graphicsLayer {
                        val s = coverPressScaleAnim.value
                        scaleX = s
                        scaleY = s
                    }
                    .drawBehind {
                        val gAlpha = heroSlotAlpha.coerceIn(0f, 1f)
                        if (!powerSave && gAlpha > 0.002f) {
                            val glowRadius = size.height * 0.66f
                            val glowCenter = Offset(size.width * 0.50f, size.height * 0.52f)
                            val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                            drawImage(
                                image = glowBitmap,
                                dstOffset = IntOffset(
                                    (glowCenter.x - glowRadius).roundToInt(),
                                    (glowCenter.y - glowRadius).roundToInt(),
                                ),
                                dstSize = IntSize(diameterPx, diameterPx),
                                alpha = (glowPeakAlpha * gAlpha).coerceIn(0f, 1f),
                                colorFilter = glowColorFilter,
                            )
                            drawShelfLeadCoverRestingShadow(
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                cornerRadiusPx = coverCorner.toPx(),
                                isCompactList = true,
                                isLight = isLight,
                                alpha = gAlpha,
                            )
                        }
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) coverRectRef[0] = coords.boundsInRoot()
                        }
                        .graphicsLayer { alpha = heroSlotAlpha }
                        .clip(coverShape)
                        .background(placeholderBg)
                        .border(0.6.dp, rimColor, coverShape),
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = book.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (rawImageBmp != null) {
                        Image(
                            bitmap = rawImageBmp,
                            contentDescription = book.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (isNovel) {
                        OnlineTypographicPlaceholderCover(
                            title = book.title.ifBlank { "未命名轻小说" }.displayAppZh(),
                            palette = palette,
                            author = book.author.displayAppZh(),
                            fontSize = 9.5.sp,
                            lineHeight = 12.5.sp,
                            maxLines = 3,
                            contentPadding = 5.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = palette.muted.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = book.title.ifBlank { if (isNovel) "未命名轻小说" else "未命名漫画" }.displayAppZh(),
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                if (statusSubtitle.isNotBlank()) {
                    Text(
                        text = statusSubtitle,
                        color = when (follow.bucket) {
                            ComicFollowBucket.HasUpdates -> accentText
                            ComicFollowBucket.CatchingUp -> palette.text.copy(alpha = if (isLight) 0.78f else 0.82f)
                            else -> palette.text.copy(alpha = if (isLight) 0.64f else 0.68f)
                        },
                        fontSize = 12.5.sp,
                        fontWeight = if (follow.bucket == ComicFollowBucket.HasUpdates) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        color = palette.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            if (delta > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(26.dp)
                        .clip(CircleShape)
                        .background(accentText.copy(alpha = if (isDark) 0.20f else 0.12f))
                        .padding(horizontal = 11.dp),
                ) {
                    Text(
                        text = "+$delta $unit",
                        color = accentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = palette.muted.copy(alpha = if (isLight) 0.45f else 0.36f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 72.dp)
                    .height(0.6.dp)
                    .background(dividerColor),
            )
        }
    }
}

private fun formatUpdateCheckedTime(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
    val diffMin = diffMs / 60_000L
    val diffHr = diffMs / 3_600_000L
    return when {
        diffMin < 1L -> "刚刚检查"
        diffMin < 60L -> "${diffMin} 分钟前检查"
        diffHr < 24L -> "${diffHr} 小时前检查"
        else -> {
            val date = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            val today = LocalDate.now()
            if (date == today.minusDays(1)) {
                "昨天检查"
            } else {
                "${date.format(DateTimeFormatter.ofPattern("M/d"))} 检查"
            }
        }
    }
}
