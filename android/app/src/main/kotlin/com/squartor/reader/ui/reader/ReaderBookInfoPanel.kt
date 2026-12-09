package com.squartor.reader.ui.reader

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun formatDurationHuman(seconds: Long): String {
    if (seconds <= 0L) return "0 分钟"
    if (seconds < 60L) return "< 1 分钟"
    val totalMin = (seconds / 60L).toInt()
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h <= 0 -> "$m 分钟"
        m == 0 -> "$h 小时"
        else -> "${h}h ${m}m"
    }
}

private fun formatRemainingMinutes(minutes: Int): String {
    if (minutes <= 1) return "约 1 分钟"
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h <= 0 -> "约 $m 分钟"
        m == 0 -> "约 $h 小时"
        else -> "约 $h 小时 $m 分"
    }
}

private fun formatChineseCharCount(count: Int): String {
    if (count <= 0) return "—"
    return if (count >= 10_000) {
        String.format(Locale.US, "%.1f 万", count / 10_000.0)
    } else {
        "$count"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderBookInfoSheet(
    book: BookEntry,
    extendedMeta: BookExtendedMeta?,
    totalReadSeconds: Long,
    currentChapterIndex: Int,
    currentPage: Int,
    totalPages: Int,
    chapterProgressFraction: Float,
    palette: AppPalette,
    readerPalette: ReaderPalette,
    style: ReadingStyle,
    backdrop: GlassBackdrop?,
    onRatingChange: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSeries: (() -> Unit)?,
    onEditBookInfo: (() -> Unit)?,
    onOpenComicDetail: ((coverRect: androidx.compose.ui.geometry.Rect, cardRect: androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    hideCoverForDetailTransition: Boolean = false,
    onRestartReading: (() -> Unit)? = null,
    onShareExcerpt: (() -> Unit)?,
    pullOffsetYProvider: (() -> Float)? = null,
    onPullDownDelta: ((Float) -> Unit)? = null,
    onPullDownRelease: ((velocityY: Float) -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = remember(palette, readerPalette, style.readerOverlayOpacity) {
        ReaderGlassColors.from(palette, readerPalette, style.readerOverlayOpacity)
    }
    val selectedAccent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    }
    val sheetShape = RoundedCornerShape(28.dp)
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val coverTick = CoverAssetCache.versionTick

    LaunchedEffect(book.id, book.coverPath) {
        if (!book.coverPath.isNullOrBlank()) {
            CoverAssetCache.ensureLoaded(book)
        }
    }
    val coverThumb = remember(book.id, coverTick) { CoverAssetCache.getThumb(book.id) }
    val coverAspect = remember(book.id, coverThumb) {
        CoverAssetCache.resolveCoverAspect(book, coverThumb).coerceIn(0.56f, 0.86f)
    }
    val coverGlowColor = remember(book.id, coverTick, palette.primary) {
        CoverAssetCache.getExtractedCoverColor(book) ?: palette.primary
    }

    var fileSizeBytes by remember(book.sourcePath, book.fileSizeBytes) {
        mutableStateOf(book.fileSizeBytes.takeIf { it > 0L })
    }
    LaunchedEffect(book.sourcePath, book.fileSizeBytes) {
        if (book.fileSizeBytes > 0L) {
            fileSizeBytes = book.fileSizeBytes
        } else {
            fileSizeBytes = withContext(Dispatchers.IO) {
                val clean = book.sourcePath
                    .removePrefix("file://")
                    .removePrefix("sq-epub://")
                    .substringBefore('#')
                    .substringBefore("?entry=")
                    .trim()
                File(clean).takeIf { it.exists() && it.isFile }?.length()
            }
        }
    }

    // Continuous cover collapse progress [0f..1f] as user scrolls down
    val collapseRangePx = with(density) { 190.dp.toPx() }.coerceAtLeast(1f)
    val collapseT by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
            }
        }
    }

    // Resolve metadata fields cleanly (extendedMeta takes precedence over cached BookEntry fields)
    val synopsis = extendedMeta?.synopsis?.takeIf { it.isNotBlank() } ?: book.synopsis?.takeIf { it.isNotBlank() }
    val publisher = extendedMeta?.publisher?.takeIf { it.isNotBlank() } ?: book.publisher?.takeIf { it.isNotBlank() }
    val publishDate = extendedMeta?.publishDate?.takeIf { it.isNotBlank() } ?: book.publishDate?.takeIf { it.isNotBlank() }
    val language = extendedMeta?.language?.takeIf { it.isNotBlank() } ?: book.language?.takeIf { it.isNotBlank() }
    val tags = extendedMeta?.tags?.takeIf { it.isNotEmpty() } ?: book.tags
    // When extendedMeta has completed its HTML text scan, trust its count even when 0
    // (pure-image manga EPUBs legitimately have 0 text chars).
    val totalChars = if (extendedMeta != null) {
        extendedMeta.totalCharCount.coerceAtLeast(0)
    } else {
        book.wordCount?.takeIf { it > 0 }
            ?: book.chapters.sumOf { (it.wordCount ?: 0).coerceAtLeast(0) }
    }
    val pureChars = if (extendedMeta != null) {
        extendedMeta.pureTextCharCount.coerceAtLeast(0)
    } else {
        book.pureTextCharCount?.takeIf { it > 0 } ?: totalChars
    }
    val isWebNovelBook = book.format == com.squartor.reader.model.BookFormat.webNovel ||
        book.remoteNovelMeta != null
    val isImageDominantBook = isImageDominantBookForInfoPanel(
        format = book.format,
        hasRemoteNovelMeta = book.remoteNovelMeta != null,
        hasExtendedMeta = extendedMeta != null,
        totalChars = totalChars,
        chapterCount = book.chapters.size,
    )

    val overallProgress = book.progress.toFloat().coerceIn(0f, 1f)
    val canEstimateSpeed = !isImageDominantBook && totalReadSeconds >= 60L && pureChars > 0
    val charsPerMinute = if (canEstimateSpeed) {
        val estimatedCharsRead = (pureChars.toDouble() * overallProgress.coerceAtLeast(0.01f)).coerceAtLeast(150.0)
        (estimatedCharsRead / (totalReadSeconds / 60.0)).roundToInt().coerceIn(120, 1600)
    } else {
        null
    }
    val currentChapter = book.chapters.getOrNull(currentChapterIndex)
    val currentChapterChars = (currentChapter?.wordCount ?: 0).takeIf { it > 0 }
        ?: if (book.chapters.isNotEmpty() && pureChars > 0) pureChars / book.chapters.size else 0
    val remainingChapterMin = if (charsPerMinute != null && currentChapterChars > 0) {
        val remainChars = currentChapterChars * (1f - chapterProgressFraction.coerceIn(0f, 1f))
        (remainChars / charsPerMinute).roundToInt().coerceAtLeast(1)
    } else {
        null
    }
    val remainingBookMin = if (charsPerMinute != null && pureChars > 0) {
        val remainChars = pureChars * (1f - overallProgress)
        (remainChars / charsPerMinute).roundToInt().coerceAtLeast(1)
    } else {
        null
    }

    var synopsisExpanded by remember(book.id) { mutableStateOf(false) }

    val latestPullOffsetProvider by rememberUpdatedState(pullOffsetYProvider)
    val latestOnPullDownDelta by rememberUpdatedState(onPullDownDelta)
    val latestOnPullDownRelease by rememberUpdatedState(onPullDownRelease)
    // Only allow pull-down-to-dismiss if the list was ALREADY resting at the very top when this touch started;
    // flinging downward from partway down the list scrolls smoothly to top and stops without accidental dismiss.
    var pullAllowedForCurrentGesture by remember { mutableStateOf(false) }
    val pullDownNestedScroll = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val curPull = latestPullOffsetProvider?.invoke() ?: 0f
                if (curPull > 0.5f && available.y < 0f) {
                    val consumeY = available.y.coerceAtLeast(-curPull)
                    latestOnPullDownDelta?.invoke(consumeY)
                    return Offset(0f, consumeY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    pullAllowedForCurrentGesture &&
                    available.y > 0f &&
                    listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0 &&
                    latestOnPullDownDelta != null
                ) {
                    latestOnPullDownDelta?.invoke(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val curPull = latestPullOffsetProvider?.invoke() ?: 0f
                if (curPull > 0.5f && latestOnPullDownRelease != null) {
                    latestOnPullDownRelease?.invoke(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    var sheetBoundsInRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var coverBoundsInRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) sheetBoundsInRoot = coords.boundsInRoot()
            }
            .then(
                if (backdrop != null) {
                    Modifier.ios27GlassSurface(
                        shape = sheetShape,
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.ReaderSheet,
                        backdrop = backdrop,
                        tintOverride = glass.panelSurface,
                        isInteractive = false,
                        state = null,
                        showContrastBorder = false,
                        darkPaperOverride = glass.dark,
                        showFingerHighlight = false,
                    )
                } else {
                    Modifier
                },
            )
            .clip(sheetShape)
            .then(if (onPullDownDelta != null) Modifier.nestedScroll(pullDownNestedScroll) else Modifier),
    ) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalKyantBackdrop provides null,
            LocalGlassDarkTheme provides glass.dark,
        ) {
            // Subtle cover-color radial ambient wash near top of sheet
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                coverGlowColor.copy(alpha = if (glass.dark) 0.24f else 0.16f),
                                Color.Transparent,
                            ),
                            center = Offset(480f, 120f),
                            radius = 680f,
                        ),
                    ),
            )

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 58.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(listState) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pullAllowedForCurrentGesture = listState.firstVisibleItemIndex == 0 &&
                                listState.firstVisibleItemScrollOffset == 0
                        }
                    }
                    .scrollEdgeVeil(
                        spec = ScrollEdgeTokens.TocSheet,
                        enableTop = listState.canScrollBackward,
                        enableBottom = listState.canScrollForward,
                        enabled = listState.canScrollBackward || listState.canScrollForward,
                    ),
            ) {
                // 1. Centered 58% Cover (smoothly scales & fades out as header thumbnail docks in)
                item(key = "hero_cover") {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val coverWidth = (maxWidth * 0.58f).coerceIn(136.dp, 210.dp)
                        val heroScale = 1f - 0.16f * collapseT
                        val heroAlpha = (1f - collapseT * 1.25f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .width(coverWidth)
                                .aspectRatio(coverAspect)
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) coverBoundsInRoot = coords.boundsInRoot()
                                }
                                .graphicsLayer {
                                    scaleX = heroScale
                                    scaleY = heroScale
                                    alpha = if (hideCoverForDetailTransition) 0f else heroAlpha
                                }
                                .shadow(
                                    elevation = if (glass.dark) 18.dp else 14.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = coverGlowColor.copy(alpha = 0.35f),
                                    spotColor = Color.Black.copy(alpha = 0.28f),
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(coverGlowColor.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (coverThumb != null) {
                                Image(
                                    bitmap = coverThumb,
                                    contentDescription = book.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(16.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoStories,
                                        contentDescription = null,
                                        tint = glass.text.copy(alpha = 0.7f),
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Text(
                                        text = book.title,
                                        color = glass.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Title, Author, Series link
                item(key = "title_and_rating") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = com.squartor.reader.ui.glass.displayAppZh(
                                book.title,
                                style.convertAppTraditionalToSimplified,
                            ),
                            color = glass.text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            lineHeight = 26.sp,
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                text = book.author,
                                color = glass.muted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                        }
                        val seriesLabel = book.seriesOverride
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() && it != com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED }
                        if (seriesLabel != null && onOpenSeries != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(selectedAccent.copy(alpha = if (glass.dark) 0.16f else 0.10f))
                                    .glassPressable(
                                        onClick = onOpenSeries,
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        haptic = HapticFeedbackType.TextHandleMove,
                                        isDarkSurface = glass.dark,
                                    )
                                    .padding(start = 11.dp, top = 5.dp, end = 7.dp, bottom = 5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CollectionsBookmark,
                                    contentDescription = null,
                                    tint = selectedAccent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = seriesLabel,
                                    color = selectedAccent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = selectedAccent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }

                // 3. Reading Progress + Personal Speed ETA
                item(key = "progress_and_eta") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (book.isFinished) "已读完 · 100%" else "已读 ${com.squartor.reader.model.formatReadingProgressPercent(overallProgress, false)}%",
                                    color = glass.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                if (book.isFinished && onRestartReading != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(selectedAccent.copy(alpha = if (glass.dark) 0.16f else 0.10f))
                                            .glassPressable(
                                                onClick = onRestartReading,
                                                shape = CircleShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                isDarkSurface = glass.dark,
                                            )
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Replay,
                                            contentDescription = null,
                                            tint = selectedAccent,
                                            modifier = Modifier.size(12.5.dp),
                                        )
                                        Text(
                                            text = "重新阅读",
                                            color = selectedAccent,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            val pageLabel = if (isImageDominantBook && totalPages <= 1 && book.chapters.size > 1) {
                                "第 ${(currentChapterIndex + 1).coerceIn(1, book.chapters.size)} / ${book.chapters.size} 页"
                            } else {
                                "第 ${currentPage + 1} / ${totalPages.coerceAtLeast(1)} 页"
                            }
                            Text(
                                text = pageLabel,
                                color = glass.muted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }

                        // Borderless progress track
                        val trackBg = if (glass.dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(trackBg),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(overallProgress.coerceIn(0.02f, 1f))
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(selectedAccent),
                            )
                        }

                        val etaText = if (isImageDominantBook) {
                            val remainPages = (book.chapters.size - currentChapterIndex - 1).coerceAtLeast(0)
                            if (remainPages > 0) "漫画 / 图集 · 剩余 $remainPages 页" else "漫画 / 图集 · 已读至末页"
                        } else if (isWebNovelBook && totalChars <= 0) {
                            val remainChapters = (book.chapters.size - currentChapterIndex - 1).coerceAtLeast(0)
                            if (remainChapters > 0) "在线轻小说 · 剩余 $remainChapters 章" else "在线轻小说 · 已读至末章"
                        } else if (!canEstimateSpeed) {
                            "再读一会儿开始估算阅读速度"
                        } else {
                            buildString {
                                if (remainingChapterMin != null) {
                                    append("本章剩余 ")
                                    append(formatRemainingMinutes(remainingChapterMin))
                                }
                                if (remainingBookMin != null) {
                                    if (isNotEmpty()) append(" · ")
                                    append("全书剩余 ")
                                    append(formatRemainingMinutes(remainingBookMin))
                                }
                            }.ifEmpty { "再读一会儿开始估算阅读速度" }
                        }
                        Text(
                            text = etaText,
                            color = glass.muted,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }

                // 4. Borderless 3-column metrics row (字/分钟 or 当前页 | 已读时长 | 总字数 or 全书页数)
                item(key = "metrics_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (isImageDominantBook) {
                            BookMetricColumn(
                                value = "${(currentChapterIndex + 1).coerceIn(1, book.chapters.size.coerceAtLeast(1))}",
                                label = "当前页码",
                                caption = null,
                                glass = glass,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (isWebNovelBook && charsPerMinute == null) {
                            BookMetricColumn(
                                value = "第 ${(currentChapterIndex + 1).coerceIn(1, book.chapters.size.coerceAtLeast(1))} 章",
                                label = "当前章节",
                                caption = null,
                                glass = glass,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            BookMetricColumn(
                                value = charsPerMinute?.toString() ?: "—",
                                label = "字 / 分钟",
                                caption = null,
                                glass = glass,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        BookMetricColumn(
                            value = formatDurationHuman(totalReadSeconds),
                            label = "已读时长",
                            caption = null,
                            glass = glass,
                            modifier = Modifier.weight(1f),
                        )
                        if (isImageDominantBook) {
                            BookMetricColumn(
                                value = "${book.chapters.size} 页",
                                label = "全书页数",
                                caption = "漫画 / 图集",
                                glass = glass,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (isWebNovelBook && totalChars <= 0) {
                            BookMetricColumn(
                                value = "${book.chapters.size} 章",
                                label = "全书章节",
                                caption = "在线轻小说",
                                glass = glass,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            BookMetricColumn(
                                value = formatChineseCharCount(totalChars),
                                label = "总字数",
                                caption = if (pureChars > 0 && pureChars != totalChars) {
                                    "纯文字 ${formatChineseCharCount(pureChars)}"
                                } else {
                                    null
                                },
                                glass = glass,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 5. Expandable OPF Synopsis + Tags
                if (synopsis != null || tags.isNotEmpty()) {
                    item(key = "synopsis") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (synopsis != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(glass.innerCard.copy(alpha = if (glass.dark) 0.05f else 0.45f))
                                        .glassPressable(
                                            onClick = { synopsisExpanded = !synopsisExpanded },
                                            shape = RoundedCornerShape(16.dp),
                                            tier = GlassPressTier.Row,
                                            haptic = HapticFeedbackType.TextHandleMove,
                                            isDarkSurface = glass.dark,
                                        )
                                        .animateContentSize(
                                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                                        )
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = "简介",
                                        color = glass.muted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = synopsis,
                                        color = glass.text.copy(alpha = 0.88f),
                                        fontSize = 13.5.sp,
                                        lineHeight = 21.sp,
                                        maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                        overflow = TextOverflow.Clip,
                                    )
                                    if (synopsis.length > 90) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (synopsisExpanded) "收起" else "展开全文",
                                            color = selectedAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            if (tags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    tags.take(10).forEach { tag ->
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(glass.pill)
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = tag,
                                                color = glass.muted,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Clean Borderless File & Publication Metadata
                item(key = "file_meta") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                    ) {
                        BookMetaKeyValueRow(
                            label = "格式",
                            value = book.format.name.uppercase(Locale.US),
                            glass = glass,
                        )
                        if (fileSizeBytes != null && fileSizeBytes!! > 0L) {
                            BookMetaKeyValueRow(
                                label = "体积",
                                value = StorageStats.formatBytes(fileSizeBytes!!),
                                glass = glass,
                            )
                        }
                        if (publisher != null) {
                            BookMetaKeyValueRow(label = "出版", value = publisher, glass = glass)
                        }
                        if (publishDate != null) {
                            BookMetaKeyValueRow(label = "日期", value = publishDate, glass = glass)
                        }
                        if (language != null) {
                            BookMetaKeyValueRow(label = "语言", value = language, glass = glass)
                        }
                        val curChapterTitle = currentChapter?.title?.takeIf { it.isNotBlank() }
                            ?: "第 ${currentChapterIndex + 1} 章"
                        BookMetaKeyValueRow(label = "当前章节", value = curChapterTitle, glass = glass)
                        val cleanFileName = book.sourcePath
                            .removePrefix("file://")
                            .removePrefix("sq-epub://")
                            .substringBefore('#')
                            .substringBefore("?entry=")
                            .substringAfterLast('/')
                            .ifBlank { book.sourcePath }
                        BookMetaKeyValueRow(label = "文件", value = cleanFileName, glass = glass)
                    }
                }
            }

            // Subtle top iOS sheet grabber pill indicating pull-down to collapse
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 7.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(glass.muted.copy(alpha = if (glass.dark) 0.34f else 0.24f)),
            )

            // Sticky top bar with smoothly docking 36dp cover thumbnail + title + Close orb + direct pull-down handle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(54.dp)
                    .then(
                        if (onPullDownDelta != null) {
                            Modifier.pointerInput(Unit) {
                                val velocityTracker = VelocityTracker()
                                detectVerticalDragGestures(
                                    onDragStart = { velocityTracker.resetTracking() },
                                    onVerticalDrag = { change, dragAmount ->
                                        val curPull = latestPullOffsetProvider?.invoke() ?: 0f
                                        if (dragAmount > 0f || curPull > 0.5f) {
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            change.consume()
                                            latestOnPullDownDelta?.invoke(dragAmount)
                                        }
                                    },
                                    onDragEnd = {
                                        val velY = runCatching { velocityTracker.calculateVelocity().y }.getOrDefault(0f)
                                        latestOnPullDownRelease?.invoke(velY)
                                    },
                                    onDragCancel = {
                                        latestOnPullDownRelease?.invoke(0f)
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 16.dp, end = 12.dp, top = 8.dp),
            ) {
                val dockedAlpha = ((collapseT - 0.35f) / 0.55f).coerceIn(0f, 1f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            alpha = dockedAlpha
                            translationY = (1f - dockedAlpha) * 10f
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(coverGlowColor.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverThumb != null) {
                            Image(
                                bitmap = coverThumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = null,
                                tint = glass.text,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = com.squartor.reader.ui.glass.displayAppZh(
                            book.title,
                            style.convertAppTraditionalToSimplified,
                        ),
                        color = glass.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalRightEdgeFadeMask(),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenComicDetail != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(glass.pill)
                                .glassPressable(
                                    onClick = {
                                        // Only run shared Hero cover flight when the big cover is resting
                                        // unscaled & 100% opaque at the top of the sheet (`collapseT <= 0.02f`);
                                        // if scrolled under the sticky header, skip the flying cover so nothing
                                        // pops above the header on return while the card still morphs smoothly.
                                        val effectiveCoverRect = if (collapseT <= 0.02f) {
                                            coverBoundsInRoot
                                        } else {
                                            androidx.compose.ui.geometry.Rect.Zero
                                        }
                                        onOpenComicDetail(effectiveCoverRect, sheetBoundsInRoot)
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                    contentDescription = if (isWebNovelBook) "查看轻小说详情" else "查看漫画详情",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = null,
                                tint = glass.text,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    if (onEditBookInfo != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(glass.pill)
                                .glassPressable(
                                    onClick = onEditBookInfo,
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                    contentDescription = "编辑书籍信息",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = glass.text,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = onClose,
                                shape = CircleShape,
                                tier = GlassPressTier.Orb,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "关闭书籍信息",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = glass.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookMetricColumn(
    value: String,
    label: String,
    caption: String?,
    glass: ReaderGlassColors,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
    ) {
        Text(
            text = value,
            color = glass.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Text(
            text = label,
            color = glass.muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (!caption.isNullOrBlank()) {
            Text(
                text = caption,
                color = glass.subtle,
                fontSize = 10.5.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BookMetaKeyValueRow(
    label: String,
    value: String,
    glass: ReaderGlassColors,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = glass.subtle,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            color = glass.muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier
                .weight(1f)
                .horizontalRightEdgeFadeMask(),
        )
    }
}

internal fun isImageDominantBookForInfoPanel(
    format: com.squartor.reader.model.BookFormat,
    hasRemoteNovelMeta: Boolean,
    hasExtendedMeta: Boolean,
    totalChars: Int,
    chapterCount: Int,
): Boolean {
    if (format == com.squartor.reader.model.BookFormat.webNovel || hasRemoteNovelMeta) return false
    if (format == com.squartor.reader.model.BookFormat.webComic ||
        format == com.squartor.reader.model.BookFormat.cbz
    ) {
        return true
    }
    return (hasExtendedMeta && totalChars == 0 && chapterCount > 0) ||
        (chapterCount >= 15 && totalChars < chapterCount * 25)
}
