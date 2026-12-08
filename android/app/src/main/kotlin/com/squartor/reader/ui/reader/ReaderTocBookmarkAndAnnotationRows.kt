package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

internal fun formatRelativeBookmarkTime(createdAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diffMs = (nowMillis - createdAtMillis).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1L -> "刚刚"
        minutes < 60L -> "$minutes 分钟前"
        hours < 24L -> "$hours 小时前"
        days < 30L -> "$days 天前"
        days < 365L -> "${days / 30L} 个月前"
        else -> "${days / 365L} 年前"
    }
}

@Composable
internal fun TocAnnotationFilterSegmentedPill(
    selectedFilter: TocAnnotationFilter,
    onSelectFilter: (TocAnnotationFilter) -> Unit,
    selectedAccent: Color,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val options = TocAnnotationFilter.entries
    val count = options.size.coerceAtLeast(1)
    val selectedIndex = options.indexOf(selectedFilter).coerceAtLeast(0)
    val trackBg = if (glass.dark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.055f)
    }
    val activePillFill = if (glass.dark) {
        Color(0xFFF0F2FA).copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.92f)
    }
    val unselectedLabelColor = if (glass.dark) {
        Color(0xFFE6E8F2).copy(alpha = 0.86f)
    } else {
        Color(0xFF44424A)
    }

    val stretchAnim = remember { Animatable(0f) }
    var lastSelectedIdx by remember { mutableIntStateOf(selectedIndex) }
    LaunchedEffect(selectedIndex, powerSave) {
        if (selectedIndex != lastSelectedIdx && !powerSave) {
            stretchAnim.snapTo(0.14f)
            stretchAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
            )
        }
        lastSelectedIdx = selectedIndex
    }

    BoxWithConstraints(
        modifier = modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(2.5.dp),
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
            label = "tocAnnotationFilterOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val s = stretchAnim.value
                    scaleX = 1f + s
                    scaleY = 1f - s * 0.38f
                }
                .clip(CircleShape)
                .background(activePillFill),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { filter ->
                val isSelected = filter == selectedFilter
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) selectedAccent else unselectedLabelColor,
                    animationSpec = tween(durationMillis = 140),
                    label = "tocAnnotationFilterLabelColor",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = {
                                if (!isSelected) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelectFilter(filter)
                                }
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = enabled,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = filter.label,
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 44.dp,
                            intensity = 0.85f,
                        ),
                ) {
                    Text(
                        text = filter.label,
                        color = labelColor,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

internal fun formatMangaBookmarkSubtitle(
    chapterIndex: Int,
    totalChapters: Int,
    displayTitle: String,
): String {
    val pageLabel = if (totalChapters > 0) {
        "第 ${chapterIndex + 1} / $totalChapters 页"
    } else {
        "第 ${chapterIndex + 1} 页"
    }
    return if (displayTitle.trim() == pageLabel) "" else pageLabel
}

internal fun stripBookmarkEllipsis(raw: String): String =
    raw.trim()
        .removePrefix("...")
        .removePrefix("…")
        .removeSuffix("...")
        .removeSuffix("…")
        .replace("...", "")
        .replace("…", "")
        .replace('\n', ' ')
        .replace('\r', ' ')
        .trim()

@Composable
internal fun SwipeableBookmarkRow(
    bookmark: BookBookmark,
    chapterTitle: String,
    bookFontFamily: FontFamily,
    selectedAccent: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    isRevealed: Boolean,
    isRenaming: Boolean,
    canRename: Boolean,
    onRevealChanged: (Boolean) -> Unit,
    onStartRename: () -> Unit,
    onCommitRename: (String?) -> Unit,
    onCancelRename: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    totalChapters: Int = 0,
    isMangaMode: Boolean = false,
    mangaThumbKnownSrc: String? = null,
    resolveMangaThumbSrc: (suspend (Int) -> String?)? = null,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val rowShape = RoundedCornerShape(14.dp)
    val deleteWidthDp = 76.dp
    val deleteWidthPx = with(density) { deleteWidthDp.toPx() }
    val maxSwipePx = deleteWidthPx * 1.75f
    val swipeOffsetX = remember(bookmark.id) { Animatable(0f) }

    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestOnRevealChanged by rememberUpdatedState(onRevealChanged)

    LaunchedEffect(isRevealed) {
        val target = if (isRevealed) -deleteWidthPx else 0f
        if (abs(swipeOffsetX.value - target) > 0.5f) {
            swipeOffsetX.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            )
        }
    }

    val displayTitle = bookmark.customTitle?.takeIf { it.isNotBlank() } ?: chapterTitle
    val cleanSnippet = remember(bookmark.snippet) { stripBookmarkEllipsis(bookmark.snippet) }
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(bookmark.progress)
    val relativeTime = remember(bookmark.createdAtMillis) { formatRelativeBookmarkTime(bookmark.createdAtMillis) }
    val cardBg = when {
        glass.dark -> glass.innerCard.copy(alpha = 0.055f)
        !surfaceMaterial.usesRealtimeBackdrop -> Color.Black.copy(alpha = 0.045f)
        else -> glass.innerCard.copy(alpha = 0.52f)
    }

    val resolvedMangaThumbSrc by produceState<String?>(
        initialValue = if (isMangaMode) mangaThumbKnownSrc else null,
        isMangaMode,
        bookmark.chapterIndex,
        mangaThumbKnownSrc,
    ) {
        if (!isMangaMode) {
            value = null
            return@produceState
        }
        if (!mangaThumbKnownSrc.isNullOrBlank()) {
            value = mangaThumbKnownSrc
        } else if (resolveMangaThumbSrc != null) {
            value = resolveMangaThumbSrc.invoke(bookmark.chapterIndex)
        }
    }
    val mangaThumbBmp by produceState<ImageBitmap?>(
        initialValue = if (isMangaMode) {
            resolvedMangaThumbSrc?.let { ReaderGalleryThumbCache.get(it) ?: ReaderImageCache.getBitmap(it) }
        } else {
            null
        },
        isMangaMode,
        resolvedMangaThumbSrc,
    ) {
        if (!isMangaMode) {
            value = null
            return@produceState
        }
        val src = resolvedMangaThumbSrc ?: return@produceState
        value = ReaderGalleryThumbCache.get(src)
            ?: ReaderImageCache.getBitmap(src)
            ?: ReaderGalleryThumbCache.load(src)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape),
    ) {
        // Revealed liquid-red delete action behind the card
        val revealFraction = (-swipeOffsetX.value / deleteWidthPx).coerceIn(0f, 1.25f)
        if (revealFraction > 0.02f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFFEF4444).copy(alpha = (0.88f * revealFraction.coerceAtMost(1f)))),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(deleteWidthDp)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = latestOnDelete,
                            shape = rowShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive,
                            haptic = null,
                            isDarkSurface = true,
                            contentDescription = "删除书签",
                        ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.graphicsLayer {
                            val s = 0.78f + 0.22f * revealFraction.coerceAtMost(1f)
                            scaleX = s
                            scaleY = s
                            alpha = revealFraction.coerceIn(0f, 1f)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "删除",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Foreground bookmark card (ribbon + title + progress·relativeTime + 2-line faded excerpt)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .clip(rowShape)
                .background(cardBg)
                .pointerInput(bookmark.id, isInteractive, isRenaming) {
                    if (!isInteractive || isRenaming) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val cur = swipeOffsetX.value
                            if (cur < -deleteWidthPx * 1.45f) {
                                latestOnDelete()
                            } else if (cur < -deleteWidthPx * 0.45f) {
                                latestOnRevealChanged(true)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = -deleteWidthPx,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                    )
                                }
                            } else {
                                latestOnRevealChanged(false)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            latestOnRevealChanged(false)
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val next = (swipeOffsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                            if (next != swipeOffsetX.value) {
                                change.consume()
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    swipeOffsetX.snapTo(next)
                                }
                            }
                        },
                    )
                }
                .glassPressable(
                    onClick = onSelect,
                    shape = rowShape,
                    tier = GlassPressTier.Row,
                    enabled = isInteractive && !isRenaming,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    onLongPressStart = if (canRename && !isRenaming) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartRename()
                        }
                    } else {
                        null
                    },
                    longPressDelayMs = 380L,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = if (isMangaMode) Alignment.CenterVertically else Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                // Left 3dp accent ribbon vertical bar
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 2.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(selectedAccent),
                )
                Spacer(modifier = Modifier.width(10.dp))
                if (isMangaMode) {
                    val thumbShape = RoundedCornerShape(8.dp)
                    val thumbPlaceholderBg = if (glass.dark) {
                        Color.White.copy(alpha = 0.08f)
                    } else {
                        Color.Black.copy(alpha = 0.06f)
                    }
                    val thumbBorderColor = if (glass.dark) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        Color.Black.copy(alpha = 0.09f)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 50.dp, height = 72.dp)
                            .clip(thumbShape)
                            .background(thumbPlaceholderBg)
                            .border(width = 0.6.dp, color = thumbBorderColor, shape = thumbShape),
                    ) {
                        val bmp = mangaThumbBmp
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "第 ${bookmark.chapterIndex + 1} 页缩略图",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "${bookmark.chapterIndex + 1}",
                                color = glass.subtle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(11.dp))
                    val mangaSubtitle = remember(bookmark.chapterIndex, totalChapters, displayTitle) {
                        formatMangaBookmarkSubtitle(
                            chapterIndex = bookmark.chapterIndex,
                            totalChapters = totalChapters,
                            displayTitle = displayTitle,
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .padding(vertical = 2.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = displayTitle,
                                color = glass.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalRightEdgeFadeMask(),
                            )
                            if (mangaSubtitle.isNotBlank()) {
                                Text(
                                    text = mangaSubtitle,
                                    color = glass.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "$progressPct%",
                                color = selectedAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                            Text(
                                text = "· $relativeTime",
                                color = glass.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = displayTitle,
                                color = glass.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalRightEdgeFadeMask(),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$progressPct% · $relativeTime",
                                color = glass.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }

                        if (cleanSnippet.isNotBlank()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = cleanSnippet,
                                color = glass.text.copy(alpha = 0.80f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                fontFamily = bookFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalRightEdgeFadeMask(),
                            )
                        }
                    }
                }
            }

            // Inline borderless rename bar triggered by long-press
            AnimatedVisibility(
                visible = isRenaming,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                modifier = Modifier.clipToBounds(),
            ) {
                var draftTitle by remember(bookmark.id, isRenaming) {
                    mutableStateOf(bookmark.customTitle.orEmpty())
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .padding(horizontal = 12.dp),
                    ) {
                        BasicTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = glass.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(selectedAccent),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (draftTitle.isEmpty()) {
                                        Text(
                                            text = "输入书签标题（留空恢复章节名）",
                                            color = glass.muted.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(selectedAccent.copy(alpha = if (glass.dark) 0.24f else 0.14f))
                            .glassPressable(
                                onClick = { onCommitRename(draftTitle.trim().ifBlank { null }) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "保存书签标题",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = selectedAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = onCancelRename,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "取消重命名",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SwipeableAnnotationRow(
    annotation: ReaderAnnotation,
    chapterTitle: String,
    semanticLabel: String,
    bookFontFamily: FontFamily,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    isRevealed: Boolean,
    onRevealChanged: (Boolean) -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rowShape = RoundedCornerShape(14.dp)
    val deleteWidthDp = 76.dp
    val deleteWidthPx = with(density) { deleteWidthDp.toPx() }
    val maxSwipePx = deleteWidthPx * 1.75f
    val swipeOffsetX = remember(annotation.id) { Animatable(0f) }

    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestOnRevealChanged by rememberUpdatedState(onRevealChanged)

    LaunchedEffect(isRevealed) {
        val target = if (isRevealed) -deleteWidthPx else 0f
        if (abs(swipeOffsetX.value - target) > 0.5f) {
            swipeOffsetX.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            )
        }
    }

    val swatchColor = remember(annotation.colorArgb) { Color(annotation.colorArgb) }
    val cleanQuote = remember(annotation.quoteText) { stripBookmarkEllipsis(annotation.quoteText) }
    val cleanNote = remember(annotation.noteText) { annotation.noteText?.trim().orEmpty() }
    val relativeTime = remember(annotation.updatedAtMillis) { formatRelativeBookmarkTime(annotation.updatedAtMillis) }
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val cardBg = when {
        glass.dark -> glass.innerCard.copy(alpha = 0.055f)
        !surfaceMaterial.usesRealtimeBackdrop -> Color.Black.copy(alpha = 0.045f)
        else -> glass.innerCard.copy(alpha = 0.52f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape),
    ) {
        val revealFraction = (-swipeOffsetX.value / deleteWidthPx).coerceIn(0f, 1.25f)
        if (revealFraction > 0.02f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFFEF4444).copy(alpha = (0.88f * revealFraction.coerceAtMost(1f)))),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(deleteWidthDp)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = latestOnDelete,
                            shape = rowShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive,
                            haptic = null,
                            isDarkSurface = true,
                            contentDescription = "删除标注",
                        ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.graphicsLayer {
                            val s = 0.78f + 0.22f * revealFraction.coerceAtMost(1f)
                            scaleX = s
                            scaleY = s
                            alpha = revealFraction.coerceIn(0f, 1f)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "删除",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .clip(rowShape)
                .background(cardBg)
                .pointerInput(annotation.id, isInteractive) {
                    if (!isInteractive) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val cur = swipeOffsetX.value
                            if (cur < -deleteWidthPx * 1.45f) {
                                latestOnDelete()
                            } else if (cur < -deleteWidthPx * 0.45f) {
                                latestOnRevealChanged(true)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = -deleteWidthPx,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                    )
                                }
                            } else {
                                latestOnRevealChanged(false)
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            latestOnRevealChanged(false)
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val next = (swipeOffsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                            if (next != swipeOffsetX.value) {
                                change.consume()
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    swipeOffsetX.snapTo(next)
                                }
                            }
                        },
                    )
                }
                .glassPressable(
                    onClick = onSelect,
                    shape = rowShape,
                    tier = GlassPressTier.Row,
                    enabled = isInteractive,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 2.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(swatchColor),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = chapterTitle,
                            color = glass.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalRightEdgeFadeMask(),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$semanticLabel · $relativeTime",
                            color = glass.muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }

                    if (cleanQuote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    when (annotation.style) {
                                        AnnotationStyle.highlight -> {
                                            drawRoundRect(
                                                color = swatchColor.copy(alpha = if (glass.dark) 0.22f else 0.26f),
                                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                            )
                                        }
                                        AnnotationStyle.underline -> {
                                            drawLine(
                                                color = swatchColor.copy(alpha = 0.85f),
                                                start = Offset(0f, size.height - 1.dp.toPx()),
                                                end = Offset(size.width, size.height - 1.dp.toPx()),
                                                strokeWidth = 1.6.dp.toPx(),
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                        AnnotationStyle.wavy -> {
                                            val p = Path()
                                            val amp = 1.6.dp.toPx()
                                            val waveLen = 9.dp.toPx()
                                            val yBase = size.height - 2.dp.toPx()
                                            var x = 0f
                                            var first = true
                                            while (x <= size.width) {
                                                val y = yBase + sin((x / waveLen) * 2f * PI.toFloat()) * amp
                                                if (first) {
                                                    p.moveTo(x, y)
                                                    first = false
                                                } else {
                                                    p.lineTo(x, y)
                                                }
                                                x += 2.5f
                                            }
                                            drawPath(
                                                path = p,
                                                color = swatchColor.copy(alpha = 0.88f),
                                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                                            )
                                        }
                                    }
                                }
                                .padding(
                                    horizontal = if (annotation.style == AnnotationStyle.highlight) 5.dp else 0.dp,
                                    vertical = if (annotation.style == AnnotationStyle.highlight) 3.dp else 2.dp,
                                ),
                        ) {
                            Text(
                                text = cleanQuote,
                                color = glass.text.copy(alpha = 0.88f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                fontFamily = bookFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalRightEdgeFadeMask(),
                            )
                        }
                    }

                    if (cleanNote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cleanNote,
                            color = glass.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.5.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
