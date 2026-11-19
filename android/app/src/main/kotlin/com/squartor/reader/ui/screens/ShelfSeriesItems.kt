package com.squartor.reader.ui.screens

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
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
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
    isReorderMode: Boolean = false,
    isDragged: Boolean = false,
    dragHandleModifier: Modifier = Modifier,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onOpenActions: () -> Unit,
) {
    val isLight = palette.isLight
    val progressPct = (book.progress * 100).roundToInt()
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    // Matches Hero layer [2]'s landing corner (~106.dp * 0.112f clamped to 7..13dp ≈ 12.dp) so the exit lands seamlessly.
    val coverShape = SERIES_TILE_COVER_SHAPE
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val hairline = if (isReorderMode) {
        accentOnGlass.copy(alpha = if (isDragged) 0.85f else 0.36f)
    } else if (isLight) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val tileInteraction = remember { MutableInteractionSource() }
    val actionInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isReorderMode) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = tileInteraction,
                        indication = null,
                        onClick = { onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                        onLongClick = onOpenActions,
                    )
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.71f)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                // Hairline fades in lockstep with the cover (coverAlpha) so no unblended dark outline pops in/out
                // when the Hero cover finishes landing on this tile.
                .border(
                    width = if (isDragged) 1.5.dp else if (isReorderMode) 1.dp else 0.5.dp,
                    color = hairline.copy(alpha = hairline.alpha * coverAlpha.coerceIn(0f, 1f)),
                    shape = coverShape,
                )
                .clip(coverShape)
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                },
        ) {
            BookCover(
                book = book,
                palette = palette,
                width = 104.dp,
                height = 146.dp,
                cornerRadius = 0.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (coverAlpha < 0.999f) {
                            Modifier.graphicsLayer { alpha = coverAlpha }
                        } else {
                            Modifier
                        },
                    ),
            )
            if (isReorderMode) {
                // Attach drag gesture strictly to the top-right handle zone so swiping the card body still scrolls the grid.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(38.dp)
                        .then(dragHandleModifier)
                        .padding(4.dp),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(
                                color = (if (isDragged) accentOnGlass else Color.Black.copy(alpha = 0.56f)),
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
            } else {
                val badgeDensity = LocalDensity.current
                val badgeBitmap = remember(badgeDensity) {
                    val px = with(badgeDensity) { 24.dp.roundToPx() }
                    val stroke = with(badgeDensity) { 0.5.dp.toPx() }
                    SeriesVolumeMoreBadgeCache.get(px, stroke)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .drawBehind {
                            val a = coverAlpha.coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawImage(
                                    image = badgeBitmap,
                                    dstSize = androidx.compose.ui.unit.IntSize(
                                        size.width.roundToInt().coerceAtLeast(1),
                                        size.height.roundToInt().coerceAtLeast(1),
                                    ),
                                    alpha = a,
                                )
                            }
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "分卷操作"
                        }
                        .clickable(
                            interactionSource = actionInteraction,
                            indication = null,
                            onClick = onOpenActions,
                        ),
                )
            }
            if (book.progress > 0.0) {
                val progressFraction = book.progress.toFloat().coerceIn(0.06f, 1f)
                val primaryColor = palette.primary
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val a = coverAlpha.coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = 0.34f * a))
                                drawRect(
                                    color = primaryColor.copy(alpha = a),
                                    size = Size(size.width * progressFraction, size.height),
                                )
                            }
                        },
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = cleanTitle,
            color = palette.text,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when {
                progressPct >= 100 -> "已读完"
                progressPct > 0 -> "已读 $progressPct%"
                else -> "未读"
            },
            color = if (progressPct in 1..99) {
                accentOnGlass
            } else {
                palette.text.copy(alpha = if (isLight) 0.56f else 0.64f)
            },
            fontSize = 10.5.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SeriesVolumeRow(
    book: BookEntry,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    isReorderMode: Boolean = false,
    isDragged: Boolean = false,
    dragHandleModifier: Modifier = Modifier,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onEditMeta: () -> Unit,
    onRemoveFromSeries: () -> Unit,
) {
    val isLight = palette.isLight
    val progressPct = (book.progress * 100).roundToInt()
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val rowInteraction = remember { MutableInteractionSource() }
    val rowShape = SERIES_VOLUME_ROW_SHAPE
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val rowSurface = if (isDragged) {
        if (isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF282B36).copy(alpha = 0.90f)
    } else if (isLight) {
        Color.White.copy(alpha = 0.56f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val rowBorder = if (isReorderMode) {
        accentOnGlass.copy(alpha = if (isDragged) 0.72f else 0.24f)
    } else if (isLight) {
        Color.Black.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowSurface, rowShape)
            .border(width = if (isDragged) 1.dp else 0.5.dp, color = rowBorder, shape = rowShape)
            .then(
                if (isReorderMode) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = rowInteraction,
                        indication = null,
                        onClick = { onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                    )
                },
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 50.dp)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                },
        ) {
            BookCover(
                book = book,
                palette = palette,
                width = 36.dp,
                height = 50.dp,
                cornerRadius = 7.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (coverAlpha < 0.999f) {
                            Modifier.graphicsLayer { alpha = coverAlpha }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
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
                    text = if (progressPct > 0) "已读 $progressPct%" else "未读",
                    color = if (progressPct in 1..99) {
                        accentOnGlass
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.58f else 0.66f)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (progressPct in 1..99) FontWeight.SemiBold else FontWeight.Normal,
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
        if (isReorderMode) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "拖动调整顺序",
                    tint = if (isDragged) accentOnGlass else palette.text.copy(alpha = 0.64f),
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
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
        }
    }
}
