package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.displayAppZh
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
internal fun ComicUpdatesSectionHeader(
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
internal fun ComicUpdateListRow(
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

internal fun formatUpdateCheckedTime(timestampMillis: Long): String {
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
