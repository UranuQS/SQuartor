package com.squartor.reader.ui.glass

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.SurfaceMaterialMode
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * iOS 26 / Squircle 连续曲率平滑圆角（基于 Apple HIG Continuous Curvature 样条曲线）：
 * 彻底消除标准圆角矩形直弧连接处的曲率二阶导数跳变（C2 不连续），呈现真正的超椭圆温润微质感。
 */
class SquircleShape(val cornerRadius: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val rPx = with(density) { cornerRadius.toPx() }
        val w = size.width
        val h = size.height
        val maxL = min(w, h) * 0.5f
        if (rPx <= 0f || maxL <= 0f) {
            return Outline.Rectangle(Rect(Offset.Zero, size))
        }

        val baseL = rPx * 1.528665f
        val scale = if (baseL > maxL) maxL / baseL else 1f
        val r = rPx * scale
        val l = r * 1.528665f

        val path = Path().apply {
            moveTo(w - l, 0f)

            // Top-right corner
            cubicTo(
                w - l + 0.192170f * r, 0f,
                w - l + 0.376825f * r, 0.052945f * r,
                w - l + 0.528665f * r, 0.131550f * r,
            )
            cubicTo(
                w - l + 0.716175f * r, 0.254925f * r,
                w - l + 0.921260f * r, 0.441408f * r,
                w - l + 1.087257f * r, 0.607405f * r,
            )
            cubicTo(
                w - l + 1.273740f * r, 0.812490f * r,
                w - l + 1.397115f * r, 1.000000f * r,
                w, l,
            )

            // Right edge down
            lineTo(w, h - l)

            // Bottom-right corner
            cubicTo(
                w, h - l + 0.192170f * r,
                w - 0.052945f * r, h - l + 0.376825f * r,
                w - 0.131550f * r, h - l + 0.528665f * r,
            )
            cubicTo(
                w - 0.254925f * r, h - l + 0.716175f * r,
                w - 0.441408f * r, h - l + 0.921260f * r,
                w - 0.607405f * r, h - l + 1.087257f * r,
            )
            cubicTo(
                w - 0.812490f * r, h - l + 1.273740f * r,
                w - 1.000000f * r, h - l + 1.397115f * r,
                w - l, h,
            )

            // Bottom edge left
            lineTo(l, h)

            // Bottom-left corner
            cubicTo(
                l - 0.192170f * r, h,
                l - 0.376825f * r, h - 0.052945f * r,
                l - 0.528665f * r, h - 0.131550f * r,
            )
            cubicTo(
                l - 0.716175f * r, h - 0.254925f * r,
                l - 0.921260f * r, h - 0.441408f * r,
                l - 1.087257f * r, h - 0.607405f * r,
            )
            cubicTo(
                l - 1.273740f * r, h - 0.812490f * r,
                l - 1.397115f * r, h - 1.000000f * r,
                0f, h - l,
            )

            // Left edge up
            lineTo(0f, l)

            // Top-left corner
            cubicTo(
                0f, l - 0.192170f * r,
                0.052945f * r, l - 0.376825f * r,
                0.131550f * r, l - 0.528665f * r,
            )
            cubicTo(
                0.254925f * r, l - 0.716175f * r,
                0.441408f * r, l - 0.921260f * r,
                0.607405f * r, l - 1.087257f * r,
            )
            cubicTo(
                0.812490f * r, l - 1.273740f * r,
                1.000000f * r, l - 1.397115f * r,
                l, 0f,
            )

            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SquircleShape) return false
        return cornerRadius == other.cornerRadius
    }

    override fun hashCode(): Int = cornerRadius.hashCode()

    override fun toString(): String = "SquircleShape(cornerRadius=$cornerRadius)"
}

fun squircleShape(radius: Dp): Shape = SquircleShape(radius)

/**
 * 基于 Kyant0/AndroidLiquidGlass (`io.github.kyant0:backdrop`) 的 iOS 27 Beta 1 光学液态玻璃容器修饰器：
 * - 摒弃厚重发黑的模糊外投影，改用真实 AGSL 边缘透镜折射 + 色散 + `Highlight` 镜面高光边 + 极细银灰光学轮廓线；
 * - 浅色模式下在冷白分组底色（#F2F2F7）上呈现通透清脆的高亮白玻璃质感，不发灰、不脏底；
 * - 省电模式或 Android 13 以下 / 单元测试环境自动平滑降级为高对比度干净玻璃表面。
 */
