package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp
import com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun iosSettingsCanvasBackground(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFFF2F2F7) else Color(0xFF000000)

internal fun settingsMonochromeIconTint(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFF161E30).copy(alpha = 0.84f)
    else Color(0xFFF2F6FF).copy(alpha = 0.88f)

/**
 * 设置页主题色的唯一来源：Hero 封面图（settings_hero_*）提取出的主/辅色。
 */
internal object SettingsHeroTheme {
    private val fallbackPrimary = Color(0xFFDE667B)
    private val fallbackSecondary = Color(0xFFCDA9C6)
    private const val PINK_CENTER_HUE = 350f

    var primary by mutableStateOf(fallbackPrimary)
        private set
    var secondary by mutableStateOf(fallbackSecondary)
        private set

    fun update(pair: Pair<Color, Color>) {
        if (primary != pair.first) primary = pair.first
        if (secondary != pair.second) secondary = pair.second
    }

    private fun pinkScore(c: Color): Float {
        val h = hsv(c)
        val raw = kotlin.math.abs(h[0] - PINK_CENTER_HUE)
        val dist = if (raw > 180f) 360f - raw else raw
        if (dist > 42f || h[1] < 0.12f) return 0f
        return (1f - dist / 42f) * (0.4f + h[1])
    }

    fun themed(raw: Pair<Color, Color>): Pair<Color, Color> {
        val a = pinkScore(raw.first)
        val b = pinkScore(raw.second)
        if (maxOf(a, b) < 0.18f) return fallbackPrimary to raw.first
        val (pink, other) = if (a >= b) raw.first to raw.second else raw.second to raw.first
        return lerpColor(pink, fallbackPrimary, 0.50f) to other
    }

    private fun hsv(c: Color): FloatArray {
        val out = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (c.red * 255f + 0.5f).toInt(),
            (c.green * 255f + 0.5f).toInt(),
            (c.blue * 255f + 0.5f).toInt(),
            out,
        )
        return out
    }

    fun accent(isLight: Boolean, base: Color = primary): Color {
        val h = hsv(base)
        val s = if (isLight) h[1].coerceIn(0.48f, 0.70f) else h[1].coerceIn(0.32f, 0.58f)
        val v = if (isLight) h[2].coerceIn(0.82f, 0.90f) else h[2].coerceIn(0.90f, 1f)
        return Color.hsv(h[0], s, v)
    }

    fun heroBrandInk(base: Color = primary): Color {
        val h = hsv(base)
        return Color.hsv(h[0], 0.24f, 0.17f)
    }

    fun heroVersionInk(base: Color = primary): Color {
        val h = hsv(base)
        return Color.hsv(h[0], 0.20f, 0.34f)
    }

    fun accentSoft(isLight: Boolean, base: Color = primary): Color {
        val h = hsv(base)
        return if (isLight) {
            Color.hsv(h[0], h[1].coerceIn(0.40f, 0.80f), (h[2] * 0.82f).coerceIn(0.55f, 0.74f))
        } else {
            Color.hsv(h[0], (h[1] * 0.55f).coerceIn(0.16f, 0.40f), 1f)
        }
    }

    fun dockSoft(isLight: Boolean, base: Color = primary): Color =
        lerpColor(base, Color.White, if (isLight) 0.82f else 0.70f)
}

internal fun settingsGlassSurfaceTint(
    palette: AppPalette,
    heroAccentColor: Color = SettingsHeroTheme.primary,
    activeTint: Color? = null,
): Color = when {
    activeTint != null -> activeTint.copy(alpha = if (palette.isLight) 0.16f else 0.20f)
    !palette.isLight -> lerpColor(Color(0xFF1B1719), heroAccentColor, 0.16f).copy(alpha = 0.36f)
    else -> Color.Unspecified
}

internal fun settingsAccentColor(
    palette: AppPalette,
    heroAccentColor: Color = SettingsHeroTheme.primary,
): Color = SettingsHeroTheme.accent(palette.isLight, heroAccentColor)

@Composable
internal fun rememberSettingsAccentPalette(
    palette: AppPalette,
    heroAccentColor: Color = SettingsHeroTheme.primary,
): AppPalette {
    val accent = settingsAccentColor(palette, heroAccentColor)
    val accentSoft = SettingsHeroTheme.accentSoft(palette.isLight, heroAccentColor)
    return remember(palette, accent, accentSoft) {
        palette.copy(
            primary = accent,
            primarySoft = accentSoft,
        )
    }
}

internal fun settingsHairlineDividerColor(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFF131826).copy(alpha = 0.065f)
    else Color.White.copy(alpha = 0.08f)

