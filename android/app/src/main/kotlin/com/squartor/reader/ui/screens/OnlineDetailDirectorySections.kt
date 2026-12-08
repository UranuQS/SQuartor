package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.OnlineNovelDetails
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.squartorDirectoryChevronSpring
import com.squartor.reader.ui.glass.squartorDirectoryExpandEnter
import com.squartor.reader.ui.glass.squartorDirectoryExpandExit
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Inline Dual-Tab Header Strip (`章节目录` | `吐槽`/`评论`), sort pill (`正序`/`倒序`),
 * Comic volume/serial group pills (`单行本` / `连载话`), and spring-gliding underline range selector.
 */
@Composable
internal fun OnlineDetailLowerTabHeader(
    summaryKey: String,
    isLightNovel: Boolean,
    showCommentsTab: Boolean,
    activeLowerTab: Int,
    effectiveLowerTab: Int,
    rawChaptersCount: Int,
    chaptersCount: Int,
    effectiveCommentCount: Int,
    reverseChapters: Boolean,
    reverseComments: Boolean,
    chapterGroups: List<ComicChapterGroup>,
    safeGroupIdx: Int,
    totalRanges: Int,
    safeRangeIdx: Int,
    rangeLabels: List<String>,
    palette: AppPalette,
    canvasBg: Color,
    accent: Color,
    accentOnGlass: Color,
    dividerInk: Color,
    rimCol: Color,
    isDark: Boolean,
    powerSave: Boolean,
    suppressCloseHeroFlight: Boolean,
    detailContentRevealAlphaProvider: () -> Float,
    onSelectLowerTab: (Int) -> Unit,
    onToggleSort: () -> Unit,
    onSelectGroup: (Int) -> Unit,
    onSelectRange: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current

    val lowerTabBounds = remember(summaryKey, showCommentsTab) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val lowerIndLeft = remember(summaryKey) { Animatable(0f) }
    val lowerIndWidth = remember(summaryKey) { Animatable(0f) }
    var lowerIndInit by remember(summaryKey) { mutableStateOf(false) }

    LaunchedEffect(effectiveLowerTab, showCommentsTab, powerSave) {
        snapshotFlow { lowerTabBounds[effectiveLowerTab] }.collectLatest { bounds ->
            if (bounds == null || bounds.second <= 0f) return@collectLatest
            val (tLeft, tW) = bounds
            val barW = (tW * 0.66f).coerceIn(28f, tW)
            val barLeft = tLeft + (tW - barW) * 0.5f
            if (!lowerIndInit || powerSave) {
                lowerIndLeft.snapTo(barLeft)
                lowerIndWidth.snapTo(barW)
                lowerIndInit = true
            } else {
                coroutineScope {
                    launch {
                        lowerIndLeft.animateTo(barLeft, spring(dampingRatio = 0.76f, stiffness = 440f))
                    }
                    launch {
                        lowerIndWidth.animateTo(barW, spring(dampingRatio = 0.76f, stiffness = 440f))
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .graphicsLayer {
                if (suppressCloseHeroFlight) {
                    alpha = 1f
                    translationY = 0f
                } else {
                    val ca = detailContentRevealAlphaProvider()
                    alpha = ca
                    translationY = (1f - ca) * 24f
                }
            },
    ) {
        // Dual-Tab Bar integrated directly into the hairline divider below 「继续阅读」
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            color = dividerInk,
                            start = Offset(0f, size.height - 0.5.dp.toPx()),
                            end = Offset(size.width, size.height - 0.5.dp.toPx()),
                            strokeWidth = 0.8.dp.toPx(),
                        )
                        if (lowerIndInit && lowerIndWidth.value > 1f) {
                            val hPx = 2.6.dp.toPx()
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(lowerIndLeft.value, size.height - hPx),
                                size = Size(lowerIndWidth.value, hPx),
                                cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                            )
                        }
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .onPlaced { coords ->
                            lowerTabBounds[0] = coords.positionInParent().x to coords.size.width.toFloat()
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (activeLowerTab != 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectLowerTab(0)
                            }
                        }
                        .padding(top = 4.dp, bottom = 11.dp),
                ) {
                    Text(
                        text = "章节目录",
                        color = if (effectiveLowerTab == 0) palette.text else palette.muted,
                        fontSize = 16.sp,
                        fontWeight = if (effectiveLowerTab == 0) FontWeight.Bold else FontWeight.Medium,
                    )
                    if (rawChaptersCount > 0) {
                        Text(
                            text = "$rawChaptersCount",
                            color = if (effectiveLowerTab == 0) accentOnGlass else palette.muted.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (showCommentsTab) {
                    Spacer(modifier = Modifier.width(22.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .onPlaced { coords ->
                                lowerTabBounds[1] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (activeLowerTab != 1) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectLowerTab(1)
                                }
                            }
                            .padding(top = 4.dp, bottom = 11.dp),
                    ) {
                        Text(
                            text = if (isLightNovel) "评论" else "吐槽",
                            color = if (effectiveLowerTab == 1) palette.text else palette.muted,
                            fontSize = 16.sp,
                            fontWeight = if (effectiveLowerTab == 1) FontWeight.Bold else FontWeight.Medium,
                        )
                        if (effectiveCommentCount > 0) {
                            Text(
                                text = "$effectiveCommentCount",
                                color = if (effectiveLowerTab == 1) accentOnGlass else palette.muted.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                val showSortPill = (effectiveLowerTab == 0 && (if (isLightNovel) rawChaptersCount > 1 else chaptersCount > 1)) ||
                    effectiveLowerTab == 1
                if (showSortPill) {
                    val isReversedNow = if (effectiveLowerTab == 0) reverseChapters else reverseComments
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .height(30.dp)
                            .glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSort()
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = null,
                                isInteractive = false,
                                showContrastBorder = false,
                                shadowScale = 0.40f,
                                showFingerHighlight = false,
                            )
                            .padding(horizontal = 11.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.8f),
                                modifier = Modifier.size(13.5.dp),
                            )
                            Text(
                                text = if (isReversedNow) "倒序" else "正序",
                                color = palette.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        if (!isLightNovel && effectiveLowerTab == 0) {
            // Scheme 2A: Auto-detected `单行本 · N` / `连载话 · M` type pills wrapped in smooth AnimatedVisibility
            // so chapter shimmer never jumps/flashes downward when details arrive!
            AnimatedVisibility(
                visible = chapterGroups.size >= 2,
                enter = squartorDirectoryExpandEnter(powerSave),
                exit = squartorDirectoryExpandExit(powerSave),
                modifier = Modifier.clipToBounds(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        chapterGroups.forEachIndexed { gIdx, grp ->
                            val isSel = gIdx == safeGroupIdx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(32.dp)
                                    .glassPressable(
                                        onClick = {
                                            if (gIdx != safeGroupIdx) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectGroup(gIdx)
                                            }
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(
                                        if (isSel) {
                                            accent.copy(alpha = if (isDark) 0.22f else 0.14f)
                                        } else {
                                            if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.055f)
                                        },
                                    )
                                    .border(
                                        width = if (isSel) 1.dp else 0.8.dp,
                                        color = if (isSel) {
                                            accent.copy(alpha = if (isDark) 0.52f else 0.38f)
                                        } else {
                                            rimCol
                                        },
                                        shape = CircleShape,
                                    )
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = grp.label.displayAppZh(),
                                    color = if (isSel) accentOnGlass else palette.muted,
                                    style = opticalCenteredButtonTextStyle(
                                        12.5.sp,
                                        if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Minimal Feathered Underline Range Selector with Real First-Last Labels & Spring-Gliding Indicator!
            if (totalRanges > 1) {
                Spacer(modifier = Modifier.height(14.dp))
                val rangeScrollState = rememberScrollState()
                val rangeTabBounds = remember(safeGroupIdx, totalRanges, reverseChapters) {
                    mutableStateMapOf<Int, Pair<Float, Float>>()
                }
                val indLeftAnim = remember(summaryKey, safeGroupIdx, reverseChapters) { Animatable(0f) }
                val indWidthAnim = remember(summaryKey, safeGroupIdx, reverseChapters) { Animatable(0f) }
                var indInitialized by remember(summaryKey, safeGroupIdx, reverseChapters) { mutableStateOf(false) }

                LaunchedEffect(safeRangeIdx, safeGroupIdx, totalRanges, reverseChapters, powerSave) {
                    snapshotFlow { rangeTabBounds[safeRangeIdx] }.collectLatest { bounds ->
                        if (bounds == null || bounds.second <= 0f) return@collectLatest
                        val (targetLeft, targetW) = bounds
                        val barW = (targetW * 0.62f).coerceIn(22f, targetW)
                        val barLeft = targetLeft + (targetW - barW) * 0.5f
                        if (!indInitialized || powerSave) {
                            indLeftAnim.snapTo(barLeft)
                            indWidthAnim.snapTo(barW)
                            indInitialized = true
                        } else {
                            coroutineScope {
                                launch {
                                    indLeftAnim.animateTo(
                                        targetValue = barLeft,
                                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                    )
                                }
                                launch {
                                    indWidthAnim.animateTo(
                                        targetValue = barW,
                                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                    )
                                }
                            }
                        }
                        val viewport = rangeScrollState.viewportSize
                        if (viewport > 0) {
                            val centerTarget = (targetLeft + targetW * 0.5f - viewport * 0.5f)
                                .roundToInt()
                                .coerceIn(0, rangeScrollState.maxValue)
                            rangeScrollState.animateScrollTo(centerTarget)
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rangeScrollState)
                            .padding(horizontal = 20.dp)
                            .drawBehind {
                                if (indInitialized && indWidthAnim.value > 1f) {
                                    val hPx = 2.6.dp.toPx()
                                    val yPx = size.height - hPx
                                    drawRoundRect(
                                        color = accent,
                                        topLeft = Offset(indLeftAnim.value, yPx),
                                        size = Size(indWidthAnim.value, hPx),
                                        cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                                    )
                                }
                            },
                    ) {
                        rangeLabels.forEachIndexed { rIdx, rangeLabel ->
                            val isSel = rIdx == safeRangeIdx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .onPlaced { coords ->
                                        rangeTabBounds[rIdx] = coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectRange(rIdx)
                                    }
                                    .padding(bottom = 8.dp),
                            ) {
                                Text(
                                    text = rangeLabel,
                                    color = if (isSel) accentOnGlass else palette.muted,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(28.dp)
                            .height(28.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, canvasBg),
                                ),
                            ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

/**
 * Virtualized lower body items inside Detail's `LazyColumn`:
 * - Comments tab (`吐槽` / `评论`)
 * - Loading / Error / Empty states
 * - Light Novel frameless multi-volume curtain + virtualized tail directory
 * - Comic virtualized 3-column chapter tile rows
 */
internal fun LazyListScope.onlineDetailLowerBodyItems(
    effectiveLowerTab: Int,
    chapterBodyState: String,
    isLightNovel: Boolean,
    summaryKey: String,
    sourceKey: String,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    novelSourceUrl: String? = null,
    novelDetails: OnlineNovelDetails?,
    novelSections: List<NovelDirectorySection> = emptyList(),
    novelComments: List<VeneraComicComment>,
    commentsList: List<VeneraComicComment>,
    commentAnalysis: OnlineCommentThreadAnalysis,
    highlightedCommentIdx: Int,
    onJumpToParentComment: (Int) -> Unit,
    reverseComments: Boolean,
    loading: Boolean,
    detailSettledForComments: Boolean,
    commentsLoading: Boolean,
    commentsLoadingMore: Boolean,
    commentsError: String?,
    commentsLoadMoreError: String? = null,
    commentsPage: Int,
    commentsMaxPage: Int,
    errorMsg: String?,
    heroOpenSettled: Boolean,
    reverseChapters: Boolean,
    expandedNovelSectionIds: Set<String>,
    everExpandedNovelSectionIds: Set<String> = emptySet(),
    onToggleNovelSectionExpanded: (String, Boolean) -> Unit,
    effectiveCurrentChapterIndex: Int?,
    actionBusy: Boolean,
    visibleChapterRows: List<List<VeneraComicChapter>>,
    safeGroupIdx: Int,
    safeRangeIdx: Int,
    chapterIndexLookup: Map<Pair<String, String>, Int>,
    chapterTileBoundsMap: HashMap<Int, Rect>,
    heroAnnotationSlotAlpha: (String) -> Float,
    lowerSwipeModifier: Modifier,
    lowerBodyAlphaProvider: () -> Float,
    lowerBodyOffsetXProvider: () -> Float,
    palette: AppPalette,
    comicPalette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    ctaInk: Color,
    chipGlassBg: Color,
    rimCol: Color,
    tileCurrentFill: Color,
    tileActiveBg: Color,
    tileActiveBorder: Color,
    dividerInk: Color,
    isDark: Boolean,
    powerSave: Boolean,
    onRetryDetail: () -> Unit,
    onRetryComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onStartReading: (Int, Rect?, AnnotationHeroCardSpec?) -> Unit,
) {
    if (effectiveLowerTab == 1) {
        val displayedComments = commentAnalysis.displayedComments
        val isCommentsLoading = if (isLightNovel) {
            loading && !detailSettledForComments
        } else {
            commentsLoading || !detailSettledForComments
        }
        val activeCommentsError = if (isLightNovel) null else commentsError
        val hasMoreComments = if (isLightNovel) false else (commentsPage < commentsMaxPage)
        if (displayedComments.isEmpty()) {
            item(key = "detail_comments_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(lowerSwipeModifier)
                        .graphicsLayer {
                            alpha = lowerBodyAlphaProvider()
                            translationX = lowerBodyOffsetXProvider()
                        },
                ) {
                    OnlineComicCommentsNonListState(
                        loading = isCommentsLoading,
                        errorMsg = activeCommentsError,
                        emptyLabel = if (isLightNovel) "暂无评论" else "暂无吐槽",
                        palette = comicPalette,
                        accent = accent,
                        accentOnGlass = accentOnGlass,
                        isDark = isDark,
                        powerSave = powerSave,
                        dividerColor = dividerInk,
                        onRetry = onRetryComments,
                    )
                }
            }
        } else {
            item(key = "detail_comments_top_pad") {
                Spacer(modifier = Modifier.height(10.dp))
            }
            val sortTag = if (reverseComments) "r" else "f"
            itemsIndexed(
                items = displayedComments,
                key = { idx, cm -> "detail_comment_${sortTag}_${idx}_${cm.id}" },
                contentType = { _, _ -> "detail_comment_row" },
            ) { idx, cm ->
                val parsed = commentAnalysis.parsedBodies.getOrNull(idx) ?: ParsedCommentBody(null, cm.content)
                val parentMatch = commentAnalysis.parentMatches.getOrNull(idx)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(lowerSwipeModifier)
                        .graphicsLayer {
                            alpha = lowerBodyAlphaProvider()
                            translationX = lowerBodyOffsetXProvider()
                        },
                ) {
                    OnlineComicCommentRowItem(
                        idx = idx,
                        cm = cm,
                        parsed = parsed,
                        parentMatch = parentMatch,
                        isHighlighted = highlightedCommentIdx == idx,
                        showBottomDivider = idx < displayedComments.lastIndex,
                        sourceKey = sourceKey,
                        repo = repo,
                        novelRepo = if (isLightNovel) novelRepo else null,
                        novelSourceUrl = if (isLightNovel) novelSourceUrl else null,
                        palette = comicPalette,
                        accent = accent,
                        accentOnGlass = accentOnGlass,
                        isDark = isDark,
                        dividerColor = dividerInk,
                        onJumpToParent = onJumpToParentComment,
                    )
                }
            }
            if (hasMoreComments) {
                item(key = "detail_comments_load_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(lowerSwipeModifier)
                            .graphicsLayer {
                                alpha = lowerBodyAlphaProvider()
                                translationX = lowerBodyOffsetXProvider()
                            },
                    ) {
                        OnlineComicCommentsLoadMoreFooter(
                            loadingMore = if (isLightNovel) false else commentsLoadingMore,
                            loadMoreError = if (isLightNovel) null else commentsLoadMoreError,
                            palette = comicPalette,
                            accent = accent,
                            accentOnGlass = accentOnGlass,
                            isDark = isDark,
                            onLoadMore = onLoadMoreComments,
                        )
                    }
                }
            } else {
                item(key = "detail_comments_bottom_pad") {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    } else if (chapterBodyState != "ready") {
        item(key = "detail_chapter_state_$chapterBodyState") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(lowerSwipeModifier)
                    .graphicsLayer {
                        alpha = lowerBodyAlphaProvider()
                        translationX = lowerBodyOffsetXProvider()
                    },
            ) {
                when (chapterBodyState) {
                    "loading" -> {
                        if (isLightNovel) {
                            OnlineNovelDirectoryShimmerList(
                                palette = palette,
                                dividerColor = dividerInk,
                                powerSave = powerSave,
                                animateShimmer = heroOpenSettled && !powerSave,
                            )
                        } else {
                            OnlineComicChapterShimmerGrid(
                                isDark = isDark,
                                powerSave = powerSave,
                                animateShimmer = heroOpenSettled && !powerSave,
                            )
                        }
                    }

                    "error" -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                        ) {
                            Text(
                                text = errorMsg ?: "加载失败",
                                color = palette.muted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(36.dp)
                                    .glassPressable(
                                        onClick = onRetryDetail,
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f))
                                    .padding(horizontal = 18.dp),
                            ) {
                                Text(
                                    text = "重新加载",
                                    color = ctaInk,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    else -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                        ) {
                            Text(
                                text = if (isLightNovel) {
                                    "该条目暂无在线章节目录（部分文库本条目仅含元数据或离线包，可切换「网络小说」分类或其它书源阅读）"
                                } else {
                                    "点击「开始阅读」直接进入正文"
                                },
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    } else if (isLightNovel) {
        // Light Novel Frameless Single-Column Collapsible Volume/Section Directory
        // Strict UI_DESIGN_SPEC §11 compliance: spring height curtain (first 24 chapters) +
        // LazyColumn animateItem placement for mega-volume virtualization + 0°↔180° chevron spring rotation.
        // Pre-partitioned in caller remember() and skips unused AnimatedVisibility/animate*AsState
        // machines on untouched collapsed volumes to eliminate Frame-0 hero launch hitching!
        val resolvedNovelSections = novelSections.ifEmpty {
            partitionNovelDirectory(novelDetails?.chapters.orEmpty(), reverseChapters)
        }
        val curtainLimit = 24
        resolvedNovelSections.forEachIndexed { secIndex, section ->
            val isExpanded = section.id in expandedNovelSectionIds
            val hasInteracted = isExpanded || section.id in everExpandedNovelSectionIds
            val activeInSection = effectiveCurrentChapterIndex?.let { curIdx ->
                section.chapters.firstOrNull { it.second == curIdx }?.first
            }
            val curtainChapters = if (section.chapters.size <= curtainLimit) {
                section.chapters
            } else {
                section.chapters.take(curtainLimit)
            }
            val tailChapters = if (section.chapters.size > curtainLimit) {
                section.chapters.drop(curtainLimit)
            } else {
                emptyList()
            }
            val isLastSection = secIndex == resolvedNovelSections.lastIndex

            item(key = "ln_sec_hdr_${section.id}") {
                val haptics = LocalHapticFeedback.current
                val chevronRotAnim = remember(section.id) { Animatable(if (isExpanded && !hasInteracted) 180f else 0f) }
                LaunchedEffect(isExpanded, powerSave) {
                    val target = if (isExpanded) 180f else 0f
                    if (chevronRotAnim.value != target) {
                        if (powerSave) {
                            chevronRotAnim.snapTo(target)
                        } else {
                            chevronRotAnim.animateTo(
                                targetValue = target,
                                animationSpec = squartorDirectoryChevronSpring(powerSave = false),
                            )
                        }
                    }
                }
                val chevronRotation = chevronRotAnim.value
                val chevronFraction = (chevronRotation / 180f).coerceIn(0f, 1f)
                val chevronTint = androidx.compose.ui.graphics.lerp(palette.muted, accentOnGlass, chevronFraction)
                val collapsedDividerAlpha = if (!isLastSection) (1f - chevronFraction) else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = lowerBodyAlphaProvider()
                            translationX = lowerBodyOffsetXProvider()
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleNovelSectionExpanded(section.id, !isExpanded)
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = section.title.displayAppZh(),
                                color = palette.text,
                                fontSize = 14.5.sp,
                                fontWeight = if (isExpanded) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subLine = buildString {
                                append("${section.chapters.size} 章")
                                if (activeInSection != null) {
                                    append(" · 上次读到：")
                                    append(activeInSection.title.displayAppZh())
                                }
                            }
                            Text(
                                text = subLine,
                                color = if (activeInSection != null) accentOnGlass.copy(alpha = 0.86f) else palette.muted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = chevronTint,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                    if (!isLastSection) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = dividerInk,
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .graphicsLayer { alpha = collapsedDividerAlpha },
                        )
                    }
                }
            }

            if (hasInteracted) {
                item(key = "ln_sec_curtain_${section.id}") {
                    // Start from false on first interaction so the VERY FIRST expand glides open
                    // smoothly via the spring curtain instead of flashing in statically!
                    val curtainVisibleState = remember(section.id) { MutableTransitionState(false) }
                    curtainVisibleState.targetState = isExpanded
                    AnimatedVisibility(
                        visibleState = curtainVisibleState,
                        enter = squartorDirectoryExpandEnter(powerSave),
                        exit = squartorDirectoryExpandExit(powerSave),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .graphicsLayer {
                                alpha = lowerBodyAlphaProvider()
                                translationX = lowerBodyOffsetXProvider()
                            },
                    ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        curtainChapters.forEach { (chapter, readableIdx) ->
                            OnlineNovelDirectoryChapterRow(
                                chapter = chapter,
                                readableIdx = readableIdx,
                                isCurrent = effectiveCurrentChapterIndex == readableIdx,
                                isDark = isDark,
                                palette = palette,
                                accentOnGlass = accentOnGlass,
                                enabled = !actionBusy,
                                onClick = { onStartReading(readableIdx, null, null) },
                            )
                        }
                        if (tailChapters.isEmpty() && !isLastSection) {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = dividerInk,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            }

            if (isExpanded && tailChapters.isNotEmpty()) {
                items(
                    items = tailChapters,
                    key = { (ch, rIdx) -> "ln_ch_${section.id}_${rIdx}_${ch.url.hashCode()}" },
                ) { (chapter, readableIdx) ->
                    OnlineNovelDirectoryChapterRow(
                        chapter = chapter,
                        readableIdx = readableIdx,
                        isCurrent = effectiveCurrentChapterIndex == readableIdx,
                        isDark = isDark,
                        palette = palette,
                        accentOnGlass = accentOnGlass,
                        enabled = !actionBusy,
                        onClick = { onStartReading(readableIdx, null, null) },
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = if (powerSave) null else tween(200),
                                fadeOutSpec = if (powerSave) null else tween(160),
                                placementSpec = null,
                            )
                            .graphicsLayer {
                                alpha = lowerBodyAlphaProvider()
                                translationX = lowerBodyOffsetXProvider()
                            },
                    )
                }
                if (!isLastSection) {
                    item(key = "ln_sec_div_${section.id}") {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = dividerInk,
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                                .graphicsLayer {
                                    alpha = lowerBodyAlphaProvider()
                                    translationX = lowerBodyOffsetXProvider()
                                },
                        )
                    }
                }
            }
        }
    } else {
        // Virtualized 3-column chapter rows: composes ONLY the ~3-4 visible rows (9-12 tiles)
        // instead of all 50 tiles at once (~5x smaller tree, ~5x faster disposal & freeze!).
        itemsIndexed(
            items = visibleChapterRows,
            key = { rowIdx, _ -> "ch_row_${safeGroupIdx}_${safeRangeIdx}_${reverseChapters}_$rowIdx" },
        ) { rowIdx, rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(lowerSwipeModifier)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        bottom = if (rowIdx < visibleChapterRows.lastIndex) 9.dp else 0.dp,
                    )
                    .graphicsLayer {
                        alpha = lowerBodyAlphaProvider()
                        translationX = lowerBodyOffsetXProvider()
                    },
            ) {
                rowItems.forEach { ch ->
                    val resolvedChIdx = chapterIndexLookup[ch.id to ch.title] ?: ch.index
                    key("${ch.id}_$resolvedChIdx") {
                        OnlineComicChapterTile(
                            ch = ch,
                            resolvedChIdx = resolvedChIdx,
                            summaryKey = summaryKey,
                            isCurrent = effectiveCurrentChapterIndex == resolvedChIdx,
                            heroSettled = heroOpenSettled,
                            accentOnGlass = accentOnGlass,
                            textColorNormal = palette.text,
                            chipGlassBg = chipGlassBg,
                            rimCol = rimCol,
                            tileCurrentFill = tileCurrentFill,
                            tileActiveBg = tileActiveBg,
                            tileActiveBorder = tileActiveBorder,
                            heroAnnotationSlotAlpha = heroAnnotationSlotAlpha,
                            onMeasuredBounds = { idx, bounds ->
                                chapterTileBoundsMap[idx] = bounds
                            },
                            onTileClick = { chIdx, rect, spec ->
                                onStartReading(chIdx, rect, spec)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
