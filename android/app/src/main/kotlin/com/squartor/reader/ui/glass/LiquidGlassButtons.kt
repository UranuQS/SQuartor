package com.squartor.reader.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.tanh
import android.os.Build
import android.os.SystemClock
import android.view.Choreographer
import com.squartor.reader.PrebakedOuterShadow
import androidx.compose.runtime.mutableLongStateOf
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign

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

/**
 * iOS 26/27 精密液态玻璃滑块（44dp 触控热区，由 Kyant0/AndroidLiquidGlass Backdrop 驱动）：
 * - 4dp 纤细半透明轨道，无 M3 断轨间隙与老式圆球；
 * - 26x15dp 精致横向胶囊玻璃滑块，按下/拖拽时舒展为 40x24dp 清澈实时光学折射水滴透镜，
 *   通过 `rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)` 同步折射底层书页文字、
 *   面板背景与下方彩色导轨，具备真实色散、内阴影与菲涅尔镜面高光；
 * - 支持可选离散步进与轻触震动；低版本/省电/测试环境自动降级为 Canvas 绘制。
 */
@Composable
fun Ios27PrecisionSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = palette.primary,
    step: Float = 0f,
    hapticOnStep: Boolean = false,
    continuousWhileDragging: Boolean = false,
    onDragStart: (() -> Unit)? = null,
    isDarkOverride: Boolean? = null,
    pulseToken: Int = 0,
    endpointBounceToken: Int = 0,
    endpointBounceDirection: Int = 0,
    compactTrackPadding: Boolean = false,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val parentKyantBackdrop = LocalKyantBackdrop.current
    val isLight = isDarkOverride?.let { !it } ?: palette.isLight
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useKyantGlass = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders &&
        !isRobolectric &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentContinuousWhileDragging by rememberUpdatedState(continuousWhileDragging)
    val currentRange by rememberUpdatedState(valueRange)
    val currentStep by rememberUpdatedState(step)
    val currentHapticOnStep by rememberUpdatedState(hapticOnStep)
    val currentEndpointDir by rememberUpdatedState(endpointBounceDirection)

    var sliderWidthPx by remember { mutableFloatStateOf(0f) }
    var isActive by remember { mutableStateOf(false) }
    var liveDragFraction by remember { mutableStateOf<Float?>(null) }
    var rawDragStretch by remember { mutableFloatStateOf(0f) }

    val pulseAnim = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(pulseToken) {
        if (pulseToken > 0) {
            pulseAnim.animateTo(0.54f, animationSpec = tween(durationMillis = 75))
            pulseAnim.animateTo(0f, animationSpec = spring(dampingRatio = 0.66f, stiffness = 360f))
        }
    }

    // 4.dp endpoint rubber-band squeeze against track boundary (sign = -1 min, +1 max)
    val endpointSqueezeAnim = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(endpointBounceToken) {
        if (endpointBounceToken > 0 && currentEndpointDir != 0) {
            val dir = if (currentEndpointDir < 0) -1f else 1f
            if (powerSave) {
                endpointSqueezeAnim.snapTo(0f)
            } else {
                endpointSqueezeAnim.animateTo(
                    targetValue = dir,
                    animationSpec = tween(durationMillis = 68),
                )
                endpointSqueezeAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.46f, stiffness = 480f),
                )
            }
        }
    }
    val endpointMaxShiftPx = with(density) { 4.dp.toPx() }

    val dragLiftState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
        label = "ios27SliderLift",
    )
    val dragStretchState = animateFloatAsState(
        targetValue = if (isActive) rawDragStretch else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
        label = "ios27SliderStretch",
    )

    var lastHapticMs by remember { mutableLongStateOf(0L) }
    val span = (valueRange.endInclusive - valueRange.start).takeIf { abs(it) > 1e-6f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val visualFractionState = animateFloatAsState(
        targetValue = liveDragFraction ?: fraction,
        animationSpec = if (liveDragFraction != null) {
            spring(dampingRatio = 0.92f, stiffness = 1400f)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 480f)
        },
        label = "ios27SliderFraction",
    )
    val visualFraction = visualFractionState.value.coerceIn(0f, 1f)
    val totalDiscreteSteps = if (step > 1e-5f) (span / step).roundToInt().coerceAtLeast(1) else 0
    val inactiveTrackColor = if (isLight) {
        Color(0xFF1C1C1E).copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.20f)
    }
    val thumbRimColor = if (isLight) {
        Color(0xFF0E1117).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.28f)
    }

    // Authentic iOS 27 Liquid Glass bold pill thumb (36×22dp resting -> 50×30dp refractive lens active)
    val restThumbW = 36.dp
    val restThumbH = 22.dp
    val activeThumbW = 50.dp
    val activeThumbH = 30.dp
    val activeThumbWPx = with(density) { activeThumbW.toPx() }
    val thumbPadPx = with(density) {
        (if (compactTrackPadding) restThumbW * 0.5f + 1.dp else activeThumbW * 0.5f + 2.dp).toPx()
    }
    val thumbStrokeWidthPx = with(density) { 0.85.dp.toPx() }
    val thumbRimStroke = remember(density) { Stroke(width = thumbStrokeWidthPx) }
    val refHighlightH = with(density) { (activeThumbH - 1.4.dp).toPx().coerceAtLeast(1f) }
    val thumbHighlightBrush = remember(refHighlightH) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.95f),
            0.6f to Color.White.copy(alpha = 0.18f),
            1.0f to Color.Transparent,
            startY = 0f,
            endY = refHighlightH,
        )
    }

    val trackBackdrop = rememberLayerBackdrop {
        drawContent()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 140.dp)
            .height(48.dp)
            .onSizeChanged { sliderWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(valueRange, step) {
                fun rawFractionForX(x: Float): Float {
                    val trackStart = thumbPadPx
                    val trackEnd = (size.width.toFloat() - thumbPadPx).coerceAtLeast(trackStart + 1f)
                    val trackLen = (trackEnd - trackStart).coerceAtLeast(1f)
                    return ((x - trackStart) / trackLen).coerceIn(0f, 1f)
                }

                fun rawValueForFraction(f: Float): Float {
                    val r = currentRange
                    val s = (r.endInclusive - r.start).takeIf { abs(it) > 1e-6f } ?: 1f
                    return (r.start + f * s).coerceIn(r.start, r.endInclusive)
                }

                fun stepIndexForValue(v: Float): Int {
                    val r = currentRange
                    val s = (r.endInclusive - r.start).takeIf { abs(it) > 1e-6f } ?: 1f
                    val st = currentStep
                    if (st <= 1e-5f) return -1
                    val totalSteps = (s / st).roundToInt().coerceAtLeast(1)
                    return ((v - r.start) / st).roundToInt().coerceIn(0, totalSteps)
                }

                fun valueForFraction(f: Float): Float {
                    val r = currentRange
                    val s = (r.endInclusive - r.start).takeIf { abs(it) > 1e-6f } ?: 1f
                    val raw = r.start + f * s
                    val st = currentStep
                    return if (st > 1e-5f) {
                        val totalSteps = (s / st).roundToInt().coerceAtLeast(1)
                        val idx = ((raw - r.start) / st).roundToInt().coerceIn(0, totalSteps)
                        (r.start + idx * st).coerceIn(r.start, r.endInclusive)
                    } else {
                        raw.coerceIn(r.start, r.endInclusive)
                    }
                }

                fun emitValue(next: Float, last: Float, triggerHaptic: Boolean = true): Float {
                    if (abs(next - last) > 1e-5f) {
                        if (triggerHaptic && currentHapticOnStep) {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastHapticMs >= 55L) {
                                lastHapticMs = now
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        currentOnValueChange(next)
                        return next
                    }
                    return last
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    var lastPointerX = startX
                    var pointerId = down.id
                    var dragging = false
                    var aborted = false
                    var lastEmitted = currentValue
                    var lastHapticStepIdx = stepIndexForValue(currentValue)
                    isActive = true

                    var completedNormally = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                aborted = change == null || change.isConsumed
                                if (change != null && !dragging && !aborted) {
                                    lastEmitted = emitValue(valueForFraction(rawFractionForX(change.position.x)), lastEmitted)
                                }
                                break
                            }
                            if (change.isConsumed) {
                                aborted = true
                                break
                            }
                            pointerId = change.id
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging) {
                                if (abs(dy) > viewConfiguration.touchSlop * 0.65f && abs(dy) > abs(dx) * 0.85f) {
                                    aborted = true
                                    break
                                } else if (abs(dx) > viewConfiguration.touchSlop * 0.45f && abs(dx) >= abs(dy) * 0.85f) {
                                    dragging = true
                                    currentOnDragStart?.invoke()
                                }
                            }
                            if (dragging) {
                                change.consume()
                                val stepDx = abs(change.position.x - lastPointerX)
                                lastPointerX = change.position.x
                                rawDragStretch = (stepDx / 24.dp.toPx()).coerceIn(0f, 0.065f)
                                val rawF = rawFractionForX(change.position.x)
                                liveDragFraction = rawF
                                if (currentContinuousWhileDragging) {
                                    val rawVal = rawValueForFraction(rawF)
                                    val stepIdx = stepIndexForValue(rawVal)
                                    val steppedCrossed = stepIdx >= 0 && stepIdx != lastHapticStepIdx
                                    if (steppedCrossed) {
                                        lastHapticStepIdx = stepIdx
                                    }
                                    lastEmitted = emitValue(rawVal, lastEmitted, triggerHaptic = steppedCrossed)
                                } else {
                                    lastEmitted = emitValue(valueForFraction(rawF), lastEmitted)
                                }
                            }
                        }
                        completedNormally = true
                    } finally {
                        isActive = false
                        liveDragFraction = null
                        rawDragStretch = 0f
                        if (dragging || (completedNormally && !aborted)) {
                            currentOnFinished?.invoke()
                        }
                    }
                }
            },
    ) {
        val isSliderLensActive by remember {
            androidx.compose.runtime.derivedStateOf {
                isActive || liveDragFraction != null || dragLiftState.value > 0.008f || pulseAnim.value > 0.008f
            }
        }
        val activeKyantGlass = useKyantGlass && isSliderLensActive

        // Layer 0: 轨道层（仅交互/弹性期挂入 trackBackdrop 供上层 Kyant 水滴实时采样折射，静止态零离屏 FBO）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (activeKyantGlass) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .drawBehind {
                    val rawLift = maxOf(dragLiftState.value, pulseAnim.value)
                    val lift = rawLift.coerceIn(0f, 1f)
                    val trackH = 5.5.dp.toPx()
                    val trackStart = thumbPadPx
                    val trackEnd = (size.width - thumbPadPx).coerceAtLeast(trackStart + 1f)
                    val trackLen = (trackEnd - trackStart).coerceAtLeast(1f)
                    val centerY = size.height * 0.5f
                    val trackTop = centerY - trackH * 0.5f
                    val trackCorner = CornerRadius(trackH * 0.5f, trackH * 0.5f)

                    drawRoundRect(
                        color = inactiveTrackColor,
                        topLeft = Offset(trackStart, trackTop),
                        size = Size(trackLen, trackH),
                        cornerRadius = trackCorner,
                    )

                    if (totalDiscreteSteps in 2..12) {
                        val dotRadius = 1.35.dp.toPx()
                        val dotColor = if (isLight) {
                            Color(0xFF1C1C1E).copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = 0.26f)
                        }
                        for (idx in 0..totalDiscreteSteps) {
                            val tickX = trackStart + trackLen * (idx.toFloat() / totalDiscreteSteps)
                            drawCircle(
                                color = dotColor,
                                radius = dotRadius,
                                center = Offset(tickX, centerY),
                            )
                        }
                    }

                    val squeezeVal = endpointSqueezeAnim.value
                    val squeezeMag = abs(squeezeVal).coerceIn(0f, 1.25f)
                    val thumbCenterX = trackStart + trackLen * visualFraction + squeezeVal * endpointMaxShiftPx
                    val activeWidth = (thumbCenterX - trackStart).coerceAtLeast(0f)
                    if (activeWidth > 0.5f) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.94f),
                            topLeft = Offset(trackStart, trackTop),
                            size = Size(activeWidth, trackH),
                            cornerRadius = trackCorner,
                        )
                    }

                    if (!activeKyantGlass) {
                        val restScaleX = restThumbW.toPx() / activeThumbW.toPx()
                        val restScaleY = restThumbH.toPx() / activeThumbH.toPx()
                        val thumbW = activeThumbW.toPx() * (lerpFloat(restScaleX, 1f, rawLift) + dragStretchState.value) * (1f - 0.14f * squeezeMag)
                        val thumbH = activeThumbH.toPx() * (lerpFloat(restScaleY, 1f, rawLift) - dragStretchState.value * 0.5f) * (1f + 0.08f * squeezeMag)
                        val thumbLeft = thumbCenterX - thumbW * 0.5f
                        val thumbTop = centerY - thumbH * 0.5f
                        val thumbCorner = CornerRadius(thumbH * 0.5f, thumbH * 0.5f)

                        drawRoundRect(
                            color = Color.Black.copy(alpha = (if (isLight) 0.11f else 0.28f) + 0.07f * lift),
                            topLeft = Offset(thumbLeft, thumbTop + (1.2f + 1.8f * lift).dp.toPx()),
                            size = Size(thumbW, thumbH),
                            cornerRadius = thumbCorner,
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = lerpFloat(0.95f, if (isLight) 0.42f else 0.28f, lift)),
                            topLeft = Offset(thumbLeft, thumbTop),
                            size = Size(thumbW, thumbH),
                            cornerRadius = thumbCorner,
                        )
                        drawRoundRect(
                            color = if (lift > 0.1f) {
                                Color.White.copy(alpha = lerpFloat(0.28f, if (isLight) 0.82f else 0.62f, lift))
                            } else {
                                thumbRimColor
                            },
                            topLeft = Offset(thumbLeft + thumbStrokeWidthPx * 0.5f, thumbTop + thumbStrokeWidthPx * 0.5f),
                            size = Size((thumbW - thumbStrokeWidthPx).coerceAtLeast(1f), (thumbH - thumbStrokeWidthPx).coerceAtLeast(1f)),
                            cornerRadius = thumbCorner,
                            style = thumbRimStroke,
                        )
                        val innerW = (thumbW - thumbStrokeWidthPx * 2f).coerceAtLeast(1f)
                        val innerH = (thumbH - thumbStrokeWidthPx * 2f).coerceAtLeast(1f)
                        withTransform({
                            translate(left = thumbLeft + thumbStrokeWidthPx, top = thumbTop + thumbStrokeWidthPx)
                            scale(scaleX = 1f, scaleY = innerH / refHighlightH, pivot = Offset.Zero)
                        }) {
                            drawRoundRect(
                                brush = thumbHighlightBrush,
                                topLeft = Offset.Zero,
                                size = Size(innerW, refHighlightH),
                                cornerRadius = CornerRadius(thumbCorner.x, refHighlightH * 0.5f),
                            )
                        }
                    }
                },
        )

        // Layer 1: Kyant0/AndroidLiquidGlass 真实液泡水滴（仅按下/拖拽/弹性期激活，静止态零离屏 FBO）
        if (activeKyantGlass && sliderWidthPx > 1f) {
            val thumbBackdrop = if (parentKyantBackdrop != null) {
                rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)
            } else {
                trackBackdrop
            }
            val capsuleShape = CircleShape
            val trackStart = thumbPadPx
            val trackEnd = (sliderWidthPx - thumbPadPx).coerceAtLeast(trackStart + 1f)
            val trackLen = (trackEnd - trackStart).coerceAtLeast(1f)
            val thumbCenterX = trackStart + trackLen * visualFraction

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val shiftPx = endpointSqueezeAnim.value * endpointMaxShiftPx
                        IntOffset((thumbCenterX + shiftPx - activeThumbWPx * 0.5f).roundToInt(), 0)
                    }
                    .size(width = activeThumbW, height = activeThumbH)
                    .drawBackdrop(
                        backdrop = thumbBackdrop,
                        shape = { capsuleShape },
                        effects = {
                            val lift = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            val blurPx = lerpFloat(2.2.dp.toPx(), 0.35.dp.toPx(), lift)
                            blur(radius = blurPx)
                            lens(
                                refractionHeight = lerpFloat(2.5.dp.toPx(), 11.5.dp.toPx(), lift),
                                refractionAmount = lerpFloat(4.dp.toPx(), 22.dp.toPx(), lift),
                                depthEffect = true,
                                chromaticAberration = lift > 0.08f,
                            )
                        },
                        highlight = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            Highlight.Default.copy(alpha = lerpFloat(0.62f, 1.0f, l))
                        },
                        shadow = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            Shadow(
                                radius = 4.dp + 4.dp * l,
                                color = Color.Black.copy(alpha = (if (isLight) 0.15f else 0.32f) + 0.08f * l),
                            )
                        },
                        innerShadow = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            InnerShadow(
                                radius = 3.5.dp,
                                alpha = 0.26f * l,
                            )
                        },
                        layerBlock = {
                            // Never coerce to 0..1 so spring overshoot creates organic liquid bubble swelling
                            val rawLift = maxOf(dragLiftState.value, pulseAnim.value)
                            val stretch = dragStretchState.value
                            val squeezeMag = abs(endpointSqueezeAnim.value).coerceIn(0f, 1.25f)
                            scaleX = ((lerpFloat(restThumbW.value / activeThumbW.value, 1f, rawLift) + stretch) * (1f - 0.12f * squeezeMag)).coerceAtLeast(0.4f)
                            scaleY = ((lerpFloat(restThumbH.value / activeThumbH.value, 1f, rawLift) - stretch * 0.5f) * (1f + 0.07f * squeezeMag)).coerceAtLeast(0.4f)
                        },
                        onDrawSurface = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            drawRect(
                                Color.White.copy(
                                    alpha = lerpFloat(0.94f, if (isLight) 0.24f else 0.16f, l),
                                ),
                            )
                        },
                    ),
            )
        }
    }
}

