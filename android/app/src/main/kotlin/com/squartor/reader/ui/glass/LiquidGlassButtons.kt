package com.squartor.reader.ui.glass

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.min
import android.os.Build
import android.view.Choreographer
import com.squartor.reader.PrebakedOuterShadow
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 1:1 复刻图 6、图 7 的 iOS 液态玻璃可拖拽跟手圆形按钮（用于右上角日夜切换按钮）
 */
@Composable
fun LiquidGlassDraggableCircleButton(
    palette: AppPalette,
    size: Dp,
    backdropBook: BookEntry? = null,
    revealProgress: Float = 1f,
    onClickWithCenterInRoot: (Offset) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    pressScaleTarget: Float = 1.13f,
    showFingerHighlight: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isLight = palette.isLight
    val vitroBackdrop = backdrop
    val readingStyle = LocalReadingStyle.current
    val currentOnClick by rememberUpdatedState(onClickWithCenterInRoot)

    var baseCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    val offsetX = remember { SimpleSpring(0f) }
    val offsetY = remember { SimpleSpring(0f) }
    val lift = remember { SimpleSpring(0f) }
    var isPressed by remember { mutableStateOf(false) }
    var rawFingerPos by remember { mutableStateOf(Offset.Unspecified) }
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) pressScaleTarget else 1f,
        animationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = 950f,
        ),
        label = "themeOrbPressScale",
    )

    val choreographer = remember { Choreographer.getInstance() }
    var loopRunning by remember { mutableStateOf(false) }
    var lastNanos by remember { mutableStateOf(0L) }

    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (lastNanos == 0L) 0.008f else ((frameTimeNanos - lastNanos) / 1_000_000_000.0).toFloat()
                lastNanos = frameTimeNanos
                offsetX.step(dt)
                offsetY.step(dt)
                lift.step(dt)
                if (offsetX.isActive || offsetY.isActive || lift.isActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopRunning = false
                    lastNanos = 0L
                }
            }
        }
    }

    fun ensureSpringLoop() {
        if (!loopRunning) {
            loopRunning = true
            lastNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    DisposableEffect(frameCallback) {
        onDispose {
            loopRunning = false
            choreographer.removeFrameCallback(frameCallback)
        }
    }

    val maxPullPx = with(density) { 46.dp.toPx() }
    val cancelThresholdPx = with(density) { 80.dp.toPx() }
    val baseSizePx = with(density) { size.toPx().coerceAtLeast(1f) }
    val lightOrbRimBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.62f),
            0.38f to Color.Black.copy(alpha = 0.045f),
            1.0f to Color.Black.copy(alpha = 0.075f),
        )
    }

    val clampedReveal = revealProgress.coerceIn(0f, 1f)
    val powerSave = LocalPowerSaveMode.current
    val effectiveVitroBackdrop = if (powerSave) null else vitroBackdrop
    val dragInteractionSource = remember { MutableInteractionSource() }
    val pointerInOrbProvider = remember(baseSizePx) {
        {
            val p = rawFingerPos
            if (p == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                val scaledPx = baseSizePx * pressScaleState.value
                val insetShift = (baseSizePx - scaledPx) * 0.5f
                Offset(
                    x = p.x - offsetX.value - insetShift,
                    y = p.y - offsetY.value - insetShift,
                )
            }
        }
    }

    val vitroModifier = if (effectiveVitroBackdrop != null || powerSave) {
        Modifier.ios27GlassSurface(
            shape = CircleShape,
            palette = palette,
            style = readingStyle,
            variant = Ios27GlassVariant.Chrome,
            backdrop = effectiveVitroBackdrop,
            // Keep MotionStretch off while dragging layout .offset/.layout bounds so ThemeOrb
            // enlarges like a smooth droplet and fuses cleanly with zero +/-14% jelly twitch.
            isInteractive = false,
            state = null,
            interactionSource = dragInteractionSource,
            showContrastBorder = powerSave,
            showFingerHighlight = showFingerHighlight && !powerSave,
            fingerPressedOverride = isPressed,
            externalFingerControlled = true,
            fingerPointerProvider = pointerInOrbProvider,
        )
    } else {
        Modifier
            .liquidGlassCard(
                palette = palette,
                cornerRadius = 999.dp,
                backdropBook = backdropBook,
                tintAlphaOverride = if (isLight) {
                    (0.80f - 0.16f * lift.value).coerceIn(0.60f, 0.84f)
                } else {
                    (0.48f - 0.14f * lift.value).coerceIn(0.28f, 0.54f)
                },
                refractionDp = 14.dp,
                bevelDp = 10.dp,
                dispersion = 3.5f * lift.value,
                originOverride = Offset(
                    x = baseCenterInRoot.x - baseSizePx * 0.5f + offsetX.value -
                        (baseSizePx * (pressScaleState.value - 1f)) * 0.5f,
                    y = baseCenterInRoot.y - baseSizePx * 0.5f + offsetY.value -
                        (baseSizePx * (pressScaleState.value - 1f)) * 0.5f,
                ),
                dragOffsetPx = Offset.Zero,
                glowStrength = 0.06f * lift.value,
            )
            .clip(CircleShape)
            .then(
                if (showFingerHighlight) {
                    Modifier.vitroFingerSpotlight(
                        shape = CircleShape,
                        accentColor = palette.primary,
                        isDarkSurface = !isLight,
                        enabled = true,
                        pressedOverride = isPressed,
                        externalPointer = true,
                        pointerProvider = pointerInOrbProvider,
                    )
                } else {
                    Modifier
                },
            )
    }

    // Outer container keeps fixed layout footprint while inner glass node expands smoothly via .layout
    // centered on the orb and translates via .offset for clean glassEffectContainer fusion.
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                baseCenterInRoot = Offset(
                    x = pos.x + coords.size.width * 0.5f,
                    y = pos.y + coords.size.height * 0.5f,
                )
            }
            .pointerInput(dragInteractionSource, maxPullPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val pressInteraction = PressInteraction.Press(startPos)
                    dragInteractionSource.tryEmit(pressInteraction)
                    var pointerId = down.id
                    var lastRawDx = 0f
                    var lastRawDy = 0f
                    var committed = false

                    rawFingerPos = startPos
                    isPressed = true

                    try {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lift.springTo(1f, durationMs = 190, bounce = 0.12)
                        ensureSpringLoop()

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                committed = change != null
                                break
                            }
                            pointerId = change.id
                            rawFingerPos = change.position
                            lastRawDx = change.position.x - startPos.x
                            lastRawDy = change.position.y - startPos.y

                            val pulledX = rubberBand2D(lastRawDx, maxPullPx)
                            val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                            offsetX.springTo(pulledX, durationMs = 60, bounce = 0.0)
                            offsetY.springTo(pulledY, durationMs = 60, bounce = 0.0)
                            ensureSpringLoop()
                            change.consume()
                        }
                    } finally {
                        isPressed = false
                        dragInteractionSource.tryEmit(
                            if (committed) PressInteraction.Release(pressInteraction)
                            else PressInteraction.Cancel(pressInteraction),
                        )
                    }

                    val releaseCenter = Offset(
                        x = baseCenterInRoot.x + offsetX.value,
                        y = baseCenterInRoot.y + offsetY.value,
                    )
                    val rawDist = hypot(lastRawDx, lastRawDy)

                    offsetX.springTo(0f, durationMs = 360, bounce = 0.30)
                    offsetY.springTo(0f, durationMs = 360, bounce = 0.30)
                    lift.springTo(0f, durationMs = 300, bounce = 0.10)
                    ensureSpringLoop()

                    if (committed && rawDist < cancelThresholdPx) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnClick(releaseCenter)
                    }
                }
            }
            .graphicsLayer {
                alpha = clampedReveal
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset {
                    IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt())
                }
                .layout { measurable, _ ->
                    val basePx = size.roundToPx().coerceAtLeast(1)
                    val scaledPx = (basePx * pressScaleState.value).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(scaledPx, scaledPx))
                    layout(basePx, basePx) {
                        val inset = ((basePx - scaledPx) * 0.5f).roundToInt()
                        placeable.placeRelative(inset, inset)
                    }
                }
                .drawBehind {
                    if (powerSave || clampedReveal <= 0.01f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        return@drawBehind
                    }
                    val w = this.size.width
                    val h = this.size.height
                    if (w <= 1f || h <= 1f) return@drawBehind
                    val r = min(w, h) * 0.5f
                    val liftT = lift.value.coerceIn(0f, 1f)
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = 0f,
                        top = 0f,
                        width = w,
                        height = h,
                        spreadPx = 12.dp.toPx() + 5.dp.toPx() * liftT,
                        tint = Color.Black,
                        alpha = if (isLight) (0.20f + 0.15f * liftT) else (0.56f + 0.32f * liftT),
                        cornerRadiusPx = r,
                    )
                }
                .then(if (clampedReveal > 0.01f) vitroModifier else Modifier)
                .drawWithContent {
                    drawContent()
                    if (isLight && !powerSave && clampedReveal > 0.01f && effectiveVitroBackdrop != null) {
                        val strokePx = 0.6.dp.toPx()
                        val r = (this.size.minDimension - strokePx) * 0.5f
                        if (r > 1f) {
                            drawCircle(
                                brush = lightOrbRimBrush,
                                radius = r,
                                style = Stroke(width = strokePx),
                            )
                        }
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val revealScale = 0.55f + 0.45f * clampedReveal
                        val dx = offsetX.value
                        val dy = offsetY.value
                        val pullFraction = (hypot(dx, dy) / maxPullPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val stretchX = 1f + abs(dx) / maxPullPx.coerceAtLeast(1f) * 0.08f - abs(dy) / maxPullPx.coerceAtLeast(1f) * 0.03f
                        val stretchY = 1f + abs(dy) / maxPullPx.coerceAtLeast(1f) * 0.08f - abs(dx) / maxPullPx.coerceAtLeast(1f) * 0.03f
                        val baseS = pressScaleState.value * revealScale * (1f + pullFraction * 0.03f)
                        scaleX = baseS * stretchX
                        scaleY = baseS * stretchY
                    },
                content = content,
            )
        }
    }
}

