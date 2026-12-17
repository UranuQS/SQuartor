package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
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
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.AppleProgressiveBlurSpec
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.GlassSceneBackdrop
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
    tabPillBackdrop: GlassSceneBackdrop?,
    suspended: Boolean,
    suppressOuterGlass: Boolean,
    onSelectKind: (StatsAnnotationFilterKind) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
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

    LaunchedEffect(effectiveSelectedKind) {
        snapshotFlow { tabBounds[effectiveSelectedKind] }.collectLatest { bounds ->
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
                        backdrop = isolatedTrackBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        isHidden = false,
                        suspendVitroBlur = suspended,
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
                                animationSpec = tween(durationMillis = 200),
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
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    focusRequester: FocusRequester,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    accentColor: Color,
    backdrop: GlassSceneBackdrop?,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val searchInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 0.dp, start = 16.dp, end = 16.dp)
                .graphicsLayer {
                    alpha = (searchExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = backdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        shadowScale = 1f,
                        suspendVitroBlur = false,
                        showFingerHighlight = false,
                    )
                    .clickable(
                        interactionSource = searchInteraction,
                        indication = null,
                        onClick = { runCatching { focusRequester.requestFocus() } },
                    )
                    .padding(horizontal = 15.dp),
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
                    val clearSearchInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = clearSearchInteraction,
                                indication = null,
                            ) { onQueryChange("") },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空搜索",
                            tint = palette.text.copy(alpha = 0.68f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Apple App Store "Today" Editorial Hero Book Card inside the alternating Z-zigzag equal-height Bento grid:
 * - Fills its exact Bento cell (`fillMaxSize()`) with tight `10.dp` iOS continuous squircle corners and
 *   single-layer `PrebakedOuterShadow`.
 * - Full-bleed upper cover transitions seamlessly via authentic Apple progressive Gaussian blur + `BlurUIKit`
 *   `easeInOutSine` color melt with high-contrast adaptive typography (Eyebrow + Bold Title + Lead Excerpt).
 * - Tapping launches the floating `StatsAnnotationBookZoomModal` with native iOS 26 Zoom physics.
 */
@Composable
internal fun StatsTextBookGroupMasonryCard(
    group: StatsAnnotationBookGroup,
    bookCoverThumb: ImageBitmap?,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    @Suppress("UNUSED_PARAMETER") hairlineColor: Color,
    @Suppress("UNUSED_PARAMETER") primaryText: Color,
    @Suppress("UNUSED_PARAMETER") secondaryText: Color,
    @Suppress("UNUSED_PARAMETER") subtleText: Color,
    isHiddenForZoom: Boolean,
    @Suppress("UNUSED_PARAMETER") activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float,
    onOpenBookZoom: (StatsAnnotationBookGroup, Rect?, TodayHeroCardTheme) -> Unit,
    @Suppress("UNUSED_PARAMETER") onClickItem: (StatsAnnotationWallItem, Rect?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
) {
    val cardShape = remember { AppleContinuousRoundedCornerShape(TODAY_CARD_CORNER_DP.dp) }
    androidx.compose.runtime.LaunchedEffect(group.book.id, group.book.coverPath) {
        val path = group.book.coverPath
        if (!path.isNullOrBlank()) {
            val inserted = withContext(Dispatchers.IO) {
                runCatching { warmCoverLowerBandColorFromPath(group.book.id, path) }.getOrDefault(false)
            }
            if (inserted) {
                lowerArtworkColorCacheTick.intValue += 1
            }
        }
    }
    val lowerColorTick = lowerArtworkColorCacheTick.intValue
    val heroTheme = remember(group.book.id, bookCoverThumb, lowerColorTick, palette.primary, isDark) {
        resolveTodayCardHeroTheme(
            book = group.book,
            coverThumb = bookCoverThumb,
            palette = palette,
            isDarkAppTheme = isDark,
        )
    }
    var cardRect by remember(group.key) { mutableStateOf<Rect?>(null) }
    val soleItem = if (group.items.size == 1) group.items.first() else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = if (isHiddenForZoom) {
                    0f
                } else if (soleItem != null) {
                    slotAlphaProvider(soleItem.key)
                } else {
                    1f
                }
            }
            .onGloballyPositioned { coords ->
                if (coords.isAttached) cardRect = coords.boundsInRoot()
            }
            .then(
                if (!isDark) {
                    Modifier.drawBehind {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = 12.dp.toPx(),
                            tint = Color(0xFF0F1423),
                            alpha = 0.09f,
                            cornerRadiusPx = TODAY_CARD_CORNER_DP.dp.toPx(),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(cardShape)
            .glassPressable(
                onClick = { onOpenBookZoom(group, cardRect, heroTheme) },
                shape = cardShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = heroTheme.isDarkHero,
                onLongPressStart = if (soleItem != null) {
                    { onLongPressItem(soleItem, cardRect) }
                } else {
                    null
                },
                longPressDelayMs = 360L,
            ),
    ) {
        StatsTodayNovelHeroArtworkAndGradient(
            bookTitle = group.bookTitle,
            coverBitmap = bookCoverThumb,
            heroTheme = heroTheme,
            blurSpec = AppleProgressiveBlurSpec.BentoCard,
            modifier = Modifier.fillMaxSize(),
        )
        StatsTodayNovelHeroCollapsedCaption(
            group = group,
            colorSemantics = colorSemantics,
            palette = palette,
            isDark = isDark,
            heroTheme = heroTheme,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
internal fun StatsGroupedTextAnnotationRow(
    item: StatsAnnotationWallItem,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    noteCalloutBg: Color,
    isHeroProxy: Boolean = false,
) {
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
    val displayExcerpt = item.excerptText.ifBlank {
        val pct = com.squartor.reader.model.formatReadingProgressPercent(item.progress)
        "${item.chapterTitle} · $pct%"
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(if (isHeroProxy) 12.dp else 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = displayExcerpt,
                color = primaryText.copy(alpha = if (isDark) 0.94f else 0.92f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (!item.noteText.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(noteCalloutBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = secondaryText.copy(alpha = 0.72f),
                    modifier = Modifier
                        .padding(top = 1.5.dp)
                        .size(11.dp),
                )
                Text(
                    text = item.noteText,
                    color = if (isDark) Color(0xFFE4E7EE) else Color(0xFF2D313F),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Text(
                text = kindBadgeText,
                color = secondaryText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Text(
                text = "· ${item.chapterTitle}",
                color = subtleText,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }
    }
}

/**
 * Apple App Store "Today" Editorial Hero Manga Card (1:1 unified with novel Hero cards):
 * - Renders the manga's book cover full-bleed with ReadingNow-style Prism-Cloud atmospheric melt
 *   so outer Bento cards stay clean, vibrant, and visually unified across novels and manga.
 * - Tapping launches `StatsAnnotationBookZoomModal` (top = same one-shot manga cover Hero banner;
 *   bottom = pure `#FFFFFF` / `#16171D` 2-column gallery of all bookmarked real manga pages).
 */
@Composable
internal fun StatsMangaBookGroupMasonryCard(
    group: StatsAnnotationBookGroup,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    @Suppress("UNUSED_PARAMETER") primaryText: Color,
    @Suppress("UNUSED_PARAMETER") secondaryText: Color,
    @Suppress("UNUSED_PARAMETER") subtleText: Color,
    isHiddenForZoom: Boolean,
    @Suppress("UNUSED_PARAMETER") activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float,
    onOpenBookZoom: (StatsAnnotationBookGroup, Rect?, ImageBitmap?, TodayHeroCardTheme) -> Unit,
    @Suppress("UNUSED_PARAMETER") onClickPage: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    onLongPressPage: (StatsAnnotationWallItem, Rect?) -> Unit,
) {
    val cardShape = remember { AppleContinuousRoundedCornerShape(TODAY_CARD_CORNER_DP.dp) }
    val leadItem = group.items.first()
    val leadPageNum = resolveMangaBookmarkDisplayPageNumber(leadItem)
    val soleItem = if (group.items.size == 1) leadItem else null
    var cardRect by remember(group.key) { mutableStateOf<Rect?>(null) }
    LaunchedEffect(group.book.id, group.book.coverPath) {
        val path = group.book.coverPath
        if (!path.isNullOrBlank()) {
            val inserted = withContext(Dispatchers.IO) {
                runCatching { warmCoverLowerBandColorFromPath(group.book.id, path) }.getOrDefault(false)
            }
            if (inserted) {
                lowerArtworkColorCacheTick.intValue += 1
            }
        }
    }
    val lowerColorTick = lowerArtworkColorCacheTick.intValue
    val heroTheme = remember(group.book.id, bookCoverThumb, lowerColorTick, palette.primary, isDark) {
        resolveTodayCardHeroTheme(
            book = group.book,
            coverThumb = bookCoverThumb,
            palette = palette,
            isDarkAppTheme = isDark,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = if (isHiddenForZoom) {
                    0f
                } else if (soleItem != null) {
                    slotAlphaProvider(soleItem.key)
                } else {
                    1f
                }
            }
            .onGloballyPositioned { coords ->
                if (coords.isAttached) cardRect = coords.boundsInRoot()
            }
            .then(
                if (!isDark) {
                    Modifier.drawBehind {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = 12.dp.toPx(),
                            tint = Color(0xFF0F1423),
                            alpha = 0.09f,
                            cornerRadiusPx = TODAY_CARD_CORNER_DP.dp.toPx(),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(cardShape)
            .glassPressable(
                onClick = { onOpenBookZoom(group, cardRect, bookCoverThumb, heroTheme) },
                shape = cardShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = heroTheme.isDarkHero,
                onLongPressStart = if (soleItem != null) {
                    { onLongPressPage(soleItem, cardRect) }
                } else {
                    null
                },
                longPressDelayMs = 360L,
            ),
    ) {
        StatsTodayNovelHeroArtworkAndGradient(
            bookTitle = group.bookTitle,
            coverBitmap = bookCoverThumb,
            heroTheme = heroTheme,
            blurSpec = AppleProgressiveBlurSpec.BentoCard,
            mangaPlaceholderPageNumber = leadPageNum,
            modifier = Modifier.fillMaxSize(),
        )
        StatsTodayMangaHeroCollapsedCaption(
            group = group,
            nowMillis = nowMillis,
            palette = palette,
            isDark = isDark,
            heroTheme = heroTheme,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
internal fun StatsMangaRealPageImage(
    pageThumb: ImageBitmap?,
    bookTitle: String,
    pageNumber: Int,
    secondaryText: Color,
) {
    if (pageThumb != null) {
        Image(
            bitmap = pageThumb,
            contentDescription = "$bookTitle 第 $pageNumber 页",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Text(
            text = "P.${String.format(Locale.US, "%02d", pageNumber)}",
            color = secondaryText.copy(alpha = 0.72f),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
    }
}

@Composable
internal fun StatsMangaHeroProxyTile(
    item: StatsAnnotationWallItem,
    preloadedPageThumb: ImageBitmap?,
    isDark: Boolean,
    secondaryText: Color,
) {
    val pageNum = resolveMangaBookmarkDisplayPageNumber(item)
    val pagePlaceholderBg = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFE9EBF0)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(pagePlaceholderBg),
    ) {
        StatsMangaRealPageImage(
            pageThumb = preloadedPageThumb,
            bookTitle = item.bookTitle,
            pageNumber = pageNum,
            secondaryText = secondaryText,
        )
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
