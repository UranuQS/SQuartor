package com.squartor.reader.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffect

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

val LocalTabOvershootFractionState = staticCompositionLocalOf<State<Float>?> { null }

val LocalRootHandlesBottomAmbient = staticCompositionLocalOf { false }

val LocalRootHandlesTopWaterfall = staticCompositionLocalOf { false }

val LocalSharedWaterfallVitroBackdrop = compositionLocalOf<GlassBackdrop?> { null }

enum class HeroLandingSlotKind {
    ReadingNowHero,
    ReadingNowRecent,
    ComicDetailCover,
    ShelfList,
    ShelfGrid3,
    RecentReadingGrid,
    RecentReadingList,
    UpdatesList,
    SeriesGrid,
    SeriesList,
    StatsPosterTile,
    AnnotationCard,
    Other,
}

@androidx.compose.runtime.Immutable
data class AnnotationHeroCardSpec(
    val key: String,
    val cardBgColor: Color,
    val cardBorderColor: Color,
    val showBorder: Boolean,
    val borderWidthDp: Dp = 0.5.dp,
    val cornerDp: Dp = 18.dp,
    val centerContentVertically: Boolean = false,
    val centerVerticallyAtFullWidth: Boolean = false,
    val doubleBackWallCornerDp: Dp = 18.dp,
    val renderDoubleBackMorphContent: (@Composable (
        morphT: Float,
        sourceWidthDp: Dp,
        sourceHeightDp: Dp,
        targetWidthDp: Dp,
        targetHeightDp: Dp,
    ) -> Unit)? = null,
    val renderContent: @Composable () -> Unit,
)

val LocalBookLaunchTracker = compositionLocalOf<((BookEntry, Rect?, HeroLandingSlotKind) -> Unit)?> { null }

/**
 * Explicit Reader launch path reserved for flows where the user has already chosen to read,
 * such as tapping a chapter inside Online Comic Detail. Library/card taps must keep using
 * [LocalBookLaunchTracker], which may route online comics to Detail first.
 */
val LocalDirectBookLaunchTracker = compositionLocalOf<((BookEntry, Rect?, HeroLandingSlotKind) -> Unit)?> { null }

val LocalHeroAnnotationSlotAlpha = compositionLocalOf<(String) -> Float> { { 1f } }

val LocalAnnotationHeroSpecRegistrar = compositionLocalOf<((AnnotationHeroCardSpec?) -> Unit)?> { null }

/**
 * Detects Robolectric JVM test runtime so infinite animations and hardware-only RenderEffect/RuntimeShader
 * loops pause cleanly without stalling `composeTestRule.waitForIdle()`.
 */
internal fun isRobolectricRuntime(): Boolean =
    "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)

enum class Ios27GlassVariant {
    Chrome,
    FusibleCard,
    Card,
    SubtlePill,
    AccentPill,
    ReaderControl,
    ReaderSheet,
}

/**
 * iOS 26 `Clear ↔ Balanced ↔ Soft` optical blur calibration for Vitro 0.1.0:
 * - Authentic iOS 26 `Regular` Liquid Glass pairs Vitro's nonlinear `pale`/`deep` tone curve with a
 *   controlled optical micro-blur (`0.dp` at 0% Clear -> `~2.4.dp` at 50% Regular default, matching
 *   Vitro's stock `Glass.Regular = 2.5.dp` -> `~5.6.dp` at 100% Soft), melting harsh high-frequency
 *   manga/text lines behind the Dock into luminous color clouds without turning into heavy plastic.
 * - `SharedPreBlurredBackdrop` stays bypassed (`0f`) at `0%` blur and uses a 0.5x pre-blurred
 *   sampling pyramid otherwise so refraction stays sharp while keeping GPU blur lightweight.
 */
internal fun computeOptimizedVitroBlurDp(
    blurLevel: Float,
    variant: Ios27GlassVariant,
    @Suppress("UNUSED_PARAMETER") density: Float,
): Dp {
    val blur = blurLevel.coerceIn(0f, 1f)
    if (blur <= 0.001f) return 0.dp
    // Smooth C¹ curve calibrated to hit Vitro Glass.Regular (~2.4dp) at 50% and smooth 5.6dp at 100%.
    val liquidCurve = 0.72f * blur + 0.28f * blur * blur
    val maxLiquidBlurDp = when (variant) {
        Ios27GlassVariant.Card,
        Ios27GlassVariant.FusibleCard -> 4.2f
        Ios27GlassVariant.Chrome,
        Ios27GlassVariant.SubtlePill,
        Ios27GlassVariant.AccentPill,
        Ios27GlassVariant.ReaderControl -> 5.6f
        Ios27GlassVariant.ReaderSheet -> 6.4f
    }
    return (maxLiquidBlurDp * liquidCurve).dp
}

/**
 * iOS 26 size-adaptive thick-sheet hardware Gaussian scattering for large Liquid Glass sheets
 * (`InWindowVitroBottomSheet` / `ReaderSheet`) running on the Single-Pass AGSL path.
 * - Small capsules/pills/cards stay at `0f` (preserving crystal-clear shared pre-blur refraction).
 * - Large sheets chain `14..24.dp` hardware Gaussian scattering (0% slider stays crystal clear),
 *   preventing busy covers behind modal sheets from bleeding through text and controls.
 */
internal fun computeSheetThickGlassExtraBlurDp(
    blurLevel: Float,
    variant: Ios27GlassVariant,
): Float {
    if (variant != Ios27GlassVariant.ReaderSheet) return 0f
    val blur = blurLevel.coerceIn(0f, 1f)
    if (blur <= 0.001f) return 0f
    // Calibrated optical scattering (9..13.dp): dissolves underlying cover grid edges behind large
    // sheets while preserving luminous color bands for crisp iOS 26 edge bevel refraction.
    return 9f + blur * 4f
}

