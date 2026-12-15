package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.Ios27EmbeddedIconButton
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs

/**
 * Shared UI state container for Series modal top controls, S-A in-card manage selection mode,
 * drag reorder mode, and the Liquid Glass series rename bottom sheet.
 */
@Stable
internal class SeriesSubModalUiState {
    val seriesReorderModeState: MutableState<Boolean> = mutableStateOf(false)
    val seriesManageModeState: MutableState<Boolean> = mutableStateOf(false)
    val selectedVolumeIdsState: MutableState<Set<String>> = mutableStateOf(emptySet())
    val renamingSeriesBlockState: MutableState<ShelfBookBlock?> = mutableStateOf(null)

    fun isDialogBackdropActive(): Boolean = renamingSeriesBlockState.value != null

    fun enterManageMode(initialSelectedBookId: String? = null) {
        seriesReorderModeState.value = false
        seriesManageModeState.value = true
        selectedVolumeIdsState.value = if (initialSelectedBookId != null) {
            setOf(initialSelectedBookId)
        } else {
            emptySet()
        }
    }

    fun exitManageMode() {
        seriesManageModeState.value = false
        selectedVolumeIdsState.value = emptySet()
    }

    fun toggleVolumeSelection(bookId: String) {
        val current = selectedVolumeIdsState.value
        selectedVolumeIdsState.value = if (bookId in current) {
            current - bookId
        } else {
            current + bookId
        }
    }

    fun toggleSelectAll(allBookIds: List<String>) {
        val current = selectedVolumeIdsState.value
        selectedVolumeIdsState.value = if (allBookIds.isNotEmpty() && current.size >= allBookIds.size) {
            emptySet()
        } else {
            allBookIds.toCollection(LinkedHashSet())
        }
    }

    fun toggleReorderMode() {
        val next = !seriesReorderModeState.value
        if (next) {
            exitManageMode()
        }
        seriesReorderModeState.value = next
    }

    fun retainValidSelections(validBookIds: Set<String>) {
        val current = selectedVolumeIdsState.value
        if (current.isEmpty()) return
        val retained = current.filterTo(LinkedHashSet()) { it in validBookIds }
        if (retained.size != current.size) {
            selectedVolumeIdsState.value = retained
        }
    }
}

@Composable
internal fun rememberSeriesSubModalUiState(): SeriesSubModalUiState = remember {
    SeriesSubModalUiState()
}

/**
 * Floating Series modal top bar (title, author/progress/manage/reorder hint, reorder toggle,
 * grid/list toggle, rename button, S-A manage pill, and close button).
 *
 * Isolated in its own Composable scope and reading volume count via [derivedStateOf] so per-frame
 * drag pointer movement and volume swaps never recompose the top bar.
 */