@Composable
internal fun SettingsRowDivider(
    palette: AppPalette,
    startIndent: Dp = 16.dp,
    endIndent: Dp = 16.dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(0.5.dp)
            .background(settingsHairlineDividerColor(palette)),
    )
}

internal object SettingsHeroBitmapCache {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, ImageBitmap>()

    fun get(resId: Int): ImageBitmap? = cache[resId]

    fun prewarm(context: Context, resId: Int): ImageBitmap? {
        cache[resId]?.let { return it }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, resId)?.asImageBitmap()
        }.getOrNull() ?: return null
        cache.putIfAbsent(resId, bmp)
        return cache[resId] ?: bmp
    }
}

@Composable
internal fun rememberSettingsHeroPainter(resId: Int): Painter {
    val context = LocalContext.current
    val cached = SettingsHeroBitmapCache.get(resId)
    var asyncBitmap by remember(resId) { mutableStateOf(cached) }
    LaunchedEffect(context, resId) {
        if (asyncBitmap == null) {
            asyncBitmap = withContext(Dispatchers.Default) {
                SettingsHeroBitmapCache.prewarm(context, resId)
            }
        }
    }
    val bmp = cached ?: asyncBitmap
    return if (bmp != null) {
        remember(bmp) { BitmapPainter(bmp, filterQuality = FilterQuality.High) }
    } else {
        painterResource(id = resId)
    }
}

internal val LocalSettingsModalBackdrop = androidx.compose.runtime.staticCompositionLocalOf<GlassSceneBackdrop?> { null }

internal class SettingsSharedSubPagePreBlurHost(
    val preBlur: com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop,
    val signatureState: androidx.compose.runtime.MutableLongState,
)

internal class SettingsCatalogGlassEnv {
    var backdrop by mutableStateOf<GlassSceneBackdrop?>(null)
    var preBlurredBackdrops by mutableStateOf<List<com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop>>(emptyList())
    var preBlurredLayers by mutableStateOf<List<androidx.compose.ui.graphics.layer.GraphicsLayer>>(emptyList())
    var heroPrimaryColor by mutableStateOf(SettingsHeroTheme.primary)
}

internal val LocalSettingsSharedSubPagePreBlur =
    androidx.compose.runtime.compositionLocalOf<SettingsSharedSubPagePreBlurHost?> { null }

internal val LocalSettingsSubPageTransitionSettled =
    androidx.compose.runtime.compositionLocalOf { true }

