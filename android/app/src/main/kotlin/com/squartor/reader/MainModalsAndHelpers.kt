package com.squartor.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.FlClashNavigationDock
import com.squartor.reader.ui.glass.GeminiCornerToneState
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.drawGeminiCornerAmbientGlowTextures
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.StatsDetailScreen
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.max
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import com.squartor.reader.ui.glass.VitroPopoverHostState
import com.squartor.reader.ui.state.ImportActivity

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.MainSubpagesAndDockLayer(
    viewModel: AppViewModel,
    style: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    isPowerSave: Boolean,
    needRootBackdrop: Boolean,
    rootBackdrop: GlassBackdrop,
    activeDockBackdrop: GlassBackdrop?,
    popoverHostState: VitroPopoverHostState,
    shelves: List<String>,
    displayTabBooks: List<BookEntry>,
    displayTabDailyTotals: Map<String, Int>,
    displayTabStats: Map<String, Map<String, Int>>,
    importActivity: ImportActivity?,
    importInProgress: Boolean,
    importProgress: Float,
    importJustCompleted: Boolean,
    errorMessage: String?,
    selectedTabState: MutableIntState,
    showStatsDetailState: MutableState<Boolean>,
    showImportPageState: MutableState<Boolean>,
    shelfSelectionModeState: MutableState<Boolean>,
    shelfBatchAllSelectedState: State<Boolean>,
    shelfBatchHasSelectionState: State<Boolean>,
    shelfBatchActionsState: State<ShelfBatchActions?>,
    shelfEnterBatchTokenState: MutableIntState,
    shelfSeriesSheetOpenState: MutableState<Boolean>,
    shelfSeriesSheetRenderedState: MutableState<Boolean>,
    settingsSubPageOpenState: MutableState<Boolean>,
    activeReaderBookIdState: State<String?>,
    hideDockState: State<Boolean>,
    dockOffscreenSettledState: MutableState<Boolean>,
    readerFullyOpaque: Boolean,
    showAddBookMenuState: MutableState<Boolean>,
    addPopoverPresentingState: MutableState<Boolean>,
    addOrbVisibilityState: MutableFloatState,
    showCreateShelfFromDockState: MutableState<Boolean>,
    addDockOrbBoundsState: MutableState<Rect?>,
    dockCenterIconCenterXPxState: MutableFloatState,
    stableOpenBook: (BookEntry) -> Unit,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
) {
    val createShelfDockVisibleState = remember { MutableTransitionState(false) }
    createShelfDockVisibleState.targetState = showCreateShelfFromDockState.value
    val createShelfDockRendered = createShelfDockVisibleState.currentState || createShelfDockVisibleState.targetState

        // 统计详情二级页（StatsDetailScreen 内部自行作用域化 detailBackdrop，避免顶部悬浮药丸自引用）
        AnimatedVisibility(
            visible = showStatsDetailState.value,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                initialOffsetX = { it },
            ),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
                targetOffsetX = { it },
            ),
        ) {
            BackHandler { showStatsDetailState.value = false }
            val detailBackdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalVitroBackdrop provides if (isPowerSave) null else detailBackdrop,
            ) {
                StatsDetailScreen(
                    books = displayTabBooks,
                    dailyTotals = displayTabDailyTotals,
                    bookStats = displayTabStats,
                    palette = palette,
                    onBack = { showStatsDetailState.value = false },
                    onOpenBook = stableOpenBook,
                )
            }
        }

        // 添加书籍二级页（全屏 iOS 27 液态玻璃导入工作台：多书选择 / 文件夹递归导入 / 快速建架）
        AnimatedVisibility(
            visible = showImportPageState.value,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 400f),
                initialOffsetX = { it },
            ),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 440f),
                targetOffsetX = { it },
            ),
        ) {
            BackHandler { showImportPageState.value = false }
            ImportBooksScreen(
                palette = palette,
                totalBooks = displayTabBooks.size,
                shelfCount = shelves.size,
                importActivity = importActivity,
                onPickFiles = onPickBookFiles,
                onPickFolder = onPickBookFolder,
                onAddShelf = viewModel::addShelf,
                onGoToShelf = {
                    showImportPageState.value = false
                    selectedTabState.intValue = 1
                },
                onBack = { showImportPageState.value = false },
            )
        }

    // 底部 Vitro 0.1.0 液态玻璃 Dock + 全页面统一的「添加书籍」悬浮弹出菜单
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = (navBarBottom.value * 0.65f + 16f).coerceIn(24f, 32f).dp
    val isShelfBatchDockActive by remember {
        derivedStateOf {
            selectedTabState.intValue == 1 &&
                shelfSelectionModeState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                activeReaderBookIdState.value == null
        }
    }
    LaunchedEffect(hideDockState.value, isShelfBatchDockActive) {
        if (hideDockState.value || isShelfBatchDockActive) {
            showAddBookMenuState.value = false
        }
    }
    val dockContextualAction = remember {
        DockContextualAction(
            icon = Icons.Rounded.Add,
            contentDescription = "添加书籍",
            onClick = { showAddBookMenuState.value = !showAddBookMenuState.value },
            onAnchorBoundsChanged = { rect -> addDockOrbBoundsState.value = rect },
            hideOrb = false,
            hideOrbProvider = { addPopoverPresentingState.value },
            orbVisibilityProvider = { addOrbVisibilityState.floatValue },
        )
    }
    val onDockTabSelected = remember(viewModel) {
        { next: Int ->
            showStatsDetailState.value = false
            showImportPageState.value = false
            showAddBookMenuState.value = false
            shelfSelectionModeState.value = false
            shelfSeriesSheetOpenState.value = false
            shelfSeriesSheetRenderedState.value = false
            settingsSubPageOpenState.value = false
            selectedTabState.intValue = next
            if (next == 3) {
                viewModel.refreshStorageStats()
            }
        }
    }
    val latestDockPickBookFiles by rememberUpdatedState(onPickBookFiles)
    val latestDockPickBookFolder by rememberUpdatedState(onPickBookFolder)
    val addMenuPopoverItems = remember {
        listOf(
            VitroGlassPopoverItem(
                label = "选择书籍导入",
                icon = Icons.Rounded.LibraryAdd,
                subItems = listOf(
                    VitroGlassPopoverItem(
                        label = "多选电子书文件",
                        icon = Icons.Rounded.UploadFile,
                        onClick = { latestDockPickBookFiles() },
                    ),
                    VitroGlassPopoverItem(
                        label = "扫描导入文件夹",
                        icon = Icons.Rounded.CreateNewFolder,
                        onClick = { latestDockPickBookFolder() },
                    ),
                ),
            ),
            VitroGlassPopoverItem(
                label = "批量选择",
                icon = Icons.Rounded.SelectAll,
                onClick = {
                    showStatsDetailState.value = false
                    showImportPageState.value = false
                    settingsSubPageOpenState.value = false
                    shelfSeriesSheetOpenState.value = false
                    shelfSeriesSheetRenderedState.value = false
                    selectedTabState.intValue = 1
                    shelfEnterBatchTokenState.intValue++
                },
            ),
            VitroGlassPopoverItem(
                label = "新建书架分组",
                icon = Icons.Rounded.BookmarkAdd,
                onClick = { showCreateShelfFromDockState.value = true },
            ),
        )
    }
    val sharedChevronHost = com.squartor.reader.ui.screens.LocalSharedPagerChevronHost.current
    if (sharedChevronHost != null) {
        val activeTab = selectedTabState.intValue
        val activeSlot = when (activeTab) {
            0 -> sharedChevronHost.tab0
            1 -> sharedChevronHost.tab1
            else -> null
        }
        val shouldShowChevron = activeSlot != null &&
            activeSlot.visible &&
            !hideDockState.value &&
            !isShelfBatchDockActive &&
            !showAddBookMenuState.value &&
            !shelfSeriesSheetOpenState.value &&
            !shelfSeriesSheetRenderedState.value
        val chevronPresenceAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (shouldShowChevron) 1f else 0f,
            animationSpec = androidx.compose.animation.core.tween(durationMillis = 160),
            label = "sharedChevronPresence",
        )
        val activeSlotState = rememberUpdatedState(activeSlot)
        val chevronActiveState = remember {
            androidx.compose.runtime.derivedStateOf {
                val tab = selectedTabState.intValue
                (tab == 0 || tab == 1) && !hideDockState.value && !shelfSeriesSheetOpenState.value
            }
        }
        val chevronVisibleState = remember {
            androidx.compose.runtime.derivedStateOf {
                val slot = activeSlotState.value
                slot != null &&
                    slot.visible &&
                    !hideDockState.value &&
                    !isShelfBatchDockActive &&
                    !showAddBookMenuState.value &&
                    !shelfSeriesSheetOpenState.value &&
                    !shelfSeriesSheetRenderedState.value
            }
        }
        if (chevronPresenceAlpha > 0.01f && activeSlot != null) {
            val accentColor = if (activeSlot.accentColor != Color.Unspecified) {
                activeSlot.accentColor
            } else {
                palette.accentText
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = dockBottom + 62.dp + 2.dp)
                    .graphicsLayer { alpha = chevronPresenceAlpha },
            ) {
                com.squartor.reader.ui.screens.PagerChevronCue(
                    accentColor = accentColor,
                    isAtLastPage = activeSlot.isAtLastPage,
                    isFlipping = activeSlot.isFlipping,
                    isActiveState = chevronActiveState,
                    isVisibleState = chevronVisibleState,
                    pagerTransitioningState = null,
                    forwardContentDescription = activeSlot.forwardContentDescription,
                    backwardContentDescription = activeSlot.backwardContentDescription,
                    anchorCenterXPxProvider = { dockCenterIconCenterXPxState.floatValue },
                    dragFadeProvider = { activeSlot.dragFadeProvider() },
                    onClick = { activeSlot.onClick() },
                )
            }
        }
    }

    FlClashNavigationDock(
        selectedIndex = 0,
        selectedIndexState = selectedTabState,
        palette = palette,
        hidden = hideDockState.value,
        onSelected = onDockTabSelected,
        contextualAction = dockContextualAction,
        onOffscreenSettledChanged = { dockOffscreenSettledState.value = it },
        backdrop = activeDockBackdrop,
        batchMode = isShelfBatchDockActive,
        batchAllSelected = shelfBatchAllSelectedState.value,
        batchHasSelection = shelfBatchHasSelectionState.value,
        onBatchSelectAll = { shelfBatchActionsState.value?.onSelectAll?.invoke() },
        onBatchMoveToShelf = { shelfBatchActionsState.value?.onMoveToShelf?.invoke() },
        onBatchMergeSeries = { shelfBatchActionsState.value?.onMergeSeries?.invoke() },
        onBatchDelete = { shelfBatchActionsState.value?.onDelete?.invoke() },
        onBatchExit = { shelfBatchActionsState.value?.onExit?.invoke() },
        importInProgress = importInProgress,
        importProgress = importProgress,
        importJustCompleted = importJustCompleted,
        unmountWhenOffscreen = false,
        suspendGlassBlur = readerFullyOpaque || (hideDockState.value && dockOffscreenSettledState.value),
        suspendBackgroundBlur = false,
        onCenterDestinationCenterXChanged = { cx ->
            if (abs(dockCenterIconCenterXPxState.floatValue - cx) > 0.25f) {
                dockCenterIconCenterXPxState.floatValue = cx
            }
        },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 20.dp, end = 20.dp, bottom = dockBottom)
            .graphicsLayer(),
    )

    // 根级 Vitro Popover 叠加宿主：位于 .glassBackdrop(rootBackdrop) 容器之外，杜绝自引用模糊与文字被 pane 遮盖
    VitroPopoverOverlayHost(
        hostState = popoverHostState,
        fallbackBackdrop = activeDockBackdrop,
    )

    // 全页面统一的「添加书籍」Vitro 弹性玻璃二级菜单（与书架右上角菜单同源，从 Dock `+` 球丝滑弹出）
    VitroGlassPopoverMenu(
        visible = showAddBookMenuState.value && !hideDockState.value && !isShelfBatchDockActive,
        onDismiss = { showAddBookMenuState.value = false },
        anchorBoundsInRoot = addDockOrbBoundsState.value,
        palette = palette,
        anchorIcon = Icons.Rounded.Add,
        anchorIconSize = 23.dp,
        anchorCornerDp = 29.dp,
        width = 218.dp,
        backdrop = activeDockBackdrop,
        onPresentingChanged = { addPopoverPresentingState.value = it },
        onOrbVisibilityChanged = { addOrbVisibilityState.floatValue = it },
        items = addMenuPopoverItems,
    )

    if (createShelfDockRendered) {
        var dockShelfNameInput by remember { mutableStateOf("") }
        LaunchedEffect(showCreateShelfFromDockState.value) {
            if (showCreateShelfFromDockState.value) {
                dockShelfNameInput = ""
            }
        }
        BackHandler(enabled = showCreateShelfFromDockState.value) {
            showCreateShelfFromDockState.value = false
        }
        val createShelfDockTransition = updateTransition(
            transitionState = createShelfDockVisibleState,
            label = "dockCreateShelfTransition",
        )
        val modalScaleProgress by createShelfDockTransition.animateFloat(
            transitionSpec = {
                if (targetState) {
                    spring(dampingRatio = 0.78f, stiffness = 440f)
                } else {
                    spring(dampingRatio = 0.96f, stiffness = 560f)
                }
            },
            label = "dockCreateShelfScale",
        ) { shown -> if (shown) 1f else 0f }
        val modalAlpha by createShelfDockTransition.animateFloat(
            transitionSpec = {
                tween(durationMillis = if (targetState) 180 else 140)
            },
            label = "dockCreateShelfAlpha",
        ) { shown -> if (shown) 1f else 0f }
        val accentOnGlass = if (isLight) {
            lerpColor(palette.accentText, Color.Black, 0.20f)
        } else {
            lerpColor(palette.accentText, Color.White, 0.12f)
        }
        val scrimInteraction = remember { MutableInteractionSource() }
        val cardInteraction = remember { MutableInteractionSource() }
        val fieldBgColor = if (isLight) {
            Color.Black.copy(alpha = 0.06f)
        } else {
            Color.White.copy(alpha = 0.09f)
        }
        val canConfirmCreate = dockShelfNameInput.trim().isNotEmpty()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(40f)
                .background(
                    Color.Black.copy(alpha = (if (isLight) 0.24f else 0.44f) * modalAlpha.coerceIn(0f, 1f)),
                )
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                ) {
                    showCreateShelfFromDockState.value = false
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .imePadding()
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = 0.86f + (1f - 0.86f) * modalScaleProgress
                        scaleX = s
                        scaleY = s
                        alpha = modalAlpha.coerceIn(0f, 1f)
                    }
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                    ) {}
                    .ios27GlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.ReaderSheet,
                        backdrop = if (needRootBackdrop) rootBackdrop else null,
                        isInteractive = false,
                        showContrastBorder = false,
                    )
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                CompositionLocalProvider(
                    LocalVitroBackdrop provides null,
                    LocalGlassDarkTheme provides !isLight,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "新建书架分组",
                            color = palette.text,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(fieldBgColor)
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                        ) {
                            if (dockShelfNameInput.isEmpty()) {
                                Text(
                                    text = "例如：轻小说、科幻、已完结",
                                    color = palette.muted.copy(alpha = 0.72f),
                                    fontSize = 14.5.sp,
                                )
                            }
                            BasicTextField(
                                value = dockShelfNameInput,
                                onValueChange = { dockShelfNameInput = it },
                                singleLine = true,
                                cursorBrush = SolidColor(accentOnGlass),
                                textStyle = TextStyle(
                                    color = palette.text,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(fieldBgColor)
                                    .clickable { showCreateShelfFromDockState.value = false }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "取消",
                                    color = palette.text.copy(alpha = 0.82f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (canConfirmCreate) {
                                            palette.primary.copy(alpha = if (isLight) 0.92f else 0.88f)
                                        } else {
                                            palette.primary.copy(alpha = 0.28f)
                                        },
                                    )
                                    .clickable(enabled = canConfirmCreate) {
                                        val trimmed = dockShelfNameInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            viewModel.addShelf(trimmed)
                                            selectedTabState.intValue = 1
                                        }
                                        showCreateShelfFromDockState.value = false
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "创建",
                                    color = Color.White.copy(alpha = if (canConfirmCreate) 1f else 0.6f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 错误提示横幅
    errorMessage?.let { msg ->
        val topPad = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(start = 20.dp, end = 20.dp, top = topPad + 10.dp)
                .fillMaxWidth()
                .ios27GlassSurface(
                    shape = RoundedCornerShape(20.dp),
                    palette = palette,
                    style = style,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = if (needRootBackdrop) rootBackdrop else null,
                    tintOverride = Color(0xFFFF3B30).copy(alpha = 0.14f),
                    showContrastBorder = false,
                )
                .clickable { viewModel.clearError() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = palette.accentText,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = msg,
                color = palette.text,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { viewModel.clearError() },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = palette.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private class TabTopFadeBrushCache(val bg: Color) {
    private var lastHeight = -1f
    var brush: Brush? = null
        private set

    fun ensureForHeight(h: Float): Brush {
        if (h == lastHeight && brush != null) return brush!!
        lastHeight = h
        val fadeEndY = (h * 0.56f).coerceAtLeast(1f)
        return Brush.verticalGradient(
            0.00f to bg,
            0.84f to bg,
            1.00f to bg.copy(alpha = 0f),
            startY = 0f,
            endY = fadeEndY,
        ).also { brush = it }
    }
}

/**
 * 全页面通用的底角单主色 Gemini 动态氛围光（置于页面最底层 Z=0）：
 * - 平稳期（!LocalPagerTransitioning）：绘制完整底色与底角氛围光供本页玻璃控件及 Dock 折射；
 * - 切页滑动期（topOnlyWhenPagerTransitioning && LocalPagerTransitioning）：下半屏透明，透出全局固定底角光，杜绝切页光影割裂。
 */
@Composable
internal fun AmbientSubpageBackground(
    palette: AppPalette,
    topOnlyWhenPagerTransitioning: Boolean = false,
    isAnimating: Boolean = true,
    isAnimatingState: State<Boolean>? = null,
    topLimitFraction: Float = 0.58f,
) {
    val isLight = palette.isLight
    val ambientSource = LocalReadingStyle.current.ambientGlowSource
    val glowState = LocalAmbientGlowColorsState.current
    val staticFallbackGlow = LocalAmbientGlowColors.current?.first
    val toneState = remember(isLight) { GeminiCornerToneState(isLight = isLight) }
    val topFadeCache = remember(palette.background) { TabTopFadeBrushCache(palette.background) }
    val pagerTransitioningState = LocalPagerTransitioningState.current
    val staticPagerTransitioning = LocalPagerTransitioning.current
    val rootHandlesBottomAmbient = LocalRootHandlesBottomAmbient.current
    val delegateTopToRoot = topOnlyWhenPagerTransitioning && rootHandlesBottomAmbient
    val latestIsAnimating = rememberUpdatedState(isAnimating)
    val resolvedAnimatingState = remember(isAnimatingState, delegateTopToRoot) {
        derivedStateOf {
            !delegateTopToRoot && (isAnimatingState?.value ?: latestIsAnimating.value)
        }
    }
    val flowSecondsState = rememberAmbientFlowSeconds(
        isActiveState = resolvedAnimatingState,
        minFrameIntervalNanos = 0L,
    )

    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val isPagerTransitioning = topOnlyWhenPagerTransitioning &&
            (delegateTopToRoot || (pagerTransitioningState?.value ?: staticPagerTransitioning))
        if (isPagerTransitioning) {
            // Keep top half opaque behind floating headers/chips while letting stationary root glow show seamlessly below
            drawRect(
                brush = topFadeCache.ensureForHeight(h),
                size = Size(w, h * 0.56f),
            )
            return@Canvas
        }
        drawRect(color = palette.background)
        val primaryGlow = if (ambientSource == AmbientGlowSource.appTheme) {
            palette.primary
        } else {
            glowState?.value?.first ?: staticFallbackGlow ?: palette.primary
        }
        val (cornerFilter, bridgeFilter) = toneState.ensureFilters(primaryGlow)
        drawGeminiCornerAmbientGlowTextures(
            isLight = isLight,
            cornerColorFilter = cornerFilter,
            bottomBridgeColorFilter = bridgeFilter,
            flowSeconds = flowSecondsState.floatValue,
            topLimitFraction = topLimitFraction,
        )
    }
}
