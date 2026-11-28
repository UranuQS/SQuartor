package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
    actionOrbVisibilityProvider: () -> Float = { 1f },
    onHandlePlaced: ((LayoutCoordinates) -> Unit)? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onOpenActions: (Rect?) -> Unit,
    skipCoverAndAnimationsForClosing: Boolean = false,
) {
    val isLight = palette.isLight
    val progressPct = (book.progress * 100).roundToInt()
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val actionBadgeCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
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
    val actionInteraction = remember { MutableInteractionSource() }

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
                            val anchor = actionBadgeCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                                ?: coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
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
            if (!skipCoverAndAnimationsForClosing && reorderProgress < 0.99f) {
                val currentOrbVisibility by rememberUpdatedState(actionOrbVisibilityProvider)
                val orbLandScale = remember(book.id) { Animatable(1f) }
                val orbLanded by remember(book.id) {
                    derivedStateOf { currentOrbVisibility() >= 0.15f }
                }
                var orbLandArmed by remember(book.id) { mutableStateOf(false) }
                LaunchedEffect(book.id) {
                    snapshotFlow { orbLanded }.collect { landedNow ->
                        if (landedNow) {
                            if (orbLandArmed) {
                                orbLandScale.snapTo(0.84f)
                                orbLandScale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.36f, stiffness = 460f),
                                    initialVelocity = 1.6f,
                                )
                            }
                            orbLandArmed = false
                        } else {
                            orbLandArmed = true
                        }
                    }
                }
                val actionPressed by actionInteraction.collectIsPressedAsState()
                val orbScale by animateFloatAsState(
                    targetValue = if (actionPressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f),
                    label = "seriesVolumeOrbPress",
                )
                val orbFillBrush = remember(isLight) {
                    if (isLight) {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.80f),
                            0.5f to Color(0xFFF6F7FB).copy(alpha = 0.72f),
                            1f to Color(0xFFEAEEF6).copy(alpha = 0.66f),
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color(0xFF333845).copy(alpha = 0.74f),
                            0.55f to Color(0xFF232732).copy(alpha = 0.66f),
                            1f to Color(0xFF171A22).copy(alpha = 0.60f),
                        )
                    }
                }
                val orbRimBrush = remember(isLight) {
                    if (isLight) {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.94f),
                            0.48f to Color.Black.copy(alpha = 0.10f),
                            1f to Color.White.copy(alpha = 0.64f),
                            start = Offset.Zero,
                            end = Offset(72f, 72f),
                        )
                    } else {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.58f),
                            0.48f to Color.White.copy(alpha = 0.14f),
                            1f to Color.White.copy(alpha = 0.34f),
                            start = Offset.Zero,
                            end = Offset(72f, 72f),
                        )
                    }
                }
                val orbIconTint = if (isLight) Color(0xFF1D2129) else Color.White
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(26.dp)
                        .onPlaced { actionBadgeCoordsHolder[0] = it }
                        .graphicsLayer {
                            val modeVis = (1f - reorderProgress).coerceIn(0f, 1f)
                            val vis = (coverAlpha * currentChromeAlphaProvider() * currentOrbVisibility() * modeVis).coerceIn(0f, 1f)
                            val modeScale = 0.84f + 0.16f * modeVis
                            val totalScale = (orbScale * orbLandScale.value * modeScale).coerceIn(0.6f, 1.35f)
                            alpha = vis
                            scaleX = totalScale
                            scaleY = totalScale
                        }
                        .clip(CircleShape)
                        .background(orbFillBrush, CircleShape)
                        .border(width = 0.75.dp, brush = orbRimBrush, shape = CircleShape)
                        .then(
                            if (interactive && !isReorderMode) {
                                Modifier
                                    .vitroFingerSpotlight(
                                        shape = CircleShape,
                                        accentColor = palette.primary,
                                        isDarkSurface = !isLight,
                                        enabled = true,
                                        maxRadiusDp = 28.dp,
                                        intensity = 1.05f,
                                    )
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "分卷操作"
                                    }
                                    .clickable(
                                        interactionSource = actionInteraction,
                                        indication = null,
                                        onClick = {
                                            val anchor = actionBadgeCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                                                ?: coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                                            onOpenActions(anchor)
                                        },
                                    )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = orbIconTint,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            val initiallyHadProgress = remember(book.id) { book.progress > 0.0 }
            val latestCoverAlpha by rememberUpdatedState(coverAlpha)
            val latestHeroSlotAlpha by rememberUpdatedState(heroSlotAlpha)
            if (book.progress > 0.0) {
                val targetProgressFraction = book.progress.toFloat().coerceIn(0.06f, 1f)
                val animatedProgressFraction by animateFloatAsState(
                    targetValue = targetProgressFraction,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    label = "seriesTileProgressFrac",
                )
                val initialVisible = initiallyHadProgress &&
                    latestCoverAlpha >= 0.5f &&
                    latestHeroSlotAlpha(book.id) >= 0.5f
                val barRevealAlpha = remember(book.id) {
                    Animatable(if (initialVisible) 1f else 0f)
                }
                LaunchedEffect(book.id) {
                    var needsSmoothReveal = !initialVisible
                    snapshotFlow {
                        latestCoverAlpha >= 0.5f && latestHeroSlotAlpha(book.id) >= 0.5f
                    }
                        .distinctUntilChanged()
                        .collect { visibleNow ->
                            if (!visibleNow) {
                                needsSmoothReveal = true
                                barRevealAlpha.snapTo(0f)
                            } else if (needsSmoothReveal) {
                                needsSmoothReveal = false
                                barRevealAlpha.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                )
                            } else {
                                barRevealAlpha.snapTo(1f)
                            }
                        }
                }
                val primaryColor = palette.primary
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val a = (latestCoverAlpha * barRevealAlpha.value * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = 0.34f * a))
                                drawRect(
                                    color = primaryColor.copy(alpha = a),
                                    size = Size(size.width * animatedProgressFraction, size.height),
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
                progressPct >= 100 -> "已读完"
                progressPct > 0 -> "已读 $progressPct%"
                else -> "未读"
            }
            AnimatedContent(
                targetState = statusText,
                transitionSpec = {
                    fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(140, easing = FastOutSlowInEasing))
                },
                label = "seriesTileStatusFade",
            ) { labelText ->
                Text(
                    text = labelText,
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
    val progressPct = (book.progress * 100).roundToInt()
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