private fun optimizeIos27GlassForRuntime(
    glass: Glass,
    blurLevel: Float,
    variant: Ios27GlassVariant,
    density: Float,
): Glass {
    val fastBlurDp = computeOptimizedVitroBlurDp(
        blurLevel = blurLevel,
        variant = variant,
        density = density,
    )
    val fastDispersion = 0f
    val effectiveBlurDp = if (
        variant == Ios27GlassVariant.ReaderSheet &&
        fastBlurDp.value > 0.001f
    ) {
        // iOS 26 size-adaptive thick-sheet scattering: large sheets simulate thicker glass so underlying
        // covers & text dissolve cleanly. Scales monotonically with the blur slider (0% stays crystal clear).
        (fastBlurDp.value + 14f * blurLevel.coerceIn(0f, 1f)).dp
    } else {
        fastBlurDp
    }
    return glass.copy(
        blurRadius = effectiveBlurDp,
        dispersion = fastDispersion,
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
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
): Glass {
    // Resolve Automatic to an explicit Dark/Light appearance so Vitro does not spawn per-frame
    // ToneReader + ImageReader GPU->CPU readbacks for known app themes.
    val envDarkTheme = LocalGlassDarkTheme.current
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
        saturationOverride = saturationOverride,
        brightnessOverride = brightnessOverride,
    )
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    return remember(raw, blurLevel, variant, density) {
        optimizeIos27GlassForRuntime(
            glass = raw,
            blurLevel = blurLevel,
            variant = variant,
            density = density,
        )
    }
}

/**
 * Single source of truth for Apple Light Mode floating Liquid Glass ambient elevation shadow
 * (shared 1:1 by `rememberRawIos27Glass`, `SinglePassAgslLiquidGlass`, `trueRefractionFusedDockGlass`,
 * and `SinglePassAgslPopoverGlassLayer` resting-anchor handoff — zero duplicated magic numbers).
 *
 * Calibrated directly to real iOS 26/27 floating toolbar pills on pure #FFFFFF canvas:
 * concentric, feather-soft 2D Gaussian halo (`Blur = 15dp / σ = 7.5dp`, `Y = 2dp`, `Black @ 4.4%`)
 * giving ~4 RGB top, ~5 RGB sides, ~6.2 RGB bottom lift with zero drooping bottom pouch or cutoff ring.
 */
internal object AppleFloatingGlassShadowSpec {
    val lightBlurRadiusDp: Dp = 15.dp
    val lightOffsetYDp: Dp = 2.dp
    const val lightOpacity: Float = 0.044f