/**
 * iOS 27 Beta 1 磨砂玻璃分段胶囊切换器（零实心 Primary 色块）：
 * - 外层为低对比半透明胶囊；
 * - 选中指示器为带有顶部高光镜面棱边的磨砂玻璃滑块，随索引弹簧滑动。
 */
@Composable
fun <T> Ios27SegmentedPill(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
) {
    if (options.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val isLight = palette.isLight
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    val animatedIndexState = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "ios27SegmentLens",
    )

    val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val trackBg = if (isLight) {
        Color(0xFF14161D).copy(alpha = 0.055f + blurLevel * 0.025f)
    } else {
        Color.White.copy(alpha = 0.085f + blurLevel * 0.035f)
    }
    val trackBorder = palette.text.copy(alpha = if (isLight) 0.04f else 0.065f)
    val lensBg = if (isLight) {
        Color.White.copy(alpha = 0.76f + blurLevel * 0.16f)
    } else {
        Color.White.copy(alpha = 0.16f + blurLevel * 0.10f)
    }
    val lensRimBrush = remember(isLight) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (isLight) 0.42f else 0.18f),
            0.5f to Color.White.copy(alpha = if (isLight) 0.12f else 0.05f),
            1.0f to Color.White.copy(alpha = if (isLight) 0.20f else 0.08f),
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .height(42.dp)
            .clip(CircleShape)
            .background(trackBg, CircleShape)
            .border(0.5.dp, trackBorder, CircleShape)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size

        // 磨砂玻璃滑动指示胶囊
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = size.width * animatedIndexState.value
                }
                .width(segmentWidth)
                .fillMaxHeight()
                .drawBehind {
                    if (isLight) {
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.05f),
                            topLeft = Offset(0f, 1.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f),
                        )
                    }
                }
                .clip(CircleShape)
                .background(lensBg, CircleShape)
                .border(0.65.dp, lensRimBrush, CircleShape),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (item, label) ->
                val isSelected = item == selected
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                        ) {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(item)
                            }
                        }
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) palette.text else palette.muted,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun inverseRubberBand(offset: Float, limit: Float): Float {
    if (limit <= 0f || abs(offset) < 0.01f) return 0f
    val resistance = (limit * RUBBER_BAND_RESISTANCE_FACTOR).coerceAtLeast(1f)
    val ratio = (offset / limit).coerceIn(-0.96f, 0.96f).toDouble()
    return (0.5 * resistance * ln((1.0 + ratio) / (1.0 - ratio))).toFloat()
}

