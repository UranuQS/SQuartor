package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.kyantLiquidGlassSurface
import kotlin.math.abs
import kotlin.math.tanh
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27FilterPillTints
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfFilterMorphPreview(
    tabs: List<String>,
    selectedTab: String,
    books: List<BookEntry>,
    palette: AppPalette,
) {
    val readingStyle = LocalReadingStyle.current
    val isDarkGlass = !palette.isLight
    val dockBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val activeInnerCapsuleColor = remember(isDarkGlass, dockBlurLevel) {
        if (!isDarkGlass) {
            val lightEase = 0.12f * dockBlurLevel + 0.28f * dockBlurLevel * dockBlurLevel + 0.60f * dockBlurLevel * dockBlurLevel * dockBlurLevel
            val a = (0.34f + lightEase * 0.48f).coerceIn(0.32f, 0.84f)
            Color.White.copy(alpha = a)
        } else {
            val a = (0.09f + dockBlurLevel * 0.26f).coerceIn(0.09f, 0.36f)
            Color(0xFFF0F2FA).copy(alpha = a)
        }
    }
    val selectedPillTextColor = if (palette.isLight) {
        palette.accentText
    } else {
        lerpColor(palette.primarySoft, Color.White, 0.20f)
    }
    val unselectedPillTextColor = if (palette.isLight) Color(0xFF44424A) else Color(0xFFE6E8F2)
    val capsuleDensity = LocalDensity.current
    val insetPx = with(capsuleDensity) { 3.dp.toPx() }
    val visibleTabs = remember(tabs) { tabs.ifEmpty { listOf(DEFAULT_SHELF_NAME) } }
    val selectedIdx = remember(visibleTabs, selectedTab) {
        visibleTabs.indexOf(selectedTab).coerceAtLeast(0)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 3.dp)
            .clip(CircleShape)
            .drawBehind {
                val count = visibleTabs.size.coerceAtLeast(1)
                val pillWidth = size.width / count.toFloat()
                val pillLeft = pillWidth * selectedIdx
                val pillH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                if (pillWidth > 2f) {
                    val r = pillH * 0.5f
                    if (!isDarkGlass && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        com.squartor.reader.PrebakedOuterShadow.draw(
                            scope = this,
                            left = pillLeft,
                            top = insetPx + 1.dp.toPx(),
                            width = pillWidth,
                            height = pillH,
                            spreadPx = 3.5.dp.toPx(),
                            tint = Color.Black,
                            alpha = 0.055f,
                            cornerRadiusPx = r,
                        )
                    }
                    drawRoundRect(
                        color = activeInnerCapsuleColor,
                        topLeft = Offset(pillLeft, insetPx),
                        size = Size(pillWidth, pillH),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        visibleTabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val count = when (tab) {
                DEFAULT_SHELF_NAME -> books.size
                "在读" -> books.count { (it.progress > 0.0 || it.lastReadAtMillis != null) && it.progress < 0.999 }
                "未读" -> books.count { it.progress <= 0.0 && it.lastReadAtMillis == null }
                else -> books.count { it.belongsToCustomShelf(tab) }
            }
            val label = if (tab == DEFAULT_SHELF_NAME) "$DEFAULT_SHELF_LABEL $count" else "$tab $count"
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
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
    suppressOuterGlass: Boolean = false,
    tabLabelOverride: ((String) -> String)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val kyantBackdrop = LocalKyantBackdrop.current
    val scope = rememberCoroutineScope()
    val useKyant = !powerSave &&
        !suspendBlurState.value &&
        kyantBackdrop != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    // Unified iOS 27 Kyant0 Liquid Glass Segmented Capsule aligned with header left/right edges (20.dp)
    val isDarkGlass = !palette.isLight
    // 选中滑块与底部 Dock 栏静止选区（LiquidNavigationDock.atRestCapsuleFill）使用同一套无边框磨砂熏色配方
    val dockBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val activeInnerCapsuleColor = remember(isDarkGlass, dockBlurLevel) {
        if (!isDarkGlass) {
            val lightEase = 0.12f * dockBlurLevel + 0.28f * dockBlurLevel * dockBlurLevel + 0.60f * dockBlurLevel * dockBlurLevel * dockBlurLevel
            val a = (0.34f + lightEase * 0.48f).coerceIn(0.32f, 0.84f)
            Color.White.copy(alpha = a)
        } else {
            val a = (0.09f + dockBlurLevel * 0.26f).coerceIn(0.09f, 0.36f)
            Color(0xFFF0F2FA).copy(alpha = a)
        }
    }
    // 选中/未选中文字色与 Dock 栏 activeTint / inactiveColor 完全一致
    val selectedPillTextColor = if (palette.isLight) {
        palette.accentText
    } else {
        lerpColor(palette.primarySoft, Color.White, 0.20f)
    }
    val unselectedPillTextColor = if (palette.isLight) Color(0xFF44424A) else Color(0xFFE6E8F2)
    val filterScrollState = rememberScrollState()
    val tabBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    val pillLeftAnim = remember { Animatable(0f) }
    val pillWidthAnim = remember { Animatable(0f) }
    val dropletLiftAnim = remember { Animatable(0f) }
    var pillInitialized by remember { mutableStateOf(false) }
    var isDraggingThumb by remember { mutableStateOf(false) }
    var dragPreviewTab by remember { mutableStateOf<String?>(null) }

    val latestTabs by rememberUpdatedState(tabs)
    val latestSelectedTab by rememberUpdatedState(selectedTab)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val effectiveHighlightedTab = dragPreviewTab ?: selectedTab

    LaunchedEffect(selectedTab, tabs) {
        snapshotFlow { tabBounds[selectedTab] }.collectLatest { bounds ->
            if (bounds == null || isDraggingThumb) return@collectLatest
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
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
                        )
                    }
                    launch {
                        pillWidthAnim.animateTo(
                            targetValue = targetWidth,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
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

    val capsuleDensity = LocalDensity.current
    val capsuleWindowWidthPx = LocalWindowInfo.current.containerSize.width
    val defaultTrackWidthPx = remember(capsuleWindowWidthPx, capsuleDensity) {
        (capsuleWindowWidthPx - with(capsuleDensity) { 46.dp.roundToPx() }).coerceAtLeast(1)
    }
    var trackInnerWidthPx by remember { mutableIntStateOf(defaultTrackWidthPx) }

    fun resolveTabAtContentX(contentX: Float): String {
        val list = latestTabs
        if (list.isEmpty()) return latestSelectedTab
        var bestTab = latestSelectedTab
        var bestDist = Float.MAX_VALUE
        for (tab in list) {
            val b = tabBounds[tab] ?: continue
            val cx = b.first + b.second * 0.5f
            val dist = abs(contentX - cx)
            if (dist < bestDist) {
                bestDist = dist
                bestTab = tab
            }
        }
        return bestTab
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (suppressOuterGlass) Modifier else Modifier.padding(horizontal = 20.dp))
            .height(44.dp),
    ) {
        val isolatedTrackPillBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(tabPillBackdrop)
        if (!suppressOuterGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                            from = tabPillBackdrop,
                            to = isolatedTrackPillBackdrop,
                        )
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = isolatedTrackPillBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        isHidden = false,
                        suspendVitroBlur = suspendBlurState.value,
                        showFingerHighlight = false,
                        forceNativeFrostedBlit = false,
                    ),
            )
        }

        val insetPx = with(capsuleDensity) { 3.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp)
                .onSizeChanged { sz ->
                    if (sz.width > 0 && trackInnerWidthPx != sz.width) {
                        trackInnerWidthPx = sz.width
                    }
                }
                .pointerInput(tabs) {
                    val touchSlopPx = viewConfiguration.touchSlop * 0.5f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val contentDownX = startX + filterScrollState.value
                        val curSelBounds = tabBounds[latestSelectedTab]
                        val startedOnSelectedPill = curSelBounds != null &&
                            contentDownX >= curSelBounds.first - 12f &&
                            contentDownX <= curSelBounds.first + curSelBounds.second + 12f
                        // 默认 3 项未溢出时整条均可拖动；若有大量自定义分组需横滚时，按住当前选中滑块即可拖动切换
                        val allowThumbDrag = filterScrollState.maxValue == 0 || startedOnSelectedPill
                        if (!allowThumbDrag) return@awaitEachGesture

                        var dragging = false
                        var grabOffsetInPill = 0f
                        var hoveredTab = latestSelectedTab

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                    val targetTab = hoveredTab
                                    val targetBounds = tabBounds[targetTab]
                                    isDraggingThumb = false
                                    dragPreviewTab = null
                                    if (targetTab != latestSelectedTab) {
                                        latestOnSelectTab(targetTab)
                                    }
                                    scope.launch {
                                        launch {
                                            dropletLiftAnim.animateTo(
                                                0f,
                                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                            )
                                        }
                                        if (targetBounds != null) {
                                            launch {
                                                pillLeftAnim.animateTo(
                                                    targetBounds.first,
                                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                                )
                                            }
                                            launch {
                                                pillWidthAnim.animateTo(
                                                    targetBounds.second,
                                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                                )
                                            }
                                        }
                                    }
                                }
                                break
                            }
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging && abs(dx) > touchSlopPx && abs(dx) >= abs(dy) * 0.85f) {
                                dragging = true
                                isDraggingThumb = true
                                val currentLeft = pillLeftAnim.value
                                val currentWidth = pillWidthAnim.value.coerceAtLeast(1f)
                                grabOffsetInPill = if (startedOnSelectedPill) {
                                    (contentDownX - currentLeft).coerceIn(currentWidth * 0.2f, currentWidth * 0.8f)
                                } else {
                                    currentWidth * 0.5f
                                }
                                hoveredTab = resolveTabAtContentX(change.position.x + filterScrollState.value)
                                dragPreviewTab = hoveredTab
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    dropletLiftAnim.animateTo(
                                        1f,
                                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
                                    )
                                }
                            }
                            if (dragging) {
                                change.consume()
                                val contentX = change.position.x + filterScrollState.value
                                val nextTab = resolveTabAtContentX(contentX)
                                if (nextTab != hoveredTab) {
                                    hoveredTab = nextTab
                                    dragPreviewTab = nextTab
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextWidth = tabBounds[nextTab]?.second
                                    if (nextWidth != null && nextWidth > 1f) {
                                        scope.launch {
                                            pillWidthAnim.animateTo(
                                                nextWidth,
                                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                                            )
                                        }
                                    }
                                }
                                val pillW = pillWidthAnim.value.coerceAtLeast(1f)
                                val minLeft = tabBounds[latestTabs.firstOrNull()]?.first ?: 0f
                                val lastBounds = tabBounds[latestTabs.lastOrNull()]
                                val maxLeft = if (lastBounds != null) {
                                    (lastBounds.first + lastBounds.second - pillW).coerceAtLeast(minLeft)
                                } else {
                                    (trackInnerWidthPx - pillW).coerceAtLeast(0f)
                                }
                                val rawLeft = contentX - grabOffsetInPill
                                val dampedLeft = when {
                                    rawLeft < minLeft -> {
                                        val over = minLeft - rawLeft
                                        minLeft - 14f * tanh(over / 42f)
                                    }
                                    rawLeft > maxLeft -> {
                                        val over = rawLeft - maxLeft
                                        maxLeft + 14f * tanh(over / 42f)
                                    }
                                    else -> rawLeft
                                }
                                scope.launch {
                                    pillLeftAnim.snapTo(dampedLeft)
                                }
                            }
                        }
                    }
                },
        ) {
            val trackInnerWidth = with(capsuleDensity) { trackInnerWidthPx.toDp() }
            val fairTabMinWidth = if (tabs.isNotEmpty()) {
                (trackInnerWidth / tabs.size).coerceAtLeast(0.dp)
            } else {
                0.dp
            }
            // 2. 标签层（纯磨砂滑块跟手滑动，移除凹透镜液泡变形伪影）
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .clip(CircleShape)
                        .horizontalScroll(filterScrollState, enabled = filterScrollState.maxValue > 0 && !isDraggingThumb)
                        .defaultMinSize(minWidth = trackInnerWidth)
                        .drawBehind {
                            val pillH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                            val currentBounds = tabBounds[selectedTab]
                            val pillLeft = if (pillInitialized) pillLeftAnim.value else (currentBounds?.first ?: 0f)
                            val pillWidth = if (pillInitialized) pillWidthAnim.value else (currentBounds?.second ?: 0f)
                            if (pillWidth > 2f) {
                                val r = pillH * 0.5f
                                if (!isDarkGlass && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                                    com.squartor.reader.PrebakedOuterShadow.draw(
                                        scope = this,
                                        left = pillLeft,
                                        top = insetPx + 1.dp.toPx(),
                                        width = pillWidth,
                                        height = pillH,
                                        spreadPx = 3.5.dp.toPx(),
                                        tint = Color.Black,
                                        alpha = 0.055f,
                                        cornerRadiusPx = r,
                                    )
                                }
                                drawRoundRect(
                                    color = activeInnerCapsuleColor,
                                    topLeft = Offset(pillLeft, insetPx),
                                    size = Size(pillWidth, pillH),
                                    cornerRadius = CornerRadius(r, r),
                                )
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        key(tab) {
                            val isSelected = effectiveHighlightedTab == tab
                            val selectProgressState = animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0f,
                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
                                label = "shelfTabSelectProgress",
                            )
                            val count = when (tab) {
                                DEFAULT_SHELF_NAME -> books.size
                                "在读" -> books.count { (it.progress > 0.0 || it.lastReadAtMillis != null) && it.progress < 0.999 }
                                "未读" -> books.count { it.progress <= 0.0 && it.lastReadAtMillis == null }
                                else -> books.count { it.belongsToCustomShelf(tab) }
                            }
                            val label = tabLabelOverride?.invoke(tab)
                                ?: if (tab == DEFAULT_SHELF_NAME) "$DEFAULT_SHELF_LABEL $count" else "$tab $count"
                            val isCustom = tab in customShelves
                            val tabInteraction = remember(tab) { MutableInteractionSource() }
                            val isTabPressed by tabInteraction.collectIsPressedAsState()
                            val tabPressScale by animateFloatAsState(
                                targetValue = if (isTabPressed && !isDraggingThumb) 0.95f else 1f,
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
    seriesActionAnchorRectState: MutableState<Rect?>,
    renamingSeriesBlock: ShelfBookBlock?,
    onDismissRename: () -> Unit,
    parentBlock: ShelfBookBlock?,
    palette: AppPalette,
    activeScreenBackdrop: GlassBackdrop?,
    seriesTileCoverCoords: Map<String, LayoutCoordinates>,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesReorderModeState: MutableState<Boolean>,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
    onEditBook: (BookEntry) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit = {},
    onGroupSeries: (Set<String>, String) -> Unit,
    onActionMenuPresentingChanged: (Boolean) -> Unit = {},
    onActionMenuOrbVisibilityChanged: (Float) -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val effectiveBackdrop = if (LocalPowerSaveMode.current || !LocalSurfaceMaterialMode.current.usesRealtimeBackdrop) null else activeScreenBackdrop
    var lastActionVolume by remember { mutableStateOf<BookEntry?>(null) }
    val currentActionVolume = seriesActionTargetBookState.value
    if (currentActionVolume != null) {
        lastActionVolume = currentActionVolume
    }
    // Single Volume Action Compact Morphing Vitro Popover (anchors directly to tile `...` glass orb)
    val volumeMenuItems = remember(lastActionVolume, parentBlock?.books?.size, palette.isLight, haptics) {
        val actionVolume = lastActionVolume ?: return@remember emptyList()
        buildList {
            if (actionVolume.isFinished) {
                add(
                    VitroGlassPopoverItem(
                        label = "重新阅读",
                        icon = Icons.Rounded.Replay,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            seriesActionTargetBookState.value = null
                            onRestartReading(actionVolume.id)
                        },
                    ),
                )
            }
            add(
                VitroGlassPopoverItem(
                    label = "编辑书籍信息",
                    icon = Icons.Rounded.Edit,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seriesActionTargetBookState.value = null
                        onEditBook(actionVolume)
                    },
                ),
            )
            add(
                VitroGlassPopoverItem(
                    label = "移出当前系列",
                    icon = Icons.Rounded.DeleteOutline,
                    tint = Color(0xFFEF4444),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seriesActionTargetBookState.value = null
                        onRemoveFromSeries(actionVolume.id)
                        if ((parentBlock?.books?.size ?: 0) <= 2) {
                            activeSeriesBlockKeyState.value = null
                        }
                    },
                ),
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = currentActionVolume != null && volumeMenuItems.isNotEmpty(),
        anchorBoundsInRoot = seriesActionAnchorRectState.value,
        items = volumeMenuItems,
        palette = palette,
        onDismiss = { seriesActionTargetBookState.value = null },
        backdrop = effectiveBackdrop,
        width = 184.dp,
        anchorCornerDp = 13.dp,
        anchorIcon = Icons.Rounded.MoreHoriz,
        anchorIconSize = 15.dp,
        onPresentingChanged = onActionMenuPresentingChanged,
        onOrbVisibilityChanged = onActionMenuOrbVisibilityChanged,
    )

    var lastRenamingBlock by remember { mutableStateOf<ShelfBookBlock?>(null) }
    if (renamingSeriesBlock != null) {
        lastRenamingBlock = renamingSeriesBlock
    }
    // Rename Series Apple iOS 26 Liquid Glass Bottom Sheet (unified with 合并为系列)
    InWindowVitroBottomSheet(
        visible = renamingSeriesBlock != null,
        onDismissRequest = onDismissRename,
        palette = palette,
        backdrop = effectiveBackdrop,
        zIndex = 62f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        lastRenamingBlock?.let { seriesBlock ->
            var newSeriesName by remember(seriesBlock.key, renamingSeriesBlock != null) {
                mutableStateOf(seriesBlock.title)
            }
            val isLight = palette.isLight
            val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
            val selectionColors = remember(accent) {
                TextSelectionColors(
                    handleColor = accent,
                    backgroundColor = accent.copy(alpha = 0.24f),
                )
            }
            var inputFocused by remember { mutableStateOf(false) }
            val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.088f)
            val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
            val canSave = newSeriesName.isNotBlank()
            val submitRename = {
                val trimmed = newSeriesName.trim()
                if (trimmed.isNotEmpty()) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGroupSeries(
                        seriesBlock.books.map { it.id }.toSet(),
                        trimmed,
                    )
                    onDismissRename()
                    activeSeriesBlockKeyState.value = null
                }
            }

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
                            onClick = onDismissRename,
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
                    text = "重命名系列分组",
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
                            if (canSave) {
                                Modifier.glassPressable(
                                    onClick = submitRename,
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
                            if (canSave) {
                                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                            } else {
                                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                            },
                        )
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存",
                        color = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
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
                    if (newSeriesName.isEmpty()) {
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
                            value = newSeriesName,
                            onValueChange = { newSeriesName = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitRename() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { inputFocused = it.isFocused },
                        )
                    }
                }
                if (newSeriesName.isNotEmpty()) {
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
                            ) { newSeriesName = "" },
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
}

/**
 * 统一的 Apple iOS 26 底部液态玻璃「编辑书籍信息」抽屉（规范基准：docs/UI_DESIGN_SPEC.md）：
 * - 供书架列表、系列展开卡片、书架单本多选栏、阅读器「书籍信息」页多入口共同复用；
 * - 支持修改书名、作者，以及通过系统相册实时预览并更换封面。
 */
@Composable
internal fun BookMetaEditBottomSheet(
    visible: Boolean,
    book: BookEntry?,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float = 62f,
    onDismiss: () -> Unit,
    onSave: (bookId: String, title: String, author: String, coverFile: File?) -> Unit,
    onRestartReading: ((String) -> Unit)? = null,
    onMarkBookFinished: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var lastEditingBook by remember { mutableStateOf<BookEntry?>(null) }
    if (book != null) {
        lastEditingBook = book
    }

    var titleInput by remember(lastEditingBook?.id, visible) {
        mutableStateOf(lastEditingBook?.title.orEmpty())
    }
    var authorInput by remember(lastEditingBook?.id, visible) {
        mutableStateOf(lastEditingBook?.author.orEmpty())
    }
    var pickedCoverFile by remember(lastEditingBook?.id, visible) {
        mutableStateOf<File?>(null)
    }
    var pickedCoverPreview by remember(lastEditingBook?.id, visible) {
        mutableStateOf<ImageBitmap?>(null)
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val targetId = lastEditingBook?.id ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "picked_covers").apply { mkdirs() }
                    val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
                    val ext = when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        else -> "jpg"
                    }
                    val dest = File(dir, "cover_${targetId}_${System.currentTimeMillis()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    } ?: return@runCatching null
                    if (!dest.exists() || dest.length() <= 0L) return@runCatching null
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(dest.absolutePath, opts)
                    val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (maxDim / sample > 512) sample *= 2
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bmp = BitmapFactory.decodeFile(dest.absolutePath, decodeOpts)?.asImageBitmap()
                    dest to bmp
                }.getOrNull()
            }
            if (result != null) {
                pickedCoverFile?.takeIf { it.absolutePath != result.first.absolutePath }?.let { old ->
                    runCatching { old.delete() }
                }
                pickedCoverFile = result.first
                pickedCoverPreview = result.second
            }
        }
    }

    InWindowVitroBottomSheet(
        visible = visible && lastEditingBook != null,
        onDismissRequest = {
            pickedCoverFile?.let { runCatching { it.delete() } }
            pickedCoverFile = null
            pickedCoverPreview = null
            onDismiss()
        },
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        lastEditingBook?.let { target ->
            val isLight = palette.isLight
            val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
            val selectionColors = remember(accent) {
                TextSelectionColors(
                    handleColor = accent,
                    backgroundColor = accent.copy(alpha = 0.24f),
                )
            }
            var titleFocused by remember { mutableStateOf(false) }
            var authorFocused by remember { mutableStateOf(false) }
            val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.088f)
            val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
            val canSave = titleInput.isNotBlank()

            val submitEdit = {
                val cleanTitle = titleInput.trim()
                if (cleanTitle.isNotEmpty()) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val coverToCommit = pickedCoverFile
                    pickedCoverFile = null
                    pickedCoverPreview = null
                    onSave(
                        target.id,
                        cleanTitle,
                        authorInput.trim().ifEmpty { target.author },
                        coverToCommit,
                    )
                }
            }

            // Apple iOS 26 Sheet Navigation Header: [×]   编辑书籍信息   [保存]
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
                            onClick = {
                                pickedCoverFile?.let { runCatching { it.delete() } }
                                pickedCoverFile = null
                                pickedCoverPreview = null
                                onDismiss()
                            },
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
                    text = "编辑书籍信息",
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
                            if (canSave) {
                                Modifier.glassPressable(
                                    onClick = submitEdit,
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
                            if (canSave) {
                                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                            } else {
                                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                            },
                        )
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存",
                        color = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            // Centered Tactile Cover Preview Hero with Ambient Primary Aura + Photo Picker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val auraBrush = remember(palette.primary, isLight) {
                    Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = if (isLight) 0.16f else 0.26f),
                            Color.Transparent,
                        ),
                    )
                }
                val launchCoverPicker = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coverPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 98.dp)
                        .drawBehind {
                            drawCircle(
                                brush = auraBrush,
                                radius = size.width * 0.56f,
                                center = Offset(size.width * 0.5f, size.height * 0.52f),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 90.dp)
                            .graphicsLayer {
                                shadowElevation = 8.dp.toPx()
                                shape = RoundedCornerShape(9.dp)
                                clip = false
                            }
                            .clip(RoundedCornerShape(9.dp))
                            .border(
                                width = 0.7.dp,
                                color = if (isLight) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(9.dp),
                            )
                            .glassPressable(
                                onClick = launchCoverPicker,
                                shape = RoundedCornerShape(9.dp),
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            ),
                    ) {
                        val previewBmp = pickedCoverPreview
                        if (previewBmp != null) {
                            Image(
                                bitmap = previewBmp,
                                contentDescription = "新封面预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            BookCover(
                                book = target,
                                palette = palette,
                                width = 64.dp,
                                height = 90.dp,
                                cornerRadius = 9.dp,
                            )
                        }
                    }

                    // Bottom-right tactile camera badge orb
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-12).dp, y = (-2).dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(palette.primary)
                            .border(1.5.dp, if (isLight) Color.White else Color(0xFF1E2028), CircleShape)
                            .clickable(onClick = launchCoverPicker),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = "更换封面",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(neutralOrbBg)
                            .glassPressable(
                                onClick = launchCoverPicker,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            )
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (pickedCoverPreview != null) "已选新封面 · 重新选择" else "更换封面",
                            color = if (pickedCoverPreview != null) accent else palette.text.copy(alpha = if (isLight) 0.72f else 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (pickedCoverPreview != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(neutralOrbBg)
                                .clickable {
                                    pickedCoverFile?.let { runCatching { it.delete() } }
                                    pickedCoverFile = null
                                    pickedCoverPreview = null
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "撤回",
                                color = palette.text.copy(alpha = if (isLight) 0.60f else 0.68f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Full-Width Apple iOS Grouped Input Capsule: 书名
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .then(
                        if (titleFocused) {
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
                Text(
                    text = "书名",
                    color = palette.muted.copy(alpha = 0.82f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (titleInput.isEmpty()) {
                        Text(
                            text = "输入书名",
                            color = palette.muted.copy(alpha = 0.62f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        BasicTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { titleFocused = it.isFocused },
                        )
                    }
                }
                if (titleInput.isNotEmpty()) {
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
                            ) { titleInput = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空书名",
                            tint = palette.text.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // Full-Width Apple iOS Grouped Input Capsule: 作者
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .then(
                        if (authorFocused) {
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
                Text(
                    text = "作者",
                    color = palette.muted.copy(alpha = 0.82f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (authorInput.isEmpty()) {
                        Text(
                            text = "输入作者名",
                            color = palette.muted.copy(alpha = 0.62f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        BasicTextField(
                            value = authorInput,
                            onValueChange = { authorInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitEdit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { authorFocused = it.isFocused },
                        )
                    }
                }
                if (authorInput.isNotEmpty()) {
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
                            ) { authorInput = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空作者",
                            tint = palette.text.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            if (target.isFinished && onRestartReading != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pickedCoverFile?.let { runCatching { it.delete() } }
                                pickedCoverFile = null
                                pickedCoverPreview = null
                                onRestartReading(target.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = if (isLight) 0.10f else 0.16f))
                        .padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "重新阅读（清空已读完并回到第 1 页）",
                        color = accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else if (!target.isFinished && onMarkBookFinished != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pickedCoverFile?.let { runCatching { it.delete() } }
                                pickedCoverFile = null
                                pickedCoverPreview = null
                                onMarkBookFinished(target.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = if (isLight) 0.10f else 0.16f))
                        .padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "标注为已读完",
                        color = accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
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
    customShelves: List<String>,
    palette: AppPalette,
    accentOnGlass: Color,
    activeScreenBackdrop: GlassBackdrop?,
    onUpdateBookMeta: (String, String, String, File?) -> Unit,
    onAddShelf: (String) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onMoveBooksToShelf: (Set<String>, String?) -> Unit,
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

        // Move Selected Books to Shelf In-Window Vitro Bottom Sheet (hoisted above Dock bar)
        InWindowVitroBottomSheet(
            visible = showMoveShelfSheet,
            onDismissRequest = { onShowMoveShelfSheetChange(false) },
            palette = palette,
            backdrop = effectiveBackdrop,
            zIndex = 60f,
            bottomPadding = 16.dp,
        ) {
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

            val newShelfBg = palette.primary.copy(alpha = if (palette.isLight) 0.94f else 0.90f)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.End)
                    .defaultMinSize(minHeight = 44.dp)
                    .glassPressable(
                        onClick = {
                            onShowMoveShelfSheetChange(false)
                            onShowCreateShelfDialogChange(true)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !palette.isLight,
                    )
                    .clip(CircleShape)
                    .background(newShelfBg, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "新建书架",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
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
            val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.088f)
            val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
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
                    text = "合并为系列",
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
                val auraBrush = remember(palette.primary, isLight) {
                    Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = if (isLight) 0.15f else 0.24f),
                            Color.Transparent,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .height(66.dp)
                        .drawBehind {
                            drawCircle(
                                brush = auraBrush,
                                radius = size.width * 0.52f,
                                center = Offset(size.width * 0.5f, size.height * 0.56f),
                            )
                        },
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
    val optionBg = if (palette.isLight) {
        Color.Black.copy(alpha = 0.048f)
    } else {
        Color.White.copy(alpha = 0.085f)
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
                .then(
                    if (isFocused) {
                        Modifier.border(
                            width = 1.dp,
                            color = trayRim,
                            shape = RoundedCornerShape(14.dp),
                        )
                    } else {
                        Modifier
                    },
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
                val selectionColors = remember(accent) {
                    TextSelectionColors(
                        handleColor = accent,
                        backgroundColor = accent.copy(alpha = 0.24f),
                    )
                }
                CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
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
                            .drawWithContent {
                                val frac = searchExpandAnim.value.coerceIn(0f, 1f)
                                if (frac < 0.999f) {
                                    val bottomBleedPx = 20.dp.toPx() * frac
                                    clipRect(
                                        left = -40.dp.toPx(),
                                        top = 0f,
                                        right = size.width + 40.dp.toPx(),
                                        bottom = size.height + bottomBleedPx,
                                    ) {
                                        this@drawWithContent.drawContent()
                                    }
                                } else {
                                    drawContent()
                                }
                            }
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 0.dp, start = 20.dp, end = 20.dp)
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
                                        isInteractive = false,
                                        state = null,
                                        interactionSource = null,
                                        showContrastBorder = false,
                                        shadowScale = 1f,
                                        suspendVitroBlur = suspendBlurState.value,
                                        showFingerHighlight = false,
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