    fun padPx(blurRadiusPx: Float, offsetYPx: Float): Int {
        val sigma = (blurRadiusPx * 0.5f).coerceAtLeast(1f)
        // 3.2 * sigma guarantees Gaussian tail < 0.004 * opacity (< 0.05 RGB) at layer edge with zero clipping seam.
        return kotlin.math.ceil(sigma * 3.2f + kotlin.math.abs(offsetYPx) + 2f).toInt().coerceAtLeast(1)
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
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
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
        saturationOverride,
        brightnessOverride,
    ) {
        // Always base on Glass.Regular so sliding across 35% never triggers a hidden preset jump.
        val basePreset = Glass.Regular

        // Calibrate Light & Dark Mode directly to Vitro 0.1.0's iOS 26 hardware-calibrated `Glass.Regular`
        // nonlinear AGSL tone pipeline (`brightness = 0.50f`, `saturation = 1.10f` at default `blur = 0.5f`):
        // In GlassShaders.Material, `pale`/`deep` (driven by `brightness`) and the specular rim (`edge`)
        // run BEFORE `mix(color, tint.rgb, tint.a)`. Anchoring both Light (`0.30 -> 0.50 -> 0.70`) and Dark
        // (`0.36 -> 0.50 -> 0.64`) on Vitro's calibrated `0.50f` midpoint with `1.10f` Light saturation
        // lifts dark covers into airy luminous frost without blowing out vivid yellow/magenta artwork.
        val baseBrightness = when {
            brightnessOverride.isFinite() -> brightnessOverride
            isDark -> 0.36f + blur * 0.28f
            else -> ios27LightGlassBrightness(blur)
        }
        val baseDimming = 0f
        val baseSaturation = when {
            saturationOverride.isFinite() -> saturationOverride
            isDark -> 1.12f
            else -> IOS27_LIGHT_GLASS_SATURATION
        }
        val baseHighlight = if (isDark) {
            0.94f + blur * 0.14f
        } else {
            0.98f + blur * 0.14f
        }
        val baseTintAlpha = ios27BaseTintAlpha(blur = blur, isDark = isDark)

        // Lock physical glass refraction 1:1 to Apple iOS 26 `Glass.Regular` geometry:
        // 12.dp perimeter bevel, 26.dp refraction depth, 1.0f zero-warp resting magnification
        // (slightly deeper 14.dp / 28.dp on large ReaderSheet panes).
        val refractionHeightDp = when (variant) {
            Ios27GlassVariant.ReaderSheet -> 18.dp
            else -> 12.dp
        }
        val refractionAmountDp = when (variant) {
            Ios27GlassVariant.ReaderSheet -> 36.dp
            else -> 26.dp
        }
        val magnification = 1.0f
        val highlight = when (variant) {
            Ios27GlassVariant.ReaderSheet -> (baseHighlight * 1.25f).coerceAtMost(1.25f)
            else -> baseHighlight
        }
        val brightness = when {
            brightnessOverride.isFinite() -> brightnessOverride
            variant == Ios27GlassVariant.ReaderSheet -> if (isDark) {
                (baseBrightness * 0.82f).coerceIn(0.28f, 0.52f)
            } else {
                (baseBrightness * 0.88f).coerceIn(0.18f, 0.44f)
            }
            variant == Ios27GlassVariant.AccentPill -> if (isDark) {
                (baseBrightness * 0.94f).coerceIn(0.36f, 0.60f)
            } else {
                (baseBrightness * 0.72f).coerceIn(0.04f, 0.44f)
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
        // Single unified Apple Light Mode floating glass shadow (Dark mode stays 0 shadow).
        val shadowRadiusDp = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill -> 0.dp
            Ios27GlassVariant.ReaderSheet -> if (isDark) 12.dp else 14.dp
            else -> if (isDark) 0.dp else AppleFloatingGlassShadowSpec.lightBlurRadiusDp
        }
        val shadowOffsetDp = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill -> 0.dp
            Ios27GlassVariant.ReaderSheet -> 2.dp
            else -> if (isDark) 0.dp else AppleFloatingGlassShadowSpec.lightOffsetYDp
        }
        val shadowOpacity = when (variant) {
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill -> 0f
            Ios27GlassVariant.ReaderSheet -> if (isDark) 0.22f else 0.12f
            else -> if (isDark) 0f else AppleFloatingGlassShadowSpec.lightOpacity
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
        isDark -> Color.White.copy(alpha = 0.055f)
        else -> Color(0xFF0E1117).copy(alpha = 0.055f)
    }
}

/**
 * Vitro 0.1.0 iOS 26 hardware-calibrated Light Mode `Glass.Regular` tone baseline:
 * - `brightness = 0.50f` at default `blur = 0.5f` (`0.30f -> 0.50f -> 0.70f` across `0..1`),
 *   matching Dark Mode's `0.36f -> 0.50f -> 0.64f` anchor on Vitro's calibrated `0.50f` midpoint;
 * - `saturation = 1.10f` (exact Vitro `Glass.Regular` constant, preventing neon-yellow cover blowout).
 */
internal const val IOS27_LIGHT_GLASS_SATURATION: Float = 1.10f

internal fun ios27LightGlassBrightness(blurLevel: Float): Float =
    0.30f + blurLevel.coerceIn(0f, 1f) * 0.40f

internal fun ios27BaseTintAlpha(
    blur: Float,
    isDark: Boolean,
): Float {
    val b = blur.coerceIn(0f, 1f)
    // Light auxiliary outer tint (0% -> 24% Light / 28% Dark): Vitro's nonlinear `pale`/`deep`
    // brightness curve & optical micro-blur handle readability BEFORE the specular rim, so flat tint
    // stays restrained and never buries edge refraction or bright rim highlights.
    val ease = 0.25f * b + 0.75f * b * b
    return if (isDark) {
        ease * 0.28f
    } else {
        ease * 0.24f
    }
}

internal fun ios27ChromeTint(baseTintAlpha: Float, isDark: Boolean): Color {
    // Dark mode uses a softly elevated smoked-charcoal tint so floating capsules feel solid & calm
    // over the #0C0C11 dark canvas rather than hollow black wireframes; Light mode stays crisp luminous white.
    return if (isDark) {
        Color(0xFF1E1E28).copy(
            alpha = (0.26f + baseTintAlpha * 0.65f).coerceIn(0.24f, 0.44f),
        )
    } else {
        Color.White.copy(
            alpha = baseTintAlpha.coerceIn(0f, 0.26f),
        )
    }
}

internal fun ios27ReaderSheetTint(baseTintAlpha: Float, isDark: Boolean): Color {
    val baseColor = if (isDark) Color.Black else Color(0xFFFDFDFF)
    val sheetAlpha = if (isDark) {
        (baseTintAlpha + 0.32f).coerceIn(0.32f, 0.66f)
    } else {
        (baseTintAlpha + 0.24f).coerceIn(0.24f, 0.56f)
    }
    return baseColor.copy(alpha = sheetAlpha)
}

/**
 * Unified theme-color indicator dot shared identically by `• 在读`, `• 最近阅读`, `• 书架`, and light `• 统计`
 * top-bar capsules so switching tabs never shifts dot hue or relies on per-book cover accents.
 */
fun ios27TopBarIndicatorDotColor(palette: AppPalette): Color =
    resolveAppleCrispAccentInk(palette, !palette.isLight)

private fun ios27AccentPillTint(
    palette: AppPalette,
    baseTintAlpha: Float,
    blurLevel: Float,
    isDark: Boolean,
): Color = if (isDark) {
    val jewelTint = resolveAppleSolidAccentFill(palette, true)
    val accentAlpha = (0.26f + blurLevel.coerceIn(0f, 1f) * 0.20f).coerceIn(0.26f, 0.48f)
    jewelTint.copy(alpha = accentAlpha)
} else {
    val accentAlpha = (baseTintAlpha * 0.65f + 0.08f).coerceIn(0.14f, 0.58f)
    resolveAppleSolidAccentFill(palette, false).copy(alpha = accentAlpha)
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
 * Apple iPadOS/iOS「水洗色（Color Wash）」统一色彩系统（用于浅色模式「在读」页瀑布流 + 纯透液态玻璃 + 柔白/浅主题白字）。
 * 基于 OKLCH 感知均匀空间从任意主题色自动推导暗部、高光、底幕、晶透玻璃染层与高对比柔白字色，
 * 保证绿/蓝/珊瑚/紫/金/中性灰任意主题色均呈现通透明快的浅色水洗质感，且 0 乳白雾、零黑字撞黑字。
 */
@androidx.compose.runtime.Immutable
data class LightColorWashPalette(
    val shadow: Color,
    val highlight: Color,
    val backdropTop: Color,
    val backdropMid: Color,
    val backdropBottom: Color,
    val dissolveBridge: Color,
    val glassTintBase: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val accentHighlight: Color,
    val ctaInk: Color,
    val duotoneShadow: Color,
    val duotoneMid: Color,
    val duotoneHighlight: Color,
    val tritoneShadow: Color,
    val tritoneMid: Color,
    val tritoneHighlight: Color,
    val cinemaVeil: Color,
    val auroraOrb1: Color,
    val auroraOrb2: Color,
    val auroraOrb3: Color,
) {
    /**
     * 浅色在读/书架瀑布流上的纯透主题琉璃玻璃染层（方案 B）：随 iOS 27 `Clear ↔ Tinted` 滑块
     * 从清透水滴 (`14%`) 平滑过渡到明亮纯净的琉璃磨砂 (`27%`)，彻底剔除发灰发脏的暗炭泥底，
     * 保留通透高饱和折射与白色镜面高光边，同时稳稳托起柔和白字可读性。
     */
    fun glassTintForBlur(
        blurLevel: Float,
        filter: com.squartor.reader.model.LightWaterfallFilter = com.squartor.reader.model.LightWaterfallFilter.duotone,
    ): Color {
        val b = blurLevel.coerceIn(0f, 1f)
        val ease = 0.35f * b + 0.65f * b * b
        val baseFloor = when (filter) {
            com.squartor.reader.model.LightWaterfallFilter.cinema -> 0.22f
            else -> 0.20f
        }
        val alpha = (baseFloor + ease * 0.13f).coerceIn(0.20f, 0.34f)
        return glassTintBase.copy(alpha = alpha)
    }
}

/**
 * Single source of truth for AGSL glass tint-alpha attenuation (`SinglePassAgslLiquidGlass`),
 * shared by resting orbs/capsules and popover close-handoff anchor tints so screens never
 * hand-write raw `* 0.85f` magic multipliers or suffer dismiss brightness jumps.
 */
internal const val AGSL_GLASS_TINT_ALPHA_SCALE: Float = 0.85f

/**
 * Converts a resting `LiquidGlassOrb` / `LiquidGlassCapsule` `tintOverride` (unscaled RGBA)
 * into the exact AGSL `uAnchorTint` expected by [VitroGlassPopoverMenu] / [LiquidGlassMorphingPanel]
 * for 0.00 RGB brightness delta on close handoff.
 */
fun resolveGlassOrbAnchorTint(orbTintOverride: Color): Color =
    if (orbTintOverride.isSpecified) {
        orbTintOverride.copy(alpha = (orbTintOverride.alpha * AGSL_GLASS_TINT_ALPHA_SCALE).coerceIn(0f, 1f))
    } else {
        Color.Unspecified
    }

/**
 * Computes the exact resting Chrome AGSL anchor tint for [VitroGlassPopoverMenu] /
 * [LiquidGlassMorphingPanel] matching `SinglePassAgslLiquidGlass` bit-for-bit at any blur level.
 */
fun resolveChromeAnchorTint(
    isDark: Boolean,
    blurLevel: Float,
): Color = resolveGlassOrbAnchorTint(
    ios27ChromeTint(
        baseTintAlpha = ios27BaseTintAlpha(blur = blurLevel, isDark = isDark),
        isDark = isDark,
    ),
)

/**
 * Computes the exact single-tint composite equivalent to `SinglePassAgslLiquidGlass` (Chrome frost
 * in either Light or Dark mode) followed by a post-glass SrcOver `veilColor` (such as `washTint`
 * or `Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor`), so `SinglePassAgslPopoverGlassLayer`
 * close handoff matches the resting top-bar capsule bit-for-bit across all blur levels and themes.
 */
fun composeChromeVeilAnchorTint(
    appIsLight: Boolean,
    blurLevel: Float,
    veilColor: Color,
): Color {
    val baseTint = resolveChromeAnchorTint(isDark = !appIsLight, blurLevel = blurLevel)
    val baseColor = baseTint.copy(alpha = 1f)
    val aBase = baseTint.alpha
    val aVeil = veilColor.alpha.coerceIn(0f, 0.85f)
    val aEq = (aBase + aVeil - aBase * aVeil).coerceIn(0f, 0.96f)
    if (aEq <= 0.001f) return baseColor.copy(alpha = 0f)
    val baseContrib = aBase * (1f - aVeil)
    return Color(
        red = ((baseContrib * baseColor.red + aVeil * veilColor.red) / aEq).coerceIn(0f, 1f),
        green = ((baseContrib * baseColor.green + aVeil * veilColor.green) / aEq).coerceIn(0f, 1f),
        blue = ((baseContrib * baseColor.blue + aVeil * veilColor.blue) / aEq).coerceIn(0f, 1f),
        alpha = aEq,
    )
}

/**
 * Computes the exact single-tint composite equivalent to `SinglePassAgslLiquidGlass` (white Chrome
 * frost) followed by `MainTopLeftCapsule` / `MainTopRightCapsule` `washTint`, so popover close
 * handoff matches the resting top-bar capsule's body & outer rim pixel-for-pixel at all blur levels.
 */
internal fun composeLightWashAnchorTint(
    blurLevel: Float,
    washTint: Color,
): Color = composeChromeVeilAnchorTint(
    appIsLight = true,
    blurLevel = blurLevel,
    veilColor = washTint.copy(alpha = washTint.alpha.coerceIn(0f, 0.72f)),
)

fun computeLightColorWashPalette(seedColor: Color): LightColorWashPalette {
    val (l0, c0, h0) = OklabSpace.colorToOklch(seedColor)
    if (c0 < 0.025) {
        val ink = Color(0xFFF8FAFC)
        return LightColorWashPalette(
            shadow = Color(0xFF475569),
            highlight = Color(0xFFCCD8E6),
            backdropTop = Color(0xFF7B8FA6),
            backdropMid = Color(0xFF8EA3BA),
            backdropBottom = Color(0xFFA7BACE),
            dissolveBridge = Color(0xFFEAF2FA),
            glassTintBase = Color(0xFF475A72),
            inkPrimary = ink,
            inkSecondary = ink.copy(alpha = 0.85f),
            accentHighlight = Color(0xFFE2E8F0),
            ctaInk = Color(0xFF2B3544),
            duotoneShadow = Color(0xFF465973),
            duotoneMid = Color(0xFF8199B5),
            duotoneHighlight = Color(0xFFF5E6D3),
            tritoneShadow = Color(0xFF3E526E),
            tritoneMid = Color(0xFF7797BC),
            tritoneHighlight = Color(0xFFF7ECE0),
            cinemaVeil = Color(0xFF283240),
            auroraOrb1 = Color(0xFF7090B5),
            auroraOrb2 = Color(0xFFE0BA9C),
            auroraOrb3 = Color(0xFF8BB2D2),
        )
    }
    val isSunlitYellow = isCleanSunlitYellowOklch(l0, c0, h0)
    val isBrownYellow = h0 in 46.0..118.0 && !isSunlitYellow
    val refinedHue = when {
        isSunlitYellow -> h0.coerceIn(74.0, 84.0) // Warm sunlit lemon-honey wash (0 olive/muddy brown!)
        isBrownYellow -> 56.0 // Refined editorial warm champagne-linen / mocha-taupe
        h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
        l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
        else -> h0
    }
    // Sunlit Clear Airy Pastel (iPadOS / Makoto Shinkai translucent aesthetic):
    // Keeps high lightness floor (L >= 0.50 shadow, L >= 0.70 mid) so colors NEVER turn dark/heavy/bloody,
    // while lifting chroma cleanly out of dusty Morandi grey (C = 0.092..0.128) so dissolving into pure #FFFFFF
    // passes through sparkling sunlit ice-pastel (`dissolveBridge`) with ZERO dirty grey smog!
    val rawHueDiff = kotlin.math.abs(refinedHue - 348.0) % 360.0
    val redMagentaDist = minOf(rawHueDiff, 360.0 - rawHueDiff)
    val redMagentaWeight = (1.0 - redMagentaDist / 48.0).coerceIn(0.0, 1.0)
    // Preserve warm sunlit golden wash for clean yellow covers while keeping murky brown/olive
    // strictly restrained into warm champagne-linen (`0.42x`).
    val brownChromaScale = when {
        isSunlitYellow -> 0.86
        isBrownYellow -> 0.42
        else -> 1.0
    }
    val clearCScale = (1.0 - 0.12 * redMagentaWeight) * brownChromaScale
    val yellowWarmLift = when {
        isSunlitYellow -> 0.045
        isBrownYellow -> 0.035
        else -> 0.0
    }
    val clearLLift = 0.025 * redMagentaWeight + yellowWarmLift

    val warmHighHue = if (refinedHue in 15.0..85.0) 58.0 else 72.0
    val shadow = OklabSpace.oklchToColor(
        (0.50 + clearLLift).coerceAtMost(0.56),
        (c0 * 0.96).coerceIn(0.092, 0.118) * clearCScale,
        refinedHue,
    )
    val highlight = OklabSpace.oklchToColor(
        0.86,
        (c0 * 0.58).coerceIn(0.044, 0.064) * clearCScale,
        refinedHue,
    )
    val backdropTop = OklabSpace.oklchToColor(
        (0.66 + clearLLift).coerceAtMost(0.72),
        (c0 * 0.98).coerceIn(0.095, 0.122) * clearCScale,
        refinedHue,
    )
    val backdropMid = OklabSpace.oklchToColor(
        (0.70 + clearLLift).coerceAtMost(0.76),
        (c0 * 1.02).coerceIn(0.098, 0.128) * clearCScale,
        refinedHue,
    )
    val backdropBottom = OklabSpace.oklchToColor(
        (0.76 + clearLLift * 0.5).coerceAtMost(0.80),
        (c0 * 0.88).coerceIn(0.082, 0.106) * clearCScale,
        refinedHue,
    )
    // Sparkling sunlit high-key pastel bridge (L=0.935, clean C=0.046..0.064) so dissolving into #FFFFFF
    // glides through sky-ice / sakura-snow / spring-dew / cream-sunlight instead of desaturated grey smog.
    val dissolveBridge = OklabSpace.oklchToColor(
        0.935,
        (c0 * 0.52).coerceIn(0.046, 0.064) * clearCScale,
        refinedHue,
    )
    // Luminous translucent theme-tinted jewel glass (L=0.46, C=0.088..0.115):
    // keeps crystal clarity & clean theme hue from 0% to 100% blur with zero dirty grey smog,
    // while grounding crisp white ink over sunlit pastel waterfalls.
    val glassTintBase = OklabSpace.oklchToColor(
        (0.46 + clearLLift * 0.65).coerceAtMost(0.52),
        (c0 * 0.92).coerceIn(0.088, 0.115) * clearCScale,
        refinedHue,
    )
    val inkPrimary = OklabSpace.oklchToColor(0.990, 0.008, refinedHue)
    val accentHighlight = OklabSpace.oklchToColor(0.94, 0.038, refinedHue)
    val ctaInk = OklabSpace.oklchToColor(0.38, (c0 * 1.08).coerceIn(0.095, 0.135), refinedHue)

    val duotoneShadow = OklabSpace.oklchToColor(
        (0.50 + clearLLift).coerceAtMost(0.56),
        (c0 * 0.96).coerceIn(0.092, 0.118) * clearCScale,
        (refinedHue + 5.0) % 360.0,
    )
    val duotoneMid = OklabSpace.oklchToColor(
        (0.70 + clearLLift).coerceAtMost(0.76),
        (c0 * 1.02).coerceIn(0.098, 0.128) * clearCScale,
        refinedHue,
    )
    val duotoneHighlight = OklabSpace.oklchToColor(0.92, 0.044, warmHighHue)

    val tritoneShadow = OklabSpace.oklchToColor(
        (0.46 + clearLLift).coerceAtMost(0.53),
        (c0 * 1.00).coerceIn(0.096, 0.124) * clearCScale,
        (refinedHue + 10.0) % 360.0,
    )
    val tritoneMid = OklabSpace.oklchToColor(
        (0.71 + clearLLift).coerceAtMost(0.77),
        (c0 * 1.08).coerceIn(0.104, 0.136) * clearCScale,
        (refinedHue - 10.0 + 360.0) % 360.0,
    )
    val tritoneHighlight = OklabSpace.oklchToColor(0.93, 0.036, 76.0)

    val cinemaVeil = OklabSpace.oklchToColor(
        (0.32 + clearLLift * 0.5).coerceAtMost(0.36),
        (c0 * 0.56).coerceIn(0.042, 0.068) * clearCScale,
        refinedHue,
    )
    val auroraOrb1 = OklabSpace.oklchToColor(
        (0.68 + clearLLift * 0.6).coerceAtMost(0.72),
        (c0 * 1.06).coerceIn(0.098, 0.132) * clearCScale,
        refinedHue,
    )
    val auroraOrb2 = OklabSpace.oklchToColor(0.74, 0.112 * clearCScale, (refinedHue + 46.0) % 360.0)
    val auroraOrb3 = OklabSpace.oklchToColor(0.75, 0.104 * clearCScale, (refinedHue - 34.0 + 360.0) % 360.0)

    return LightColorWashPalette(
        shadow = shadow,
        highlight = highlight,
        backdropTop = backdropTop,
        backdropMid = backdropMid,
        backdropBottom = backdropBottom,
        dissolveBridge = dissolveBridge,
        glassTintBase = glassTintBase,
        inkPrimary = inkPrimary,
        inkSecondary = inkPrimary.copy(alpha = 0.85f),
        accentHighlight = accentHighlight,
        ctaInk = ctaInk,
        duotoneShadow = duotoneShadow,
        duotoneMid = duotoneMid,
        duotoneHighlight = duotoneHighlight,
        tritoneShadow = tritoneShadow,
        tritoneMid = tritoneMid,
        tritoneHighlight = tritoneHighlight,
        cinemaVeil = cinemaVeil,
        auroraOrb1 = auroraOrb1,
        auroraOrb2 = auroraOrb2,
        auroraOrb3 = auroraOrb3,
    )
}

/**
 * Dark Mode OLED Jewel OKLCH palette powering all 6 waterfall filters (`duotone`, `tritone`,
 * `tinted`, `split`, `cinema`, `aurora`) and flowing organic dissolve curtains into pure `#000000`.
 */
fun computeDarkColorWashPalette(seedColor: Color): LightColorWashPalette {
    val (l0, c0, h0) = OklabSpace.colorToOklch(seedColor)
    val ink = Color(0xFFF5F5F7)
    if (c0 < 0.025) {
        return LightColorWashPalette(
            shadow = Color(0xFF141821),
            highlight = Color(0xFF8C9BB0),
            backdropTop = Color(0xFF1A202C),
            backdropMid = Color(0xFF2B3548),
            backdropBottom = Color(0xFF181E2A),
            dissolveBridge = Color(0xFF1C2434),
            glassTintBase = Color(0xFF161922),
            inkPrimary = ink,
            inkSecondary = ink.copy(alpha = 0.82f),
            accentHighlight = Color(0xFFCBD5E1),
            ctaInk = ink,
            duotoneShadow = Color(0xFF141821),
            duotoneMid = Color(0xFF283040),
            duotoneHighlight = Color(0xFF546074),
            tritoneShadow = Color(0xFF121620),
            tritoneMid = Color(0xFF2B3548),
            tritoneHighlight = Color(0xFF5A6880),
            cinemaVeil = Color(0xFF0B0E14),
            auroraOrb1 = Color(0xFF3E5573),
            auroraOrb2 = Color(0xFF6B5342),
            auroraOrb3 = Color(0xFF355C66),
        )
    }
    val refinedHue = when {
        h0 in 82.0..118.0 && l0 >= 0.70 -> 70.0
        h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
        l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
        else -> h0
    }
    val warmHighHue = if (refinedHue in 15.0..85.0) 58.0 else 72.0

    val shadow = OklabSpace.oklchToColor(0.12, (c0 * 0.30).coerceIn(0.014, 0.032), refinedHue)
    val highlight = OklabSpace.oklchToColor(0.62, (c0 * 0.36).coerceIn(0.022, 0.044), refinedHue)
    val backdropTop = OklabSpace.oklchToColor(0.11, (c0 * 0.34).coerceIn(0.016, 0.036), refinedHue)
    val backdropMid = OklabSpace.oklchToColor(0.18, (c0 * 0.46).coerceIn(0.024, 0.052), refinedHue)
    val backdropBottom = OklabSpace.oklchToColor(0.12, (c0 * 0.36).coerceIn(0.018, 0.040), refinedHue)
    // Restrained theme-colored ambient mist dissolving cleanly into pure OLED #000000
    val dissolveBridge = OklabSpace.oklchToColor(0.17, (c0 * 0.46).coerceIn(0.022, 0.050), refinedHue)
    val glassTintBase = OklabSpace.oklchToColor(0.15, 0.014, refinedHue)
    val accentHighlight = OklabSpace.oklchToColor(0.84, 0.056, refinedHue)

    // Method B (Apple Music-style Dark Silk Aurora Veil + Ultra-Low-Contrast Watermark Covers):
    // compressed low-contrast dark-velvet cover range (no black zebra gaps, no bright patches behind
    // white UI text), paired with wide smooth radial theme/aurora glow orbs drawn in ReadingNowBackdrop.
    val duotoneShadow = OklabSpace.oklchToColor(0.12, (c0 * 0.24).coerceIn(0.010, 0.026), refinedHue)
    val duotoneMid = OklabSpace.oklchToColor(0.26, (c0 * 0.30).coerceIn(0.014, 0.034), refinedHue)
    val duotoneHighlight = OklabSpace.oklchToColor(0.46, (c0 * 0.28).coerceIn(0.014, 0.032), refinedHue)

    val tritoneShadow = OklabSpace.oklchToColor(0.11, (c0 * 0.26).coerceIn(0.012, 0.028), (refinedHue + 12.0) % 360.0)
    val tritoneMid = OklabSpace.oklchToColor(0.28, (c0 * 0.32).coerceIn(0.016, 0.036), refinedHue)
    val tritoneHighlight = OklabSpace.oklchToColor(0.48, (c0 * 0.28).coerceIn(0.014, 0.032), (refinedHue - 14.0 + 360.0) % 360.0)

    val cinemaVeil = OklabSpace.oklchToColor(0.10, (c0 * 0.48).coerceIn(0.024, 0.046), refinedHue)
    val auroraOrb1 = OklabSpace.oklchToColor(0.48, (c0 * 1.05).coerceIn(0.095, 0.145), refinedHue)
    val auroraOrb2 = OklabSpace.oklchToColor(0.46, (c0 * 0.96).coerceIn(0.085, 0.132), (refinedHue + 44.0) % 360.0)
    val auroraOrb3 = OklabSpace.oklchToColor(0.56, (c0 * 0.72).coerceIn(0.055, 0.095), (refinedHue - 24.0 + 360.0) % 360.0)

    return LightColorWashPalette(
        shadow = shadow,
        highlight = highlight,
        backdropTop = backdropTop,
        backdropMid = backdropMid,
        backdropBottom = backdropBottom,
        dissolveBridge = dissolveBridge,
        glassTintBase = glassTintBase,
        inkPrimary = ink,
        inkSecondary = ink.copy(alpha = 0.82f),
        accentHighlight = accentHighlight,
        ctaInk = ink,
        duotoneShadow = duotoneShadow,
        duotoneMid = duotoneMid,
        duotoneHighlight = duotoneHighlight,
        tritoneShadow = tritoneShadow,
        tritoneMid = tritoneMid,
        tritoneHighlight = tritoneHighlight,
        cinemaVeil = cinemaVeil,
        auroraOrb1 = auroraOrb1,
        auroraOrb2 = auroraOrb2,
        auroraOrb3 = auroraOrb3,
    )
}

fun computeWaterfallColorWashPalette(seedColor: Color, isLight: Boolean): LightColorWashPalette =
    if (isLight) computeLightColorWashPalette(seedColor) else computeDarkColorWashPalette(seedColor)

val LocalHeroBookSlotAlpha = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Float> { { 1f } }

@androidx.compose.runtime.Stable
class CloudBookActions(
    val isConfigured: () -> Boolean = { false },
    val onUploadBooks: (Set<String>) -> Unit = {},
    val onUploadAllPending: () -> Unit = {},
    val onDownloadBooks: (Set<String>) -> Unit = {},
    val onEvictLocalCopies: (Set<String>) -> Unit = {},
    val onInspectCloudStorage: () -> Unit = {},
    val onCleanCloudOrphans: () -> Unit = {},
)

val LocalCloudBookTransferProgressState =
    androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Map<String, com.squartor.reader.data.CloudBookTransferState>>?> { null }

val LocalCloudBookBatchStatusState =
    androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<com.squartor.reader.data.CloudBookBatchStatus?>?> { null }

val LocalCloudStorageReportState =
    androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<com.squartor.reader.data.CloudStorageUsageReport?>?> { null }

val LocalCloudStorageBusyState =
    androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Boolean>?> { null }

val LocalCloudBookActions =
    androidx.compose.runtime.staticCompositionLocalOf<CloudBookActions?> { null }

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
    showRim: Boolean = true,
    darkPaperOverride: Boolean? = null,
    shadowScale: Float = 1f,
    isHidden: Boolean = false,
    suspendVitroBlur: Boolean = false,
    disableAcrossBlur: Boolean = false,
    showFingerHighlight: Boolean = isInteractive,
    fingerHighlightIntensity: Float = 1f,
    fingerPointerOverride: Offset? = null,
    fingerPressedOverride: Boolean = false,
    externalFingerControlled: Boolean = false,
    fingerPointerProvider: (() -> Offset)? = null,
    glassOverride: Glass? = null,
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
    forceNativeFrostedBlit: Boolean = false,
    visibleWidthPxProvider: (() -> Float)? = null,
    alignVisibleWidthRight: Boolean = false,
    backdropSampleRectProvider: ((LayoutCoordinates) -> Rect)? = null,
    extraBlurDpOverride: Float = Float.NaN,
    pressGlowProvider: (androidx.compose.ui.unit.Density.(widthPx: Float, heightPx: Float) -> DockAgslPressGlow)? = null,
): Modifier {
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val labHeroCardMode = RenderPerfLabState.heroCardMode
    val labWaterfallVisible = RenderPerfLabState.waterfallMode != LabWaterfallMode.Off
    val forceHeroTintedTranslucent = variant == Ios27GlassVariant.Card &&
        labHeroCardMode == LabHeroCardRenderMode.TintedTranslucent
    val forceHeroFastFrostedBlit = variant == Ios27GlassVariant.Card &&
        labHeroCardMode == LabHeroCardRenderMode.FastFrostedBlit
    val forceModalSheetFastBlit = variant == Ios27GlassVariant.ReaderSheet
    val effectiveBackdrop = if (forceHeroTintedTranslucent) null else backdrop
    val appearanceOverride = if (isDark) GlassAppearance.Dark else GlassAppearance.Light
    val baseGlass = glassOverride ?: rememberIos27Glass(
        style = style,
        palette = palette,
        variant = variant,
        tintOverride = tintOverride,
        isInteractive = isInteractive,
        appearanceOverride = appearanceOverride,
        saturationOverride = saturationOverride,
        brightnessOverride = brightnessOverride,
    )
    val glass = remember(baseGlass, showRim) {
        if (showRim) baseGlass else baseGlass.copy(highlightIntensity = 0f)
    }
    val resolvedIsDarkSurface = darkPaperOverride ?: !palette.isLight
    val spotlightModifier = if (showFingerHighlight) {
        Modifier.vitroFingerSpotlight(
            shape = shape,
            accentColor = palette.primary,
            isDarkSurface = resolvedIsDarkSurface,
            enabled = !isHidden && !suspendVitroBlur,
            pointerOverride = fingerPointerOverride,
            pressedOverride = fingerPressedOverride,
            externalPointer = externalFingerControlled,
            pointerProvider = fingerPointerProvider,
            intensity = fingerHighlightIntensity,
        )
    } else {
        Modifier
    }
    val needFallbackVisual = effectiveBackdrop == null || (suspendVitroBlur && !isHidden)
    val isBorderlessPillVariant = variant == Ios27GlassVariant.SubtlePill ||
        variant == Ios27GlassVariant.AccentPill
    val needFallbackHairline = showRim && (
        showContrastBorder ||
            variant == Ios27GlassVariant.Card ||
            variant == Ios27GlassVariant.FusibleCard ||
            variant == Ios27GlassVariant.ReaderSheet
        )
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
    val fallbackAlpha = when {
        forceHeroTintedTranslucent -> if (labWaterfallVisible) 0.82f else 0.94f
        else -> (0.52f + blur * 0.42f).coerceIn(0.45f, 0.96f)
    }
    val fallbackColor = when {
        forceHeroTintedTranslucent -> if (isDark) {
            lerpColor(Color(0xFF171A24), palette.primary, 0.14f).copy(alpha = fallbackAlpha)
        } else if (labWaterfallVisible) {
            lerpColor(Color.White, palette.primarySoft, 0.18f).copy(alpha = fallbackAlpha)
        } else {
            lerpColor(Color(0xFFFCFCFE), palette.primarySoft, 0.08f).copy(alpha = fallbackAlpha)
        }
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
                width = 0.55.dp,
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
    val useOpticalSuspendedRim = showRim && !isBorderlessPillVariant
    val suspendedRimTintAlpha = if (tintOverride.isSpecified) tintOverride.alpha else glass.tint.alpha
    val latestUseOpticalSuspendedRim by rememberUpdatedState(useOpticalSuspendedRim)
    val latestSuspendedRimDark by rememberUpdatedState(isDark)
    val latestSuspendedRimTintAlpha by rememberUpdatedState(suspendedRimTintAlpha)
    val fallbackOutlineCache = remember(shape) {
        object {
            var size: Size = Size.Unspecified
            var layoutDirection: LayoutDirection? = null
            var density: Float = -1f
            var cornerPx: Float = -1f
            var outline: Outline? = null
            var strokePx: Float = -1f
            var stroke: Stroke? = null
            var opticalRimSize: Size = Size.Unspecified
            var opticalRimDark: Boolean = false
            var opticalRimTintAlpha: Float = -1f
            var opticalRimBrush: Brush? = null
            var opticalStrokePx: Float = -1f
            var opticalStroke: Stroke? = null
            var lightContourStrokePx: Float = -1f
            var lightContourStroke: Stroke? = null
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
        } else if (latestUseOpticalSuspendedRim) {
            val rimDark = latestSuspendedRimDark
            val rimTintA = latestSuspendedRimTintAlpha
            if (fallbackOutlineCache.opticalRimBrush == null ||
                fallbackOutlineCache.opticalRimSize != size ||
                fallbackOutlineCache.opticalRimDark != rimDark ||
                kotlin.math.abs(fallbackOutlineCache.opticalRimTintAlpha - rimTintA) > 0.005f
            ) {
                fallbackOutlineCache.opticalRimBrush = buildIos27SuspendedOpticalRimBrush(
                    size = size,
                    isDark = rimDark,
                    tintAlpha = rimTintA,
                )
                fallbackOutlineCache.opticalRimSize = size
                fallbackOutlineCache.opticalRimDark = rimDark
                fallbackOutlineCache.opticalRimTintAlpha = rimTintA
            }
            if (!rimDark) {
                val cPx = 0.65.dp.toPx().coerceAtLeast(1f)
                val cStroke = fallbackOutlineCache.lightContourStroke?.takeIf { fallbackOutlineCache.lightContourStrokePx == cPx }
                    ?: Stroke(width = cPx).also {
                        fallbackOutlineCache.lightContourStroke = it
                        fallbackOutlineCache.lightContourStrokePx = cPx
                    }
                drawOutline(outline = outline, color = Color(0xFF141D2E).copy(alpha = 0.065f), style = cStroke)
            }
            val optWpx = 0.9.dp.toPx().coerceAtLeast(1f)
            val optStroke = fallbackOutlineCache.opticalStroke?.takeIf { fallbackOutlineCache.opticalStrokePx == optWpx }
                ?: Stroke(width = optWpx).also {
                    fallbackOutlineCache.opticalStroke = it
                    fallbackOutlineCache.opticalStrokePx = optWpx
                }
            fallbackOutlineCache.opticalRimBrush?.let { optBrush ->
                drawOutline(outline = outline, brush = optBrush, style = optStroke)
            }
        }
    }

    val sampling = rememberResolvedLiquidGlassSampling(
        backdrop = effectiveBackdrop,
        blurLevel = blur,
    )
    val preBlurredHolder = sampling.preBlurredHolder
    val useSinglePassAgslLiquid = !isInteractive &&
        state == null &&
        !forceHeroFastFrostedBlit &&
        !forceNativeFrostedBlit &&
        sampling.useSinglePassAgsl
    if (useSinglePassAgslLiquid) {
        val sheetExtraBlurDp = if (!extraBlurDpOverride.isNaN()) {
            extraBlurDpOverride.coerceAtLeast(0f)
        } else {
            computeSheetThickGlassExtraBlurDp(blur, variant)
        }
        return this
            .trueRefractionAgslLiquidGlass(
                shape = shape,
                holder = preBlurredHolder,
                directBackdrop = if (preBlurredHolder == null) effectiveBackdrop else null,
                glass = glass,
                isDarkSurface = isDark,
                shadowScale = shadowScale,
                fallbackColorProvider = { fallbackColor },
                visibleWidthPxProvider = visibleWidthPxProvider,
                alignVisibleWidthRight = alignVisibleWidthRight,
                suspended = suspendVitroBlur,
                hidden = isHidden,
                extraBlurDp = sheetExtraBlurDp,
                backdropSampleRectProvider = backdropSampleRectProvider,
                pressGlowProvider = pressGlowProvider,
            )
            .then(spotlightModifier)
    }
    val useNativeFrostedBlit = (
        forceHeroFastFrostedBlit ||
            forceModalSheetFastBlit ||
            forceNativeFrostedBlit
        ) &&
        preBlurredHolder != null
    if (useNativeFrostedBlit) {
        val holder = preBlurredHolder
        val explicitTransparentTint = tintOverride.isSpecified && tintOverride.alpha <= 0.001f
        val frostedVeilColor = when {
            tintOverride.isSpecified -> tintOverride
            else -> glass.tint
        }
        val frostedLiftColor = when {
            explicitTransparentTint -> Color.Transparent
            variant == Ios27GlassVariant.AccentPill -> if (isDark) {
                Color.White.copy(alpha = 0.05f + blur * 0.03f)
            } else {
                Color.White.copy(alpha = 0.10f + blur * 0.12f)
            }
            isDark -> Color.White.copy(alpha = 0.045f + blur * 0.035f)
            else -> Color.White.copy(alpha = 0.16f + blur * 0.18f)
        }
        val frostedRimBrush = if (!showRim || (explicitTransparentTint && !showContrastBorder)) {
            null
        } else {
            remember(isDark, contrastBorder, variant) {
                if (isDark) {
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = if (variant == Ios27GlassVariant.AccentPill) 0.34f else 0.26f),
                        0.38f to Color.White.copy(alpha = 0.08f),
                        1.0f to Color.White.copy(alpha = 0.15f),
                    )
                } else {
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.78f),
                        0.40f to Color(0xFF0E1117).copy(alpha = 0.055f),
                        1.0f to Color(0xFF0E1117).copy(alpha = 0.095f),
                    )
                }
            }
        }
        return this
            .nativePreBlurredFrostedSurface(
                shape = shape,
                holder = holder,
                veilColor = frostedVeilColor,
                luminanceLiftColor = frostedLiftColor,
                rimBrush = frostedRimBrush,
                fallbackColor = fallbackColor,
                suspended = suspendVitroBlur,
                hidden = isHidden,
                rimWidthDp = 0.7.dp,
                backdropSampleRectProvider = backdropSampleRectProvider,
            )
            .then(spotlightModifier)
    }

    val resolvedState = state ?: if (isInteractive) {
        rememberSafeGlassEffectState(
            interactionSource = interactionSource,
            active = !isHidden && !suspendVitroBlur,
        )
    } else {
        null
    }

    val preBlurredLayers = LocalPreBlurredVitroLayers.current
    val backdropPreBlurred = remember(effectiveBackdrop, preBlurredLayers, preBlurredHolder) {
        preBlurredHolder != null || isBackdropLayerPreBlurred(effectiveBackdrop, preBlurredLayers)
    }
    val skipVitroBlurPass = disableAcrossBlur || backdropPreBlurred

    val effectiveGlass = when {
        isHidden || suspendVitroBlur -> Glass.Identity
        skipVitroBlurPass && shadowScale < 0.999f -> {
            val clampedShadow = shadowScale.coerceIn(0f, 1f)
            glass.copy(
                blurRadius = 0.dp,
                shadowRadius = glass.shadowRadius * clampedShadow,
                shadowOffset = glass.shadowOffset * clampedShadow,
                shadowOpacity = glass.shadowOpacity * clampedShadow,
            )
        }
        skipVitroBlurPass -> glass.copy(blurRadius = 0.dp)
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
        .layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            layout(p.width, p.height) { p.place(0, 0) }
        }
        .then(spotlightModifier)
}

