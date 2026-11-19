package com.squartor.reader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassDialog
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.ios27FilterPillTints
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfFilterCapsuleTrack(
    tabs: List<String>,
    selectedTab: String,
    customShelves: List<String>,
    books: List<BookEntry>,
    palette: AppPalette,
    accentOnGlass: Color,
    tabPillBackdrop: GlassBackdrop?,
    suspendBlurState: State<Boolean>,
    onSelectTab: (String) -> Unit,
    onRequestDeleteShelf: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
                // Unified iOS 27 Liquid Glass Capsule Track aligned with header left/right edges (20.dp)
                val (_, accentPillTint) = ios27FilterPillTints(palette, readingStyle)
                val isDarkGlass = !palette.isLight
                val glassBlur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
                val trackTintOverride = remember(palette, isDarkGlass, glassBlur) {
                    if (isDarkGlass) {
                        Color.White.copy(alpha = (0.06f + 0.06f * glassBlur).coerceIn(0.05f, 0.14f))
                    } else {
                        Color.White.copy(alpha = (0.72f + 0.14f * glassBlur).coerceIn(0.68f, 0.88f))
                    }
                }
                val activeInnerCapsuleColor = remember(palette, accentPillTint, isDarkGlass) {
                    if (isDarkGlass) {
                        lerpColor(Color(0xFF2D3440), accentPillTint.copy(alpha = 1f), 0.28f).copy(alpha = 0.80f)
                    } else {
                        lerpColor(Color.White, accentPillTint.copy(alpha = 1f), 0.20f).copy(alpha = 0.88f)
                    }
                }
                val activeInnerBorderColor = remember(isDarkGlass) {
                    if (isDarkGlass) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.92f)
                }
                val selectedPillTextColor = if (palette.isLight) {
                    accentOnGlass
                } else {
                    lerpColor(palette.primarySoft, Color.White, 0.68f)
                }
                val unselectedPillTextColor = palette.text.copy(alpha = if (palette.isLight) 0.72f else 0.84f)
                val filterScrollState = rememberScrollState()
                val tabBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
                val pillLeftAnim = remember { Animatable(0f) }
                val pillWidthAnim = remember { Animatable(0f) }
                var pillInitialized by remember { mutableStateOf(false) }

                LaunchedEffect(selectedTab, tabs) {
                    snapshotFlow { tabBounds[selectedTab] }.collectLatest { bounds ->
                        if (bounds == null) return@collectLatest
                        val (targetLeft, targetWidth) = bounds
                        if (targetWidth <= 0f) return@collectLatest
                        if (!pillInitialized) {
                            pillLeftAnim.snapTo(targetLeft)
                            pillWidthAnim.snapTo(targetWidth)
                            pillInitialized = true
                        } else {
                            coroutineScope {
                                launch {
                                    pillLeftAnim.animateTo(
                                        targetValue = targetLeft,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
                                    )
                                }
                                launch {
                                    pillWidthAnim.animateTo(
                                        targetValue = targetWidth,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
                                    )
                                }
                            }
                        }
                        val viewport = filterScrollState.viewportSize
                        if (viewport > 0 && filterScrollState.maxValue > 0) {
                            val edgePad = targetWidth * 0.25f
                            val desiredMinScroll = (targetLeft + targetWidth + edgePad - viewport).roundToInt()
                            val desiredMaxScroll = (targetLeft - edgePad).roundToInt()
                            val curScroll = filterScrollState.value
                            val scrollTarget = when {
                                curScroll < desiredMinScroll -> desiredMinScroll.coerceIn(0, filterScrollState.maxValue)
                                curScroll > desiredMaxScroll -> desiredMaxScroll.coerceIn(0, filterScrollState.maxValue)
                                else -> curScroll
                            }
                            if (scrollTarget != curScroll) {
                                filterScrollState.animateScrollTo(scrollTarget)
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(44.dp),
                ) {
                    IsolatedRecomposeScope {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .ios27FloatingChromeElevation(
                                    isLight = palette.isLight,
                                    powerSave = LocalPowerSaveMode.current,
                                )
                                .ios27GlassSurface(
                                    shape = CircleShape,
                                    palette = palette,
                                    style = readingStyle,
                                    variant = Ios27GlassVariant.Chrome,
                                    backdrop = tabPillBackdrop,
                                    tintOverride = trackTintOverride,
                                    isInteractive = false,
                                    suspendVitroBlur = suspendBlurState.value,
                                    showContrastBorder = false,
                                    showFingerHighlight = false,
                                ),
                        )
                    }
                    val capsuleDensity = LocalDensity.current
                    val capsuleWindowWidthPx = LocalWindowInfo.current.containerSize.width
                    val defaultTrackWidthPx = remember(capsuleWindowWidthPx, capsuleDensity) {
                        (capsuleWindowWidthPx - with(capsuleDensity) { 46.dp.roundToPx() }).coerceAtLeast(1)
                    }
                    var trackInnerWidthPx by remember { mutableIntStateOf(defaultTrackWidthPx) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 3.dp)
                            .clip(CircleShape)
                            .onSizeChanged { sz ->
                                if (sz.width > 0 && trackInnerWidthPx != sz.width) {
                                    trackInnerWidthPx = sz.width
                                }
                            },
                    ) {
                        val trackInnerWidth = with(capsuleDensity) { trackInnerWidthPx.toDp() }
                        val fairTabMinWidth = if (tabs.isNotEmpty()) {
                            (trackInnerWidth / tabs.size).coerceAtLeast(0.dp)
                        } else {
                            0.dp
                        }
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .horizontalScroll(filterScrollState)
                                    .defaultMinSize(minWidth = trackInnerWidth)
                                    .drawBehind {
                                        val insetPx = 3.dp.toPx()
                                        val pillH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                                        val currentBounds = tabBounds[selectedTab]
                                        val pillLeft = if (pillInitialized) pillLeftAnim.value else (currentBounds?.first ?: 0f)
                                        val pillWidth = if (pillInitialized) pillWidthAnim.value else (currentBounds?.second ?: 0f)
                                        if (pillWidth > 2f) {
                                            val r = pillH * 0.5f
                                            drawRoundRect(
                                                color = activeInnerCapsuleColor,
                                                topLeft = Offset(pillLeft, insetPx),
                                                size = Size(pillWidth, pillH),
                                                cornerRadius = CornerRadius(r, r),
                                            )
                                            val strokePx = 0.85.dp.toPx()
                                            drawRoundRect(
                                                color = activeInnerBorderColor,
                                                topLeft = Offset(pillLeft + strokePx * 0.5f, insetPx + strokePx * 0.5f),
                                                size = Size(
                                                    (pillWidth - strokePx).coerceAtLeast(1f),
                                                    (pillH - strokePx).coerceAtLeast(1f),
                                                ),
                                                cornerRadius = CornerRadius(r, r),
                                                style = Stroke(width = strokePx),
                                            )
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                tabs.forEach { tab ->
                                    key(tab) {
                                        val isSelected = selectedTab == tab
                                        val selectProgressState = animateFloatAsState(
                                            targetValue = if (isSelected) 1f else 0f,
                                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
                                            label = "shelfTabSelectProgress",
                                        )
                                        val count = when (tab) {
                                            DEFAULT_SHELF_NAME -> books.size
                                            "在读" -> books.count { it.progress > 0.0 && it.progress < 0.999 }
                                            "未读" -> books.count { it.progress <= 0.0 }
                                            else -> books.count { it.shelfName == tab }
                                        }
                                        val label = if (tab == DEFAULT_SHELF_NAME) "$DEFAULT_SHELF_LABEL $count" else "$tab $count"
                                        val isCustom = tab in customShelves
                                        val tabInteraction = remember(tab) { MutableInteractionSource() }
                                        val isTabPressed by tabInteraction.collectIsPressedAsState()
                                        val tabPressScale by animateFloatAsState(
                                            targetValue = if (isTabPressed) 0.95f else 1f,
                                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
                                            label = "shelfTabPressScale",
                                        )

                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .defaultMinSize(minWidth = fairTabMinWidth)
                                                .onPlaced { coords ->
                                                    tabBounds[tab] = coords.positionInParent().x to coords.size.width.toFloat()
                                                }
                                                .graphicsLayer {
                                                    scaleX = tabPressScale
                                                    scaleY = tabPressScale
                                                }
                                                .combinedClickable(
                                                    interactionSource = tabInteraction,
                                                    indication = null,
                                                    onClick = {
                                                        if (selectedTab != tab) {
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        onSelectTab(tab)
                                                    },
                                                    onLongClick = {
                                                        if (isCustom) {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onRequestDeleteShelf(tab)
                                                        }
                                                    },
                                                )
                                                .padding(horizontal = 13.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier.graphicsLayer {
                                                    val s = 1f + 0.025f * selectProgressState.value
                                                    scaleX = s
                                                    scaleY = s
                                                },
                                            ) {
                                                ShelfTabPillText(
                                                    label = label,
                                                    isSelected = isSelected,
                                                    selectedColor = selectedPillTextColor,
                                                    unselectedColor = unselectedPillTextColor,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

}

@Composable
internal fun ShelfSeriesVolumeAndRenameDialogs(
    seriesActionTargetBookState: MutableState<BookEntry?>,
    renamingSeriesBlock: ShelfBookBlock?,
    onDismissRename: () -> Unit,
    parentBlock: ShelfBookBlock?,
    palette: AppPalette,
    seriesTileCoverCoords: Map<String, LayoutCoordinates>,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesReorderModeState: MutableState<Boolean>,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
    onEditBook: (BookEntry) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
) {
        // Single Volume Action Dialog from Series Grid Tile
        seriesActionTargetBookState.value?.let { actionVolume ->
            LiquidGlassDialog(
                onDismissRequest = { seriesActionTargetBookState.value = null },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = cleanBookTitle(actionVolume.title),
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${actionVolume.safeCurrentChapter.title} · ${(actionVolume.progress * 100).roundToInt()}%",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.62f else 0.70f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ShelfDialogPillButton(
                        label = if (actionVolume.progress > 0.0) "继续阅读" else "开始阅读",
                        palette = palette,
                        isPrimary = true,
                        onClick = {
                            val volumeBounds = seriesTileCoverCoords[actionVolume.id]
                                ?.takeIf { it.isAttached }
                                ?.unclippedBoundsInRoot()
                            seriesActionTargetBookState.value = null
                            onLaunchBook(actionVolume, volumeBounds)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShelfDialogPillButton(
                        label = "编辑书籍信息",
                        palette = palette,
                        isPrimary = false,
                        onClick = {
                            seriesActionTargetBookState.value = null
                            onEditBook(actionVolume)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShelfDialogPillButton(
                        label = "调整分卷排序",
                        palette = palette,
                        isPrimary = false,
                        onClick = {
                            seriesActionTargetBookState.value = null
                            seriesReorderModeState.value = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShelfDialogPillButton(
                        label = "移出当前系列",
                        palette = palette,
                        isPrimary = false,
                        isDanger = true,
                        onClick = {
                            seriesActionTargetBookState.value = null
                            onRemoveFromSeries(actionVolume.id)
                            if ((parentBlock?.books?.size ?: 0) <= 2) {
                                activeSeriesBlockKeyState.value = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Rename Series Dialog (Vitro iOS 27 Glass)
        renamingSeriesBlock?.let { seriesBlock ->
            var newSeriesName by remember(seriesBlock.key) { mutableStateOf(seriesBlock.title) }
            LiquidGlassDialog(
                onDismissRequest = onDismissRename,
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "重命名系列分组",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    ShelfGlassTextField(
                        value = newSeriesName,
                        onValueChange = { newSeriesName = it },
                        label = "系列名称",
                        palette = palette,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = onDismissRename,
                        )
                        ShelfDialogPillButton(
                            label = "保存",
                            palette = palette,
                            isPrimary = true,
                            onClick = {
                                val trimmed = newSeriesName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onGroupSeries(
                                        seriesBlock.books.map { it.id }.toSet(),
                                        trimmed,
                                    )
                                }
                                onDismissRename()
                                activeSeriesBlockKeyState.value = null
                            },
                        )
                    }
                }
            }
        }

}

@OptIn(ExperimentalMaterial3Api::class)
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
    showDeleteConfirmDialog: Boolean,
    onShowDeleteConfirmDialogChange: (Boolean) -> Unit,
    selectedTab: String,
    onSelectedTabChange: (String) -> Unit,
    selectedBookIds: Set<String>,
    onClearSelection: () -> Unit,
    books: List<BookEntry>,
    customShelves: List<String>,
    palette: AppPalette,
    accentOnGlass: Color,
    activeScreenBackdrop: GlassBackdrop?,
    onUpdateBookMeta: (String, String, String) -> Unit,
    onAddShelf: (String) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onMoveBooksToShelf: (Set<String>, String?) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
    onDeleteBooks: (Set<String>) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
        // Edit Book Metadata Dialog (Vitro iOS 27 Glass)
        editingBook?.let { target ->
            var titleInput by remember(target.id) { mutableStateOf(target.title) }
            var authorInput by remember(target.id) { mutableStateOf(target.author) }

            LiquidGlassDialog(
                onDismissRequest = { onEditingBookChange(null) },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "编辑书籍信息",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    ShelfGlassTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = "书名",
                        palette = palette,
                    )
                    ShelfGlassTextField(
                        value = authorInput,
                        onValueChange = { authorInput = it },
                        label = "作者",
                        palette = palette,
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
                            onClick = { onEditingBookChange(null) },
                        )
                        ShelfDialogPillButton(
                            label = "保存",
                            palette = palette,
                            isPrimary = true,
                            onClick = {
                                onUpdateBookMeta(
                                    target.id,
                                    titleInput.trim().ifEmpty { target.title },
                                    authorInput.trim().ifEmpty { target.author },
                                )
                                onEditingBookChange(null)
                            },
                        )
                    }
                }
            }
        }

        // Create Shelf In-Window Liquid Glass Modal (spring pop-out, live backdrop refraction)
        if (createShelfRendered) {
            var shelfNameInput by remember { mutableStateOf("") }
            LaunchedEffect(showCreateShelfDialog) {
                if (showCreateShelfDialog) {
                    shelfNameInput = ""
                }
            }
            BackHandler(enabled = showCreateShelfDialog) {
                onShowCreateShelfDialogChange(false)
            }
            val createShelfTransition = updateTransition(
                transitionState = createShelfVisibleState,
                label = "shelfCreateDialogTransition",
            )
            val modalScaleProgress by createShelfTransition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(dampingRatio = 0.78f, stiffness = 440f)
                    } else {
                        spring(dampingRatio = 0.96f, stiffness = 560f)
                    }
                },
                label = "shelfCreateModalScale",
            ) { shown -> if (shown) 1f else 0f }
            val modalAlpha by createShelfTransition.animateFloat(
                transitionSpec = {
                    tween(durationMillis = if (targetState) 180 else 140)
                },
                label = "shelfCreateModalAlpha",
            ) { shown -> if (shown) 1f else 0f }
            val scrimInteraction = remember { MutableInteractionSource() }
            val cardInteraction = remember { MutableInteractionSource() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(40f)
                    .background(
                        Color.Black.copy(alpha = (if (palette.isLight) 0.24f else 0.44f) * modalAlpha.coerceIn(0f, 1f)),
                    )
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                    ) {
                        onShowCreateShelfDialogChange(false)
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
                            style = readingStyle,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = activeScreenBackdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                        )
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                ) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
                        LocalGlassDarkTheme provides !palette.isLight,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "新建书架分类",
                                color = palette.text,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            ShelfGlassTextField(
                                value = shelfNameInput,
                                onValueChange = { shelfNameInput = it },
                                label = "书架名称",
                                placeholder = "例如：轻小说、推理、待看",
                                palette = palette,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            ) {
                                ShelfDialogPillButton(
                                    label = "取消",
                                    palette = palette,
                                    isPrimary = false,
                                    onClick = { onShowCreateShelfDialogChange(false) },
                                )
                                ShelfDialogPillButton(
                                    label = "创建",
                                    palette = palette,
                                    isPrimary = true,
                                    onClick = {
                                        val trimmed = shelfNameInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            onAddShelf(trimmed)
                                            onSelectedTabChange(trimmed)
                                        }
                                        onShowCreateShelfDialogChange(false)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Delete Custom Shelf Confirmation Dialog (Vitro iOS 27 Glass)
        shelfPendingDelete?.let { targetShelf ->
            LiquidGlassDialog(
                onDismissRequest = { onShelfPendingDeleteChange(null) },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
        }

        // Move Selected Books to Shelf Sheet (Vitro iOS 27 Glass)
        if (showMoveShelfSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val sheetBg = if (palette.isLight) {
                Color(0xFFF6F7FB).copy(alpha = 0.92f)
            } else {
                Color(0xFF171822).copy(alpha = 0.92f)
            }
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

            ModalBottomSheet(
                onDismissRequest = { onShowMoveShelfSheetChange(false) },
                sheetState = sheetState,
                shape = sheetShape,
                containerColor = Color.Transparent,
                dragHandle = null,
            ) {
                CompositionLocalProvider(
                    LocalVitroBackdrop provides null,
                    LocalGlassDarkTheme provides !palette.isLight,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(sheetShape)
                            .background(sheetBg)
                            .border(
                                width = 0.5.dp,
                                color = if (palette.isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f),
                                shape = sheetShape,
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(palette.text.copy(alpha = if (palette.isLight) 0.18f else 0.24f)),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "移动 ${selectedBookIds.size} 本书至书架",
                                color = palette.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(2.dp))

                            ShelfMoveOptionCard(
                                label = "默认书架（移出自定义分类）",
                                palette = palette,
                                backdrop = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMoveBooksToShelf(selectedBookIds, null)
                                    onClearSelection()
                                    onShowMoveShelfSheetChange(false)
                                },
                            )

                            customShelves.forEach { shelf ->
                                ShelfMoveOptionCard(
                                    label = shelf,
                                    palette = palette,
                                    backdrop = null,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveBooksToShelf(selectedBookIds, shelf)
                                        onClearSelection()
                                        onShowMoveShelfSheetChange(false)
                                    },
                                )
                            }

                            val newShelfInteraction = remember { MutableInteractionSource() }
                            val newShelfGlassState = rememberSafeGlassEffectState(
                                interactionSource = newShelfInteraction,
                                active = showMoveShelfSheet,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .ios27GlassSurface(
                                        shape = CircleShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.AccentPill,
                                        backdrop = null,
                                        isInteractive = true,
                                        showContrastBorder = false,
                                        state = newShelfGlassState,
                                        interactionSource = newShelfInteraction,
                                    )
                                    .clickable(
                                        interactionSource = newShelfInteraction,
                                        indication = null,
                                        onClick = {
                                            onShowMoveShelfSheetChange(false)
                                            onShowCreateShelfDialogChange(true)
                                        },
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = accentOnGlass, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "新建书架",
                                    color = accentOnGlass,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        // Group Selected Books as Series Dialog (Vitro iOS 27 Glass)
        if (showGroupSeriesDialog) {
            val defaultSeriesName = remember(selectedBookIds, books) {
                val firstSelected = books.firstOrNull { it.id in selectedBookIds }
                if (firstSelected != null) normalizeSeriesBaseTitle(firstSelected.title) else ""
            }
            var seriesNameInput by remember(defaultSeriesName) { mutableStateOf(defaultSeriesName) }

            LiquidGlassDialog(
                onDismissRequest = { onShowGroupSeriesDialogChange(false) },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "合并为系列丛书",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "将已选的 ${selectedBookIds.size} 本书归入同一个系列封面堆叠：",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.68f else 0.74f),
                        fontSize = 13.sp,
                    )
                    ShelfGlassTextField(
                        value = seriesNameInput,
                        onValueChange = { seriesNameInput = it },
                        label = "系列名称",
                        palette = palette,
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
                            onClick = { onShowGroupSeriesDialogChange(false) },
                        )
                        ShelfDialogPillButton(
                            label = "合并",
                            palette = palette,
                            isPrimary = true,
                            onClick = {
                                val trimmed = seriesNameInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onGroupSeries(selectedBookIds, trimmed)
                                    onClearSelection()
                                }
                                onShowGroupSeriesDialogChange(false)
                            },
                        )
                    }
                }
            }
        }

        // Delete Selected Books Confirmation Dialog (Vitro iOS 27 Glass)
        if (showDeleteConfirmDialog) {
            LiquidGlassDialog(
                onDismissRequest = { onShowDeleteConfirmDialogChange(false) },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "删除所选书籍",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "确定从书架中移除已选择的 ${selectedBookIds.size} 本书籍吗？",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.68f else 0.74f),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = { onShowDeleteConfirmDialogChange(false) },
                        )
                        ShelfDialogPillButton(
                            label = "确认删除",
                            palette = palette,
                            isPrimary = true,
                            isDanger = true,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDeleteBooks(selectedBookIds)
                                onClearSelection()
                                onShowDeleteConfirmDialogChange(false)
                            },
                        )
                    }
                }
            }
        }

}

@Composable
internal fun MultiSelectActionButton(
    icon: ImageVector,
    label: String,
    palette: AppPalette,
    tint: Color = palette.text,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "multiSelectBtnScale",
    )
    Column(
        modifier = Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (pressed) palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.14f) else Color.Transparent,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun ShelfMoveOptionCard(
    label: String,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onClick: () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .ios27GlassSurface(
                shape = RoundedCornerShape(16.dp),
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Card,
                backdrop = backdrop,
                isInteractive = false,
                showContrastBorder = false,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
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
internal fun ShelfGlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    palette: AppPalette,
    placeholder: String? = null,
) {
    val isLight = palette.isLight
    val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.16f) else palette.accentText
    var isFocused by remember { mutableStateOf(false) }
    val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.085f)
    val trayRim = if (isFocused) {
        accent.copy(alpha = if (isLight) 0.55f else 0.65f)
    } else {
        if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            color = if (isFocused) accent else palette.text.copy(alpha = if (isLight) 0.64f else 0.70f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(trayBg)
                .border(
                    width = if (isFocused) 1.dp else 0.5.dp,
                    color = trayRim,
                    shape = RoundedCornerShape(14.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        color = palette.muted.copy(alpha = 0.7f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }
            if (value.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                val clearInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = clearInteraction,
                            indication = null,
                        ) { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = palette.text.copy(alpha = 0.50f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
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
    val readingStyle = LocalReadingStyle.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "shelfDialogPillPress",
    )

    val variant = if (isPrimary) Ios27GlassVariant.AccentPill else Ios27GlassVariant.SubtlePill
    val dangerTint = Color(0xFFEF4444)
    val tintOverride = if (isPrimary && isDanger) {
        dangerTint.copy(alpha = if (isLight) 0.18f else 0.26f)
    } else {
        Color.Unspecified
    }
    val textColor = when {
        isPrimary && isDanger -> if (isLight) lerpColor(dangerTint, Color.Black, 0.15f) else Color(0xFFFF6B6B)
        isPrimary -> if (isLight) lerpColor(palette.accentText, Color.Black, 0.18f) else palette.accentText
        else -> palette.text.copy(alpha = if (isLight) 0.72f else 0.78f)
    }

    // Never inherit LocalVitroBackdrop inside dialog/card buttons (prevents RenderThread nested glass SIGSEGV).
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = readingStyle,
                variant = variant,
                backdrop = null,
                tintOverride = tintOverride,
                isInteractive = false,
                showContrastBorder = false,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.5.sp,
            fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
internal fun ShelfSearchFilterSlot(
    targetSearchVisible: Boolean,
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    palette: AppPalette,
    accentOnGlass: Color,
    headerBackdrop: GlassBackdrop?,
    suspendBlurState: State<Boolean>,
) {
    val readingStyle = LocalReadingStyle.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
                // Expandable Apple Books Style Search Filter Pill strictly synced 1:1 with grid offset via searchExpandAnim
                val showSearchSlot = targetSearchVisible || searchExpandAnim.value > 0.001f
                if (showSearchSlot) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(1f)
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val frac = searchExpandAnim.value.coerceIn(0f, 1f)
                                val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, visibleHeight) {
                                    placeable.placeRelative(0, visibleHeight - placeable.height)
                                }
                            },
                    ) {
                        val searchInteraction = remember { MutableInteractionSource() }
                        val searchGlassState = rememberSafeGlassEffectState(
                            interactionSource = searchInteraction,
                            active = targetSearchVisible,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 6.dp, start = 20.dp, end = 20.dp)
                                .graphicsLayer {
                                    alpha = (searchExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .ios27GlassSurface(
                                        shape = CircleShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.Chrome,
                                        backdrop = headerBackdrop,
                                        isInteractive = true,
                                        suspendVitroBlur = suspendBlurState.value,
                                        showContrastBorder = false,
                                        state = searchGlassState,
                                        interactionSource = searchInteraction,
                                    )
                                    .clickable(
                                        interactionSource = searchInteraction,
                                        indication = null,
                                        onClick = { runCatching { focusRequester.requestFocus() } },
                                    )
                                    .padding(horizontal = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = palette.text.copy(alpha = if (palette.isLight) 0.56f else 0.65f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "搜索书名、作者或系列…",
                                            color = palette.text.copy(alpha = if (palette.isLight) 0.45f else 0.52f),
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { onSearchQueryChange(it) },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = palette.text,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(accentOnGlass),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                focusManager.clearFocus(force = true)
                                                softwareKeyboardController?.hide()
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester),
                                    )
                                }
                                AnimatedVisibility(
                                    visible = searchQuery.isNotEmpty(),
                                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.72f),
                                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.72f),
                                ) {
                                    val clearSearchInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = clearSearchInteraction,
                                                indication = null,
                                            ) { onSearchQueryChange("") },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "清除搜索词",
                                            tint = palette.text.copy(alpha = 0.68f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
}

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
    selectedTab: String,
    customShelves: List<String>,
    onRequestDeleteShelf: (String) -> Unit,
    showMoreMenu: Boolean,
    onDismissMoreMenu: () -> Unit,
    moreAnchorRect: Rect?,
    onMorePresentingChanged: (Boolean) -> Unit,
    onMoreOrbVisibilityChanged: (Float) -> Unit,
    palette: AppPalette,
    activeScreenBackdrop: GlassBackdrop?,
) {
    val haptics = LocalHapticFeedback.current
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
            val headerCornerDp = 22.dp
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

            val moreMenuItems = remember(viewMode, selectedTab, customShelves, haptics) {
                buildList {
                    ShelfViewMode.entries.forEach { mode ->
                        val modeIcon = when (mode) {
                            ShelfViewMode.Grid3 -> Icons.Rounded.GridView
                            ShelfViewMode.ListView -> Icons.AutoMirrored.Rounded.ViewList
                        }
                        add(
                            VitroGlassPopoverItem(
                                label = mode.label,
                                selected = viewMode == mode,
                                icon = modeIcon,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectViewMode(mode)
                                },
                            )
                        )
                    }
                    if (selectedTab in customShelves) {
                        add(
                            VitroGlassPopoverItem(
                                label = "删除「$selectedTab」",
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Color(0xFFEF4444),
                                onClick = {
                                    onRequestDeleteShelf(selectedTab)
                                },
                            )
                        )
                    }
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
