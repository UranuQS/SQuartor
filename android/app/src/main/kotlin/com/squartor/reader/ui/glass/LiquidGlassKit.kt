package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader as AndroidShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import kotlin.math.sqrt
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import android.graphics.BlurMaskFilter
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.nativeCanvas

/**
 * 液态玻璃核心视觉调优配置（支持一键开启/关闭磨砂，支持随时无缝回退）：
 */
object LiquidGlassConfig {
    /**
     * 浅色模式磨砂开关：
     * - false：完全移除模糊，与深色模式保持 1:1 一致的纯净高锐折射（默认关闭模糊）；
     * - true：启用 iOS 27 式大半径高斯磨砂柔化背景。
     * 可随时修改此布尔值回退或重新启用。
     */
    const val ENABLE_LIGHT_MODE_FROST: Boolean = true

    /**
     * 浅色模式未启用磨砂时的白色柔光底色覆盖率（瀑布流区 / 白底区）。
     * 此时由于背景是锐利全彩书封，取 0.82f / 0.74f 既清透又保证深色文字的充足对比度。
     */
    const val LIGHT_COVER_WATERFALL_SHARP: Float = 0.82f
    const val LIGHT_COVER_SOLID_SHARP: Float = 0.74f

    /**
     * 浅色模式启用磨砂时的白色柔光底色覆盖率。
     * 经过调优取 0.62f（0.60f ~ 0.65f 黄金区间），在保证深色正文字体充足对比度（> 7:1）的同时，
     * 呈现温润细腻的液态玻璃折射漫射光泽。
     */
    const val LIGHT_COVER_WATERFALL_FROST: Float = 0.62f
    const val LIGHT_COVER_SOLID_FROST: Float = 0.72f

    val lightCoverWaterfall: Float
        get() = if (ENABLE_LIGHT_MODE_FROST) LIGHT_COVER_WATERFALL_FROST else LIGHT_COVER_WATERFALL_SHARP

    val lightCoverSolid: Float
        get() = if (ENABLE_LIGHT_MODE_FROST) LIGHT_COVER_SOLID_FROST else LIGHT_COVER_SOLID_SHARP
}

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
 * 绘制阶段实时供应的单帧液态玻璃动态背景快照（包含预先绑定好 FILTER_MODE_LINEAR 的 BitmapShader），
 * 仅在 `drawWithContent` 绘制期按需读取，实现 0 次 Compose 重组与 120Hz/144Hz 满帧同步折射。
 */
data class LiquidGlassDynamicFrame(
    val bitmap: Bitmap,
    val shader: BitmapShader,
    // 与 bitmap 同帧生成的 1/4 分辨率大半径高斯磨砂纹理（iOS 27 式磨砂玻璃内部采样用）
    val hazeBitmap: Bitmap? = null,
    val hazeShader: BitmapShader? = null,
)

/**
 * 与屏幕像素坐标 (0, 0) ~ (screenWidthPx, screenHeightPx) 1:1 严格对齐的全局液态玻璃底层背景数据：
 * - `sharpScreenBitmap`：用于玻璃四周 16dp 曲面倒角做球面折射（`point - normal * depth`）与棱镜色散采样；
 * - `hazeScreenBitmap`：用于玻璃中心区域做柔和漫射采样；
 * - `dynamicFrameProvider`：可选的绘制期高刷帧纹理供应器（仅在半屏瀑布区域内的卡片 `drawWithContent` 中调用）。
 */
