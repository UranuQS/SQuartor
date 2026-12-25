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
internal object OnlineComicCoverAccentCache {
    private val cache = LruCache<String, Color>(256)
    // Identity-keyed secondary cache populated off-thread by VeneraSourceRepository while the cover
    // is still software ARGB_8888 (BEFORE converting to Bitmap.Config.HARDWARE), giving every grid,
    // list, and detail card an instant 0ms accent hit with zero GPU->CPU pixel readback!
    private val byBitmapIdentity = LruCache<Int, Color>(320)

    fun peek(key: String): Color? = synchronized(cache) { cache.get(key) }

    fun seedByBitmap(bitmap: Bitmap?, color: Color?) {
        if (bitmap == null || color == null) return
        val id = System.identityHashCode(bitmap)
        synchronized(byBitmapIdentity) {
            byBitmapIdentity.put(id, color)
        }
    }

    fun peekByBitmap(bitmap: Bitmap?): Color? {
        if (bitmap == null) return null
        val id = System.identityHashCode(bitmap)
        return synchronized(byBitmapIdentity) { byBitmapIdentity.get(id) }
    }

    fun seed(key: String, color: Color?) {
        if (color == null) return
        synchronized(cache) {
            if (cache.get(key) == null) {
                cache.put(key, color)
            }
        }
    }

    fun peekOrSeed(key: String, seedColor: Color?, bitmap: Bitmap? = null): Color? {
        // Authoritative shelf/library CoverAssetCache seed always takes precedence over any earlier
        // remote-thumbnail cache entry so opening Detail from ReadingNow/Shelf matches the outside card 1:1.
        if (seedColor != null) {
            synchronized(cache) {
                cache.put(key, seedColor)
            }
            return seedColor
        }
        peek(key)?.let { return it }
        val resolvedSeed = peekByBitmap(bitmap)
        if (resolvedSeed != null) {
            synchronized(cache) {
                cache.put(key, resolvedSeed)
            }
            return resolvedSeed
        }
        return null
    }

    suspend fun resolve(key: String, bitmap: Bitmap): Color? {
        peek(key)?.let { return it }
        peekByBitmap(bitmap)?.let { preSeeded ->
            seed(key, preSeeded)
            return preSeeded
        }
        val extracted = withContext(Dispatchers.Default) {
            CoverAssetCache.extractVibrantColorPair(bitmap)?.first
        }
        if (extracted != null) {
            synchronized(cache) {
                cache.put(key, extracted)
            }
            seedByBitmap(bitmap, extracted)
        }
        return extracted
    }
}

@Composable
internal fun rememberOnlineComicAccentTokens(
    bitmap: Bitmap?,
    cacheKey: String,
    palette: AppPalette,
    seedColor: Color? = null,
    deferExtraction: Boolean = false,
): OnlineComicAccentTokens {
    val rawCoverColor by produceState<Color?>(
        initialValue = OnlineComicCoverAccentCache.peekOrSeed(cacheKey, seedColor, bitmap),
        key1 = cacheKey,
        key2 = seedColor,
        key3 = bitmap to deferExtraction,
    ) {
        val existing = OnlineComicCoverAccentCache.peekOrSeed(cacheKey, seedColor, bitmap)
        if (existing != null) {
            value = existing
            return@produceState
        }
        if (deferExtraction) return@produceState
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
    // Pure B&W / monochrome manga covers (`OKLCH chroma < 0.025`) keep a sleek monochrome graphite
    // palette instead of unexpectedly inheriting a pink/colored global app theme!
    val (_, rawChroma, _) = com.squartor.reader.ui.glass.OklabSpace.colorToOklch(rawCoverColor)
    val effectiveFallback = if (rawChroma < 0.025) Color(0xFF6E7176) else palette.primary
    val actionPalette = deriveHeroActionPalette(
        rawColor = rawCoverColor,
        fallbackPrimary = effectiveFallback,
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
    val accent = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, !palette.isLight)
    val primarySolidBg = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, !palette.isLight)
    return OnlineComicAccentTokens(
        accent = accent,
        accentOnGlass = accent,
        ctaInk = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(primarySolidBg),
        primarySolidBg = primarySolidBg,
    )
}
