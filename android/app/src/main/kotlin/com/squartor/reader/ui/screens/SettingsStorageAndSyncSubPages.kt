package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal val SYNC_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

internal fun formatSyncTimestamp(millis: Long?): String {
    if (millis == null || millis <= 0L) return "暂无"
    return runCatching {
        Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
            .format(SYNC_TIME_FORMATTER)
    }.getOrDefault("暂无")
}

@Immutable
internal data class StorageBreakdownBucket(
    val index: Int,
    val label: String,
    val color: Color,
    val bytes: Long,
    val formattedValue: String,
)

private fun BookEntry.isLocalBookFormat(): Boolean =
    format != BookFormat.webComic && format != BookFormat.webNovel

private fun formatBucketPercentLabel(bytes: Long, totalBytes: Long): String {
    if (bytes <= 0L || totalBytes <= 0L) return "0%"
    val pct = ((bytes.toDouble() / totalBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    return if (pct == 0) "<1%" else "$pct%"
}

/**
 * 「存储空间」子页（Design A · Apple 极简单强调色 + 灰阶）：
 * - 顶部 L1 实体卡：`已使用` 总容量大字（`tnum`）+ 主题色/灰阶圆角容量条 + 仅非零项右对齐图例；
 * - 独立「导入策略」分组卡与说明脚注；
 * - 独立「空间清理」分组卡（仅当存在真实 > 0 B 本地托管副本时显示「释放应用内书籍」）；
 * - 仅当存在真实占用磁盘空间的本地托管副本时显示「应用内书籍」体积清单。
 */
@Composable
internal fun StorageSubPage(
    style: ReadingStyle,
    storageStats: StorageStats,
    books: List<BookEntry>,
    palette: AppPalette,
    storageFeedbackMessage: String?,
    onDismissStorageFeedback: () -> Unit,
    onSetDefaultStorageMode: (BookStorageMode) -> Unit,
    onClearCache: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onReclaimRedundantCopies: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onRequestRelinkFolderPicker: () -> Unit,
    onBack: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val relinkInProgress by AppViewModel.relinkInProgressFlow.collectAsState()
    val relinkProgressText by AppViewModel.relinkProgressTextFlow.collectAsState()
    val diskManagedStats by AppViewModel.managedCopyStatsFlow.collectAsState()

    val localManagedBookCount = remember(books) {
        books.count {
            it.isLocalBookFormat() &&
                it.storageMode == BookStorageMode.MANAGED_COPY &&
                it.fileSizeBytes > 0L
        }
    }
    val managedCopyBytes = when {
        diskManagedStats.second > 0L -> diskManagedStats.second
        storageStats.bookFilesBytes > 0L -> storageStats.bookFilesBytes
        else -> 0L
    }
    val managedCopyCount = when {
        diskManagedStats.first > 0 -> diskManagedStats.first
        managedCopyBytes > 0L -> localManagedBookCount.coerceAtLeast(1)
        else -> 0
    }
    val showRelinkAction = (managedCopyCount > 0 && managedCopyBytes > 0L) || relinkInProgress
    val transitionSettled = LocalSettingsSubPageTransitionSettled.current
    val initialManagedCopyEntries = remember(books) {
        books.mapNotNull { book ->
            if (book.isLocalBookFormat() &&
                book.storageMode == BookStorageMode.MANAGED_COPY &&
                book.fileSizeBytes > 0L
            ) {
                book to book.fileSizeBytes
            } else {
                null
            }
        }.sortedByDescending { it.second }
    }
    var managedCopyEntries by remember(books) { mutableStateOf(initialManagedCopyEntries) }
    LaunchedEffect(books, diskManagedStats, transitionSettled) {
        if (!transitionSettled) return@LaunchedEffect
        val scanned = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            books.mapNotNull { book ->
                if (!book.isLocalBookFormat()) return@mapNotNull null
                val diskSize = if (book.bookDir.isNotBlank()) {
                    val f = java.io.File(book.bookDir, book.format.managedFileName())
                    if (f.exists() && f.isFile) f.length().coerceAtLeast(0L) else 0L
                } else {
                    0L
                }
                val effectiveSize = when {
                    diskSize > 0L -> diskSize
                    book.storageMode == BookStorageMode.MANAGED_COPY -> book.fileSizeBytes.coerceAtLeast(0L)
                    else -> 0L
                }
                if (effectiveSize > 0L) book to effectiveSize else null
            }.sortedByDescending { it.second }
        }
        managedCopyEntries = scanned
    }
    var selectedBucketIndex by remember { mutableStateOf<Int?>(null) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }

    val rankPalette = remember(palette.primary, palette.isLight) {
        val primaryAccent = resolveAppleCrispAccentInk(palette, !palette.isLight)
        if (palette.isLight) {
            listOf(
                primaryAccent,
                Color(0xFF4A4D57),
                Color(0xFF9EA2AE),
                Color(0xFFD0D3DC),
            )
        } else {
            listOf(
                primaryAccent,
                Color(0xFFB5BAC6),
                Color(0xFF727684),
                Color(0xFF474A56),
            )
        }
    }
    val storageBuckets = remember(storageStats, managedCopyCount, rankPalette) {
        val candidates = listOf(
            Triple(0, "书籍原文件", storageStats.bookFilesBytes),
            Triple(1, "封面与字体", storageStats.coversAndFontsBytes),
            Triple(2, "临时与渲染缓存", storageStats.tempAndRenderCacheBytes),
            Triple(3, "应用数据", storageStats.metadataBytes),
        )
            .filter { it.third > 0L }
            .sortedWith(compareByDescending<Triple<Int, String, Long>> { it.third }.thenBy { it.first })

        candidates.mapIndexed { rank, (index, label, bytes) ->
            StorageBreakdownBucket(
                index = index,
                label = label,
                color = rankPalette[rank.coerceAtMost(rankPalette.lastIndex)],
                bytes = bytes,
                formattedValue = StorageStats.formatBytes(bytes),
            )
        }
    }
    val overviewSummaryNote = when {
        managedCopyCount > 0 && managedCopyBytes > 0L ->
            "共 ${books.size} 本藏书 · 含 $managedCopyCount 本托管副本"
        style.defaultBookStorageMode == BookStorageMode.LINKED_URI ->
            "共 ${books.size} 本藏书 · 本地均为引用原文件"
        else ->
            "共 ${books.size} 本藏书 · 暂无应用内托管原文件"
    }
    val importPolicyFooter = if (style.defaultBookStorageMode == BookStorageMode.LINKED_URI) {
        "引用原文件不会在应用内复制书本本体，可避免重复占用存储空间。"
    } else {
        "托管副本会将导入的本地书籍复制到应用私有目录，原文件移除后仍可阅读。"
    }

    SubPageScaffold(
        title = "存储空间",
        palette = palette,
        onBack = onBack,
        overlays = {
            SettingsConfirmActionSheet(
                visible = showClearCacheConfirm,
                title = "确认清理缓存？",
                message = "将清理临时文件与页面渲染缓存（${StorageStats.formatBytes(storageStats.tempAndRenderCacheBytes)}）。",
                detailNote = "缓存可随时自动重建，不会删除已导入书籍、批注或阅读进度。",
                confirmText = "确认清理",
                destructive = true,
                palette = palette,
                onDismiss = { showClearCacheConfirm = false },
                onConfirm = {
                    showClearCacheConfirm = false
                    onClearCache()
                },
            )
        },
    ) {
        AppleStorageBreakdownCard(
            totalBytes = storageStats.totalBytes,
            summaryNote = overviewSummaryNote,
            buckets = storageBuckets,
            selectedBucketIndex = selectedBucketIndex,
            palette = palette,
            onSelectBucket = { idx ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
            },
        )

        val modeOptions = remember {
            listOf(
                BookStorageMode.LINKED_URI to "引用原文件",
                BookStorageMode.MANAGED_COPY to "托管副本",
            )
        }
        SettingsTonalSection(
            header = "导入策略",
            footer = importPolicyFooter,
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "默认导入方式",
                options = modeOptions,
                selected = style.defaultBookStorageMode,
                palette = palette,
                optionIconProvider = { mode ->
                    when (mode) {
                        BookStorageMode.LINKED_URI -> SquartorIcons.Link
                        BookStorageMode.MANAGED_COPY -> SquartorIcons.Storage
                    }
                },
                onSelect = onSetDefaultStorageMode,
            )
        }

        val hasCacheToClear = storageStats.tempAndRenderCacheBytes > 0L
        SettingsTonalSection(
            header = "空间清理",
            footer = "清理缓存不会删除已导入书籍、书签批注或阅读进度。",
            palette = palette,
        ) {
            if (showRelinkAction) {
                SettingsActionRow(
                    title = "释放应用内书籍",
                    subtitle = if (relinkInProgress) relinkProgressText ?: "正在处理…" else null,
                    value = if (relinkInProgress) "处理中…" else "$managedCopyCount 本 · ${StorageStats.formatBytes(managedCopyBytes)}",
                    palette = palette,
                    accentTitle = !relinkInProgress,
                    enabled = !relinkInProgress,
                    onClick = { AppViewModel.requestAutoReleaseManagedBooksGlobal() },
                )
                SettingsRowDivider(palette)
            }
            SettingsActionRow(
                title = "清理缓存",
                value = StorageStats.formatBytes(storageStats.tempAndRenderCacheBytes),
                palette = palette,
                destructive = hasCacheToClear,
                enabled = hasCacheToClear,
                onClick = { showClearCacheConfirm = true },
            )
        }

        if (managedCopyEntries.isNotEmpty()) {
            SettingsTonalSection(
                header = "应用内书籍（${managedCopyEntries.size} 本）",
                palette = palette,
            ) {
                val visibleEntries = managedCopyEntries.take(8)
                visibleEntries.forEachIndexed { index, (book, bytes) ->
                    if (index > 0) SettingsRowDivider(palette)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = SquartorSpacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = displayAppZh(
                                    book.title.ifBlank { "未命名书籍" },
                                    style.convertAppTraditionalToSimplified,
                                ),
                                color = palette.text,
                                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = book.formatLabel,
                                color = palette.muted,
                                style = SquartorTypography.MicroBadge,
                            )
                        }
                        Text(
                            text = StorageStats.formatBytes(bytes),
                            color = palette.muted,
                            style = SquartorTypography.Subhead.tabularNumbers(),
                        )
                    }
                }
                if (managedCopyEntries.size > visibleEntries.size) {
                    SettingsRowDivider(palette)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "以及其余 ${managedCopyEntries.size - visibleEntries.size} 本",
                            color = palette.muted,
                            style = SquartorTypography.Caption.tabularNumbers(),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !storageFeedbackMessage.isNullOrBlank(),
            enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
            exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
        ) {
            SyncFeedbackStatusPill(
                message = storageFeedbackMessage.orEmpty(),
                palette = palette,
                onDismiss = onDismissStorageFeedback,
            )
        }
    }
}

