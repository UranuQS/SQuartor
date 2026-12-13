package com.squartor.reader.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.roundToInt

internal fun extractSeriesVolumeBadge(book: BookEntry, fallbackIndex: Int): String {
    book.seriesOrder?.takeIf { it > 0 }?.let { return "#$it" }
    val clean = cleanBookTitle(book.title)
    val normalized = buildString(clean.length) {
        for (ch in clean) {
            when (ch) {
                in '０'..'９' -> append(('0' + (ch - '０')))
                else -> append(ch)
            }
        }
    }
        .replace(Regex("""[（(\[【][^）)\]】]*[）)\]】]\s*$"""), "")
        .trim()
    val explicitMatch = Regex("""第\s*(\d{1,4})\s*([卷册集话回章节])""").find(normalized)
    if (explicitMatch != null) {
        return "第${explicitMatch.groupValues[1]}${explicitMatch.groupValues[2]}"
    }
    val tailMatch = Regex("""(\d{1,4})\s*([卷册集话回])?$""").find(normalized)
    if (tailMatch != null) {
        val unit = tailMatch.groupValues[2].ifEmpty { "卷" }
        return "第${tailMatch.groupValues[1]}$unit"
    }
    val chineseMatch = Regex(
        """(?:第\s*([一二三四五六七八九十百千万零〇两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟萬廿]+)\s*[卷册集话回章节部]|卷\s*([一二三四五六七八九十百千万零〇两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟萬廿]+)|([一二三四五六七八九十百千万零〇两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟萬廿]+)\s*[卷册集]$)""",
    ).find(normalized)
    if (chineseMatch != null) {
        val rawNum = chineseMatch.groupValues[1]
            .ifEmpty { chineseMatch.groupValues[2] }
            .ifEmpty { chineseMatch.groupValues[3] }
        parseChineseInt(rawNum)?.let { return "#$it" }
    }
    val volMatch = Regex("""\bvol(?:ume)?\.?\s*(\d{1,4})\b""", RegexOption.IGNORE_CASE).find(normalized)
    if (volMatch != null) {
        val num = volMatch.groupValues[1].toIntOrNull()
        return if (num != null && num > 0) "#$num" else "#${volMatch.groupValues[1]}"
    }
    val lower = normalized.lowercase()
    return when {
        "番外" in normalized || "extra" in lower -> "番外"
        "外传" in normalized || "外傳" in normalized -> "外传"
        "特典" in normalized -> "特典"
        "短篇" in normalized -> "短篇"
        "后日谈" in normalized || "後日談" in normalized -> "后日谈"
        normalized.endsWith("序") || "序章" in normalized -> "序章"
        "终章" in normalized || "終章" in normalized -> "终章"
        else -> "#${fallbackIndex + 1}"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeriesVolumeGridTile(
    book: BookEntry,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    coverAlphaProvider: () -> Float = { 1f },
    chromeAlphaProvider: () -> Float = { 1f },
    isReorderMode: Boolean = false,
    isDragged: Boolean = false,
    interactive: Boolean = true,
    dragHighlightProgress: Float = if (isDragged) 1f else 0f,
    dragHandleModifier: Modifier = Modifier,
    onHandlePlaced: ((LayoutCoordinates) -> Unit)? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onOpenActions: (Rect?) -> Unit,
    skipCoverAndAnimationsForClosing: Boolean = false,
) {
    val isLight = palette.isLight
    val haptics = LocalHapticFeedback.current
    val tileDensity = LocalDensity.current
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(book.progress, book.isFinished)
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val actionIconCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val currentCoverAlphaProvider by rememberUpdatedState(coverAlphaProvider)
    val currentChromeAlphaProvider by rememberUpdatedState(chromeAlphaProvider)
    // Matches Hero layer [2]'s landing corner (~106.dp * 0.112f clamped to 7..13dp ≈ 12.dp) so the exit lands seamlessly.
    val coverShape = SERIES_TILE_COVER_SHAPE
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val reorderProgress = if (skipCoverAndAnimationsForClosing) {
        0f
    } else {
        animateFloatAsState(
            targetValue = if (isReorderMode) 1f else 0f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "seriesGridReorderProgress",
        ).value
    }
    val hl = dragHighlightProgress.coerceIn(0f, 1f)
    val normalHairline = if (isLight) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val reorderHairline = accentOnGlass.copy(alpha = 0.36f + 0.49f * hl)
    val hairline = lerpColor(normalHairline, reorderHairline, reorderProgress.coerceIn(0f, 1f))
    val borderWidthDp = (0.5f + 0.5f * reorderProgress + 0.5f * hl * reorderProgress).dp
    val tileInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!interactive || isReorderMode) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = tileInteraction,
                        indication = null,
                        onClick = { onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val coverRect = coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                            val anchor = if (coverRect != null) {
                                val halfPx = with(tileDensity) { 18.dp.toPx() }
                                val anchorCy = coverRect.top + kotlin.math.min(coverRect.height * 0.36f, with(tileDensity) { 52.dp.toPx() })
                                Rect(
                                    left = coverRect.center.x - halfPx,
                                    top = anchorCy - halfPx,
                                    right = coverRect.center.x + halfPx,
                                    bottom = anchorCy + halfPx,
                                )
                            } else {
                                null
                            }
                            onOpenActions(anchor)
                        },
                    )
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.71f)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                .clip(coverShape)
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                },
        ) {
            // Cover artwork + hairline gated atomically with flying deal-out/gather covers in draw phase.
            // During close gather (`skipCoverAndAnimationsForClosing`), SeriesHullRimAndFlyingCoversLayer
            // owns all flying covers at coverAlpha == 0f, so skip mounting 9 redundant BookCover trees & effects!
            if (!skipCoverAndAnimationsForClosing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = (coverAlpha * currentCoverAlphaProvider()).coerceIn(0f, 1f)
                        }
                        .border(
                            width = borderWidthDp,
                            color = hairline,
                            shape = coverShape,
                        ),
                ) {
                    BookCover(
                        book = book,
                        palette = palette,
                        width = 104.dp,
                        height = 146.dp,
                        cornerRadius = 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (!skipCoverAndAnimationsForClosing && reorderProgress > 0.01f) {
                // Attach drag gesture strictly to the top-right handle zone so swiping the card body still scrolls the grid.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(38.dp)
                        .onPlaced { onHandlePlaced?.invoke(it) }
                        .then(if (interactive && isReorderMode) dragHandleModifier else Modifier)
                        .padding(4.dp)
                        .graphicsLayer {
                            alpha = (reorderProgress * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            val s = 0.84f + 0.16f * reorderProgress
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(
                                color = lerpColor(Color.Black.copy(alpha = 0.56f), accentOnGlass, hl),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "拖动调整顺序",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            val hasProgress = book.progress > 0.0 || book.isFinished
            if (!skipCoverAndAnimationsForClosing && hasProgress) {
                val latestCoverAlpha by rememberUpdatedState(coverAlpha)
                val latestHeroSlotAlpha by rememberUpdatedState(heroSlotAlpha)
                val targetProgressFraction = if (book.isFinished) 1f else book.progress.toFloat().coerceIn(0.06f, 1f)
                val animatedBarFraction by animateFloatAsState(
                    targetValue = targetProgressFraction,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    label = "seriesTileBarFraction",
                )
                val primaryColor = palette.primary
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val heroVis = if (latestHeroSlotAlpha(book.id) >= 0.5f) 1f else 0f
                            val a = (latestCoverAlpha * heroVis * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = 0.34f * a))
                                drawRect(
                                    color = primaryColor.copy(alpha = a),
                                    size = Size(size.width * animatedBarFraction.coerceIn(0f, 1f), size.height),
                                )
                            }
                        },
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                },
        ) {
            Text(
                text = cleanTitle,
                color = palette.text,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val statusText = when {
                book.isFinished || progressPct >= 100 -> "已读完"
                progressPct > 0 -> "已读 $progressPct%"
                else -> "未读"
            }
            val statusInProgress = !book.isFinished && progressPct in 1..99
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusText,
                    color = if (statusInProgress) {
                        accentOnGlass
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.56f else 0.64f)
                    },
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!skipCoverAndAnimationsForClosing && !isReorderMode) {
                    val actionIconInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier
                            .size(width = 24.dp, height = 18.dp)
                            .onPlaced { actionIconCoordsHolder[0] = it }
                            .then(
                                if (interactive) {
                                    Modifier
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "分卷操作"
                                        }
                                        .clickable(
                                            interactionSource = actionIconInteraction,
                                            indication = null,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val anchor = actionIconCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                                                    ?: coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                                                onOpenActions(anchor)
                                            },
                                        )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = if (isLight) 0.44f else 0.52f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SeriesVolumeRow(
    book: BookEntry,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    coverAlphaProvider: () -> Float = { 1f },
    chromeAlphaProvider: () -> Float = { 1f },
    isReorderMode: Boolean = false,
    isDragged: Boolean = false,
    interactive: Boolean = true,
    dragHighlightProgress: Float = if (isDragged) 1f else 0f,
    showDivider: Boolean = true,
    dragHandleModifier: Modifier = Modifier,
    onHandlePlaced: ((LayoutCoordinates) -> Unit)? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onEditMeta: () -> Unit,
    onRemoveFromSeries: () -> Unit,
) {
    val isLight = palette.isLight
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(book.progress, book.isFinished)
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val currentCoverAlphaProvider by rememberUpdatedState(coverAlphaProvider)
    val currentChromeAlphaProvider by rememberUpdatedState(chromeAlphaProvider)
    val rowInteraction = remember { MutableInteractionSource() }
    val rowShape = SERIES_VOLUME_ROW_SHAPE
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val coverRimColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.15f)
    val dividerColor = if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.08f)
    val reorderProgress by animateFloatAsState(
        targetValue = if (isReorderMode) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "seriesRowReorderProgress",
    )
    val hl = dragHighlightProgress.coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (hl > 0.005f) {
                    val baseDragBg = if (isLight) Color.White else Color(0xFF282B36)
                    val bgAlpha = (if (isLight) 0.88f else 0.90f) * hl
                    Modifier
                        .background(baseDragBg.copy(alpha = bgAlpha), rowShape)
                        .border(width = 1.dp, color = accentOnGlass.copy(alpha = 0.72f * hl), shape = rowShape)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!interactive || isReorderMode) {
                        Modifier
                    } else {
                        Modifier.clickable(
                            interactionSource = rowInteraction,
                            indication = null,
                            onClick = { onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                        )
                    },
                )
                .padding(horizontal = 4.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 52.dp)
                    .graphicsLayer {
                        alpha = (heroSlotAlpha(book.id) * coverAlpha * currentCoverAlphaProvider()).coerceIn(0f, 1f)
                    }
                    .border(
                        width = 0.5.dp,
                        color = coverRimColor,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(7.dp),
                    )
                    .onPlaced { coords ->
                        coverCoordsHolder[0] = coords
                        onCoverPlaced?.invoke(coords)
                    },
            ) {
                BookCover(
                    book = book,
                    palette = palette,
                    width = 38.dp,
                    height = 52.dp,
                    cornerRadius = 7.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = cleanTitle,
                color = palette.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = when {
                        book.isFinished || progressPct >= 100 -> "已读完"
                        progressPct > 0 -> "已读 $progressPct%"
                        else -> "未读"
                    },
                    color = if (!book.isFinished && progressPct in 1..99) {
                        accentOnGlass
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.58f else 0.66f)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (!book.isFinished && progressPct in 1..99) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(
                    text = "· ${book.safeCurrentChapter.title}",
                    color = palette.text.copy(alpha = if (isLight) 0.54f else 0.62f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier.graphicsLayer {
                alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
            },
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (reorderProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .onPlaced { onHandlePlaced?.invoke(it) }
                        .then(if (interactive && isReorderMode) dragHandleModifier else Modifier)
                        .graphicsLayer {
                            alpha = reorderProgress.coerceIn(0f, 1f)
                            val s = 0.84f + 0.16f * reorderProgress
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "拖动调整顺序",
                        tint = lerpColor(palette.text.copy(alpha = 0.64f), accentOnGlass, hl),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (reorderProgress < 0.99f) {
                Row(
                    modifier = Modifier.graphicsLayer {
                        val v = (1f - reorderProgress).coerceIn(0f, 1f)
                        alpha = v
                        val s = 0.86f + 0.14f * v
                        scaleX = s
                        scaleY = s
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (interactive && !isReorderMode) {
                        IconButton(
                            onClick = onEditMeta,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "编辑信息",
                                tint = palette.text.copy(alpha = 0.68f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = onRemoveFromSeries,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveCircleOutline,
                                contentDescription = "移出系列",
                                tint = palette.text.copy(alpha = 0.68f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.68f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveCircleOutline,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.68f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        }
        if (showDivider && !isDragged) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 54.dp, end = 4.dp)
                    .height(0.5.dp)
                    .graphicsLayer {
                        alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                    }
                    .background(dividerColor),
            )
        }
    }
}
