package com.squartor.reader.ui.screens

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import kotlin.math.abs
import kotlin.math.tanh
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ios27GlassSurface
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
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
    val activeInnerCapsuleColor = remember(isDarkGlass, dockBlurLevel, palette.primary, palette.primarySoft) {
        if (!isDarkGlass) {
            val lightEase = 0.12f * dockBlurLevel + 0.28f * dockBlurLevel * dockBlurLevel + 0.60f * dockBlurLevel * dockBlurLevel * dockBlurLevel
            val a = (0.34f + lightEase * 0.48f).coerceIn(0.32f, 0.84f)
            Color.White.copy(alpha = a)
        } else {
            com.squartor.reader.ui.glass.ios27DockRestingPillColorFor(
                palette = palette,
                blurLevel = dockBlurLevel,
                isDark = true,
                isPhotoWall = false,
            )
        }
    }
    val selectedPillTextColor = if (palette.isLight) {
        palette.accentText
    } else {
        lerpColor(palette.primarySoft, Color.White, 0.20f)
    }
    val unselectedPillTextColor = if (palette.isLight) Color(0xFF44424A) else Color(0xFF8C909E)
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

    // Unified iOS 27 Kyant0 Liquid Glass Segmented Capsule aligned with header left/right edges (16.dp)
    val isDarkGlass = !palette.isLight
    // 选中滑块与底部 Dock 栏静止选区（LiquidNavigationDock.atRestCapsuleFill）使用同一套无边框磨砂熏色配方
    val dockBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val activeInnerCapsuleColor = remember(isDarkGlass, dockBlurLevel, palette.primary, palette.primarySoft) {
        if (!isDarkGlass) {
            val lightEase = 0.12f * dockBlurLevel + 0.28f * dockBlurLevel * dockBlurLevel + 0.60f * dockBlurLevel * dockBlurLevel * dockBlurLevel
            val a = (0.34f + lightEase * 0.48f).coerceIn(0.32f, 0.84f)
            Color.White.copy(alpha = a)
        } else {
            com.squartor.reader.ui.glass.ios27DockRestingPillColorFor(
                palette = palette,
                blurLevel = dockBlurLevel,
                isDark = true,
                isPhotoWall = false,
            )
        }
    }
    // 选中/未选中文字色与 Dock 栏 activeTint / inactiveColor 完全一致
    val selectedPillTextColor = if (palette.isLight) {
        palette.accentText
    } else {
        lerpColor(palette.primarySoft, Color.White, 0.20f)
    }
    val unselectedPillTextColor = if (palette.isLight) Color(0xFF44424A) else Color(0xFF8C909E)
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
        (capsuleWindowWidthPx - with(capsuleDensity) { 38.dp.roundToPx() }).coerceAtLeast(1)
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
            .then(if (suppressOuterGlass) Modifier else Modifier.padding(horizontal = 16.dp))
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
                                .padding(top = 12.dp, bottom = 0.dp, start = 16.dp, end = 16.dp)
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