@Composable
private fun AppleStorageBreakdownCard(
    totalBytes: Long,
    summaryNote: String,
    buckets: List<StorageBreakdownBucket>,
    selectedBucketIndex: Int?,
    palette: AppPalette,
    onSelectBucket: (Int) -> Unit,
) {
    val totalSafe = totalBytes.coerceAtLeast(1L)
    val selectedBucket = selectedBucketIndex?.let { idx -> buckets.firstOrNull { it.index == idx } }
    val trackColor = if (palette.isLight) SquartorSurfaces.SegmentedTrackLight else SquartorSurfaces.SegmentedTrackDark
    val barShape = RoundedCornerShape(6.dp)

    val subtitleText = if (selectedBucket != null) {
        val pctLabel = formatBucketPercentLabel(selectedBucket.bytes, totalSafe)
        "${selectedBucket.label} · 占比 $pctLabel · 再次点击取消"
    } else {
        summaryNote
    }

    SettingsTonalGroupCard(
        palette = palette,
        cornerRadius = SquartorRadius.SettingsGroup,
        contentPadding = PaddingValues(SquartorSpacing.Md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "已使用",
                    color = palette.muted,
                    style = SquartorTypography.Subhead,
                )
                Text(
                    text = if (selectedBucket != null) {
                        StorageStats.formatBytes(selectedBucket.bytes)
                    } else {
                        StorageStats.formatBytes(totalBytes)
                    },
                    color = palette.text,
                    style = SquartorTypography.PageHero.tabularNumbers(),
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.height(SquartorSpacing.Xxs))
        Text(
            text = subtitleText,
            color = selectedBucket?.color ?: palette.muted,
            style = SquartorTypography.Caption.tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(SquartorSpacing.Md))

        // Horizontal rounded multi-segment capacity bar (monochrome grays + single theme accent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(barShape)
                .background(trackColor, barShape),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            buckets.forEach { bucket ->
                val rawWeight = (bucket.bytes.toFloat() / totalSafe.toFloat()).coerceAtLeast(0.025f)
                val targetAlpha = if (selectedBucketIndex == null || selectedBucketIndex == bucket.index) 1f else 0.28f
                val animAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = SquartorMotion.SegmentedSwitch,
                    label = "storageBarSegAlpha_${bucket.index}",
                )
                Box(
                    modifier = Modifier
                        .weight(rawWeight)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = animAlpha }
                        .background(bucket.color)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectBucket(bucket.index) },
                )
            }
        }

        if (buckets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SquartorSpacing.Sm))

            buckets.forEachIndexed { idx, bucket ->
                if (idx > 0) {
                    SettingsRowDivider(palette = palette, startIndent = 20.dp, endIndent = 0.dp)
                }
                val isSelected = selectedBucketIndex == bucket.index
                val targetAlpha = if (selectedBucketIndex == null || isSelected) 1f else 0.28f
                val rowAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = SquartorMotion.SegmentedSwitch,
                    label = "storageLegendAlpha_${bucket.index}",
                )
                val pctLabel = formatBucketPercentLabel(bucket.bytes, totalSafe)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.MinTouchTarget)
                        .clip(RoundedCornerShape(SquartorSpacing.Xs))
                        .settingsSolidRowPressFeedback(
                            enabled = true,
                            palette = palette,
                            onClick = { onSelectBucket(bucket.index) },
                        )
                        .graphicsLayer { alpha = rowAlpha }
                        .padding(vertical = SquartorSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(bucket.color),
                    )
                    Text(
                        text = bucket.label,
                        color = if (isSelected) palette.text else palette.text.copy(alpha = 0.90f),
                        style = SquartorTypography.Body.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = bucket.formattedValue,
                            color = palette.muted,
                            style = SquartorTypography.Subhead.tabularNumbers(),
                            maxLines = 1,
                        )
                        Text(
                            text = pctLabel,
                            color = if (isSelected) bucket.color else palette.subtle,
                            style = SquartorTypography.Caption.tabularNumbers().copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(34.dp),
                        )
                    }
                }
            }
        }
    }
}
