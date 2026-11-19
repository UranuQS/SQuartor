package com.squartor.reader.ui.reader

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.abs

private class ReaderTocTreeIndex(
    val parentIndex: IntArray,
    val hasChildren: BooleanArray,
)

private fun buildReaderTocTreeIndex(chapters: List<com.squartor.reader.model.ReaderChapter>): ReaderTocTreeIndex {
    val n = chapters.size
    val parentIndex = IntArray(n) { -1 }
    val hasChildren = BooleanArray(n)
    val stack = IntArray(n)
    var top = 0
    for (i in 0 until n) {
        val d = chapters[i].tocDepth.coerceAtLeast(0)
        while (top > 0 && chapters[stack[top - 1]].tocDepth.coerceAtLeast(0) >= d) {
            top--
        }
        if (top > 0) {
            val parent = stack[top - 1]
            parentIndex[i] = parent
            hasChildren[parent] = true
        }
        stack[top++] = i
    }
    return ReaderTocTreeIndex(parentIndex = parentIndex, hasChildren = hasChildren)
}

@Composable
internal fun ReaderTocFloatingPanel(
    book: BookEntry,
    currentChapterIndex: Int,
    showBookmarks: Boolean,
    isInteractive: Boolean = true,
    onToggleBookmarks: (Boolean) -> Unit,
    palette: AppPalette,
    glass: ReaderGlassColors,
    onClosePanel: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onSelectBookmark: (BookBookmark) -> Unit,
    onRemoveBookmark: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val tree = remember(book.chapters) { buildReaderTocTreeIndex(book.chapters) }

    fun activeAncestorsFor(chapterIdx: Int): Set<Int> {
        if (chapterIdx !in book.chapters.indices) return emptySet()
        val ancestors = HashSet<Int>(8)
        var cursor = if (tree.hasChildren[chapterIdx]) chapterIdx else tree.parentIndex[chapterIdx]
        while (cursor in book.chapters.indices) {
            if (tree.hasChildren[cursor]) {
                ancestors.add(cursor)
            }
            cursor = tree.parentIndex[cursor]
        }
        return ancestors
    }

    val expandedParents = remember(book.id, book.chapters.size) {
        mutableStateMapOf<Int, Boolean>().apply {
            activeAncestorsFor(currentChapterIndex).forEach { this[it] = true }
        }
    }
    var lastAutoExpandedChapter by remember(book.id, book.chapters.size) {
        mutableIntStateOf(currentChapterIndex)
    }

    val visibleChapterIndices by remember(book.chapters, tree) {
        derivedStateOf {
            val out = ArrayList<Int>(book.chapters.size.coerceAtLeast(16))
            var collapsedAncestorDepth = Int.MAX_VALUE
            for (i in book.chapters.indices) {
                val d = book.chapters[i].tocDepth.coerceAtLeast(0)
                if (d > collapsedAncestorDepth) {
                    continue
                }
                collapsedAncestorDepth = Int.MAX_VALUE
                out.add(i)
                if (tree.hasChildren[i] && expandedParents[i] != true) {
                    collapsedAncestorDepth = d
                }
            }
            out
        }
    }

    LaunchedEffect(currentChapterIndex, showBookmarks, tree) {
        if (lastAutoExpandedChapter != currentChapterIndex) {
            lastAutoExpandedChapter = currentChapterIndex
            expandedParents.clear()
            activeAncestorsFor(currentChapterIndex).forEach { expandedParents[it] = true }
        }
        if (!showBookmarks && currentChapterIndex in book.chapters.indices) {
            val visiblePos = visibleChapterIndices.indexOf(currentChapterIndex)
            if (visiblePos >= 0) {
                listState.scrollToItem((visiblePos - 2).coerceAtLeast(0))
            }
        }
    }

    val bookmarkCardShape = RoundedCornerShape(14.dp)
    val rowShape = RoundedCornerShape(11.dp)
    val cardBorderColor = ios27ContrastBorderColor(palette = palette)
    val pressHalo = if (glass.dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    val headerScrimColor = glass.panelSurface
    val headerScrimBrush = remember(glass.dark, headerScrimColor) {
        Brush.verticalGradient(
            0.0f to headerScrimColor.copy(alpha = if (glass.dark) 0.34f else 0.42f),
            0.62f to headerScrimColor.copy(alpha = if (glass.dark) 0.14f else 0.18f),
            1.0f to Color.Transparent,
        )
    }
    val scrollFadeHeightCache = remember { floatArrayOf(-1f) }
    val scrollFadeBrushCache = remember { arrayOfNulls<Brush>(1) }
    val scrollFadeMaskModifier = Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val h = size.height.coerceAtLeast(1f)
            val topClearPx = 46.dp.toPx()
            val topOpaquePx = 64.dp.toPx()
            val bottomOpaquePx = (h - 14.dp.toPx()).coerceAtLeast(topOpaquePx + 1f)
            val brush = if (
                scrollFadeBrushCache[0] != null &&
                abs(h - scrollFadeHeightCache[0]) <= 0.5f
            ) {
                scrollFadeBrushCache[0]!!
            } else {
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    (topClearPx / h).coerceIn(0f, 1f) to Color.Transparent,
                    (topOpaquePx / h).coerceIn(0f, 1f) to Color.Black,
                    (bottomOpaquePx / h).coerceIn(0f, 1f) to Color.Black,
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = h,
                ).also {
                    scrollFadeHeightCache[0] = h
                    scrollFadeBrushCache[0] = it
                }
            }
            drawRect(
                brush = brush,
                blendMode = BlendMode.DstIn,
            )
        }
    val softGlowPaint = remember { AndroidPaint().apply { isAntiAlias = true } }
    val softGlowColor = Color.Black.copy(alpha = if (glass.dark) 0.28f else 0.10f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp)),
    ) {
        if (showBookmarks) {
            if (book.bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 14.dp, top = 60.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "点击右上角书签按钮即可添加书签",
                            color = glass.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            } else {
                val sortedBookmarks = remember(book.bookmarks) {
                    book.bookmarks.sortedByDescending { it.createdAtMillis }
                }
                LazyColumn(
                    userScrollEnabled = isInteractive,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(scrollFadeMaskModifier),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 58.dp, bottom = 18.dp),
                ) {
                    items(sortedBookmarks, key = { it.id }) { bm ->
                        val chTitle = book.chapters.getOrNull(bm.chapterIndex)?.title
                            ?: "第 ${bm.chapterIndex + 1} 章"
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(bookmarkCardShape)
                                .background(glass.innerCard)
                                .border(0.55.dp, cardBorderColor, bookmarkCardShape)
                                .clickable { onSelectBookmark(bm) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = palette.accentText,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chTitle,
                                    color = glass.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "第 ${bm.chapterIndex + 1} 章 · 第 ${bm.page + 1}/${bm.pageCount.coerceAtLeast(1)} 页",
                                    color = glass.muted,
                                    fontSize = 11.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                if (bm.snippet.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = bm.snippet,
                                        color = glass.text.copy(alpha = 0.80f),
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveBookmark(bm.id) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除书签",
                                    tint = glass.muted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Collapsible nested TOC tree behind the floating shadowed header
            LazyColumn(
                state = listState,
                userScrollEnabled = isInteractive,
                modifier = Modifier
                    .fillMaxSize()
                    .then(scrollFadeMaskModifier),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 58.dp, bottom = 18.dp),
            ) {
                itemsIndexed(visibleChapterIndices, key = { _, chapterIdx -> chapterIdx }) { visiblePos, idx ->
                    val chapter = book.chapters[idx]
                    val selected = idx == currentChapterIndex
                    val depth = chapter.tocDepth.coerceIn(0, 4)
                    val indentDp = (depth * 14).dp
                    val isParent = tree.hasChildren[idx]
                    val isExpanded = expandedParents[idx] == true
                    val rowBg = if (selected) glass.pillSelected else Color.Transparent

                    val arrowRotation by animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                        label = "tocParentArrowRotation",
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = indentDp)
                                .height(42.dp)
                                .clip(rowShape)
                                .background(rowBg),
                        ) {
                            if (isParent) {
                                val toggleInteraction = remember { MutableInteractionSource() }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 40.dp, height = 42.dp)
                                        .readerSpringPress(
                                            interactionSource = toggleInteraction,
                                            shape = CircleShape,
                                            haloColor = pressHalo,
                                            targetScale = 1.10f,
                                        )
                                        .clip(CircleShape)
                                        .semantics {
                                            contentDescription = if (isExpanded) "折叠子目录" else "展开子目录"
                                            role = Role.Button
                                        }
                                        .clickable(
                                            interactionSource = toggleInteraction,
                                            indication = null,
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            expandedParents[idx] = !isExpanded
                                        },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = if (selected) palette.accentText else glass.muted,
                                        modifier = Modifier
                                            .size(19.dp)
                                            .graphicsLayer {
                                                rotationZ = arrowRotation
                                            },
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable { onSelectChapter(idx) }
                                    .padding(start = if (isParent) 2.dp else 10.dp, end = 10.dp),
                            ) {
                                if (!isParent) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.width(24.dp),
                                    ) {
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.accentText),
                                            )
                                        } else {
                                            Text(
                                                text = "${idx + 1}",
                                                color = glass.subtle,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                Text(
                                    text = chapter.title,
                                    color = if (selected) palette.accentText else glass.text.copy(alpha = 0.92f),
                                    fontSize = 13.5.sp,
                                    fontWeight = when {
                                        selected -> FontWeight.SemiBold
                                        isParent && depth == 0 -> FontWeight.SemiBold
                                        isParent -> FontWeight.Medium
                                        else -> FontWeight.Normal
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )

                                if (selected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(palette.accentText.copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "当前",
                                            color = palette.accentText,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        val nextIdx = visibleChapterIndices.getOrNull(visiblePos + 1)
                        if (!selected && nextIdx != null && nextIdx != currentChapterIndex) {
                            val lineStart = if (isParent) 42.dp + indentDp else 40.dp + indentDp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = lineStart, end = 8.dp)
                                    .height(0.5.dp)
                                    .background(glass.line.copy(alpha = 0.38f)),
                            )
                        }
                    }
                }
            }
        }

        // Floating header anchored over soft vertical scrim: stadium-pill [目录 | 书签] + crisp Close (×) only
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(headerScrimBrush)
                .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
            ) {
                val selectedTabIndex = if (showBookmarks) 1 else 0
                val trackBg = if (glass.dark) {
                    Color.White.copy(alpha = 0.12f)
                } else {
                    Color.Black.copy(alpha = 0.055f)
                }
                val activePillFill = if (glass.dark) {
                    Color.White.copy(alpha = 0.24f)
                } else {
                    Color.White.copy(alpha = 0.94f)
                }

                // Authentic iOS 26 stadium-capsule segmented control matching Main Dock "在读" pill
                BoxWithConstraints(
                    modifier = Modifier
                        .width(184.dp)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(trackBg)
                        .padding(3.dp),
                ) {
                    val segmentWidth = maxWidth / 2f
                    val indicatorOffset by animateDpAsState(
                        targetValue = segmentWidth * selectedTabIndex,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
                        label = "tocHeaderPillOffset",
                    )

                    // Sliding frosted pill with soft 2D ambient glow (no border, no HWUI shadow flash)
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(segmentWidth)
                            .fillMaxHeight()
                            .drawBehind {
                                val blurPx = 5.dp.toPx().coerceAtLeast(1f)
                                val r = size.height * 0.5f
                                softGlowPaint.color = softGlowColor.toArgb()
                                softGlowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                                drawIntoCanvas { canvas ->
                                    canvas.nativeCanvas.drawRoundRect(
                                        0f,
                                        1.5.dp.toPx(),
                                        size.width,
                                        size.height + 1.5.dp.toPx(),
                                        r,
                                        r,
                                        softGlowPaint,
                                    )
                                }
                            }
                            .clip(CircleShape)
                            .background(activePillFill)
                            .drawBehind {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = if (glass.dark) 0.14f else 0.48f),
                                        0.55f to Color.Transparent,
                                        1f to Color.Transparent,
                                    ),
                                )
                            },
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(false to "目录", true to "书签 (${book.bookmarks.size})").forEach { (isBmTab, label) ->
                            val active = showBookmarks == isBmTab
                            val tabInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .readerSpringPress(
                                        interactionSource = tabInteraction,
                                        shape = CircleShape,
                                        haloColor = pressHalo,
                                        targetScale = 1.06f,
                                    )
                                    .vitroFingerSpotlight(
                                        shape = CircleShape,
                                        accentColor = palette.accentText,
                                        isDarkSurface = glass.dark,
                                        maxRadiusDp = 50.dp,
                                        intensity = 0.90f,
                                    )
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = tabInteraction,
                                        indication = null,
                                    ) { onToggleBookmarks(isBmTab) },
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) glass.text else glass.muted,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                val closeInteraction = remember { MutableInteractionSource() }
                val closeFill = if (glass.dark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color.White.copy(alpha = 0.88f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .drawBehind {
                            val blurPx = 5.dp.toPx().coerceAtLeast(1f)
                            val r = size.width * 0.5f
                            softGlowPaint.color = softGlowColor.toArgb()
                            softGlowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawRoundRect(
                                    0f,
                                    1.5.dp.toPx(),
                                    size.width,
                                    size.height + 1.5.dp.toPx(),
                                    r,
                                    r,
                                    softGlowPaint,
                                )
                            }
                        }
                        .readerSpringPress(
                            interactionSource = closeInteraction,
                            shape = CircleShape,
                            haloColor = pressHalo,
                            targetScale = 1.10f,
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 38.dp,
                            intensity = 0.95f,
                        )
                        .clip(CircleShape)
                        .background(closeFill)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onClosePanel,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = glass.text,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
