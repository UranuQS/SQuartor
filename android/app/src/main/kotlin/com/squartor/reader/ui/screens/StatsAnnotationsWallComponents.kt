package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 1:1 Shelf-identical 3-slot Liquid Glass Segmented Capsule (`书签 N | 划线 N | 想法 N`),
 * hosted natively inside `SharedSecondaryMorphCapsule` (`suppressOuterGlass = true`) so Tab 1 ↔ Tab 2
 * transitions and 3D flips morph in place with zero flash; falls back to standalone glass in tests.
 */
@Composable
internal fun StatsAnnotationsFilterCapsuleTrack(
    selectedKind: StatsAnnotationFilterKind,
    summary: StatsAnnotationsSummary,
    palette: AppPalette,
    tabPillBackdrop: GlassBackdrop?,
    suspended: Boolean,
    suppressOuterGlass: Boolean,
    onSelectKind: (StatsAnnotationFilterKind) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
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
    val tabs = STATS_ANNOTATION_VISIBLE_TABS
    val effectiveSelectedKind = if (selectedKind in tabs) selectedKind else StatsAnnotationFilterKind.Highlight

    val tabBounds = remember { mutableStateMapOf<StatsAnnotationFilterKind, Pair<Float, Float>>() }
    val pillLeftAnim = remember { Animatable(0f) }
    val pillWidthAnim = remember { Animatable(0f) }
    var pillInitialized by remember { mutableStateOf(false) }
    var isDraggingThumb by remember { mutableStateOf(false) }
    var dragPreviewKind by remember { mutableStateOf<StatsAnnotationFilterKind?>(null) }

    val latestSelectedKind by rememberUpdatedState(effectiveSelectedKind)
    val latestOnSelectKind by rememberUpdatedState(onSelectKind)
    val effectiveHighlightedKind = dragPreviewKind ?: effectiveSelectedKind

    LaunchedEffect(effectiveSelectedKind, powerSave) {
        snapshotFlow { tabBounds[effectiveSelectedKind] }.collectLatest { bounds ->
            if (bounds == null || isDraggingThumb) return@collectLatest
            val (targetLeft, targetWidth) = bounds
            if (targetWidth <= 0f) return@collectLatest
            if (!pillInitialized || powerSave) {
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
        }
    }

    fun resolveKindAtX(x: Float): StatsAnnotationFilterKind {
        var best = latestSelectedKind
        var bestDist = Float.MAX_VALUE
        for (kind in tabs) {
            val b = tabBounds[kind] ?: continue
            val cx = b.first + b.second * 0.5f
            val dist = abs(x - cx)
            if (dist < bestDist) {
                bestDist = dist
                best = kind
            }
        }
        return best
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (suppressOuterGlass) Modifier else Modifier.padding(horizontal = 16.dp))
            .height(44.dp),
    ) {
        val isolatedTrackBackdrop = rememberIsolatedVitroBackdrop(tabPillBackdrop)
        if (!suppressOuterGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        syncVitroBackdropCoordinates(
                            from = tabPillBackdrop,
                            to = isolatedTrackBackdrop,
                        )
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = if (powerSave) null else isolatedTrackBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        isHidden = false,
                        suspendVitroBlur = powerSave || suspended,
                        showFingerHighlight = false,
                    ),
            )
        }

        val insetPx = with(density) { 3.dp.toPx() }
        var trackInnerWidthPx by remember { mutableFloatStateOf(0f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp)
                .onPlaced { coords ->
                    val w = coords.size.width.toFloat()
                    if (w > 0f && abs(trackInnerWidthPx - w) > 0.5f) {
                        trackInnerWidthPx = w
                    }
                }
                .pointerInput(tabs) {
                    val touchSlopPx = viewConfiguration.touchSlop * 0.5f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val curSelBounds = tabBounds[latestSelectedKind]
                        val startedOnSelectedPill = curSelBounds != null &&
                            startX >= curSelBounds.first - 12f &&
                            startX <= curSelBounds.first + curSelBounds.second + 12f
                        var dragging = false
                        var grabOffsetInPill = 0f
                        var hoveredKind = latestSelectedKind

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                    val targetKind = hoveredKind
                                    val targetBounds = tabBounds[targetKind]
                                    isDraggingThumb = false
                                    dragPreviewKind = null
                                    if (targetKind != latestSelectedKind) {
                                        latestOnSelectKind(targetKind)
                                    }
                                    if (targetBounds != null) {
                                        scope.launch {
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
                                    (startX - currentLeft).coerceIn(currentWidth * 0.2f, currentWidth * 0.8f)
                                } else {
                                    currentWidth * 0.5f
                                }
                                hoveredKind = resolveKindAtX(change.position.x)
                                dragPreviewKind = hoveredKind
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (dragging) {
                                change.consume()
                                val nextKind = resolveKindAtX(change.position.x)
                                if (nextKind != hoveredKind) {
                                    hoveredKind = nextKind
                                    dragPreviewKind = nextKind
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextWidth = tabBounds[nextKind]?.second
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
                                val minLeft = tabBounds[tabs.first()]?.first ?: 0f
                                val lastBounds = tabBounds[tabs.last()]
                                val maxLeft = if (lastBounds != null) {
                                    (lastBounds.first + lastBounds.second - pillW).coerceAtLeast(minLeft)
                                } else {
                                    (trackInnerWidthPx - pillW).coerceAtLeast(0f)
                                }
                                val rawLeft = change.position.x - grabOffsetInPill
                                val dampedLeft = when {
                                    rawLeft < minLeft -> minLeft - 14f * tanh((minLeft - rawLeft) / 42f)
                                    rawLeft > maxLeft -> maxLeft + 14f * tanh((rawLeft - maxLeft) / 42f)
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
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .clip(CircleShape)
                        .drawBehind {
                            val pillH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                            val currentBounds = tabBounds[effectiveSelectedKind]
                            val pillLeft = if (pillInitialized) pillLeftAnim.value else (currentBounds?.first ?: 0f)
                            val pillWidth = if (pillInitialized) pillWidthAnim.value else (currentBounds?.second ?: 0f)
                            if (pillWidth > 2f) {
                                val r = pillH * 0.5f
                                if (!isDarkGlass && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                                    PrebakedOuterShadow.draw(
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
                    tabs.forEach { kind ->
                        key(kind) {
                            val isSelected = effectiveHighlightedKind == kind
                            val selectProgressState = animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0f,
                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
                                label = "annotTabSelectProgress_${kind.name}",
                            )
                            val count = when (kind) {
                                StatsAnnotationFilterKind.Bookmark -> summary.bookmarkCount
                                StatsAnnotationFilterKind.Highlight,
                                StatsAnnotationFilterKind.All -> summary.highlightCount
                                StatsAnnotationFilterKind.Note -> summary.noteCount
                            }
                            val tabInteraction = remember(kind) { MutableInteractionSource() }
                            val isTabPressed by tabInteraction.collectIsPressedAsState()
                            val tabPressScale by animateFloatAsState(
                                targetValue = if (isTabPressed && !isDraggingThumb) 0.95f else 1f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
                                label = "annotTabPressScale_${kind.name}",
                            )
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) selectedPillTextColor else unselectedPillTextColor,
                                animationSpec = tween(durationMillis = if (powerSave) 0 else 200),
                                label = "annotTabTextColor_${kind.name}",
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .semantics { contentDescription = kind.label }
                                    .onPlaced { coords ->
                                        tabBounds[kind] = coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .graphicsLayer {
                                        scaleX = tabPressScale
                                        scaleY = tabPressScale
                                    }
                                    .clickable(
                                        interactionSource = tabInteraction,
                                        indication = null,
                                    ) {
                                        if (effectiveSelectedKind != kind) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelectKind(kind)
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        val s = 1f + 0.025f * selectProgressState.value
                                        scaleX = s
                                        scaleY = s
                                    },
                                ) {
                                    Text(
                                        text = "${kind.label} $count",
                                        color = textColor,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        style = TabularNumStyle,
                                        maxLines = 1,
                                        softWrap = false,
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
internal fun StatsAnnotationsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    focusRequester: FocusRequester,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    accentColor: Color,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val searchInteraction = remember { MutableInteractionSource() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = null,
                tintOverride = if (palette.isLight) {
                    Color(0xFFFAFAFC).copy(alpha = 0.88f)
                } else {
                    Color(0xFF1A1C28).copy(alpha = 0.78f)
                },
                isInteractive = false,
                showContrastBorder = true,
                shadowScale = 0.90f,
                suspendVitroBlur = powerSave,
                showFingerHighlight = false,
            )
            .clickable(
                interactionSource = searchInteraction,
                indication = null,
                onClick = { runCatching { focusRequester.requestFocus() } },
            )
            .padding(horizontal = 14.dp),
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
            if (query.isEmpty()) {
                Text(
                    text = "搜索摘录、想法、书名或章节…",
                    color = palette.text.copy(alpha = if (palette.isLight) 0.45f else 0.52f),
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accentColor),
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
            visible = query.isNotEmpty(),
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.72f),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.72f),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(palette.text.copy(alpha = if (palette.isLight) 0.12f else 0.18f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onQueryChange("") },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清空搜索",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Text(
            text = "收起",
            color = accentColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
internal fun StatsHighlightColorDotRow(
    selectedColorIndex: Int?,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    onToggleColor: (Int) -> Unit,
) {
    val labelInk = if (isDark) Color(0xFFAEB3C4) else Color(0xFF565B6C)
    val ringColor = if (isDark) Color.White.copy(alpha = 0.90f) else Color(0xFF14161F).copy(alpha = 0.80f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            STATS_HIGHLIGHT_SWATCHES.forEach { swatch ->
                val isSelected = selectedColorIndex == swatch.index
                val dotScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.14f else 1f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                    label = "statsHighlightDotScale_${swatch.index}",
                )
                val semantic = colorSemantics[swatch.argb]?.takeIf { it.isNotBlank() } ?: swatch.label
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .clip(CircleShape)
                        .then(
                            if (isSelected) Modifier.border(1.8.dp, ringColor, CircleShape)
                            else Modifier,
                        )
                        .glassPressable(
                            onClick = { onToggleColor(swatch.index) },
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            haptic = null,
                            isDarkSurface = isDark,
                            contentDescription = "按${semantic}筛选",
                        )
                        .padding(3.5.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(swatch.argb)),
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color(0xFF12131A),
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }
        val activeColorLabel = selectedColorIndex
            ?.let { idx -> STATS_HIGHLIGHT_SWATCHES.getOrNull(idx) }
            ?.let { sw -> colorSemantics[sw.argb]?.takeIf { it.isNotBlank() } ?: sw.label }
            ?: "全部颜色"
        Text(
            text = activeColorLabel,
            color = if (selectedColorIndex != null) palette.accentText else labelInk,
            fontSize = 11.5.sp,
            fontWeight = if (selectedColorIndex != null) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun StatsTextAnnotationMasonryCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    isActionHighlighted: Boolean = false,
    isHeroProxy: Boolean = false,
    slotAlphaProvider: () -> Float = { 1f },
    onMeasuredBounds: (Rect) -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val accentColor = remember(item.highlightColorArgb, item.kind, palette.primary, palette.primarySoft, isDark) {
        item.highlightColorArgb?.let { Color(it) }
            ?: if (isDark) lerpColor(palette.primarySoft, Color.White, 0.14f) else palette.primary
    }
    val kindBadgeText = remember(item.kind, item.highlightColorArgb, item.annotationStyle, colorSemantics) {
        when (item.kind) {
            StatsAnnotationItemKind.Bookmark -> "书签"
            StatsAnnotationItemKind.Highlight ->
                item.highlightColorArgb?.let { resolveStatsHighlightLabel(it, colorSemantics) } ?: "划线"
            StatsAnnotationItemKind.Note -> "想法"
        }
    }
    val timeText = remember(item.createdAtMillis, nowMillis) {
        formatWallRelativeTime(item.createdAtMillis, nowMillis)
    }
    val fallbackSpineColor = remember(item.book.id, palette.primary, isDark) {
        resolveBookSpineColor(item.book, palette.primary, isDark)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = if (isHeroProxy) {
            Modifier
                .fillMaxWidth()
                .padding(12.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = slotAlphaProvider() }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onMeasuredBounds(coords.boundsInRoot())
                }
                .clip(cardShape)
                .background(cardBgColor)
                .then(
                    if (isActionHighlighted) {
                        Modifier.border(
                            width = 1.25.dp,
                            color = palette.primary.copy(alpha = if (isDark) 0.72f else 0.56f),
                            shape = cardShape,
                        )
                    } else {
                        Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
                    },
                )
                .glassPressable(
                    onClick = onClick,
                    shape = cardShape,
                    tier = GlassPressTier.Row,
                    isDarkSurface = isDark,
                    onLongPressStart = { onLongPress() },
                    longPressDelayMs = 360L,
                )
                .padding(12.dp)
        },
    ) {
        // Header row: kind pill + relative timestamp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (isDark) 0.18f else 0.13f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = kindBadgeText,
                    color = if (isDark) lerpColor(accentColor, Color.White, 0.32f) else lerpColor(accentColor, Color(0xFF14161F), 0.36f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
            Text(
                text = timeText,
                color = subtleText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }

        // Optional custom bookmark title
        if (!item.customTitle.isNullOrBlank()) {
            Text(
                text = item.customTitle,
                color = primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
            )
        }

        // Main quote / bookmark snippet with left 3dp fluorescent accent bar
        val displayExcerpt = item.excerptText.ifBlank {
            val pct = com.squartor.reader.model.formatReadingProgressPercent(item.progress)
            "${item.chapterTitle} · $pct%"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = displayExcerpt,
                color = primaryText.copy(alpha = if (isDark) 0.94f else 0.92f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // Optional thought / note callout box
        if (!item.noteText.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isDark) accentColor.copy(alpha = 0.13f) else accentColor.copy(alpha = 0.10f),
                    )
                    .padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = if (isDark) lerpColor(accentColor, Color.White, 0.30f) else lerpColor(accentColor, Color(0xFF14161F), 0.35f),
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(12.dp),
                )
                Text(
                    text = item.noteText,
                    color = if (isDark) Color(0xFFEAECEF) else Color(0xFF272A36),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Footer: mini book cover + book title & chapter caption
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 20.dp, height = 28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(fallbackSpineColor)
                    .border(
                        width = 0.5.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(4.dp),
                    ),
            ) {
                if (bookCoverThumb != null) {
                    Image(
                        bitmap = bookCoverThumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.84f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = item.bookTitle,
                    color = secondaryText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                Text(
                    text = item.chapterTitle,
                    color = subtleText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}

@Composable
internal fun StatsMangaBookmarkMasonryCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryText: Color,
    secondaryText: Color,
    isActionHighlighted: Boolean = false,
    isHeroProxy: Boolean = false,
    preloadedPageThumb: ImageBitmap? = null,
    slotAlphaProvider: () -> Float = { 1f },
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    onPageThumbReady: ((ImageBitmap?) -> Unit)? = null,
    onMeasuredBounds: (Rect) -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val pageThumb by produceState<ImageBitmap?>(
        initialValue = preloadedPageThumb,
        item.book.id,
        item.chapterIndex,
        item.pageIndex,
        resolveMangaBookmarkThumb,
        preloadedPageThumb,
    ) {
        if (preloadedPageThumb != null) {
            value = preloadedPageThumb
        } else if (resolveMangaBookmarkThumb != null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    resolveMangaBookmarkThumb(item.book, item.chapterIndex, item.pageIndex)
                }.getOrNull()
            }
            value = loaded
            onPageThumbReady?.invoke(loaded)
        }
    }
    val fallbackSpineColor = remember(item.book.id, palette.primary, isDark) {
        resolveBookSpineColor(item.book, palette.primary, isDark)
    }
    val pageNumber = item.chapterIndex + 1
    val progressPct = (item.progress * 100.0).roundToInt().coerceIn(0, 100)
    val timeText = remember(item.createdAtMillis, nowMillis) {
        formatWallRelativeTime(item.createdAtMillis, nowMillis)
    }

    Column(
        modifier = if (isHeroProxy) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = slotAlphaProvider() }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onMeasuredBounds(coords.boundsInRoot())
                }
                .clip(cardShape)
                .background(cardBgColor)
                .then(
                    if (isActionHighlighted) {
                        Modifier.border(
                            width = 1.25.dp,
                            color = palette.primary.copy(alpha = if (isDark) 0.72f else 0.56f),
                            shape = cardShape,
                        )
                    } else {
                        Modifier.border(width = 0.5.dp, color = cardBorderColor, shape = cardShape)
                    },
                )
                .glassPressable(
                    onClick = onClick,
                    shape = cardShape,
                    tier = GlassPressTier.Row,
                    isDarkSurface = isDark,
                    onLongPressStart = { onLongPress() },
                    longPressDelayMs = 360L,
                )
        },
    ) {
        // Tall portrait manga page thumbnail + corner page bookmark badge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .background(fallbackSpineColor),
        ) {
            val previewBmp = pageThumb ?: bookCoverThumb
            if (previewBmp != null) {
                Image(
                    bitmap = previewBmp,
                    contentDescription = "${item.bookTitle} 第 ${pageNumber} 页",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(fallbackSpineColor, Color(0xFF171A24)),
                            ),
                        ),
                ) {
                    Text(
                        text = "P.${String.format(Locale.US, "%03d", pageNumber)}",
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        style = TabularNumStyle,
                    )
                }
            }

            // Subtle bottom gradient cushion inside thumbnail so edge blends softly
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color(0x7A090B12),
                        ),
                    ),
            )

            // Corner page bookmark badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xB80B0D14))
                    .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 3.5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = palette.primarySoft,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = "P.$pageNumber",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }

            if (pageThumb == null && bookCoverThumb != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x9E0B0D14))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "第 $pageNumber 页",
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularNumStyle,
                    )
                }
            }
        }

        // Caption strip below manga thumbnail
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            Text(
                text = item.customTitle ?: item.bookTitle,
                color = primaryText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "第 $pageNumber 页 · $progressPct%",
                    color = secondaryText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                Text(
                    text = timeText,
                    color = secondaryText.copy(alpha = 0.78f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}

@Composable
internal fun StatsAnnotationsEmptyState(
    tabKind: StatsAnnotationFilterKind,
    periodTotalCount: Int,
    granularity: StatsGranularity,
    periodLabel: String,
    hasActiveFilters: Boolean,
    showSwitchToAll: Boolean,
    palette: AppPalette,
    primaryText: Color,
    secondaryText: Color,
    onSwitchToAll: () -> Unit,
    onResetFilters: () -> Unit,
) {
    val isDark = !palette.isLight
    val accent = if (isDark) lerpColor(palette.primarySoft, Color.White, 0.16f) else palette.accentText
    val quoteTint = (if (isDark) palette.primarySoft else palette.primary).copy(alpha = 0.14f)
    val headline = when {
        hasActiveFilters -> "当前筛选下暂无记录"
        periodTotalCount == 0 && granularity == StatsGranularity.All -> "还没有标注或书签"
        periodTotalCount == 0 -> "${periodLabel}暂无标注"
        granularity == StatsGranularity.All -> "还没有${tabKind.label}"
        else -> "${periodLabel}暂无${tabKind.label}"
    }
    val hint = if (hasActiveFilters) {
        "调整搜索词或筛选条件即可查看其他摘录"
    } else {
        "阅读时划词或添加书签，会汇聚到这里"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
    ) {
        Text(
            text = "“",
            color = quoteTint,
            fontSize = 64.sp,
            lineHeight = 48.sp,
            fontWeight = FontWeight.Light,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = headline,
            color = primaryText,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hint,
            color = secondaryText.copy(alpha = 0.85f),
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.widthIn(max = 260.dp),
        )
        if (showSwitchToAll) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onSwitchToAll,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "查看全部时间 ›",
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        } else if (hasActiveFilters) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onResetFilters,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "重置筛选",
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}
