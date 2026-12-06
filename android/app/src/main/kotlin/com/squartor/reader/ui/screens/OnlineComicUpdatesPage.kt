package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal data class OnlineComicUpdateRecord(
    val bookId: String,
    val newChapters: Int,
    val remoteChapterCount: Int,
    val latestChapterTitle: String,
    val checkedAtMillis: Long,
)

internal object OnlineComicUpdateStore {
    private const val PREFS_NAME = "squartor_comic_updates_v1"

    fun loadAll(context: Context): Map<String, OnlineComicUpdateRecord> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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
                )
            }
        }
        return out
    }

    fun saveRecord(context: Context, rec: OnlineComicUpdateRecord) {
        val obj = JSONObject().apply {
            put("newChapters", rec.newChapters)
            put("remoteCount", rec.remoteChapterCount)
            put("latestTitle", rec.latestChapterTitle)
            put("checkedAt", rec.checkedAtMillis)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(rec.bookId, obj.toString())
            .apply()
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
            ),
        )
    }

    fun countPendingUpdates(context: Context, shelfBooks: List<BookEntry>): Int {
        val records = loadAll(context)
        return shelfBooks.count { book ->
            book.format == BookFormat.webComic && (records[book.id]?.newChapters ?: 0) > 0
        }
    }
}