@Composable
fun Modifier.kyantLiquidGlassSurface(
    backdrop: Backdrop? = LocalKyantBackdrop.current,
    shape: Shape = androidx.compose.foundation.shape.CircleShape,
    isLight: Boolean,
    blurRadius: Dp = Dp.Unspecified,
    refractionHeight: Dp = Dp.Unspecified,
    refractionAmount: Dp = Dp.Unspecified,
    chromaticAberration: Boolean? = null,
    surfaceTint: Color = Color.Unspecified,
    highlightAlpha: Float = if (isLight) 0.30f else 0.28f,
    shadowRadius: Dp = if (isLight) 2.5.dp else 5.dp,
    shadowAlpha: Float = if (isLight) 0.045f else 0.22f,
    innerShadowAlpha: Float = if (isLight) 0f else 0.06f,
    borderColor: Color = if (isLight) {
        Color(0xFF3C3C43).copy(alpha = 0.13f)
    } else {
        Color.White.copy(alpha = 0.18f)
    },
    borderWidth: Dp = if (isLight) 0.65.dp else 0.7.dp,
    suspended: Boolean = false,
): Modifier {
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val distortionLevel = style.glassDistortionLevel.coerceIn(0f, 1f)

    val resolvedBlurRadius = if (blurRadius != Dp.Unspecified) {
        blurRadius
    } else {
        // 与 iOS 27 Clear <-> Tinted 柔和光学曲线严格对齐（0% 晶莹无模糊 -> 100% 克制轻中度柔雾，始终保留边缘折射）
        val rawCurve = 0.32f * blurLevel + 0.68f * blurLevel * blurLevel
        val curve = if (surfaceMaterial == SurfaceMaterialMode.frostedGlass) {
            (0.42f + 0.58f * rawCurve).coerceIn(0.42f, 1f)
        } else {
            rawCurve
        }
        (curve * (if (isLight) 3.6f else 3.2f)).dp
    }
    val resolvedRefractionHeight = if (!surfaceMaterial.usesOpticalRefraction) {
        0.dp
    } else if (refractionHeight != Dp.Unspecified) {
        refractionHeight
    } else {
        12.dp
    }
    val resolvedRefractionAmount = if (!surfaceMaterial.usesOpticalRefraction) {
        0.dp
    } else if (refractionAmount != Dp.Unspecified) {
        refractionAmount
    } else {
        22.dp
    }
    val resolvedChromatic = if (surfaceMaterial.usesOpticalRefraction) (chromaticAberration ?: false) else false
    val resolvedSurfaceTint = if (surfaceTint.isSpecified) {
        surfaceTint
    } else if (isLight) {
        val lightEase = 0.12f * blurLevel + 0.28f * blurLevel * blurLevel + 0.60f * blurLevel * blurLevel * blurLevel
        val minAlpha = if (surfaceMaterial == SurfaceMaterialMode.frostedGlass) 0.26f else 0.02f
        Color(0xFFFAFAFC).copy(alpha = (minAlpha + lightEase * (0.56f - minAlpha)).coerceIn(minAlpha, 0.62f))
    } else {
        val minAlpha = if (surfaceMaterial == SurfaceMaterialMode.frostedGlass) 0.22f else 0.04f
        Color(0xFF16181E).copy(alpha = (minAlpha + blurLevel * (0.44f - minAlpha)).coerceIn(minAlpha, 0.48f))
    }

    val useKyant = !powerSave &&
        surfaceMaterial.usesRealtimeBackdrop &&
        !suspended &&
        backdrop != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    if (!useKyant) {
        val fallbackFill = if (isLight) {
            Color(0xFFFAFBFD).copy(alpha = 0.96f)
        } else {
            Color(0xFF1E2028).copy(alpha = 0.95f)
        }
        val cleanBorder = if (isLight) {
            Color(0xFF1D1D1F).copy(alpha = 0.075f)
        } else {
            Color.White.copy(alpha = 0.11f)
        }
        return this
            .clip(shape)
            .background(fallbackFill, shape)
            .border(width = borderWidth, color = cleanBorder, shape = shape)
    }

    return this
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                if (isLight) {
                    vibrancy()
                }
                if (resolvedBlurRadius > 0.1.dp) {
                    blur(radius = resolvedBlurRadius.toPx())
                }
                if (resolvedRefractionHeight > 0.5.dp && resolvedRefractionAmount > 0.5.dp) {
                    lens(
                        refractionHeight = resolvedRefractionHeight.toPx(),
                        refractionAmount = resolvedRefractionAmount.toPx(),
                        depthEffect = true,
                        chromaticAberration = resolvedChromatic,
                    )
                }
            },
            highlight = {
                // 与 Vitro Dock 一致走「润」的路线：Kyant 自带高光仅保留极淡的宽幅柔光（加大 blurRadius、降低 alpha），
                // 真正的边缘轮廓交给下方 onDrawSurface 里与 Dock 同款的竖向渐变光学描边，彻底消除硬边界感
                if (isLight) {
                    Highlight.Ambient.copy(width = 1.dp, blurRadius = 3.dp, alpha = highlightAlpha)
                } else {
                    Highlight.Default.copy(width = 1.dp, blurRadius = 3.dp, alpha = highlightAlpha)
                }
            },
            shadow = {
                if (shadowAlpha > 0.001f) {
                    Shadow(
                        radius = shadowRadius,
                        color = Color.Black.copy(alpha = shadowAlpha),
                    )
                } else {
                    null
                }
            },
            innerShadow = {
                if (innerShadowAlpha > 0.001f) {
                    InnerShadow(
                        radius = 2.dp,
                        alpha = innerShadowAlpha,
                    )
                } else {
                    null
                }
            },
            onDrawSurface = {
                if (resolvedSurfaceTint.alpha > 0.001f) {
                    drawRect(resolvedSurfaceTint)
                }
                // Dock 同款光学描边：顶部亮、中段几乎透明、底部极淡，0.8dp 柔和过渡（非实色圆环）
                if (shape == androidx.compose.foundation.shape.CircleShape && size.width > 2f && size.height > 2f) {
                    val rimPx = 0.8.dp.toPx()
                    val inset = rimPx * 0.5f
                    val r = (size.height - rimPx).coerceAtLeast(1f) * 0.5f
                    val rimBrush = if (isLight) {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.62f),
                            0.36f to Color.Black.copy(alpha = 0.045f),
                            1f to Color.Black.copy(alpha = 0.075f),
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.34f),
                            0.38f to Color.White.copy(alpha = 0.10f),
                            1f to Color.White.copy(alpha = 0.20f),
                        )
                    }
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - rimPx, size.height - rimPx),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = rimPx),
                    )
                }
            },
        )
}