internal val LocalSubPageCanScroll =
    androidx.compose.runtime.compositionLocalOf { false }

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun SettingsUnifiedGlassBackdropHost(
    palette: AppPalette,
    heroPrimaryColor: Color,
    modifier: Modifier = Modifier,
    useSharedSubPagePreBlur: Boolean = false,
    drawAtmosphereBackground: Boolean = true,
    catalogGlassEnv: SettingsCatalogGlassEnv? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = LocalReadingStyle.current
    val density = LocalDensity.current
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val topGlowHeightPx = with(density) { (topInset + 166.dp).toPx().roundToInt() }
    val parentModalBackdrop = LocalVitroBackdrop.current
    val existingPreBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val existingPreBlurredLayers = LocalPreBlurredVitroLayers.current
    val sharedSubPageHost = if (useSharedSubPagePreBlur) LocalSettingsSharedSubPagePreBlur.current else null

    val glowSig = remember(
        palette.isLight,
        heroPrimaryColor.toArgb(),
        topGlowHeightPx,
        (style.glassBlurLevel * 100f).roundToInt(),
    ) {
        settingsAtmosphereGlowSignature(
            isLight = palette.isLight,
            accentColor = heroPrimaryColor,
            topGlowHeightPx = topGlowHeightPx,
            glassBlurLevel = style.glassBlurLevel,
        )
    }
    val reuseResidentPreBlur = sharedSubPageHost != null &&
        sharedSubPageHost.preBlur.backdrop != null &&
        sharedSubPageHost.preBlur.hasBaked

    val bgCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val bgPreBlur = if (!reuseResidentPreBlur) {
        rememberSharedPreBlurredVitroBackdrop(enabled = true)
    } else {
        null
    }
    DisposableEffect(bgPreBlur) {
        onDispose { bgPreBlur?.releaseOffscreen() }
    }
    LaunchedEffect(reuseResidentPreBlur, bgCoordsState.value != null, palette.isLight, style.glassBlurLevel) {
        val localPreBlur = bgPreBlur
        if (localPreBlur != null && !reuseResidentPreBlur && bgCoordsState.value != null) {
            androidx.compose.runtime.withFrameNanos { }
            localPreBlur.notifyReadyIfBaked()
        }
    }

    val fullBlurDp = remember(style.glassBlurLevel) {
        computeSharedPreBlurFullResDp(
            blurLevel = style.glassBlurLevel,
        ).coerceAtLeast(0.75f)
    }
    val dsScale = remember(style.glassBlurLevel) {
        resolvePreBlurDownsampleScale(
            blurLevel = style.glassBlurLevel.coerceAtLeast(0.05f),
            liquidPreBlurScale = 0.5f,
        )
    }

    val resolvedPreBlur = if (reuseResidentPreBlur) requireNotNull(sharedSubPageHost).preBlur else bgPreBlur
    val activeGlassBackdrop = resolvedPreBlur?.backdrop
    val mergedPreBlurredBackdrops = remember(existingPreBlurredBackdrops, resolvedPreBlur) {
        if (resolvedPreBlur?.backdrop != null) {
            existingPreBlurredBackdrops + resolvedPreBlur
        } else {
            existingPreBlurredBackdrops
        }
    }
    val mergedPreBlurredLayers = remember(existingPreBlurredLayers, resolvedPreBlur) {
        if (resolvedPreBlur?.backdrop != null) {
            existingPreBlurredLayers + resolvedPreBlur.outputLayer
        } else {
            existingPreBlurredLayers
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (reuseResidentPreBlur) {
            if (drawAtmosphereBackground) {
                SettingsThemeAtmosphereGlow(
                    palette = palette,
                    accentColor = heroPrimaryColor,
                    topGlowHeightPx = topGlowHeightPx,
                )
            }
        } else {
            val localBgPreBlur = bgPreBlur
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (bgCoordsState.value !== coords) {
                            bgCoordsState.value = coords
                        }
                        if (localBgPreBlur != null && coords.isAttached) {
                            localBgPreBlur.attachSourceCoords(coords = coords)
                        }
                    }
                    .drawWithContent {
                        this@drawWithContent.drawContent()
                        if (dsScale > 0.01f && localBgPreBlur != null) {
                            val resolvedCoords = bgCoordsState.value?.takeIf { it.isAttached }
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (resolvedCoords != null && wPx > 4 && hPx > 4) {
                                val glowBmp = SettingsAtmosphereGlowBitmapCache.getOrRender(
                                    fullW = wPx,
                                    fullH = hPx,
                                    baseCanvas = iosSettingsCanvasBackground(palette),
                                    accentColor = heroPrimaryColor,
                                    isLight = palette.isLight,
                                    topGlowHeightPx = topGlowHeightPx,
                                )
                                localBgPreBlur.bakeImageBitmap(
                                    drawScope = this,
                                    bitmap = glowBmp,
                                    fullResBlurPx = fullBlurDp.dp.toPx(),
                                    downsampleScale = dsScale,
                                    sourceCoords = resolvedCoords,
                                    contentSignature = glowSig,
                                )
                            }
                        }
                    },
            ) {
                if (drawAtmosphereBackground) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsThemeAtmosphereGlow(
                            palette = palette,
                            accentColor = heroPrimaryColor,
                            topGlowHeightPx = topGlowHeightPx,
                        )
                    }
                }
            }
        }

        if (catalogGlassEnv != null) {
            androidx.compose.runtime.SideEffect {
                if (catalogGlassEnv.backdrop !== activeGlassBackdrop) {
                    catalogGlassEnv.backdrop = activeGlassBackdrop
                }
                if (catalogGlassEnv.preBlurredBackdrops != mergedPreBlurredBackdrops) {
                    catalogGlassEnv.preBlurredBackdrops = mergedPreBlurredBackdrops
                }
                if (catalogGlassEnv.preBlurredLayers != mergedPreBlurredLayers) {
                    catalogGlassEnv.preBlurredLayers = mergedPreBlurredLayers
                }
                if (catalogGlassEnv.heroPrimaryColor != heroPrimaryColor) {
                    catalogGlassEnv.heroPrimaryColor = heroPrimaryColor
                }
            }
        }
        CompositionLocalProvider(
            LocalVitroBackdrop provides activeGlassBackdrop,
            LocalPreBlurredVitroBackdrops provides mergedPreBlurredBackdrops,
            LocalPreBlurredVitroLayers provides mergedPreBlurredLayers,
            LocalSettingsModalBackdrop provides parentModalBackdrop,
            LocalKyantBackdrop provides null,
        ) {
            content()
        }
    }
}