@Composable
internal fun ShelfSeriesModalHeader(
    drawerBlock: ShelfBookBlock,
    isSeriesOpen: Boolean = true,
    morphState: SeriesMorphState,
    reorderState: SeriesDragReorderState,
    seriesDrawerGridMode: Boolean,
    onToggleGridMode: () -> Unit,
    headerRowHeightPxState: MutableFloatState,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    accentOnGlass: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val headerSlidePx = with(density) { 6.dp.toPx() }
    val isReorderMode = subModalUiState.seriesReorderModeState.value
    val isManageMode = subModalUiState.seriesManageModeState.value
    val selectedCount = subModalUiState.selectedVolumeIdsState.value.size
    val volumeCount by remember(reorderState) {
        derivedStateOf { reorderState.workingBooks.size }
    }
    val allSelected = volumeCount > 0 && selectedCount >= volumeCount

    // Floating Header without any dark scrim shadow box; strictly continuous fade for boundsT > 0.56
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val boundsT = if (morphState.settledOpenState.value) {
                    1f
                } else {
                    maxOf(
                        morphState.widthT.value.coerceIn(0f, 1f),
                        morphState.heightT.value.coerceIn(0f, 1f),
                    )
                }
                val headerAlpha = smoothstepSeries(((boundsT - 0.44f) / 0.36f).coerceIn(0f, 1f))
                alpha = headerAlpha
                translationY = (1f - headerAlpha) * headerSlidePx
            }
            .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { sz ->
                    if (sz.height > 0 && abs(headerRowHeightPxState.floatValue - sz.height.toFloat()) > 0.5f) {
                        headerRowHeightPxState.floatValue = sz.height.toFloat()
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = drawerBlock.title,
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        isManageMode && selectedCount > 0 -> "已选 $selectedCount 卷 · 点封面多选"
                        isManageMode -> "点选分卷管理 · 可多选移出"
                        isReorderMode -> "$volumeCount 卷 · 拖拽排序，点 ✓ 保存"
                        else -> {
                            val drawerAllFinished = drawerBlock.books.isNotEmpty() && drawerBlock.books.all { it.isFinished }
                            "${drawerBlock.author} · $volumeCount 卷 · 平均 ${com.squartor.reader.model.formatReadingProgressPercent(drawerBlock.progress, drawerAllFinished)}%"
                        }
                    },
                    color = if (isReorderMode || isManageMode) {
                        accentOnGlass
                    } else {
                        palette.text.copy(alpha = if (palette.isLight) 0.76f else 0.84f)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            val pillBgColor = if (palette.isLight) {
                Color.Black.copy(alpha = 0.06f)
            } else {
                Color.White.copy(alpha = 0.09f)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isManageMode) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(pillBgColor)
                            .then(
                                if (isSeriesOpen) {
                                    Modifier.clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        subModalUiState.toggleSelectAll(reorderState.workingBooks.map { it.id })
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 10.dp),
                    ) {
                        Text(
                            text = if (allSelected) "取消全选" else "全选",
                            color = palette.text.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(palette.primary)
                            .then(
                                if (isSeriesOpen) {
                                    Modifier.clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        subModalUiState.exitManageMode()
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = "完成",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                } else {
                    if (isSeriesOpen) {
                        Ios27EmbeddedIconButton(
                            icon = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                            contentDescription = if (isReorderMode) "完成排序" else "调整分卷排序",
                            palette = palette,
                            size = 30.dp,
                            iconSize = 17.dp,
                            tint = if (isReorderMode) accentOnGlass else palette.text.copy(alpha = 0.86f),
                            active = isReorderMode,
                            activeAccentColor = accentOnGlass,
                            animateIconChange = true,
                            bare = true,
                            onClick = { subModalUiState.toggleReorderMode() },
                        )
                        Ios27EmbeddedIconButton(
                            icon = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = if (seriesDrawerGridMode) "切换列表视图" else "切换网格视图",
                            palette = palette,
                            size = 30.dp,
                            iconSize = 17.dp,
                            tint = palette.text.copy(alpha = 0.86f),
                            animateIconChange = true,
                            bare = true,
                            onClick = onToggleGridMode,
                        )
                        Ios27EmbeddedIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "重命名系列",
                            palette = palette,
                            size = 30.dp,
                            iconSize = 16.dp,
                            tint = palette.text.copy(alpha = 0.86f),
                            bare = true,
                            onClick = { subModalUiState.renamingSeriesBlockState.value = drawerBlock },
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                                contentDescription = null,
                                tint = if (isReorderMode) accentOnGlass else palette.text.copy(alpha = 0.86f),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.86f),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.86f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (!isReorderMode) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(pillBgColor)
                                .then(
                                    if (isSeriesOpen) {
                                        Modifier.clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            subModalUiState.enterManageMode()
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 11.dp),
                        ) {
                            Text(
                                text = "管理",
                                color = palette.text.copy(alpha = 0.90f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(2.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(pillBgColor)
                        .then(
                            if (isSeriesOpen) {
                                Modifier.clickable { activeSeriesBlockKeyState.value = null }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isSeriesOpen) "关闭" else null,
                        tint = palette.text.copy(alpha = 0.88f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * S-A in-card bottom action bar for Series manage mode: zero nested Liquid Glass popovers or double
 * blur, placing `编辑信息` (single selection), `从头读` (batch/single), and `移出 (N)` in the thumb zone.
 */
@Composable
internal fun ShelfSeriesManageBottomBar(
    visible: Boolean,
    workingBooks: List<BookEntry>,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    onEditBook: (BookEntry) -> Unit,
    onRestartReading: (String) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val isLight = palette.isLight
    val selectedIds = subModalUiState.selectedVolumeIdsState.value
    val selectedBooks = remember(workingBooks, selectedIds) {
        if (selectedIds.isEmpty()) emptyList() else workingBooks.filter { it.id in selectedIds }
    }
    val selectedCount = selectedBooks.size
    val canEdit = selectedCount == 1
    val canBatchAct = selectedCount >= 1

    val barBg = if (isLight) Color(0xFFFDFEFF).copy(alpha = 0.95f) else Color(0xFF212432).copy(alpha = 0.96f)
    val dividerColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.09f)
    val neutralBtnBg = if (isLight) Color(0xFFF1F3F8) else Color(0xFF2D3142)
    val dangerBtnBg = if (isLight) Color(0xFFDC2626).copy(alpha = 0.10f) else Color(0xFFFF6B72).copy(alpha = 0.16f)
    val dangerFg = if (isLight) Color(0xFFDC2626) else Color(0xFFFF6B72)
    val barShape = RoundedCornerShape(14.dp)
    val barInteraction = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 440f),
            initialOffsetY = { it },
        ) + fadeIn(animationSpec = tween(durationMillis = 160)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
            targetOffsetY = { it },
        ) + fadeOut(animationSpec = tween(durationMillis = 120)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(barBg)
                .clickable(
                    interactionSource = barInteraction,
                    indication = null,
                    onClick = {},
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(dividerColor),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(barShape)
                        .background(neutralBtnBg)
                        .alpha(if (canEdit) 1f else 0.38f)
                        .clickable(enabled = canEdit) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val target = selectedBooks.firstOrNull() ?: return@clickable
                            subModalUiState.exitManageMode()
                            onEditBook(target)
                        },
                ) {
                    Text(
                        text = "编辑信息",
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(barShape)
                        .background(neutralBtnBg)
                        .alpha(if (canBatchAct) 1f else 0.38f)
                        .clickable(enabled = canBatchAct) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedBooks.forEach { onRestartReading(it.id) }
                            subModalUiState.exitManageMode()
                        },
                ) {
                    Text(
                        text = "从头读",
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1.15f)
                        .height(40.dp)
                        .clip(barShape)
                        .background(dangerBtnBg)
                        .alpha(if (canBatchAct) 1f else 0.38f)
                        .clickable(enabled = canBatchAct) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val willCollapse = workingBooks.size - selectedBooks.size <= 1
                            selectedBooks.forEach { onRemoveFromSeries(it.id) }
                            subModalUiState.exitManageMode()
                            if (willCollapse) {
                                activeSeriesBlockKeyState.value = null
                            }
                        },
                ) {
                    Text(
                        text = if (selectedCount > 0) "移出 ($selectedCount)" else "移出",
                        color = dangerFg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Sub-modal layer for the Series modal: hosts the Liquid Glass series rename bottom sheet
 * (`重命名系列分组`), preserving Batch 40 composite refraction backdrop so glass refracts the Series
 * modal's book covers.
 */
@Composable
internal fun ShelfSeriesSubModalsHost(
    subModalUiState: SeriesSubModalUiState,
    retainedSeriesBlock: ShelfBookBlock?,
    seriesDialogBackdropActive: Boolean,
    seriesDialogCompositeBackdrop: GlassBackdrop?,
    activeScreenBackdrop: GlassBackdrop?,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    powerSave: Boolean,
    onGroupSeries: (Set<String>, String) -> Unit,
) {
    val effectiveSeriesDialogBackdrop = when {
        powerSave -> null
        seriesDialogBackdropActive && retainedSeriesBlock != null && seriesDialogCompositeBackdrop != null ->
            seriesDialogCompositeBackdrop
        else -> activeScreenBackdrop
    }
    ShelfSeriesVolumeAndRenameDialogs(
        renamingSeriesBlock = subModalUiState.renamingSeriesBlockState.value,
        onDismissRename = { subModalUiState.renamingSeriesBlockState.value = null },
        palette = palette,
        activeScreenBackdrop = effectiveSeriesDialogBackdrop,
        activeSeriesBlockKeyState = activeSeriesBlockKeyState,
        onGroupSeries = onGroupSeries,
    )
}