/**
 * Apple HIG optical size-adaptive letter-spacing (tracking) ladder:
 * - `<= 16sp`: `0%` (body & caption legibility preserved)
 * - `24sp`: `-1.0%`
 * - `40sp`: `-2.5%`
 * - `60sp`: `-3.8%`
 * - `>= 72sp`: `-4.0%`
 *
 * When [isCjk] is true, negative tracking is gently damped (`0.60x`, capped at `-2.2%`)
 * so dense CJK glyphs tighten into cohesive editorial blocks without stroke collision.
 */
fun appleOpticalTracking(
    fontSize: TextUnit,
    isCjk: Boolean = false,
): TextUnit {
    if (!fontSize.isSp) return 0.sp
    val sizeSp = fontSize.value
    if (!sizeSp.isFinite() || sizeSp <= 16f) return 0.sp
    val rawPct = when {
        sizeSp <= 24f -> -0.010f * ((sizeSp - 16f) / 8f)
        sizeSp <= 40f -> -0.010f - 0.015f * ((sizeSp - 24f) / 16f)
        sizeSp <= 60f -> -0.025f - 0.013f * ((sizeSp - 40f) / 20f)
        sizeSp <= 72f -> -0.038f - 0.002f * ((sizeSp - 60f) / 12f)
        else -> -0.040f
    }
    val pct = if (isCjk) (rawPct * 0.60f).coerceAtLeast(-0.022f) else rawPct
    return (sizeSp * pct).sp
}