/**
 * iOS 27 液态玻璃胶囊按压微胀 + 橡胶阻尼拖拽 + 两次震荡果冻惯性回弹修饰器（非消费事件，可与内部点击/滑选共存）。
 */
@Composable
fun Modifier.ios27JellyDragRebound(
    enabled: Boolean = true,
    maxDragDp: Dp = 8.dp,
    pressSwellScale: Float = 1.075f,
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val maxDragPx = with(density) { maxDragDp.toPx() }
    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    return this
        .pointerInput(enabled, maxDragPx) {
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                    val startPos = down.position
                    scope.launch {
                        scaleAnim.animateTo(
                            pressSwellScale,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f),
                        )
                    }
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            scope.launch {
                                // 若轻点松手过快，先补足一个轻度果冻膨胀初速度，确保松手有明显“震两下”的果冻惯性回弹
                                if (scaleAnim.value < 1.03f) {
                                    scaleAnim.snapTo(1.055f)
                                }
                                launch {
                                    scaleAnim.animateTo(
                                        1f,
                                        animationSpec = spring(dampingRatio = 0.28f, stiffness = 420f),
                                    )
                                }
                                launch {
                                    offsetXAnim.animateTo(
                                        0f,
                                        animationSpec = spring(dampingRatio = 0.30f, stiffness = 360f),
                                    )
                                }
                                launch {
                                    offsetYAnim.animateTo(
                                        0f,
                                        animationSpec = spring(dampingRatio = 0.30f, stiffness = 360f),
                                    )
                                }
                            }
                            break
                        }
                        val dx = ch.position.x - startPos.x
                        val dy = ch.position.y - startPos.y
                        val rx = maxDragPx * tanh(dx / (maxDragPx * 2.2f))
                        val ry = maxDragPx * tanh(dy / (maxDragPx * 2.2f))
                        scope.launch {
                            offsetXAnim.snapTo(rx)
                            offsetYAnim.snapTo(ry)
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            val s = scaleAnim.value
            val dx = offsetXAnim.value
            val dy = offsetYAnim.value
            scaleX = s + abs(dx) / (maxDragPx.coerceAtLeast(1f) * 26f)
            scaleY = s - abs(dx) / (maxDragPx.coerceAtLeast(1f) * 42f)
            translationX = dx
            translationY = dy
        }
}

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

            val visibleWidthPx = (visibleWidthPxProvider?.invoke() ?: size.width).coerceIn(1f, size.width)
            val leftOffsetPx = if (alignRight) (size.width - visibleWidthPx).coerceAtLeast(0f) else 0f
            val minDim = minOf(visibleWidthPx, size.height)
            val maxR = maxRadiusDp.toPx().coerceAtLeast(12.dp.toPx())
            val minR = minOf(38.dp.toPx(), maxR)
            val radiusPx = (minDim * 0.72f).coerceIn(minR, maxR)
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
            if (renderCache.cachedRadiusPx != radiusPx ||
                renderCache.cachedAccentColor != tintAccent ||
                renderCache.bloom1Brush == null
            ) {
                renderCache.cachedRadiusPx = radiusPx
                renderCache.cachedAccentColor = tintAccent
                if (isDarkSurface) {
                    renderCache.bloom1Brush = Brush.radialGradient(
                        0.0f to lerpColor(Color.White, tintAccent, 0.16f).copy(alpha = (0.40f * maxAlpha).coerceAtMost(0.54f)),
                        0.42f to lerpColor(Color.White, tintAccent, 0.22f).copy(alpha = (0.16f * maxAlpha).coerceAtMost(0.24f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = radiusPx,
                    )
                    renderCache.bloom2Brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.52f * maxAlpha).coerceAtMost(0.68f)),
                        0.52f to Color.White.copy(alpha = (0.16f * maxAlpha).coerceAtMost(0.24f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = radiusPx * 0.56f,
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
                        0.0f to Color.White.copy(alpha = (0.76f * maxAlpha).coerceAtMost(0.90f)),
                        0.34f to lerpColor(Color.White, tintAccent, 0.26f).copy(alpha = (0.28f * maxAlpha).coerceAtMost(0.40f)),
                        0.70f to lerpColor(Color(0xFFDCE2EE), tintAccent, 0.22f).copy(alpha = (0.14f * maxAlpha).coerceAtMost(0.22f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = radiusPx,
                    )
                    renderCache.bloom2Brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = (0.88f * maxAlpha).coerceAtMost(0.96f)),
                        0.55f to Color.White.copy(alpha = (0.26f * maxAlpha).coerceAtMost(0.38f)),
                        1.0f to Color.Transparent,
                        center = Offset.Zero,
                        radius = radiusPx * 0.50f,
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

            val glowT = rawGlow.coerceIn(0f, 1f)
            val outlinePath = renderCache.outlinePath
            val rimPath = renderCache.rimPath
            rimPath.rewind()
            rimPath.addPath(outlinePath, Offset(-pos.x, -pos.y))

            clipPath(outlinePath) {
                withTransform({ translate(left = pos.x, top = pos.y) }) {
                    renderCache.bloom1Brush?.let { bloom1 ->
                        drawCircle(
                            brush = bloom1,
                            radius = radiusPx,
                            center = Offset.Zero,
                            alpha = glowT,
                        )
                    }
                    renderCache.bloom2Brush?.let { bloom2 ->
                        drawCircle(
                            brush = bloom2,
                            radius = radiusPx * (if (isDarkSurface) 0.56f else 0.50f),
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

/**
 * iOS 26 / Flutter SpringSimulation 闭式解析解阻尼谐振子（Closed-Form Analytical Damped Harmonic Oscillator）：
 * - 直接对真实流逝时间求解二阶常微分方程的解析解（欠阻尼、临界阻尼、过阻尼），
 *   杜绝显式欧拉迭代的能量发散、高频抖动与不同刷新率（60Hz/120Hz/144Hz）下的步进漂移；
 * - 保持与现有调用点 100% 兼容的 springTo(newTarget, durationMs, bounce) API 签名；
 * - 动画停止条件收敛到亚像素阈值，并在静止时自动挂起，消除空转开销。
 */
internal class SimpleSpring(initial: Float) {
    var value by mutableFloatStateOf(initial)
        private set
    var target: Float = initial
        private set
    var velocity: Float = 0f
        private set
    var isActive: Boolean = false
        private set

    private var stiffness: Double = 400.0
    private var dampingRatio: Double = 0.82
    private var damping: Double = 28.0

    private var startOffset: Double = 0.0
    private var startVelocity: Double = 0.0
    private var elapsedSec: Double = 0.0

    fun springTo(
        newTarget: Float,
        durationMs: Int = 320,
        bounce: Double = 0.18,
        velocityOverride: Float? = null,
    ) {
        val effectiveVel = velocityOverride ?: velocity
        if (isActive &&
            abs(newTarget - target) < 1e-5f &&
            velocityOverride == null
        ) {
            return
        }
        val dist = abs(newTarget - value)
        if (dist < 0.0005f && abs(effectiveVel) < 0.005f) {
            value = newTarget
            target = newTarget
            velocity = 0f
            isActive = false
            return
        }

        val durSec = (durationMs / 1000.0).coerceAtLeast(0.02)
        val wn = 2.0 * PI / durSec
        stiffness = wn * wn
        dampingRatio = if (bounce >= 0.0) (1.0 - bounce).coerceIn(0.05, 1.0) else 1.0
        damping = 2.0 * dampingRatio * wn

        startOffset = (value - newTarget).toDouble()
        startVelocity = effectiveVel.toDouble()
        velocity = effectiveVel
        target = newTarget
        elapsedSec = 0.0
        isActive = true
    }

    fun jumpTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
        startOffset = 0.0
        startVelocity = 0.0
        elapsedSec = 0.0
        isActive = false
    }

    fun step(dtSeconds: Float): Boolean {
        if (!isActive) return false
        val dt = dtSeconds.coerceIn(0.0005f, 0.12f).toDouble()
        elapsedSec += dt
        val t = elapsedSec

        val k = stiffness
        val zeta = dampingRatio
        val wn = sqrt(k)

        val x0 = startOffset
        val v0 = startVelocity

        val disp: Double
        val vel: Double

        if (zeta < 0.9999) {
            // 欠阻尼 (Underdamped): e^(-zeta * wn * t) * (c1 * cos(wd * t) + c2 * sin(wd * t))
            val wd = wn * sqrt(1.0 - zeta * zeta)
            val a = zeta * wn
            val c1 = x0
            val c2 = (v0 + a * x0) / wd
            val env = exp(-a * t)
            val cosWt = cos(wd * t)
            val sinWt = sin(wd * t)
            disp = env * (c1 * cosWt + c2 * sinWt)
            vel = env * ((c2 * wd - c1 * a) * cosWt - (c1 * wd + c2 * a) * sinWt)
        } else if (zeta <= 1.0001) {
            // 临界阻尼 (Critically Damped): (c1 + c2 * t) * e^(-wn * t)
            val r = -wn
            val c1 = x0
            val c2 = v0 - r * x0
            val env = exp(r * t)
            disp = (c1 + c2 * t) * env
            vel = (c2 + r * (c1 + c2 * t)) * env
        } else {
            // 过阻尼 (Overdamped): c1 * e^(r1 * t) + c2 * e^(r2 * t)
            val root = sqrt(zeta * zeta - 1.0)
            val r1 = -wn * (zeta - root)
            val r2 = -wn * (zeta + root)
            val c2 = (v0 - r1 * x0) / (r2 - r1)
            val c1 = x0 - c2
            val e1 = exp(r1 * t)
            val e2 = exp(r2 * t)
            disp = c1 * e1 + c2 * e2
            vel = c1 * r1 * e1 + c2 * r2 * e2
        }

        val x = target.toDouble() + disp
        value = x.toFloat()
        velocity = vel.toFloat()

        if (abs(disp) < 0.0008 && abs(vel) < 0.008) {
            value = target
            velocity = 0f
            isActive = false
            return false
        }
        return true
    }
}

internal const val RUBBER_BAND_RESISTANCE_FACTOR = 1.35f

internal fun rubberBand2D(overshoot: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    val resistance = (limit * RUBBER_BAND_RESISTANCE_FACTOR).coerceAtLeast(1f)
    return limit * tanh((overshoot / resistance).toDouble()).toFloat()
}

internal fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
internal fun Modifier.ios27FloatingCapsuleOuterShadow(
    shape: Shape,
    isLight: Boolean,
    suspended: Boolean = false,
): Modifier {
    val latestSuspended by rememberUpdatedState(suspended)
    val shadowTint = remember(isLight) {
        if (isLight) Color(0xFF000814) else Color.Black
    }
    val shadowAlpha = if (isLight) 0.24f else 0.72f
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val bounds = when (outline) {
            is Outline.Rounded -> outline.roundRect.let {
                Rect(it.left, it.top, it.right, it.bottom)
            }
            else -> Rect(0f, 0f, size.width, size.height)
        }
        val cornerRadiusPx = when (outline) {
            is Outline.Rounded -> minOf(
                outline.roundRect.topLeftCornerRadius.x,
                size.minDimension * 0.5f,
            )
            else -> size.minDimension * 0.5f
        }
        val spreadPx = 15.dp.toPx()
        onDrawWithContent {
            if (!latestSuspended && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = bounds.left,
                    top = bounds.top,
                    width = bounds.width,
                    height = bounds.height,
                    spreadPx = spreadPx,
                    tint = shadowTint,
                    alpha = shadowAlpha,
                    cornerRadiusPx = cornerRadiusPx,
                )
            }
            drawContent()
        }
    }
}

@Composable
internal fun Modifier.ios27FloatingCapsuleMilkyRim(
    shape: Shape,
    isLight: Boolean,
): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val fillBrush = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFFFF).copy(alpha = 0.24f),
                Color(0xFFECEFF6).copy(alpha = 0.46f),
                Color(0xFFE3E7F2).copy(alpha = 0.38f),
            ),
            startY = 0f,
            endY = size.height,
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF42485B).copy(alpha = 0.26f),
                Color(0xFF282C38).copy(alpha = 0.34f),
            ),
            startY = 0f,
            endY = size.height,
        )
    }
    val outerContourColor = if (isLight) {
        Color(0xFF141D2E).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val rimBrush = if (isLight) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                Color(0xFFD2DBE9).copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.76f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.44f),
                Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.28f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    }
    val outerStroke = Stroke(width = 0.65.dp.toPx().coerceAtLeast(1f))
    val rimStroke = Stroke(width = 1.15.dp.toPx().coerceAtLeast(1.2f))
    onDrawWithContent {
        drawOutline(outline = outline, brush = fillBrush)
        drawOutline(outline = outline, color = outerContourColor, style = outerStroke)
        drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
        drawContent()
    }
}

