package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Unified pure canvas for Settings home and all nested Settings subpages (`#FFFFFF` light unified with all main tabs / `#000000` dark). */
internal fun iosSettingsCanvasBackground(palette: AppPalette): Color =
    SquartorSurfaces.groupedCanvas(palette.isLight)

internal fun settingsMonochromeIconTint(palette: AppPalette): Color =
    palette.text.copy(alpha = if (palette.isLight) 0.80f else 0.86f)

/** Native iOS `secondaryLabel` contrast for section headers, subtitles, and trailing row values. */
internal fun settingsSecondaryTextColor(palette: AppPalette): Color =
    palette.text.copy(alpha = if (palette.isLight) 0.48f else 0.56f)

/** Native iOS `tertiaryLabel` contrast for disclosure chevrons and picker indicators. */
internal fun settingsChevronTint(palette: AppPalette): Color =
    palette.text.copy(alpha = if (palette.isLight) 0.26f else 0.30f)

internal fun settingsHairlineDividerColor(palette: AppPalette): Color =
    SquartorSurfaces.hairline(palette.isLight)

@Composable
internal fun SettingsRowDivider(
    palette: AppPalette,
    startIndent: Dp = SquartorSpacing.Md,
    endIndent: Dp = SquartorSpacing.Md,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(SquartorSurfaces.HairlineWidth)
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

internal val LocalSettingsModalBackdrop = staticCompositionLocalOf<GlassSceneBackdrop?> { null }

internal val LocalSettingsSubPageTransitionSettled = compositionLocalOf { true }

internal val LocalSubPageCanScroll = compositionLocalOf { false }
