package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.view.Choreographer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import kotlin.math.sqrt
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffect
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal class Ios27DockElevationRenderCache {
    var cachedSize: Size = Size.Unspecified
    var cachedLayoutDirection: LayoutDirection? = null
    var cachedDensity: Float = -1f
    var cachedShape: Shape? = null
    var cachedCornerPx: Float = -1f
    var outline: Outline? = null
    val clipPath: Path = Path()
    var androidPath: android.graphics.Path? = null
    val insetRimPath: Path = Path()
    var cachedRimStrokePx: Float = -1f
    var hasUniformInsetPath: Boolean = false
    var cachedRimStroke: Stroke? = null
    var ambientBlurPx: Float = -1f
    var ambientPaint: AndroidPaint? = null
    var spotBlurPx: Float = -1f
    var spotPaint: AndroidPaint? = null
    var innerPillBlurPx: Float = -1f
    var innerPillPaint: AndroidPaint? = null

    fun resolveRimStroke(strokeWidthPx: Float): Stroke {
        val existing = cachedRimStroke
        if (existing != null && cachedRimStrokePx == strokeWidthPx) {
            return existing
        }
        return Stroke(width = strokeWidthPx).also {
            cachedRimStroke = it
        }
    }

    fun updateGeometry(
        shape: Shape,
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
        rimStrokePx: Float,
    ) {
        val resolvedCornerPx = (shape as? CornerBasedShape)?.topStart?.toPx(size, density) ?: -1f
        if (cachedSize == size &&
            cachedLayoutDirection == layoutDirection &&
            cachedDensity == density.density &&
            cachedShape == shape &&
            kotlin.math.abs(cachedCornerPx - resolvedCornerPx) <= 0.25f &&
            cachedRimStrokePx == rimStrokePx
        ) {
            return
        }
        val resolvedOutline = shape.createOutline(size, layoutDirection, density)
        outline = resolvedOutline
        clipPath.rewind()
        clipPath.addOutline(resolvedOutline)
        androidPath = clipPath.asAndroidPath()

        insetRimPath.rewind()
        hasUniformInsetPath = false
        if (resolvedOutline is Outline.Rounded && rimStrokePx > 0f) {
            val rr = resolvedOutline.roundRect
            val half = rimStrokePx * 0.5f
            if (rr.width > rimStrokePx && rr.height > rimStrokePx) {
                insetRimPath.addRoundRect(
                    RoundRect(
                        left = rr.left + half,
                        top = rr.top + half,
                        right = rr.right - half,
                        bottom = rr.bottom - half,
                        topLeftCornerRadius = CornerRadius(
                            (rr.topLeftCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.topLeftCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                        topRightCornerRadius = CornerRadius(
                            (rr.topRightCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.topRightCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                        bottomRightCornerRadius = CornerRadius(
                            (rr.bottomRightCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.bottomRightCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                        bottomLeftCornerRadius = CornerRadius(
                            (rr.bottomLeftCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.bottomLeftCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                    ),
                )
                hasUniformInsetPath = true
            }
        }
        cachedSize = size
        cachedLayoutDirection = layoutDirection
        cachedDensity = density.density
        cachedShape = shape
        cachedCornerPx = resolvedCornerPx
        cachedRimStrokePx = rimStrokePx
    }

    fun ensureAmbientPaint(blurPx: Float): AndroidPaint {
        val existing = ambientPaint
        if (existing != null && ambientBlurPx == blurPx) return existing
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        }.also {
            ambientBlurPx = blurPx
            ambientPaint = it
        }
    }

    fun ensureSpotPaint(blurPx: Float): AndroidPaint {
        val existing = spotPaint
        if (existing != null && spotBlurPx == blurPx) return existing
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        }.also {
            spotBlurPx = blurPx
            spotPaint = it
        }
    }

    fun ensureInnerPillPaint(blurPx: Float): AndroidPaint {
        val existing = innerPillPaint
        if (existing != null && innerPillBlurPx == blurPx) return existing
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        }.also {
            innerPillBlurPx = blurPx
            innerPillPaint = it
        }
    }
}

@Composable
internal fun rememberDockOpticalRimBrush(isDark: Boolean): Brush = remember(isDark) {
    if (isDark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.24f),
            0.35f to Color.White.copy(alpha = 0.07f),
            1f to Color.White.copy(alpha = 0.03f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.62f),
            0.36f to Color.Black.copy(alpha = 0.045f),
            1f to Color.Black.copy(alpha = 0.075f),
        )
    }
}

private fun DrawScope.drawNativeOutlineShadowPass(
    cache: Ios27DockElevationRenderCache,
    dy: Float,
    spreadX: Float,
    paint: AndroidPaint,
    nativeCanvas: android.graphics.Canvas,
) {
    val resolvedOutline = cache.outline
    if (resolvedOutline is Outline.Rounded) {
        val rr = resolvedOutline.roundRect
        val tlx = rr.topLeftCornerRadius.x
        val sameRadii = tlx == rr.topLeftCornerRadius.y &&
            tlx == rr.topRightCornerRadius.x &&
            tlx == rr.topRightCornerRadius.y &&
            tlx == rr.bottomLeftCornerRadius.x &&
            tlx == rr.bottomLeftCornerRadius.y &&
            tlx == rr.bottomRightCornerRadius.x &&
            tlx == rr.bottomRightCornerRadius.y
        if (sameRadii) {
            nativeCanvas.drawRoundRect(
                rr.left - spreadX,
                rr.top + dy,
                rr.right + spreadX,
                rr.bottom + dy,
                tlx,
                tlx,
                paint,
            )
            return
        }
    }
    val androidPath = cache.androidPath ?: return
    nativeCanvas.save()
    nativeCanvas.translate(0f, dy)
    nativeCanvas.drawPath(androidPath, paint)
    nativeCanvas.restore()
}

internal fun DrawScope.drawIos27DockOuterShadows(
    cache: Ios27DockElevationRenderCache,
    shape: Shape,
    isDark: Boolean,
    shadowScale: Float,
) {
    val scale = shadowScale.coerceIn(0f, 1.5f)
    if (scale <= 0.004f || size.width <= 1f || size.height <= 1f) return
    val nativeCanvas = drawContext.canvas.nativeCanvas
    if (!nativeCanvas.isHardwareAccelerated) return

    val rimStrokePx = 0.65.dp.toPx()
    cache.updateGeometry(shape, size, layoutDirection, this, rimStrokePx)

    val ambientBlurPx = (if (isDark) 12.dp else 14.dp).toPx()
    val spotBlurPx = (if (isDark) 4.dp else 5.dp).toPx()
    val ambientPaint = cache.ensureAmbientPaint(ambientBlurPx)
    val spotPaint = cache.ensureSpotPaint(spotBlurPx)

    val ambientAlpha = (if (isDark) 0.20f else 0.065f) * scale
    val spotAlpha = (if (isDark) 0.14f else 0.045f) * scale
    ambientPaint.color = android.graphics.Color.argb((ambientAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)
    spotPaint.color = android.graphics.Color.argb((spotAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)

    val ambientDy = (if (isDark) 3.5.dp else 4.dp).toPx()
    val spotDy = (if (isDark) 1.dp else 1.5.dp).toPx()
    val ambientSpreadX = (if (isDark) 0.5.dp else 1.dp).toPx()

    clipPath(cache.clipPath, clipOp = ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val hwCanvas = canvas.nativeCanvas
            drawNativeOutlineShadowPass(cache, ambientDy, ambientSpreadX, ambientPaint, hwCanvas)
            drawNativeOutlineShadowPass(cache, spotDy, 0f, spotPaint, hwCanvas)
        }
    }
}

internal fun DrawScope.drawIos27DockOpticalRim(
    cache: Ios27DockElevationRenderCache,
    shape: Shape,
    rimBrush: Brush,
    rimAlpha: Float = 1f,
) {
    val alpha = rimAlpha.coerceIn(0f, 1f)
    if (alpha <= 0.004f || size.width <= 2f || size.height <= 2f) return
    val rimStrokePx = 0.65.dp.toPx()
    val stroke = cache.resolveRimStroke(rimStrokePx)
    cache.updateGeometry(shape, size, layoutDirection, this, rimStrokePx)
    if (cache.hasUniformInsetPath) {
        drawPath(
            path = cache.insetRimPath,
            brush = rimBrush,
            alpha = alpha,
            style = stroke,
        )
    } else {
        val outline = cache.outline ?: return
        clipPath(cache.clipPath) {
            drawOutline(
                outline = outline,
                brush = rimBrush,
                alpha = alpha,
                style = stroke,
            )
        }
    }
}

private fun DrawScope.drawIos27InnerPillRestingShadow(
    cache: Ios27DockElevationRenderCache,
    shape: Shape,
    isDark: Boolean,
    shadowScale: Float,
) {
    val scale = shadowScale.coerceIn(0f, 1.5f)
    if (scale <= 0.004f || size.width <= 1f || size.height <= 1f) return
    val nativeCanvas = drawContext.canvas.nativeCanvas
    if (!nativeCanvas.isHardwareAccelerated) return

    cache.updateGeometry(shape, size, layoutDirection, this, 0f)
    val paint = cache.ensureInnerPillPaint(3.5.dp.toPx())
    val restAlpha = (if (isDark) 0.18f else 0.055f) * scale
    paint.color = android.graphics.Color.argb((restAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)
    val dy = 1.dp.toPx()

    clipPath(cache.clipPath, clipOp = ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            drawNativeOutlineShadowPass(cache, dy, 0f, paint, canvas.nativeCanvas)
        }
    }
}

/**
 * Resolves the milky frosted surface tint shared with `FlClashNavigationDock`
 * (`0xFFECEDF3` clarity-modulated frost in Light Mode, deep specular `ios27ChromeTint` in Dark Mode).
 */
@Composable
fun ios27DockMilkyTintColor(
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
): Color {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    return if (!isDark) {
        Color(0xFFECEDF3).copy(alpha = (0.64f + blur * 0.28f).coerceIn(0.62f, 0.94f))
    } else {
        val baseTintAlpha = ios27BaseTintAlpha(blur, isDark = true)
        ios27ChromeTint(baseTintAlpha, isDark = true)
    }
}

/**
 * Resolves the lifted resting inner capsule color shared with `FlClashNavigationDock`'s
 * selected lens (`Color.White` milky capsule in Light Mode, luminous ice frost in Dark Mode).
 */
@Composable
fun ios27DockRestingPillColor(
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
): Color {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    return if (!isDark) {
        Color.White.copy(alpha = (0.80f + blur * 0.16f).coerceIn(0.80f, 0.96f))
    } else {
        Color(0xFFF0F2FA).copy(alpha = (0.12f + blur * 0.24f).coerceIn(0.12f, 0.38f))
    }
}

/**
 * Reusable 3D frosted Dock-style card/container surface replicating `FlClashNavigationDock`:
 * milky `0xFFECEDF3` frost + `ClipOp.Difference` two-tier ambient & spot outer shadows +
 * `0.65.dp` top-bright vertical optical rim in Light Mode, and deep specular frost in Dark Mode.
 */
@Composable
fun Modifier.ios27ElevatedDockSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    shadowScale: Float = 1f,
    isInteractive: Boolean = false,
    interactionSource: InteractionSource? = null,
    showFingerHighlight: Boolean = isInteractive,
    tintOverride: Color = Color.Unspecified,
): Modifier {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val effectiveBackdrop = if (powerSave) null else backdrop
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val effectiveTint = when {
        tintOverride.isSpecified -> tintOverride
        effectiveBackdrop != null -> ios27DockMilkyTintColor(palette = palette, style = style)
        isDark -> Color(0xFF262832).copy(alpha = (0.78f + blur * 0.14f).coerceIn(0.76f, 0.92f))
        else -> Color(0xFFECEDF3).copy(alpha = (0.84f + blur * 0.10f).coerceIn(0.84f, 0.95f))
    }
    val glassShape: CornerBasedShape = (shape as? CornerBasedShape)
        ?: if (shape == RectangleShape) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp)
    val shadowCache = remember { Ios27DockElevationRenderCache() }
    val rimCache = remember { Ios27DockElevationRenderCache() }
    val rimBrush = rememberDockOpticalRimBrush(isDark = isDark)
    val spotlightModifier = if (showFingerHighlight && !powerSave) {
        Modifier.vitroFingerSpotlight(
            shape = shape,
            accentColor = palette.primary,
            isDarkSurface = isDark,
            enabled = true,
        )
    } else {
        Modifier
    }

    return this
        .drawBehind {
            if (!powerSave && shadowScale > 0.004f) {
                drawIos27DockOuterShadows(
                    cache = shadowCache,
                    shape = shape,
                    isDark = isDark,
                    shadowScale = shadowScale,
                )
            }
        }
        .ios27GlassSurface(
            shape = glassShape,
            palette = palette,
            style = style,
            variant = Ios27GlassVariant.Chrome,
            backdrop = effectiveBackdrop,
            tintOverride = effectiveTint,
            isInteractive = isInteractive,
            interactionSource = interactionSource,
            showContrastBorder = false,
            shadowScale = 0f,
            showFingerHighlight = false,
        )
        .drawBehind {
            drawIos27DockOpticalRim(
                cache = rimCache,
                shape = shape,
                rimBrush = rimBrush,
                rimAlpha = 1f,
            )
        }
        .then(spotlightModifier)
}

/**
 * Lifted inner active capsule matching `FlClashNavigationDock`'s selected pill:
 * resting outer `ClipOp.Difference` drop shadow, bright `Color.White` / dark frost fill, and hairline edge.
 */
@Composable
fun Modifier.ios27LiftedInnerPillSurface(
    shape: Shape = CircleShape,
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
    lifted: Boolean = true,
    shadowScale: Float = 1f,
    tintOverride: Color = Color.Unspecified,
): Modifier {
    if (!lifted) return this
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val clampedShadow = shadowScale.coerceIn(0f, 1.5f)
    val fillColor = if (tintOverride.isSpecified) {
        tintOverride
    } else {
        ios27DockRestingPillColor(palette = palette, style = style)
    }
    val edgeColor = if (isDark) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }
    val shadowCache = remember { Ios27DockElevationRenderCache() }
    return this
        .drawBehind {
            if (!powerSave && clampedShadow > 0.004f) {
                drawIos27InnerPillRestingShadow(
                    cache = shadowCache,
                    shape = shape,
                    isDark = isDark,
                    shadowScale = clampedShadow,
                )
            }
        }
        .clip(shape)
        .background(color = fillColor, shape = shape)
        .border(width = 0.5.dp, color = edgeColor, shape = shape)
}

/**
 * Android 13+ 原版 FlClash `liquid_glass.frag` 屏幕级双纹理球面折射与中心漫射着色器：
 * - 采样与屏幕坐标 1:1 对齐的 `uSharp` 与 `uHaze`，绝无任何图像拉伸或边缘钳制紫框；
 * - 中心区域（inset > uBevel）：融合统一的 `uTint` 与 `uHaze`，保证 5 大组件背景色调完全统一、文字极高可读性；
 * - 四周曲面倒角（0 < inset <= uBevel）：按球面透镜曲率 `depth = uRefraction * (1 - sqrt(1 - rise^2))`
 *   弯曲采样 `uSharp(screenPt + shift ± part)`，叠加左右曲率暗角 `EndShade`、上下高光带 `Rim Shine`、
 *   对角圆角高光弧 `ShineAround`、触控流光 `uGlow` 与 `0.85px` 亚像素玻璃亮边 `Hairline`。
 */
private const val AGSL_IOS26_SCREEN_REFRACT_SHADER = """
uniform shader uSharp;
uniform shader uHaze;
uniform float uHasBackdrop;
uniform float2 uSize;
uniform float2 uCardOrigin;
uniform float2 uScreenSize;
uniform float2 uSharpDim;
uniform float2 uHazeDim;
uniform float uCornerRadius;
uniform float uBevel;
uniform float uRefraction;
uniform half4 uTint;
uniform float uSaturation;
uniform float uContrast;
uniform float uRimStrength;
uniform float uHairline;
uniform float uEndShade;
uniform float uIsDark;
uniform float2 uGlowCenter;
uniform float uGlowReach;
uniform float uGlowStrength;
uniform float uDispersion;
uniform float uEnableFrost;
uniform float uLightCoverWaterfall;
uniform float uLightCoverSolid;

const float3 kLuma = float3(0.2126, 0.7152, 0.0722);
const float kLine = 1.8;
const float kLineCap = 0.298;
const float kRimTail = 12.0;

float roundedBoxDistance(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 m = max(q, 0.0);
    float corner = (m.x <= 0.0 && m.y <= 0.0) ? 0.0 : pow(pow(m.x, 4.0) + pow(m.y, 4.0), 0.25);
    return corner + min(max(q.x, q.y), 0.0) - radius;
}

float2 roundedBoxNormal(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 softQ = max(q, float2(0.0));
    float2 q3 = softQ * softQ * softQ;
    float lenQ3 = length(q3);
    float2 n;
    if (lenQ3 > 1e-4) {
        n = q3 / lenQ3;
    } else {
        float diff = q.x - q.y;
        float w = smoothstep(-4.0, 4.0, diff);
        n = normalize(mix(float2(0.0, 1.0), float2(1.0, 0.0), w));
    }
    return n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

half4 sampleSharpScreen(float2 screenPt) {
    float2 uv = clamp(screenPt / max(uScreenSize, float2(1.0)), float2(0.005), float2(0.995));
    float2 texPt = uv * uSharpDim;
    // 亚像素级 (±0.34 纹素半径) 5x 旋转网格超采样抗锯齿 (5x RGSS MSAA)：
    // 仅平滑亚像素斜边台阶，0 模糊、100% 保留玻璃内书籍封面的锐利细节！
    float2 o1 = float2(0.34, 0.14);
    float2 o2 = float2(-0.14, 0.34);
    half4 c0 = uSharp.eval(texPt) * 0.44;
    half4 c1 = (
        uSharp.eval(texPt + o1) +
        uSharp.eval(texPt - o1) +
        uSharp.eval(texPt + o2) +
        uSharp.eval(texPt - o2)
    ) * 0.14;
    return c0 + c1;
}

half4 sampleHazeScreen(float2 screenPt) {
    float2 uv = clamp(screenPt / max(uScreenSize, float2(1.0)), float2(0.005), float2(0.995));
    float2 texPt = uv * uHazeDim;
    // 低分辨率磨砂纹理放大时用 4 点帐篷采样，消除双线性放大的菱形棱纹，保证磨砂面如奶油般平滑
    float2 d1 = float2(0.5, 0.5);
    float2 d2 = float2(-0.5, 0.5);
    return (
        uHaze.eval(texPt + d1) +
        uHaze.eval(texPt - d1) +
        uHaze.eval(texPt + d2) +
        uHaze.eval(texPt - d2)
    ) * 0.25;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float halfMinor = min(halfSize.x, halfSize.y);
    float radius = min(uCornerRadius, halfMinor);
    float2 centered = fragCoord - halfSize;
    float dist = roundedBoxDistance(centered, halfSize, radius);
    if (dist > 0.5) {
        return half4(0.0);
    }

    float inset = max(-dist, 0.0);
    float bevel = max(min(uBevel, min(radius * 0.92, halfMinor * 0.5)), 1.0);
    float2 normal = roundedBoxNormal(centered, halfSize, max(radius, bevel * 1.05));
    float rise = 1.0 - clamp(inset / bevel, 0.0, 1.0);

    // 1. 1:1 FlClash liquid_glass.frag 球面透镜边缘折射（严格限制在 bevel <= 0.92 * radius 内，彻底消除 45° 对角线跳变与内框断层）
    float depth = min(uRefraction, halfMinor) * (1.0 - sqrt(max(1.0 - rise * rise, 0.0)));
    float2 shift = -normal * depth;

    float3 glass;
    float coverage;
    float screenYRatio = clamp((uCardOrigin.y + fragCoord.y) / max(uScreenSize.y, 1.0), 0.0, 1.0);
    float lowerSolidZone = smoothstep(0.42, 0.53, screenYRatio);
    float waterfallZone = 1.0 - lowerSolidZone;
    float edgeBehindLuma = uIsDark > 0.5 ? 0.12 : mix(0.45, 0.95, lowerSolidZone);

    if (uHasBackdrop > 0.5) {
        float2 refractPt = uCardOrigin + fragCoord + shift;
        half4 base = sampleSharpScreen(refractPt);

        // 仅在瀑布流可见区或触控抬起时施加棱镜色散，避免在底部纯色渐隐区（红圈区域）放大暗部残余色偏造成闪烁
        float effectiveDisp = uDispersion * mix(0.25, 1.0, waterfallZone);
        if (effectiveDisp > 0.05 && inset < bevel * 0.85) {
            float2 part = normal.yx * 0.50 * effectiveDisp
                * (0.60 + 0.40 * abs(normal.y) * max(1.0 - inset / (bevel * 0.65), 0.0))
                * (1.0 - smoothstep(bevel * 0.55, bevel * 0.85, inset));
            half4 redS = sampleSharpScreen(refractPt + part);
            half4 blueS = sampleSharpScreen(refractPt - part);
            base = half4(redS.r, base.g, blueS.b, 1.0);
        }

        // 双通道液态磨砂光学架构 (Dual-Channel Liquid Frosted Glass):
        // 通道 1 (边缘曲面 Bevel): 锐利折射 (uSharp) + 球面透镜偏转 (shift) + 棱镜色散 (dispersion)
        // 通道 2 (内部核心 Core): 柔和高斯磨砂漫射 (uHaze) + 动态底色融合，确保深浅色模式下文字极高对比度
        float bevelLens = rise * rise;
        float3 sharpRgb = float3(base.rgb);
        float3 hazeRgb = float3(sampleHazeScreen(refractPt).rgb);
        float frostFactor = uEnableFrost > 0.5 ? (1.0 - bevelLens) : 0.0;
        float3 mixedRgb = mix(sharpRgb, hazeRgb, frostFactor);
        float luma = dot(mixedRgb, kLuma);

        // 在暗部渐隐区平滑收束饱和度增益，防止刚进入底部渐隐区的暗淡封面被高倍饱和度放大而闪烁
        float lumaActivity = uIsDark > 0.5 ? smoothstep(0.03, 0.18, luma) : 1.0;
        float satBoost = mix(1.0, (uIsDark > 0.5 ? uSaturation : 1.42) + 0.22 * bevelLens, lumaActivity);
        float3 color = clamp(mix(float3(luma), mixedRgb, satBoost), float3(0.0), float3(1.0));
        // 左右曲率暗角仅用于深色模式；浅色模式下它会在卡片左右边缘压出一圈灰黑脏边
        if (uIsDark > 0.5) {
            color *= 1.0 - uEndShade * abs(normal.x) * exp(-inset / 6.0);
        }

        // 浅色模式：磨砂 + 白色柔光底色（瀑布流区 62% / 白底区 74%）；深色模式：磨砂 + 熏黑底色。
        // 磨砂已抹平封面的明暗细节，底色无需再压到 90% 也能保证可读性；曲面倒角处适度减薄，维持玻璃立体感。
        float3 targetTint = float3(uTint.rgb);
        float baseCover;
        float bevelClearFactor;
        if (uIsDark < 0.5) {
            targetTint = float3(0.975, 0.978, 0.988);
            baseCover = mix(uLightCoverWaterfall, uLightCoverSolid, lowerSolidZone);
            // 瀑布流区按「暗背景」处理 ⇒ 外沿用白色亮边而非深色描边；仅白底区使用浅灰微轮廓边
            edgeBehindLuma = mix(0.40, 0.95, lowerSolidZone);
            bevelClearFactor = uEnableFrost > 0.5 ? 0.08 : mix(0.12, 0.22, waterfallZone);
        } else {
            baseCover = mix(0.54, 0.52, lowerSolidZone);
            edgeBehindLuma = 0.12;
            bevelClearFactor = mix(0.24, 0.52, waterfallZone * lumaActivity);
        }

        float cover = baseCover * (1.0 - bevelClearFactor * bevelLens);
        coverage = 1.0;
        glass = color * (1.0 - cover) + targetTint * cover;
    } else {
        glass = float3(uTint.rgb);
        coverage = float(uTint.a);
    }

    // 2. FlClash LiquidGlassStyle.pill 上下边缘镜面高光折射带（仅限 1.6px 窄带，不向卡片内部扩散白光）
    float facing = normal.y * normal.y;
    float rimBand = clamp(1.0 - max(inset - 0.67, 0.0) / 1.6, 0.0, 1.0);
    float shine = min(uRimStrength * facing * rimBand * 0.36, 1.0);
    glass += (float3(coverage) - glass) * shine;

    // 3. iOS 26/27 背景自适应微细玻璃轮廓边
    float line = clamp((1.18 - inset) + 0.5, 0.0, 1.0);
    float brightRimBg = smoothstep(0.64, 0.86, edgeBehindLuma);
    float3 darkBgRim = mix(glass, float3(1.0), clamp(line * uHairline * 0.68, 0.0, 1.0));
    float3 lightBgRim = mix(glass, float3(0.08, 0.09, 0.13), clamp(line * 0.13, 0.0, 1.0));
    glass = mix(darkBgRim, lightBgRim, brightRimBg);

    // 3. 触控流光 (LiquidGlassGlow)
    if (uGlowStrength > 0.001) {
        float2 toGlow = fragCoord - uGlowCenter;
        float reach2 = max(uGlowReach * uGlowReach, 1.0);
        float glow = uGlowStrength * mix(exp(-dot(toGlow, toGlow) / reach2), 1.0, 0.55);
        glass = min(glass + float3(glow), float3(1.0));
    }

    return half4(half3(min(glass, float3(coverage))), half(coverage));
}
"""

/**
 * 1:1 对应 FlClash `LiquidGlassStyle.pill` 的基底色（Light: 0x93F4F4F4 = 57.6% alpha, Dark: 48% alpha）：
 * 配合 shader 内部的 5 点自适应对比度（clash）与 2.1x 饱和度漫射，既通透折射又保证文字清晰！
 */
fun unifiedLiquidGlassTint(isLight: Boolean, alphaOverride: Float? = null): Color {
    return if (isLight) {
        Color(0xFFF4F4F4).copy(alpha = alphaOverride ?: 0.78f)
    } else {
        Color(0xFF181920).copy(alpha = alphaOverride ?: 0.52f)
    }
}

private val dummy1x1Bitmap: Bitmap by lazy {
    Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.TRANSPARENT)
    }
}

