package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LiquidGlassStepper
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Canonical iOS 26 inline picker row inside Reader Settings grouped cards:
 * displays `title` on the left and `selectedLabel ↕` on the right (zero nested track/pill boxes),
 * morphing cleanly into an anchored [VitroGlassPopoverMenu] matching `SettingsPickerRow`.
 */
@Composable
internal fun <T> ReaderInlinePickerRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    palette: AppPalette,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    insideGroupedCard: Boolean = false,
    optionSwatches: Map<T, Color> = emptyMap(),
    deferSelectUntilClosed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var isMenuPresenting by remember { mutableStateOf(false) }
    var pendingSelection by remember { mutableStateOf<T?>(null) }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selected)
    val displayedSelected = pendingSelection ?: selected
    val selectedLabel = options.firstOrNull { it.first == displayedSelected }?.second.orEmpty()
    val selectedSwatch = optionSwatches[displayedSelected] ?: Color.Unspecified
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    val anchorCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var anchorVisibility by remember { mutableFloatStateOf(1f) }
    val resolvedBackdrop = LocalVitroBackdrop.current
    val popoverPalette = remember(palette, glass.dark) {
        if (glass.dark != palette.isLight) {
            palette
        } else {
            buildPaletteFromSeed(
                seed = palette.primary,
                isLight = !glass.dark,
                label = palette.label,
                id = palette.id,
            )
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) expanded = false
    }

    LaunchedEffect(pendingSelection, expanded, isMenuPresenting) {
        val pending = pendingSelection ?: return@LaunchedEffect
        if (expanded || isMenuPresenting) return@LaunchedEffect
        // Wait two frames after popover removal so the Window SurfaceFlinger buffer has
        // presented the clean, popover-free frame before full-window PixelCopy captures it.
        withFrameNanos { }
        withFrameNanos { }
        pendingSelection = null
        if (pending != latestSelected) {
            latestOnSelect(pending)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val pending = pendingSelection
            if (pending != null && pending != latestSelected) {
                pendingSelection = null
                latestOnSelect(pending)
            }
        }
    }

    val anchorPillContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            if (selectedSwatch != Color.Unspecified) {
                val rim = if (selectedSwatch.luminance() > 0.72f) {
                    Color.Black.copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.30f)
                }
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(selectedSwatch, CircleShape)
                        .border(0.6.dp, rim, CircleShape),
                )
            }
            Text(
                text = selectedLabel,
                color = glass.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = SquartorIcons.UnfoldMore,
                contentDescription = "选择$title",
                tint = glass.text.copy(alpha = 0.42f),
                modifier = Modifier.size(18.dp),
            )
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
        label = "readerPickerPressScale",
    )
    val pressTint by animateColorAsState(
        targetValue = when {
            !pressed || !enabled -> Color.Transparent
            glass.dark -> Color.White.copy(alpha = 0.06f)
            else -> Color.Black.copy(alpha = 0.04f)
        },
        animationSpec = tween(durationMillis = 120),
        label = "readerPickerPressTint",
    )
    val bg = glass.solidCard
    val shape = RoundedCornerShape(18.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .then(
                if (insideGroupedCard) {
                    Modifier
                } else {
                    Modifier
                        .clip(shape)
                        .background(bg)
                },
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                anchorCoordsHolder[0]?.takeIf { it.isAttached }?.let { liveCoords ->
                    val liveRect = liveCoords.unclippedBoundsInRoot()
                    if (liveRect != Rect.Zero) {
                        anchorBounds = liveRect
                    }
                }
                pendingSelection = null
                expanded = true
            }
            .drawBehind {
                if (pressTint.alpha > 0.001f) drawRect(pressTint)
            }
            .padding(start = 14.dp, end = 8.dp),
    ) {
        Text(
            text = title,
            color = glass.text.copy(alpha = 0.92f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        )
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    anchorCoordsHolder[0] = coords
                    anchorBounds = coords.unclippedBoundsInRoot()
                }
                .graphicsLayer {
                    alpha = anchorVisibility
                    scaleX = pressScale
                    scaleY = pressScale
                },
        ) {
            anchorPillContent()
        }
    }

    val menuItems = remember(options, displayedSelected, accentTint, optionSwatches, deferSelectUntilClosed) {
        options.map { (optValue, optLabel) ->
            VitroGlassPopoverItem(
                label = optLabel,
                selected = optValue == displayedSelected,
                leadingSwatchColor = optionSwatches[optValue] ?: Color.Unspecified,
                tint = if (optValue == displayedSelected) accentTint else Color.Unspecified,
                onClick = {
                    expanded = false
                    if (optValue != latestSelected) {
                        if (deferSelectUntilClosed) {
                            pendingSelection = optValue
                        } else {
                            latestOnSelect(optValue)
                        }
                    }
                },
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = expanded,
        anchorBoundsInRoot = anchorBounds,
        items = menuItems,
        palette = popoverPalette,
        onDismiss = { expanded = false },
        backdrop = resolvedBackdrop,
        width = 164.dp,
        anchorCornerDp = 16.dp,
        anchorContent = anchorPillContent,
        tintOverride = Color.Unspecified,
        onPresentingChanged = { isMenuPresenting = it },
        onOrbVisibilityChanged = { anchorVisibility = it },
    )
}

@Composable
internal fun ReaderMiniToggleChip(
    title: String,
    checked: Boolean,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    insideGroupedCard: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = glass.solidCard
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .height(44.dp)
            .then(
                if (insideGroupedCard) {
                    Modifier
                } else {
                    Modifier
                        .clip(shape)
                        .background(bg)
                },
            )
            .padding(start = 14.dp, end = 10.dp),
    ) {
        Text(
            text = title,
            color = glass.text.copy(alpha = 0.90f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .glassPressable(
                    onClick = { onCheckedChange(!checked) },
                    shape = RoundedCornerShape(8.dp),
                    tier = GlassPressTier.Row,
                    enabled = enabled,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    contentDescription = title,
                )
                .padding(vertical = 4.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
            isDarkOverride = glass.dark,
            surfaceBackdropColor = glass.solidCard,
        )
    }
}

@Composable
internal fun ReaderCompactSwitchPill(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean = true,
    indented: Boolean = false,
    insideGroupedCard: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    val bg = glass.solidCard
    val shape = RoundedCornerShape(18.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (indented) 10.dp else 0.dp)
            .then(
                if (insideGroupedCard) {
                    Modifier
                } else {
                    Modifier
                        .clip(shape)
                        .background(bg)
                },
            )
            .padding(horizontal = 14.dp, vertical = if (subtitle.isBlank()) 6.dp else 8.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .glassPressable(
                    onClick = { onCheckedChange(!checked) },
                    shape = RoundedCornerShape(10.dp),
                    tier = GlassPressTier.Row,
                    enabled = enabled,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    contentDescription = title,
                )
                .padding(vertical = 1.dp),
        ) {
            Text(
                text = title,
                color = glass.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = glass.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
            isDarkOverride = glass.dark,
            surfaceBackdropColor = glass.solidCard,
        )
    }
}

@Composable
internal fun ReaderSheetSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean = true,
    isActivelyDragging: Boolean = false,
    ghostOthersAlpha: Float = 1f,
    compactSliderHeight: Boolean = false,
    continuousWhileDragging: Boolean = false,
    onDragActiveChanged: ((Boolean) -> Unit)? = null,
    onDragValueChange: ((Float) -> Unit)? = null,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnDragValueChange by rememberUpdatedState(onDragValueChange)
    val latestOnDragActiveChanged by rememberUpdatedState(onDragActiveChanged)
    var dragInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(isActivelyDragging, enabled) {
        if ((!isActivelyDragging || !enabled) && dragInProgress) {
            dragInProgress = false
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (dragInProgress) {
                dragInProgress = false
                latestOnDragActiveChanged?.invoke(false)
            }
        }
    }

    var sliderPulseToken by remember { mutableIntStateOf(0) }
    var endpointBounceToken by remember { mutableIntStateOf(0) }
    var endpointBounceDirection by remember { mutableIntStateOf(0) }
    var repeatHitEndpoint by remember { mutableStateOf(false) }

    val safeStep = step.coerceAtLeast(0.0001f)
    val totalSteps = ((max - min) / safeStep).roundToInt().coerceAtLeast(1)

    fun triggerDoubleEndpointHaptic() {
        scope.launch {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            delay(65L)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun stepDelta(delta: Int, isRepeat: Boolean) {
        val currentStepIdx = ((latestValue - min) / safeStep).roundToInt().coerceIn(0, totalSteps)
        val nextStepIdx = (currentStepIdx + delta).coerceIn(0, totalSteps)
        val next = (min + nextStepIdx * safeStep).coerceIn(min, max)
        if (abs(next - latestValue) > safeStep * 0.1f) {
            repeatHitEndpoint = false
            if (isRepeat && Build.VERSION.SDK_INT >= 34) {
                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            sliderPulseToken++
            latestOnValueChange(next)
        } else {
            // Hit min or max boundary: 4.dp slider thumb rubber-band squeeze + double short haptic
            if (!isRepeat || !repeatHitEndpoint) {
                repeatHitEndpoint = true
                endpointBounceDirection = if (delta < 0) -1 else 1
                endpointBounceToken++
                triggerDoubleEndpointHaptic()
            }
        }
    }

    // During live drag preview, hide header & capsule stepper cleanly and leave zero backdrop box
    // behind the full-width slider so the reading text underneath stays 100% crisp and unobstructed.
    val stepperAlpha by animateFloatAsState(
        targetValue = if (isActivelyDragging) 0f else 1f,
        animationSpec = tween(durationMillis = if (isActivelyDragging) 90 else 150, easing = FastOutSlowInEasing),
        label = "readerSliderStepperAlpha",
    )
    val canDecrease = value > min + safeStep * 0.1f
    val canIncrease = value < max - safeStep * 0.1f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = stepperAlpha },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = label,
                    color = glass.text.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Text(
                    text = " · ",
                    color = glass.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                // tnum directional odometer numeric readout (140ms)
                AnimatedContent(
                    targetState = Pair(value, valueLabel),
                    transitionSpec = {
                        val increasing = targetState.first >= initialState.first
                        val enterOffset: (Int) -> Int = { h ->
                            if (increasing) (h * 0.65f).roundToInt() else -(h * 0.65f).roundToInt()
                        }
                        val exitOffset: (Int) -> Int = { h ->
                            if (increasing) -(h * 0.65f).roundToInt() else (h * 0.65f).roundToInt()
                        }
                        (slideInVertically(
                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                            initialOffsetY = enterOffset,
                        ) + fadeIn(animationSpec = tween(durationMillis = 110)))
                            .togetherWith(
                                slideOutVertically(
                                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                                    targetOffsetY = exitOffset,
                                ) + fadeOut(animationSpec = tween(durationMillis = 90)),
                            ) using SizeTransform(clip = true)
                    },
                    contentKey = { it.second },
                    label = "readerSliderOdometer",
                ) { (_, displayLabel) ->
                    Text(
                        text = displayLabel,
                        color = glass.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            LiquidGlassStepper(
                onDecrease = {
                    repeatHitEndpoint = false
                    stepDelta(-1, isRepeat = false)
                },
                onIncrease = {
                    repeatHitEndpoint = false
                    stepDelta(1, isRepeat = false)
                },
                palette = palette,
                enabled = enabled && !isActivelyDragging,
                canDecrease = canDecrease,
                canIncrease = canIncrease,
                isDarkOverride = glass.dark,
                compact = true,
                decreaseContentDescription = "减少$label",
                increaseContentDescription = "增加$label",
                onRepeatStart = { repeatHitEndpoint = false },
                onDecreaseRepeat = { stepDelta(-1, isRepeat = true) },
                onIncreaseRepeat = { stepDelta(1, isRepeat = true) },
            )
        }

        // Only refract the underlying book page when the sheet is actually ghosted away during a live
        // slider drag — never during stepper +/- taps or track taps while the opaque card is visible.
        val pageLensBackdrop = if (onDragActiveChanged != null && isActivelyDragging && ghostOthersAlpha < 0.45f) {
            com.squartor.reader.ui.glass.LocalReaderPageKyantBackdrop.current
        } else {
            null
        }
        ReaderLiquidGlassSlider(
            value = value.coerceIn(min, max),
            min = min,
            max = max,
            step = safeStep,
            continuousWhileDragging = continuousWhileDragging,
            onDragStart = {
                if (enabled) {
                    dragInProgress = true
                    latestOnDragActiveChanged?.invoke(true)
                }
            },
            pulseToken = sliderPulseToken,
            endpointBounceToken = endpointBounceToken,
            endpointBounceDirection = endpointBounceDirection,
            palette = palette,
            glass = glass,
            backdropOverride = pageLensBackdrop,
            compactSliderHeight = compactSliderHeight,
            onValueChange = { next ->
                val clamped = next.coerceIn(min, max)
                if (dragInProgress && latestOnDragValueChange != null) {
                    latestOnDragValueChange?.invoke(clamped)
                } else {
                    latestOnValueChange(clamped)
                }
            },
            onValueChangeFinished = {
                if (dragInProgress) {
                    dragInProgress = false
                    latestOnDragActiveChanged?.invoke(false)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "${label}滑块" },
        )
    }
}

@Composable
private fun ReaderLiquidGlassSlider(
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    continuousWhileDragging: Boolean = false,
    onDragStart: (() -> Unit)? = null,
    pulseToken: Int = 0,
    endpointBounceToken: Int = 0,
    endpointBounceDirection: Int = 0,
    palette: AppPalette,
    glass: ReaderGlassColors,
    backdropOverride: com.squartor.reader.ui.glass.GlassLayerBackdrop? = null,
    compactSliderHeight: Boolean = false,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Ios27PrecisionSlider(
        value = value.coerceIn(min, max),
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        palette = palette,
        valueRange = min..max,
        accentColor = glass.solidSelectedFill,
        step = step,
        hapticOnStep = true,
        continuousWhileDragging = continuousWhileDragging,
        onDragStart = onDragStart,
        isDarkOverride = glass.dark,
        pulseToken = pulseToken,
        endpointBounceToken = endpointBounceToken,
        endpointBounceDirection = endpointBounceDirection,
        compactTrackPadding = true,
        backdropOverride = backdropOverride,
        surfaceBackdropColor = glass.solidCard,
        sliderHeight = if (compactSliderHeight) 38.dp else 52.dp,
        modifier = modifier,
    )
}
