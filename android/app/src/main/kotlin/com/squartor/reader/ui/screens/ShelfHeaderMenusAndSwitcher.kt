package com.squartor.reader.ui.screens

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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.lerp as lerpDp
import kotlin.math.roundToInt
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlinx.coroutines.delay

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
    tabs: List<String> = listOf("在读", "未读", DEFAULT_SHELF_NAME),
    selectedTab: String = "在读",
    onSelectTab: (String) -> Unit = {},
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
    activeScreenBackdrop: GlassSceneBackdrop?,
    useWashInk: Boolean = false,
    washSeedColor: Color = palette.primary,
) {
    val haptics = LocalHapticFeedback.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
            val headerCornerDp = 22.dp
            // 顶部左侧书架切换：严格复用全应用统一的 VitroGlassPopoverMenu（液态玻璃滑动高亮条 + 2D 弹性拖拽 + 落位回弹）；
            // 新建/重命名输入卡使用独立的 VitroGlassMorphingPanel，共享同一左上角锚点与胶囊隐身/回弹状态。
            val isLight = palette.isLight
            val density = LocalDensity.current
            val windowWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
            val createCardWidthDp = (windowWidthDp - 40.dp).coerceIn(280.dp, 360.dp)
            var showRenameShelfDialog by remember { mutableStateOf(false) }
            val editorActive = showCreateShelfDialog || (showRenameShelfDialog && selectedShelf != DEFAULT_SHELF_NAME)
            var retainedRenameMode by remember { mutableStateOf(false) }
            if (editorActive) {
                retainedRenameMode = showRenameShelfDialog && !showCreateShelfDialog
            }
            var shelfMenuPresenting by remember { mutableStateOf(false) }
            var shelfEditorPresenting by remember { mutableStateOf(false) }
            var shelfMenuOrbVis by remember { mutableFloatStateOf(1f) }
            var shelfEditorOrbVis by remember { mutableFloatStateOf(1f) }
            fun publishShelfAnchorState() {
                onShelfPresentingChanged(shelfMenuPresenting || shelfEditorPresenting)
                onShelfOrbVisibilityChanged(minOf(shelfMenuOrbVis, shelfEditorOrbVis))
            }
            LaunchedEffect(editorActive, shelfEditorPresenting) {
                if (!editorActive && !shelfEditorPresenting) {
                    retainedRenameMode = false
                }
            }
            val isRenameMode = if (editorActive) {
                showRenameShelfDialog && !showCreateShelfDialog
            } else {
                retainedRenameMode
            }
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
            val activeFilter = readingStyle.activeWaterfallFilter(isLight)
            val shelfWash = remember(washSeedColor) {
                com.squartor.reader.ui.glass.computeLightColorWashPalette(washSeedColor)
            }
            val popoverMenuPalette = remember(palette, useWashInk, shelfWash) {
                if (!useWashInk) {
                    palette
                } else {
                    // 1:1 unified with Tab 0 ReadingNowStylePopoverMenu: luminous pure-white selected accent + soft-white items
                    palette.copy(
                        primary = Color.White,
                        text = shelfWash.inkPrimary.copy(alpha = 0.84f),
                        muted = shelfWash.inkSecondary.copy(alpha = 0.78f),
                    )
                }
            }
            val popoverBaseWashTint = remember(useWashInk, shelfWash, readingStyle.glassBlurLevel, activeFilter) {
                if (useWashInk) {
                    shelfWash.glassTintForBlur(readingStyle.glassBlurLevel, activeFilter)
                } else {
                    Color.Unspecified
                }
            }
            val popoverMenuTint = remember(popoverBaseWashTint) {
                if (popoverBaseWashTint != Color.Unspecified) {
                    popoverBaseWashTint.copy(alpha = (popoverBaseWashTint.alpha + 0.18f).coerceIn(0.36f, 0.48f))
                } else {
                    Color.Unspecified
                }
            }
            val popoverAnchorTint = remember(popoverBaseWashTint, readingStyle.glassBlurLevel) {
                if (popoverBaseWashTint != Color.Unspecified) {
                    com.squartor.reader.ui.glass.composeLightWashAnchorTint(readingStyle.glassBlurLevel, popoverBaseWashTint)
                } else {
                    Color.Unspecified
                }
            }
            val popoverMenuTextShadow = remember(useWashInk, shelfWash) {
                if (useWashInk) com.squartor.reader.ui.glass.washLegibleTextShadow(shelfWash, subtle = true) else null
            }
            val popoverMenuSaturation = if (useWashInk) 1.22f else Float.NaN
            val createTintOverride = remember(isLight, readingStyle.glassBlurLevel) {
                val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
                if (isLight) {
                    Color(0xFFFDFDFF).copy(alpha = (0.34f + blur * 0.12f).coerceIn(0.32f, 0.46f))
                } else {
                    Color(0xFF0E0F15).copy(alpha = (0.64f + blur * 0.12f).coerceIn(0.62f, 0.76f))
                }
            }
            val dismissShelfEditor: () -> Unit = {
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
                        dismissShelfEditor()
                    }
                } else if (trimmed.isNotEmpty() && trimmed != DEFAULT_SHELF_NAME) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddShelf(trimmed)
                    onSelectShelf(trimmed)
                    dismissShelfEditor()
                }
            }

            var deleteShelfArmedInMenu by remember { mutableStateOf(false) }
            var lastShelfMenuRectInRoot by remember { mutableStateOf<Rect?>(null) }
            var morphEditorFromMenu by remember { mutableStateOf(false) }
            LaunchedEffect(showShelfMenu, selectedShelf) {
                deleteShelfArmedInMenu = false
            }
            val shelfMenuItems = remember(
                selectedShelf,
                customShelves,
                deleteShelfArmedInMenu,
                accentOnGlass,
                useWashInk,
                popoverMenuPalette,
                haptics,
            ) {
                buildList {
                    add(
                        VitroGlassPopoverItem(
                            label = "默认书架",
                            icon = Icons.Rounded.CollectionsBookmark,
                            selected = selectedShelf == DEFAULT_SHELF_NAME,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectShelf(DEFAULT_SHELF_NAME)
                            },
                        ),
                    )
                    customShelves.forEach { shelf ->
                        add(
                            VitroGlassPopoverItem(
                                label = shelf,
                                icon = Icons.Rounded.FolderOpen,
                                selected = selectedShelf == shelf,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectShelf(shelf)
                                },
                            ),
                        )
                    }
                    if (selectedShelf != DEFAULT_SHELF_NAME && selectedShelf in customShelves) {
                        add(
                            VitroGlassPopoverItem(
                                label = "重命名书架",
                                icon = Icons.Rounded.Edit,
                                onClick = {
                                    deleteShelfArmedInMenu = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    morphEditorFromMenu = lastShelfMenuRectInRoot != null
                                    showRenameShelfDialog = true
                                },
                            ),
                        )
                        val armedForDelete = deleteShelfArmedInMenu
                        add(
                            VitroGlassPopoverItem(
                                label = if (armedForDelete) "确认删除「$selectedShelf」" else "删除「$selectedShelf」",
                                reserveLabel = "确认删除「$selectedShelf」",
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Color(0xFFEF4444),
                                dismissOnClick = armedForDelete,
                                armedHighlight = armedForDelete,
                                onClick = {
                                    if (!armedForDelete) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        deleteShelfArmedInMenu = true
                                    } else {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        deleteShelfArmedInMenu = false
                                        onRequestDeleteShelf(selectedShelf)
                                    }
                                },
                            ),
                        )
                    }
                    add(
                        VitroGlassPopoverItem(
                            label = "新建书架",
                            icon = Icons.Rounded.Add,
                            tint = if (useWashInk) popoverMenuPalette.primary else accentOnGlass,
                            onClick = {
                                deleteShelfArmedInMenu = false
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                morphEditorFromMenu = lastShelfMenuRectInRoot != null
                                showRenameShelfDialog = false
                                onShowCreateShelfDialogChange(true)
                            },
                        ),
                    )
                }
            }
            // Freeze popover items during close animation so switching from a custom shelf -> 默认书架
            // never drops `修改书架名`/`删除` mid-flight and jolts the closing morph geometry.
            var retainedShelfMenuItems by remember { mutableStateOf(shelfMenuItems) }
            if (showShelfMenu && !editorActive) {
                retainedShelfMenuItems = shelfMenuItems
            }
            val displayedShelfMenuItems = if (showShelfMenu && !editorActive) {
                shelfMenuItems
            } else {
                retainedShelfMenuItems
            }
            val selectedShelfAnchorLabel = if (selectedShelf == DEFAULT_SHELF_NAME) "默认书架" else selectedShelf
            val restingTopIconTint = when {
                useWashInk -> shelfWash.inkPrimary
                isLight -> palette.text
                else -> palette.text.copy(alpha = 0.72f)
            }
            val anchorTitleInk = if (useWashInk) shelfWash.inkPrimary else palette.text
            val anchorSubInk = if (useWashInk) shelfWash.inkSecondary else palette.text.copy(alpha = if (isLight) 0.74f else 0.82f)
            val anchorDividerInk = if (useWashInk) Color.White.copy(alpha = 0.34f) else palette.text.copy(alpha = if (isLight) 0.18f else 0.22f)
            val anchorChevronInk = if (useWashInk) shelfWash.inkSecondary.copy(alpha = 0.90f) else palette.text.copy(alpha = if (isLight) 0.62f else 0.60f)
            val shelfLeftPillAnchorContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 15.5.dp, end = 11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accentOnGlass),
                    )
                    Spacer(modifier = Modifier.width(7.5.dp))
                    Text(
                        text = "书架",
                        color = anchorTitleInk,
                        fontSize = 19.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(11.dp)
                            .background(anchorDividerInk),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedShelfAnchorLabel,
                        color = anchorSubInk,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 112.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = anchorChevronInk,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            val shelfRightPillAnchorContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    listOf(
                        Icons.Rounded.Search,
                        Icons.AutoMirrored.Rounded.Sort,
                        Icons.Rounded.MoreHoriz,
                    ).forEach { ic ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = ic,
                                contentDescription = null,
                                tint = restingTopIconTint,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
            // Keep native VitroGlassPopoverMenu 100% intact (preserving iOS 26 finger-scrub highlight capsule,
            // typography & haptics), and hand off its exact live Rect to VitroGlassMorphingPanel so the menu
            // morphs seamlessly into the Rename/Create card without shrinking back to the tiny top-left pill!
            LaunchedEffect(editorActive, shelfEditorPresenting) {
                if (!editorActive && !shelfEditorPresenting) {
                    morphEditorFromMenu = false
                }
            }

            VitroGlassPopoverMenu(
                visible = showShelfMenu && !editorActive,
                anchorBoundsInRoot = shelfAnchorRect,
                items = displayedShelfMenuItems,
                palette = popoverMenuPalette,
                onDismiss = {
                    deleteShelfArmedInMenu = false
                    onDismissShelfMenu()
                },
                backdrop = activeScreenBackdrop,
                width = 218.dp,
                anchorCornerDp = headerCornerDp,
                anchorContent = shelfLeftPillAnchorContent,
                anchorPortal = sharedTopChromeHost?.leftForegroundPortal,
                tintOverride = popoverMenuTint,
                anchorTintOverride = popoverAnchorTint,
                saturationOverride = popoverMenuSaturation,
                textShadow = popoverMenuTextShadow,
                onPresentingChanged = { presenting ->
                    shelfMenuPresenting = presenting
                    publishShelfAnchorState()
                },
                onOrbVisibilityChanged = { vis ->
                    shelfMenuOrbVis = vis
                    publishShelfAnchorState()
                },
                onTargetBoundsChanged = { rect ->
                    lastShelfMenuRectInRoot = rect
                },
            )

            val editorStartAnchor = if (editorActive && morphEditorFromMenu && lastShelfMenuRectInRoot != null) {
                lastShelfMenuRectInRoot
            } else {
                shelfAnchorRect
            }
            val editorStartCorner = if (editorActive && morphEditorFromMenu && lastShelfMenuRectInRoot != null) {
                24.dp
            } else {
                headerCornerDp
            }
            val usePillAnchorOverlay = !(editorActive && morphEditorFromMenu && lastShelfMenuRectInRoot != null)

            VitroGlassMorphingPanel(
                visible = editorActive,
                anchorBoundsInRoot = editorStartAnchor,
                palette = palette,
                onDismiss = dismissShelfEditor,
                backdrop = activeScreenBackdrop,
                width = createCardWidthDp,
                horizontalMarginDp = 20.dp,
                anchorCornerDp = editorStartCorner,
                panelCornerDp = 28.dp,
                anchorContent = if (usePillAnchorOverlay) shelfLeftPillAnchorContent else null,
                anchorPortal = if (usePillAnchorOverlay) sharedTopChromeHost?.leftForegroundPortal else null,
                tintOverride = createTintOverride,
                anchorTintOverride = if (popoverAnchorTint.isSpecified) {
                    popoverAnchorTint
                } else {
                    com.squartor.reader.ui.glass.ios27ChromeTint(
                        baseTintAlpha = com.squartor.reader.ui.glass.ios27BaseTintAlpha(
                            blur = readingStyle.glassBlurLevel,
                            isDark = !isLight,
                        ),
                        isDark = !isLight,
                    ).let { it.copy(alpha = it.alpha * 0.85f) }
                },
                scrimAlpha = if (isLight) 0.16f else 0.36f,
                onPresentingChanged = { presenting ->
                    shelfEditorPresenting = presenting
                    publishShelfAnchorState()
                },
                onOrbVisibilityChanged = { vis ->
                    shelfEditorOrbVis = vis
                    publishShelfAnchorState()
                },
            ) {
                val accent = if (isLight) lerpColor(palette.accentText, palette.text, 0.28f) else palette.accentText
                val selectionColors = remember(accent) {
                    TextSelectionColors(
                        handleColor = accent,
                        backgroundColor = accent.copy(alpha = 0.24f),
                    )
                }
                var fieldFocused by remember { mutableStateOf(false) }
                // iOS 26 elevated solid surfaces inside the translucent Liquid Glass panel
                val trayBg = if (isLight) Color.White else Color(0xFF1F2026).copy(alpha = 0.92f)
                val orbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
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
                                    onClick = dismissShelfEditor,
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = !isLight,
                                )
                                .clip(CircleShape)
                                .background(orbBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "取消",
                                tint = palette.text.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Text(
                            text = if (isRenameMode) "重命名书架" else "新建书架",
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

            // 4. 独立窗口内 VitroGlassPopoverMenu 悬浮层（处于滚动容器外部，保持非空 items 以支撑收起形变动画）
            val sortMenuItems = remember(sortMode, haptics) {
                ShelfSortMode.entries.map { mode ->
                    val modeIcon = when (mode) {
                        ShelfSortMode.Recent -> Icons.Rounded.History
                        ShelfSortMode.Title -> Icons.Rounded.SortByAlpha
                        ShelfSortMode.Imported -> Icons.Rounded.Schedule
                        ShelfSortMode.Progress -> Icons.AutoMirrored.Rounded.TrendingUp
                    }
                    VitroGlassPopoverItem(
                        label = mode.label,
                        icon = modeIcon,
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
                palette = popoverMenuPalette,
                onDismiss = { onDismissSortMenu() },
                backdrop = activeScreenBackdrop,
                width = 188.dp,
                anchorCornerDp = headerCornerDp,
                anchorContent = shelfRightPillAnchorContent,
                anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
                tintOverride = popoverMenuTint,
                anchorTintOverride = popoverAnchorTint,
                saturationOverride = popoverMenuSaturation,
                textShadow = popoverMenuTextShadow,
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
                                    closeParentOnClick = true,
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
                                val modeIcon = when (mode) {
                                    ShelfBrowseMode.PagedFlip -> Icons.Rounded.AutoStories
                                    ShelfBrowseMode.ContinuousScroll -> Icons.Rounded.ViewStream
                                }
                                VitroGlassPopoverItem(
                                    label = mode.label,
                                    icon = modeIcon,
                                    selected = browseMode == mode,
                                    closeParentOnClick = true,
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
                palette = popoverMenuPalette,
                onDismiss = { onDismissMoreMenu() },
                backdrop = activeScreenBackdrop,
                width = 204.dp,
                anchorCornerDp = headerCornerDp,
                anchorContent = shelfRightPillAnchorContent,
                anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
                tintOverride = popoverMenuTint,
                anchorTintOverride = popoverAnchorTint,
                saturationOverride = popoverMenuSaturation,
                textShadow = popoverMenuTextShadow,
                onPresentingChanged = { onMorePresentingChanged(it) },
                onOrbVisibilityChanged = { onMoreOrbVisibilityChanged(it) },
            )
}
