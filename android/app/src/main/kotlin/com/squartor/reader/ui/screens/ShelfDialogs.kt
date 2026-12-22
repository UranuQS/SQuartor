package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.glassSafeHorizontalEdgeFade
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlinx.coroutines.delay

@Immutable
internal data class MergeSeriesPreviewItem(
    val key: String,
    val title: String,
    val leadBook: BookEntry,
    val selectedVolumeCount: Int,
    val isSeries: Boolean,
)

/**
 * Resolves ALL selected top-level bookshelf items (1 item per selected Series block + 1 item per
 * selected standalone book, in bookshelf display order) so the Merge Series preview never splits
 * existing series into individual volumes or truncates at 3 covers.
 */
internal fun resolveMergeSeriesPreviewItems(
    selectedBookIds: Set<String>,
    displayBlocks: List<ShelfBookBlock>,
    allBooks: List<BookEntry>,
): List<MergeSeriesPreviewItem> {
    if (selectedBookIds.isEmpty()) return emptyList()
    val result = ArrayList<MergeSeriesPreviewItem>()
    val coveredIds = HashSet<String>(selectedBookIds.size * 2)
    for (block in displayBlocks) {
        val matched = block.books.filter { it.id in selectedBookIds }
        if (matched.isEmpty()) continue
        for (b in matched) coveredIds.add(b.id)
        val lead = block.books.firstOrNull { it.id in selectedBookIds } ?: block.books.first()
        result.add(
            MergeSeriesPreviewItem(
                key = block.key,
                title = block.title,
                leadBook = lead,
                selectedVolumeCount = matched.size,
                isSeries = block.books.size > 1 || matched.size > 1,
            ),
        )
    }
    if (coveredIds.size < selectedBookIds.size) {
        val remainingBooks = allBooks.filter { it.id in selectedBookIds && it.id !in coveredIds }
        if (remainingBooks.isNotEmpty()) {
            for (block in buildShelfBookBlocks(remainingBooks)) {
                val lead = block.books.first()
                result.add(
                    MergeSeriesPreviewItem(
                        key = block.key,
                        title = block.title,
                        leadBook = lead,
                        selectedVolumeCount = block.books.size,
                        isSeries = block.books.size > 1,
                    ),
                )
            }
        }
    }
    return result
}

internal fun resolveDefaultMergeSeriesName(items: List<MergeSeriesPreviewItem>): String {
    if (items.isEmpty()) return ""
    val existingSeries = items.firstOrNull { it.isSeries && it.title.isNotBlank() }
    if (existingSeries != null) return existingSeries.title
    return normalizeSeriesBaseTitle(items.first().leadBook.title)
}