/**
 * Full-screen pure-canvas「追更更新」page (1:1 visual parity with RecentReadingFullScreenPage):
 * Displays collected online comics with pending chapter updates at the top, followed by up-to-date
 * collected comics below, with one-tap check-all & direct launch into OnlineComicDetailPage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineComicUpdatesFullScreenPage(
    shelfBooks: List<BookEntry>,
    palette: AppPalette,
    flipHost: HomeSearchFlipHost,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val isDark = !palette.isLight
    val canvasBg = palette.unifiedCanvasBackground

    val topInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val collectedComics = remember(shelfBooks) {
        shelfBooks.filter { it.format == BookFormat.webComic && it.remoteComicMeta != null }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
    }

    var records by remember { mutableStateOf(OnlineComicUpdateStore.loadAll(context)) }
    var isChecking by remember { mutableStateOf(false) }
    var checkedProgress by remember { mutableIntStateOf(0) }
    var checkedTotal by remember { mutableIntStateOf(0) }

    fun syncBadgeCount(map: Map<String, OnlineComicUpdateRecord>) {
        flipHost.comicUpdatesCountState.intValue = collectedComics.count { (map[it.id]?.newChapters ?: 0) > 0 }
    }

    fun runCheckAll() {
        if (isChecking || collectedComics.isEmpty()) return
        isChecking = true
        checkedProgress = 0
        checkedTotal = collectedComics.size
        scope.launch {
            val repo = VeneraSourceRepository.getInstance(context)
            val nextMap = records.toMutableMap()
            try {
                for (book in collectedComics) {
                    val meta = book.remoteComicMeta ?: continue
                    val details = withContext(Dispatchers.IO) {
                        withTimeoutOrNull(10_000L) {
                            runCatching { repo.loadComicDetails(meta.sourceKey, meta.comicId) }.getOrNull()
                        }
                    }
                    if (details != null && details.chapters.isNotEmpty()) {
                        val remoteCount = details.chapters.size
                        val localCount = book.chapters.size
                        val delta = (remoteCount - localCount).coerceAtLeast(0)
                        val latestTitle = details.chapters.lastOrNull()?.title.orEmpty()
                        val rec = OnlineComicUpdateRecord(
                            bookId = book.id,
                            newChapters = delta,
                            remoteChapterCount = remoteCount,
                            latestChapterTitle = latestTitle,
                            checkedAtMillis = System.currentTimeMillis(),
                        )
                        OnlineComicUpdateStore.saveRecord(context, rec)
                        nextMap[book.id] = rec
                        records = nextMap.toMap()
                        syncBadgeCount(nextMap)
                    }
                    checkedProgress += 1
                }
            } finally {
                isChecking = false
            }
        }
    }

    LaunchedEffect(collectedComics) {
        val loaded = OnlineComicUpdateStore.loadAll(context)
        records = loaded
        syncBadgeCount(loaded)
    }

    val updatedList = remember(collectedComics, records) {
        collectedComics.filter { (records[it.id]?.newChapters ?: 0) > 0 }
            .sortedByDescending { records[it.id]?.newChapters ?: 0 }
    }
    val upToDateList = remember(collectedComics, records) {
        collectedComics.filter { (records[it.id]?.newChapters ?: 0) <= 0 }
    }

    val backdrop = rememberGlassBackdrop()
    val useBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val topOrbTint = if (palette.isLight) Color.White.copy(alpha = 0.62f) else Color(0xFF1A1420).copy(alpha = 0.56f)
    val topOrbInk = if (palette.isLight) Color(0xFF1D1721) else Color.White
    val cardBg = if (isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.035f)
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Scrollable Open-Canvas Content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useBackdrop) Modifier.glassBackdrop(backdrop) else Modifier)
                .background(canvasBg),
        ) {
            if (collectedComics.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = palette.muted.copy(alpha = 0.6f),
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "暂无收藏的在线漫画",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "将在线漫画加入书架后，可在此一键追更",
                        color = palette.muted,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        top = topInset + 10.dp + 44.dp + 16.dp,
                        bottom = navBottom + 28.dp,
                        start = 20.dp,
                        end = 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (isChecking) {
                        item(key = "checking_banner") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.primary.copy(alpha = if (isDark) 0.16f else 0.10f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = palette.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "正在检查追更进度 ($checkedProgress / $checkedTotal)…",
                                    color = palette.text,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (updatedList.isNotEmpty()) {
                        item(key = "hdr_updated") {
                            Text(
                                text = "有新章节（${updatedList.size}）",
                                color = palette.primary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                        }
                        items(updatedList, key = { "upd_${it.id}" }) { book ->
                            ComicUpdateRowCard(
                                book = book,
                                record = records[book.id],
                                palette = palette,
                                isDark = isDark,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onOpen = { rect, bmp ->
                                    val summary = book.toOnlineComicSummary() ?: return@ComicUpdateRowCard
                                    records[book.id]?.let { rec ->
                                        OnlineComicUpdateStore.markBookSynced(
                                            context,
                                            book.id,
                                            rec.remoteChapterCount,
                                            rec.latestChapterTitle,
                                        )
                                        val next = records.toMutableMap().apply {
                                            put(book.id, rec.copy(newChapters = 0))
                                        }
                                        records = next
                                        syncBadgeCount(next)
                                    }
                                    flipHost.pendingOpenDetailSummaryState.value = summary
                                    flipHost.pendingOpenDetailOriginRectState.value = rect
                                    flipHost.pendingOpenDetailSourceBookIdState.value = book.id
                                    flipHost.pendingOpenDetailInitialCoverState.value = bmp
                                    flipHost.pendingOpenDetailInstantState.value = false
                                    flipHost.pendingOpenDetailTokenState.intValue += 1
                                },
                            )
                        }
                    } else if (!isChecking) {
                        item(key = "all_up_to_date") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cardBg)
                                    .border(0.6.dp, cardBorder, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircleOutline,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "当前收藏漫画暂无未读更新，点右上角可立即检查",
                                    color = palette.muted,
                                    fontSize = 12.5.sp,
                                )
                            }
                        }
                    }

                    if (upToDateList.isNotEmpty()) {
                        item(key = "hdr_uptodate") {
                            Text(
                                text = "已追平（${upToDateList.size}）",
                                color = palette.muted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        items(upToDateList, key = { "cur_${it.id}" }) { book ->
                            ComicUpdateRowCard(
                                book = book,
                                record = records[book.id],
                                palette = palette,
                                isDark = isDark,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onOpen = { rect, bmp ->
                                    val summary = book.toOnlineComicSummary() ?: return@ComicUpdateRowCard
                                    flipHost.pendingOpenDetailSummaryState.value = summary
                                    flipHost.pendingOpenDetailOriginRectState.value = rect
                                    flipHost.pendingOpenDetailSourceBookIdState.value = book.id
                                    flipHost.pendingOpenDetailInitialCoverState.value = bmp
                                    flipHost.pendingOpenDetailInstantState.value = false
                                    flipHost.pendingOpenDetailTokenState.intValue += 1
                                },
                            )
                        }
                    }
                }
            }
        }

        // Layer 2: Floating Real Liquid Glass Top Bar (`[ ← 追更更新 ]` + `[ ↻ 检查 ]`)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(44.dp)
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = if (useBackdrop) backdrop else null,
                        disableVitroBackdrop = !useBackdrop,
                        tintOverride = topOrbTint,
                        showFloatingCapsuleChrome = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    )
                    .padding(start = 12.dp, end = 16.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = topOrbInk,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "追更更新",
                    color = topOrbInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(44.dp)
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = if (useBackdrop) backdrop else null,
                        disableVitroBackdrop = !useBackdrop,
                        tintOverride = topOrbTint,
                        showFloatingCapsuleChrome = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            runCheckAll()
                        },
                    )
                    .padding(horizontal = 14.dp),
            ) {
                AnimatedVisibility(visible = isChecking, enter = fadeIn(), exit = fadeOut()) {
                    CircularProgressIndicator(
                        color = palette.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(14.dp),
                    )
                }
                if (!isChecking) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "检查更新",
                        tint = topOrbInk,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = if (isChecking) "检查中" else "检查更新",
                    color = topOrbInk,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}

@Composable
private fun ComicUpdateRowCard(
    book: BookEntry,
    record: OnlineComicUpdateRecord?,
    palette: AppPalette,
    isDark: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onOpen: (Rect, Bitmap?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var coverRect by remember(book.id) { mutableStateOf(Rect.Zero) }
    val thumb = remember(book.id, book.coverPath, CoverAssetCache.versionTick) {
        CoverAssetCache.getThumb(book.id)
    }
    val rawBmp = remember(book.id, book.coverPath, CoverAssetCache.versionTick) {
        CoverAssetCache.getRawCoverBitmap(book.id)
    }
    val delta = record?.newChapters ?: 0
    val sourceName = book.remoteComicMeta?.sourceName.orEmpty()
    val latestLabel = record?.latestChapterTitle?.takeIf { it.isNotBlank() }
        ?: book.chapters.lastOrNull()?.title.orEmpty()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.6.dp, cardBorder, RoundedCornerShape(16.dp))
            .glassPressable(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpen(coverRect, rawBmp)
                },
                shape = RoundedCornerShape(16.dp),
                tier = GlassPressTier.Row,
                isDarkSurface = isDark,
            )
            .padding(10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 52.dp, height = 72.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) coverRect = coords.boundsInRoot()
                }
                .clip(RoundedCornerShape(10.dp))
                .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (rawBmp != null && !rawBmp.isRecycled) {
                Image(
                    bitmap = rawBmp.asImageBitmap(),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = book.title.displayAppZh(),
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (latestLabel.isNotBlank()) {
                Text(
                    text = "最新：${latestLabel.displayAppZh()}",
                    color = palette.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (sourceName.isNotBlank()) {
                Text(
                    text = "${sourceName.displayAppZh()} · 共 ${record?.remoteChapterCount?.takeIf { it > 0 } ?: book.chapters.size} 话",
                    color = palette.muted.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
        if (delta > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = if (isDark) 0.24f else 0.14f))
                    .border(0.8.dp, palette.primary.copy(alpha = 0.50f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "+$delta 话",
                    color = if (isDark) palette.primarySoft else palette.primary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
