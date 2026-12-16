package com.squartor.reader.ui.reader

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun <T> ReaderInlineSegmentedRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    insideGroupedCard: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = glass.solidCard
    val trackBg = glass.solidTrack
    val selectedFill = glass.solidActiveThumb
    val shape = RoundedCornerShape(18.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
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
            .padding(start = 14.dp, end = 8.dp),
    ) {
        Text(
            text = title,
            color = glass.text.copy(alpha = 0.90f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(trackBg)
                .padding(2.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = selected == value
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(28.dp)
                        .then(
                            if (isSelected && !glass.dark) {
                                Modifier.shadow(
                                    elevation = 1.dp,
                                    shape = CircleShape,
                                    ambientColor = Color.Black.copy(alpha = 0.08f),
                                    spotColor = Color.Black.copy(alpha = 0.12f),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(if (isSelected) selectedFill else Color.Transparent)
                        .glassPressable(
                            onClick = { onSelect(value) },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = enabled,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = "$title：$label",
                        )
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) accentTint else glass.text.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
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
    val shape = RoundedCornerShape(22.dp)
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
            .padding(horizontal = 14.dp, vertical = 8.dp),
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
            Text(
                text = subtitle,
                color = glass.muted,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
            isDarkOverride = glass.dark,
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

    val beadFill = glass.solidOrb
    // During live drag preview, hide flanking -/+ stepper buttons cleanly and leave zero backdrop box
    // behind the slider so the reading text underneath stays 100% crisp and unobstructed.
    val stepperAlpha by animateFloatAsState(
        targetValue = if (isActivelyDragging) 0f else 1f,
        animationSpec = tween(durationMillis = if (isActivelyDragging) 90 else 150, easing = FastOutSlowInEasing),
        label = "readerSliderStepperAlpha",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
                .graphicsLayer { alpha = stepperAlpha },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = glass.text.copy(alpha = 0.90f),
                fontSize = 12.5.sp,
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
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .zIndex(if (isActivelyDragging) 0f else 1f)
                    .graphicsLayer { alpha = stepperAlpha },
            ) {
                ReaderStepperGlassBead(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "减少$label",
                    beadFill = beadFill,
                    iconTint = glass.text.copy(alpha = 0.78f),
                    isDark = glass.dark,
                    enabled = enabled && !isActivelyDragging,
                    onTap = {
                        repeatHitEndpoint = false
                        stepDelta(-1, isRepeat = false)
                    },
                    onRepeatStart = { repeatHitEndpoint = false },
                    onRepeatStep = { stepDelta(-1, isRepeat = true) },
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .zIndex(if (isActivelyDragging) 1f else 0f),
            ) {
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
                        .layout { measurable, constraints ->
                            // Reclaim 6.dp per side from Ios27PrecisionSlider's internal thumb padding so
                            // the effective track widens by +36.dp while keeping 5.dp clearance from the beads.
                            val extraSidePx = 6.dp.roundToPx()
                            val extraTotalPx = extraSidePx * 2
                            val expandedMinW = if (constraints.hasBoundedWidth) {
                                (constraints.minWidth + extraTotalPx).coerceAtLeast(0)
                            } else {
                                constraints.minWidth
                            }
                            val expandedMaxW = if (constraints.hasBoundedWidth) {
                                (constraints.maxWidth + extraTotalPx).coerceAtLeast(expandedMinW)
                            } else {
                                constraints.maxWidth
                            }
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = expandedMinW, maxWidth = expandedMaxW),
                            )
                            val reportedW = if (constraints.hasBoundedWidth) {
                                constraints.maxWidth
                            } else {
                                (placeable.width - extraTotalPx).coerceAtLeast(0)
                            }
                            layout(reportedW, placeable.height) {
                                placeable.placeRelative(x = -extraSidePx, y = 0)
                            }
                        },
                )
            }

            Box(
                modifier = Modifier
                    .zIndex(if (isActivelyDragging) 0f else 1f)
                    .graphicsLayer { alpha = stepperAlpha },
            ) {
                ReaderStepperGlassBead(
                    icon = Icons.Rounded.Add,
                    contentDescription = "增加$label",
                    beadFill = beadFill,
                    iconTint = glass.text.copy(alpha = 0.78f),
                    isDark = glass.dark,
                    enabled = enabled && !isActivelyDragging,
                    onTap = {
                        repeatHitEndpoint = false
                        stepDelta(1, isRepeat = false)
                    },
                    onRepeatStart = { repeatHitEndpoint = false },
                    onRepeatStep = { stepDelta(1, isRepeat = true) },
                )
            }
        }
    }
}

/**
 * Compact 30.dp visual glass bead inside a 34×38.dp hit container with crisp bookmark-style
 * `1.0f -> 1.20f -> 1.0f` spring pop bounce on tap (`dampingRatio = 0.52f, stiffness = 520f`)
 * and 400ms accelerating long-press repeat (`90ms -> 45ms`).
 */

@Composable
private fun ReaderStepperGlassBead(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    beadFill: Color,
    iconTint: Color,
    isDark: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    onPressChanged: (Boolean) -> Unit = {},
    onRepeatStart: () -> Unit,
    onRepeatStep: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val powerSave = LocalPowerSaveMode.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnPressChanged by rememberUpdatedState(onPressChanged)
    val latestOnRepeatStart by rememberUpdatedState(onRepeatStart)
    val latestOnRepeatStep by rememberUpdatedState(onRepeatStep)

    var isPressed by remember { mutableStateOf(false) }
    var popPulseSeq by remember { mutableIntStateOf(0) }
    var popActive by remember { mutableStateOf(false) }
    val haloAlpha = remember { Animatable(0f) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            isPressed = false
            popActive = false
            latestOnPressChanged(false)
            haloAlpha.snapTo(0f)
        }
    }

    LaunchedEffect(popPulseSeq, powerSave) {
        if (popPulseSeq > 0 && !powerSave) {
            popActive = true
            delay(110L)
            popActive = false
        } else {
            popActive = false
        }
    }

    val targetBeadScale = when {
        popActive -> 1.20f
        isPressed -> 0.92f
        else -> 1f
    }
    val beadScale by animateFloatAsState(
        targetValue = targetBeadScale,
        animationSpec = if (isPressed && !popActive) {
            tween(durationMillis = 55)
        } else {
            spring(dampingRatio = 0.52f, stiffness = 520f)
        },
        label = "readerStepperPopBounce",
    )
    val haloColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 34.dp, height = 38.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
                onClick(label = contentDescription) {
                    if (!latestEnabled) return@onClick false
                    popPulseSeq++
                    latestOnTap()
                    true
                }
            }
            .pointerInput(enabled, touchSlop, powerSave) {
                if (!enabled) return@pointerInput
                val cancelSlop = maxOf(touchSlop * 1.15f, 12.dp.toPx())
                var repeatJob: Job? = null
                var haloJob: Job? = null

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (!latestEnabled) return@awaitEachGesture
                    val startPos = down.position
                    var pointerId = down.id
                    var committed = false
                    var cancelled = false
                    var didLongPressRepeat = false

                    isPressed = true
                    latestOnPressChanged(true)
                    haloJob?.cancel()
                    haloJob = scope.launch {
                        if (powerSave) {
                            haloAlpha.snapTo(1f)
                        } else {
                            haloAlpha.animateTo(1f, tween(durationMillis = 40))
                        }
                    }

                    repeatJob?.cancel()
                    repeatJob = scope.launch {
                        delay(400L)
                        if (!isActive || !latestEnabled) return@launch
                        didLongPressRepeat = true
                        latestOnRepeatStart()
                        var stepIdx = 0
                        while (isActive && latestEnabled) {
                            latestOnRepeatStep()
                            val frac = (stepIdx / 8f).coerceIn(0f, 1f)
                            val waitMs = (90f - 45f * frac).roundToInt().toLong().coerceAtLeast(45L)
                            stepIdx++
                            delay(waitMs)
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            pointerId = change.id
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                committed = true
                                break
                            }
                            if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > cancelSlop) {
                                cancelled = true
                                break
                            }
                        }
                    } finally {
                        repeatJob?.cancel()
                        repeatJob = null
                        isPressed = false
                        latestOnPressChanged(false)
                        haloJob?.cancel()
                        haloJob = scope.launch {
                            if (powerSave) {
                                haloAlpha.snapTo(0f)
                            } else {
                                haloAlpha.animateTo(0f, tween(durationMillis = 160))
                            }
                        }
                    }

                    if (committed && !cancelled && latestEnabled) {
                        popPulseSeq++
                        if (!didLongPressRepeat) {
                            latestOnTap()
                        }
                    }
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .graphicsLayer {
                    scaleX = beadScale
                    scaleY = beadScale
                }
                .clip(CircleShape)
                .background(beadFill, CircleShape)
                .drawBehind {
                    val ha = haloAlpha.value
                    if (ha > 0.005f) {
                        drawCircle(color = haloColor.copy(alpha = haloColor.alpha * ha))
                    }
                },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
        }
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
        accentColor = if (glass.dark) lerpColor(palette.primary, Color.White, 0.16f) else palette.accentText,
        step = step,
        hapticOnStep = true,
        continuousWhileDragging = continuousWhileDragging,
        onDragStart = onDragStart,
        isDarkOverride = glass.dark,
        pulseToken = pulseToken,
        endpointBounceToken = endpointBounceToken,
        endpointBounceDirection = endpointBounceDirection,
        modifier = modifier,
    )
}