internal fun resolveMergeSeriesSubtitle(
    itemCount: Int,
    totalBookCount: Int,
): String = if (itemCount > 0 && itemCount < totalBookCount) {
    "已选 $itemCount 项（共 $totalBookCount 本）· 归入同一系列"
} else {
    "已选 $totalBookCount 本 · 归入同一系列"
}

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
    displayBlocks: List<ShelfBookBlock> = emptyList(),
    customShelves: List<String>,
    palette: AppPalette,
    accentOnGlass: Color,
    activeScreenBackdrop: GlassSceneBackdrop?,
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
    val effectiveBackdrop = activeScreenBackdrop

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
                delay(150)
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
            val accent = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, isDark)
            val primarySolidBg = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark)
            // Pure borderless iOS 26 shelf chips: clean neutral fill, zero borders; selected state uses crisp accent check + text.
            val closeBtnBg = if (isDark) Color(0xFF26272E).copy(alpha = 0.88f) else Color.White
            val unselectedChipBg = if (isDark) Color(0xFF23242B) else Color.White
            val unselectedChipBorder = Color.Transparent
            val selectedChipBg = if (isDark) Color(0xFF2E303A) else Color.White
            val selectedChipBorder = Color.Transparent
            val dividerColor = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)

            // InWindowVitroBottomSheetCore already applies imePadding(); avoid double IME push.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f)),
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
                            imageVector = SquartorIcons.Close,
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
                HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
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
                    AnimatedContent(
                        targetState = "已选 ${1 + moveSelectedCustomShelves.size} 个书架",
                        transitionSpec = {
                            (fadeIn(tween(190, delayMillis = 25, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(190, delayMillis = 25, easing = FastOutSlowInEasing)) { it / 3 })
                                .togetherWith(
                                    fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(120, easing = FastOutSlowInEasing)) { -it / 3 },
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "moveShelfCountText",
                    ) { label ->
                        Text(
                            text = label,
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f))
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
                        modifier = Modifier.animateFlowChipPlacement("default_shelf_chip"),
                        onToggle = {
                            if (moveSelectedCustomShelves.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                moveSelectedCustomShelves = emptySet()
                            }
                        },
                    )
                    customShelves.forEach { shelf ->
                        key(shelf) {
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
                                modifier = Modifier.animateFlowChipPlacement(shelf),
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
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedContent(
                    targetState = moveShowNewShelfInput,
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 45, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f)))
                            .togetherWith(
                                fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                    scaleOut(targetScale = 0.94f, animationSpec = tween(140, easing = FastOutSlowInEasing)),
                            )
                            .using(
                                SizeTransform(clip = false) { _, _ ->
                                    spring(dampingRatio = 0.84f, stiffness = 400f)
                                },
                            )
                    },
                    label = "moveNewShelfMorph",
                    modifier = Modifier.fillMaxWidth(),
                ) { editingNewShelf ->
                    if (!editingNewShelf) {
                        Box(modifier = Modifier.fillMaxWidth()) {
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
                                    .padding(horizontal = 14.dp),
                            ) {
                                Icon(
                                    imageVector = SquartorIcons.Add,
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
                    } else {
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
                                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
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
                            val moveCreateBtnBg by animateColorAsState(
                                targetValue = if (canCreate) primarySolidBg else closeBtnBg,
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                label = "moveCreateShelfBg",
                            )
                            val moveCreateBtnInk by animateColorAsState(
                                targetValue = if (canCreate) Color.White else palette.muted,
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                label = "moveCreateShelfInk",
                            )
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
                                    .background(moveCreateBtnBg)
                                    .padding(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = "创建",
                                    color = moveCreateBtnInk,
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
        val livePreviewItems = remember(selectedBookIds, displayBlocks, books) {
            resolveMergeSeriesPreviewItems(
                selectedBookIds = selectedBookIds,
                displayBlocks = displayBlocks,
                allBooks = books,
            )
        }
        var retainedPreviewItems by remember { mutableStateOf<List<MergeSeriesPreviewItem>>(emptyList()) }
        var lastSelectedCountForSeries by remember { mutableIntStateOf(0) }
        if (selectedBookIds.isNotEmpty() && livePreviewItems.isNotEmpty()) {
            retainedPreviewItems = livePreviewItems
            lastSelectedCountForSeries = selectedBookIds.size
        }
        val activePreviewItems = if (livePreviewItems.isNotEmpty()) livePreviewItems else retainedPreviewItems
        val defaultSeriesName = remember(activePreviewItems) {
            resolveDefaultMergeSeriesName(activePreviewItems)
        }
        var seriesNameInput by remember(defaultSeriesName, showGroupSeriesDialog) {
            mutableStateOf(defaultSeriesName)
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
                        imageVector = SquartorIcons.Close,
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

            // Upright Overlapped Card Deck Preview (Apple Photos-style gathered upright covers,
            // centered when fitting cleanly and glass-safe horizontally scrollable for large selections;
            // multi-volume series display 1 representative cover with twin top spine backing plates).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (activePreviewItems.isNotEmpty()) {
                    val cardWidthDp = 44.dp
                    val cardHeightDp = 62.dp
                    val cardOverlapDp = 16.dp
                    val cardStepDp = cardWidthDp - cardOverlapDp
                    val coverCornerDp = 7.dp
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val stripWidthDp = cardWidthDp + cardStepDp * (activePreviewItems.size - 1).coerceAtLeast(0)
                        val needsHorizontalScroll = stripWidthDp + 12.dp > maxWidth
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(76.dp)
                                .glassSafeHorizontalEdgeFade(
                                    fadeWidth = 18.dp,
                                    enabled = needsHorizontalScroll,
                                ),
                            contentPadding = PaddingValues(horizontal = if (needsHorizontalScroll) 16.dp else 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(
                                space = -cardOverlapDp,
                                alignment = if (needsHorizontalScroll) Alignment.Start else Alignment.CenterHorizontally,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            userScrollEnabled = needsHorizontalScroll,
                        ) {
                            itemsIndexed(
                                items = activePreviewItems,
                                key = { _, item -> item.key },
                            ) { idx, item ->
                                val rawCoverColor = remember(item.leadBook.id, item.leadBook.coverPath) {
                                    CoverAssetCache.getExtractedCoverColor(item.leadBook)
                                }
                                val stackAccent = remember(rawCoverColor, isLight) {
                                    rawCoverColor ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
                                }
                                val stackBackFill = remember(stackAccent, isLight) {
                                    if (isLight) {
                                        lerpColor(Color(0xFFE9EDF5), stackAccent, 0.24f)
                                    } else {
                                        lerpColor(Color(0xFF262B38), stackAccent, 0.34f)
                                    }
                                }
                                val stackMidFill = remember(stackAccent, isLight) {
                                    if (isLight) {
                                        lerpColor(Color(0xFFF3F6FC), stackAccent, 0.14f)
                                    } else {
                                        lerpColor(Color(0xFF343B4D), stackAccent, 0.40f)
                                    }
                                }
                                val stackRimColor = remember(stackAccent, isLight) {
                                    if (isLight) {
                                        lerpColor(Color(0xFF334155), stackAccent, 0.35f).copy(alpha = 0.38f)
                                    } else {
                                        lerpColor(Color.White, stackAccent, 0.32f).copy(alpha = 0.56f)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .zIndex(idx.toFloat())
                                        .padding(top = 8.dp, bottom = 6.dp)
                                        .width(cardWidthDp)
                                        .height(cardHeightDp)
                                        .drawBehind {
                                            if (!item.isSeries) return@drawBehind
                                            val strokePx = 0.8.dp.toPx()
                                            val rBack = 4.dp.toPx()
                                            val rMid = 4.5.dp.toPx()
                                            val hStrip = 10.dp.toPx()
                                            val insetBack = 6.dp.toPx()
                                            val dyBack = (-5.2).dp.toPx()
                                            drawRoundRect(
                                                color = stackBackFill.copy(alpha = 0.86f),
                                                topLeft = Offset(insetBack, dyBack),
                                                size = Size((size.width - insetBack * 2f).coerceAtLeast(1f), hStrip),
                                                cornerRadius = CornerRadius(rBack, rBack),
                                            )
                                            drawRoundRect(
                                                color = stackRimColor.copy(alpha = stackRimColor.alpha * 0.78f),
                                                topLeft = Offset(insetBack, dyBack),
                                                size = Size((size.width - insetBack * 2f).coerceAtLeast(1f), hStrip),
                                                cornerRadius = CornerRadius(rBack, rBack),
                                                style = Stroke(width = strokePx),
                                            )
                                            val insetMid = 3.dp.toPx()
                                            val dyMid = (-2.6).dp.toPx()
                                            drawRoundRect(
                                                color = stackMidFill.copy(alpha = 0.96f),
                                                topLeft = Offset(insetMid, dyMid),
                                                size = Size((size.width - insetMid * 2f).coerceAtLeast(1f), hStrip),
                                                cornerRadius = CornerRadius(rMid, rMid),
                                            )
                                            drawRoundRect(
                                                color = stackRimColor,
                                                topLeft = Offset(insetMid, dyMid),
                                                size = Size((size.width - insetMid * 2f).coerceAtLeast(1f), hStrip),
                                                cornerRadius = CornerRadius(rMid, rMid),
                                                style = Stroke(width = strokePx),
                                            )
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .graphicsLayer {
                                                shadowElevation = 5.dp.toPx()
                                                shape = RoundedCornerShape(coverCornerDp)
                                                clip = false
                                            }
                                            .border(
                                                width = 0.85.dp,
                                                color = if (isLight) {
                                                    Color.White.copy(alpha = 0.90f)
                                                } else {
                                                    Color.White.copy(alpha = 0.24f)
                                                },
                                                shape = RoundedCornerShape(coverCornerDp),
                                            ),
                                    ) {
                                        BookCover(
                                            book = item.leadBook,
                                            palette = palette,
                                            width = cardWidthDp,
                                            height = cardHeightDp,
                                            cornerRadius = coverCornerDp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(trayBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SquartorIcons.CollectionsBookmark,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = resolveMergeSeriesSubtitle(
                        itemCount = activePreviewItems.size,
                        totalBookCount = lastSelectedCountForSeries,
                    ),
                    color = palette.text.copy(alpha = if (isLight) 0.56f else 0.64f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            // Full-Width Apple iOS Borderless Grouped Input Capsule (generous space, zero glyph clipping)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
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
                                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitGroupSeries() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(groupSeriesFocusRequester),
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
                            imageVector = SquartorIcons.Close,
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
