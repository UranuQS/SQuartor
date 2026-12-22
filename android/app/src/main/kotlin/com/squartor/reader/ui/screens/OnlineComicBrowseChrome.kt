package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraCategoryItem
import com.squartor.reader.comic.VeneraCategoryOptionGroup
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Inner 3-slot content for the 44dp Apple iOS 26 Liquid Glass Browse Capsule:
 * Clean single-layer layout (`⊞ 分类 ⌄  |  第 1 页 ⌄  |  下一页 ›`) with two hairline vertical
 * dividers, morphing shrink-back-to-text & landing rebound inertia on BOTH left (Category) and center (Page Jump)!
 */
@Composable
internal fun ComicPaginationBarInnerContent(
    currentPage: Int,
    maxPage: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    palette: AppPalette,
    categoryLabel: String = "分类",
    categoryActive: Boolean = false,
    categoryIsRanking: Boolean = false,
    leftVisibilityProvider: () -> Float = { 1f },
    centerVisibilityProvider: () -> Float = { 1f },
    onLeftPillPlaced: (Rect) -> Unit = {},
    onCategoryClick: () -> Unit,
    onNextPage: () -> Unit,
    onCenterPillPlaced: (Rect) -> Unit,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkGlass = !palette.isLight
    val accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f)
    val activeText = if (palette.isLight) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    val disabledText = palette.text.copy(alpha = if (palette.isLight) 0.28f else 0.30f)
    val dividerColor = palette.text.copy(alpha = if (palette.isLight) 0.13f else 0.16f)
    val canGoNext = hasNextPage && !isLoading
    val canJumpPage = currentPage > 1 || hasNextPage || (maxPage != null && maxPage > 1)
    val pageLabel = if (maxPage != null && maxPage > 1) "第 $currentPage / $maxPage 页" else "第 $currentPage 页"
    val leftTint = if (categoryActive) accentTint else activeText

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
    ) {
        // Left: `⊞ 分类 ⌄` (or active category/ranking label, morphing seamlessly with VitroGlassMorphingPanel!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onLeftPillPlaced(coords.boundsInRoot())
                }
                .graphicsLayer {
                    alpha = leftVisibilityProvider().coerceIn(0f, 1f)
                }
                .glassPressable(
                    onClick = onCategoryClick,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                )
                .padding(horizontal = 6.dp),
        ) {
            Icon(
                imageVector = if (categoryIsRanking) SquartorIcons.LocalFireDepartment else SquartorIcons.GridView,
                contentDescription = "分类",
                tint = leftTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = categoryLabel,
                color = leftTint,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
                imageVector = SquartorIcons.ChevronDown,
                contentDescription = null,
                tint = leftTint.copy(alpha = 0.72f),
                modifier = Modifier.size(15.dp),
            )
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Center: Clean borderless `第 X 页 ⌄` quick page-jump trigger (NO nested grey box!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1.36f)
                .fillMaxHeight()
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onCenterPillPlaced(coords.boundsInRoot())
                }
                .graphicsLayer {
                    alpha = centerVisibilityProvider().coerceIn(0f, 1f)
                }
                .glassPressable(
                    onClick = onCenterClick,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    enabled = canJumpPage,
                    isDarkSurface = isDarkGlass,
                ),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading,
                enter = androidx.compose.animation.expandHorizontally(
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                ) + fadeIn(tween(durationMillis = 140)),
                exit = androidx.compose.animation.shrinkHorizontally(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                ) + fadeOut(tween(durationMillis = 140)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassActivityIndicator(
                        color = accentTint,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
            }
            Text(
                text = pageLabel,
                color = if (canJumpPage) accentTint else disabledText,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    13.sp,
                    if (canJumpPage) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (canJumpPage) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = SquartorIcons.ChevronDown,
                    contentDescription = "快速跳页",
                    tint = accentTint.copy(alpha = 0.78f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Right: `下一页 ›`
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .glassPressable(
                    onClick = onNextPage,
                    enabled = canGoNext,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                ),
        ) {
            Text(
                text = "下一页",
                color = if (canGoNext) activeText else disabledText,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = SquartorIcons.ChevronRight,
                contentDescription = "下一页",
                tint = if (canGoNext) activeText else disabledText,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * Scheme 3A — 44dp Apple iOS 26 Liquid Glass Browse Capsule (`⊞ 分类 ⌄ | 第 1 页 ⌄ | 下一页 ›`),
 * matching Shelf's 44dp segmented capsule height & isolated Vitro backdrop architecture 1:1.
 */
@Composable
internal fun ComicLiquidPaginationBar(
    currentPage: Int,
    maxPage: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    palette: AppPalette,
    backdrop: com.squartor.reader.ui.glass.GlassSceneBackdrop?,
    suspendBlur: Boolean,
    categoryLabel: String = "分类",
    categoryActive: Boolean = false,
    categoryIsRanking: Boolean = false,
    leftVisibilityProvider: () -> Float = { 1f },
    centerVisibilityProvider: () -> Float = { 1f },
    onLeftPillPlaced: (Rect) -> Unit = {},
    onCategoryClick: () -> Unit,
    onNextPage: () -> Unit,
    onCenterPillPlaced: (Rect) -> Unit,
    onCenterClick: () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val isolatedTrackBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(44.dp),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = isolatedTrackBackdrop)
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = isolatedTrackBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    suspendVitroBlur = suspendBlur,
                    showFingerHighlight = false,
                ),
        )
        ComicPaginationBarInnerContent(
            currentPage = currentPage,
            maxPage = maxPage,
            hasNextPage = hasNextPage,
            isLoading = isLoading,
            palette = palette,
            categoryLabel = categoryLabel,
            categoryActive = categoryActive,
            categoryIsRanking = categoryIsRanking,
            leftVisibilityProvider = leftVisibilityProvider,
            centerVisibilityProvider = centerVisibilityProvider,
            onLeftPillPlaced = onLeftPillPlaced,
            onCategoryClick = onCategoryClick,
            onNextPage = onNextPage,
            onCenterPillPlaced = onCenterPillPlaced,
            onCenterClick = onCenterClick,
        )
    }
}