/**
 * Unified app-wide top status-bar atmospheric fade scrim (Light & Dark calibrated).
 * Delegates directly to [StatusBarEdgeVeil] in `ScrollChrome.kt` so all call sites share one curve.
 */
@Composable
fun Ios27UnifiedTopStatusScrim(
    topInset: Dp,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    extraFadeDp: Dp = 10.dp,
) {
    StatusBarEdgeVeil(
        topInset = topInset,
        palette = palette,
        modifier = modifier,
        alpha = alpha,
        extraFadeDp = extraFadeDp,
    )
}

/**
 * Controls inside Liquid Glass panels (iOS 27 luminous specular control, never glass-on-glass):
 * tactile spring press scale, crisp light/dark frosted contrast, and animated active accent state.
 * Set `bare = true` when placed inside an `Ios27EmbeddedActionCapsule` group pill.
 */
@Composable
fun Ios27EmbeddedIconButton(
    icon: ImageVector,
    contentDescription: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    tint: Color = palette.text,
    active: Boolean = false,
    activeAccentColor: Color = palette.accentText,
    animateIconChange: Boolean = false,
    bare: Boolean = false,
) {
    val isLight = palette.isLight
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f),
        label = "embeddedIconScale",
    )
    val targetBg = when {
        active -> activeAccentColor.copy(
            alpha = if (isLight) {
                if (pressed) 0.24f else 0.16f
            } else {
                if (pressed) 0.34f else 0.26f
            },
        )
        bare -> if (pressed) {
            if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        }
        isLight -> Color.White.copy(alpha = if (pressed) 0.96f else 0.84f)
        else -> Color.White.copy(alpha = if (pressed) 0.24f else 0.14f)
    }
    val fillColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 120),
        label = "embeddedIconBg",
    )
    val borderBrush = remember(isLight, active, activeAccentColor, bare) {
        when {
            active -> Brush.verticalGradient(
                listOf(
                    activeAccentColor.copy(alpha = 0.55f),
                    activeAccentColor.copy(alpha = 0.26f),
                ),
            )
            bare -> null
            isLight -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color.Black.copy(alpha = 0.09f),
                ),
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.07f),
                ),
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (!bare && isLight) {
                    Modifier.drawBehind {
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.065f),
                            radius = size.toPx() * 0.50f,
                            center = Offset(this.size.width * 0.5f, this.size.height * 0.5f + 1.5.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(fillColor)
            .then(
                if (borderBrush != null) {
                    Modifier.border(width = 0.6.dp, brush = borderBrush, shape = CircleShape)
                } else {
                    Modifier
                },
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        if (animateIconChange) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(tween(170)) + scaleIn(initialScale = 0.56f, animationSpec = spring(dampingRatio = 0.64f, stiffness = 460f))) togetherWith
                        (fadeOut(tween(110)) + scaleOut(targetScale = 0.56f, animationSpec = tween(110)))
                },
                label = "embeddedIconMorph",
            ) { targetIcon ->
                Icon(
                    imageVector = targetIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * iOS 26/27 Liquid Glass 开关（由 Kyant0/AndroidLiquidGlass Backdrop 驱动）：
 * - 椭圆胶囊玻璃滑块（静止 30x26dp 莹润白玻璃 -> 按压/拖拽 38x30dp 清澈光学折射水滴）；
 * - Android 13+ 通过 `rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)` + `drawBackdrop`
 *   实时折射底层页面内容、书页文字与彩色胶囊轨道，并带有真实色散、内阴影与菲涅尔高光；
 * - 低版本/省电/测试环境自动平滑降级为轻量 Canvas 绘制。
 */
@Composable
fun Ios27GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDarkOverride: Boolean? = null,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val parentKyantBackdrop = LocalKyantBackdrop.current
    val isLight = isDarkOverride?.let { !it } ?: palette.isLight
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useKyantGlass = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders &&
        !isRobolectric &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    var isPressed by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val targetProgress = dragFraction ?: if (checked) 1f else 0f
    val thumbProgressState = animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
        label = "ios27ToggleProgress",
    )
    val stretchFactorState = animateFloatAsState(
        targetValue = if (isPressed || dragFraction != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "ios27ToggleStretch",
    )

    val effectiveOn = (dragFraction?.let { it >= 0.5f } ?: checked)
    val trackColorState = animateColorAsState(
        targetValue = when {
            effectiveOn -> palette.primary.copy(alpha = if (enabled) 0.90f else 0.42f)
            isLight -> Color(0xFF787880).copy(alpha = if (enabled) 0.22f else 0.11f)
            else -> Color(0xFF787880).copy(alpha = if (enabled) 0.38f else 0.18f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "ios27ToggleTrackColor",
    )

    val outerWidth = 58.dp
    val outerHeight = 38.dp
    val padX = 3.dp
    val padY = 4.dp
    val restThumbW = 30.dp
    val activeThumbW = 48.dp
    val restThumbH = 26.dp
    val activeThumbH = 40.dp

    val outerWidthPx = with(density) { outerWidth.toPx() }
    val padXPx = with(density) { padX.toPx() }
    val innerInsetPx = with(density) { 2.dp.toPx() }
    val restThumbWPx = with(density) { restThumbW.toPx() }
    val activeThumbWPx = with(density) { activeThumbW.toPx() }
    val thumbHeightPx = with(density) { activeThumbH.toPx() }
    val thumbStrokeWidthPx = with(density) { 0.9.dp.toPx() }
    val thumbRimStroke = remember(density) { Stroke(width = thumbStrokeWidthPx) }
    val trackRimStroke = remember(density) { Stroke(width = with(density) { 0.6.dp.toPx() }) }
    val thumbHighlightBrush = remember(thumbHeightPx) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.95f),
            0.55f to Color.White.copy(alpha = 0.22f),
            1.0f to Color(0xFF0E1117).copy(alpha = 0.06f),
            startY = 0f,
            endY = thumbHeightPx,
        )
    }
    val trackRimColor = if (effectiveOn) {
        Color.White.copy(alpha = if (isLight) 0.30f else 0.24f)
    } else {
        palette.text.copy(alpha = if (isLight) 0.08f else 0.14f)
    }

    val trackBackdrop = rememberLayerBackdrop {
        drawContent()
    }

    Box(
        modifier = modifier
            .size(width = outerWidth, height = outerHeight)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val trackPx = size.width.toFloat().coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    var pointerId = down.id
                    var dragging = false
                    var aborted = false
                    isPressed = true

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                aborted = change == null || change.isConsumed
                                break
                            }
                            pointerId = change.id
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging) {
                                if (abs(dx) > viewConfiguration.touchSlop * 0.55f && abs(dx) >= abs(dy)) {
                                    dragging = true
                                } else if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx) * 1.2f) {
                                    aborted = true
                                    break
                                }
                            }
                            if (dragging) {
                                change.consume()
                                val base = if (currentChecked) 1f else 0f
                                dragFraction = (base + dx / (trackPx * 0.55f)).coerceIn(0f, 1f)
                            }
                        }
                    } finally {
                        val finalDrag = dragFraction
                        dragFraction = null
                        isPressed = false

                        if (!aborted) {
                            val nextChecked = if (dragging && finalDrag != null) {
                                finalDrag >= 0.5f
                            } else {
                                !currentChecked
                            }
                            if (nextChecked != currentChecked) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnCheckedChange(nextChecked)
                            }
                        }
                    }
                }
            },
    ) {
        // 静止态滑块被 96% 纯白前景覆盖，此时零 FBO 零 AGSL 直接由 Canvas 绘制等价白丸+软阴影+高光；
        // 手指按下/拖拽/弹性形变期间即时激活完整 Kyant0 layerBackdrop + blur/vibrancy/lens 色散水滴。
        val isLensActive by remember {
            androidx.compose.runtime.derivedStateOf {
                isPressed || dragFraction != null || stretchFactorState.value > 0.008f
            }
        }
        val activeKyantGlass = useKyantGlass && isLensActive

        // Layer 0: 轨道背景（仅交互期挂入 trackBackdrop 供上层液态玻璃水滴实时采样折射）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (activeKyantGlass) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .drawBehind {
                    val targetTrackW = (outerWidth - padX * 2).toPx()
                    val targetTrackH = (outerHeight - padY * 2).toPx()
                    val trackW = targetTrackW.coerceAtMost((size.width - 2.dp.toPx()).coerceAtLeast(1f))
                    val trackH = targetTrackH.coerceAtMost((size.height - 2.dp.toPx()).coerceAtLeast(1f))
                    val trackLeft = ((size.width - trackW) * 0.5f).coerceAtLeast(0f)
                    val trackTop = ((size.height - trackH) * 0.5f).coerceAtLeast(0f)
                    val trackCorner = CornerRadius(trackH * 0.5f, trackH * 0.5f)

                    drawRoundRect(
                        color = trackColorState.value,
                        topLeft = Offset(trackLeft, trackTop),
                        size = Size(trackW, trackH),
                        cornerRadius = trackCorner,
                    )
                    drawRoundRect(
                        color = trackRimColor,
                        topLeft = Offset(trackLeft, trackTop),
                        size = Size(trackW, trackH),
                        cornerRadius = trackCorner,
                        style = trackRimStroke,
                    )

                    if (!activeKyantGlass) {
                        val stretch = stretchFactorState.value.coerceIn(0f, 1f)
                        val progress = thumbProgressState.value.coerceIn(0f, 1f)
                        val thumbW = lerpFloat(restThumbW.toPx(), activeThumbW.toPx(), stretch)
                        val thumbH = lerpFloat(restThumbH.toPx(), activeThumbH.toPx(), stretch)
                        val restTravel = (trackW - innerInsetPx * 2f - restThumbWPx).coerceAtLeast(0f)
                        val minCx = trackLeft + innerInsetPx + restThumbWPx * 0.5f
                        val thumbCx = (minCx + restTravel * progress)
                            .coerceIn(thumbW * 0.5f + 1.dp.toPx(), size.width - thumbW * 0.5f - 1.dp.toPx())
                        val thumbLeft = thumbCx - thumbW * 0.5f
                        val thumbTop = size.height * 0.5f - thumbH * 0.5f
                        val thumbCorner = CornerRadius(thumbH * 0.5f, thumbH * 0.5f)

                        drawRoundRect(
                            color = Color.Black.copy(alpha = (if (isLight) 0.12f else 0.24f) + 0.06f * stretch),
                            topLeft = Offset(thumbLeft, thumbTop + (1.2f + 1.4f * stretch).dp.toPx()),
                            size = Size(thumbW, thumbH),
                            cornerRadius = thumbCorner,
                        )
                        drawRoundRect(
                            color = Color.White.copy(
                                alpha = if (enabled) lerpFloat(0.96f, if (isLight) 0.34f else 0.24f, stretch) else 0.72f,
                            ),
                            topLeft = Offset(thumbLeft, thumbTop),
                            size = Size(thumbW, thumbH),
                            cornerRadius = thumbCorner,
                        )
                        withTransform({ translate(left = thumbLeft, top = thumbTop) }) {
                            drawRoundRect(
                                brush = thumbHighlightBrush,
                                topLeft = Offset(thumbStrokeWidthPx * 0.5f, thumbStrokeWidthPx * 0.5f),
                                size = Size(
                                    (thumbW - thumbStrokeWidthPx).coerceAtLeast(1f),
                                    (thumbH - thumbStrokeWidthPx).coerceAtLeast(1f),
                                ),
                                cornerRadius = thumbCorner,
                                style = thumbRimStroke,
                            )
                        }
                    }
                },
        )

        // Layer 1: Kyant0/AndroidLiquidGlass 实时双层折射水滴滑块（仅按下/拖拽/弹性期激活）
        if (activeKyantGlass) {
            val thumbBackdrop = if (parentKyantBackdrop != null) {
                rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)
            } else {
                trackBackdrop
            }
            val capsuleShape = CircleShape
            val trackW = (outerWidthPx - padXPx * 2f).coerceAtLeast(1f)
            val restTravel = (trackW - innerInsetPx * 2f - restThumbWPx).coerceAtLeast(0f)
            val minCx = padXPx + innerInsetPx + restThumbWPx * 0.5f

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val progress = thumbProgressState.value.coerceIn(0f, 1f)
                        val cx = minCx + restTravel * progress
                        IntOffset((cx - activeThumbWPx * 0.5f).roundToInt(), 0)
                    }
                    .requiredSize(width = activeThumbW, height = activeThumbH)
                    .drawBackdrop(
                        backdrop = thumbBackdrop,
                        shape = { capsuleShape },
                        effects = {
                            val lift = stretchFactorState.value.coerceIn(0f, 1f)
                            val blurPx = lerpFloat(3.dp.toPx(), 0f, lift)
                            if (blurPx > 0.25f) {
                                blur(radius = blurPx)
                            }
                            vibrancy()
                            lens(
                                refractionHeight = lerpFloat(2.dp.toPx(), 12.dp.toPx(), lift),
                                refractionAmount = lerpFloat(3.dp.toPx(), 26.dp.toPx(), lift),
                                depthEffect = true,
                                chromaticAberration = lift > 0.06f,
                            )
                        },
                        highlight = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            Highlight.Default.copy(alpha = lerpFloat(0.45f, 1.0f, l))
                        },
                        shadow = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            Shadow(
                                radius = 3.dp + 3.dp * l,
                                color = Color.Black.copy(alpha = (if (isLight) 0.12f else 0.24f) + 0.04f * l),
                            )
                        },
                        innerShadow = null,
                        layerBlock = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            scaleX = lerpFloat(restThumbW.value / activeThumbW.value, 1f, l)
                            scaleY = lerpFloat(restThumbH.value / activeThumbH.value, 1f, l)
                        },
                        onDrawBackdrop = { drawBg ->
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            // Match Main Navigation Dock optical edge pull: draws the track rims right into
                            // the curved 12dp/26dp chromatic lens bezel so the track bends & refracts visibly!
                            val sx = 1f - 0.12f * l
                            val sy = 1f - 0.20f * l
                            scale(scaleX = sx, scaleY = sy) {
                                drawBg()
                            }
                        },
                        onDrawSurface = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            val surfaceA = lerpFloat(
                                if (enabled) 0.96f else 0.72f,
                                if (isLight) 0.10f else 0.06f,
                                l,
                            )
                            drawRect(Color.White.copy(alpha = surfaceA))
                        },
                    ),
            )
        }
    }
}
