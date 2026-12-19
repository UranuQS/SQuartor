package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.isRobolectricRuntime
import kotlinx.coroutines.flow.first

/**
 * Plan 3: 2×6 borderless editorial hairline shimmer skeleton matching the exact `48.dp` row height,
 * `20.dp` center gutter, and `0.5.dp` top hairlines of [OnlineComicChapterTile] with zero boxed borders.
 */
@Composable
internal fun OnlineComicChapterShimmerGrid(
    isDark: Boolean,
    dividerColor: Color = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f),
    animateShimmer: Boolean = true,
) {
    val isRobolectric = remember { isRobolectricRuntime() }
    val barBg = if (isDark) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.065f)
    val shimmerHi = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f)
    // Read animated phase ONLY inside drawBehind (never in composition) and pause during Hero flight
    // so Vitro detailBackdrop is NEVER invalidated at 144Hz while the card is expanding!
    val phaseState = if (!animateShimmer || isRobolectric) {
        null
    } else {
        val infinite = rememberInfiniteTransition(label = "chapterEditorialShimmer")
        infinite.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1280, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "chapterEditorialShimmerPhase",
        )
    }
    val barShape = remember { RoundedCornerShape(6.dp) }
    val widthFractions = remember {
        floatArrayOf(0.56f, 0.64f, 0.48f, 0.70f, 0.62f, 0.52f, 0.68f, 0.54f, 0.58f, 0.66f, 0.50f, 0.60f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        repeat(6) { rowIdx ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                repeat(2) { colIdx ->
                    val cellIdx = rowIdx * 2 + colIdx
                    val staggerShift = (rowIdx * 0.07f + colIdx * 0.10f)
                    val frac = widthFractions[cellIdx % widthFractions.size]
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        if (rowIdx > 0) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = dividerColor,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 2.dp)
                                .fillMaxWidth(frac)
                                .height(14.dp)
                                .clip(barShape)
                                .drawBehind {
                                    drawRect(barBg)
                                    val p = phaseState?.value
                                    if (p != null) {
                                        val w = size.width.coerceAtLeast(1f)
                                        val sx = w * (p - staggerShift) - w * 0.5f
                                        drawRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(Color.Transparent, shimmerHi, Color.Transparent),
                                                start = Offset(sx, 0f),
                                                end = Offset(sx + w, size.height),
                                            ),
                                        )
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}


/**
 * Frameless Light Novel directory chapter row reused across both the AnimatedVisibility
 * curtain slice (first 24 chapters) and virtualized tail items for mega-volumes.
 */
@Composable
internal fun OnlineNovelDirectoryChapterRow(
    chapter: com.squartor.reader.novel.OnlineNovelChapter,
    readableIdx: Int,
    isCurrent: Boolean,
    isDark: Boolean,
    palette: AppPalette,
    accentOnGlass: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleColor = if (isCurrent) {
        accentOnGlass
    } else {
        androidx.compose.ui.graphics.lerp(
            palette.text,
            accentOnGlass,
            if (isDark) 0.34f else 0.18f,
        )
    }
    val cleanUpdateTime = remember(chapter.updateTime, chapter.title) {
        val rawUpd = chapter.updateTime?.trim().orEmpty()
        if (rawUpd.isEmpty()) {
            ""
        } else if (rawUpd.startsWith(chapter.title.trim())) {
            rawUpd.removePrefix(chapter.title.trim())
                .trimStart(' ', '-', '·', '—', '–', '|', ':', '：')
                .trim()
        } else {
            rawUpd
        }
    }
    val subMeta = buildString {
        append("[$readableIdx]")
        if (isCurrent) append(" 上次读到")
        if (cleanUpdateTime.isNotEmpty()) {
            append(" · ")
            append(cleanUpdateTime.displayAppZh())
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentOnGlass),
                )
            }
            Text(
                text = chapter.title.displayAppZh(),
                color = titleColor,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = subMeta,
            color = if (isCurrent) accentOnGlass.copy(alpha = 0.72f) else palette.muted.copy(alpha = 0.78f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = if (isCurrent) 13.dp else 0.dp),
        )
    }
}

/**
 * Clean single-column volume/chapter row shimmer skeleton shown while Light Novel chapters are
 * loading — unified 1:1 with [OnlineComicShimmerBlock] diagonal frosted sweep (1280ms LinearEasing,
 * single shared transition, paused during Hero open flight for zero backdrop invalidation).
 */
@Composable
internal fun OnlineNovelDirectoryShimmerList(
    palette: AppPalette,
    dividerColor: Color,
    animateShimmer: Boolean = true,
) {
    val isRobolectric = remember { isRobolectricRuntime() }
    val isDark = !palette.isLight
    val barBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.065f)
    val subBg = if (isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.045f)
    val shimmerHi = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
    val activeAnimate = animateShimmer && !isRobolectric
    val phaseState = if (!activeAnimate) {
        null
    } else {
        val infinite = rememberInfiniteTransition(label = "novelDirShimmer")
        infinite.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1280, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "novelDirShimmerPhase",
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) { idx ->
            val rowStagger = idx * 0.09f
            val rowPhaseProvider: (() -> Float)? = phaseState?.let { st ->
                remember(st, rowStagger) { { st.value - rowStagger } }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(6.dp),
                    sharedPhaseProvider = rowPhaseProvider,
                    animate = activeAnimate,
                    baseColorOverride = barBg,
                    highlightColorOverride = shimmerHi,
                    modifier = Modifier
                        .fillMaxWidth(if (idx % 2 == 0) 0.56f else 0.44f)
                        .height(15.dp),
                )
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(5.dp),
                    sharedPhaseProvider = rowPhaseProvider,
                    animate = activeAnimate,
                    baseColorOverride = subBg,
                    highlightColorOverride = shimmerHi,
                    modifier = Modifier
                        .width(64.dp)
                        .height(11.dp),
                )
            }
            if (idx < 3) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = dividerColor,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

/**
 * Lightweight 1:1 visual replica of [OnlineNovelTextOnlyListRow] rendered inside the solid-boundary
 * vertical-stretch curtain during coverless Light Novel open/close morphs so ONLY the inner content
 * crossfades cleanly while the top & bottom boundary lines stay 100% solid.
 */
@Composable
internal fun OnlineNovelTextOnlyRowPreview(
    summary: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingBook: BookEntry?,
    palette: AppPalette,
    showSourceBadge: Boolean = false,
    slotHeightDp: androidx.compose.ui.unit.Dp? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (slotHeightDp != null) Modifier.height(slotHeightDp) else Modifier)
            .padding(horizontal = 16.dp),
    ) {
        OnlineNovelTextOnlyRowBody(
            comic = summary,
            novelSummary = novelSummary,
            existingBook = existingBook,
            showSourceBadge = showSourceBadge,
            palette = palette,
            compactSlot = slotHeightDp != null,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(vertical = if (slotHeightDp != null) 8.dp else 13.dp),
        )
    }
}

