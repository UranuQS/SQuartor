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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.horizontalScrollEdgeBlurFade
import com.squartor.reader.ui.glass.scrollEdgeVeil
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Light Novel Category Panel rendered inside the shared floating Liquid Glass popover (`⊞ 分类`),
 * aligned with [OnlineComicCategoryMorphPanelContent] and iOS 26 Safari's floating bottom panel:
 * - Translucent outer `.regular` Liquid Glass shell (`appleCategorySheetShellTint`) with solid,
 *   zero-border Inset Grouped inner cards and compact filter pills.
 * - Zero `CompositingStrategy.Offscreen + BlendMode.DstIn` inside live glass: group tab bar uses
 *   AGSL `horizontalScrollEdgeBlurFade` and scrollable tabs use `scrollEdgeVeil(ScrollEdgeTokens.TocSheet)`
 *   beneath the floating header (1:1 unified with `ReaderTocPanel` / UI_DESIGN_SPEC §4.4).
 */
internal data class NovelWebFilterState(
    val type: Int = 0,       // 0=全部, 1=连载中, 2=已完结, 3=短篇
    val level: Int = 0,      // 0=全部, 1=一般向, 2=R18
    val translate: Int = 0,  // 0=全部, 1=GPT, 2=Sakura
    val sort: Int = 0,       // 0=更新, 1=点击, 2=相关
)

private val NOVEL_WEB_KNOWN_PROVIDERS = setOf(
    "kakuyomu", "syosetu", "novelup", "hameln", "pixiv", "alphapolis",
)

internal fun isNovelWebApiKind(kind: LegadoExploreKind): Boolean {
    val url = kind.url.trim()
    if (url.isBlank()) return false
    val low = url.lowercase()
    if (low.contains("favored-web") || low.contains("read-history") || low.contains("/api/wenku")) return false
    return low.contains("/api/novel?") ||
        low.contains("provider=") ||
        (low.contains("/api/novel") && low.contains("page="))
}

internal fun isNovelWebFilterableGroup(entries: List<Pair<Int, LegadoExploreKind>>): Boolean {
    if (entries.isEmpty()) return false
    val hasApiUrl = entries.any { isNovelWebApiKind(it.second) }
    val providerHits = entries.count { (_, k) ->
        val t = k.title.trim().lowercase()
        t in NOVEL_WEB_KNOWN_PROVIDERS || k.url.contains("provider=", ignoreCase = true)
    }
    return hasApiUrl && providerHits >= 2
}

private fun upsertUrlQueryParam(urlPart: String, key: String, value: Int): String {
    val rx = Regex("""([?&])$key=[^&]*""", RegexOption.IGNORE_CASE)
    return if (rx.containsMatchIn(urlPart)) {
        rx.replaceFirst(urlPart, "$1$key=$value")
    } else {
        val sep = if (urlPart.contains('?')) '&' else '?'
        "$urlPart$sep$key=$value"
    }
}

internal fun applyNovelWebFilter(
    kind: LegadoExploreKind,
    filter: NovelWebFilterState,
): LegadoExploreKind {
    if (filter == NovelWebFilterState()) return kind
    if (!isNovelWebApiKind(kind)) return kind
    val raw = kind.url
    val optIdx = raw.indexOf(",{")
    val urlPart = if (optIdx >= 0) raw.substring(0, optIdx) else raw
    val optTail = if (optIdx >= 0) raw.substring(optIdx) else ""
    var rewritten = upsertUrlQueryParam(urlPart, "type", filter.type)
    rewritten = upsertUrlQueryParam(rewritten, "level", filter.level)
    rewritten = upsertUrlQueryParam(rewritten, "translate", filter.translate)
    rewritten = upsertUrlQueryParam(rewritten, "sort", filter.sort)
    val finalUrl = rewritten + optTail
    return if (finalUrl == raw) kind else kind.copy(url = finalUrl)
}