/**
 * Calibrated diagonal grazing specular rim matching live Vitro `.glassEffect` when optical
 * refraction is temporarily suspended (`suspendVitroBlur = true`) during Hero flights.
 * Unlike [ios27FloatingCapsuleMilkyRim] (for non-refraction fallback modes), this adds NO extra
 * opaque fill wash and attenuates specular intensity by `(1 - tintAlpha)` so landing into live
 * Vitro produces zero brightness or rim pop.
 */
internal fun buildIos27SuspendedOpticalRimBrush(
    size: Size,
    isDark: Boolean,
    tintAlpha: Float,
): Brush {
    val attenuation = (1f - tintAlpha.coerceIn(0f, 0.85f)).coerceIn(0.22f, 1f)
    return if (isDark) {
        val tlAlpha = (0.24f * attenuation).coerceIn(0.05f, 0.28f)
        val midAlpha = (0.095f * attenuation).coerceIn(0.02f, 0.11f)
        val brAlpha = (0.19f * attenuation).coerceIn(0.04f, 0.22f)
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = tlAlpha),
                0.50f to Color.White.copy(alpha = midAlpha),
                1.0f to Color.White.copy(alpha = brAlpha),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    } else {
        val tlAlpha = (0.72f * attenuation + 0.18f).coerceIn(0.32f, 0.82f)
        val midAlpha = (0.14f * attenuation + 0.04f).coerceIn(0.06f, 0.18f)
        val brAlpha = (0.52f * attenuation + 0.12f).coerceIn(0.24f, 0.64f)
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = tlAlpha),
                0.50f to Color.White.copy(alpha = midAlpha),
                1.0f to Color.White.copy(alpha = brAlpha),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    }
}

