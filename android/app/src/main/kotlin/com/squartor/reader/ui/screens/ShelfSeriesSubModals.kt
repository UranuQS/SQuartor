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
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs

/**
 * Shared UI state container for Series modal top controls, popover menus (`···` header menu and
 * long-press single-volume context menu), batch multi-select mode, drag reorder mode, and rename sheet.
 */
@Stable
internal class SeriesSubModalUiState {
    val seriesReorderModeState: MutableState<Boolean> = mutableStateOf(false)
    val seriesManageModeState: MutableState<Boolean> = mutableStateOf(false)
    val selectedVolumeIdsState: MutableState<Set<String>> = mutableStateOf(emptySet())
    val renamingSeriesBlockState: MutableState<ShelfBookBlock?> = mutableStateOf(null)

    val headerMoreMenuOpenState: MutableState<Boolean> = mutableStateOf(false)
    val headerMoreAnchorRectState: MutableState<Rect?> = mutableStateOf(null)
    val headerMorePresentingState: MutableState<Boolean> = mutableStateOf(false)
    val headerMoreOrbVisibilityState: MutableFloatState = mutableFloatStateOf(1f)

    val volumeContextBookState: MutableState<BookEntry?> = mutableStateOf(null)
    val volumeContextActiveBookIdState: MutableState<String?> = mutableStateOf(null)
    val volumeContextAnchorRectState: MutableState<Rect?> = mutableStateOf(null)
    val volumeContextPresentingState: MutableState<Boolean> = mutableStateOf(false)
    val volumeContextOrbVisibilityState: MutableFloatState = mutableFloatStateOf(1f)

    val backdropBakeRevisionState: MutableIntState = mutableIntStateOf(0)

    fun hasOpenPopover(): Boolean =
        headerMoreMenuOpenState.value || volumeContextBookState.value != null

    fun isDialogBackdropActive(): Boolean =
        renamingSeriesBlockState.value != null ||
            headerMoreMenuOpenState.value ||
            headerMorePresentingState.value ||
            volumeContextBookState.value != null ||
            volumeContextPresentingState.value

    fun headerMoreOrbAlpha(): Float =
        headerMoreOrbVisibilityState.floatValue.coerceIn(0f, 1f)

    fun volumeMoreOrbAlphaFor(bookId: String): Float =
        if (volumeContextActiveBookIdState.value != bookId) {
            1f
        } else {
            volumeContextOrbVisibilityState.floatValue.coerceIn(0f, 1f)
        }

    fun openHeaderMoreMenu() {
        volumeContextBookState.value = null
        backdropBakeRevisionState.intValue++
        headerMoreMenuOpenState.value = true
    }

    fun closeHeaderMoreMenu() {
        headerMoreMenuOpenState.value = false
    }

    fun openVolumeContextMenu(book: BookEntry, anchorRect: Rect?) {
        headerMoreMenuOpenState.value = false
        volumeContextAnchorRectState.value = anchorRect
        volumeContextActiveBookIdState.value = book.id
        backdropBakeRevisionState.intValue++
        volumeContextBookState.value = book
    }

    fun closeVolumeContextMenu() {
        volumeContextBookState.value = null
    }

    fun closeAllPopovers() {
        headerMoreMenuOpenState.value = false
        volumeContextBookState.value = null
    }

