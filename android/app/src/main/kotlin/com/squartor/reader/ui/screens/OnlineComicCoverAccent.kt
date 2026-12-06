package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.CoverAssetCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class OnlineComicAccentTokens(
    val accent: Color,
    val accentOnGlass: Color,
    val ctaInk: Color,
    val primarySolidBg: Color,
)

/**
 * Online comics keep their own cover-derived accent. The extraction itself is deliberately shared
 * with the app-wide book-cover theme pipeline via [CoverAssetCache.extractVibrantColorPair], so a
 * comic opened from Explore, a library card, or Detail resolves the same raw seed for the same cover.
 */
private object OnlineComicCoverAccentCache {
    private val cache = LruCache<String, Color>(256)

    fun peek(key: String): Color? = cache.get(key)

    suspend fun resolve(key: String, bitmap: Bitmap): Color? {
        cache.get(key)?.let { return it }
        val extracted = withContext(Dispatchers.Default) {
            CoverAssetCache.extractVibrantColorPair(bitmap)?.first
        }
        if (extracted != null) {
            cache.put(key, extracted)
        }
        return extracted
    }
}

@Composable
internal fun rememberOnlineComicAccentTokens(
    bitmap: Bitmap?,
    cacheKey: String,
    palette: AppPalette,
): OnlineComicAccentTokens {
    val rawCoverColor by produceState<Color?>(
        initialValue = OnlineComicCoverAccentCache.peek(cacheKey),
        key1 = cacheKey,
        key2 = bitmap,
    ) {
        value = bitmap
            ?.takeIf { !it.isRecycled }
            ?.let { OnlineComicCoverAccentCache.resolve(cacheKey, it) }
    }
    return remember(rawCoverColor, palette.primary, palette.primarySoft, palette.isLight) {
        resolveOnlineComicAccentTokens(rawCoverColor, palette)
    }
}

internal fun resolveOnlineComicAccentTokens(
    rawCoverColor: Color?,
    palette: AppPalette,
): OnlineComicAccentTokens {
    if (rawCoverColor == null) {
        return resolveOnlineComicThemeAccentTokens(palette)
    }
    val actionPalette = deriveHeroActionPalette(
        rawColor = rawCoverColor,
        fallbackPrimary = palette.primary,
        isLight = palette.isLight,
    )
    return OnlineComicAccentTokens(
        accent = actionPalette.accent,
        accentOnGlass = actionPalette.ringProgress,
        ctaInk = actionPalette.ctaContent,
        primarySolidBg = actionPalette.ctaContainer,
    )
}

/** Fallback only while a cover is unavailable or has not produced a chromatic seed yet. */
internal fun resolveOnlineComicThemeAccentTokens(palette: AppPalette): OnlineComicAccentTokens {
    val accent = if (palette.isLight) {
        palette.accentText
    } else {
        androidx.compose.ui.graphics.lerp(palette.primarySoft, Color.White, 0.22f)
    }
    val primarySolidBg = if (palette.isLight) {
        palette.primary
    } else {
        androidx.compose.ui.graphics.lerp(palette.primary, Color.White, 0.10f)
    }
    return OnlineComicAccentTokens(
        accent = accent,
        accentOnGlass = accent,
        ctaInk = accent,
        primarySolidBg = primarySolidBg,
    )
}