/**
 * Canonical tactile press tiers for [Modifier.glassPressable].
 */
enum class GlassPressTier {
    /** 44dp glass orb: 0.90 press (70ms) + Receive spring rebound (zeta=0.42, k=460, v0=1.35). */
    Orb,
    /** 40dp item inside FusedGlassCapsule or pill tab: 0.94 press + crisp spring rebound. */
    CapsuleItem,
    /** List / TOC / switch label row: 0.985 press + soft pressHalo (40ms in / 220ms out). */
    Row,
    /** Slider -/+ stepper bead: 0.88 press (60ms) -> overshoot ~1.04 -> 1.0 (zeta=0.45, k=520, v0=1.6). */
    Stepper,
}

/**
 * Unified zero-delay tactile press modifier for Liquid Glass controls and scroll-hosted items.
 *
 * Unlike `Modifier.clickable(indication = null)` inside `LazyColumn`/`verticalScroll`, this uses
 * `pointerInput(awaitEachGesture)` to bypass Compose's ~100ms scroll tap-indication delay:
 * - Press animation begins on Frame 0 of pointer down (zero delay) while yielding cleanly to parent
 *   scrolling as soon as pointer movement exceeds `touchSlop` or a parent consumes the event.
 * - Quick taps enforce a ~90ms minimum visual press hold so fast taps always animate clearly.
 * - Reads animation values strictly in `graphicsLayer` and `drawWithCache` (zero per-frame
 *   recomposition and zero per-frame `Path` allocations).
 * - Optionally supports accelerating long-press repeat (e.g. slider `-`/`+` steppers: 400ms delay,
 *   90ms -> 45ms repeat interval).
 */