    fun enterManageMode(initialSelectedBookId: String? = null) {
        closeAllPopovers()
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
        closeAllPopovers()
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

internal fun seriesHeaderOrbFill(isLight: Boolean): Color =
    if (isLight) Color.White.copy(alpha = 0.86f) else Color(0xFF2C2E3A).copy(alpha = 0.88f)

internal fun seriesVolumeMoreIconTint(palette: AppPalette): Color =
    palette.text.copy(alpha = if (palette.isLight) 0.48f else 0.56f)

@Composable
private fun SeriesHeaderMoreOrbVisual(
    orbFill: Color,
    iconTint: Color,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(orbFill),
    ) {
        Icon(
            imageVector = Icons.Rounded.MoreHoriz,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun SeriesVolumeMoreDotsVisual(
    isGridMode: Boolean,
    iconTint: Color,
) {
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier.size(
            width = if (isGridMode) 26.dp else 32.dp,
            height = if (isGridMode) 20.dp else 32.dp,
        ),
    ) {
        Icon(
            imageVector = Icons.Rounded.MoreHoriz,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(if (isGridMode) 16.dp else 18.dp),
        )
    }
}

/**
 * Minimal iOS 26 floating Series modal header:
 * - Normal mode: full-width title + subtitle on the left, ONLY two clean circular orbs (`···` + `×`) on the right.
 * - Reorder mode: single primary `完成` pill.
 * - Multi-select mode: `全选` + primary `完成` pill (zero redundant `×`).
 */
@Composable
internal fun ShelfSeriesModalHeader(
    drawerBlock: ShelfBookBlock,
    isSeriesOpen: Boolean = true,
    morphState: SeriesMorphState,
    reorderState: SeriesDragReorderState,
    headerRowHeightPxState: MutableFloatState,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    accentOnGlass: Color,
    headerDragModifier: Modifier = Modifier,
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
    val isLight = palette.isLight
    val orbFill = seriesHeaderOrbFill(isLight)
    val neutralPillFill = if (isLight) Color.White.copy(alpha = 0.84f) else Color(0xFF2C2E3A).copy(alpha = 0.86f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(headerDragModifier)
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
                        isManageMode && selectedCount > 0 -> "已选 $selectedCount 卷"
                        isManageMode -> "轻点封面多选分卷"
                        isReorderMode -> "拖拽封面调整顺序"
                        else -> {
                            val drawerAllFinished = drawerBlock.books.isNotEmpty() && drawerBlock.books.all { it.isFinished }
                            "${drawerBlock.author} · $volumeCount 卷 · 平均 ${com.squartor.reader.model.formatReadingProgressPercent(drawerBlock.progress, drawerAllFinished)}%"
                        }
                    },
                    color = if (isReorderMode || isManageMode) {
                        accentOnGlass
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.72f else 0.80f)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    isManageMode -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(neutralPillFill)
                                .glassPressable(
                                    onClick = {
                                        subModalUiState.toggleSelectAll(reorderState.workingBooks.map { it.id })
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = isSeriesOpen,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = !isLight,
                                )
                                .padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = if (allSelected) "取消全选" else "全选",
                                color = palette.text.copy(alpha = 0.90f),
                                style = opticalCenteredButtonTextStyle(12.5.sp, FontWeight.Medium),
                                maxLines = 1,
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(palette.primary)
                                .glassPressable(
                                    onClick = { subModalUiState.exitManageMode() },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = isSeriesOpen,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = true,
                                )
                                .padding(horizontal = 14.dp),
                        ) {
                            Text(
                                text = "完成",
                                color = Color.White,
                                style = opticalCenteredButtonTextStyle(12.5.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                    }

                    isReorderMode -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(palette.primary)
                                .glassPressable(
                                    onClick = { subModalUiState.toggleReorderMode() },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = isSeriesOpen,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = true,
                                )
                                .padding(horizontal = 14.dp),
                        ) {
                            Text(
                                text = "完成",
                                color = Color.White,
                                style = opticalCenteredButtonTextStyle(12.5.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .onGloballyPositioned { coords ->
                                    if (isSeriesOpen && coords.isAttached) {
                                        subModalUiState.headerMoreAnchorRectState.value = coords.unclippedBoundsInRoot()
                                    }
                                }
                                .graphicsLayer {
                                    alpha = subModalUiState.headerMoreOrbAlpha()
                                }
                                .glassPressable(
                                    onClick = { subModalUiState.openHeaderMoreMenu() },
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    enabled = isSeriesOpen,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = !isLight,
                                    contentDescription = "系列更多操作",
                                ),
                        ) {
                            SeriesHeaderMoreOrbVisual(
                                orbFill = orbFill,
                                iconTint = palette.text.copy(alpha = 0.88f),
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(orbFill)
                                .glassPressable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        activeSeriesBlockKeyState.value = null
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    enabled = isSeriesOpen,
                                    haptic = null,
                                    isDarkSurface = !isLight,
                                    contentDescription = "关闭",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.88f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating inset pill action bar for Series multi-select mode: nestled cleanly inside the Series
 * glass card's bottom margin instead of gluing an opaque slab across the bottom edge.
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
    val isLight = palette.isLight
    val selectedIds = subModalUiState.selectedVolumeIdsState.value
    val selectedBooks = remember(workingBooks, selectedIds) {
        if (selectedIds.isEmpty()) emptyList() else workingBooks.filter { it.id in selectedIds }
    }
    val selectedCount = selectedBooks.size
    val canEdit = selectedCount == 1
    val canBatchAct = selectedCount >= 1

    val trayBg = if (isLight) Color.White.copy(alpha = 0.96f) else Color(0xFF252734).copy(alpha = 0.96f)
    val neutralBtnBg = if (isLight) Color(0xFFF2F3F7) else Color(0xFF323546)
    val dangerBtnBg = if (isLight) Color(0xFFDC2626).copy(alpha = 0.11f) else Color(0xFFFF6B72).copy(alpha = 0.18f)
    val dangerFg = if (isLight) Color(0xFFDC2626) else Color(0xFFFF6B72)
    val trayShape = RoundedCornerShape(22.dp)
    val btnShape = CircleShape
    val barInteraction = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            initialOffsetY = { it + 24 },
        ) + fadeIn(animationSpec = tween(durationMillis = 150)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
            targetOffsetY = { it + 24 },
        ) + fadeOut(animationSpec = tween(durationMillis = 110)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isLight) 10.dp else 14.dp,
                    shape = trayShape,
                    ambientColor = Color.Black.copy(alpha = if (isLight) 0.08f else 0.28f),
                    spotColor = Color.Black.copy(alpha = if (isLight) 0.12f else 0.34f),
                )
                .clip(trayShape)
                .background(trayBg)
                .clickable(
                    interactionSource = barInteraction,
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canEdit) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(btnShape)
                        .background(neutralBtnBg)
                        .glassPressable(
                            onClick = {
                                val target = selectedBooks.firstOrNull() ?: return@glassPressable
                                subModalUiState.exitManageMode()
                                onEditBook(target)
                            },
                            shape = btnShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = true,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = !isLight,
                        ),
                ) {
                    Text(
                        text = "编辑信息",
                        color = palette.text,
                        style = opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(btnShape)
                    .background(neutralBtnBg)
                    .alpha(if (canBatchAct) 1f else 0.38f)
                    .glassPressable(
                        onClick = {
                            selectedBooks.forEach { onRestartReading(it.id) }
                            subModalUiState.exitManageMode()
                        },
                        shape = btnShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = canBatchAct,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = !isLight,
                    ),
            ) {
                Text(
                    text = "从头阅读",
                    color = palette.text,
                    style = opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1.1f)
                    .height(38.dp)
                    .clip(btnShape)
                    .background(dangerBtnBg)
                    .alpha(if (canBatchAct) 1f else 0.38f)
                    .glassPressable(
                        onClick = {
                            val willCollapse = workingBooks.size - selectedBooks.size <= 1
                            selectedBooks.forEach { onRemoveFromSeries(it.id) }
                            subModalUiState.exitManageMode()
                            if (willCollapse) {
                                activeSeriesBlockKeyState.value = null
                            }
                        },
                        shape = btnShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = canBatchAct,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = !isLight,
                    ),
            ) {
                Text(
                    text = if (selectedCount > 0) "移出 ($selectedCount)" else "移出",
                    color = dangerFg,
                    style = opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Sub-modal layer for the Series modal: hosts the header `···` Liquid Glass popover menu, the
 * long-press single-volume context popover menu, and the Liquid Glass series rename bottom sheet,
 * all backed by the Batch 40 composite refraction backdrop so glass refracts the Series covers.
 */
@Composable
internal fun ShelfSeriesSubModalsHost(
    subModalUiState: SeriesSubModalUiState,
    retainedSeriesBlock: ShelfBookBlock?,
    seriesDrawerGridMode: Boolean,
    onToggleGridMode: () -> Unit,
    seriesDialogBackdropActive: Boolean,
    seriesDialogCompositeBackdrop: GlassBackdrop?,
    activeScreenBackdrop: GlassBackdrop?,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    powerSave: Boolean,
    onEditBook: (BookEntry) -> Unit,
    onRestartReading: (String) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
) {
    val effectiveSeriesDialogBackdrop = when {
        powerSave -> null
        seriesDialogBackdropActive && retainedSeriesBlock != null && seriesDialogCompositeBackdrop != null ->
            seriesDialogCompositeBackdrop
        else -> activeScreenBackdrop
    }
    val isLight = palette.isLight
    val headerOrbFill = seriesHeaderOrbFill(isLight)
    val headerIconTint = palette.text.copy(alpha = 0.88f)
    val volumeMoreIconTint = seriesVolumeMoreIconTint(palette)
    val dangerFg = if (isLight) Color(0xFFDC2626) else Color(0xFFFF6B72)

    val headerAnchorContent: @Composable () -> Unit = {
        SeriesHeaderMoreOrbVisual(
            orbFill = headerOrbFill,
            iconTint = headerIconTint,
        )
    }
    val volumeAnchorContent: @Composable () -> Unit = {
        SeriesVolumeMoreDotsVisual(
            isGridMode = seriesDrawerGridMode,
            iconTint = volumeMoreIconTint,
        )
    }

    // 1. Header `···` Liquid Glass More Menu (aligned 1:1 with SettingsPickerRow anchorContent handoff)
    val headerMenuVisible = subModalUiState.headerMoreMenuOpenState.value && retainedSeriesBlock != null
    val headerMenuItems = remember(
        retainedSeriesBlock?.key,
        seriesDrawerGridMode,
        palette.text,
    ) {
        listOf(
            VitroGlassPopoverItem(
                label = if (seriesDrawerGridMode) "切换为列表视图" else "切换为网格视图",
                icon = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                onClick = {
                    subModalUiState.closeHeaderMoreMenu()
                    onToggleGridMode()
                },
            ),
            VitroGlassPopoverItem(
                label = "调整分卷顺序",
                icon = Icons.Rounded.SwapVert,
                onClick = {
                    subModalUiState.toggleReorderMode()
                },
            ),
            VitroGlassPopoverItem(
                label = "批量选择分卷",
                icon = Icons.Rounded.CheckCircleOutline,
                onClick = {
                    subModalUiState.enterManageMode()
                },
            ),
            VitroGlassPopoverItem(
                label = "重命名系列",
                icon = Icons.Rounded.Edit,
                onClick = {
                    subModalUiState.closeHeaderMoreMenu()
                    retainedSeriesBlock?.let { subModalUiState.renamingSeriesBlockState.value = it }
                },
            ),
        )
    }
    VitroGlassPopoverMenu(
        visible = headerMenuVisible,
        anchorBoundsInRoot = subModalUiState.headerMoreAnchorRectState.value,
        items = headerMenuItems,
        palette = palette,
        onDismiss = { subModalUiState.closeHeaderMoreMenu() },
        backdrop = effectiveSeriesDialogBackdrop,
        width = 188.dp,
        anchorCornerDp = 16.dp,
        anchorContent = headerAnchorContent,
        tintOverride = Color.Unspecified,
        onPresentingChanged = { presenting ->
            subModalUiState.headerMorePresentingState.value = presenting
        },
        onOrbVisibilityChanged = { orbAlpha ->
            subModalUiState.headerMoreOrbVisibilityState.floatValue = orbAlpha
        },
    )

    // 2. Single-Volume Borderless `···` Liquid Glass Menu (aligned 1:1 with SettingsPickerRow anchorContent handoff)
    val activeContextBook = subModalUiState.volumeContextBookState.value
    val retainedContextBookRef = remember { arrayOfNulls<BookEntry>(1) }
    if (activeContextBook != null) {
        retainedContextBookRef[0] = activeContextBook
    } else if (!subModalUiState.volumeContextPresentingState.value) {
        retainedContextBookRef[0] = null
    }
    val displayContextBook = activeContextBook ?: retainedContextBookRef[0]
    val volumeMenuItems = remember(
        displayContextBook?.id,
        retainedSeriesBlock?.books?.size,
        dangerFg,
    ) {
        val target = displayContextBook
        if (target == null) {
            emptyList()
        } else {
            listOf(
                VitroGlassPopoverItem(
                    label = "编辑信息",
                    icon = Icons.Rounded.Edit,
                    onClick = {
                        subModalUiState.closeVolumeContextMenu()
                        onEditBook(target)
                    },
                ),
                VitroGlassPopoverItem(
                    label = "从头阅读",
                    icon = Icons.Rounded.Replay,
                    onClick = {
                        subModalUiState.closeVolumeContextMenu()
                        onRestartReading(target.id)
                    },
                ),
                VitroGlassPopoverItem(
                    label = "移出系列",
                    icon = Icons.Rounded.RemoveCircleOutline,
                    tint = dangerFg,
                    onClick = {
                        val willCollapse = (retainedSeriesBlock?.books?.size ?: 0) <= 2
                        subModalUiState.closeVolumeContextMenu()
                        onRemoveFromSeries(target.id)
                        if (willCollapse) {
                            activeSeriesBlockKeyState.value = null
                        }
                    },
                ),
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = activeContextBook != null && retainedSeriesBlock != null,
        anchorBoundsInRoot = subModalUiState.volumeContextAnchorRectState.value,
        items = volumeMenuItems,
        palette = palette,
        onDismiss = { subModalUiState.closeVolumeContextMenu() },
        backdrop = effectiveSeriesDialogBackdrop,
        width = 168.dp,
        anchorCornerDp = 16.dp,
        anchorContent = volumeAnchorContent,
        tintOverride = Color.Unspecified,
        onPresentingChanged = { presenting ->
            subModalUiState.volumeContextPresentingState.value = presenting
            if (!presenting && subModalUiState.volumeContextBookState.value == null) {
                subModalUiState.volumeContextActiveBookIdState.value = null
            }
        },
        onOrbVisibilityChanged = { orbAlpha ->
            subModalUiState.volumeContextOrbVisibilityState.floatValue = orbAlpha
        },
    )

    // 3. Series Rename Bottom Sheet
    ShelfSeriesVolumeAndRenameDialogs(
        renamingSeriesBlock = subModalUiState.renamingSeriesBlockState.value,
        onDismissRename = { subModalUiState.renamingSeriesBlockState.value = null },
        palette = palette,
        activeScreenBackdrop = effectiveSeriesDialogBackdrop,
        activeSeriesBlockKeyState = activeSeriesBlockKeyState,
        onGroupSeries = onGroupSeries,
    )
}
