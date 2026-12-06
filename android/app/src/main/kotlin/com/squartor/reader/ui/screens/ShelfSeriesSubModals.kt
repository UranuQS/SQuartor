package com.squartor.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27EmbeddedIconButton
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared UI state container for Series modal top controls, single-book action popover anchor/orb
 * coordination, and the Liquid Glass series rename dialog.
 */
@Stable
internal class SeriesSubModalUiState {
    val seriesReorderModeState: MutableState<Boolean> = mutableStateOf(false)
    val seriesActionAnchorRectState: MutableState<Rect?> = mutableStateOf(null)
    val seriesActionPresentingState: MutableState<Boolean> = mutableStateOf(false)
    val seriesActionOrbVisibilityState: MutableFloatState = mutableFloatStateOf(1f)
    val lastSeriesActionBookIdState: MutableState<String?> = mutableStateOf(null)
    val renamingSeriesBlockState: MutableState<ShelfBookBlock?> = mutableStateOf(null)

    fun isDialogBackdropActive(seriesActionTargetBook: BookEntry?): Boolean =
        seriesActionTargetBook != null ||
            seriesActionPresentingState.value ||
            renamingSeriesBlockState.value != null

    fun openBookActions(
        book: BookEntry,
        anchorRect: Rect?,
        seriesActionTargetBookState: MutableState<BookEntry?>,
    ) {
        lastSeriesActionBookIdState.value = book.id
        seriesActionAnchorRectState.value = anchorRect
        seriesActionTargetBookState.value = book
    }

    fun actionOrbVisibilityFor(
        bookId: String,
        seriesActionTargetBookState: State<BookEntry?>,
    ): Float {
        val isActiveOrb = seriesActionTargetBookState.value?.id == bookId ||
            (seriesActionPresentingState.value && lastSeriesActionBookIdState.value == bookId)
        return if (isActiveOrb) seriesActionOrbVisibilityState.floatValue else 1f
    }

    fun onActionMenuPresentingChanged(presenting: Boolean) {
        seriesActionPresentingState.value = presenting
        if (!presenting) {
            lastSeriesActionBookIdState.value = null
        }
    }

    fun onActionMenuOrbVisibilityChanged(frac: Float) {
        seriesActionOrbVisibilityState.floatValue = frac
    }
}

@Composable
internal fun rememberSeriesSubModalUiState(): SeriesSubModalUiState = remember {
    SeriesSubModalUiState()
}

/**
 * Floating Series modal top bar (title, author/progress/reorder hint, reorder toggle, grid/list toggle,
 * rename button, and close button).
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
    val headerSlidePx = with(density) { 6.dp.toPx() }
    val isReorderMode = subModalUiState.seriesReorderModeState.value
    val volumeCount by remember(reorderState) {
        derivedStateOf { reorderState.workingBooks.size }
    }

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
                val headerAlpha = smoothstepSeries(((boundsT - 0.56f) / 0.34f).coerceIn(0f, 1f))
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
                    text = if (isReorderMode) {
                        "$volumeCount 卷 · 拖拽排序，点 ✓ 保存"
                    } else {
                        val drawerAllFinished = drawerBlock.books.isNotEmpty() && drawerBlock.books.all { it.isFinished }
                        "${drawerBlock.author} · $volumeCount 卷 · 平均 ${com.squartor.reader.model.formatReadingProgressPercent(drawerBlock.progress, drawerAllFinished)}%"
                    },
                    color = if (isReorderMode) {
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
            Spacer(modifier = Modifier.width(8.dp))
            // Plan A Header Controls (#11): borderless floating action icons + ultra-light borderless circular `×`
            val closeBgColor = if (palette.isLight) {
                Color.Black.copy(alpha = 0.06f)
            } else {
                Color.White.copy(alpha = 0.09f)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSeriesOpen) {
                    Ios27EmbeddedIconButton(
                        icon = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                        contentDescription = if (isReorderMode) "完成排序" else "调整分卷排序",
                        palette = palette,
                        size = 32.dp,
                        iconSize = 18.dp,
                        tint = if (isReorderMode) accentOnGlass else palette.text.copy(alpha = 0.86f),
                        active = isReorderMode,
                        activeAccentColor = accentOnGlass,
                        animateIconChange = true,
                        bare = true,
                        onClick = {
                            subModalUiState.seriesReorderModeState.value = !isReorderMode
                        },
                    )
                    Ios27EmbeddedIconButton(
                        icon = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = if (seriesDrawerGridMode) "切换列表视图" else "切换网格视图",
                        palette = palette,
                        size = 32.dp,
                        iconSize = 18.dp,
                        tint = palette.text.copy(alpha = 0.86f),
                        animateIconChange = true,
                        bare = true,
                        onClick = onToggleGridMode,
                    )
                    Ios27EmbeddedIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = "重命名系列",
                        palette = palette,
                        size = 32.dp,
                        iconSize = 17.dp,
                        tint = palette.text.copy(alpha = 0.86f),
                        bare = true,
                        onClick = { subModalUiState.renamingSeriesBlockState.value = drawerBlock },
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = if (isReorderMode) accentOnGlass else palette.text.copy(alpha = 0.86f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = 0.86f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = 0.86f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(closeBgColor)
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
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/**
 * Sub-modal layer for the Series modal: hosts the single-book action Liquid Glass popover
 * (`编辑书籍信息 / 移出当前系列`) and the Liquid Glass series rename dialog (`重命名系列分组`),
 * preserving Batch 40 composite refraction backdrop so glass refracts the Series modal's book covers.
 */
