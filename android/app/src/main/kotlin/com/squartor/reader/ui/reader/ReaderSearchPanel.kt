package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookSearchHit
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark

private sealed interface SearchResultRowItem {
    val key: String

    data class ChapterHeader(
        val chapterIndex: Int,
        val chapterTitle: String,
        val hitCount: Int,
    ) : SearchResultRowItem {
        override val key: String = "ch_$chapterIndex"
    }

    data class HitEntry(
        val hit: BookSearchHit,
        val flatIndex: Int,
        val isFirstInChapter: Boolean,
        val isLastInChapter: Boolean,
    ) : SearchResultRowItem {
        override val key: String = "hit_${hit.chapterIndex}_${hit.charOffset}_$flatIndex"
    }
}

private fun stripSearchEllipsis(raw: String): String =
    raw.replace("...", "").replace("…", "").replace('\n', ' ').replace('\r', ' ')

@Composable
internal fun ReaderSearchOverlaySheet(
    query: String,
    onQueryChange: (String) -> Unit,
    hits: List<BookSearchHit>,
    isSearching: Boolean,
    searchedChapters: Int,
    totalChapters: Int,
    activeHitIndex: Int,
    palette: AppPalette,
    readerPalette: ReaderPalette,
    style: ReadingStyle,
    backdrop: GlassSceneBackdrop?,
    isInteractive: Boolean = true,
    onSelectHit: (BookSearchHit, Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = remember(palette, readerPalette, style.readerOverlayOpacity) {
        ReaderGlassColors.from(palette, readerPalette, style.readerOverlayOpacity)
    }
    val selectedAccent = remember(palette.primary, glass.dark) {
        resolveReaderCrispAccent(palette, glass.dark)
    }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val sheetShape = RoundedCornerShape(28.dp)

    LaunchedEffect(isInteractive) {
        if (isInteractive && query.isEmpty()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val groupedRows = remember(hits) {
        if (hits.isEmpty()) {
            emptyList()
        } else {
            val out = ArrayList<SearchResultRowItem>(hits.size + 16)
            var idx = 0
            while (idx < hits.size) {
                val chapterIdx = hits[idx].chapterIndex
                val chapterTitle = hits[idx].chapterTitle.ifBlank { "第 ${chapterIdx + 1} 章" }
                var end = idx
                while (end < hits.size && hits[end].chapterIndex == chapterIdx) {
                    end++
                }
                out.add(
                    SearchResultRowItem.ChapterHeader(
                        chapterIndex = chapterIdx,
                        chapterTitle = chapterTitle,
                        hitCount = end - idx,
                    ),
                )
                for (k in idx until end) {
                    out.add(
                        SearchResultRowItem.HitEntry(
                            hit = hits[k],
                            flatIndex = k,
                            isFirstInChapter = k == idx,
                            isLastInChapter = k == end - 1,
                        ),
                    )
                }
                idx = end
            }
            out
        }
    }

    val pulseAlpha = if (isInteractive && isSearching) {
        val transition = rememberInfiniteTransition(label = "searchPulseDot")
        val a by transition.animateFloat(
            initialValue = 0.30f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 680, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "searchPulseAlpha",
        )
        a
    } else {
        0f
    }

    Box(
        modifier = modifier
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
            .clip(sheetShape),
    ) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalKyantBackdrop provides null,
            LocalGlassSurfaceDark provides glass.dark,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Body: Full-bleed under floating search header so ScrollEdgeTokens.TocSheet fades content
                // cleanly BEHIND the header (8dp..74dp) instead of creating a faded void below the header.
                when {
                    query.isBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = 62.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = SquartorIcons.Search,
                                    contentDescription = null,
                                    tint = glass.muted.copy(alpha = 0.65f),
                                    modifier = Modifier.size(30.dp),
                                )
                                Text(
                                    text = "输入关键词即可流式检索全书内容",
                                    color = glass.muted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    hits.isEmpty() && isSearching -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = 62.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val progressText = if (totalChapters > 0) {
                                "正在检索第 ${searchedChapters.coerceIn(0, totalChapters)} / $totalChapters 章"
                            } else {
                                "正在检索全书"
                            }
                            Text(
                                text = progressText,
                                color = glass.muted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                            )
                        }
                    }

                    hits.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = 62.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "未找到与「$query」相关的内容",
                                color = glass.muted,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    else -> {
                        val cardRadius = 18.dp
                        val cardFullShape = remember { RoundedCornerShape(cardRadius) }
                        val cardTopShape = remember { RoundedCornerShape(topStart = cardRadius, topEnd = cardRadius) }
                        val cardBottomShape = remember { RoundedCornerShape(bottomStart = cardRadius, bottomEnd = cardRadius) }
                        LazyColumn(
                            state = listState,
                            flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 64.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdgeVeil(
                                    spec = ScrollEdgeTokens.TocSheet,
                                    enableTop = listState.canScrollBackward,
                                    enableBottom = listState.canScrollForward,
                                    enabled = true,
                                ),
                        ) {
                            items(groupedRows, key = { it.key }) { item ->
                                when (item) {
                                    is SearchResultRowItem.ChapterHeader -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
                                        ) {
                                            Text(
                                                text = item.chapterTitle,
                                                color = glass.muted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${item.hitCount} 处",
                                                color = glass.subtle,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }

                                    is SearchResultRowItem.HitEntry -> {
                                        val isActive = item.flatIndex == activeHitIndex
                                        val segmentShape = when {
                                            item.isFirstInChapter && item.isLastInChapter -> cardFullShape
                                            item.isFirstInChapter -> cardTopShape
                                            item.isLastInChapter -> cardBottomShape
                                            else -> RectangleShape
                                        }
                                        val beforeClean = stripSearchEllipsis(item.hit.beforeText)
                                        val matchClean = stripSearchEllipsis(item.hit.matchText)
                                        val afterClean = stripSearchEllipsis(item.hit.afterText)
                                        val annotated = remember(beforeClean, matchClean, afterClean, selectedAccent, glass.text) {
                                            buildAnnotatedString {
                                                withStyle(SpanStyle(color = glass.text.copy(alpha = 0.78f))) {
                                                    append(beforeClean)
                                                }
                                                withStyle(
                                                    SpanStyle(
                                                        color = selectedAccent,
                                                        fontWeight = FontWeight.Bold,
                                                        background = if (glass.dark) {
                                                            Color.White.copy(alpha = 0.11f)
                                                        } else {
                                                            Color.Black.copy(alpha = 0.06f)
                                                        },
                                                    ),
                                                ) {
                                                    append(matchClean)
                                                }
                                                withStyle(SpanStyle(color = glass.text.copy(alpha = 0.78f))) {
                                                    append(afterClean)
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(segmentShape)
                                                .background(glass.solidCard),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .glassPressable(
                                                        onClick = { onSelectHit(item.hit, item.flatIndex) },
                                                        shape = RectangleShape,
                                                        tier = GlassPressTier.Row,
                                                        haptic = HapticFeedbackType.TextHandleMove,
                                                        isDarkSurface = glass.dark,
                                                        scaleOnPress = false,
                                                    )
                                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                            ) {
                                                Text(
                                                    text = annotated,
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 20.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (isActive) {
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Icon(
                                                        imageVector = SquartorIcons.Check,
                                                        contentDescription = "当前命中",
                                                        tint = selectedAccent,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                            if (!item.isFirstInChapter) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp)
                                                        .height(0.5.dp)
                                                        .background(glass.solidHairline),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating compact borderless search bar overlaying top edge (aligned with Toc / BookInfo)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)
                        .height(44.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .glassPressable(
                                onClick = onClose,
                                shape = CircleShape,
                                tier = GlassPressTier.Orb,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "关闭搜索",
                            )
                            .clip(CircleShape)
                            .background(glass.solidOrb),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.ChevronLeft,
                            contentDescription = null,
                            tint = glass.text,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(glass.solidCard)
                            .padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Search,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                color = glass.text,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(selectedAccent),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = "搜索全书内容",
                                            color = glass.muted.copy(alpha = 0.72f),
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )

                        if (isSearching) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(selectedAccent.copy(alpha = pulseAlpha)),
                            )
                        }

                        if (query.isNotEmpty() && (hits.isNotEmpty() || !isSearching)) {
                            Spacer(modifier = Modifier.width(6.dp))
                            val countLabel = when {
                                hits.isEmpty() -> "0"
                                activeHitIndex in hits.indices -> "${activeHitIndex + 1}/${hits.size}"
                                else -> "${hits.size}"
                            }
                            Text(
                                text = countLabel,
                                color = if (hits.isNotEmpty()) selectedAccent else glass.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }

                        if (query.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .glassPressable(
                                        onClick = { onQueryChange("") },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        haptic = HapticFeedbackType.TextHandleMove,
                                        isDarkSurface = glass.dark,
                                        contentDescription = "清除搜索词",
                                    )
                                    .clip(CircleShape),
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
        }
    }
}

internal fun Modifier.horizontalRightEdgeFadeMask(): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val fadePx = minOf(28.dp.toPx(), w * 0.18f)
            val startStop = ((w - fadePx) / w).coerceIn(0.65f, 1f)
            val maskBrush = Brush.horizontalGradient(
                0f to Color.Black,
                startStop to Color.Black,
                1f to Color.Transparent,
            )
            onDrawWithContent {
                drawContent()
                drawRect(
                    brush = maskBrush,
                    blendMode = BlendMode.DstIn,
                )
            }
        }