/**
 * Vitro 兼容的 120Hz 液态玻璃可拖拽交互卡片修饰符：
 * - 默认（`useLayoutOffset = false`）：`gestureModifier` 置于 `.graphicsLayer { scaleX; scaleY; translationX; translationY }` 之前以保持指针坐标系恒定，
 *   配合 `.drawWithContent` 同步刷新折射采样并禁用 `isInteractive` 内部 `MotionStretch` / 指针回调，消除 `.offset` 引发的布局抖动与抽搐；
 * - 顶部融合药丸（`useLayoutOffset = true`）：`gestureModifier` 置于 `.offset { IntOffset(...) }` 之前且同样关闭 Vitro `isInteractive`，
 *   在不产生 `MotionStretch` 震荡的前提下同步更新布局边界以支持 `glassEffectContainer` 融合；
 * - 按压即触发弹性水滴微放大（大卡片 `1.028x`、小药丸 `1.06x`）与实时手指高光（`vitroFingerSpotlight`），采用 `tanh` 双曲弹性阻尼曲线与柔和弹簧回弹；
 * - 扣除 `touchSlop` 死区后再累加橡皮筋位移，并在任意 `change.isConsumed` 时立即让渡给父级滚动并回弹；
 * - 松手结合 `VelocityTracker` 释放速度与双轴 `Animatable` 弹簧平滑回弹，拖拽锁定后取消 `onClick`。
 */
