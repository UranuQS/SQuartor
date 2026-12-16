package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.io.File
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.delay

@Composable
internal fun ShelfManagementDialogsAndSheets(
    editingBook: BookEntry?,
    onEditingBookChange: (BookEntry?) -> Unit,
    createShelfRendered: Boolean,
    showCreateShelfDialog: Boolean,
    onShowCreateShelfDialogChange: (Boolean) -> Unit,
    createShelfVisibleState: MutableTransitionState<Boolean>,
    shelfPendingDelete: String?,
    onShelfPendingDeleteChange: (String?) -> Unit,
    showMoveShelfSheet: Boolean,
    onShowMoveShelfSheetChange: (Boolean) -> Unit,
    showGroupSeriesDialog: Boolean,
    onShowGroupSeriesDialogChange: (Boolean) -> Unit,
    selectedTab: String,
    onSelectedTabChange: (String) -> Unit,
    selectedBookIds: Set<String>,
    onClearSelection: () -> Unit,
    books: List<BookEntry>,
    customShelves: List<String>,
    palette: AppPalette,
    accentOnGlass: Color,
    activeScreenBackdrop: GlassBackdrop?,
    onUpdateBookMeta: (String, String, String, File?) -> Unit,
    onAddShelf: (String) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onMoveBooksToShelf: (Set<String>, String?) -> Unit,
    onMoveBooksToShelves: ((Set<String>, Set<String>) -> Unit)? = null,
    onGroupSeries: (Set<String>, String) -> Unit,
    onDeleteBooks: (Set<String>) -> Unit,
    onRestartReading: ((String) -> Unit)? = null,
    onMarkBookFinished: ((String) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val effectiveBackdrop = if (LocalPowerSaveMode.current || !LocalSurfaceMaterialMode.current.usesRealtimeBackdrop) null else activeScreenBackdrop

    BookMetaEditBottomSheet(
        visible = editingBook != null,
        book = editingBook,
        palette = palette,
        backdrop = effectiveBackdrop,
        zIndex = 62f,
        onDismiss = { onEditingBookChange(null) },
        onSave = { id, title, author, coverFile ->
            onUpdateBookMeta(id, title, author, coverFile)
            onEditingBookChange(null)
            if (selectedBookIds.size == 1 && id in selectedBookIds) {
                onClearSelection()
            }
        },
        onRestartReading = if (onRestartReading != null) {
            { id ->
                onRestartReading(id)
                if (selectedBookIds.size == 1 && id in selectedBookIds) {
                    onClearSelection()
                }
            }
        } else {
            null
        },
        onMarkBookFinished = if (onMarkBookFinished != null) {
            { id ->
                onMarkBookFinished(id)
                if (selectedBookIds.size == 1 && id in selectedBookIds) {
                    onClearSelection()
                }
            }
        } else {
            null
        },
    )

        // Create Shelf is now hosted directly inside ShelfHeaderMenus' unified top-left
        // VitroGlassMorphingPanel for unbroken single-take ("一镜到底") morphing from the top-left capsule.

        // Delete Custom Shelf Confirmation In-Window Vitro Modal
        var lastShelfPendingDelete by remember { mutableStateOf<String?>(null) }
        if (shelfPendingDelete != null) {
            lastShelfPendingDelete = shelfPendingDelete
        }
        InWindowVitroModal(
            visible = shelfPendingDelete != null,
            onDismissRequest = { onShelfPendingDeleteChange(null) },
            palette = palette,
            backdrop = effectiveBackdrop,
            zIndex = 60f,
        ) {
            lastShelfPendingDelete?.let { targetShelf ->
                Text(
                    text = "删除书架分类",
                    color = palette.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "确定删除书架「$targetShelf」吗？书架内的书籍不会被删除，将回到全部书籍中。",
                    color = palette.text.copy(alpha = if (palette.isLight) 0.68f else 0.74f),
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    ShelfDialogPillButton(
                        label = "取消",
                        palette = palette,
                        isPrimary = false,
                        onClick = { onShelfPendingDeleteChange(null) },
                    )
                    ShelfDialogPillButton(
                        label = "删除",
                        palette = palette,
                        isPrimary = true,
                        isDanger = true,
                        onClick = {
                            onDeleteShelf(targetShelf)
                            if (selectedTab == targetShelf) {
                                onSelectedTabChange(DEFAULT_SHELF_NAME)
                            }
                            onShelfPendingDeleteChange(null)
                        },
                    )
                }
            }
        }

        // Move Selected Books to Shelf In-Window Vitro Bottom Sheet (aligned with Detail's "加入书架" Multi-Select FlowRow capsule sheet)
        var moveSelectedCustomShelves by remember { mutableStateOf<Set<String>>(emptySet()) }
        var moveShowNewShelfInput by remember { mutableStateOf(false) }
        var moveNewShelfDraft by remember { mutableStateOf("") }
        var lastMoveBookCount by remember { mutableIntStateOf(0) }
        if (selectedBookIds.isNotEmpty()) {
            lastMoveBookCount = selectedBookIds.size
        }
        val moveNewShelfFocusRequester = remember { FocusRequester() }
        val moveKeyboardController = LocalSoftwareKeyboardController.current

        LaunchedEffect(showMoveShelfSheet) {
            if (showMoveShelfSheet) {
                val targetBooks = books.filter { it.id in selectedBookIds }
                moveSelectedCustomShelves = when {
                    targetBooks.size == 1 -> targetBooks.first().allCustomShelfNames.toSet()
                    targetBooks.size > 1 -> targetBooks
                        .map { it.allCustomShelfNames.toSet() }
                        .reduce { acc, set -> acc intersect set }
                    selectedTab != DEFAULT_SHELF_NAME -> setOf(selectedTab)
                    else -> emptySet()
                }
                moveShowNewShelfInput = false
                moveNewShelfDraft = ""
            } else {
                moveShowNewShelfInput = false
                moveKeyboardController?.hide()
            }
        }
        LaunchedEffect(moveShowNewShelfInput) {
            if (moveShowNewShelfInput) {
                delay(80)
                runCatching { moveNewShelfFocusRequester.requestFocus() }
                moveKeyboardController?.show()
            } else {
                moveKeyboardController?.hide()
            }
        }

        InWindowVitroBottomSheet(
            visible = showMoveShelfSheet,
            onDismissRequest = { onShowMoveShelfSheetChange(false) },
            palette = palette,
            backdrop = effectiveBackdrop,
            zIndex = 60f,
            bottomPadding = 12.dp,
            horizontalPadding = 20.dp,
            verticalPadding = 14.dp,
        ) {
            val isDark = !palette.isLight
            val accent = if (isDark) lerpColor(palette.primarySoft, Color.White, 0.22f) else lerpColor(palette.accentText, palette.text, 0.28f)
            val primarySolidBg = palette.primary.copy(alpha = if (isDark) 0.92f else 0.94f)
            // iOS 26 Light Mode Inset Grouped controls use 100% Pure Solid White (#FFFFFF) over the
            // translucent glass sheet (no dusty tint wash); selected state differentiates cleanly via accent border + check + ink.
            val closeBtnBg = if (isDark) Color(0xFF26272E).copy(alpha = 0.88f) else Color.White
            val unselectedChipBg = if (isDark) Color(0xFF1F2026).copy(alpha = 0.90f) else Color.White
            val unselectedChipBorder = if (isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.08f)
            val selectedChipBg = if (isDark) {
                lerpColor(Color(0xFF1F2026), palette.primary, 0.28f).copy(alpha = 0.92f)
            } else {
                Color.White
            }
            val selectedChipBorder = accent.copy(alpha = if (isDark) 0.62f else 0.72f)
            val dividerColor = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f))
                    .imePadding(),
            ) {
                // Apple iOS 26 3-Part Navigation Header: [×]   移动 N 本书至书架   [保存]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(34.dp)
                            .glassPressable(
                                onClick = { onShowMoveShelfSheetChange(false) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .background(closeBtnBg),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = palette.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "移动 ${lastMoveBookCount.coerceAtLeast(1)} 本书至书架",
                        color = palette.text,
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .height(34.dp)
                            .glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val multiMove = onMoveBooksToShelves
                                    if (multiMove != null) {
                                        multiMove(selectedBookIds, moveSelectedCustomShelves)
                                    } else {
                                        onMoveBooksToShelf(selectedBookIds, moveSelectedCustomShelves.firstOrNull())
                                    }
                                    onClearSelection()
                                    onShowMoveShelfSheetChange(false)
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .background(primarySolidBg)
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "保存",
                            color = Color.White,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = dividerColor)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "选择要放入的书架",
                        color = palette.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "已选 ${1 + moveSelectedCustomShelves.size} 个书架",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ShelfCapsuleChip(
                        title = "默认书架",
                        count = books.size,
                        checked = true,
                        accent = accent,
                        selectedBg = selectedChipBg,
                        selectedBorder = selectedChipBorder,
                        unselectedBg = unselectedChipBg,
                        unselectedBorder = unselectedChipBorder,
                        palette = palette,
                        onToggle = {
                            if (moveSelectedCustomShelves.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                moveSelectedCustomShelves = emptySet()
                            }
                        },
                    )
                    customShelves.forEach { shelf ->
                        val count = remember(books, shelf) {
                            books.count { it.belongsToCustomShelf(shelf) }
                        }
                        val isSelected = shelf in moveSelectedCustomShelves
                        ShelfCapsuleChip(
                            title = shelf,
                            count = count,
                            checked = isSelected,
                            accent = accent,
                            selectedBg = selectedChipBg,
                            selectedBorder = selectedChipBorder,
                            unselectedBg = unselectedChipBg,
                            unselectedBorder = unselectedChipBorder,
                            palette = palette,
                            onToggle = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                moveSelectedCustomShelves = if (isSelected) {
                                    moveSelectedCustomShelves - shelf
                                } else {
                                    moveSelectedCustomShelves + shelf
                                }
                            },
                        )
                    }
                    if (!moveShowNewShelfInput) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .glassPressable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        moveShowNewShelfInput = true
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                )
                                .clip(CircleShape)
                                .background(unselectedChipBg)
                                .border(1.dp, selectedChipBorder, CircleShape)
                                .padding(horizontal = 14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "新建书架",
                                color = accent,
                                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = moveShowNewShelfInput,
                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                    modifier = Modifier.clipToBounds(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(unselectedChipBg)
                                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (moveNewShelfDraft.isEmpty()) {
                                        Text(
                                            text = "输入新书架名称",
                                            color = palette.muted.copy(alpha = 0.7f),
                                            fontSize = 14.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = moveNewShelfDraft,
                                        onValueChange = { moveNewShelfDraft = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = palette.text,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                val clean = moveNewShelfDraft.trim()
                                                if (clean.isNotEmpty() && clean != DEFAULT_SHELF_NAME) {
                                                    onAddShelf(clean)
                                                    moveSelectedCustomShelves = moveSelectedCustomShelves + clean
                                                    moveNewShelfDraft = ""
                                                    moveShowNewShelfInput = false
                                                }
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(moveNewShelfFocusRequester),
                                    )
                                }
                            }
                            val canCreate = moveNewShelfDraft.trim().let { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(48.dp)
                                    .glassPressable(
                                        onClick = {
                                            val clean = moveNewShelfDraft.trim()
                                            if (clean.isNotEmpty() && clean != DEFAULT_SHELF_NAME) {
                                                onAddShelf(clean)
                                                moveSelectedCustomShelves = moveSelectedCustomShelves + clean
                                                moveNewShelfDraft = ""
                                                moveShowNewShelfInput = false
                                            }
                                        },
                                        enabled = canCreate,
                                        shape = RoundedCornerShape(16.dp),
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (canCreate) primarySolidBg else closeBtnBg)
                                    .padding(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = "创建",
                                    color = if (canCreate) Color.White else palette.muted,
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // Group Selected Books as Series — Apple iOS 26 Nonlinear Bottom-Rising Liquid Glass Sheet
        val selectedPreviewBooks = remember(selectedBookIds, books) {
            books.filter { it.id in selectedBookIds }.take(3)
        }
        val defaultSeriesName = remember(selectedPreviewBooks) {
            val firstSelected = selectedPreviewBooks.firstOrNull()
            if (firstSelected != null) normalizeSeriesBaseTitle(firstSelected.title) else ""
        }
        var seriesNameInput by remember(defaultSeriesName, showGroupSeriesDialog) {
            mutableStateOf(defaultSeriesName)
        }
        var lastSelectedCountForSeries by remember { mutableIntStateOf(0) }
        if (selectedBookIds.isNotEmpty()) {
            lastSelectedCountForSeries = selectedBookIds.size
        }
        val groupSeriesFocusRequester = remember { FocusRequester() }
        val groupSeriesKeyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(showGroupSeriesDialog) {
            if (showGroupSeriesDialog) {
                delay(110)
                runCatching { groupSeriesFocusRequester.requestFocus() }
                groupSeriesKeyboard?.show()
            } else {
                groupSeriesKeyboard?.hide()
            }
        }
        val submitGroupSeries: () -> Unit = {
            val trimmed = seriesNameInput.trim()
            if (trimmed.isNotEmpty()) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onGroupSeries(selectedBookIds, trimmed)
                onClearSelection()
                onShowGroupSeriesDialogChange(false)
            }
        }
        InWindowVitroBottomSheet(
            visible = showGroupSeriesDialog,
            onDismissRequest = { onShowGroupSeriesDialogChange(false) },
            palette = palette,
            backdrop = effectiveBackdrop,
            zIndex = 62f,
            bottomPadding = 12.dp,
            showGrabber = true,
            horizontalPadding = 18.dp,
            verticalPadding = 14.dp,
        ) {
            val isLight = palette.isLight
            val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
            val selectionColors = remember(accent) {
                TextSelectionColors(
                    handleColor = accent,
                    backgroundColor = accent.copy(alpha = 0.24f),
                )
            }
            var inputFocused by remember { mutableStateOf(false) }
            // Align with iOS 26 Inset Grouped elevated surfaces: 100% Pure Solid White in Light Mode,
            // high-opacity charcoal in Dark Mode.
            val trayBg = if (isLight) Color.White else Color(0xFF1F2026).copy(alpha = 0.92f)
            val neutralOrbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
            val canGroup = seriesNameInput.isNotBlank()

            // Apple iOS 26 Sheet Navigation Header: [×]   合并为系列   [合并]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(34.dp)
                        .glassPressable(
                            onClick = { onShowGroupSeriesDialogChange(false) },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(CircleShape)
                        .background(neutralOrbBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "取消",
                        tint = palette.text.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp),
                    )
                }

                Text(
                    text = "合并系列",
                    color = palette.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .then(
                            if (canGroup) {
                                Modifier.glassPressable(
                                    onClick = submitGroupSeries,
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
                            if (canGroup) {
                                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                            } else {
                                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                            },
                        )
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "合并",
                        color = if (canGroup) Color.White else palette.text.copy(alpha = 0.36f),
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            // Centered Tactile 3D Fanned Series Cover Preview Hero
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .height(66.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectedPreviewBooks.isNotEmpty()) {
                        val count = selectedPreviewBooks.size
                        selectedPreviewBooks.forEachIndexed { idx, book ->
                            val offsetX = when (count) {
                                1 -> 0.dp
                                2 -> if (idx == 0) (-12).dp else 12.dp
                                else -> when (idx) {
                                    0 -> (-20).dp
                                    1 -> 0.dp
                                    else -> 20.dp
                                }
                            }
                            val offsetY = when (count) {
                                3 -> if (idx == 1) (-2).dp else 2.dp
                                else -> 0.dp
                            }
                            val angle = when (count) {
                                1 -> 0f
                                2 -> if (idx == 0) -7f else 7f
                                else -> when (idx) {
                                    0 -> -11f
                                    1 -> 0f
                                    else -> 11f
                                }
                            }
                            val z = if (count == 3 && idx == 1) 2f else idx.toFloat()
                            Box(
                                modifier = Modifier
                                    .zIndex(z)
                                    .offset(x = offsetX, y = offsetY)
                                    .graphicsLayer {
                                        rotationZ = angle
                                        shadowElevation = 6.dp.toPx()
                                        shape = RoundedCornerShape(6.dp)
                                        clip = false
                                    }
                                    .border(
                                        width = 0.6.dp,
                                        color = if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(6.dp),
                                    ),
                            ) {
                                BookCover(
                                    book = book,
                                    palette = palette,
                                    width = 38.dp,
                                    height = 54.dp,
                                    cornerRadius = 6.dp,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.primary.copy(alpha = if (isLight) 0.12f else 0.20f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CollectionsBookmark,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "已选 $lastSelectedCountForSeries 本 · 归入同一系列封面堆叠",
                    color = palette.text.copy(alpha = if (isLight) 0.56f else 0.64f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            // Full-Width Apple iOS Grouped Input Capsule (generous space, zero glyph clipping)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .then(
                        if (inputFocused) {
                            Modifier.border(
                                width = 1.dp,
                                color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (seriesNameInput.isEmpty()) {
                        Text(
                            text = "输入系列丛书名称",
                            color = palette.muted.copy(alpha = 0.72f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        BasicTextField(
                            value = seriesNameInput,
                            onValueChange = { seriesNameInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitGroupSeries() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(groupSeriesFocusRequester)
                                .onFocusChanged { inputFocused = it.isFocused },
                        )
                    }
                }
                if (seriesNameInput.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val clearInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = null,
                            ) { seriesNameInput = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空",
                            tint = palette.text.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
}

@Composable
internal fun ShelfMoveOptionCard(
    label: String,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onClick: () -> Unit,
) {
    // iOS 26 Inset Grouped Row elevated fill: high-opacity charcoal/white surface avoids milky
    // additive wash-out over the translucent Liquid Glass sheet backdrop.
    val optionBg = if (palette.isLight) {
        Color.White
    } else {
        Color(0xFF1F2026).copy(alpha = 0.92f)
    }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .glassPressable(
                onClick = onClick,
                shape = shape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !palette.isLight,
            )
            .clip(shape)
            .background(optionBg, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun ShelfDialogPillButton(
    label: String,
    palette: AppPalette,
    isPrimary: Boolean,
    isDanger: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isLight = palette.isLight
    val pillBg = when {
        isPrimary && isDanger -> if (isLight) Color(0xFFE53935) else Color(0xFFFF453A)
        isPrimary -> palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
        else -> if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.11f)
    }
    val textColor = when {
        isPrimary -> Color.White
        else -> palette.text.copy(alpha = if (isLight) 0.80f else 0.86f)
    }

    // Pure borderless Apple iOS 26 modal pill button (zero fallback hairline borders, atomic press scale).
    Box(
        modifier = modifier
            .height(44.dp)
            .glassPressable(
                onClick = onClick,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !isLight,
            )
            .clip(CircleShape)
            .background(pillBg, CircleShape)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}