data class LiquidGlassBackdropData(
    val sharpScreenBitmap: Bitmap,
    val hazeScreenBitmap: Bitmap,
    val screenWidthPx: Float,
    val screenHeightPx: Float,
    val dynamicFrameProvider: (() -> LiquidGlassDynamicFrame)? = null,
) {
    val sharpShader: BitmapShader = BitmapShader(
        sharpScreenBitmap,
        AndroidShader.TileMode.CLAMP,
        AndroidShader.TileMode.CLAMP,
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }
    val hazeShader: BitmapShader = BitmapShader(
        hazeScreenBitmap,
        AndroidShader.TileMode.CLAMP,
        AndroidShader.TileMode.CLAMP,
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropData?> { null }

val LocalVitroBackdrop = compositionLocalOf<GlassBackdrop?> { null }

val LocalKyantBackdrop = compositionLocalOf<com.kyant.backdrop.Backdrop?> { null }

val LocalReadingStyle = compositionLocalOf { ReadingStyle() }

val LocalAppBrightnessMode = compositionLocalOf<AppBrightnessMode?> { null }

val LocalAmbientGlowColors = compositionLocalOf<Pair<Color, Color>?> { null }

val LocalAmbientGlowColorsState = staticCompositionLocalOf<State<Pair<Color, Color>>?> { null }

val LocalDockOffscreenHiddenState = staticCompositionLocalOf<State<Boolean>?> { null }

val LocalAmbientFlowSeconds = compositionLocalOf<FloatState?> { null }

val LocalDockCenterIconCenterXPxState = staticCompositionLocalOf<State<Float>?> { null }

val LocalReadingNowRecentCoverBoundsPxState = staticCompositionLocalOf<MutableState<Offset>?> { null }

val LocalPagerTransitioning = compositionLocalOf { false }

val LocalPagerTransitioningState = staticCompositionLocalOf<State<Boolean>?> { null }

val LocalRootHandlesBottomAmbient = staticCompositionLocalOf { false }

val LocalBookLaunchTracker = compositionLocalOf<((BookEntry, Rect?) -> Unit)?> { null }

val LocalPowerSaveMode = compositionLocalOf { false }

enum class Ios27GlassVariant {
    Chrome,
    FusibleCard,
    Card,
    SubtlePill,
    AccentPill,
    ReaderControl,
    ReaderSheet,
}

private fun optimizeIos27GlassForRuntime(
    glass: Glass,
    blurLevel: Float,
    variant: Ios27GlassVariant,
    density: Float,
    powerSave: Boolean = false,
): Glass {
    // Keep blurPx compact so Vitro runs its 2-FBO AGSL `across` + `seen()` BlurTaps pipeline
    // cleanly within 144Hz budgets while scaling continuously from 0% crisp glass to 100% frosted blur.
    val safeDensity = density.coerceAtLeast(1f)
    val maxFastBlurPx = 5.6f
    val blur = blurLevel.coerceIn(0f, 1f)
    val blurCurve = sqrt(blur)
    val blurPx = when (variant) {
        Ios27GlassVariant.Card,
        Ios27GlassVariant.FusibleCard -> (blurCurve * 3.1f).coerceIn(0f, maxFastBlurPx)
        Ios27GlassVariant.ReaderSheet -> (blurCurve * 5.6f).coerceIn(0f, maxFastBlurPx)
        else -> (blurCurve * 5.2f).coerceIn(0f, maxFastBlurPx)
    }
    val fastBlurDp = (blurPx / safeDensity).dp
    // Zero resting dispersion eliminates 3x R/G/B `seen()` shader sampling (99-132 taps/px).
    val fastDispersion = 0f
    // Inline cards and pills skip Vitro's extra SDF shadow pass (`drawShadow`) and unify all
    // 11 GlassMaterial fields across Card/FusibleCard so GlassContainerNode merges them into 1 GlassGroup.
    val (fastShadowRadius, fastShadowOffset, fastShadowOpacity) = if (powerSave) {
        Triple(0.dp, 0.dp, 0f)
    } else {
        // All variants (including ReaderSheet, Card, Chrome) rely on frosted contrast + specular
        // hairline rims and skip Vitro's extra offscreen AGSL SDF shadow pass (`drawShadow`) so
        // rapid modal open/close transitions never trigger mid-animation SkSL shadow shader compilation or extra FBOs.
        Triple(0.dp, 0.dp, 0f)
    }
    return glass.copy(
        blurRadius = fastBlurDp,
        dispersion = fastDispersion,
        refractionHeight = if (powerSave) 0.dp else glass.refractionHeight,
        refractionAmount = if (powerSave) 0.dp else glass.refractionAmount,
        magnification = if (powerSave) 1f else glass.magnification,
        shadowRadius = fastShadowRadius,
        shadowOffset = fastShadowOffset,
        shadowOpacity = fastShadowOpacity,
        isInteractive = if (powerSave) false else glass.isInteractive,
    )
}

@Composable
fun rememberIos27Glass(
    style: ReadingStyle = LocalReadingStyle.current,
    palette: AppPalette,
    variant: Ios27GlassVariant = Ios27GlassVariant.Card,
    tintOverride: Color = Color.Unspecified,
    isInteractive: Boolean = false,
    appearanceOverride: GlassAppearance = GlassAppearance.Automatic,
): Glass {
    // Resolve Automatic to an explicit Dark/Light appearance so Vitro does not spawn per-frame
    // ToneReader + ImageReader GPU->CPU readbacks for known app themes.
    val envDarkTheme = LocalGlassDarkTheme.current
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current.density.coerceAtLeast(1f)
    val resolvedAppearance = when (appearanceOverride) {
        GlassAppearance.Dark, GlassAppearance.Light -> appearanceOverride
        else -> if (envDarkTheme ?: !palette.isLight) GlassAppearance.Dark else GlassAppearance.Light
    }
    val raw = rememberRawIos27Glass(
        style = style,
        palette = palette,
        variant = variant,
        tintOverride = tintOverride,
        isInteractive = isInteractive,
        appearanceOverride = resolvedAppearance,
    )
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    return remember(raw, blurLevel, variant, density, powerSave) {
        optimizeIos27GlassForRuntime(
            glass = raw,
            blurLevel = blurLevel,
            variant = variant,
            density = density,
            powerSave = powerSave,
        )
    }
}

@Composable
private fun rememberRawIos27Glass(
    style: ReadingStyle = LocalReadingStyle.current,
    palette: AppPalette,
    variant: Ios27GlassVariant = Ios27GlassVariant.Card,
    tintOverride: Color = Color.Unspecified,
    isInteractive: Boolean = false,
    appearanceOverride: GlassAppearance = GlassAppearance.Automatic,
): Glass {
    val envDarkTheme = LocalGlassDarkTheme.current
    val isDark = when (appearanceOverride) {
        GlassAppearance.Dark -> true
        GlassAppearance.Light -> false
        else -> envDarkTheme ?: !palette.isLight
    }
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val distortion = style.glassDistortionLevel.coerceIn(0f, 1f)

    return remember(
        blur,
        distortion,
        isDark,
        palette.primary,
        variant,
        tintOverride,
        isInteractive,
        appearanceOverride,
    ) {
        val basePreset = if (blur < 0.35f) Glass.Clear else Glass.Regular

        // Calibrate Light & Dark Mode strictly against Vitro's GlassShaders AGSL math:
        // Keep dark-mode brightness >= 0.38 so specular rim lighting stays vivid against #000000.
        val baseBrightness = if (isDark) {
            0.38f + blur * 0.48f
        } else {
            0.015f + blur * 0.065f
        }
        val baseDimming = if (!isDark && blur > 0.65f) {
            (blur - 0.65f) * 0.06f
        } else {
            0f
        }
        val baseSaturation = (if (isDark) 1.05f else 1.04f) + distortion * 0.14f
        val baseHighlight = (if (isDark) 0.55f else 0.52f) + distortion * 0.28f
        val baseTintAlpha = ios27BaseTintAlpha(blur = blur, isDark = isDark)

        // Unify all 11 GlassMaterial fields across Card/FusibleCard so GlassContainerNode merges them cleanly.
        val refractionHeightDp = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard -> (8f + distortion * 14f).dp
            Ios27GlassVariant.ReaderSheet -> (10f + distortion * 20f).dp
            else -> (6f + distortion * 16f).dp
        }
        val refractionAmountDp = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard -> (6f + distortion * 38f).dp
            Ios27GlassVariant.ReaderSheet -> (8f + distortion * 52f).dp
            else -> (4f + distortion * 38f).dp
        }
        val magnification = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard -> 1f + distortion * 0.06f
            Ios27GlassVariant.ReaderSheet -> 1f + distortion * 0.08f
            else -> 1f + distortion * 0.06f
        }
        val highlight = baseHighlight
        val brightness = when (variant) {
            Ios27GlassVariant.ReaderSheet -> if (isDark) {
                (baseBrightness + 0.08f).coerceAtMost(0.95f)
            } else {
                (baseBrightness + 0.010f).coerceAtMost(0.095f)
            }
            Ios27GlassVariant.AccentPill -> if (isDark) {
                (baseBrightness * 0.82f).coerceIn(0.36f, 0.74f)
            } else {
                baseBrightness
            }
            else -> baseBrightness
        }
        val dimming = when (variant) {
            Ios27GlassVariant.ReaderSheet -> if (isDark) 0.02f else baseDimming
            else -> baseDimming
        }
        val resolvedTint = when {
            tintOverride.isSpecified -> tintOverride
            variant == Ios27GlassVariant.AccentPill -> ios27AccentPillTint(
                palette = palette,
                baseTintAlpha = baseTintAlpha,
                blurLevel = blur,
                isDark = isDark,
            )
            variant == Ios27GlassVariant.ReaderSheet -> ios27ReaderSheetTint(
                baseTintAlpha = baseTintAlpha,
                isDark = isDark,
            )
            else -> ios27ChromeTint(
                baseTintAlpha = baseTintAlpha,
                isDark = isDark,
            )
        }
        val shadowRadiusDp = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill -> 0.dp
            Ios27GlassVariant.ReaderSheet -> 16.dp
            else -> 14.dp
        }
        val shadowOffsetDp = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill -> 0.dp
            Ios27GlassVariant.ReaderSheet -> 6.dp
            else -> 4.dp
        }
        val shadowOpacity = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill -> 0f
            Ios27GlassVariant.ReaderSheet -> if (isDark) 0.34f else 0.14f
            else -> if (isDark) 0.26f else 0.10f
        }

        basePreset.copy(
            blurRadius = 10.dp,
            refractionHeight = refractionHeightDp,
            refractionAmount = refractionAmountDp,
            dispersion = 0f,
            magnification = magnification,
            saturation = baseSaturation,
            brightness = brightness,
            appearance = appearanceOverride,
            tint = resolvedTint,
            dimming = dimming,
            lightAngle = -45f,
            highlightIntensity = highlight,
            shadowRadius = shadowRadiusDp,
            shadowOffset = shadowOffsetDp,
            shadowOpacity = shadowOpacity,
            isInteractive = isInteractive,
        )
    }
}

