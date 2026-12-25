package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.produceState
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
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
internal fun TocAnnotationFilterTextTabs(
    selectedFilter: TocAnnotationFilter,
    onSelectFilter: (TocAnnotationFilter) -> Unit,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val options = TocAnnotationFilter.entries
    val selectedLabelColor = if (glass.dark) Color.White else Color(0xFF111114)
    val unselectedLabelColor = if (glass.dark) {
        Color.White.copy(alpha = 0.54f)
    } else {
        Color(0xFF111114).copy(alpha = 0.52f)
    }
    val indicatorColor = if (glass.dark) {
        Color.White.copy(alpha = 0.88f)
    } else {
        Color(0xFF111114).copy(alpha = 0.84f)
    }

    val tabCenterXs = remember { mutableStateMapOf<TocAnnotationFilter, Float>() }
    val indicatorCenterX = remember { Animatable(Float.NaN) }
    val targetCenterX = tabCenterXs[selectedFilter]
    LaunchedEffect(selectedFilter, targetCenterX) {
        val target = targetCenterX ?: return@LaunchedEffect
        if (indicatorCenterX.value.isNaN()) {
            indicatorCenterX.snapTo(target)
        } else {
            indicatorCenterX.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
            )
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .height(32.dp)
            .drawBehind {
                val cx = indicatorCenterX.value
                if (!cx.isNaN()) {
                    val barW = 18.dp.toPx()
                    val barH = 2.2.dp.toPx()
                    val radius = barH * 0.5f
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(x = cx - barW * 0.5f, y = size.height - barH),
                        size = Size(width = barW, height = barH),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
            },
    ) {
        options.forEach { filter ->
            val isSelected = filter == selectedFilter
            val labelColor by animateColorAsState(
                targetValue = if (isSelected) selectedLabelColor else unselectedLabelColor,
                animationSpec = tween(durationMillis = 150),
                label = "tocAnnotationFilterLabelColor",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .onGloballyPositioned { coords ->
                        tabCenterXs[filter] = coords.positionInParent().x + coords.size.width * 0.5f
                    }
                    .glassPressable(
                        onClick = {
                            if (!isSelected) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectFilter(filter)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        tier = GlassPressTier.CapsuleItem,
                        enabled = enabled,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        haloColor = Color.Transparent,
                        contentDescription = filter.label,
                    )
                    .padding(bottom = 4.dp),
            ) {
                Text(
                    text = filter.label,
                    color = labelColor,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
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
private fun TocSwipeableDeleteRowContainer(
    itemKey: Any,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    swipeEnabled: Boolean = isInteractive,
    pressEnabled: Boolean = isInteractive,
    isRevealed: Boolean,
    deleteContentDescription: String,
    onRevealChanged: (Boolean) -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onLongPressStart: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rowShape = RoundedCornerShape(18.dp)
    val deleteWidthDp = 76.dp
    val deleteWidthPx = with(density) { deleteWidthDp.toPx() }
    val maxSwipePx = deleteWidthPx * 1.75f
    val swipeOffsetX = remember(itemKey) { Animatable(0f) }
    val collapseFraction = remember(itemKey) { Animatable(1f) }
    var rowWidthPx by remember(itemKey) { mutableFloatStateOf(0f) }
    var isDismissing by remember(itemKey) { mutableStateOf(false) }

    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestOnRevealChanged by rememberUpdatedState(onRevealChanged)

    fun triggerAnimatedDelete() {
        if (isDismissing) return
        isDismissing = true
        latestOnRevealChanged(false)
        scope.launch {
            val exitTargetX = -(rowWidthPx.takeIf { it > deleteWidthPx } ?: (deleteWidthPx * 4.5f))
            // Phase 1: Slide foreground card cleanly out to the left, clipped inside the rounded card bounds.
            swipeOffsetX.animateTo(
                targetValue = exitTargetX,
                animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing),
            )
            // Phase 2: Smoothly collapse height & fade out so sibling rows glide up without hard snap.
            collapseFraction.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 165, easing = FastOutSlowInEasing),
            )
            latestOnDelete()
        }
    }

    LaunchedEffect(isRevealed, isDismissing) {
        if (isDismissing) return@LaunchedEffect
        val target = if (isRevealed) -deleteWidthPx else 0f
        if (abs(swipeOffsetX.value - target) > 0.5f) {
            swipeOffsetX.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            )
        }
    }

    val cardBg = glass.solidCard

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidthPx = it.width.toFloat() }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val collapsedH = (placeable.height * collapseFraction.value).roundToInt().coerceAtLeast(0)
                layout(placeable.width, collapsedH) {
                    if (collapsedH > 0) {
                        placeable.placeRelative(0, 0)
                    }
                }
            }
            .graphicsLayer {
                alpha = collapseFraction.value.coerceIn(0f, 1f)
            }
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
                            onClick = { triggerAnimatedDelete() },
                            shape = rowShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive && !isDismissing,
                            haptic = null,
                            isDarkSurface = true,
                            contentDescription = deleteContentDescription,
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
                            imageVector = SquartorIcons.DeleteOutline,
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
                .pointerInput(itemKey, swipeEnabled, isDismissing) {
                    if (!swipeEnabled || isDismissing) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (isDismissing) return@detectHorizontalDragGestures
                            val cur = swipeOffsetX.value
                            if (cur < -deleteWidthPx * 1.45f) {
                                triggerAnimatedDelete()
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
                            if (isDismissing) return@detectHorizontalDragGestures
                            latestOnRevealChanged(false)
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (isDismissing) return@detectHorizontalDragGestures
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
                    enabled = pressEnabled && !isDismissing,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    onLongPressStart = onLongPressStart,
                    longPressDelayMs = 380L,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            content = content,
        )
    }
}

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
    val haptic = LocalHapticFeedback.current
    val displayTitle = bookmark.customTitle?.takeIf { it.isNotBlank() } ?: chapterTitle
    val cleanSnippet = remember(bookmark.snippet) { stripBookmarkEllipsis(bookmark.snippet) }
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(bookmark.progress)
    val relativeTime = remember(bookmark.createdAtMillis) { formatRelativeBookmarkTime(bookmark.createdAtMillis) }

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

    TocSwipeableDeleteRowContainer(
        itemKey = bookmark.id,
        glass = glass,
        isInteractive = isInteractive,
        swipeEnabled = isInteractive && !isRenaming,
        pressEnabled = isInteractive && !isRenaming,
        isRevealed = isRevealed,
        deleteContentDescription = "删除书签",
        onRevealChanged = onRevealChanged,
        onSelect = onSelect,
        onDelete = onDelete,
        onLongPressStart = if (canRename && !isRenaming) {
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onStartRename()
            }
        } else {
            null
        },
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
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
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
                                    style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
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
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                            Text(
                                text = "· $relativeTime",
                                color = glass.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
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
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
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
                            .background(glass.solidTrack)
                            .padding(horizontal = 12.dp),
                    ) {
                        BasicTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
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
                            .glassPressable(
                                onClick = { onCommitRename(draftTitle.trim().ifBlank { null }) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "保存书签标题",
                            )
                            .clip(CircleShape)
                            .background(glass.solidSelectedFill),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Check,
                            contentDescription = null,
                            tint = glass.solidSelectedInk,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .glassPressable(
                                onClick = onCancelRename,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "取消重命名",
                            )
                            .clip(CircleShape)
                            .background(glass.solidOrb),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Close,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(15.dp),
                        )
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
    val swatchColor = remember(annotation.colorArgb) { Color(annotation.colorArgb) }
    val cleanQuote = remember(annotation.quoteText) { stripBookmarkEllipsis(annotation.quoteText) }
    val cleanNote = remember(annotation.noteText) { annotation.noteText?.trim().orEmpty() }
    val relativeTime = remember(annotation.updatedAtMillis) { formatRelativeBookmarkTime(annotation.updatedAtMillis) }

    TocSwipeableDeleteRowContainer(
        itemKey = annotation.id,
        glass = glass,
        isInteractive = isInteractive,
        isRevealed = isRevealed,
        deleteContentDescription = "删除标注",
        onRevealChanged = onRevealChanged,
        onSelect = onSelect,
        onDelete = onDelete,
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
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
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