private val dummy1x1Shader: BitmapShader by lazy {
    BitmapShader(dummy1x1Bitmap, AndroidShader.TileMode.CLAMP, AndroidShader.TileMode.CLAMP)
}

/**
 * 1:1 屏幕坐标对齐的 iOS 26 / FlClash 双区光学液态玻璃卡片修饰符：
 * - 自动读取 `LocalLiquidGlassBackdrop` 中与屏幕 1:1 对齐的合成背景双纹理（直接复用缓存的 BitmapShader，零对象分配）；
 * - 中心阅读区保持丝滑高对比度磨砂，外圈 24dp 曲面倒角实时折射流转正下方的冷暖色带光影；
 * - 边框与底部 Dock 完全统一为全周均匀的 1.15px 亚像素微细玻璃边！
 */
@Composable
fun Modifier.liquidGlassCard(
    palette: AppPalette,
    cornerRadius: Dp = 22.dp,
    backdropBook: BookEntry? = null,
    localBackdropMode: Boolean = false,
    tintAlphaOverride: Float? = null,
    refractionDp: Dp = 36.dp,
    bevelDp: Dp = 18.dp,
    dispersion: Float = 0f,
    originOverride: Offset? = null,
    dragOffsetPx: Offset = Offset.Zero,
    glowCenterPx: Offset? = null,
    glowStrength: Float = 0f,
): Modifier {
    val isLight = palette.isLight
    val baseTint = unifiedLiquidGlassTint(isLight, tintAlphaOverride)
    val backdrop = LocalLiquidGlassBackdrop.current
    val powerSave = LocalPowerSaveMode.current
    var cardOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val agslShader = remember(powerSave) {
        if (!powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(AGSL_IOS26_SCREEN_REFRACT_SHADER)
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val reusableAgslPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val outerClipPath = remember { Path() }
    val fallbackCardPath = remember { Path() }
    val density = LocalDensity.current
    val shadowBlurPx = with(density) { 6.5.dp.toPx() }
    val reusableShadowPaint = remember(shadowBlurPx, powerSave) {
        if (powerSave) {
            null
        } else {
            AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }
    }

    return this
        .then(
            if (originOverride == null) {
                Modifier.onGloballyPositioned { coords ->
                    cardOriginInRoot = coords.positionInRoot()
                }
            } else {
                Modifier
            }
        )
        .drawWithContent {
            val w = size.width
            val h = size.height
            val rPx = cornerRadius.toPx().coerceAtMost(min(w, h) * 0.5f)
            val bevelPx = bevelDp.toPx().coerceAtMost(min(w, h) * 0.45f)
            val refractionPx = refractionDp.toPx()
            val cr = CornerRadius(rPx, rPx)
            val effectiveOrigin = (originOverride ?: cardOriginInRoot) + dragOffsetPx
            val effectiveGlowCenter = glowCenterPx ?: Offset(w * 0.35f, h * 0.18f)
            val effectiveGlowStrength = if (glowStrength > 0.001f) glowStrength else 0f

            // 0. 硬件加速画布下绘制 iOS 26/27 卡片外沿微環境悬浮投影（裁切在圆角矩形外，绝不污染半透明玻璃内部）
            if (!powerSave &&
                reusableShadowPaint != null &&
                w > 0f &&
                h > 0f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                outerClipPath.reset()
                outerClipPath.addRoundRect(RoundRect(Rect(0f, 0f, w, h), cr))
                clipPath(outerClipPath, clipOp = ClipOp.Difference) {
                    drawIntoCanvas { canvas ->
                        val shadowAlpha = if (isLight) 0.04f else 0.20f
                        reusableShadowPaint.color = android.graphics.Color.argb(
                            (shadowAlpha * 255).toInt().coerceIn(0, 255),
                            0,
                            0,
                            0,
                        )
                        val shadowDy = 2.5.dp.toPx()
                        canvas.nativeCanvas.drawRoundRect(
                            0f,
                            shadowDy,
                            w,
                            h + shadowDy,
                            rPx,
                            rPx,
                            reusableShadowPaint,
                        )
                    }
                }
            }

            // 1. 绘制液态玻璃基底（Android 13+ 使用 AGSL 1:1 屏幕坐标折射 + Haze 漫射着色器）
            if (!powerSave &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                agslShader != null &&
                w > 0f &&
                h > 0f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                if (backdrop != null) {
                    val isUpperWaterfallCard = effectiveOrigin.y < backdrop.screenHeightPx * 0.60f
                    val dynamicFrame = if (isUpperWaterfallCard) backdrop.dynamicFrameProvider?.invoke() else null
                    val sharpBmp = dynamicFrame?.bitmap ?: backdrop.sharpScreenBitmap
                    val sharpShader = dynamicFrame?.shader ?: backdrop.sharpShader
                    val hazeBmp = dynamicFrame?.hazeBitmap ?: dynamicFrame?.bitmap ?: backdrop.hazeScreenBitmap
                    val hazeShader = dynamicFrame?.hazeShader ?: dynamicFrame?.shader ?: backdrop.hazeShader
                    agslShader.setInputShader("uSharp", sharpShader)
                    agslShader.setInputShader("uHaze", hazeShader)
                    agslShader.setFloatUniform("uHasBackdrop", 1f)
                    agslShader.setFloatUniform("uScreenSize", backdrop.screenWidthPx, backdrop.screenHeightPx)
                    agslShader.setFloatUniform("uSharpDim", sharpBmp.width.toFloat(), sharpBmp.height.toFloat())
                    agslShader.setFloatUniform("uHazeDim", hazeBmp.width.toFloat(), hazeBmp.height.toFloat())
                } else {
                    agslShader.setInputShader("uSharp", dummy1x1Shader)
                    agslShader.setInputShader("uHaze", dummy1x1Shader)
                    agslShader.setFloatUniform("uHasBackdrop", 0f)
                    agslShader.setFloatUniform("uScreenSize", max(w, 1f), max(h, 1f))
                    agslShader.setFloatUniform("uSharpDim", 1f, 1f)
                    agslShader.setFloatUniform("uHazeDim", 1f, 1f)
                }

                agslShader.setFloatUniform("uSize", w, h)
                agslShader.setFloatUniform("uCardOrigin", effectiveOrigin.x, effectiveOrigin.y)
                agslShader.setFloatUniform("uCornerRadius", rPx)
                agslShader.setFloatUniform("uBevel", bevelPx)
                agslShader.setFloatUniform("uRefraction", refractionPx)
                agslShader.setFloatUniform(
                    "uTint",
                    baseTint.red,
                    baseTint.green,
                    baseTint.blue,
                    baseTint.alpha,
                )
                agslShader.setFloatUniform("uSaturation", if (isLight) 1.85f else 1.75f)
                agslShader.setFloatUniform("uContrast", 0.72f)
                agslShader.setFloatUniform("uRimStrength", if (isLight) 0.45f else 0.32f)
                agslShader.setFloatUniform("uHairline", 0.34f)
                agslShader.setFloatUniform("uEndShade", if (isLight) 0.035f else 0.05f)
                agslShader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
                agslShader.setFloatUniform("uGlowCenter", effectiveGlowCenter.x, effectiveGlowCenter.y)
                agslShader.setFloatUniform("uGlowReach", max(w, h) * 0.55f)
                agslShader.setFloatUniform("uGlowStrength", effectiveGlowStrength)
                agslShader.setFloatUniform("uDispersion", dispersion)
                agslShader.setFloatUniform("uEnableFrost", if (LiquidGlassConfig.ENABLE_LIGHT_MODE_FROST) 1f else 0f)
                agslShader.setFloatUniform("uLightCoverWaterfall", LiquidGlassConfig.lightCoverWaterfall)
                agslShader.setFloatUniform("uLightCoverSolid", LiquidGlassConfig.lightCoverSolid)

                drawIntoCanvas { canvas ->
                    reusableAgslPaint.shader = agslShader
                    canvas.nativeCanvas.drawRoundRect(0f, 0f, w, h, rPx, rPx, reusableAgslPaint)
                }
            } else if (w > 0f && h > 0f) {
                // Android 12 或软件截屏画布的双区光学玻璃模拟（省电模式降级为纯色轻质磨砂面板）
                if (!powerSave && backdrop != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    fallbackCardPath.reset()
                    fallbackCardPath.addRoundRect(RoundRect(Rect(0f, 0f, w, h), cr))
                    clipPath(fallbackCardPath) {
                        val sharpBmp = backdrop.sharpScreenBitmap
                        val hazeBmp = backdrop.hazeScreenBitmap
                        val sw = backdrop.screenWidthPx.coerceAtLeast(1f)
                        val sh = backdrop.screenHeightPx.coerceAtLeast(1f)

                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            val satFilter = android.graphics.ColorMatrixColorFilter(
                                android.graphics.ColorMatrix().apply {
                                    setSaturation(if (isLight) 1.65f else 1.55f)
                                }
                            )

                            // 1a) 中心阅读区采样丝滑 Haze 纹理
                            val hazeMatrix = AndroidMatrix().apply {
                                setScale(
                                    sw / hazeBmp.width.toFloat().coerceAtLeast(1f),
                                    sh / hazeBmp.height.toFloat().coerceAtLeast(1f),
                                )
                                postTranslate(-effectiveOrigin.x, -effectiveOrigin.y)
                            }
                            val hazePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
                                colorFilter = satFilter
                                shader = backdrop.hazeShader.apply { setLocalMatrix(hazeMatrix) }
                            }
                            nc.drawRoundRect(0f, 0f, w, h, rPx, rPx, hazePaint)
                            drawRoundRect(color = baseTint, cornerRadius = cr)

                            // 1b) 外圈倒角向内弯曲折射 Sharp 色带
                            val refractMatrix = AndroidMatrix().apply {
                                setScale(
                                    sw / sharpBmp.width.toFloat().coerceAtLeast(1f),
                                    sh / sharpBmp.height.toFloat().coerceAtLeast(1f),
                                )
                                postTranslate(-effectiveOrigin.x, -effectiveOrigin.y)
                                postScale(1.15f, 1.15f, w * 0.5f, h * 0.5f)
                            }
                            val refractPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
                                style = AndroidPaint.Style.STROKE
                                strokeWidth = 18.dp.toPx()
                                alpha = if (isLight) 150 else 135
                                colorFilter = satFilter
                                shader = backdrop.sharpShader.apply { setLocalMatrix(refractMatrix) }
                            }
                            nc.drawRoundRect(0f, 0f, w, h, rPx, rPx, refractPaint)
                        }
                    }
                } else {
                    drawRoundRect(color = baseTint, cornerRadius = cr)
                }

                val strokeW = 0.6.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = if (isLight) 0.18f else 0.08f),
                    topLeft = Offset(strokeW * 0.5f, strokeW * 0.5f),
                    size = Size(w - strokeW, h - strokeW),
                    cornerRadius = cr,
                    style = Stroke(width = strokeW),
                )
            }

            // 2. 绘制卡片内部内容（不再叠加多余的对角线渐变描边，保持与图5 Dock 完全一致的干净均匀细边！）
            drawContent()
        }
}

