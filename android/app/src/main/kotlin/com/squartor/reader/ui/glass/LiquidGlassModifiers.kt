package com.squartor.reader.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.shadow.Shadow
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Plan 1: Whisper-soft zero-offset optical halo behind text over crystal-clear Liquid Glass
 * (separates black ink from dark cover strokes in Light Mode without adding milky haze to glass).
 */
fun glassLegibleTextShadow(
    isLight: Boolean,
    subtle: Boolean = false,
): androidx.compose.ui.graphics.Shadow = if (isLight) {
    androidx.compose.ui.graphics.Shadow(
        color = Color.White.copy(alpha = if (subtle) 0.64f else 0.80f),
        offset = Offset.Zero,
        blurRadius = if (subtle) 8f else 11f,
    )
} else {
    androidx.compose.ui.graphics.Shadow(
        color = Color.Black.copy(alpha = if (subtle) 0.34f else 0.46f),
        offset = Offset.Zero,
        blurRadius = if (subtle) 7f else 10f,
    )
}

fun washLegibleTextShadow(
    wash: LightColorWashPalette,
    subtle: Boolean = false,
): androidx.compose.ui.graphics.Shadow = androidx.compose.ui.graphics.Shadow(
    color = Color(
        red = wash.shadow.red * 0.42f,
        green = wash.shadow.green * 0.42f,
        blue = wash.shadow.blue * 0.42f,
        alpha = if (subtle) 0.28f else 0.38f,
    ),
    offset = Offset(0f, 1.2f),
    blurRadius = if (subtle) 5.5f else 7.5f,
)

/**
 * Plan 2 Dual-Zone Liquid Glass Legibility Cushion:
 * Leaves the outer ~14% curved perimeter bevel 100% crystal-clear (`0%` extra tint so spherical
 * lens refraction & Fresnel rim stay razor-sharp), while painting an invisible-edged elliptic
 * center luminance cushion strictly behind the foreground text area (0 per-frame allocations).
 */
@Composable
fun Modifier.ios27FeatheredCenterVeil(
    isLight: Boolean,
    peakAlpha: Float = 0.26f,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || peakAlpha <= 0.004f) return this
    val baseColor = if (isLight) Color.White else Color(0xFF0E1018)
    val unitBrush = remember(baseColor, peakAlpha) {
        val a = peakAlpha.coerceIn(0f, 0.85f)
        Brush.radialGradient(
            0.00f to baseColor.copy(alpha = a),
            0.54f to baseColor.copy(alpha = a * 0.86f),
            0.78f to baseColor.copy(alpha = a * 0.32f),
            0.94f to Color.Transparent,
            1.00f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f,
        )
    }
    return this.drawBehind {
        if (size.width > 2f && size.height > 2f) {
            withTransform({
                translate(left = size.width * 0.5f, top = size.height * 0.5f)
                scale(scaleX = size.width * 0.5f, scaleY = size.height * 0.5f, pivot = Offset.Zero)
            }) {
                drawCircle(
                    brush = unitBrush,
                    radius = 1f,
                    center = Offset.Zero,
                )
            }
        }
    }
}

/**
 * Guards Vitro [GlassEffectState] against getting stuck enlarged (`scale > 1.0x`) when:
 * 1. An interactive glass surface detaches mid-press (e.g. `hidden = true`, menu/sheet swap, tab hide)
 *    before the release spring completes and re-attaches later with stale `hold > 0`.
 * 2. A pointer interaction cancels or gets stolen by a parent scroll/overlay without resetting `hold`.
 */
@Composable
fun rememberSafeGlassEffectState(
    interactionSource: InteractionSource? = null,
    active: Boolean = true,
    resetKey: Any? = Unit,
): GlassEffectState {
    var resetEpoch by remember(resetKey) { mutableIntStateOf(0) }
    var wasActive by remember(resetKey) { mutableStateOf(active) }
    if (wasActive != active) {
        wasActive = active
        resetEpoch++
    }

    val state = key(resetEpoch, resetKey) {
        rememberGlassEffectState()
    }

    var isInteractionPressed by remember(resetEpoch, resetKey) { mutableStateOf(false) }
    LaunchedEffect(interactionSource, active, resetEpoch, resetKey) {
        isInteractionPressed = false
        if (!active || interactionSource == null) return@LaunchedEffect
        var activePress: PressInteraction.Press? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    activePress = interaction
                    isInteractionPressed = true
                }
                is PressInteraction.Release -> {
                    if (activePress == null || interaction.press == activePress) {
                        activePress = null
                        isInteractionPressed = false
                    }
                }
                is PressInteraction.Cancel -> {
                    if (activePress == null || interaction.press == activePress) {
                        activePress = null
                        isInteractionPressed = false
                    }
                }
            }
        }
    }

    LaunchedEffect(active, interactionSource, isInteractionPressed, state) {
        if (!active || interactionSource == null) {
            isInteractionPressed = false
            return@LaunchedEffect
        }
        // 仅在手指已完全离开(isInteractionPressed == false)却因取消事件丢失导致 Vitro 永久卡在 isHeld==true
        // 超过 2.4s 时才执行兜底重置；通过 snapshotFlow 观察 state.isHeld，不在组合阶段读取动画状态。
        if (!isInteractionPressed) {
            snapshotFlow { state.isHeld }.collectLatest { held ->
                if (held) {
                    delay(2400L)
                    if (state.isHeld && !isInteractionPressed) {
                        resetEpoch++
                    }
                }
            }
        }
    }

    return state
}