@Composable
fun ios27ContrastBorderColor(
    palette: AppPalette,
    isSelected: Boolean = false,
    darkPaperOverride: Boolean? = null,
): Color {
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    return when {
        isSelected && isDark -> palette.primarySoft.copy(alpha = 0.38f)
        isSelected && !isDark -> palette.primary.copy(alpha = 0.28f)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color(0xFF0E1117).copy(alpha = 0.055f)
    }
}

internal fun ios27BaseTintAlpha(
    blur: Float,
    isDark: Boolean,
): Float = if (isDark) {
    0.02f + blur.coerceIn(0f, 1f) * 0.44f
} else {
    0.12f + blur.coerceIn(0f, 1f) * 0.56f
}

internal fun ios27ChromeTint(baseTintAlpha: Float, isDark: Boolean): Color {
    val baseColor = if (isDark) Color(0xFF2B2D38) else Color(0xFFFAFAFC)
    return baseColor.copy(
        alpha = baseTintAlpha.coerceIn(if (isDark) 0.02f else 0.12f, if (isDark) 0.54f else 0.78f),
    )
}

internal fun ios27ReaderSheetTint(baseTintAlpha: Float, isDark: Boolean): Color {
    val baseColor = if (isDark) Color(0xFF23252E) else Color(0xFFF8F9FC)
    val sheetAlpha = if (isDark) {
        (baseTintAlpha + 0.22f).coerceIn(0.30f, 0.68f)
    } else {
        (baseTintAlpha + 0.30f).coerceIn(0.45f, 0.86f)
    }
    return baseColor.copy(alpha = sheetAlpha)
}