@Composable
fun Modifier.glassPressable(
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(12.dp),
    tier: GlassPressTier = GlassPressTier.Row,
    enabled: Boolean = true,
    haptic: HapticFeedbackType? = HapticFeedbackType.TextHandleMove,
    isDarkSurface: Boolean? = null,
    haloColor: Color = Color.Unspecified,
    haloInset: Dp = 0.dp,
    contentDescription: String? = null,
    onLongPressStart: (() -> Unit)? = null,
    onLongPressRepeat: (() -> Unit)? = null,
    longPressDelayMs: Long = 400L,
    repeatInitialIntervalMs: Long = 90L,
    repeatMinIntervalMs: Long = 45L,
    onPressStateChanged: ((Boolean) -> Unit)? = null,
): Modifier {
    val powerSave = LocalPowerSaveMode.current
    val haptics = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()
    val envDark = LocalGlassDarkTheme.current ?: false
    val resolvedDark = isDarkSurface ?: envDark
    val resolvedHaloColor = if (haloColor.isSpecified) {
        haloColor
    } else if (resolvedDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }

    val latestOnClick by rememberUpdatedState(onClick)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestHaptic by rememberUpdatedState(haptic)
    val latestHaloColor by rememberUpdatedState(resolvedHaloColor)
    val latestOnLongPressStart by rememberUpdatedState(onLongPressStart)
    val latestOnLongPressRepeat by rememberUpdatedState(onLongPressRepeat)
    val latestOnPressChanged by rememberUpdatedState(onPressStateChanged)

    val scaleAnim = remember { Animatable(1f) }
    val haloAnim = remember { Animatable(0f) }

    val pressedScale = when (tier) {
        GlassPressTier.Orb -> 0.90f
        GlassPressTier.CapsuleItem -> 0.94f
        GlassPressTier.Row -> 0.985f
        GlassPressTier.Stepper -> 0.88f
    }
    val pressDownMs = when (tier) {
        GlassPressTier.Orb -> 70
        GlassPressTier.CapsuleItem -> 60
        GlassPressTier.Row -> 55
        GlassPressTier.Stepper -> 60
    }
    val haloInMs = 40
    val haloOutMs = when (tier) {
        GlassPressTier.Row -> 220
        GlassPressTier.Orb, GlassPressTier.Stepper -> 180
        GlassPressTier.CapsuleItem -> 160
    }
    val releaseDamping = when (tier) {
        GlassPressTier.Orb -> 0.42f
        GlassPressTier.CapsuleItem -> 0.56f
        GlassPressTier.Row -> 0.72f
        GlassPressTier.Stepper -> 0.45f
    }
    val releaseStiffness = when (tier) {
        GlassPressTier.Orb -> 460f
        GlassPressTier.CapsuleItem -> 500f
        GlassPressTier.Row -> 520f
        GlassPressTier.Stepper -> 520f
    }
    val releaseVelocity = when (tier) {
        GlassPressTier.Orb -> 1.35f
        GlassPressTier.CapsuleItem -> 0.65f
        GlassPressTier.Row -> 0f
        GlassPressTier.Stepper -> 1.60f
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            latestOnPressChanged?.invoke(false)
            scaleAnim.snapTo(1f)
            haloAnim.snapTo(0f)
        }
    }

    val semanticsModifier = Modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        if (contentDescription != null) {
            this.contentDescription = contentDescription
        }
        onClick(label = contentDescription) {
            if (!latestEnabled) return@onClick false
            latestHaptic?.let { haptics.performHapticFeedback(it) }
            latestOnClick()
            true
        }
    }

    val gestureModifier = Modifier.pointerInput(
        enabled,
        tier,
        touchSlop,
        longPressDelayMs,
        repeatInitialIntervalMs,
        repeatMinIntervalMs,
        powerSave,
    ) {
        if (!enabled) return@pointerInput
        var pressJob: Job? = null
        var releaseJob: Job? = null
        var repeatJob: Job? = null
        val cancelSlop = maxOf(touchSlop * 1.15f, 12.dp.toPx())
        val minVisualHoldMs = 90L

        fun startPressVisual() {
            releaseJob?.cancel()
            pressJob?.cancel()
            latestOnPressChanged?.invoke(true)
            pressJob = scope.launch {
                if (powerSave) {
                    scaleAnim.snapTo(pressedScale)
                    haloAnim.snapTo(1f)
                } else {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = pressedScale,
                            animationSpec = tween(durationMillis = pressDownMs),
                        )
                    }
                    launch {
                        haloAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = haloInMs),
                        )
                    }
                }
            }
        }

        fun startReleaseVisual(holdRemainingMs: Long, animateOvershoot: Boolean) {
            releaseJob?.cancel()
            releaseJob = scope.launch {
                if (holdRemainingMs > 0L && !powerSave) {
                    delay(holdRemainingMs)
                }
                pressJob?.cancel()
                latestOnPressChanged?.invoke(false)
                if (powerSave) {
                    scaleAnim.snapTo(1f)
                    haloAnim.snapTo(0f)
                } else {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = if (animateOvershoot) releaseDamping else 0.78f,
                                stiffness = releaseStiffness,
                                visibilityThreshold = 0.001f,
                            ),
                            initialVelocity = if (animateOvershoot) releaseVelocity else 0f,
                        )
                    }
                    launch {
                        haloAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = haloOutMs),
                        )
                    }
                }
            }
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            if (!latestEnabled) return@awaitEachGesture
            val downTimeMs = SystemClock.uptimeMillis()
            val startPos = down.position
            var pointerId = down.id
            var committed = false
            var cancelled = false
            var didLongPressRepeat = false

            startPressVisual()

            repeatJob?.cancel()
            if (latestOnLongPressStart != null || latestOnLongPressRepeat != null) {
                repeatJob = scope.launch {
                    delay(longPressDelayMs.coerceAtLeast(120L))
                    if (!isActive || !latestEnabled) return@launch
                    didLongPressRepeat = true
                    latestOnLongPressStart?.invoke()
                    val repeatFn = latestOnLongPressRepeat
                    if (repeatFn != null) {
                        var stepIdx = 0
                        val startInterval = repeatInitialIntervalMs.coerceAtLeast(30L)
                        val minInterval = repeatMinIntervalMs.coerceIn(25L, startInterval)
                        while (isActive && latestEnabled) {
                            repeatFn()
                            val frac = (stepIdx / 8f).coerceIn(0f, 1f)
                            val waitMs = (startInterval - (startInterval - minInterval) * frac)
                                .toLong()
                                .coerceAtLeast(minInterval)
                            stepIdx++
                            delay(waitMs)
                        }
                    }
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId }
                        ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        if (change != null && !change.isConsumed) {
                            val upDist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            val validRelease = upDist <= cancelSlop &&
                                !change.isOutOfBounds(size, extendedTouchPadding)
                            if (validRelease) {
                                committed = true
                                change.consume()
                            } else {
                                cancelled = true
                            }
                        } else {
                            cancelled = true
                        }
                        break
                    }
                    pointerId = change.id
                    if (change.isConsumed) {
                        cancelled = true
                        break
                    }
                    val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                    if (dist > cancelSlop || change.isOutOfBounds(size, extendedTouchPadding)) {
                        cancelled = true
                        break
                    }
                    val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                    val finalChange = finalEvent.changes.firstOrNull { it.id == pointerId }
                        ?: finalEvent.changes.firstOrNull()
                    if (finalChange == null || !finalChange.pressed) {
                        if (finalChange != null && !finalChange.isConsumed) {
                            val upDist = hypot(finalChange.position.x - startPos.x, finalChange.position.y - startPos.y)
                            if (upDist <= cancelSlop &&
                                !finalChange.isOutOfBounds(size, extendedTouchPadding)
                            ) {
                                committed = true
                            } else {
                                cancelled = true
                            }
                        } else {
                            cancelled = true
                        }
                        break
                    }
                    if (finalChange.isConsumed) {
                        cancelled = true
                        break
                    }
                }
            } finally {
                repeatJob?.cancel()
                repeatJob = null
                val elapsed = SystemClock.uptimeMillis() - downTimeMs
                val holdRemaining = if (committed && !cancelled) {
                    (minVisualHoldMs - elapsed).coerceAtLeast(0L)
                } else {
                    0L
                }
                startReleaseVisual(
                    holdRemainingMs = holdRemaining,
                    animateOvershoot = committed && !cancelled,
                )
            }

            if (committed && !cancelled && !didLongPressRepeat && latestEnabled) {
                latestHaptic?.let { haptics.performHapticFeedback(it) }
                latestOnClick()
            }
        }
    }

    return this
        .then(semanticsModifier)
        .then(gestureModifier)
        .graphicsLayer {
            val s = scaleAnim.value
            scaleX = s
            scaleY = s
        }
        .drawWithCache {
            val insetPx = haloInset.toPx().coerceIn(0f, size.minDimension * 0.45f)
            val outlineSize = Size(
                width = (size.width - insetPx * 2f).coerceAtLeast(1f),
                height = (size.height - insetPx * 2f).coerceAtLeast(1f),
            )
            val cachedOutline = shape.createOutline(outlineSize, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                val h = haloAnim.value.coerceIn(0f, 1f)
                if (h > 0.004f) {
                    val c = latestHaloColor
                    val drawColor = c.copy(alpha = c.alpha * h)
                    if (insetPx > 0.5f) {
                        translate(left = insetPx, top = insetPx) {
                            drawOutline(outline = cachedOutline, color = drawColor)
                        }
                    } else {
                        drawOutline(outline = cachedOutline, color = drawColor)
                    }
                }
            }
        }
}

/**
 * Optically centered single-line text style for compact pill/capsule buttons & sheet header titles
 * (e.g. 保存 / 创建 / 合并 / 取消).
 * Overrides Material 3's inherited `bodyLarge` `lineHeight = 24.sp` + `Proportional` alignment +
 * Android CJK `includeFontPadding = true`, which otherwise shifts CJK glyphs visibly off vertical center.
 */
fun opticalCenteredButtonTextStyle(
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: androidx.compose.ui.text.font.FontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
): androidx.compose.ui.text.TextStyle = androidx.compose.ui.text.TextStyle(
    fontSize = fontSize,
    lineHeight = fontSize,
    fontWeight = fontWeight,
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
    ),
)