private class VitroSpotlightRenderCache {
    var cachedShape: Shape? = null
    var cachedSize: Size = Size.Unspecified
    var cachedVisibleWidthPx: Float = -1f
    var cachedAlignRight: Boolean = false
    var cachedLayoutDirection: LayoutDirection? = null
    var cachedDensity: Float = -1f
    val outlinePath: Path = Path()
    val rimPath: Path = Path()
    var cachedRadiusPx: Float = -1f
    var cachedAccentColor: Color = Color.Unspecified
    var bloom1Brush: Brush? = null
    var bloom2Brush: Brush? = null
    var rimBrush: Brush? = null
}

@Composable
fun Modifier.vitroFingerSpotlight(
    shape: Shape = RoundedCornerShape(24.dp),
    accentColor: Color,
    isDarkSurface: Boolean,
    enabled: Boolean = true,
    pointerOverride: Offset? = null,
    pressedOverride: Boolean = false,
    externalPointer: Boolean = false,
    maxRadiusDp: Dp = 76.dp,
    intensity: Float = 1f,
    pointerProvider: (() -> Offset)? = null,
    pressedState: State<Boolean>? = null,
    visibleWidthPxProvider: (() -> Float)? = null,
    alignRight: Boolean = false,
): Modifier {
    val currentEnabledState = rememberUpdatedState(enabled)
    val currentPressedOverrideState = rememberUpdatedState(pressedOverride)
    val pointerPosState = remember { mutableStateOf(Offset.Unspecified) }
    val pointerActiveState = remember { mutableStateOf(false) }
    val glowAnim = remember { Animatable(0f) }
    val maxAlpha = intensity.coerceIn(0f, 1.35f)
    val renderCache = remember(isDarkSurface, maxAlpha) {
        VitroSpotlightRenderCache()
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            pointerActiveState.value = false
        }
    }

    LaunchedEffect(externalPointer, pressedState) {
        snapshotFlow {
            currentEnabledState.value && if (externalPointer) {
                pressedState?.value ?: currentPressedOverrideState.value
            } else {
                pointerActiveState.value
            }
        }.collectLatest { pressedNow ->
            if (pressedNow) {
                glowAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 55),
                )
            } else {
                glowAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 190),
                )
            }
        }
    }

    val trackingModifier = if (externalPointer) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) {
            val marginPx = 28.dp.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (!currentEnabledState.value) {
                        if (pointerActiveState.value) pointerActiveState.value = false
                        continue
                    }
                    val active = event.changes.firstOrNull { it.pressed }
                    if (active != null) {
                        val p = active.position
                        val inside = p.x >= -marginPx && p.x <= size.width + marginPx &&
                            p.y >= -marginPx && p.y <= size.height + marginPx
                        if (inside || pointerActiveState.value) {
                            pointerPosState.value = p
                            pointerActiveState.value = inside
                        }
                    } else if (pointerActiveState.value) {
                        pointerActiveState.value = false
                    }
                }
            }
        }
    }

    return this
        .then(trackingModifier)
        .drawWithContent {
            drawContent()
            val rawGlow = glowAnim.value
            val alpha = (rawGlow * intensity).coerceIn(0f, 1.35f)
            val pos = if (externalPointer) {
                pointerProvider?.invoke() ?: pointerOverride ?: Offset.Unspecified
            } else {
                pointerPosState.value
            }
            if (alpha <= 0.004f || pos == Offset.Unspecified || size.minDimension <= 1f) {
                return@drawWithContent
            }

            val visibleWidthPx = (visibleWidthPxProvider?.invoke() ?: size.width).coerceIn(1f, size.width.coerceAtLeast(1f))
            val leftOffsetPx = if (alignRight) (size.width - visibleWidthPx).coerceAtLeast(0f) else 0f
            val minDim = minOf(visibleWidthPx, size.height)
            val maxR = maxRadiusDp.toPx().coerceAtLeast(12.dp.toPx())
            val minR = minOf(38.dp.toPx(), maxR)
            val radiusPx = (minDim * 0.72f).coerceIn(minR, maxR)
            val bigRadiusPx = maxOf(radiusPx * 1.35f, minDim * 0.95f)
            val littleRadiusPx = radiusPx * (if (isDarkSurface) 0.56f else 0.50f)
            val rimRadiusPx = radiusPx * 1.10f
            val tintAccent = if (accentColor.isSpecified && accentColor != Color.White) {
                accentColor
            } else {
                Color(0xFF7B93C4)
            }
            if (renderCache.cachedSize != size ||
                abs(renderCache.cachedVisibleWidthPx - visibleWidthPx) > 0.25f ||
                renderCache.cachedAlignRight != alignRight ||
                renderCache.cachedLayoutDirection != layoutDirection ||
                renderCache.cachedDensity != density ||
                renderCache.cachedShape != shape
            ) {
                val effSize = Size(visibleWidthPx, size.height)
                val outline = shape.createOutline(effSize, layoutDirection, this)
                renderCache.outlinePath.rewind()
                renderCache.outlinePath.addOutline(outline)
                if (leftOffsetPx > 0.01f) {
                    renderCache.outlinePath.translate(Offset(leftOffsetPx, 0f))
                }
                renderCache.cachedSize = size
                renderCache.cachedVisibleWidthPx = visibleWidthPx
                renderCache.cachedAlignRight = alignRight
                renderCache.cachedLayoutDirection = layoutDirection
                renderCache.cachedDensity = density
                renderCache.cachedShape = shape
            }
            if (renderCache.cachedRadiusPx != bigRadiusPx ||
                renderCache.cachedAccentColor != tintAccent ||
                renderCache.bloom1Brush == null
            ) {
                renderCache.cachedRadiusPx = bigRadiusPx
                renderCache.cachedAccentColor = tintAccent
                if (isDarkSurface) {
                    renderCache.bloom1Brush = Brush.radialGradient(
                        0.0f to lerpColor(Color.White, tintAccent, 0.14f).copy(alpha = (0.46f * maxAlpha).coerceAtMost(0.60f)),
                        0.50f to lerpColor(Color.White, tintAccent, 0.20f).copy(alpha = (0.20f * maxAlpha).coerceAtMost(0.30f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = bigRadiusPx,
                    )
                    renderCache.bloom2Brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.52f * maxAlpha).coerceAtMost(0.68f)),
                        0.52f to Color.White.copy(alpha = (0.16f * maxAlpha).coerceAtMost(0.24f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = littleRadiusPx,
                    )
                    renderCache.rimBrush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.82f * maxAlpha).coerceAtMost(0.95f)),
                        0.52f to lerpColor(Color.White, tintAccent, 0.22f).copy(alpha = (0.34f * maxAlpha).coerceAtMost(0.46f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = rimRadiusPx,
                    )
                } else {
                    renderCache.bloom1Brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.80f * maxAlpha).coerceAtMost(0.92f)),
                        0.42f to lerpColor(Color.White, tintAccent, 0.22f).copy(alpha = (0.30f * maxAlpha).coerceAtMost(0.42f)),
                        0.78f to lerpColor(Color(0xFFDCE2EE), tintAccent, 0.18f).copy(alpha = (0.14f * maxAlpha).coerceAtMost(0.22f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = bigRadiusPx,
                    )
                    renderCache.bloom2Brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.88f * maxAlpha).coerceAtMost(0.96f)),
                        0.55f to Color.White.copy(alpha = (0.26f * maxAlpha).coerceAtMost(0.38f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = littleRadiusPx,
                    )
                    renderCache.rimBrush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.90f * maxAlpha).coerceAtMost(0.98f)),
                        0.45f to lerpColor(Color(0xFFC8D0E0), tintAccent, 0.34f).copy(alpha = (0.42f * maxAlpha).coerceAtMost(0.56f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = rimRadiusPx,
                    )
                }
            }

            // Clamp finger strictly inside visible shape bounds so dragging an orb never pushes
            // BigGlow / LittleGlow / rim highlight off the surface.
            val clampedX = pos.x.coerceIn(leftOffsetPx, leftOffsetPx + visibleWidthPx)
            val clampedY = pos.y.coerceIn(0f, size.height)
            val shapeCenterX = leftOffsetPx + visibleWidthPx * 0.5f
            val shapeCenterY = size.height * 0.5f
            val bigCenterX = shapeCenterX + (clampedX - shapeCenterX) * 0.45f
            val bigCenterY = shapeCenterY + (clampedY - shapeCenterY) * 0.45f

            val glowT = rawGlow.coerceIn(0f, 1f)
            val outlinePath = renderCache.outlinePath
            val rimPath = renderCache.rimPath
            rimPath.rewind()
            rimPath.addPath(outlinePath, Offset(-clampedX, -clampedY))

            clipPath(outlinePath) {
                renderCache.bloom1Brush?.let { bloom1 ->
                    withTransform({ translate(left = bigCenterX, top = bigCenterY) }) {
                        drawCircle(
                            brush = bloom1,
                            radius = bigRadiusPx,
                            center = Offset.Zero,
                            alpha = glowT,
                        )
                    }
                }
                withTransform({ translate(left = clampedX, top = clampedY) }) {
                    renderCache.bloom2Brush?.let { bloom2 ->
                        drawCircle(
                            brush = bloom2,
                            radius = littleRadiusPx,
                            center = Offset.Zero,
                            alpha = glowT,
                        )
                    }
                    renderCache.rimBrush?.let { rim ->
                        drawPath(
                            path = rimPath,
                            brush = rim,
                            alpha = glowT,
                            style = Stroke(width = (if (isDarkSurface) 1.65.dp else 1.75.dp).toPx()),
                        )
                    }
                }
            }
        }
}