private val NOVEL_WEB_TYPE_OPTIONS = listOf(0 to "全部", 1 to "连载中", 2 to "已完结", 3 to "短篇")
private val NOVEL_WEB_LEVEL_OPTIONS = listOf(0 to "全部", 1 to "一般向", 2 to "R18")
private val NOVEL_WEB_TRANSLATE_OPTIONS = listOf(0 to "全部", 1 to "GPT", 2 to "Sakura")
private val NOVEL_WEB_SORT_OPTIONS = listOf(0 to "更新", 1 to "点击", 2 to "相关")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineNovelCategoryMorphPanelContent(
    sourceName: String,
    kinds: List<LegadoExploreKind>,
    selectedKindIdx: Int,
    isLoading: Boolean,
    palette: AppPalette,
    accentTint: Color,
    onDismiss: () -> Unit,
    onSelectKind: (Int) -> Unit,
    onSelectKindKeepOpen: ((Int) -> Unit)? = null,
    webFilterState: NovelWebFilterState = NovelWebFilterState(),
    onUpdateWebFilter: ((next: NovelWebFilterState, ensureKindIdx: Int?) -> Unit)? = null,
    kindsError: String? = null,
    kindsRequiresLogin: Boolean = false,
    onRetry: (() -> Unit)? = null,
    onOpenLogin: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val t2sEnabled = LocalReadingStyle.current.convertAppTraditionalToSimplified
    val colors = rememberAppleCategorySheetColors(palette = palette, accentTint = accentTint)
    val shimmerShape = remember { RoundedCornerShape(14.dp) }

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

    val sheetBodyMode = when {
        isLoading && kinds.isEmpty() -> 0
        kinds.isEmpty() -> 1
        else -> 2
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        AnimatedContent(
            targetState = sheetBodyMode,
            transitionSpec = {
                (fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(160, easing = FastOutSlowInEasing)))
                    .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
                        tween(220, easing = FastOutSlowInEasing)
                    })
            },
            label = "lnCatKindsCrossfade",
        ) { mode ->
        if (mode == 0) {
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
        } else if (mode == 1) {
            val emptyMessage = when {
                !kindsError.isNullOrBlank() -> kindsError
                kindsRequiresLogin -> "该书源需要登录账号或验证后才可获取分类"
                else -> "当前书源未提供分类发现，请使用右上角搜索"
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = APPLE_SHEET_CONTENT_TOP_PADDING_DP,
                        bottom = 18.dp,
                    ),
            ) {
                Text(
                    text = emptyMessage,
                    color = if (kindsRequiresLogin || !kindsError.isNullOrBlank()) colors.textPrimary.copy(alpha = 0.86f) else colors.textMuted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                if (onRetry != null || (kindsRequiresLogin && onOpenLogin != null)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onRetry != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardBg, CircleShape)
                                    .clickable { onRetry() }
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "重新获取",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (kindsRequiresLogin && onOpenLogin != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentTint, CircleShape)
                                    .clickable { onOpenLogin() }
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "登录 / 同步 Cookie",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        } else if (exploreMatrix != null) {
            // 2D Matrix (e.g. ESJ Zone): Compact Partition pills + Inset Grouped 2-col Sort list + bottom Quick-Action card
            val activePartIdx = exploreMatrix.partitions.indexOfFirst { (_, list) ->
                list.any { it.first == selectedKindIdx }
            }.takeIf { it >= 0 } ?: 0
            val activeSortIdx = exploreMatrix.partitions.getOrNull(activePartIdx)?.second
                ?.indexOfFirst { it.first == selectedKindIdx }
                ?.takeIf { it >= 0 } ?: 0
            val isInStandalone = exploreMatrix.standaloneKinds.any { it.first == selectedKindIdx }
            val activePartList = exploreMatrix.partitions.getOrNull(activePartIdx)?.second.orEmpty()

            val matrixScrollState = rememberScrollState()
            val matrixOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 456.dp)
                    .clipToBounds()
                    .scrollEdgeVeil(
                        spec = ScrollEdgeTokens.TocSheet,
                        enableTop = matrixScrollState.canScrollBackward,
                        enableBottom = matrixScrollState.canScrollForward,
                        topFadeEndOverride = APPLE_SHEET_VEIL_TOP_END_DP,
                        enabled = true,
                    ),
            ) {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (matrixScrollState.maxValue > 0) matrixOverscrollMod else Modifier)
                            .verticalScroll(matrixScrollState)
                            .padding(
                                start = 14.dp,
                                end = 14.dp,
                                top = APPLE_SHEET_CONTENT_TOP_PADDING_DP,
                                bottom = 20.dp,
                            ),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "分区", colors = colors)
                            AppleCompactFilterPillRow(
                                options = exploreMatrix.partitions.withIndex().toList(),
                                isSelected = { !isInStandalone && it.index == activePartIdx },
                                labelOf = { it.value.first.displayAppZh(t2sEnabled) },
                                colors = colors,
                                onSelect = { indexedPart ->
                                    val targetKindIdx = indexedPart.value.second.getOrNull(activeSortIdx)?.first
                                        ?: indexedPart.value.second.first().first
                                    onSelectKind(targetKindIdx)
                                },
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "排序", colors = colors)
                            AppleInsetGroupedTwoColList(
                                items = exploreMatrix.sortLabels.withIndex().toList(),
                                isSelected = { !isInStandalone && it.index == activeSortIdx },
                                labelOf = { it.value },
                                colors = colors,
                                onClick = { indexedSort ->
                                    val targetKindIdx = activePartList.getOrNull(indexedSort.index)?.first ?: return@AppleInsetGroupedTwoColList
                                    onSelectKind(targetKindIdx)
                                },
                            )
                        }

                        if (exploreMatrix.standaloneKinds.isNotEmpty()) {
                            val quickActions = remember(exploreMatrix.standaloneKinds, selectedKindIdx, t2sEnabled) {
                                exploreMatrix.standaloneKinds.take(2).map { (idx, kind) ->
                                    val label = kind.title.displayAppZh(t2sEnabled)
                                    AppleQuickActionItem(
                                        label = label,
                                        selected = idx == selectedKindIdx,
                                        icon = resolveAppleQuickActionIcon(label),
                                        onClick = { onSelectKind(idx) },
                                    )
                                }
                            }
                            AppleQuickActionCard(items = quickActions, colors = colors)
                        }
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = if (useGroupTabs) safeGroupIdx else -1,
                transitionSpec = {
                    (fadeIn(tween(150, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(110, easing = FastOutSlowInEasing)))
                        .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
                            tween(200, easing = FastOutSlowInEasing)
                        })
                },
                label = "novelCatGroupSlide",
            ) { groupTabTarget ->
                val targetGroups = if (useGroupTabs && groupTabTarget in orderedGroups.indices) {
                    listOf(orderedGroups[groupTabTarget])
                } else {
                    orderedGroups
                }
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
                                .defaultMinSize(minHeight = 188.dp)
                                .then(if (tabScrollState.maxValue > 0) tabOverscrollMod else Modifier)
                                .verticalScroll(tabScrollState)
                                .padding(
                                    start = 14.dp,
                                    end = 14.dp,
                                    top = APPLE_SHEET_CONTENT_TOP_PADDING_DP,
                                    bottom = 20.dp,
                                ),
                        ) {
                            targetGroups.forEach { (groupTitle, entries) ->
                                val supportsWebFilters = remember(entries) {
                                    onUpdateWebFilter != null && isNovelWebFilterableGroup(entries)
                                }
                                if (supportsWebFilters && onUpdateWebFilter != null) {
                                    // Multi-dimension web novel filter (e.g. n.novelia.cc 网络小说: 来源 × 类型 × 分级 × 翻译 × 排序)
                                    val ensureKindIdx = if (entries.any { it.first == selectedKindIdx }) null else entries.first().first
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleSheetSectionLabel(text = "来源", colors = colors)
                                            AppleCompactFilterPillRow(
                                                options = entries,
                                                isSelected = { it.first == selectedKindIdx },
                                                labelOf = { it.second.title.displayAppZh(t2sEnabled) },
                                                colors = colors,
                                                onSelect = { (idx, _) -> (onSelectKindKeepOpen ?: onSelectKind)(idx) },
                                            )
                                        }
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleSheetSectionLabel(text = "类型", colors = colors)
                                            AppleCompactFilterPillRow(
                                                options = NOVEL_WEB_TYPE_OPTIONS,
                                                isSelected = { it.first == webFilterState.type },
                                                labelOf = { it.second },
                                                colors = colors,
                                                onSelect = { (valIdx, _) ->
                                                    onUpdateWebFilter(webFilterState.copy(type = valIdx), ensureKindIdx)
                                                },
                                            )
                                        }
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleSheetSectionLabel(text = "分级", colors = colors)
                                            AppleCompactFilterPillRow(
                                                options = NOVEL_WEB_LEVEL_OPTIONS,
                                                isSelected = { it.first == webFilterState.level },
                                                labelOf = { it.second },
                                                colors = colors,
                                                onSelect = { (valIdx, _) ->
                                                    onUpdateWebFilter(webFilterState.copy(level = valIdx), ensureKindIdx)
                                                },
                                            )
                                        }
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleSheetSectionLabel(text = "翻译", colors = colors)
                                            AppleCompactFilterPillRow(
                                                options = NOVEL_WEB_TRANSLATE_OPTIONS,
                                                isSelected = { it.first == webFilterState.translate },
                                                labelOf = { it.second },
                                                colors = colors,
                                                onSelect = { (valIdx, _) ->
                                                    onUpdateWebFilter(webFilterState.copy(translate = valIdx), ensureKindIdx)
                                                },
                                            )
                                        }
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleSheetSectionLabel(text = "排序", colors = colors)
                                            AppleCompactFilterPillRow(
                                                options = NOVEL_WEB_SORT_OPTIONS,
                                                isSelected = { it.first == webFilterState.sort },
                                                labelOf = { it.second },
                                                colors = colors,
                                                onSelect = { (valIdx, _) ->
                                                    onUpdateWebFilter(webFilterState.copy(sort = valIdx), ensureKindIdx)
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (!useGroupTabs && groupTitle.isNotEmpty()) {
                                            AppleSheetSectionLabel(
                                                text = groupTitle.displayAppZh(t2sEnabled),
                                                colors = colors,
                                            )
                                        }
                                        AppleInsetGroupedTwoColList(
                                            items = entries,
                                            isSelected = { it.first == selectedKindIdx },
                                            labelOf = { it.second.title.displayAppZh(t2sEnabled) },
                                            colors = colors,
                                            onClick = { (idx, _) -> onSelectKind(idx) },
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

        // Floating transparent header sitting above the scrollEdgeVeil viewport (1:1 ReaderTocPanel)
        AppleSheetFloatingHeaderOverlay(
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (useGroupTabs) {
                    val tabLabels = remember(orderedGroups, t2sEnabled) {
                        orderedGroups.map { (groupTitle, _) -> groupTitle.ifBlank { "分类" }.displayAppZh(t2sEnabled) }
                    }
                    val activeDots = remember(orderedGroups, selectedKindIdx) {
                        orderedGroups.mapIndexedNotNull { gIdx, (_, list) ->
                            if (list.any { it.first == selectedKindIdx }) gIdx else null
                        }.toSet()
                    }
                    if (tabLabels.size == 2 && tabLabels.all { it.length <= 4 }) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            AppleSheetSegmentedControl(
                                labels = tabLabels,
                                selectedIndex = safeGroupIdx,
                                colors = colors,
                                onSelect = { gIdx ->
                                    val list = orderedGroups.getOrNull(gIdx)?.value.orEmpty()
                                    if (list.size == 1) onSelectKind(list[0].first) else selectedGroupTabIdx = gIdx
                                },
                            )
                        }
                    } else {
                        AppleSheetScrollableTabBar(
                            labels = tabLabels,
                            selectedIndex = safeGroupIdx,
                            activeDotIndices = activeDots,
                            colors = colors,
                            onSelect = { gIdx ->
                                val list = orderedGroups.getOrNull(gIdx)?.value.orEmpty()
                                if (list.size == 1) onSelectKind(list[0].first) else selectedGroupTabIdx = gIdx
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Text(
                        text = sourceName.displayAppZh(t2sEnabled),
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp),
                    )
                }
                AppleSheetCloseButton(colors = colors, onClick = onDismiss)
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
