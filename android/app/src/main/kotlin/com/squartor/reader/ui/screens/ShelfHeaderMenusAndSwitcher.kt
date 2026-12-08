package com.squartor.reader.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import com.kyant.backdrop.effects.blur
import kotlin.math.abs
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ShelfHeaderMenus(
    sortMode: ShelfSortMode,
    onSelectSortMode: (ShelfSortMode) -> Unit,
    showSortMenu: Boolean,
    onDismissSortMenu: () -> Unit,
    sortAnchorRect: Rect?,
    onSortPresentingChanged: (Boolean) -> Unit,
    onSortOrbVisibilityChanged: (Float) -> Unit,
    viewMode: ShelfViewMode,
    onSelectViewMode: (ShelfViewMode) -> Unit,
    browseMode: ShelfBrowseMode,
    onSelectBrowseMode: (ShelfBrowseMode) -> Unit,
    selectedShelf: String,
    onSelectShelf: (String) -> Unit,
    onAddShelf: (String) -> Unit,
    onRenameShelf: (String, String) -> Unit = { _, _ -> },
    showCreateShelfDialog: Boolean,
    onShowCreateShelfDialogChange: (Boolean) -> Unit,
    showShelfMenu: Boolean,
    onDismissShelfMenu: () -> Unit,
    shelfAnchorRect: Rect?,
    shelfPopoverPresenting: Boolean = false,
    onShelfPresentingChanged: (Boolean) -> Unit,
    onShelfOrbVisibilityChanged: (Float) -> Unit,
    customShelves: List<String>,
    onRequestDeleteShelf: (String) -> Unit,
    showMoreMenu: Boolean,
    onDismissMoreMenu: () -> Unit,
    moreAnchorRect: Rect?,
    onMorePresentingChanged: (Boolean) -> Unit,
    onMoreOrbVisibilityChanged: (Float) -> Unit,
    accentOnGlass: Color,
    palette: AppPalette,
    activeScreenBackdrop: GlassBackdrop?,
) {
    val haptics = LocalHapticFeedback.current
            val headerCornerDp = 22.dp
            // 顶部左侧书架切换 + 新建书架统一一镜到底液态玻璃形变容器（左上角胶囊 -> 菜单 -> 新建窗口 -> 缩回胶囊）
            val isLight = palette.isLight
            val density = LocalDensity.current
            val windowWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
            val createCardWidthDp = (windowWidthDp - 40.dp).coerceIn(280.dp, 360.dp)
            var showRenameShelfDialog by remember { mutableStateOf(false) }
            val liveEditorMode = when {
                showCreateShelfDialog -> 1 // Create
                showRenameShelfDialog && selectedShelf != DEFAULT_SHELF_NAME -> 2 // Rename
                else -> 0 // List
            }
            val panelActive = showShelfMenu || showCreateShelfDialog || showRenameShelfDialog
            // Freeze displayed mode & back-icon state while closing so Create/Rename never flips
            // back to the shelf list, swaps `<` to `×`, or jumps width/tint on Frame 0 of dismiss!
            var retainedEditorMode by remember { mutableIntStateOf(0) }
            var retainedHadMenuParent by remember { mutableStateOf(false) }
            if (panelActive) {
                retainedEditorMode = liveEditorMode
                retainedHadMenuParent = showShelfMenu
            }
            LaunchedEffect(panelActive, shelfPopoverPresenting) {
                if (!panelActive && !shelfPopoverPresenting) {
                    retainedEditorMode = 0
                    retainedHadMenuParent = false
                }
            }
            val displayedEditorMode = if (panelActive) liveEditorMode else retainedEditorMode
            val displayedHadMenuParent = if (panelActive) showShelfMenu else retainedHadMenuParent
            val inEditorMode = displayedEditorMode != 0
            val isRenameMode = displayedEditorMode == 2
            val morphedWidthDp by animateDpAsState(
                targetValue = if (inEditorMode) createCardWidthDp else 218.dp,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
                label = "shelfSwitcherCreateWidth",
            )
            val morphedCornerDp by animateDpAsState(
                targetValue = if (inEditorMode) 28.dp else 24.dp,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                label = "shelfSwitcherCreateCorner",
            )
            var shelfNameInput by remember { mutableStateOf("") }
            val createShelfFocusRequester = remember { FocusRequester() }
            val createShelfKeyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(showCreateShelfDialog, showRenameShelfDialog) {
                if (showCreateShelfDialog) {
                    shelfNameInput = ""
                    delay(100)
                    runCatching { createShelfFocusRequester.requestFocus() }
                    createShelfKeyboard?.show()
                } else if (showRenameShelfDialog) {
                    shelfNameInput = selectedShelf
                    delay(100)
                    runCatching { createShelfFocusRequester.requestFocus() }
                    createShelfKeyboard?.show()
                } else {
                    createShelfKeyboard?.hide()
                }
            }
            val readingStyle = LocalReadingStyle.current
            val createTintOverride = remember(inEditorMode, isLight, readingStyle.glassBlurLevel) {
                if (!inEditorMode) {
                    Color.Unspecified
                } else {
                    val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
                    if (isLight) {
                        Color(0xFFF7F8FC).copy(alpha = (0.78f + blur * 0.14f).coerceIn(0.76f, 0.92f))
                    } else {
                        Color(0xFF1A1C24).copy(alpha = (0.78f + blur * 0.14f).coerceIn(0.76f, 0.92f))
                    }
                }
            }
            val dismissAllShelfPanel: () -> Unit = {
                createShelfKeyboard?.hide()
                showRenameShelfDialog = false
                onShowCreateShelfDialogChange(false)
                onDismissShelfMenu()
            }
            val submitShelfEditor: () -> Unit = {
                val trimmed = shelfNameInput.trim()
                if (isRenameMode) {
                    val isValidRename = trimmed.isNotEmpty() &&
                        trimmed != DEFAULT_SHELF_NAME &&
                        trimmed != selectedShelf &&
                        trimmed !in customShelves
                    if (isValidRename) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRenameShelf(selectedShelf, trimmed)
                        onSelectShelf(trimmed)
                        dismissAllShelfPanel()
                    }
                } else if (trimmed.isNotEmpty() && trimmed != DEFAULT_SHELF_NAME) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddShelf(trimmed)
                    onSelectShelf(trimmed)
                    dismissAllShelfPanel()
                }
            }
            VitroGlassMorphingPanel(
                visible = panelActive,
                anchorBoundsInRoot = shelfAnchorRect,
                palette = palette,
                onDismiss = dismissAllShelfPanel,
                backdrop = activeScreenBackdrop,
                width = morphedWidthDp,
                horizontalMarginDp = 20.dp,
                anchorCornerDp = headerCornerDp,
                panelCornerDp = morphedCornerDp,
                tintOverride = createTintOverride,
                scrimAlpha = if (inEditorMode) (if (isLight) 0.16f else 0.36f) else 0f,
                onPresentingChanged = { onShelfPresentingChanged(it) },
                onOrbVisibilityChanged = { onShelfOrbVisibilityChanged(it) },
            ) {
                AnimatedContent(
                    targetState = inEditorMode,
                    transitionSpec = {
                        (fadeIn(tween(170, delayMillis = 40)) + scaleIn(initialScale = 0.96f, animationSpec = tween(200)))
                            .togetherWith(fadeOut(tween(110)))
                            .using(
                                SizeTransform(clip = true) { _, _ ->
                                    spring(dampingRatio = 0.82f, stiffness = 420f)
                                },
                            )
                    },
                    label = "shelfMenuToCreateMorph",
                ) { editingShelf ->
                    if (!editingShelf) {
                        var deleteShelfArmedInMenu by remember(showShelfMenu, selectedShelf) { mutableStateOf(false) }
                        val shelfMenuRows = buildList {
                            add(
                                ShelfSwitcherMenuEntry(
                                    key = "default",
                                    label = "默认书架",
                                    icon = Icons.Rounded.CollectionsBookmark,
                                    selected = selectedShelf == DEFAULT_SHELF_NAME,
                                    accentColor = accentOnGlass,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectShelf(DEFAULT_SHELF_NAME)
                                        onDismissShelfMenu()
                                    },
                                ),
                            )
                            customShelves.forEach { shelf ->
                                add(
                                    ShelfSwitcherMenuEntry(
                                        key = "shelf_$shelf",
                                        label = shelf,
                                        icon = Icons.Rounded.FolderOpen,
                                        selected = selectedShelf == shelf,
                                        accentColor = accentOnGlass,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectShelf(shelf)
                                            onDismissShelfMenu()
                                        },
                                    ),
                                )
                            }
                            var firstActionAdded = false
                            if (selectedShelf != DEFAULT_SHELF_NAME && selectedShelf in customShelves) {
                                add(
                                    ShelfSwitcherMenuEntry(
                                        key = "rename",
                                        label = "修改书架名",
                                        icon = Icons.Rounded.Edit,
                                        selected = false,
                                        accentColor = accentOnGlass,
                                        dividerBefore = true,
                                        onClick = {
                                            deleteShelfArmedInMenu = false
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showRenameShelfDialog = true
                                        },
                                    ),
                                )
                                firstActionAdded = true
                                add(
                                    ShelfSwitcherMenuEntry(
                                        key = "delete",
                                        label = if (deleteShelfArmedInMenu) "确认删除「$selectedShelf」" else "删除「$selectedShelf」",
                                        icon = Icons.Rounded.DeleteOutline,
                                        selected = deleteShelfArmedInMenu,
                                        accentColor = Color(0xFFEF4444),
                                        tintOverride = Color(0xFFEF4444),
                                        onClick = {
                                            if (!deleteShelfArmedInMenu) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                deleteShelfArmedInMenu = true
                                            } else {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                deleteShelfArmedInMenu = false
                                                onDismissShelfMenu()
                                                onRequestDeleteShelf(selectedShelf)
                                            }
                                        },
                                    ),
                                )
                            }
                            add(
                                ShelfSwitcherMenuEntry(
                                    key = "create",
                                    label = "新建书架",
                                    icon = Icons.Rounded.Add,
                                    selected = false,
                                    accentColor = accentOnGlass,
                                    tintOverride = accentOnGlass,
                                    dividerBefore = !firstActionAdded,
                                    onClick = {
                                        deleteShelfArmedInMenu = false
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showRenameShelfDialog = false
                                        onShowCreateShelfDialogChange(true)
                                    },
                                ),
                            )
                        }
                        ShelfSwitcherDraggableList(
                            rows = shelfMenuRows,
                            palette = palette,
                            visible = panelActive,
                        )
                    } else {
                        val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
                        val selectionColors = remember(accent) {
                            TextSelectionColors(
                                handleColor = accent,
                                backgroundColor = accent.copy(alpha = 0.24f),
                            )
                        }
                        var fieldFocused by remember { mutableStateOf(false) }
                        val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
                        val orbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
                        val trimmedInput = shelfNameInput.trim()
                        val canSubmit = if (isRenameMode) {
                            trimmedInput.isNotEmpty() &&
                                trimmedInput != DEFAULT_SHELF_NAME &&
                                trimmedInput != selectedShelf &&
                                trimmedInput !in customShelves
                        } else {
                            trimmedInput.isNotEmpty() && trimmedInput != DEFAULT_SHELF_NAME
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(32.dp)
                                        .glassPressable(
                                            onClick = {
                                                createShelfKeyboard?.hide()
                                                if (showShelfMenu) {
                                                    showRenameShelfDialog = false
                                                    onShowCreateShelfDialogChange(false)
                                                } else {
                                                    dismissAllShelfPanel()
                                                }
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = !isLight,
                                        )
                                        .clip(CircleShape)
                                        .background(orbBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (displayedHadMenuParent) Icons.Rounded.ChevronLeft else Icons.Rounded.Close,
                                        contentDescription = if (displayedHadMenuParent) "返回书架列表" else "取消",
                                        tint = palette.text.copy(alpha = 0.78f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                Text(
                                    text = if (isRenameMode) "修改书架名" else "新建书架",
                                    color = palette.text,
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(16.sp, FontWeight.Bold),
                                    maxLines = 1,
                                    modifier = Modifier.align(Alignment.Center),
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .height(32.dp)
                                        .then(
                                            if (canSubmit) {
                                                Modifier.glassPressable(
                                                    onClick = submitShelfEditor,
                                                    shape = CircleShape,
                                                    tier = GlassPressTier.CapsuleItem,
                                                    isDarkSurface = !isLight,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            if (canSubmit) {
                                                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                                            } else {
                                                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                                            },
                                        )
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (isRenameMode) "保存" else "创建",
                                        color = if (canSubmit) Color.White else palette.text.copy(alpha = 0.36f),
                                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                        maxLines = 1,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(trayBg)
                                    .then(
                                        if (fieldFocused) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                                shape = RoundedCornerShape(15.dp),
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clipToBounds(),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (shelfNameInput.isEmpty()) {
                                        Text(
                                            text = if (isRenameMode) "输入新的书架名称" else "例如：轻小说、推理、待看",
                                            color = palette.muted.copy(alpha = 0.70f),
                                            fontSize = 14.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                                        BasicTextField(
                                            value = shelfNameInput,
                                            onValueChange = { shelfNameInput = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = palette.text,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            cursorBrush = SolidColor(accent),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { submitShelfEditor() }),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(createShelfFocusRequester)
                                                .onFocusChanged { fieldFocused = it.isFocused },
                                        )
                                    }
                                }
                                if (shelfNameInput.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val clearInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                                            .clickable(
                                                interactionSource = clearInteraction,
                                                indication = null,
                                            ) { shelfNameInput = "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "清空",
                                            tint = palette.text.copy(alpha = 0.56f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. 独立窗口内 VitroGlassPopoverMenu 悬浮层（处于滚动容器外部，保持非空 items 以支撑收起形变动画）
            val sortMenuItems = remember(sortMode, haptics) {
                ShelfSortMode.entries.map { mode ->
                    VitroGlassPopoverItem(
                        label = mode.label,
                        selected = sortMode == mode,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSortMode(mode)
                        },
                    )
                }
            }
            VitroGlassPopoverMenu(
                visible = showSortMenu,
                anchorBoundsInRoot = sortAnchorRect,
                items = sortMenuItems,
                palette = palette,
                onDismiss = { onDismissSortMenu() },
                backdrop = activeScreenBackdrop,
                width = 188.dp,
                anchorCornerDp = headerCornerDp,
                anchorIcon = Icons.AutoMirrored.Rounded.Sort,
                anchorIconSize = 19.dp,
                onPresentingChanged = { onSortPresentingChanged(it) },
                onOrbVisibilityChanged = { onSortOrbVisibilityChanged(it) },
            )

            var deleteShelfArmed by remember { mutableStateOf(false) }
            LaunchedEffect(selectedShelf, showMoreMenu) {
                deleteShelfArmed = false
            }
            val moreMenuItems = remember(
                viewMode,
                browseMode,
                selectedShelf,
                customShelves,
                deleteShelfArmed,
                showMoreMenu,
                haptics,
            ) {
                buildList {
                    add(
                        VitroGlassPopoverItem(
                            label = "视图样式",
                            icon = if (viewMode == ShelfViewMode.Grid3) {
                                Icons.Rounded.GridView
                            } else {
                                Icons.AutoMirrored.Rounded.ViewList
                            },
                            subItems = ShelfViewMode.entries.map { mode ->
                                val modeIcon = when (mode) {
                                    ShelfViewMode.Grid3 -> Icons.Rounded.GridView
                                    ShelfViewMode.ListView -> Icons.AutoMirrored.Rounded.ViewList
                                }
                                VitroGlassPopoverItem(
                                    label = mode.label,
                                    selected = viewMode == mode,
                                    icon = modeIcon,
                                    onClick = {
                                        deleteShelfArmed = false
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectViewMode(mode)
                                    },
                                )
                            },
                        ),
                    )
                    add(
                        VitroGlassPopoverItem(
                            label = "浏览方式",
                            icon = Icons.Rounded.SwapVert,
                            subItems = ShelfBrowseMode.entries.map { mode ->
                                VitroGlassPopoverItem(
                                    label = mode.label,
                                    selected = browseMode == mode,
                                    onClick = {
                                        deleteShelfArmed = false
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectBrowseMode(mode)
                                    },
                                )
                            },
                        ),
                    )
                }
            }
            VitroGlassPopoverMenu(
                visible = showMoreMenu,
                anchorBoundsInRoot = moreAnchorRect,
                items = moreMenuItems,
                palette = palette,
                onDismiss = { onDismissMoreMenu() },
                backdrop = activeScreenBackdrop,
                width = 204.dp,
                anchorCornerDp = headerCornerDp,
                anchorIcon = Icons.Rounded.MoreHoriz,
                anchorIconSize = 19.dp,
                onPresentingChanged = { onMorePresentingChanged(it) },
                onOrbVisibilityChanged = { onMoreOrbVisibilityChanged(it) },
            )
}

private data class ShelfSwitcherMenuEntry(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val accentColor: Color,
    val tintOverride: Color = Color.Unspecified,
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Matches `VitroGlassPopoverMenu`'s finger-tracking highlight pill 1:1 (vertical drag across rows
 * smoothly glides the rounded selection pill with clock-tick haptics and activates on release),
 * while staying inside `VitroGlassMorphingPanel` so "新建书架 / 修改书架名" can morph in-place.
 */
@Composable
private fun ShelfSwitcherDraggableList(
    rows: List<ShelfSwitcherMenuEntry>,
    palette: AppPalette,
    visible: Boolean,
) {
    val isLight = palette.isLight
    val view = androidx.compose.ui.platform.LocalView.current
    val latestRows by rememberUpdatedState(rows)
    val rowRootBoundsMap = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    var boxTopInRootPx by remember { mutableFloatStateOf(0f) }
    var isTouching by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableStateOf<Int?>(null) }
    val highlightAlphaAnim = remember { Animatable(0f) }
    val highlightTopAnim = remember { Animatable(0f) }
    val highlightHeightAnim = remember { Animatable(0f) }

    fun localRowBounds(idx: Int): Pair<Float, Float>? {
        val (rootTop, h) = rowRootBoundsMap[idx] ?: return null
        if (h <= 1f) return null
        return (rootTop - boxTopInRootPx) to h
    }

    LaunchedEffect(visible, rows.size) {
        if (!visible) {
            isTouching = false
            hoveredIndex = null
            highlightAlphaAnim.animateTo(0f, tween(durationMillis = 75))
        }
    }
    LaunchedEffect(hoveredIndex, isTouching, rows.size, boxTopInRootPx) {
        val idx = hoveredIndex
        val bounds = idx?.let { localRowBounds(it) }
        if (isTouching && bounds != null) {
            val (targetTop, targetH) = bounds
            val jumpImmediate = highlightAlphaAnim.value < 0.06f
            if (jumpImmediate) {
                highlightTopAnim.snapTo(targetTop)
                highlightHeightAnim.snapTo(targetH)
            } else {
                launch {
                    highlightTopAnim.animateTo(targetTop, spring(dampingRatio = 0.80f, stiffness = 680f))
                }
                launch {
                    highlightHeightAnim.animateTo(targetH, spring(dampingRatio = 0.80f, stiffness = 680f))
                }
            }
            highlightAlphaAnim.animateTo(1f, tween(durationMillis = 65))
        } else {
            highlightAlphaAnim.animateTo(0f, tween(durationMillis = 155))
        }
    }

    fun resolveRowAt(pos: Offset, widthPx: Float): Int? {
        if (pos.x < -12f || pos.x > widthPx + 12f) return null
        val y = pos.y
        var minTop = Float.POSITIVE_INFINITY
        var maxBottom = Float.NEGATIVE_INFINITY
        var nearestIdx: Int? = null
        var nearestDist = Float.POSITIVE_INFINITY
        for (i in latestRows.indices) {
            val (top, h) = localRowBounds(i) ?: continue
            val bottom = top + h
            if (top < minTop) minTop = top
            if (bottom > maxBottom) maxBottom = bottom
            if (y >= top && y <= bottom) return i
            val dist = abs(y - (top + h * 0.5f))
            if (dist < nearestDist) {
                nearestDist = dist
                nearestIdx = i
            }
        }
        // When finger slides across the divider gap inside the menu's vertical span, snap smoothly
        // to the nearest row instead of returning null and flashing the static top row!
        return if (nearestIdx != null && y >= minTop - 8f && y <= maxBottom + 8f) nearestIdx else null
    }

    var containerWidthPx by remember { mutableIntStateOf(0) }
    val hoveredEntry = hoveredIndex?.let { rows.getOrNull(it) }
    val highlightTint = when {
        hoveredEntry?.tintOverride == Color(0xFFEF4444) -> Color(0xFFEF4444).copy(alpha = if (isLight) 0.12f else 0.22f)
        isLight -> Color.Black.copy(alpha = 0.075f)
        else -> Color.White.copy(alpha = 0.13f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onPlaced { coords ->
                boxTopInRootPx = coords.positionInRoot().y
                containerWidthPx = coords.size.width
            }
            .onSizeChanged { containerWidthPx = it.width }
            .pointerInput(visible) {
                if (!visible) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isTouching = true
                    var activeIdx = resolveRowAt(down.position, containerWidthPx.toFloat())
                    hoveredIndex = activeIdx
                    if (activeIdx != null) {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null) break
                        if (!change.pressed) {
                            val releaseIdx = resolveRowAt(change.position, containerWidthPx.toFloat()) ?: activeIdx
                            isTouching = false
                            hoveredIndex = null
                            if (releaseIdx != null) {
                                change.consume()
                                latestRows.getOrNull(releaseIdx)?.onClick?.invoke()
                            }
                            break
                        }
                        val nextIdx = resolveRowAt(change.position, containerWidthPx.toFloat())
                        if (nextIdx != activeIdx) {
                            activeIdx = nextIdx
                            hoveredIndex = nextIdx
                            if (nextIdx != null) {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                        if (change.position != change.previousPosition) {
                            change.consume()
                        }
                    }
                    isTouching = false
                    hoveredIndex = null
                }
            }
            .drawBehind {
                val a = highlightAlphaAnim.value
                val h = highlightHeightAnim.value
                if (a > 0.005f && h > 4f) {
                    val insetX = 6.dp.toPx()
                    val r = 14.dp.toPx()
                    drawRoundRect(
                        color = highlightTint.copy(alpha = highlightTint.alpha * a),
                        topLeft = Offset(insetX, highlightTopAnim.value),
                        size = Size((size.width - insetX * 2f).coerceAtLeast(1f), h),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            rows.forEachIndexed { idx, entry ->
                if (entry.dividerBefore) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .height(0.6.dp)
                            .background(palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)),
                    )
                }
                ShelfSwitcherMorphRow(
                    label = entry.label,
                    icon = entry.icon,
                    selected = entry.selected,
                    isDragHovered = isTouching && hoveredIndex == idx,
                    suppressStaticSelectedBg = isTouching,
                    palette = palette,
                    accentColor = entry.accentColor,
                    tintOverride = entry.tintOverride,
                    onClick = entry.onClick,
                    onPillPlacedInRoot = { rootTop, height ->
                        rowRootBoundsMap[idx] = rootTop to height
                    },
                )
            }
        }
    }
}

@Composable
private fun ShelfSwitcherMorphRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: AppPalette,
    accentColor: Color,
    tintOverride: Color = Color.Unspecified,
    isDragHovered: Boolean = false,
    suppressStaticSelectedBg: Boolean = false,
    onPillPlacedInRoot: ((Float, Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isLight = palette.isLight
    val contentTint = when {
        tintOverride != Color.Unspecified -> tintOverride
        selected -> accentColor
        else -> palette.text.copy(alpha = if (isLight) 0.88f else 0.92f)
    }
    val rowBg = if (selected && !suppressStaticSelectedBg) {
        palette.primary.copy(alpha = if (isLight) 0.09f else 0.16f)
    } else {
        Color.Transparent
    }
    val hoverScale by animateFloatAsState(
        targetValue = if (isDragHovered) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 700f),
        label = "shelfRowHoverScale",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .onPlaced { coords ->
                onPillPlacedInRoot?.invoke(coords.positionInRoot().y, coords.size.height.toFloat())
            }
            .defaultMinSize(minHeight = 42.dp)
            .graphicsLayer {
                scaleX = hoverScale
                scaleY = hoverScale
            }
            .semantics {
                onClick(label = label) {
                    onClick()
                    true
                }
            }
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = contentTint,
            fontSize = 14.5.sp,
            fontWeight = if (selected || tintOverride != Color.Unspecified) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