@Composable
internal fun ShelfSeriesSubModalsHost(
    seriesActionTargetBookState: MutableState<BookEntry?>,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlock: ShelfBookBlock?,
    retainedSeriesBlock: ShelfBookBlock?,
    seriesDrawerGridMode: Boolean,
    seriesDialogBackdropActive: Boolean,
    seriesDialogCompositeBackdrop: GlassBackdrop?,
    activeScreenBackdrop: GlassBackdrop?,
    seriesTileCoverCoords: Map<String, LayoutCoordinates>,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    powerSave: Boolean,
    onLaunchBook: (BookEntry, Rect?, HeroLandingSlotKind) -> Unit,
    onEditBook: (BookEntry) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit = {},
    onGroupSeries: (Set<String>, String) -> Unit,
) {
    val effectiveSeriesDialogBackdrop = when {
        powerSave -> null
        seriesDialogBackdropActive && retainedSeriesBlock != null && seriesDialogCompositeBackdrop != null ->
            seriesDialogCompositeBackdrop
        else -> activeScreenBackdrop
    }
    ShelfSeriesVolumeAndRenameDialogs(
        seriesActionTargetBookState = seriesActionTargetBookState,
        seriesActionAnchorRectState = subModalUiState.seriesActionAnchorRectState,
        renamingSeriesBlock = subModalUiState.renamingSeriesBlockState.value,
        onDismissRename = { subModalUiState.renamingSeriesBlockState.value = null },
        parentBlock = retainedSeriesBlock ?: activeSeriesBlock,
        palette = palette,
        activeScreenBackdrop = effectiveSeriesDialogBackdrop,
        seriesTileCoverCoords = seriesTileCoverCoords,
        activeSeriesBlockKeyState = activeSeriesBlockKeyState,
        seriesReorderModeState = subModalUiState.seriesReorderModeState,
        onLaunchBook = { target, bounds ->
            onLaunchBook(
                target,
                bounds,
                if (seriesDrawerGridMode) HeroLandingSlotKind.SeriesGrid else HeroLandingSlotKind.SeriesList,
            )
        },
        onEditBook = onEditBook,
        onRemoveFromSeries = onRemoveFromSeries,
        onRestartReading = onRestartReading,
        onGroupSeries = onGroupSeries,
        onActionMenuPresentingChanged = subModalUiState::onActionMenuPresentingChanged,
        onActionMenuOrbVisibilityChanged = subModalUiState::onActionMenuOrbVisibilityChanged,
    )
}
