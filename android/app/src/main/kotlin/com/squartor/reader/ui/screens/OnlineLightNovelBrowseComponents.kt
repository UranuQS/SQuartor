package com.squartor.reader.ui.screens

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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoExploreKind
import com.squartor.reader.novel.OnlineNovelChapter
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.horizontalScrollEdgeBlurFade
import com.squartor.reader.ui.glass.unifiedScrollEdgeBlurFade
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Light Novel Category Panel rendered inside the shared Liquid Glass `VitroGlassMorphingPanel`
 * (`⊞ 分类 ⌄`), strictly unified 1:1 with [OnlineComicCategoryMorphPanelContent] & UI_DESIGN_SPEC
 * §5.5 / §6.5 / §7 / §10.1:
 * - Zero nested grey box grids: adaptive `FlowRow` pure-typography borderless `CircleShape` pills
 *   (only the selected chip carries tinted pill fill + `0.9.dp` hairline accent border).
 * - Zero `CompositingStrategy.Offscreen + BlendMode.DstIn` inside Vitro Glass: group tab bar uses
 *   AGSL `horizontalScrollEdgeBlurFade` (`CompositingStrategy.Auto`) and content uses §7
 *   `unifiedScrollEdgeBlurFade` with `rememberScrollState()` scoped inside `AnimatedContent`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineNovelCategoryMorphPanelContent(
    sourceName: String,
    kinds: List<LegadoExploreKind>,
    selectedKindIdx: Int,
    isLoading: Boolean,
    palette: AppPalette,
    accentTint: Color,
    onSelectKind: (Int) -> Unit,
    kindsError: String? = null,
    kindsRequiresLogin: Boolean = false,
    onRetry: (() -> Unit)? = null,
    onOpenLogin: (() -> Unit)? = null,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val haptics = LocalHapticFeedback.current
    val t2sEnabled = LocalReadingStyle.current.convertAppTraditionalToSimplified
    val density = LocalDensity.current
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    val chipFillIdle = if (isDark) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.055f)
    val chipFillActive = accentTint.copy(alpha = if (isDark) 0.22f else 0.14f)
    val chipBorderActive = accentTint.copy(alpha = if (isDark) 0.48f else 0.36f)
    val chipTextIdle = if (isDark) Color(0xFFEEF1F8) else Color(0xFF1F222A)

    val orderedGroups = remember(kinds) {
        val map = LinkedHashMap<String, MutableList<Pair<Int, LegadoExploreKind>>>()
        kinds.forEachIndexed { index, kind ->
            val g = kind.group.trim()
            map.getOrPut(g) { ArrayList() }.add(index to kind)
        }
        val entries = map.entries.toList()
        val publicGroups = entries.filterNot { (_, list) ->
            list.isNotEmpty() && list.all { LegadoBookSource.isAccountExploreKind(it.second) }
        }
        val accountGroups = entries.filter { (_, list) ->
            list.isNotEmpty() && list.all { LegadoBookSource.isAccountExploreKind(it.second) }
        }
        publicGroups + accountGroups
    }
    val exploreMatrix = remember(kinds, t2sEnabled) {
        extractNovelExploreMatrix(kinds, t2sEnabled)
    }
    val useGroupTabs = exploreMatrix == null && kinds.isNotEmpty() && orderedGroups.size > 1 && orderedGroups.any { it.key.isNotEmpty() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        if (!useGroupTabs && exploreMatrix == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            color = dividerColor,
                            start = Offset(0f, size.height - 0.5.dp.toPx()),
                            end = Offset(size.width, size.height - 0.5.dp.toPx()),
                            strokeWidth = 0.7.dp.toPx(),
                        )
                    }
                    .padding(top = 4.dp, bottom = 11.dp),
            ) {
                Text(
                    text = "${sourceName.displayAppZh(t2sEnabled)} · 分类",
                    color = chipTextIdle,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (kinds.isNotEmpty()) {
                    Text(
                        text = "${kinds.size} 项",
                        color = palette.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (isLoading && kinds.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        repeat(4) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp),
                            )
                        }
                    }
                }
            }
        } else if (kinds.isEmpty()) {
            val emptyMessage = when {
                !kindsError.isNullOrBlank() -> kindsError
                kindsRequiresLogin -> "该书源需要登录账号或验证后才可获取分类"
                else -> "当前书源未提供分类发现，请使用右上角搜索"
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = emptyMessage,
                    color = if (kindsRequiresLogin || !kindsError.isNullOrBlank()) palette.text.copy(alpha = 0.84f) else palette.muted,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
                if (onRetry != null || (kindsRequiresLogin && onOpenLogin != null)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onRetry != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(chipFillIdle)
                                    .clickable { onRetry() }
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "重新获取",
                                    color = chipTextIdle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (kindsRequiresLogin && onOpenLogin != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(chipFillActive)
                                    .border(0.8.dp, chipBorderActive, CircleShape)
                                    .clickable { onOpenLogin() }
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "登录 / 同步 Cookie",
                                    color = accentTint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        } else if (exploreMatrix != null) {
            // Plan A: Auto-detected 2D Matrix (`Partition × Sort`, e.g. ESJ Zone) —
            // 1-tap instant refresh for both partitions & sorts, zero redundant slide animation!
            val activePartIdx = exploreMatrix.partitions.indexOfFirst { (_, list) ->
                list.any { it.first == selectedKindIdx }
            }.takeIf { it >= 0 } ?: 0
            val activeSortIdx = exploreMatrix.partitions.getOrNull(activePartIdx)?.second
                ?.indexOfFirst { it.first == selectedKindIdx }
                ?.takeIf { it >= 0 } ?: 0
            val isInStandalone = exploreMatrix.standaloneKinds.any { it.first == selectedKindIdx }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "分区",
                        color = palette.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (exploreMatrix.standaloneKinds.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            exploreMatrix.standaloneKinds.take(2).forEach { (idx, kind) ->
                                val stSelected = idx == selectedKindIdx
                                Text(
                                    text = "${kind.title.displayAppZh(t2sEnabled)} ›",
                                    color = if (stSelected) accentTint else accentTint.copy(alpha = 0.86f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectKind(idx)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                // Tier 1: Partitions (single tap immediately applies with current sort!)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    exploreMatrix.partitions.forEachIndexed { pIdx, (partTitle, list) ->
                        val selected = !isInStandalone && pIdx == activePartIdx
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 52.dp)
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(if (selected) chipFillActive else chipFillIdle, CircleShape)
                                .then(
                                    if (selected) Modifier.border(0.9.dp, chipBorderActive, CircleShape) else Modifier,
                                )
                                .glassPressable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val targetKindIdx = list.getOrNull(activeSortIdx)?.first ?: list.first().first
                                        onSelectKind(targetKindIdx)
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                )
                                .padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = partTitle.displayAppZh(t2sEnabled),
                                color = if (selected) accentTint else chipTextIdle.copy(alpha = 0.88f),
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(dividerColor),
                )

                Text(
                    text = "排序",
                    color = palette.muted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                // Tier 2: Sort options in tidy 4-column rows (e.g. 8 items -> 2 balanced rows of 4)
                val activePartList = exploreMatrix.partitions.getOrNull(activePartIdx)?.second.orEmpty()
                val sortRows = remember(exploreMatrix.sortLabels) {
                    exploreMatrix.sortLabels.withIndex().toList().chunked(4)
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    sortRows.forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            rowItems.forEach { (sIdx, sortLabel) ->
                                val selected = !isInStandalone && sIdx == activeSortIdx
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) chipFillActive else chipFillIdle, CircleShape)
                                        .then(
                                            if (selected) Modifier.border(0.9.dp, chipBorderActive, CircleShape) else Modifier,
                                        )
                                        .glassPressable(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val targetKindIdx = activePartList.getOrNull(sIdx)?.first ?: return@glassPressable
                                                onSelectKind(targetKindIdx)
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .padding(horizontal = 4.dp),
                                ) {
                                    Text(
                                        text = sortLabel,
                                        color = if (selected) accentTint else chipTextIdle.copy(alpha = 0.86f),
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (rowItems.size < 4) {
                                repeat(4 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val activeGroupIndexFromSelection = remember(orderedGroups, selectedKindIdx) {
                orderedGroups.indexOfFirst { (_, list) -> list.any { it.first == selectedKindIdx } }
                    .takeIf { it >= 0 } ?: 0
            }
            var selectedGroupTabIdx by remember(sourceName, orderedGroups.size) {
                mutableIntStateOf(activeGroupIndexFromSelection)
            }
            LaunchedEffect(activeGroupIndexFromSelection) {
                selectedGroupTabIdx = activeGroupIndexFromSelection
            }
            val safeGroupIdx = selectedGroupTabIdx.coerceIn(0, (orderedGroups.size - 1).coerceAtLeast(0))

            if (useGroupTabs) {
                val groupBarScroll = rememberScrollState()
                var barViewportWidthPx by remember { mutableIntStateOf(0) }
                val tabBoundsPx = remember(sourceName, orderedGroups.size) {
                    mutableStateMapOf<Int, Pair<Float, Float>>()
                }
                val indLeft = remember(sourceName, orderedGroups.size) { Animatable(0f) }
                val indWidth = remember(sourceName, orderedGroups.size) { Animatable(0f) }
                var indInitialized by remember(sourceName, orderedGroups.size) { mutableStateOf(false) }

                val leftFadeStrength by animateFloatAsState(
                    targetValue = if (groupBarScroll.canScrollBackward) 1f else 0f,
                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                    label = "novelCatGroupLeftFade",
                )
                val rightFadeStrength by animateFloatAsState(
                    targetValue = if (groupBarScroll.canScrollForward) 1f else 0f,
                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                    label = "novelCatGroupRightFade",
                )
                LaunchedEffect(safeGroupIdx, powerSave) {
                    snapshotFlow { tabBoundsPx[safeGroupIdx] }.collectLatest { bounds ->
                        if (bounds == null || bounds.second <= 0f) return@collectLatest
                        val (tLeft, tW) = bounds
                        val barW = (tW * 0.68f).coerceIn(22f, tW)
                        val barLeft = tLeft + (tW - barW) * 0.5f
                        if (!indInitialized || powerSave) {
                            indLeft.snapTo(barLeft)
                            indWidth.snapTo(barW)
                            indInitialized = true
                        } else {
                            coroutineScope {
                                launch { indLeft.animateTo(barLeft, spring(dampingRatio = 0.78f, stiffness = 460f)) }
                                launch { indWidth.animateTo(barW, spring(dampingRatio = 0.78f, stiffness = 460f)) }
                            }
                        }
                    }
                }
                LaunchedEffect(safeGroupIdx, barViewportWidthPx) {
                    val bounds = tabBoundsPx[safeGroupIdx] ?: return@LaunchedEffect
                    if (barViewportWidthPx <= 0) return@LaunchedEffect
                    val leftPx = bounds.first.toInt()
                    val widthPx = bounds.second.toInt()
                    val centerOffset = (leftPx + widthPx / 2 - barViewportWidthPx / 2)
                        .coerceIn(0, groupBarScroll.maxValue)
                    val safeMarginPx = with(density) { 24.dp.roundToPx() }
                    val visibleStart = groupBarScroll.value + safeMarginPx
                    val visibleEnd = groupBarScroll.value + barViewportWidthPx - safeMarginPx
                    if (leftPx < visibleStart || leftPx + widthPx > visibleEnd) {
                        groupBarScroll.animateScrollTo(centerOffset)
                    }
                }

                // Level-1 Borderless Underline Group Tab Bar (1:1 OnlineComicCategoryMorphPanelContent
                // & UI_DESIGN_SPEC §6.4 / §6.5 — safe AGSL horizontal fade, zero Offscreen DstIn!)
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { barViewportWidthPx = it.width }
                            .drawBehind {
                                drawLine(
                                    color = dividerColor,
                                    start = Offset(0f, size.height - 0.5.dp.toPx()),
                                    end = Offset(size.width, size.height - 0.5.dp.toPx()),
                                    strokeWidth = 0.7.dp.toPx(),
                                )
                            }
                            .horizontalScrollEdgeBlurFade(
                                enableLeft = true,
                                enableRight = true,
                                leftSpan = 22.dp,
                                rightSpan = 26.dp,
                                maxBlur = 5.dp,
                                leftStrengthProvider = { leftFadeStrength },
                                rightStrengthProvider = { rightFadeStrength },
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(groupBarScroll)
                                .drawBehind {
                                    if (indInitialized && indWidth.value > 1f) {
                                        val hPx = 2.4.dp.toPx()
                                        drawRoundRect(
                                            color = accentTint,
                                            topLeft = Offset(indLeft.value, size.height - hPx),
                                            size = Size(indWidth.value, hPx),
                                            cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                                        )
                                    }
                                },
                        ) {
                            orderedGroups.forEachIndexed { gIdx, (groupTitle, list) ->
                                val isGroupSelected = gIdx == safeGroupIdx
                                val containsActiveKind = list.any { it.first == selectedKindIdx }
                                val tabLabel = groupTitle.ifBlank { "分类" }.displayAppZh(t2sEnabled)
                                val tabTextColor by animateColorAsState(
                                    targetValue = when {
                                        isGroupSelected -> palette.text
                                        containsActiveKind -> accentTint.copy(alpha = 0.88f)
                                        else -> palette.muted
                                    },
                                    animationSpec = tween(durationMillis = 160),
                                    label = "novelCatTabTextColor",
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            tabBoundsPx[gIdx] = coords.positionInParent().x to coords.size.width.toFloat()
                                        }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (list.size == 1) {
                                                onSelectKind(list[0].first)
                                            } else {
                                                selectedGroupTabIdx = gIdx
                                            }
                                        }
                                        .padding(top = 4.dp, bottom = 11.dp),
                                ) {
                                    Text(
                                        text = tabLabel,
                                        color = tabTextColor,
                                        fontSize = 14.5.sp,
                                        fontWeight = if (isGroupSelected) FontWeight.Bold else FontWeight.Medium,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                    )
                                    if (containsActiveKind && !isGroupSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(accentTint),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            AnimatedContent(
                targetState = if (useGroupTabs) safeGroupIdx else -1,
                transitionSpec = {
                    val dir = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { (it * 0.14f * dir).roundToInt() } +
                        fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { (-it * 0.10f * dir).roundToInt() } +
                            fadeOut(tween(130)))
                },
                label = "novelCatGroupSlide",
            ) { groupTabTarget ->
                val targetGroups = if (useGroupTabs && groupTabTarget in orderedGroups.indices) {
                    listOf(orderedGroups[groupTabTarget])
                } else {
                    orderedGroups
                }
                val tabScrollState = rememberScrollState()
                val tabOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                val topEdgeStrength by animateFloatAsState(
                    targetValue = if (tabScrollState.canScrollBackward) 1f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "novelCatTopEdgeStrength",
                )
                val bottomEdgeStrength by animateFloatAsState(
                    targetValue = if (tabScrollState.canScrollForward) 1f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "novelCatBottomEdgeStrength",
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 264.dp)
                                .clipToBounds()
                                .unifiedScrollEdgeBlurFade(
                                    enableTop = true,
                                    topFadeStart = ScrollEdgeTokens.SheetTop.topFadeStart,
                                    topFadeEnd = 30.dp,
                                    enableBottom = true,
                                    bottomFadeSpan = ScrollEdgeTokens.SheetTop.bottomFadeSpan,
                                    bottomFadeInset = ScrollEdgeTokens.SheetTop.bottomFadeInset,
                                    maxBlur = ScrollEdgeTokens.SheetTop.maxBlur,
                                    enabled = true,
                                    topStrengthProvider = { topEdgeStrength },
                                    bottomStrengthProvider = { bottomEdgeStrength },
                                    keepEffectMounted = true,
                                )
                                .then(if (tabScrollState.maxValue > 0) tabOverscrollMod else Modifier)
                                .verticalScroll(tabScrollState)
                                .padding(top = 6.dp, bottom = 12.dp),
                        ) {
                            targetGroups.forEachIndexed { grpIdx, (groupTitle, entries) ->
                                if (grpIdx > 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.6.dp)
                                            .background(dividerColor),
                                    )
                                }
                                val displayEntries = remember(entries, t2sEnabled) {
                                    entries.map { (idx, kind) -> idx to kind.title.displayAppZh(t2sEnabled) }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!useGroupTabs && groupTitle.isNotEmpty()) {
                                        Text(
                                            text = groupTitle.displayAppZh(t2sEnabled),
                                            color = palette.muted,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    // Adaptive pure-typography FlowRow (1:1 OnlineComicBrowseChrome.kt:1125):
                                    // borderless CircleShape pills with zero heavy grey boxes and zero truncation.
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        displayEntries.forEach { (idx, displayTitle) ->
                                            val selected = idx == selectedKindIdx
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .defaultMinSize(minWidth = 54.dp)
                                                    .height(34.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (selected) {
                                                            Modifier
                                                                .background(chipFillActive, CircleShape)
                                                                .border(0.9.dp, chipBorderActive, CircleShape)
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .glassPressable(
                                                        onClick = { onSelectKind(idx) },
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .padding(horizontal = 11.dp),
                                            ) {
                                                Text(
                                                    text = displayTitle,
                                                    color = if (selected) accentTint else chipTextIdle.copy(alpha = 0.88f),
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class NovelExploreMatrix(
    val partitions: List<Pair<String, List<Pair<Int, LegadoExploreKind>>>>,
    val sortLabels: List<String>,
    val standaloneKinds: List<Pair<Int, LegadoExploreKind>>,
)

/**
 * Auto-detects 2D Cartesian-product explore structures (`Partition × Sort`, e.g. ESJ Zone where
 * `全部 / 原创 / 日轻 / 韩轻 / R18` each repeat the exact same 8 sort items `最新更新..最多字数`).
 * Returns `null` for standard tree/heterogeneous explore layouts so they keep tab-based browsing.
 */
internal fun extractNovelExploreMatrix(
    kinds: List<LegadoExploreKind>,
    t2sEnabled: Boolean = false,
): NovelExploreMatrix? {
    if (kinds.size < 4) return null
    val map = LinkedHashMap<String, MutableList<Pair<Int, LegadoExploreKind>>>()
    kinds.forEachIndexed { index, kind ->
        val g = kind.group.trim()
        map.getOrPut(g) { ArrayList() }.add(index to kind)
    }
    val matrixParts = ArrayList<Pair<String, List<Pair<Int, LegadoExploreKind>>>>()
    val standalone = ArrayList<Pair<Int, LegadoExploreKind>>()
    var canonicalSortLabels: List<String>? = null

    for ((groupName, list) in map) {
        val isAccountGroup = list.isNotEmpty() && list.all { LegadoBookSource.isAccountExploreKind(it.second) }
        if (groupName.isEmpty() || isAccountGroup || list.size < 2) {
            standalone.addAll(list)
            continue
        }
        val labels = list.map { it.second.title.trim().displayAppZh(t2sEnabled) }
        if (canonicalSortLabels == null) {
            canonicalSortLabels = labels
            matrixParts.add(groupName to list)
        } else if (labels == canonicalSortLabels) {
            matrixParts.add(groupName to list)
        } else {
            // Heterogeneous multi-item group -> not a uniform 2D matrix
            return null
        }
    }
    val sorts = canonicalSortLabels ?: return null
    if (matrixParts.size < 2 || sorts.size < 2) return null
    return NovelExploreMatrix(
        partitions = matrixParts,
        sortLabels = sorts,
        standaloneKinds = standalone,
    )
}

private val MATRIX_LIST_CODE_REGEX = Regex("""list-([0-9]+(?:-[0-9]+)?)(?=/|\.html|$)""", RegexOption.IGNORE_CASE)

private val MATRIX_TAGS_PREFIX_REGEX = Regex("""(^|/)tags(?:-[0-9]+(?:-[0-9]+)?)?/""", RegexOption.IGNORE_CASE)

/**
 * Builds a server-side search URL override for 2D matrix sources whose explore URLs
 * encode `(partition, sort)` via `/list-{code}/` and whose own `searchUrl` template uses
 * `/tags/` (or relative `tags/`). Reads `{code}` directly from the installed source's
 * `exploreKinds` and rewrites only the source's own `searchUrl` with zero hardcoded domains.
 */
internal fun buildMatrixSearchUrlOverride(
    src: LegadoBookSource,
    selectedExploreKindUrl: String,
): String? {
    val baseSearch = src.searchUrl.trim()
    if (baseSearch.isBlank()) return null
    val codeMatch = MATRIX_LIST_CODE_REGEX.find(selectedExploreKindUrl) ?: return null
    val code = codeMatch.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
    val prefixMatch = MATRIX_TAGS_PREFIX_REGEX.find(baseSearch) ?: return null
    val leadingSlash = prefixMatch.groupValues.getOrNull(1).orEmpty()
    return MATRIX_TAGS_PREFIX_REGEX.replaceFirst(baseSearch, "${leadingSlash}tags-$code/")
}

internal data class NovelDirectorySection(
    val id: String,
    val title: String,
    val chapters: List<Pair<OnlineNovelChapter, Int>>,
)

/**
 * Partitions Light Novel chapters into frameless collapsible volume/section groups (all collapsed by default):
 * - If source provides explicit volume headers (`isVolume` / `volumeTitle`), groups directly by volume.
 * - If source has a flat chapter list with > 50 chapters, groups into clean 50-chapter sections (`第 1–50 章`).
 * - Otherwise puts all chapters under a single collapsible `全部章节` group.
 */
internal fun partitionNovelDirectory(
    chapters: List<OnlineNovelChapter>,
    reverseOrder: Boolean,
): List<NovelDirectorySection> {
    val readable = ArrayList<Pair<OnlineNovelChapter, Int>>()
    var rIdx = 0
    for (ch in chapters) {
        if (!ch.isVolume && ch.url.isNotBlank()) {
            readable.add(ch to rIdx++)
        }
    }
    if (readable.isEmpty()) return emptyList()

    val hasExplicitVolumes = readable.any { !it.first.volumeTitle.isNullOrBlank() }
    val rawSections: List<NovelDirectorySection> = if (hasExplicitVolumes) {
        val grouped = LinkedHashMap<String, MutableList<Pair<OnlineNovelChapter, Int>>>()
        for (pair in readable) {
            val volName = pair.first.volumeTitle?.trim().orEmpty().ifBlank { "正文" }
            grouped.getOrPut(volName) { ArrayList() }.add(pair)
        }
        grouped.entries.mapIndexed { idx, (volTitle, list) ->
            NovelDirectorySection(
                id = "vol_${idx}_${volTitle.hashCode()}",
                title = volTitle,
                chapters = if (reverseOrder) list.asReversed() else list,
            )
        }
    } else if (readable.size > 50) {
        val ordered = if (reverseOrder) readable.asReversed() else readable
        ordered.chunked(50).mapIndexed { idx, chunk ->
            val firstNum = chunk.first().second + 1
            val lastNum = chunk.last().second + 1
            val label = if (firstNum == lastNum) "第 $firstNum 章" else "第 $firstNum–$lastNum 章"
            NovelDirectorySection(
                id = "chunk_${idx}_${firstNum}_$lastNum",
                title = label,
                chapters = chunk,
            )
        }
    } else {
        listOf(
            NovelDirectorySection(
                id = "all_chapters",
                title = "全部章节",
                chapters = if (reverseOrder) readable.asReversed() else readable,
            ),
        )
    }
    return if (reverseOrder && hasExplicitVolumes) rawSections.asReversed() else rawSections
}