private fun ios27AccentPillTint(
    palette: AppPalette,
    baseTintAlpha: Float,
    blurLevel: Float,
    isDark: Boolean,
): Color = if (isDark) {
    val jewelTint = lerpColor(palette.primary, palette.primarySoft, 0.28f)
    val accentAlpha = (0.26f + blurLevel.coerceIn(0f, 1f) * 0.20f).coerceIn(0.26f, 0.48f)
    jewelTint.copy(alpha = accentAlpha)
} else {
    val accentAlpha = (baseTintAlpha * 0.65f + 0.08f).coerceIn(0.14f, 0.58f)
    palette.primary.copy(alpha = accentAlpha)
}

/**
 * Returns (unselectedTint, selectedTint) for filter pills so tabs can animate smoothly
 * via `tintOverride` without changing [Ios27GlassVariant] or re-mounting `GlassNode`.
 */
@Composable
fun ios27FilterPillTints(
    palette: AppPalette,
    style: ReadingStyle,
): Pair<Color, Color> {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val baseTintAlpha = ios27BaseTintAlpha(blur, isDark)
    return ios27ChromeTint(baseTintAlpha, isDark) to
        ios27AccentPillTint(palette, baseTintAlpha, blur, isDark)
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

val LocalHeroBookSlotAlpha = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Float> { { 1f } }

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
): Modifier {
    val currentEnabled by rememberUpdatedState(enabled)
    var pointerPos by remember { mutableStateOf(Offset.Unspecified) }
    var pointerActive by remember { mutableStateOf(false) }
    val glowAnim = remember { Animatable(0f) }
    val maxAlpha = intensity.coerceIn(0f, 1.35f)
    val renderCache = remember(isDarkSurface, maxAlpha) {
        VitroSpotlightRenderCache()
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            pointerActive = false
        }
    }

    val effectivePressed = enabled && if (externalPointer) pressedOverride else pointerActive
    LaunchedEffect(effectivePressed) {
        if (effectivePressed) {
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

    val trackingModifier = if (externalPointer) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) {
            val marginPx = 28.dp.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (!currentEnabled) {
                        if (pointerActive) pointerActive = false
                        continue
                    }
                    val active = event.changes.firstOrNull { it.pressed }
                    if (active != null) {
                        val p = active.position
                        val inside = p.x >= -marginPx && p.x <= size.width + marginPx &&
                            p.y >= -marginPx && p.y <= size.height + marginPx
                        if (inside || pointerActive) {
                            pointerPos = p
                            pointerActive = inside
                        }
                    } else if (pointerActive) {
                        pointerActive = false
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
                pointerPos
            }
            if (alpha <= 0.004f || pos == Offset.Unspecified || size.minDimension <= 1f) {
                return@drawWithContent
            }

            val minDim = size.minDimension
            val radiusPx = (minDim * 0.72f).coerceIn(38.dp.toPx(), maxRadiusDp.toPx())
            val rimRadiusPx = radiusPx * 1.10f
            val tintAccent = if (accentColor.isSpecified && accentColor != Color.White) {
                accentColor
            } else {
                Color(0xFF7B93C4)
            }
            if (renderCache.cachedSize != size ||
                renderCache.cachedLayoutDirection != layoutDirection ||
                renderCache.cachedDensity != density ||
                renderCache.cachedShape != shape
            ) {
                val outline = shape.createOutline(size, layoutDirection, this)
                renderCache.outlinePath.rewind()
                renderCache.outlinePath.addOutline(outline)
                renderCache.cachedSize = size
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

@Composable
fun Modifier.ios27GlassSurface(
    shape: CornerBasedShape = RoundedCornerShape(24.dp),
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Card,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    tintOverride: Color = Color.Unspecified,
    isInteractive: Boolean = false,
    state: GlassEffectState? = null,
    interactionSource: InteractionSource? = null,
    showContrastBorder: Boolean = false,
    darkPaperOverride: Boolean? = null,
    shadowScale: Float = 1f,
    isHidden: Boolean = false,
    suspendVitroBlur: Boolean = false,
    disableAcrossBlur: Boolean = false,
    showFingerHighlight: Boolean = isInteractive,
    fingerPointerOverride: Offset? = null,
    fingerPressedOverride: Boolean = false,
    externalFingerControlled: Boolean = false,
    fingerPointerProvider: (() -> Offset)? = null,
): Modifier {
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val powerSave = LocalPowerSaveMode.current
    val effectiveBackdrop = if (powerSave) null else backdrop
    val appearanceOverride = if (isDark) GlassAppearance.Dark else GlassAppearance.Light
    val glass = rememberIos27Glass(
        style = style,
        palette = palette,
        variant = variant,
        tintOverride = tintOverride,
        isInteractive = isInteractive,
        appearanceOverride = appearanceOverride,
    )
    val resolvedIsDarkSurface = darkPaperOverride ?: !palette.isLight
    val spotlightModifier = if (showFingerHighlight && !powerSave) {
        Modifier.vitroFingerSpotlight(
            shape = shape,
            accentColor = palette.primary,
            isDarkSurface = resolvedIsDarkSurface,
            enabled = !isHidden && !suspendVitroBlur,
            pointerOverride = fingerPointerOverride,
            pressedOverride = fingerPressedOverride,
            externalPointer = externalFingerControlled,
            pointerProvider = fingerPointerProvider,
        )
    } else {
        Modifier
    }
    val needFallbackVisual = effectiveBackdrop == null || (suspendVitroBlur && !isHidden)
    val needFallbackHairline = showContrastBorder ||
        variant == Ios27GlassVariant.Card ||
        variant == Ios27GlassVariant.FusibleCard ||
        variant == Ios27GlassVariant.ReaderSheet ||
        variant == Ios27GlassVariant.SubtlePill ||
        variant == Ios27GlassVariant.AccentPill
    val contrastBorder = ios27ContrastBorderColor(
        palette = palette,
        isSelected = variant == Ios27GlassVariant.AccentPill,
        darkPaperOverride = darkPaperOverride,
    )
    val rimBrush = if (needFallbackHairline) {
        remember(isDark, contrastBorder) {
            if (isDark) {
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = 0.14f),
                    0.45f to contrastBorder,
                    1.0f to Color.White.copy(alpha = 0.05f),
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = 0.24f),
                    0.45f to contrastBorder,
                    1.0f to contrastBorder,
                )
            }
        }
    } else {
        null
    }
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val fallbackAlpha = (0.52f + blur * 0.42f).coerceIn(0.45f, 0.96f)
    val fallbackColor = when {
        tintOverride.isSpecified && tintOverride.alpha > 0.05f -> tintOverride
        variant == Ios27GlassVariant.AccentPill -> if (isDark) {
            lerpColor(palette.primary, palette.primarySoft, 0.28f).copy(alpha = 0.34f + blur * 0.16f)
        } else {
            palette.primary.copy(alpha = 0.20f + blur * 0.18f)
        }
        isDark -> Color(0xFF262832).copy(alpha = fallbackAlpha)
        else -> Color(0xFFFDFDFF).copy(alpha = fallbackAlpha)
    }
    if (effectiveBackdrop == null) {
        val borderMod = if (rimBrush != null) {
            Modifier.border(
                width = 0.5.dp,
                brush = rimBrush,
                shape = shape,
            )
        } else {
            Modifier
        }
        return this
            .clip(shape)
            .then(
                if (needFallbackVisual) {
                    Modifier
                        .background(fallbackColor, shape)
                        .then(borderMod)
                } else {
                    Modifier
                },
            )
            .then(spotlightModifier)
    }

    // Keep modifier node topology identical before .glassEffect so toggling suspendVitroBlur
    // never detaches/re-attaches GlassNode (which resets ShaderRenderer held size to Zero).
    val latestNeedFallback by rememberUpdatedState(needFallbackVisual)
    val latestFallbackColor by rememberUpdatedState(fallbackColor)
    val latestRimBrush by rememberUpdatedState(rimBrush)
    val fallbackOutlineCache = remember(shape) {
        object {
            var size: Size = Size.Unspecified
            var layoutDirection: LayoutDirection? = null
            var density: Float = -1f
            var cornerPx: Float = -1f
            var outline: Outline? = null
            var strokePx: Float = -1f
            var stroke: Stroke? = null
        }
    }
    val stablePreGlassFallbackModifier = Modifier.drawBehind {
        if (!latestNeedFallback || size.width <= 1f || size.height <= 1f) return@drawBehind
        val resolvedCornerPx = shape.topStart.toPx(size, this)
        if (fallbackOutlineCache.outline == null ||
            fallbackOutlineCache.size != size ||
            fallbackOutlineCache.layoutDirection != layoutDirection ||
            fallbackOutlineCache.density != density ||
            kotlin.math.abs(fallbackOutlineCache.cornerPx - resolvedCornerPx) > 0.25f
        ) {
            fallbackOutlineCache.outline = shape.createOutline(size, layoutDirection, this)
            fallbackOutlineCache.size = size
            fallbackOutlineCache.layoutDirection = layoutDirection
            fallbackOutlineCache.density = density
            fallbackOutlineCache.cornerPx = resolvedCornerPx
        }
        val outline = fallbackOutlineCache.outline ?: return@drawBehind
        drawOutline(outline = outline, color = latestFallbackColor)
        val brush = latestRimBrush
        if (brush != null) {
            val wPx = 0.5.dp.toPx()
            val stroke = fallbackOutlineCache.stroke?.takeIf { fallbackOutlineCache.strokePx == wPx }
                ?: Stroke(width = wPx).also {
                    fallbackOutlineCache.stroke = it
                    fallbackOutlineCache.strokePx = wPx
                }
            drawOutline(outline = outline, brush = brush, style = stroke)
        }
    }

    val resolvedState = state ?: if (isInteractive && !powerSave) {
        rememberSafeGlassEffectState(
            interactionSource = interactionSource,
            active = true,
        )
    } else {
        null
    }

    val effectiveGlass = when {
        isHidden || suspendVitroBlur -> Glass.Identity
        disableAcrossBlur && shadowScale < 0.999f -> {
            val clampedShadow = shadowScale.coerceIn(0f, 1f)
            glass.copy(
                blurRadius = 0.dp,
                shadowRadius = glass.shadowRadius * clampedShadow,
                shadowOffset = glass.shadowOffset * clampedShadow,
                shadowOpacity = glass.shadowOpacity * clampedShadow,
            )
        }
        disableAcrossBlur -> glass.copy(blurRadius = 0.dp)
        shadowScale < 0.999f -> {
            val clampedShadow = shadowScale.coerceIn(0f, 1f)
            glass.copy(
                shadowRadius = glass.shadowRadius * clampedShadow,
                shadowOffset = glass.shadowOffset * clampedShadow,
                shadowOpacity = glass.shadowOpacity * clampedShadow,
            )
        }
        else -> glass
    }
    return this
        .then(stablePreGlassFallbackModifier)
        .glassEffect(
            backdrop = effectiveBackdrop,
            glass = effectiveGlass,
            shape = shape,
            state = resolvedState,
            interactionSource = interactionSource,
        )
        .then(spotlightModifier)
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
): Modifier {
    val ambientPaint = remember(isLight) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(
                if (isLight) 24 else 82,
                0,
                if (isLight) 8 else 0,
                if (isLight) 20 else 0,
            )
        }
    }
    val spotPaint = remember(isLight) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(
                if (isLight) 22 else 74,
                0,
                if (isLight) 8 else 0,
                if (isLight) 20 else 0,
            )
        }
    }
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clipPath = Path().apply { addOutline(outline) }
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
        val ambientBlurPx = 11.dp.toPx().coerceAtLeast(1f)
        val spotBlurPx = 5.dp.toPx().coerceAtLeast(1f)
        val spotOffsetYPx = 2.5.dp.toPx()
        ambientPaint.maskFilter = android.graphics.BlurMaskFilter(
            ambientBlurPx,
            android.graphics.BlurMaskFilter.Blur.NORMAL,
        )
        spotPaint.maskFilter = android.graphics.BlurMaskFilter(
            spotBlurPx,
            android.graphics.BlurMaskFilter.Blur.NORMAL,
        )
        onDrawWithContent {
            val nativeCanvas = drawContext.canvas.nativeCanvas
            val hw = nativeCanvas.isHardwareAccelerated
            if (hw) {
                drawContext.canvas.save()
                drawContext.canvas.clipPath(clipPath, ClipOp.Difference)
                nativeCanvas.drawRoundRect(
                    bounds.left,
                    bounds.top,
                    bounds.right,
                    bounds.bottom,
                    cornerRadiusPx,
                    cornerRadiusPx,
                    ambientPaint,
                )
                nativeCanvas.drawRoundRect(
                    bounds.left,
                    bounds.top + spotOffsetYPx,
                    bounds.right,
                    bounds.bottom + spotOffsetYPx,
                    cornerRadiusPx,
                    cornerRadiusPx,
                    spotPaint,
                )
                drawContext.canvas.restore()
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