@Composable
fun Modifier.vitroInteractiveCard(
    shape: CornerBasedShape = RoundedCornerShape(26.dp),
    variant: Ios27GlassVariant = Ios27GlassVariant.Card,
    palette: AppPalette,
    style: ReadingStyle? = null,
    backdrop: GlassBackdrop? = null,
    verticalOnly: Boolean = false,
    maxPullDp: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    useLayoutOffset: Boolean = false,
    pressScaleTarget: Float? = null,
    showFingerHighlight: Boolean = true,
    fingerHighlightIntensity: Float = 1f,
    showRim: Boolean = true,
    showFloatingCapsuleChrome: Boolean = false,
    showFloatingCapsuleShadow: Boolean = true,
    disableVitroBackdrop: Boolean = false,
    isHidden: Boolean = false,
    suspendVitroBlur: Boolean = false,
    disableAcrossBlur: Boolean = false,
    darkPaperOverride: Boolean? = null,
    tintOverride: Color = Color.Unspecified,
    porcelainShadowAlpha: Float = 0f,
    porcelainShadowSpreadDp: Dp = 14.dp,
    clipVisibleWidthPxProvider: (() -> Float)? = null,
    saturationOverride: Float = Float.NaN,
    glassOverride: Glass? = null,
): Modifier {
    val resolvedStyle = style ?: LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val resolvedBackdrop = if (powerSave || disableVitroBackdrop) null else (backdrop ?: LocalVitroBackdrop.current)
    val resolvedIsLight = darkPaperOverride?.let { !it } ?: palette.isLight
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val cardInteractionSource = remember { MutableInteractionSource() }
    val clipWidthPath = remember(clipVisibleWidthPxProvider != null) {
        if (clipVisibleWidthPxProvider != null) Path() else null
    }
    val clipVisibleWidthModifier = if (clipVisibleWidthPxProvider != null && clipWidthPath != null) {
        val agslSurfaceActive = LocalSurfaceMaterialMode.current == com.squartor.reader.model.SurfaceMaterialMode.liquidGlass &&
            RenderPerfLabState.singlePassAgslGlass &&
            (
                findPreBlurredBackdrop(resolvedBackdrop, LocalPreBlurredVitroBackdrops.current) != null ||
                    (resolvedBackdrop != null && resolvedStyle.glassBlurLevel <= 0.001f)
                )
        val preserveOuterAgslShadow = !powerSave &&
            showFloatingCapsuleShadow &&
            agslSurfaceActive &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        Modifier.drawWithContent {
            val maxW = size.width.coerceAtLeast(1f)
            val visW = clipVisibleWidthPxProvider().coerceIn(1f, maxW)
            if (maxW - visW > 0.75f && size.height > 2f) {
                val r = (minOf(visW, size.height) * 0.5f).coerceAtLeast(0.5f)
                val pad = if (preserveOuterAgslShadow) 10.dp.toPx() else 0f
                clipWidthPath.rewind()
                clipWidthPath.addRoundRect(
                    RoundRect(
                        left = -pad,
                        top = -pad,
                        right = visW + pad,
                        bottom = size.height + pad,
                        cornerRadius = CornerRadius(r + pad, r + pad),
                    ),
                )
                clipPath(clipWidthPath) {
                    this@drawWithContent.drawContent()
                }
            } else {
                this@drawWithContent.drawContent()
            }
        }
    } else {
        Modifier
    }

    if (powerSave) {
        val clickModifier = if (currentOnClick != null) {
            Modifier.clickable(
                interactionSource = cardInteractionSource,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnClick?.invoke()
                },
            )
        } else {
            Modifier
        }
        return this
            .then(clickModifier)
            .then(clipVisibleWidthModifier)
            .then(
                if (showFloatingCapsuleChrome && showFloatingCapsuleShadow) {
                    Modifier.ios27FloatingCapsuleOuterShadow(
                        shape = shape,
                        isLight = resolvedIsLight,
                    )
                } else {
                    Modifier
                },
            )
            .ios27GlassSurface(
                shape = shape,
                palette = palette,
                style = resolvedStyle,
                variant = variant,
                backdrop = null,
                tintOverride = tintOverride,
                isInteractive = false,
                state = null,
                interactionSource = cardInteractionSource,
                showContrastBorder = false,
                showRim = showRim,
                darkPaperOverride = darkPaperOverride,
                showFingerHighlight = false,
            )
            .then(
                if (showFloatingCapsuleChrome) {
                    Modifier.ios27FloatingCapsuleMilkyRim(
                        shape = shape,
                        isLight = resolvedIsLight,
                    )
                } else {
                    Modifier
                },
            )
    }

    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(0f) }
    val clickThresholdPx = maxOf(touchSlop * 1.2f, with(density) { 18.dp.toPx() })
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    var cardSizePx by remember { mutableStateOf(IntSize.Zero) }
    var rawFingerPos by remember { mutableStateOf(Offset.Unspecified) }
    var fingerPressed by remember { mutableStateOf(false) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    // Guard against stuck drag offsets if the card hides/suspends mid-drag (e.g., entering Reader or tab hide).
    LaunchedEffect(isHidden, suspendVitroBlur) {
        if (isHidden || suspendVitroBlur) {
            snapBackJob?.cancel()
            fingerPressed = false
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    val resolvedPressTarget = pressScaleTarget ?: run {
        if (cardSizePx.width > 0 && cardSizePx.height > 0) {
            val minDimDp = min(cardSizePx.width, cardSizePx.height) / density.density
            val maxDimDp = max(cardSizePx.width, cardSizePx.height) / density.density
            if (minDimDp <= 58f || maxDimDp <= 190f) 1.06f else 1.028f
        } else {
            1.028f
        }
    }
    val pressScaleState = animateFloatAsState(
        targetValue = if (fingerPressed) resolvedPressTarget else 1f,
        animationSpec = spring(
            dampingRatio = 0.48f,
            stiffness = 460f,
        ),
        label = "vitroInteractiveCardPressScale",
    )

    val fingerPointerProvider = remember {
        {
            val p = rawFingerPos
            if (p == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                val s = pressScaleState.value.coerceAtLeast(0.5f)
                val cx = cardSizePx.width * 0.5f
                val cy = cardSizePx.height * 0.5f
                Offset(
                    x = cx + (p.x - dragOffsetX.floatValue - cx) / s,
                    y = cy + (p.y - dragOffsetY.floatValue - cy) / s,
                )
            }
        }
    }

    fun triggerSnapBack(initialVelocityX: Float = 0f, initialVelocityY: Float = 0f) {
        val startX = dragOffsetX.floatValue
        val startY = dragOffsetY.floatValue
        if (abs(startX) < 0.25f && abs(startY) < 0.25f &&
            abs(initialVelocityX) < 20f && abs(initialVelocityY) < 20f
        ) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            val snapSpec = spring<Float>(
                dampingRatio = 0.68f,
                stiffness = 360f,
                visibilityThreshold = 0.25f,
            )
            val jobX = launch {
                Animatable(startX).animateTo(
                    targetValue = 0f,
                    animationSpec = snapSpec,
                    initialVelocity = initialVelocityX,
                ) {
                    dragOffsetX.floatValue = value
                }
            }
            val jobY = launch {
                Animatable(startY).animateTo(
                    targetValue = 0f,
                    animationSpec = snapSpec,
                    initialVelocity = initialVelocityY,
                ) {
                    dragOffsetY.floatValue = value
                }
            }
            jobX.join()
            jobY.join()
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    val semanticsModifier = if (onClick != null) {
        Modifier.semantics(mergeDescendants = false) {
            role = Role.Button
            onClick {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnClick?.invoke()
                true
            }
        }
    } else {
        Modifier
    }

    val gestureModifier = Modifier.pointerInput(verticalOnly, maxPullPx, touchSlop) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            snapBackJob?.cancel()
            val velocityTracker = VelocityTracker().apply {
                addPosition(down.uptimeMillis, down.position)
            }
            val startPos = down.position
            var pointerId = down.id
            var maxMoved = 0f
            var handedOff = false
            var committed = true
            var dragLocked = false
            var slopAnchorX = 0f
            var slopAnchorY = 0f
            var pressClosed = false
            val baseDeltaX = inverseRubberBand(dragOffsetX.floatValue, maxPullPx)
            val baseDeltaY = inverseRubberBand(dragOffsetY.floatValue, maxPullPx)
            val press = PressInteraction.Press(startPos)
            cardInteractionSource.tryEmit(press)
            rawFingerPos = startPos
            fingerPressed = true

            fun handOffGesture() {
                handedOff = true
                fingerPressed = false
                if (!pressClosed) {
                    cardInteractionSource.tryEmit(PressInteraction.Cancel(press))
                    pressClosed = true
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    // Multi-touch gesture (e.g. 3-finger screenshot swipe or pinch): release immediately so
                    // system gestures never pull and slice top-bar capsules.
                    if (event.changes.count { it.pressed } > 1) {
                        handOffGesture()
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == pointerId }
                        ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        committed = change != null
                        break
                    }
                    pointerId = change.id
                    if (change.isConsumed) {
                        handOffGesture()
                        break
                    }

                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    val dist = hypot(dx, dy)
                    if (dist > maxMoved) maxMoved = dist

                    rawFingerPos = change.position

                    var consumedHere = false
                    if (verticalOnly) {
                        if (!dragLocked && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.05f) {
                            handOffGesture()
                            break
                        } else if (maxPullPx > 0f && (dragLocked || abs(dy) > touchSlop)) {
                            if (!dragLocked) {
                                dragLocked = true
                                slopAnchorY = sign(dy) * min(abs(dy), touchSlop)
                            }
                            val effectiveDy = dy - slopAnchorY
                            dragOffsetY.floatValue = rubberBand2D(baseDeltaY + effectiveDy, maxPullPx)
                            change.consume()
                            consumedHere = true
                        }
                    } else if (maxPullPx > 0f && (dragLocked || dist > touchSlop)) {
                        if (!dragLocked) {
                            dragLocked = true
                            val slopScale = if (dist > 0f) min(dist, touchSlop) / dist else 0f
                            slopAnchorX = dx * slopScale
                            slopAnchorY = dy * slopScale
                        }
                        val effectiveDx = dx - slopAnchorX
                        val effectiveDy = dy - slopAnchorY
                        dragOffsetX.floatValue = rubberBand2D(baseDeltaX + effectiveDx, maxPullPx)
                        dragOffsetY.floatValue = rubberBand2D(baseDeltaY + effectiveDy, maxPullPx)
                        change.consume()
                        consumedHere = true
                    }

                    if (!consumedHere) {
                        val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                        val finalChange = finalEvent.changes.firstOrNull { it.id == pointerId }
                            ?: finalEvent.changes.firstOrNull()
                        if (finalChange == null || !finalChange.pressed) {
                            committed = finalChange != null
                            break
                        }
                        if (finalChange.isConsumed) {
                            handOffGesture()
                            break
                        }
                    }
                }
            } finally {
                fingerPressed = false
                if (!pressClosed) {
                    cardInteractionSource.tryEmit(
                        if (committed && !handedOff) PressInteraction.Release(press)
                        else PressInteraction.Cancel(press),
                    )
                    pressClosed = true
                }
                val releaseVelocity = if (committed && !handedOff && dragLocked) {
                    velocityTracker.calculateVelocity()
                } else {
                    Velocity.Zero
                }
                val snapVx = if (verticalOnly) 0f else (releaseVelocity.x * 0.30f).coerceIn(-1400f, 1400f)
                val snapVy = (releaseVelocity.y * 0.30f).coerceIn(-1400f, 1400f)
                triggerSnapBack(initialVelocityX = snapVx, initialVelocityY = snapVy)
            }

            if (committed && !handedOff && !dragLocked && maxMoved < clickThresholdPx) {
                currentOnClick?.let { click ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    click()
                }
            }
        }
    }

    val motionModifier = if (useLayoutOffset) {
        Modifier
            .offset {
                IntOffset(
                    dragOffsetX.floatValue.roundToInt(),
                    dragOffsetY.floatValue.roundToInt(),
                )
            }
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
    } else {
        Modifier
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
                translationX = dragOffsetX.floatValue
                translationY = dragOffsetY.floatValue
            }
            .drawWithContent {
                val tx = dragOffsetX.floatValue
                val ty = dragOffsetY.floatValue
                val s = pressScaleState.value
                if (tx.isFinite() && ty.isFinite() && s.isFinite()) {
                    drawContent()
                } else {
                    drawContent()
                }
            }
    }

    val latestHidePorcelainShadow by rememberUpdatedState(isHidden || suspendVitroBlur)
    val useNonRefractionCapsuleChrome = !(resolvedBackdrop != null && LocalSurfaceMaterialMode.current.usesOpticalRefraction && !powerSave)

    return this
        .onSizeChanged { cardSizePx = it }
        .then(semanticsModifier)
        .then(gestureModifier)
        .then(motionModifier)
        .then(clipVisibleWidthModifier)
        .then(
            if (porcelainShadowAlpha > 0.004f) {
                Modifier.drawWithCache {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val cornerPx = when (outline) {
                        is androidx.compose.ui.graphics.Outline.Rounded -> minOf(
                            outline.roundRect.topLeftCornerRadius.x,
                            size.minDimension * 0.5f,
                        )
                        else -> size.minDimension * 0.5f
                    }
                    val spreadPx = porcelainShadowSpreadDp.toPx()
                    onDrawWithContent {
                        if (!latestHidePorcelainShadow && size.width > 2f && size.height > 2f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                            com.squartor.reader.PrebakedOuterShadow.draw(
                                scope = this,
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                spreadPx = spreadPx,
                                tint = Color.Black,
                                alpha = porcelainShadowAlpha,
                                cornerRadiusPx = cornerPx,
                            )
                        }
                        drawContent()
                    }
                }
            } else if (showFloatingCapsuleChrome && showFloatingCapsuleShadow && useNonRefractionCapsuleChrome) {
                Modifier.ios27FloatingCapsuleOuterShadow(
                    shape = shape,
                    isLight = resolvedIsLight,
                    suspended = suspendVitroBlur,
                )
            } else {
                Modifier
            },
        )
        .ios27GlassSurface(
            shape = shape,
            palette = palette,
            style = resolvedStyle,
            variant = variant,
            backdrop = resolvedBackdrop,
            tintOverride = tintOverride,
            // Always disable Vitro's internal MotionStretch & onPointerEvent here so
            // card drag displacement never oscillates against GlassNode local coordinates.
            isInteractive = false,
            state = null,
            interactionSource = cardInteractionSource,
            showContrastBorder = false,
            showRim = showRim,
            darkPaperOverride = darkPaperOverride,
            shadowScale = if (!showFloatingCapsuleShadow) 0f else 1f,
            isHidden = isHidden,
            suspendVitroBlur = suspendVitroBlur,
            disableAcrossBlur = disableAcrossBlur,
            showFingerHighlight = showFingerHighlight,
            fingerHighlightIntensity = fingerHighlightIntensity,
            fingerPressedOverride = fingerPressed,
            externalFingerControlled = true,
            fingerPointerProvider = fingerPointerProvider,
            glassOverride = glassOverride,
            saturationOverride = saturationOverride,
            visibleWidthPxProvider = clipVisibleWidthPxProvider,
        )
        .then(
            if (showFloatingCapsuleChrome && useNonRefractionCapsuleChrome) {
                Modifier.ios27FloatingCapsuleMilkyRim(
                    shape = shape,
                    isLight = resolvedIsLight,
                )
            } else {
                Modifier
            },
        )
}