/**
 * Scheme A High-Frost Tabbed Category & Ranking Liquid Glass panel hosted inside [VitroGlassMorphingPanel]:
 * - Top row: Spring-gliding segmented rail (`排行` | `主题`) + right-aligned `✦ 发现` reset pill;
 * - Ranking Tab: Directly renders the source's dynamic `optionList` (Komiic `月/综合`, JM `总/月/周/日排行`,
 *   CopyManga `男频/女频 + 上升最快/最近7天/最近30天/总榜单`), zero extra 3rd row on the main grid!
 * - Theme Tab: High-contrast elevated white/frosted 4-column tag chips (+ active theme sort options if any).
 * - Tapping any item immediately applies and shrinks the panel cleanly back into the left-slot anchor text!
 */
@Composable
internal fun OnlineComicCategoryMorphPanelContent(
    source: VeneraSourceRecord,
    schema: VeneraCategorySchema?,
    isLoadingSchema: Boolean,
    activeCategory: ActiveTagCategoryState?,
    palette: AppPalette,
    accentTint: Color,
    onDismiss: () -> Unit,
    onSelectDefaultExplore: () -> Unit,
    onSelectRankingWithOptions: (rankingItem: VeneraCategoryItem?, isDedicated: Boolean, selectedOptions: List<String>) -> Unit,
    onSelectCategoryItem: (item: VeneraCategoryItem, selectedOptions: List<String>?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val t2sEnabled = LocalReadingStyle.current.convertAppTraditionalToSimplified
    val colors = rememberAppleCategorySheetColors(palette = palette, accentTint = accentTint)
    val shimmerShape = remember { RoundedCornerShape(14.dp) }

    val promotedRankingItem = remember(schema) {
        schema?.parts?.firstNotNullOfOrNull { part ->
            part.items.firstOrNull { isRankingLabel(it.label) || isRankingLabel(it.displayLabel) }
        }
    }
    val hasRankingEntry = promotedRankingItem != null || schema?.supportsDedicatedRanking == true
    val isDedicatedRanking = promotedRankingItem == null && schema?.supportsDedicatedRanking == true
    val rankingOptionGroups = remember(schema, promotedRankingItem, isDedicatedRanking) {
        when {
            promotedRankingItem != null -> schema?.activeOptionGroupsFor(promotedRankingItem.label).orEmpty()
            isDedicatedRanking && schema.rankingOptions.isNotEmpty() ->
                listOf(VeneraCategoryOptionGroup(options = schema.rankingOptions))
            else -> emptyList()
        }
    }
    val remainingParts = remember(schema, promotedRankingItem) {
        schema?.parts?.mapNotNull { part ->
            val filtered = if (promotedRankingItem != null) {
                part.items.filterNot { it.label == promotedRankingItem.label && it.param == promotedRankingItem.param }
            } else {
                part.items
            }
            if (filtered.isEmpty()) null else part.copy(items = filtered)
        }.orEmpty()
    }
    val hasThemeParts = remainingParts.isNotEmpty()
    val isDefaultActive = activeCategory == null
    val isRankingActive = activeCategory != null && (
        activeCategory.isDedicatedRanking ||
            (promotedRankingItem != null && activeCategory.category == promotedRankingItem.label)
        )
    val activeThemeCat = activeCategory?.takeIf { !isRankingActive && it.sourceKey == source.key }

    var selectedTab by remember(source.key, hasRankingEntry, hasThemeParts) {
        mutableIntStateOf(
            when {
                activeThemeCat != null && hasThemeParts -> 1
                hasRankingEntry -> 0
                else -> 1
            },
        )
    }
    LaunchedEffect(activeCategory?.category, hasRankingEntry, hasThemeParts) {
        if (activeThemeCat != null && hasThemeParts) {
            selectedTab = 1
        } else if (isRankingActive && hasRankingEntry) {
            selectedTab = 0
        }
    }

    val currentRankingSelectedOpts = remember(activeCategory, isRankingActive, rankingOptionGroups) {
        if (isRankingActive && activeCategory.selectedOptions.size == rankingOptionGroups.size) {
            activeCategory.selectedOptions
        } else {
            rankingOptionGroups.map { it.options.firstOrNull()?.value.orEmpty() }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        AnimatedContent(
            targetState = isLoadingSchema,
            transitionSpec = {
                (fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(160, easing = FastOutSlowInEasing)))
                    .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
                        tween(220, easing = FastOutSlowInEasing)
                    })
            },
            label = "comicCatSchemaCrossfade",
        ) { loadingSchema ->
        if (loadingSchema) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = APPLE_SHEET_CONTENT_TOP_PADDING_DP,
                        bottom = 18.dp,
                    ),
            ) {
                repeat(4) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        repeat(2) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = shimmerShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val effectiveTab = when {
                hasRankingEntry && hasThemeParts -> selectedTab
                hasRankingEntry -> 0
                else -> 1
            }
            AnimatedContent(
                targetState = effectiveTab,
                transitionSpec = {
                    (fadeIn(tween(150, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(110, easing = FastOutSlowInEasing)))
                        .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
                            tween(200, easing = FastOutSlowInEasing)
                        })
                },
                label = "catPanelTabContent",
            ) { tab ->
                val tabScrollState = rememberScrollState()
                val tabOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 456.dp)
                        .clipToBounds()
                        .scrollEdgeVeil(
                            spec = ScrollEdgeTokens.TocSheet,
                            enableTop = tabScrollState.canScrollBackward,
                            enableBottom = tabScrollState.canScrollForward,
                            topFadeEndOverride = APPLE_SHEET_VEIL_TOP_END_DP,
                            enabled = true,
                        ),
                ) {
                    CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (tabScrollState.maxValue > 0) tabOverscrollMod else Modifier)
                                .verticalScroll(tabScrollState)
                                .padding(
                                    start = 14.dp,
                                    end = 14.dp,
                                    top = APPLE_SHEET_CONTENT_TOP_PADDING_DP,
                                    bottom = 20.dp,
                                ),
                        ) {
                            if (tab == 0 && hasRankingEntry) {
                                if (rankingOptionGroups.isNotEmpty()) {
                                    rankingOptionGroups.forEachIndexed { groupIdx, group ->
                                        if (group.options.isEmpty()) return@forEachIndexed
                                        val selectedVal = currentRankingSelectedOpts.getOrNull(groupIdx)
                                        val sectionLabel = when {
                                            rankingOptionGroups.size == 1 -> "榜单维度"
                                            group.options.size == 2 && group.options.any { it.text.contains("男") || it.text.contains("女") } -> "频道"
                                            groupIdx == 0 && group.options.size <= 3 -> "频道"
                                            else -> "榜单维度"
                                        }
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleSheetSectionLabel(text = sectionLabel, colors = colors)
                                            if (group.options.size == 2) {
                                                AppleBinarySegmentedRow(
                                                    options = group.options,
                                                    selectedPredicate = { it.value == selectedVal },
                                                    labelOf = { it.text.displayAppZh(t2sEnabled) },
                                                    colors = colors,
                                                    onSelect = { opt ->
                                                        val nextOpts = currentRankingSelectedOpts.toMutableList()
                                                        if (groupIdx in nextOpts.indices) {
                                                            nextOpts[groupIdx] = opt.value
                                                        }
                                                        onSelectRankingWithOptions(
                                                            promotedRankingItem,
                                                            isDedicatedRanking,
                                                            nextOpts,
                                                        )
                                                    },
                                                )
                                            } else {
                                                AppleInsetGroupedTwoColList(
                                                    items = group.options,
                                                    isSelected = { opt -> isRankingActive && opt.value == selectedVal },
                                                    labelOf = { it.text.displayAppZh(t2sEnabled) },
                                                    colors = colors,
                                                    onClick = { opt ->
                                                        val nextOpts = currentRankingSelectedOpts.toMutableList()
                                                        if (groupIdx in nextOpts.indices) {
                                                            nextOpts[groupIdx] = opt.value
                                                        }
                                                        onSelectRankingWithOptions(
                                                            promotedRankingItem,
                                                            isDedicatedRanking,
                                                            nextOpts,
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    val launchShape = remember { RoundedCornerShape(18.dp) }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .clip(launchShape)
                                            .background(colors.cardBg, launchShape)
                                            .glassPressable(
                                                onClick = {
                                                    onSelectRankingWithOptions(
                                                        promotedRankingItem,
                                                        isDedicatedRanking,
                                                        emptyList(),
                                                    )
                                                },
                                                shape = launchShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                isDarkSurface = colors.isDark,
                                            ),
                                    ) {
                                        Icon(
                                            imageVector = SquartorIcons.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = colors.accentTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "进入${promotedRankingItem?.displayLabel?.displayAppZh() ?: "排行榜"}",
                                            color = if (isRankingActive) colors.accentTint else colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            } else if (hasThemeParts) {
                                if (activeThemeCat != null && activeThemeCat.optionGroups.isNotEmpty()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        AppleSheetSectionLabel(
                                            text = "当前「${activeThemeCat.displayLabel.displayAppZh()}」筛选",
                                            colors = colors,
                                        )
                                        activeThemeCat.optionGroups.forEachIndexed { gIdx, grp ->
                                            val curVal = activeThemeCat.selectedOptions.getOrNull(gIdx)
                                            AppleCompactFilterPillRow(
                                                options = grp.options,
                                                isSelected = { it.value == curVal },
                                                labelOf = { it.text.displayAppZh(t2sEnabled) },
                                                colors = colors,
                                                onSelect = { opt ->
                                                    val nextOpts = activeThemeCat.selectedOptions.toMutableList()
                                                    if (gIdx in nextOpts.indices) nextOpts[gIdx] = opt.value
                                                    onSelectCategoryItem(
                                                        VeneraCategoryItem(
                                                            label = activeThemeCat.category,
                                                            displayLabel = activeThemeCat.displayLabel,
                                                            param = activeThemeCat.param,
                                                        ),
                                                        nextOpts,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }

                                remainingParts.forEach { part ->
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (part.name.isNotBlank() && (remainingParts.size > 1 || part.name.displayAppZh() != "主题")) {
                                            AppleSheetSectionLabel(
                                                text = part.name.displayAppZh(),
                                                colors = colors,
                                            )
                                        }
                                        AppleInsetGroupedTwoColList(
                                            items = part.items,
                                            isSelected = { item -> activeThemeCat != null && activeThemeCat.category == item.label },
                                            labelOf = { it.displayLabel.displayAppZh(t2sEnabled) },
                                            colors = colors,
                                            onClick = { item -> onSelectCategoryItem(item, null) },
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "当前书源未提供分类目录",
                                    color = colors.textMuted,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // Floating transparent header sitting above the scrollEdgeVeil viewport (1:1 ReaderTocPanel)
        AppleSheetFloatingHeaderOverlay(
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (!isDefaultActive) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .height(30.dp)
                            .then(
                                if (!colors.isDark) {
                                    Modifier.shadow(
                                        elevation = 1.5.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.06f),
                                        spotColor = Color.Black.copy(alpha = 0.10f),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clip(CircleShape)
                            .background(colors.closeBg, CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDefaultExplore()
                            }
                            .padding(horizontal = 11.dp),
                    ) {
                        Text(
                            text = "恢复发现",
                            color = colors.accentTint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                    }
                }

                if (hasRankingEntry && hasThemeParts) {
                    AppleSheetSegmentedControl(
                        labels = listOf("排行", "主题"),
                        selectedIndex = selectedTab,
                        colors = colors,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    Text(
                        text = source.name.displayAppZh(),
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = if (!isDefaultActive) 76.dp else 4.dp, end = 42.dp),
                    )
                }

                AppleSheetCloseButton(
                    colors = colors,
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}
