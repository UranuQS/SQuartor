package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicChapter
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

internal val DETAIL_DIRECTORY_HORIZONTAL_PAD = 20.dp
internal val DETAIL_DIRECTORY_COL_GAP = 9.dp

/**
 * Apple HIG Leading-Wall Dual-Tab Header Strip (`章节目录` | `吐槽`/`评论` + trailing `⇅ 正序/倒序`).
 *
 * Aligns the primary tab pair tightly on the leading `20.dp` wall and places the compact intrinsic-width
 * sort pill on the trailing `20.dp` wall. The single accent underline interpolates 1:1 with
 * [lowerPagerProgressProvider] during both finger drags and tab clicks.
 */
@Composable
internal fun OnlineDetailLowerTabHeader(
    isLightNovel: Boolean,
    showCommentsTab: Boolean,
    lowerPagerProgressProvider: () -> Float,
    rawChaptersCount: Int,
    chaptersCount: Int,
    reverseChapters: Boolean,
    reverseComments: Boolean,
    palette: AppPalette,
    accent: Color,
    dividerInk: Color,
    isDark: Boolean,
    suppressCloseHeroFlight: Boolean,
    detailContentRevealAlphaProvider: () -> Float,
    onDividerBottomInRootChanged: (Float) -> Unit,
    onSelectLowerTab: (Int) -> Unit,
    onToggleSortForTab: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val lowerTabBounds = remember(showCommentsTab, isLightNovel) {
        mutableStateMapOf<Int, Pair<Float, Float>>()
    }
    val progress by remember(showCommentsTab) {
        derivedStateOf {
            if (showCommentsTab) lowerPagerProgressProvider().coerceIn(0f, 1f) else 0f
        }
    }
    val visualTab = if (showCommentsTab && progress >= 0.5f) 1 else 0
    val chaptersTabColor = lerpColor(palette.text, palette.muted, progress)
    val commentsTabColor = lerpColor(palette.muted, palette.text, progress)
    val showSortPill = (visualTab == 0 && (if (isLightNovel) rawChaptersCount > 1 else chaptersCount > 1)) ||
        visualTab == 1
    val isReversedNow = if (visualTab == 0) reverseChapters else reverseComments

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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DETAIL_DIRECTORY_HORIZONTAL_PAD)
                .onGloballyPositioned { coords ->
                    onDividerBottomInRootChanged(coords.positionInRoot().y + coords.size.height.toFloat())
                },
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
                        val b0 = lowerTabBounds[0]
                        if (b0 != null && b0.second > 1f) {
                            val pNow = if (showCommentsTab) lowerPagerProgressProvider().coerceIn(0f, 1f) else 0f
                            val b1 = if (showCommentsTab) lowerTabBounds[1] ?: b0 else b0
                            val w0 = (b0.second * 0.66f).coerceIn(28.dp.toPx(), b0.second)
                            val l0 = b0.first + (b0.second - w0) * 0.5f
                            val w1 = (b1.second * 0.66f).coerceIn(24.dp.toPx(), b1.second)
                            val l1 = b1.first + (b1.second - w1) * 0.5f
                            val barLeft = l0 + (l1 - l0) * pNow
                            val barW = w0 + (w1 - w0) * pNow
                            val hPx = 2.6.dp.toPx()
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(barLeft, size.height - hPx),
                                size = Size(barW, hPx),
                                cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                            )
                        }
                    },
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .onPlaced { coords ->
                            lowerTabBounds[0] = coords.positionInParent().x to coords.size.width.toFloat()
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (visualTab != 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectLowerTab(0)
                            }
                        }
                        .padding(top = 4.dp, bottom = 11.dp),
                ) {
                    Text(
                        text = "章节目录",
                        color = chaptersTabColor,
                        fontSize = 16.sp,
                        fontWeight = if (progress < 0.5f) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }

                if (showCommentsTab) {
                    Spacer(modifier = Modifier.width(22.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .onPlaced { coords ->
                                lowerTabBounds[1] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (visualTab != 1) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectLowerTab(1)
                                }
                            }
                            .padding(top = 4.dp, bottom = 11.dp),
                    ) {
                        Text(
                            text = if (isLightNovel) "评论" else "吐槽",
                            color = commentsTabColor,
                            fontSize = 16.sp,
                            fontWeight = if (progress >= 0.5f) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (showSortPill) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .height(30.dp)
                            .glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSortForTab(visualTab)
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
    }
}

/**
 * Apple HIG Option A Chapter Filters (`单行本` / `连载话` compact soft pills + leading-aligned pure-text ranges).
 *
 * - Group row: compact intrinsic-width borderless soft pills aligned strictly on the leading `20.dp` wall.
 * - Range row: pure-text items aligned strictly on the leading `20.dp` wall using the exact same `12.5.sp`
 *   numeric size as the chapter tiles below, with natural `18.dp` breathing rhythm and zero duplicate underline.
 */
@Composable
internal fun OnlineDetailChapterFilterControls(
    chapterGroups: List<ComicChapterGroup>,
    safeGroupIdx: Int,
    totalRanges: Int,
    safeRangeIdx: Int,
    rangeLabels: List<String>,
    palette: AppPalette,
    canvasBg: Color,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    powerSave: Boolean,
    interactive: Boolean = true,
    onSelectGroup: (Int) -> Unit = {},
    onSelectRange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val hasGroups = chapterGroups.size >= 2
    val hasRanges = totalRanges > 1

    Column(modifier = modifier.fillMaxWidth()) {
        if (interactive) {
            AnimatedVisibility(
                visible = hasGroups,
                enter = squartorDirectoryExpandEnter(powerSave),
                exit = squartorDirectoryExpandExit(powerSave),
                modifier = Modifier.clipToBounds(),
            ) {
                OnlineDetailChapterGroupRow(
                    chapterGroups = chapterGroups,
                    safeGroupIdx = safeGroupIdx,
                    palette = palette,
                    accent = accent,
                    accentOnGlass = accentOnGlass,
                    isDark = isDark,
                    powerSave = powerSave,
                    interactive = true,
                    onSelectGroup = { gIdx ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectGroup(gIdx)
                    },
                )
            }
        } else if (hasGroups) {
            OnlineDetailChapterGroupRow(
                chapterGroups = chapterGroups,
                safeGroupIdx = safeGroupIdx,
                palette = palette,
                accent = accent,
                accentOnGlass = accentOnGlass,
                isDark = isDark,
                powerSave = true,
                interactive = false,
                onSelectGroup = {},
            )
        }

        if (hasRanges) {
            Spacer(modifier = Modifier.height(if (hasGroups) 8.dp else 10.dp))
            val rangeScrollState = rememberScrollState()
            val rangePairBounds = remember(safeGroupIdx, totalRanges, rangeLabels.size) {
                mutableStateMapOf<Int, Pair<Float, Float>>()
            }
            val rangePairs = remember(rangeLabels) { rangeLabels.chunked(2) }
            if (interactive) {
                LaunchedEffect(safeRangeIdx, rangePairs.size) {
                    if (rangeScrollState.maxValue <= 0) return@LaunchedEffect
                    val bounds = rangePairBounds[safeRangeIdx / 2] ?: return@LaunchedEffect
                    val viewport = rangeScrollState.viewportSize
                    if (viewport > 0) {
                        val target = (bounds.first + bounds.second * 0.5f - viewport * 0.5f)
                            .roundToInt()
                            .coerceIn(0, rangeScrollState.maxValue)
                        if (powerSave) {
                            rangeScrollState.scrollTo(target)
                        } else {
                            rangeScrollState.animateScrollTo(target)
                        }
                    }
                }
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val colW = ((maxWidth - DETAIL_DIRECTORY_HORIZONTAL_PAD * 2 - DETAIL_DIRECTORY_COL_GAP * 2) / 3f)
                    .coerceAtLeast(88.dp)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DETAIL_DIRECTORY_COL_GAP),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rangeScrollState, enabled = interactive)
                            .padding(horizontal = DETAIL_DIRECTORY_HORIZONTAL_PAD),
                    ) {
                        rangePairs.forEachIndexed { pairIdx, pair ->
                            val pairArrangement = if (pair.size >= 2) {
                                Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                            } else {
                                Arrangement.Start
                            }
                            Row(
                                horizontalArrangement = pairArrangement,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .widthIn(min = colW)
                                    .onPlaced { coords ->
                                        rangePairBounds[pairIdx] =
                                            coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .then(if (pair.size == 1) Modifier.padding(start = 11.dp) else Modifier),
                            ) {
                                pair.forEachIndexed { subIdx, label ->
                                    val rIdx = pairIdx * 2 + subIdx
                                    val isSel = rIdx == safeRangeIdx
                                    val targetColor = if (isSel) accentOnGlass else palette.muted
                                    val textColor = if (powerSave || !interactive) {
                                        targetColor
                                    } else {
                                        animateColorAsState(
                                            targetValue = targetColor,
                                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                            label = "detailRangeTextColor_$rIdx",
                                        ).value
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .height(28.dp)
                                            .then(
                                                if (interactive) {
                                                    Modifier.clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        if (rIdx != safeRangeIdx) {
                                                            haptics.performHapticFeedback(
                                                                HapticFeedbackType.TextHandleMove,
                                                            )
                                                            onSelectRange(rIdx)
                                                        }
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    ) {
                                        Text(
                                            text = label,
                                            color = textColor,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (rangeScrollState.canScrollForward) {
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
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun OnlineDetailChapterGroupRow(
    chapterGroups: List<ComicChapterGroup>,
    safeGroupIdx: Int,
    palette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    powerSave: Boolean,
    interactive: Boolean,
    onSelectGroup: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(11.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DETAIL_DIRECTORY_HORIZONTAL_PAD),
        ) {
            chapterGroups.forEachIndexed { gIdx, grp ->
                val isSel = gIdx == safeGroupIdx
                val targetBg = if (isSel) {
                    accent.copy(alpha = if (isDark) 0.18f else 0.13f)
                } else {
                    if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.048f)
                }
                val targetFg = if (isSel) accentOnGlass else palette.muted
                val bgColor = if (powerSave || !interactive) {
                    targetBg
                } else {
                    animateColorAsState(
                        targetValue = targetBg,
                        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
                        label = "detailGroupBg_$gIdx",
                    ).value
                }
                val fgColor = if (powerSave || !interactive) {
                    targetFg
                } else {
                    animateColorAsState(
                        targetValue = targetFg,
                        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
                        label = "detailGroupFg_$gIdx",
                    ).value
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(30.dp)
                        .then(
                            if (interactive) {
                                Modifier.glassPressable(
                                    onClick = {
                                        if (gIdx != safeGroupIdx) {
                                            onSelectGroup(gIdx)
                                        }
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(bgColor)
                        .padding(horizontal = 13.dp),
                ) {
                    Text(
                        text = grp.label.displayAppZh(),
                        color = fgColor,
                        style = opticalCenteredButtonTextStyle(
                            13.sp,
                            if (isSel) FontWeight.Bold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Side-by-side incoming Comments preview pane rendered ONLY while continuously swiping
 * or spring-gliding between `章节目录` and `吐槽`/`评论`.
 */
@Composable
internal fun OnlineDetailIncomingCommentsPreview(
    isLightNovel: Boolean,
    sourceKey: String,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    novelSourceUrl: String?,
    commentAnalysis: OnlineCommentThreadAnalysis,
    loading: Boolean,
    detailSettledForComments: Boolean,
    commentsLoading: Boolean,
    commentsError: String?,
    comicPalette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    dividerInk: Color,
    isDark: Boolean,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val displayedComments = commentAnalysis.displayedComments
    val isCommentsLoading = if (isLightNovel) {
        loading && !detailSettledForComments
    } else {
        commentsLoading || !detailSettledForComments
    }
    val activeCommentsError = if (isLightNovel) null else commentsError

    // Measure preview Column with unbounded height (clipped cleanly by parent `.clipToBounds()`)
    // so partially visible bottom comment rows never get squashed to 0px and pop in on LazyColumn handoff.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top, unbounded = true),
    ) {
        if (displayedComments.isEmpty()) {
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
                onRetry = {},
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            val previewCount = displayedComments.size.coerceAtMost(18)
            for (idx in 0 until previewCount) {
                val cm = displayedComments[idx]
                val parsed = commentAnalysis.parsedBodies.getOrNull(idx) ?: ParsedCommentBody(null, cm.content)
                val parentMatch = commentAnalysis.parentMatches.getOrNull(idx)
                OnlineComicCommentRowItem(
                    idx = idx,
                    cm = cm,
                    parsed = parsed,
                    parentMatch = parentMatch,
                    isHighlighted = false,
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
                    onJumpToParent = {},
                )
            }
        }
    }
}

/**
 * Side-by-side incoming Chapters preview pane rendered ONLY while continuously swiping
 * or spring-gliding back from `吐槽`/`评论` toward `章节目录`.
 */
@Composable
internal fun OnlineDetailIncomingChaptersPreview(
    isLightNovel: Boolean,
    chapterBodyState: String,
    summaryKey: String,
    chapterGroups: List<ComicChapterGroup>,
    safeGroupIdx: Int,
    totalRanges: Int,
    safeRangeIdx: Int,
    rangeLabels: List<String>,
    visibleChapterRows: List<List<VeneraComicChapter>>,
    novelSections: List<NovelDirectorySection>,
    chapterIndexLookup: Map<Pair<String, String>, Int>,
    effectiveCurrentChapterIndex: Int?,
    errorMsg: String?,
    palette: AppPalette,
    canvasBg: Color,
    accent: Color,
    accentOnGlass: Color,
    chipGlassBg: Color,
    rimCol: Color,
    tileCurrentFill: Color,
    tileActiveBg: Color,
    tileActiveBorder: Color,
    dividerInk: Color,
    isDark: Boolean,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top, unbounded = true),
    ) {
        if (!isLightNovel) {
            OnlineDetailChapterFilterControls(
                chapterGroups = chapterGroups,
                safeGroupIdx = safeGroupIdx,
                totalRanges = totalRanges,
                safeRangeIdx = safeRangeIdx,
                rangeLabels = rangeLabels,
                palette = palette,
                canvasBg = canvasBg,
                accent = accent,
                accentOnGlass = accentOnGlass,
                isDark = isDark,
                powerSave = powerSave,
                interactive = false,
            )
        }
        when {
            chapterBodyState != "ready" -> {
                when (chapterBodyState) {
                    "loading" -> {
                        if (isLightNovel) {
                            OnlineNovelDirectoryShimmerList(
                                palette = palette,
                                dividerColor = dividerInk,
                                powerSave = powerSave,
                                animateShimmer = false,
                            )
                        } else {
                            OnlineComicChapterShimmerGrid(
                                isDark = isDark,
                                powerSave = powerSave,
                                animateShimmer = false,
                            )
                        }
                    }

                    "error" -> {
                        Box(
                            contentAlignment = Alignment.Center,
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

            isLightNovel -> {
                val previewSections = novelSections.take(20)
                previewSections.forEachIndexed { secIndex, section ->
                    val activeInSection = effectiveCurrentChapterIndex?.let { curIdx ->
                        section.chapters.firstOrNull { it.second == curIdx }?.first
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DETAIL_DIRECTORY_HORIZONTAL_PAD, vertical = 14.dp),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = section.title.displayAppZh(),
                                color = palette.text,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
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
                            tint = palette.muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (secIndex < previewSections.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = dividerInk,
                            modifier = Modifier.padding(horizontal = DETAIL_DIRECTORY_HORIZONTAL_PAD),
                        )
                    }
                }
            }

            else -> {
                val previewRows = visibleChapterRows.take(24)
                previewRows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DETAIL_DIRECTORY_COL_GAP),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DETAIL_DIRECTORY_HORIZONTAL_PAD,
                                end = DETAIL_DIRECTORY_HORIZONTAL_PAD,
                                bottom = if (rowIdx < previewRows.lastIndex) DETAIL_DIRECTORY_COL_GAP else 0.dp,
                            ),
                    ) {
                        rowItems.forEach { ch ->
                            val resolvedChIdx = chapterIndexLookup[ch.id to ch.title] ?: ch.index
                            OnlineComicChapterTile(
                                ch = ch,
                                resolvedChIdx = resolvedChIdx,
                                summaryKey = summaryKey,
                                isCurrent = effectiveCurrentChapterIndex == resolvedChIdx,
                                heroSettled = true,
                                accentOnGlass = accentOnGlass,
                                textColorNormal = palette.text,
                                chipGlassBg = chipGlassBg,
                                rimCol = rimCol,
                                tileCurrentFill = tileCurrentFill,
                                tileActiveBg = tileActiveBg,
                                tileActiveBorder = tileActiveBorder,
                                heroAnnotationSlotAlpha = { 1f },
                                onMeasuredBounds = { _, _ -> },
                                onTileClick = { _, _, _ -> },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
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
    chapterGroups: List<ComicChapterGroup>,
    totalRanges: Int,
    rangeLabels: List<String>,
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
    lowerPagerOffsetXProvider: () -> Float,
    lowerRevealAlphaProvider: () -> Float,
    lowerBodyAlphaProvider: () -> Float,
    lowerBodyOffsetXProvider: () -> Float,
    palette: AppPalette,
    comicPalette: AppPalette,
    canvasBg: Color,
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
    onSelectGroup: (Int) -> Unit,
    onSelectRange: (Int) -> Unit,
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
                        .graphicsLayer {
                            alpha = lowerRevealAlphaProvider()
                            translationX = lowerPagerOffsetXProvider()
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
                        .graphicsLayer {
                            alpha = lowerRevealAlphaProvider()
                            translationX = lowerPagerOffsetXProvider()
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
                            .graphicsLayer {
                                alpha = lowerRevealAlphaProvider()
                                translationX = lowerPagerOffsetXProvider()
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
    } else {
        if (!isLightNovel) {
            item(key = "detail_chapter_filters") {
                OnlineDetailChapterFilterControls(
                    chapterGroups = chapterGroups,
                    safeGroupIdx = safeGroupIdx,
                    totalRanges = totalRanges,
                    safeRangeIdx = safeRangeIdx,
                    rangeLabels = rangeLabels,
                    palette = palette,
                    canvasBg = canvasBg,
                    accent = accent,
                    accentOnGlass = accentOnGlass,
                    isDark = isDark,
                    powerSave = powerSave,
                    interactive = true,
                    onSelectGroup = onSelectGroup,
                    onSelectRange = onSelectRange,
                    modifier = Modifier.graphicsLayer {
                        alpha = lowerRevealAlphaProvider()
                        translationX = lowerPagerOffsetXProvider()
                    },
                )
            }
        }
        if (chapterBodyState != "ready") {
            item(key = "detail_chapter_state_$chapterBodyState") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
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
                horizontalArrangement = Arrangement.spacedBy(DETAIL_DIRECTORY_COL_GAP),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = DETAIL_DIRECTORY_HORIZONTAL_PAD,
                        end = DETAIL_DIRECTORY_HORIZONTAL_PAD,
                        bottom = if (rowIdx < visibleChapterRows.lastIndex) DETAIL_DIRECTORY_COL_GAP else 0.dp,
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
}
