package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassBackdropVignette
import com.squartor.reader.ui.glass.LiquidGlassContactGroup
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27BaseTintAlpha
import kotlinx.coroutines.delay
import com.squartor.reader.ui.glass.ios27ChromeTint
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import java.io.File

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
    val renameMorphPresentingState: MutableState<Boolean> = mutableStateOf(false)
    val renameMorphFromMenuState: MutableState<Boolean> = mutableStateOf(false)
    val renameMorphOrbVisibilityState: MutableFloatState = mutableFloatStateOf(1f)

    val headerMoreMenuOpenState: MutableState<Boolean> = mutableStateOf(false)
    val headerMoreAnchorRectState: MutableState<Rect?> = mutableStateOf(null)
    val headerMoreMenuRectState: MutableState<Rect?> = mutableStateOf(null)
    val headerMorePresentingState: MutableState<Boolean> = mutableStateOf(false)
    val headerMoreOrbVisibilityState: MutableFloatState = mutableFloatStateOf(1f)

    val volumeContextBookState: MutableState<BookEntry?> = mutableStateOf(null)
    val volumeContextActiveBookIdState: MutableState<String?> = mutableStateOf(null)
    val volumeContextAnchorRectState: MutableState<Rect?> = mutableStateOf(null)
    val volumeContextMenuRectState: MutableState<Rect?> = mutableStateOf(null)
    val volumeContextPresentingState: MutableState<Boolean> = mutableStateOf(false)
    val volumeContextOrbVisibilityState: MutableFloatState = mutableFloatStateOf(1f)

    val editingVolumeBookState: MutableState<BookEntry?> = mutableStateOf(null)
    val editBookSheetPresentingState: MutableState<Boolean> = mutableStateOf(false)

    val showReadingStatusSheetState: MutableState<Boolean> = mutableStateOf(false)
    val readingStatusSheetPresentingState: MutableState<Boolean> = mutableStateOf(false)

    val backdropBakeRevisionState: MutableIntState = mutableIntStateOf(0)

    fun hasOpenPopover(): Boolean =
        headerMoreMenuOpenState.value ||
            volumeContextBookState.value != null ||
            renamingSeriesBlockState.value != null ||
            editingVolumeBookState.value != null ||
            showReadingStatusSheetState.value

    fun isDialogBackdropActive(): Boolean =
        renamingSeriesBlockState.value != null ||
            renameMorphPresentingState.value ||
            headerMoreMenuOpenState.value ||
            headerMorePresentingState.value ||
            volumeContextBookState.value != null ||
            volumeContextPresentingState.value ||
            editingVolumeBookState.value != null ||
            editBookSheetPresentingState.value ||
            showReadingStatusSheetState.value ||
            readingStatusSheetPresentingState.value

    fun headerMoreOrbAlpha(): Float =
        minOf(
            headerMoreOrbVisibilityState.floatValue,
            renameMorphOrbVisibilityState.floatValue,
        ).coerceIn(0f, 1f)

    fun volumeContextOrbAlpha(): Float =
        volumeContextOrbVisibilityState.floatValue.coerceIn(0f, 1f)

    fun volumeMoreOrbAlphaFor(bookId: String): Float =
        if (volumeContextActiveBookIdState.value != bookId) {
            1f
        } else {
            volumeContextOrbAlpha()
        }

    fun openHeaderMoreMenu() {
        volumeContextBookState.value = null
        editingVolumeBookState.value = null
        renamingSeriesBlockState.value = null
        // Hide the resting `···` orb synchronously BEFORE Frame-0 backdrop capture so we capture
        // ONCE with zero anchor-orb ghost and zero Frame-1 `orbHiddenMask` double-capture!
        headerMoreOrbVisibilityState.floatValue = 0f
        backdropBakeRevisionState.intValue++
        headerMoreMenuOpenState.value = true
    }

    fun closeHeaderMoreMenu() {
        headerMoreMenuOpenState.value = false
    }

    fun openRenameSeries(block: ShelfBookBlock) {
        volumeContextBookState.value = null
        editingVolumeBookState.value = null
        renameMorphFromMenuState.value = headerMoreMenuRectState.value != null
        headerMoreMenuOpenState.value = false
        renameMorphOrbVisibilityState.floatValue = 0f
        backdropBakeRevisionState.intValue++
        renamingSeriesBlockState.value = block
    }

    fun closeRenameSeries() {
        renamingSeriesBlockState.value = null
    }

    fun openVolumeContextMenu(book: BookEntry, anchorRect: Rect?) {
        headerMoreMenuOpenState.value = false
        renamingSeriesBlockState.value = null
        editingVolumeBookState.value = null
        volumeContextAnchorRectState.value = anchorRect
        volumeContextActiveBookIdState.value = book.id
        volumeContextOrbVisibilityState.floatValue = 0f
        backdropBakeRevisionState.intValue++
        volumeContextBookState.value = book
    }

    fun closeVolumeContextMenu() {
        volumeContextBookState.value = null
    }

    fun openEditVolumeBook(book: BookEntry) {
        headerMoreMenuOpenState.value = false
        renamingSeriesBlockState.value = null
        volumeContextBookState.value = null
        editBookSheetPresentingState.value = true
        backdropBakeRevisionState.intValue++
        editingVolumeBookState.value = book
    }

    fun closeEditVolumeBook() {
        editingVolumeBookState.value = null
    }

    fun openReadingStatusSheet() {
        headerMoreMenuOpenState.value = false
        renamingSeriesBlockState.value = null
        volumeContextBookState.value = null
        editingVolumeBookState.value = null
        readingStatusSheetPresentingState.value = true
        backdropBakeRevisionState.intValue++
        showReadingStatusSheetState.value = true
    }

    fun closeReadingStatusSheet() {
        showReadingStatusSheetState.value = false
    }

    fun closeAllPopovers() {
        headerMoreMenuOpenState.value = false
        volumeContextBookState.value = null
        renamingSeriesBlockState.value = null
        editingVolumeBookState.value = null
        showReadingStatusSheetState.value = false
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
        showReadingStatusSheetState.value = false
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

internal fun seriesVolumeMoreIconTint(palette: AppPalette): Color =
    palette.text.copy(alpha = if (palette.isLight) 0.48f else 0.56f)

@Composable
internal fun SeriesVolumeMoreDotsVisual(
    iconTint: Color,
) {
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier.size(width = 26.dp, height = 18.dp),
    ) {
        Icon(
            imageVector = SquartorIcons.MoreHoriz,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * Direction A — iOS 26 Native Floating Folder Chrome:
 * Floats cleanly OUTSIDE & BELOW the pure Book-Box card directly over the dimmed unblurred
 * Bookshelf backdrop for effortless one-handed thumb reach:
 * - Left: Non-clickable crisp white collection title + clean total-volume count (`N 本`),
 *   keeping renaming strictly inside the `···` popover menu.
 * - Right: Persistent 2-orb `LiquidGlassContactGroup` (`44.dp` fusing metaball `LiquidGlassOrb`s)
 *   refracting the exact dimmed backdrop (zero overexposure) and switching icons smoothly in place
 *   across Normal (`···` / `×`), Reorder (`×` cancel / `✓` save), and Batch Select (`SelectAll` / `✓` done).
 */
@Composable
internal fun ShelfSeriesModalHeader(
    drawerBlock: ShelfBookBlock,
    seriesSessionKey: String = drawerBlock.key,
    isSeriesOpen: Boolean = true,
    morphState: SeriesMorphState,
    reorderState: SeriesDragReorderState,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    activeScreenBackdrop: GlassSceneBackdrop?,
    backdropScrimAlpha: Float,
    backdropVignette: LiquidGlassBackdropVignette?,
    chromeAlphaProvider: () -> Float = { 1f },
    palette: AppPalette,
    accentOnGlass: Color,
    modifier: Modifier = Modifier,
) {
    val isReorderMode = subModalUiState.seriesReorderModeState.value
    val isManageMode = subModalUiState.seriesManageModeState.value
    val selectedCount = subModalUiState.selectedVolumeIdsState.value.size
    val workingBooks = reorderState.workingBooks
    val volumeCount by remember(reorderState) {
        derivedStateOf { reorderState.workingBooks.size }
    }
    val allSelected = volumeCount > 0 && selectedCount >= volumeCount
    val isLight = palette.isLight
    val headerMoreCoordsHolder = remember(seriesSessionKey) { arrayOfNulls<LayoutCoordinates>(1) }
    val orbSizeDp = SquartorDimensions.TopBarHeight
    // Unified dark-stage Liquid Glass + pure white icons (matching iOS 26 Photos/Games HUD
    // over dark/dimmed backdrops and aligning polarity 1:1 with the pure white left title).
    val orbIconTint = Color.White.copy(alpha = 0.94f)
    val orbAccentTint = if (isLight) palette.primarySoft else accentOnGlass

    // Snapshot pre-reorder book order on entering Reorder mode so tapping `[×]` (or system Back)
    // cleanly discards uncommitted draft changes and restores the exact original order, while `[✓]`
    // stays dimmed/disabled until a cover is actually reordered and then blooms into `.glassProminent`!
    var preReorderSnapshot by remember(seriesSessionKey) { mutableStateOf<List<BookEntry>?>(null) }
    var reorderCommittedExit by remember(seriesSessionKey) { mutableStateOf(false) }
    LaunchedEffect(isReorderMode) {
        if (isReorderMode) {
            reorderCommittedExit = false
            preReorderSnapshot = reorderState.workingBooks.toList()
        } else {
            val snap = preReorderSnapshot
            if (snap != null && !reorderCommittedExit) {
                reorderState.discardDraftOrder(snap)
            }
            reorderCommittedExit = false
            preReorderSnapshot = null
        }
    }
    val preReorderIds = remember(preReorderSnapshot) { preReorderSnapshot?.map { it.id } }
    val hasReorderChanges = isReorderMode &&
        preReorderIds != null &&
        reorderState.workingBooks.map { it.id } != preReorderIds

    LaunchedEffect(morphState.settledOpenState.value, isSeriesOpen) {
        if (isSeriesOpen && morphState.settledOpenState.value) {
            headerMoreCoordsHolder[0]?.takeIf { it.isAttached }?.let { coords ->
                subModalUiState.headerMoreAnchorRectState.value = coords.unclippedBoundsInRoot()
            }
        }
    }

    val headerMode = when {
        isManageMode -> 1
        isReorderMode -> 2
        else -> 0
    }
    val subtitleText = when {
        isManageMode && selectedCount > 0 -> "已选 $selectedCount 本"
        isManageMode -> "轻点封面多选书籍"
        isReorderMode -> "拖拽封面调整顺序"
        else -> "${workingBooks.size} 本"
    }
    val titleInk = Color.White
    val restingSubInk = Color.White.copy(alpha = 0.84f)
    val modeSubInk = Color.White.copy(alpha = 0.94f)
    val subtitleColor by animateColorAsState(
        targetValue = if (isReorderMode || isManageMode) modeSubInk else restingSubInk,
        animationSpec = tween(durationMillis = 180),
        label = "seriesFloatingHeaderSubtitleColor",
    )
    val titleShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.52f),
            offset = Offset(0f, 1.5f),
            blurRadius = 10f,
        )
    }

    val leftOrbDescription = when (headerMode) {
        1 -> if (allSelected) "取消全选" else "全选"
        2 -> "完成"
        else -> "系列更多操作"
    }
    val rightOrbDescription = when (headerMode) {
        1 -> "退出多选"
        2 -> "取消排序"
        else -> "关闭"
    }
    val leftOrbProminentProgress by animateFloatAsState(
        targetValue = if (headerMode == 2 && hasReorderChanges) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "seriesLeftOrbProminent",
    )
    val readingStyle = LocalReadingStyle.current
    val neutralLeftOrbGlassTint = remember(readingStyle.glassBlurLevel) {
        ios27ChromeTint(
            baseTintAlpha = ios27BaseTintAlpha(
                blur = readingStyle.glassBlurLevel,
                isDark = true,
            ),
            isDark = true,
        )
    }
    // Unified OKLCH theme accent `.glassProminent` confirm orb for reorder commit (`✓`)
    val prominentLeftOrbGlassTint = remember(palette.primary, isLight) {
        com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, !isLight).copy(alpha = 0.96f)
    }
    val resolvedLeftOrbTint = if (leftOrbProminentProgress > 0.005f) {
        lerpColor(neutralLeftOrbGlassTint, prominentLeftOrbGlassTint, leftOrbProminentProgress)
    } else {
        Color.Unspecified
    }
    val leftOrbIconAlpha by animateFloatAsState(
        targetValue = if (headerMode == 2 && !hasReorderChanges) 0.34f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "seriesLeftOrbIconAlpha",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Pure non-interactive title & total volume count (rename lives cleanly in `···` menu)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = drawerBlock.title,
                color = titleInk,
                style = SquartorTypography.PageHero.copy(
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    shadow = titleShadow,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            AnimatedContent(
                targetState = subtitleText,
                transitionSpec = {
                    (fadeIn(tween(170)) + slideInVertically(tween(170)) { it / 4 }) togetherWith
                        fadeOut(tween(110))
                },
                label = "seriesFloatingHeaderSubtitleSwitch",
            ) { textValue ->
                Text(
                    text = textValue,
                    color = subtitleColor,
                    style = SquartorTypography.Subhead.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        shadow = titleShadow,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        // Canonical single-pass AGSL Liquid Glass contact-fusion pair (true metaball fusion on drag!):
        // always keeps 2 circular 44dp icon orbs with the right orb permanently anchored as `×`
        // across Normal (`···` / `×`), Reorder (`✓` / `×`), and Batch Select (`SelectAll` / `×`).
        LiquidGlassContactGroup(
            palette = palette,
            variant = Ios27GlassVariant.Chrome,
            backdrop = activeScreenBackdrop,
            darkPaperOverride = true,
            tintOverride = Color.Unspecified,
            fusionSpacing = 10.dp,
            backdropScrimAlpha = backdropScrimAlpha,
            backdropVignette = backdropVignette,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidGlassOrb(
                    onTap = { liveRect ->
                        when (headerMode) {
                            1 -> subModalUiState.toggleSelectAll(reorderState.workingBooks.map { it.id })
                            2 -> {
                                if (hasReorderChanges) {
                                    reorderCommittedExit = true
                                    reorderState.commitDraftOrder()
                                    subModalUiState.seriesReorderModeState.value = false
                                }
                            }
                            else -> {
                                // Prefer exact resting 44dp orb bounds over press-swollen liveRect so the
                                // dual-lobe Glasmio popover opens from and lands back on the exact orb.
                                val resolved = headerMoreCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                                    ?: liveRect
                                if (resolved != null) {
                                    subModalUiState.headerMoreAnchorRectState.value = resolved
                                }
                                subModalUiState.openHeaderMoreMenu()
                            }
                        }
                    },
                    palette = palette,
                    size = orbSizeDp,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = activeScreenBackdrop,
                    darkPaperOverride = true,
                    tintOverride = resolvedLeftOrbTint,
                    maxPullX = SquartorMotion.StandardGlassDragPull,
                    maxPullY = SquartorMotion.StandardGlassDragPull,
                    enabled = isSeriesOpen && (headerMode != 2 || hasReorderChanges),
                    visibilityProvider = { (subModalUiState.headerMoreOrbAlpha() * chromeAlphaProvider()).coerceIn(0f, 1f) },
                    onPlaced = { coords ->
                        if (coords.isAttached) {
                            headerMoreCoordsHolder[0] = coords
                            if (isSeriesOpen && morphState.settledOpenState.value) {
                                subModalUiState.headerMoreAnchorRectState.value = coords.unclippedBoundsInRoot()
                            }
                        }
                    },
                    onBoundsChanged = { rect ->
                        if (isSeriesOpen && morphState.settledOpenState.value) {
                            subModalUiState.headerMoreAnchorRectState.value = rect
                        }
                    },
                    hapticFeedback = HapticFeedbackType.TextHandleMove,
                    contentDescription = leftOrbDescription,
                ) {
                    AnimatedContent(
                        targetState = headerMode to allSelected,
                        transitionSpec = {
                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.84f, animationSpec = tween(150))) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.84f, animationSpec = tween(100)))
                        },
                        contentAlignment = Alignment.Center,
                        label = "seriesLeftOrbIcon",
                    ) { (mode, isAllSel) ->
                        val icon = when (mode) {
                            1 -> if (isAllSel) SquartorIcons.CheckCircle else SquartorIcons.SelectAll
                            2 -> SquartorIcons.Check
                            else -> SquartorIcons.MoreHoriz
                        }
                        val tint = when {
                            mode == 1 && isAllSel -> orbAccentTint
                            mode == 2 && hasReorderChanges -> com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(prominentLeftOrbGlassTint)
                            mode == 2 -> orbIconTint.copy(alpha = orbIconTint.alpha * leftOrbIconAlpha)
                            else -> orbIconTint
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                LiquidGlassOrb(
                    onTap = {
                        when (headerMode) {
                            1 -> subModalUiState.exitManageMode()
                            2 -> {
                                reorderCommittedExit = false
                                reorderState.discardDraftOrder(preReorderSnapshot)
                                subModalUiState.seriesReorderModeState.value = false
                            }
                            else -> activeSeriesBlockKeyState.value = null
                        }
                    },
                    palette = palette,
                    size = orbSizeDp,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = activeScreenBackdrop,
                    darkPaperOverride = true,
                    tintOverride = Color.Unspecified,
                    maxPullX = SquartorMotion.StandardGlassDragPull,
                    maxPullY = SquartorMotion.StandardGlassDragPull,
                    enabled = isSeriesOpen,
                    visibilityProvider = { chromeAlphaProvider().coerceIn(0f, 1f) },
                    hapticFeedback = HapticFeedbackType.TextHandleMove,
                    contentDescription = rightOrbDescription,
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = null,
                        tint = orbIconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Floating 100% opaque solid L1 action pills for Series multi-select mode (aligned with DESIGN.md §2.1 / §4.4):
 * floats directly over the scrollable Series book card with zero opaque bottom slab, zero hairline divider,
 * and zero outer stroke/border, relying strictly on solid surface contrast + subtle [PrebakedOuterShadow]
 * elevation for the symmetric 2-pill batch actions (`阅读状态` / `移出`).
 */
@Composable
internal fun ShelfSeriesManageBottomBar(
    visible: Boolean,
    workingBooks: List<BookEntry>,
    subModalUiState: SeriesSubModalUiState,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    onRemoveFromSeries: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val selectedIds = subModalUiState.selectedVolumeIdsState.value
    val selectedBooks = remember(workingBooks, selectedIds) {
        if (selectedIds.isEmpty()) emptyList() else workingBooks.filter { it.id in selectedIds }
    }
    val selectedCount = selectedBooks.size
    val canBatchAct = selectedCount >= 1

    val pillHeightDp = 42.dp
    val btnShape = CircleShape
    val neutralSolidBg = if (isLight) SquartorSurfaces.InsetCardLight else SquartorSurfaces.InsetOrbDark
    val dangerFg = SquartorSurfaces.danger(isLight)
    val dangerSolidBg = if (isLight) Color(0xFFFDECEF) else Color(0xFF3C2327)
    val floatingShadowAlpha = if (isLight) 0.14f else 0.38f

    val batchLabelAlpha by animateFloatAsState(
        targetValue = if (canBatchAct) 1f else SquartorSurfaces.DisabledAlpha,
        animationSpec = tween(durationMillis = 180),
        label = "seriesManageBatchLabelAlpha",
    )

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
            initialOffsetY = { it },
        ) + fadeIn(animationSpec = tween(durationMillis = 200)),
        exit = slideOutVertically(
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
            targetOffsetY = { it },
        ) + fadeOut(animationSpec = tween(durationMillis = 150)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Modifier order: `.glassPressable(...)` BEFORE `.drawBehind`/`.clip`/`.background` so the press scale
            // and full-pill highlight halo cover 100% of the solid capsule edge-to-edge (zero unscaled outer rim).
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(pillHeightDp)
                    .glassPressable(
                        onClick = {
                            subModalUiState.openReadingStatusSheet()
                        },
                        shape = btnShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = canBatchAct,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = !isLight,
                    )
                    .drawBehind {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = 7.dp.toPx(),
                            tint = Color(0xFF0A0D18),
                            alpha = floatingShadowAlpha,
                            cornerRadiusPx = size.height * 0.5f,
                        )
                    }
                    .clip(btnShape)
                    .background(neutralSolidBg),
            ) {
                Text(
                    text = "阅读状态",
                    color = palette.text.copy(alpha = batchLabelAlpha),
                    style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(pillHeightDp)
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
                    )
                    .drawBehind {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = 7.dp.toPx(),
                            tint = Color(0xFF0A0D18),
                            alpha = floatingShadowAlpha,
                            cornerRadiusPx = size.height * 0.5f,
                        )
                    }
                    .clip(btnShape)
                    .background(dangerSolidBg),
            ) {
                Text(
                    text = if (selectedCount > 0) "移出 ($selectedCount)" else "移出",
                    color = dangerFg.copy(alpha = batchLabelAlpha),
                    style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold).copy(
                        fontFeatureSettings = "tnum",
                    ),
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
    isSeriesOpen: Boolean = true,
    seriesDrawerGridMode: Boolean,
    onToggleGridMode: () -> Unit,
    seriesDialogBackdropActive: Boolean,
    seriesDialogCompositeBackdrop: GlassSceneBackdrop?,
    activeScreenBackdrop: GlassSceneBackdrop?,
    activeSeriesBlockKeyState: MutableState<String?>,
    palette: AppPalette,
    onEditBook: (BookEntry) -> Unit,
    onUpdateBookMeta: ((bookId: String, title: String, author: String, coverFile: File?) -> Unit)? = null,
    onRestartReading: (String) -> Unit,
    onRestartReadingBooks: ((Set<String>) -> Unit)? = null,
    onMarkBooksFinished: ((Set<String>) -> Unit)? = null,
    onSetBooksShelved: ((Set<String>, Boolean) -> Unit)? = null,
    onRemoveFromSeries: (String) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
    onRenameSeriesInPlace: ((newKey: String, newTitle: String) -> Unit)? = null,
) {
    val effectiveSeriesDialogBackdrop = if (seriesDialogBackdropActive && retainedSeriesBlock != null && seriesDialogCompositeBackdrop != null) {
        seriesDialogCompositeBackdrop
    } else {
        activeScreenBackdrop
    }
    val isLight = palette.isLight
    // Unified dark-stage glass polarity matching the floating dark Liquid Glass `···` / `×` orbs
    // over the dimmed Bookshelf scrim so opening/closing the `···` popover has 0 polarity or
    // brightness jump in both Light and Dark themes.
    val darkHeaderMenuPalette = remember(palette, isLight) {
        if (!isLight) {
            palette
        } else {
            palette.copy(
                background = Color(0xFF000000),
                surface = Color(0xFF121214),
                card = Color(0xFF1C1C1E),
                cardAlt = Color(0xFF2C2C2E),
                line = Color(0xFF38383A),
                primary = palette.primarySoft,
                text = Color(0xFFF5F5F7),
                muted = Color(0xFF98989D),
                subtle = Color(0xFF636366),
            )
        }
    }
    val headerIconTint = Color.White.copy(alpha = 0.94f)
    val volumeMoreIconTint = seriesVolumeMoreIconTint(palette)
    val dangerFg = SquartorSurfaces.danger(isLight)
    // Always morph the closing `···` popover directly into the left orb's LIVE target icon
    // (`MoreHoriz` / `Check` for Reorder / `SelectAll` for Batch Select) and matching tint
    // so zero blank frosted disc or alpha/brightness pop ever occurs at landing handoff.
    val headerAnchorIcon = when {
        subModalUiState.seriesManageModeState.value -> SquartorIcons.SelectAll
        subModalUiState.seriesReorderModeState.value -> SquartorIcons.Check
        else -> SquartorIcons.MoreHoriz
    }
    val headerAnchorIconTint = if (subModalUiState.seriesReorderModeState.value) {
        headerIconTint.copy(alpha = headerIconTint.alpha * 0.34f)
    } else {
        headerIconTint
    }

    val volumeAnchorContent: @Composable () -> Unit = {
        SeriesVolumeMoreDotsVisual(iconTint = volumeMoreIconTint)
    }

    val renameActive = subModalUiState.renamingSeriesBlockState.value != null
    val editBookActive = subModalUiState.editingVolumeBookState.value != null
    val readingStatusActive = subModalUiState.showReadingStatusSheetState.value
    LaunchedEffect(isSeriesOpen) {
        if (!isSeriesOpen) {
            subModalUiState.headerMoreMenuOpenState.value = false
            subModalUiState.headerMorePresentingState.value = false
            subModalUiState.headerMoreOrbVisibilityState.floatValue = 1f
            subModalUiState.volumeContextBookState.value = null
            subModalUiState.volumeContextPresentingState.value = false
            subModalUiState.volumeContextOrbVisibilityState.floatValue = 1f
            subModalUiState.volumeContextActiveBookIdState.value = null
            subModalUiState.showReadingStatusSheetState.value = false
            subModalUiState.readingStatusSheetPresentingState.value = false
        }
    }
    LaunchedEffect(
        subModalUiState.headerMoreMenuOpenState.value,
        subModalUiState.headerMorePresentingState.value,
    ) {
        if (!subModalUiState.headerMoreMenuOpenState.value && !subModalUiState.headerMorePresentingState.value) {
            subModalUiState.headerMoreOrbVisibilityState.floatValue = 1f
        }
    }
    LaunchedEffect(renameActive, subModalUiState.renameMorphPresentingState.value) {
        if (!renameActive && !subModalUiState.renameMorphPresentingState.value) {
            subModalUiState.renameMorphFromMenuState.value = false
            subModalUiState.renameMorphOrbVisibilityState.floatValue = 1f
        }
    }
    LaunchedEffect(
        subModalUiState.volumeContextBookState.value != null,
        subModalUiState.volumeContextPresentingState.value,
    ) {
        if (subModalUiState.volumeContextBookState.value == null && !subModalUiState.volumeContextPresentingState.value) {
            subModalUiState.volumeContextOrbVisibilityState.floatValue = 1f
        }
    }
    LaunchedEffect(editBookActive) {
        if (editBookActive) {
            subModalUiState.editBookSheetPresentingState.value = true
        } else if (subModalUiState.editBookSheetPresentingState.value) {
            // Keep Series modal pre-blurred backdrop alive through BookMetaEditBottomSheet's slide-down exit.
            delay(380L)
            subModalUiState.editBookSheetPresentingState.value = false
        }
    }
    LaunchedEffect(readingStatusActive) {
        if (readingStatusActive) {
            subModalUiState.readingStatusSheetPresentingState.value = true
        } else if (subModalUiState.readingStatusSheetPresentingState.value) {
            delay(380L)
            subModalUiState.readingStatusSheetPresentingState.value = false
        }
    }

    // 1. Header `···` Liquid Glass More Menu (real 44.dp LiquidGlassOrb dual-lobe Glasmio handoff!)
    val headerMenuVisible = subModalUiState.headerMoreMenuOpenState.value &&
        retainedSeriesBlock != null &&
        !renameActive
    val headerMenuItems = remember(
        retainedSeriesBlock?.key,
        retainedSeriesBlock?.title,
        seriesDrawerGridMode,
        palette.text,
    ) {
        listOf(
            VitroGlassPopoverItem(
                label = if (seriesDrawerGridMode) "切换为列表视图" else "切换为网格视图",
                icon = if (seriesDrawerGridMode) SquartorIcons.ViewList else SquartorIcons.GridView,
                onClick = {
                    subModalUiState.closeHeaderMoreMenu()
                    onToggleGridMode()
                },
            ),
            VitroGlassPopoverItem(
                label = "调整分卷顺序",
                icon = SquartorIcons.SwapVert,
                onClick = {
                    subModalUiState.toggleReorderMode()
                },
            ),
            VitroGlassPopoverItem(
                label = "批量选择分卷",
                icon = SquartorIcons.CheckCircleOutline,
                onClick = {
                    subModalUiState.enterManageMode()
                },
            ),
            VitroGlassPopoverItem(
                label = "重命名系列",
                icon = SquartorIcons.Edit,
                onClick = {
                    retainedSeriesBlock?.let { subModalUiState.openRenameSeries(it) }
                        ?: subModalUiState.closeHeaderMoreMenu()
                },
            ),
        )
    }
    if (isSeriesOpen) {
        VitroGlassPopoverMenu(
            visible = headerMenuVisible,
            anchorBoundsInRoot = subModalUiState.headerMoreAnchorRectState.value,
            items = headerMenuItems,
            palette = darkHeaderMenuPalette,
            onDismiss = { subModalUiState.closeHeaderMoreMenu() },
            backdrop = effectiveSeriesDialogBackdrop,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = headerAnchorIcon,
            anchorIconSize = 20.dp,
            anchorIconTint = headerAnchorIconTint,
            tintOverride = Color.Unspecified,
            onPresentingChanged = { presenting ->
                subModalUiState.headerMorePresentingState.value = presenting
            },
            onOrbVisibilityChanged = { orbAlpha ->
                subModalUiState.headerMoreOrbVisibilityState.floatValue = orbAlpha
            },
            onTargetBoundsChanged = { rect ->
                subModalUiState.headerMoreMenuRectState.value = rect
            },
        )
    }

    // 2. Single-Volume Borderless Liquid Glass Context Menu (long-press cover or list `···`)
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
        onUpdateBookMeta != null,
    ) {
        val target = displayContextBook
        if (target == null) {
            emptyList()
        } else {
            buildList {
                add(
                    VitroGlassPopoverItem(
                        label = "编辑信息",
                        icon = SquartorIcons.Edit,
                        onClick = {
                            if (onUpdateBookMeta != null) {
                                subModalUiState.openEditVolumeBook(target)
                            } else {
                                subModalUiState.closeVolumeContextMenu()
                                onEditBook(target)
                            }
                        },
                    ),
                )
                add(
                    VitroGlassPopoverItem(
                        label = "移出系列",
                        icon = SquartorIcons.RemoveCircleOutline,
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
    }
    if (isSeriesOpen) {
        VitroGlassPopoverMenu(
            visible = activeContextBook != null && retainedSeriesBlock != null && !editBookActive,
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
            onTargetBoundsChanged = { rect ->
                subModalUiState.volumeContextMenuRectState.value = rect
            },
        )
    }

    // 3. Series Rename Liquid Glass Morphing Panel: morphs directly from the open `···` dropdown
    // menu on open and collapses smoothly back into the `···` orb on close via closeAnchorBoundsInRoot.
    val renameFromMenu = subModalUiState.renameMorphFromMenuState.value &&
        subModalUiState.headerMoreMenuRectState.value != null
    val renameAnchorRect = if (renameFromMenu) {
        subModalUiState.headerMoreMenuRectState.value
    } else {
        subModalUiState.headerMoreAnchorRectState.value
    }
    val renameCloseAnchorRect = if (renameFromMenu) {
        subModalUiState.headerMoreAnchorRectState.value
    } else {
        null
    }
    val renameAnchorCorner = 22.dp
    val renameOrbAnchorContent: (@Composable () -> Unit) = {
        Icon(
            imageVector = headerAnchorIcon,
            contentDescription = null,
            tint = headerIconTint,
            modifier = Modifier.size(20.dp),
        )
    }
    ShelfSeriesVolumeAndRenameDialogs(
        renamingSeriesBlock = subModalUiState.renamingSeriesBlockState.value,
        onDismissRename = { subModalUiState.closeRenameSeries() },
        palette = palette,
        activeScreenBackdrop = effectiveSeriesDialogBackdrop,
        activeSeriesBlockKeyState = activeSeriesBlockKeyState,
        onGroupSeries = onGroupSeries,
        onRenameSeriesInPlace = onRenameSeriesInPlace,
        anchorBoundsInRoot = renameAnchorRect,
        closeAnchorBoundsInRoot = renameCloseAnchorRect,
        anchorCornerDp = renameAnchorCorner,
        anchorContent = renameOrbAnchorContent,
        onPresentingChanged = { presenting ->
            subModalUiState.renameMorphPresentingState.value = presenting
        },
        onOrbVisibilityChanged = { orbAlpha ->
            subModalUiState.renameMorphOrbVisibilityState.floatValue = orbAlpha
        },
    )

    // 4. Single-Volume Edit Info Canonical Bottom Liquid Glass Sheet (pure metadata edit)
    if (onUpdateBookMeta != null) {
        BookMetaEditBottomSheet(
            visible = editBookActive,
            book = subModalUiState.editingVolumeBookState.value,
            palette = palette,
            backdrop = effectiveSeriesDialogBackdrop,
            zIndex = 88f,
            onDismiss = { subModalUiState.closeEditVolumeBook() },
            onSave = { id, title, author, coverFile ->
                onUpdateBookMeta(id, title, author, coverFile)
                subModalUiState.closeEditVolumeBook()
            },
        )
    }

    // 5. Series Multi-Select Unified Reading Status Bottom Sheet (`重读` / `已读完` + `搁置/移出搁置`)
    val selectedSeriesIds = subModalUiState.selectedVolumeIdsState.value
    val selectedSeriesVolumes = remember(retainedSeriesBlock?.books, selectedSeriesIds) {
        val all = retainedSeriesBlock?.books.orEmpty()
        if (selectedSeriesIds.isEmpty()) emptyList() else all.filter { it.id in selectedSeriesIds }
    }
    BatchReadingStatusBottomSheet(
        visible = readingStatusActive && selectedSeriesVolumes.isNotEmpty(),
        selectedBooks = selectedSeriesVolumes,
        palette = palette,
        backdrop = effectiveSeriesDialogBackdrop,
        zIndex = 88f,
        onDismiss = { subModalUiState.closeReadingStatusSheet() },
        onRestartReading = { ids ->
            if (onRestartReadingBooks != null) {
                onRestartReadingBooks(ids)
            } else {
                ids.forEach(onRestartReading)
            }
            subModalUiState.exitManageMode()
        },
        onMarkFinished = { ids ->
            onMarkBooksFinished?.invoke(ids)
            subModalUiState.exitManageMode()
        },
        onSetShelved = { ids, shelved ->
            onSetBooksShelved?.invoke(ids, shelved)
            subModalUiState.exitManageMode()
        },
    )
}
