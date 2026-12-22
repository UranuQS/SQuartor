package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun StatsFloatingNovelBookBody(
    group: StatsAnnotationBookGroup,
    bookCoverThumb: ImageBitmap?,
    heroTheme: TodayHeroCardTheme,
    sourceWDp: Dp,
    sourceHDp: Dp,
    bodyFixedWidthDp: Dp,
    headerMorphT: Float,
    heroDragModifier: Modifier,
    bodySurface: Color,
    bodyContentAlpha: Float,
    nowMillis: Long,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    hairlineColor: Color,
    noteCalloutBg: Color,
    activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float,
    isPanActiveProvider: () -> Boolean,
    panTravelProvider: () -> Float,
    onHeaderScrolledOutChanged: (Boolean) -> Unit,
    onOverscrollDelta: (Float) -> Unit,
    onOverscrollFling: (Float) -> Unit,
    onClickItem: (StatsAnnotationWallItem, Rect?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
) {
    val listState = rememberLazyListState()
    val scrolledPastHeader by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    LaunchedEffect(scrolledPastHeader) {
        onHeaderScrolledOutChanged(scrolledPastHeader)
    }
    val activeHighlightBg = if (isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }

    val pullToDismissConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isPanActiveProvider() && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = available.y.coerceAtLeast(-panTravelProvider())
                    onOverscrollDelta(consumedY)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f && source == NestedScrollSource.UserInput) {
                    onOverscrollDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isPanActiveProvider()) {
                    onOverscrollFling(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 22.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(bodySurface)
                .nestedScroll(pullToDismissConnection),
        ) {
            item(key = "hero_header") {
                StatsEditorialOneShotHeroHeader(
                    group = group,
                    coverBitmap = bookCoverThumb,
                    heroTheme = heroTheme,
                    sourceWDp = sourceWDp,
                    sourceHDp = sourceHDp,
                    targetWDp = bodyFixedWidthDp,
                    morphT = headerMorphT,
                    isDark = isDark,
                    heroDragModifier = heroDragModifier,
                ) {
                    StatsTodayNovelHeroCollapsedCaption(
                        group = group,
                        colorSemantics = colorSemantics,
                        palette = palette,
                        isDark = isDark,
                        heroTheme = heroTheme,
                        horizontalPaddingDp = 0.dp,
                        topPaddingDp = 0.dp,
                        bottomPaddingDp = 0.dp,
                    )
                }
            }

            item(key = "body_top_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }

            itemsIndexed(
                items = group.items,
                key = { _, it -> it.key },
            ) { idx, item ->
                val accentColor = remember(item.highlightColorArgb, item.kind, palette.primary, palette.primarySoft, isDark) {
                    item.highlightColorArgb?.let { Color(it) }
                        ?: if (isDark) lerpColor(palette.primarySoft, Color.White, 0.14f) else palette.primary
                }
                val kindBadgeText = remember(item.kind, item.highlightColorArgb, item.annotationStyle, colorSemantics) {
                    when (item.kind) {
                        StatsAnnotationItemKind.Bookmark -> "书签"
                        StatsAnnotationItemKind.Highlight ->
                            item.highlightColorArgb?.let { resolveStatsHighlightLabel(it, colorSemantics) } ?: "划线"
                        StatsAnnotationItemKind.Note -> "想法"
                    }
                }
                val timeText = remember(item.createdAtMillis, nowMillis) {
                    formatWallRelativeTime(item.createdAtMillis, nowMillis)
                }
                val itemExcerpt = item.excerptText.ifBlank {
                    val pct = com.squartor.reader.model.formatReadingProgressPercent(item.progress)
                    "${item.chapterTitle} · $pct%"
                }
                var rowRect by remember(item.key) { mutableStateOf<Rect?>(null) }
                val rowShape = RoundedCornerShape(10.dp)

                // Unbounded fixed-width wrapper prevents body text reflow while card widens during one-shot flight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                        .width(bodyFixedWidthDp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .graphicsLayer { alpha = bodyContentAlpha * slotAlphaProvider(item.key) },
                    ) {
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .height(0.5.dp)
                                    .background(hairlineColor),
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) rowRect = coords.unclippedBoundsInRoot()
                                }
                                .clip(rowShape)
                                .then(
                                    if (activeActionItemKey == item.key) Modifier.background(activeHighlightBg) else Modifier,
                                )
                                .glassPressable(
                                    onClick = { onClickItem(item, rowRect) },
                                    shape = rowShape,
                                    tier = GlassPressTier.Row,
                                    isDarkSurface = isDark,
                                    onLongPressStart = { onLongPressItem(item, rowRect) },
                                    longPressDelayMs = 360L,
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            if (!item.customTitle.isNullOrBlank()) {
                                Text(
                                    text = item.customTitle,
                                    color = primaryText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = itemExcerpt,
                                    color = primaryText.copy(alpha = if (isDark) 0.95f else 0.93f),
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (!item.noteText.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 13.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(noteCalloutBg)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.Edit,
                                        contentDescription = null,
                                        tint = secondaryText.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(12.dp),
                                    )
                                    Text(
                                        text = item.noteText,
                                        color = if (isDark) Color(0xFFE4E7EE) else Color(0xFF2D313F),
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 13.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                    Text(
                                        text = kindBadgeText,
                                        color = secondaryText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                    Text(
                                        text = "· ${item.chapterTitle}",
                                        color = subtleText,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = timeText,
                                    color = subtleText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatsFloatingMangaBookBody(
    group: StatsAnnotationBookGroup,
    bookCoverBitmap: ImageBitmap?,
    heroTheme: TodayHeroCardTheme,
    sourceWDp: Dp,
    sourceHDp: Dp,
    bodyFixedWidthDp: Dp,
    headerMorphT: Float,
    heroDragModifier: Modifier,
    bodySurface: Color,
    bodyContentAlpha: Float,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float,
    isPanActiveProvider: () -> Boolean,
    panTravelProvider: () -> Float,
    onHeaderScrolledOutChanged: (Boolean) -> Unit,
    onOverscrollDelta: (Float) -> Unit,
    onOverscrollFling: (Float) -> Unit,
    onClickItem: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
) {
    val listState = rememberLazyListState()
    val scrolledPastHeader by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    LaunchedEffect(scrolledPastHeader) {
        onHeaderScrolledOutChanged(scrolledPastHeader)
    }
    val pagePlaceholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFECEEF3)
    val tileFixedWidthDp = ((bodyFixedWidthDp.value - 44f) * 0.5f).coerceAtLeast(110f).dp
    val pageRows = remember(group.items) { group.items.chunked(2) }

    val pullToDismissConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isPanActiveProvider() && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = available.y.coerceAtLeast(-panTravelProvider())
                    onOverscrollDelta(consumedY)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f && source == NestedScrollSource.UserInput) {
                    onOverscrollDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isPanActiveProvider()) {
                    onOverscrollFling(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 22.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(bodySurface)
                .nestedScroll(pullToDismissConnection),
        ) {
            item(key = "manga_hero_header") {
                StatsEditorialOneShotHeroHeader(
                    group = group,
                    coverBitmap = bookCoverBitmap,
                    heroTheme = heroTheme,
                    sourceWDp = sourceWDp,
                    sourceHDp = sourceHDp,
                    targetWDp = bodyFixedWidthDp,
                    morphT = headerMorphT,
                    isDark = isDark,
                    heroDragModifier = heroDragModifier,
                ) {
                    StatsTodayMangaHeroCollapsedCaption(
                        group = group,
                        nowMillis = nowMillis,
                        palette = palette,
                        isDark = isDark,
                        heroTheme = heroTheme,
                        horizontalPaddingDp = 0.dp,
                        topPaddingDp = 0.dp,
                        bottomPaddingDp = 0.dp,
                    )
                }
            }

            item(key = "manga_body_top_spacer") {
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Pure #FFFFFF / #1C1C1E 2-column gallery of all bookmarked real manga pages.
            itemsIndexed(
                items = pageRows,
                key = { rowIdx, rowItems -> "manga_row_${rowIdx}_${rowItems.first().key}" },
            ) { rowIdx, rowItems ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                        .width(bodyFixedWidthDp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = if (rowIdx > 0) 14.dp else 0.dp,
                            ),
                    ) {
                        @Composable
                        fun MangaBookmarkTile(item: StatsAnnotationWallItem, modifier: Modifier) {
                            val pageNum = resolveMangaBookmarkDisplayPageNumber(item)
                            val progressPct = (item.progress * 100.0).roundToInt().coerceIn(0, 100)
                            var pageRect by remember(item.key) { mutableStateOf<Rect?>(null) }
                            val pageThumb by produceState<ImageBitmap?>(
                                initialValue = null,
                                item.book.id,
                                item.chapterIndex,
                                item.pageIndex,
                                resolveMangaBookmarkThumb,
                            ) {
                                if (resolveMangaBookmarkThumb != null) {
                                    value = withContext(Dispatchers.IO) {
                                        runCatching {
                                            resolveMangaBookmarkThumb(item.book, item.chapterIndex, item.pageIndex)
                                        }.getOrNull()
                                    }
                                }
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = modifier
                                    .graphicsLayer { alpha = bodyContentAlpha * slotAlphaProvider(item.key) }
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) pageRect = coords.unclippedBoundsInRoot()
                                    }
                                    .clip(AppleContinuousRoundedCornerShape(9.dp))
                                    .then(
                                        if (activeActionItemKey == item.key) {
                                            Modifier.background(
                                                if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .glassPressable(
                                        onClick = { onClickItem(item, pageRect, pageThumb) },
                                        shape = AppleContinuousRoundedCornerShape(9.dp),
                                        tier = GlassPressTier.Row,
                                        isDarkSurface = isDark,
                                        onLongPressStart = { onLongPressItem(item, pageRect) },
                                        longPressDelayMs = 360L,
                                    ),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(tileFixedWidthDp / 0.74f)
                                        .clip(AppleContinuousRoundedCornerShape(9.dp))
                                        .background(pagePlaceholderBg),
                                ) {
                                    StatsMangaRealPageImage(
                                        pageThumb = pageThumb,
                                        bookTitle = group.bookTitle,
                                        pageNumber = pageNum,
                                        secondaryText = secondaryText,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp),
                                ) {
                                    Text(
                                        text = formatMangaBookmarkPageLabel(item),
                                        color = primaryText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                    Text(
                                        text = "$progressPct%",
                                        color = subtleText,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                }
                            }
                        }

                        MangaBookmarkTile(item = rowItems[0], modifier = Modifier.weight(1f))
                        if (rowItems.size > 1) {
                            MangaBookmarkTile(item = rowItems[1], modifier = Modifier.weight(1f))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