/**
 * 为大卡片（「本周累计阅读」、「在读书籍大卡」）及横向列表卡片（「最近阅读」）提供与日夜按钮 / Dock 同源的 120Hz 液态水滴形变物理：
 * - 按压瞬间液态膨胀（`1.046x` / `1.055x`）并联动增强倒角折射与棱镜色散；
 * - 拖动时根据拉力方向动态移动反向缩放锚点（`transformOrigin`），产生高达 `8.5%` 的顺向拉伸与 `4.2%` 的正交体积守恒挤压；
 * - 松手回弹时触发速度耦合的 `jellySpring` 果冻弹性振荡，彻底消除刚体平移的割裂感！
 */
@Composable
fun Modifier.liquidGlassInteractiveCard(
    palette: AppPalette,
    cornerRadius: Dp = 22.dp,
    maxPullDp: Dp = 18.dp,
    pressScaleTarget: Float = 1.046f,
    stretchRatio: Float = 0.085f,
    verticalOnly: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)

    val offsetX = remember { SimpleSpring(0f) }
    val offsetY = remember { SimpleSpring(0f) }
    val pressScale = remember { SimpleSpring(1f) }
    val lift = remember { SimpleSpring(0f) }
    val jellyX = remember { SimpleSpring(0f) }
    val jellyY = remember { SimpleSpring(0f) }
    val glowAlpha = remember { SimpleSpring(0f) }
    var glowCenter by remember { mutableStateOf<Offset?>(null) }
    var layoutOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val maxPullPx = with(density) { maxPullDp.toPx() }
    val clickThresholdPx = with(density) { 28.dp.toPx() }
    val choreographer = remember { Choreographer.getInstance() }
    var loopRunning by remember { mutableStateOf(false) }
    var lastNanos by remember { mutableStateOf(0L) }

    val frameCallback = remember(maxPullPx) {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (lastNanos == 0L) 0.008f else ((frameTimeNanos - lastNanos) / 1_000_000_000.0).toFloat()
                lastNanos = frameTimeNanos
                offsetX.step(dt)
                offsetY.step(dt)
                pressScale.step(dt)
                lift.step(dt)
                jellyX.step(dt)
                jellyY.step(dt)
                glowAlpha.step(dt)

                // 当位置弹簧运动时，根据回弹/拖拽速度耦合驱动果冻弹性形变振荡
                if (offsetX.isActive || offsetY.isActive) {
                    val vxNorm = (abs(offsetX.velocity) / (maxPullPx * 10f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val vyNorm = (abs(offsetY.velocity) / (maxPullPx * 10f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val jxTarget = vxNorm * 0.045f
                    val jyTarget = vyNorm * 0.045f
                    if (abs(jxTarget - jellyX.target) > 0.003f) {
                        jellyX.springTo(jxTarget, durationMs = 360, bounce = 0.36)
                    }
                    if (abs(jyTarget - jellyY.target) > 0.003f) {
                        jellyY.springTo(jyTarget, durationMs = 360, bounce = 0.36)
                    }
                } else if (jellyX.target != 0f || jellyY.target != 0f) {
                    jellyX.springTo(0f, durationMs = 420, bounce = 0.38)
                    jellyY.springTo(0f, durationMs = 420, bounce = 0.38)
                }

                val anyActive = offsetX.isActive || offsetY.isActive || pressScale.isActive ||
                    lift.isActive || jellyX.isActive || jellyY.isActive || glowAlpha.isActive
                if (anyActive) {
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

    return this
        .onGloballyPositioned { coords ->
            layoutOriginInRoot = coords.positionInRoot()
        }
        .pointerInput(verticalOnly, maxPullPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                var pointerId = down.id
                var lastRawDx = 0f
                var lastRawDy = 0f
                var handedOffToHorizontalScroll = false
                var committed = true

                glowCenter = startPos
                pressScale.springTo(pressScaleTarget, durationMs = 190, bounce = 0.25)
                lift.springTo(1f, durationMs = 190, bounce = 0.18)
                glowAlpha.springTo(0.08f, durationMs = 140, bounce = 0.0)
                ensureSpringLoop()

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        committed = change != null
                        break
                    }
                    pointerId = change.id
                    glowCenter = change.position
                    lastRawDx = change.position.x - startPos.x
                    lastRawDy = change.position.y - startPos.y

                    if (verticalOnly) {
                        if (!handedOffToHorizontalScroll &&
                            abs(lastRawDx) > viewConfiguration.touchSlop * 1.15f &&
                            abs(lastRawDx) > abs(lastRawDy) * 1.15f
                        ) {
                            handedOffToHorizontalScroll = true
                            offsetY.springTo(0f, durationMs = 300, bounce = 0.26)
                            pressScale.springTo(1f, durationMs = 260, bounce = 0.20)
                            lift.springTo(0f, durationMs = 260, bounce = 0.12)
                            glowAlpha.springTo(0f, durationMs = 240, bounce = 0.0)
                            ensureSpringLoop()
                        }
                        if (!handedOffToHorizontalScroll) {
                            val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                            offsetY.springTo(pulledY, durationMs = 65, bounce = 0.0)
                            ensureSpringLoop()
                            if (abs(lastRawDy) > viewConfiguration.touchSlop * 0.8f) {
                                change.consume()
                            }
                        }
                    } else {
                        val pulledX = rubberBand2D(lastRawDx, maxPullPx)
                        val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                        offsetX.springTo(pulledX, durationMs = 65, bounce = 0.0)
                        offsetY.springTo(pulledY, durationMs = 65, bounce = 0.0)
                        ensureSpringLoop()
                        change.consume()
                    }
                }

                val rawDist = hypot(lastRawDx, lastRawDy)
                offsetX.springTo(0f, durationMs = 430, bounce = 0.34)
                offsetY.springTo(0f, durationMs = 430, bounce = 0.34)
                pressScale.springTo(1f, durationMs = 380, bounce = 0.28)
                lift.springTo(0f, durationMs = 340, bounce = 0.15)
                glowAlpha.springTo(0f, durationMs = 320, bounce = 0.0)
                ensureSpringLoop()

                if (committed && !handedOffToHorizontalScroll && rawDist < clickThresholdPx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnClick()
                }
            }
        }
        .graphicsLayer {
            val dx = offsetX.value
            val dy = offsetY.value
            val signedX = (dx / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val signedY = (dy / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val normX = abs(signedX)
            val normY = abs(signedY)

            // 动态反向锚点（复刻 FlClash _PressTransform：拉向右侧时左侧锚定，水滴向右侧延展）
            transformOrigin = TransformOrigin(
                pivotFractionX = (0.5f - signedX * 0.26f).coerceIn(0.18f, 0.82f),
                pivotFractionY = (0.5f - signedY * 0.26f).coerceIn(0.18f, 0.82f),
            )

            // 顺向水滴拉伸 + 正交方向体积守恒挤压 + 松手果冻振荡 (jellyX / jellyY)
            val totalStretchX = normX * stretchRatio + jellyX.value
            val totalStretchY = normY * stretchRatio + jellyY.value
            val sx = 1f + totalStretchX - totalStretchY * 0.48f
            val sy = 1f + totalStretchY - totalStretchX * 0.48f
            scaleX = pressScale.value * sx
            scaleY = pressScale.value * sy
            translationX = dx
            translationY = dy
        }
        .liquidGlassCard(
            palette = palette,
            cornerRadius = cornerRadius,
            refractionDp = 42.dp,
            bevelDp = 19.dp,
            dispersion = 2.6f,
            originOverride = layoutOriginInRoot,
            dragOffsetPx = Offset(offsetX.value, offsetY.value),
            glowCenterPx = glowCenter,
            glowStrength = glowAlpha.value,
        )
        .clip(squircleShape(cornerRadius))
}

/**
 * 「最近阅读」横向滑动容器（纯正顺滑左右滚动，无上下拉扯形变、无截断）：
 */
@Composable
fun LiquidGlassHorizontalGallery(
    modifier: Modifier = Modifier,
    contentPaddingHorizontal: Dp = 20.dp,
    itemSpacing: Dp = 12.dp,
    verticalAllowance: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = contentPaddingHorizontal, vertical = verticalAllowance),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/**
 * iOS 26/27 磨砂高阶浮层模态对话框容器：
 * - 在独立 Dialog Window 中不挂载嵌套 Vitro `glassBackdrop`/`glassEffect`（规避 RenderNode 循环引用 SIGSEGV），
 *   改为高质感磨砂渐变层 + 顶部高光釉面 + 镜面细边框 + 柔和阴影；
 * - 强制将 `LocalVitroBackdrop` 与 `LocalLiquidGlassBackdrop` 置空，防止子控件跨 Window 继承或共享 Backdrop。
 */
@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    cornerRadius: Dp = 28.dp,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    content: @Composable BoxScope.() -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current
    val isLight = palette.isLight
    val dialogShape = RoundedCornerShape(cornerRadius)

    val sheetBrush = remember(isLight) {
        if (isLight) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color(0xFFFAFAFC).copy(alpha = 0.94f),
                    Color(0xFFF3F4F8).copy(alpha = 0.93f),
                ),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF23252E).copy(alpha = 0.94f),
                    Color(0xFF1A1C24).copy(alpha = 0.93f),
                    Color(0xFF14161D).copy(alpha = 0.92f),
                ),
            )
        }
    }
    val sheenBrush = remember(isLight) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (isLight) 0.42f else 0.08f),
            0.36f to Color.Transparent,
        )
    }
    val borderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.48f),
                0.45f to Color.White.copy(alpha = 0.14f),
                1.0f to Color.Black.copy(alpha = 0.05f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.16f),
                0.45f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.White.copy(alpha = 0.03f),
            )
        }
    }
    val shadowModifier = if (powerSave) {
        Modifier
    } else {
        Modifier.graphicsLayer {
            shadowElevation = with(density) { 24.dp.toPx() }
            shape = dialogShape
            clip = false
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalLiquidGlassBackdrop provides null,
            LocalGlassDarkTheme provides !isLight,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .then(shadowModifier)
                    .clip(dialogShape)
                    .background(sheetBrush)
                    .background(sheenBrush)
                    .border(
                        width = if (isLight) 0.8.dp else 0.75.dp,
                        brush = borderBrush,
                        shape = dialogShape,
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}
