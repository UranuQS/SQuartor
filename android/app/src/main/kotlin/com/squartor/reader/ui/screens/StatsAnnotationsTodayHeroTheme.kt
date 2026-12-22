package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.AppleEditorialPrismBackdrop
import com.squartor.reader.ui.glass.AppleProgressiveBlurArtwork
import com.squartor.reader.ui.glass.AppleProgressiveBlurSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Canonical Apple Continuous Bento corner radius (`10.dp` crisp squircle on Bento cells)
internal const val TODAY_CARD_CORNER_DP = Ios26ZoomSpec.BENTO_CARD_CORNER_DP

// Route A Apple Music / Apple Books Editorial Floating Header constants
private const val EDITORIAL_EXPANDED_HEADER_HEIGHT_DP = 212f
private const val EDITORIAL_STANDING_COVER_WIDTH_DP = 104f
private const val EDITORIAL_STANDING_COVER_HEIGHT_DP = 148f
private const val EDITORIAL_STANDING_COVER_LEFT_DP = 18f
private const val EDITORIAL_STANDING_COVER_TOP_DP = 32f
private const val EDITORIAL_EXPANDED_TEXT_LEFT_DP = 138f // 18 + 104 + 16
private const val EDITORIAL_EXPANDED_TEXT_TOP_MIN_DP = 52f // clears 12..46dp top-right orbs

/**
 * Rich, saturated Apple Editorial Hero palette derived from each book's vivid cover pigments
 * (never chalky white or muddy grey, guaranteeing crisp pure-white typography and seamless
 * cohesion over `#1C1C1E` dark / `#FFFFFF` light modal bodies).
 */
internal data class TodayHeroCardTheme(
    val heroBgColor: Color,
    val cloudPrimary: Color,
    val cloudSecondary: Color,
    val isDarkHero: Boolean,
    val titleColor: Color,
    val eyebrowColor: Color,
    val subtitleColor: Color,
    val orbIconTint: Color,
)

private val lowerArtworkColorCache = ConcurrentHashMap<String, Color>()
internal val lowerArtworkColorCacheTick = mutableIntStateOf(0)

private fun rgbToHsvPure(r: Float, g: Float, b: Float): FloatArray {
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val h = when {
        delta < 1e-4f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (maxC < 1e-4f) 0f else delta / maxC
    return floatArrayOf(h, s, maxC)
}

private fun hsvToColorPure(hDeg: Float, s: Float, v: Float): Color {
    val h = ((hDeg % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val value = v.coerceIn(0f, 1f)
    val c = value * sat
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = value - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
    )
}

internal fun warmCoverLowerBandColorFromPath(bookId: String, coverPath: String?): Boolean {
    if (lowerArtworkColorCache.containsKey(bookId) || coverPath.isNullOrBlank()) return false
    val file = File(coverPath)
    if (!file.exists() || !file.isFile) return false
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(coverPath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
    var sampleSize = 1
    val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxOrig / (sampleSize * 2) >= 96) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bmp = BitmapFactory.decodeFile(coverPath, opts) ?: return false
    return try {
        val color = sampleChromaticAccentFromBitmap(bmp) ?: return false
        lowerArtworkColorCache.putIfAbsent(bookId, color) == null
    } finally {
        if (!bmp.isRecycled) bmp.recycle()
    }
}

/**
 * Samples the richest chromatic pigment from a cover bitmap while ignoring dead-white paper backgrounds
 * and dead-black ink shadows (prevents white-background light-novel covers from washing out to pale grey).
 */
private fun sampleChromaticAccentFromBitmap(bmp: Bitmap): Color? {
    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0 || bmp.config == Bitmap.Config.HARDWARE) return null
    val w = bmp.width
    val h = bmp.height
    val xStart = (w * 0.06f).toInt().coerceIn(0, w - 1)
    val xEnd = (w * 0.94f).toInt().coerceIn(xStart, w - 1)
    val yStart = (h * 0.08f).toInt().coerceIn(0, h - 1)
    val yEnd = (h * 0.92f).toInt().coerceIn(yStart, h - 1)
    val cols = 10
    val rows = 8
    var rWeighted = 0.0
    var gWeighted = 0.0
    var bWeighted = 0.0
    var weightSum = 0.0
    for (ry in 0 until rows) {
        val y = if (rows == 1) yStart else yStart + ((yEnd - yStart) * ry) / (rows - 1)
        for (rx in 0 until cols) {
            val x = if (cols == 1) xStart else xStart + ((xEnd - xStart) * rx) / (cols - 1)
            val px = bmp.getPixel(x, y)
            if (android.graphics.Color.alpha(px) < 180) continue
            val r = android.graphics.Color.red(px) / 255f
            val g = android.graphics.Color.green(px) / 255f
            val b = android.graphics.Color.blue(px) / 255f
            val hsv = rgbToHsvPure(r, g, b)
            val sat = hsv[1]
            val value = hsv[2]
            if ((value > 0.90f && sat < 0.16f) || value < 0.09f) continue
            val midToneBoost = (1f - abs(value - 0.54f) * 0.85f).coerceIn(0.20f, 1f)
            val weight = (sat * sat * midToneBoost).toDouble()
            if (weight > 0.008) {
                rWeighted += r * weight
                gWeighted += g * weight
                bWeighted += b * weight
                weightSum += weight
            }
        }
    }
    if (weightSum < 0.18) return null
    return Color(
        red = (rWeighted / weightSum).toFloat().coerceIn(0f, 1f),
        green = (gWeighted / weightSum).toFloat().coerceIn(0f, 1f),
        blue = (bWeighted / weightSum).toFloat().coerceIn(0f, 1f),
    )
}

internal fun resolveTodayCardHeroTheme(
    book: BookEntry,
    coverThumb: ImageBitmap?,
    palette: AppPalette,
    isDarkAppTheme: Boolean,
    cacheKey: String = book.id,
    neutralFallback: Boolean = false,
): TodayHeroCardTheme {
    val cachedChromatic = lowerArtworkColorCache[cacheKey] ?: run {
        val fromRaw = if (!neutralFallback) {
            CoverAssetCache.rawCoverBitmapCache.get(book.id)?.let {
                runCatching { sampleChromaticAccentFromBitmap(it) }.getOrNull()
            }
        } else {
            null
        }
        val fromThumb = if (fromRaw == null) {
            coverThumb?.let {
                runCatching { sampleChromaticAccentFromBitmap(it.asAndroidBitmap()) }.getOrNull()
            }
        } else {
            null
        }
        (fromRaw ?: fromThumb)?.also {
            if (lowerArtworkColorCache.putIfAbsent(cacheKey, it) == null) {
                lowerArtworkColorCacheTick.intValue += 1
            }
        }
    }

    val extractedPrimary = CoverAssetCache.getExtractedCoverColor(book)
    val primarySeed = when {
        cachedChromatic != null -> cachedChromatic
        extractedPrimary != null -> extractedPrimary
        neutralFallback -> Color(0xFF232734)
        else -> resolveBookSpineColor(book, palette.primary, isDarkAppTheme)
    }
    val secondarySeed = CoverAssetCache.getSecondaryAmbientColor(book, primarySeed)

    val pHsv = rgbToHsvPure(primarySeed.red, primarySeed.green, primarySeed.blue)
    val sHsv = rgbToHsvPure(secondarySeed.red, secondarySeed.green, secondarySeed.blue)
    val isMonochrome = pHsv[1] < 0.10f

    val heroBg: Color
    val cloudPrimary: Color
    val cloudSecondary: Color
    if (isMonochrome) {
        // Sleek obsidian-slate editorial tones for genuine B&W ink covers (zero dirty beige/grey)
        heroBg = Color(0xFF1F222C)
        cloudPrimary = Color(0xFF394158)
        cloudSecondary = Color(0xFF2B3143)
    } else {
        val h1 = pHsv[0]
        val s1 = pHsv[1]
        // Deep, velvety, saturated editorial floor guaranteeing >= 7:1 contrast for crisp white typography
        heroBg = hsvToColorPure(
            hDeg = h1,
            s = s1.coerceIn(0.38f, 0.68f),
            v = 0.25f,
        )
        cloudPrimary = hsvToColorPure(
            hDeg = h1,
            s = (s1 * 1.08f).coerceIn(0.46f, 0.76f),
            v = 0.48f,
        )
        val rawHueDiff = abs(((sHsv[0] - h1 + 540f) % 360f) - 180f)
        val h2 = if (sHsv[1] >= 0.12f && rawHueDiff >= 18f) sHsv[0] else (h1 + 28f) % 360f
        cloudSecondary = hsvToColorPure(
            hDeg = h2,
            s = max(sHsv[1], s1 * 0.85f).coerceIn(0.40f, 0.70f),
            v = 0.40f,
        )
    }

    return TodayHeroCardTheme(
        heroBgColor = heroBg,
        cloudPrimary = cloudPrimary,
        cloudSecondary = cloudSecondary,
        isDarkHero = true,
        titleColor = Color.White,
        eyebrowColor = Color.White.copy(alpha = 0.82f),
        subtitleColor = Color.White.copy(alpha = 0.86f),
        orbIconTint = Color.White,
    )
}

/**
 * Pure Apple elevated editorial reading body surface (`#FFFFFF` light / `#1C1C1E` dark).
 */
internal fun resolveAnnotationTodayCardSurface(
    @Suppress("UNUSED_PARAMETER") book: BookEntry,
    @Suppress("UNUSED_PARAMETER") isMangaBookmarkOnly: Boolean,
    @Suppress("UNUSED_PARAMETER") palette: AppPalette,
    isDark: Boolean,
): Color = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)

internal fun decodeHdCoverBitmap(coverPath: String?, maxDimPx: Int = 960): ImageBitmap? {
    if (coverPath.isNullOrBlank()) return null
    val file = File(coverPath)
    if (!file.exists() || !file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(coverPath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxOrig / (sampleSize * 2) >= maxDimPx) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }
    return BitmapFactory.decodeFile(coverPath, opts)?.asImageBitmap()
}

private fun smoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Crisp book-cover renderer with Apple-style low-lying saturated bottom color wash (0 blur over artwork).
 * Passing `scrimAlphaMultiplier = 0f` renders the completely untouched standing portrait cover.
 */
@Composable
internal fun StatsTodayNovelHeroArtworkAndGradient(
    bookTitle: String,
    coverBitmap: ImageBitmap?,
    heroTheme: TodayHeroCardTheme,
    blurSpec: AppleProgressiveBlurSpec = AppleProgressiveBlurSpec.BentoCard,
    scrimAlphaMultiplier: Float = 1f,
    mangaPlaceholderPageNumber: Int? = null,
    modifier: Modifier = Modifier,
) {
    AppleProgressiveBlurArtwork(
        bitmap = coverBitmap,
        contentDescription = bookTitle,
        tintColor = heroTheme.heroBgColor,
        isDarkTint = heroTheme.isDarkHero,
        cloudPrimaryColor = heroTheme.cloudPrimary,
        cloudSecondaryColor = heroTheme.cloudSecondary,
        scrimAlphaMultiplier = scrimAlphaMultiplier,
        spec = blurSpec,
        modifier = modifier,
        placeholderContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to heroTheme.cloudPrimary,
                            1f to heroTheme.heroBgColor,
                        ),
                    ),
            ) {
                if (mangaPlaceholderPageNumber == null) {
                    Icon(
                        imageVector = SquartorIcons.AutoStories,
                        contentDescription = null,
                        tint = heroTheme.titleColor.copy(alpha = 0.24f),
                        modifier = Modifier
                            .padding(bottom = 36.dp)
                            .size(36.dp),
                    )
                }
            }
        },
    )
}

private val HeroTitleShadow = Shadow(
    color = Color.Black.copy(alpha = 0.26f),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f,
)

/**
 * Unified 1:1 Hero caption stack shared identically by BOTH the outer Bento card AND the one-shot
 * gliding editorial modal header (constant 1.000x typography scale, zero magnification/ghosting).
 */
@Composable
internal fun StatsTodayNovelHeroCollapsedCaption(
    group: StatsAnnotationBookGroup,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    heroTheme: TodayHeroCardTheme,
    horizontalPaddingDp: Dp = 12.dp,
    topPaddingDp: Dp = 11.dp,
    bottomPaddingDp: Dp = 11.dp,
    modifier: Modifier = Modifier,
) {
    val leadItem = group.items.first()
    val leadAccent = remember(leadItem.highlightColorArgb, leadItem.kind, palette.primary, palette.primarySoft, isDark) {
        leadItem.highlightColorArgb?.let { Color(it) }
            ?: lerpColor(palette.primarySoft, Color.White, 0.24f)
    }
    val leadLabel = remember(leadItem.kind, leadItem.highlightColorArgb, colorSemantics) {
        when (leadItem.kind) {
            StatsAnnotationItemKind.Bookmark -> "书签"
            StatsAnnotationItemKind.Highlight ->
                leadItem.highlightColorArgb?.let { resolveStatsHighlightLabel(it, colorSemantics) } ?: "划线"
            StatsAnnotationItemKind.Note -> "想法"
        }
    }
    val displayExcerpt = leadItem.excerptText.ifBlank {
        val pct = com.squartor.reader.model.formatReadingProgressPercent(leadItem.progress)
        "${leadItem.chapterTitle} · $pct%"
    }
    val soleNote = if (group.items.size == 1) leadItem.noteText?.takeIf { it.isNotBlank() } else null

    Column(
        verticalArrangement = Arrangement.spacedBy(3.5.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPaddingDp,
                end = horizontalPaddingDp,
                top = topPaddingDp,
                bottom = bottomPaddingDp,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(leadAccent),
            )
            Text(
                text = "$leadLabel · 共 ${group.items.size} 条",
                color = heroTheme.eyebrowColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TabularNumStyle.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    shadow = HeroTitleShadow,
                ),
            )
        }
        Text(
            text = group.bookTitle,
            color = heroTheme.titleColor,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 19.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                shadow = HeroTitleShadow,
            ),
        )
        Text(
            text = displayExcerpt,
            color = heroTheme.subtitleColor,
            fontSize = 11.sp,
            lineHeight = 14.5.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                shadow = HeroTitleShadow,
            ),
        )
        if (soleNote != null) {
            Text(
                text = soleNote,
                color = heroTheme.eyebrowColor,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    shadow = HeroTitleShadow,
                ),
            )
        }
    }
}

/**
 * Unified 1:1 Hero caption stack for manga books shared identically between the Bento card
 * and the one-shot gliding editorial modal header (constant 1.000x typography scale).
 */
@Composable
internal fun StatsTodayMangaHeroCollapsedCaption(
    group: StatsAnnotationBookGroup,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    heroTheme: TodayHeroCardTheme,
    horizontalPaddingDp: Dp = 12.dp,
    topPaddingDp: Dp = 11.dp,
    bottomPaddingDp: Dp = 11.dp,
    modifier: Modifier = Modifier,
) {
    val lead = group.items.first()
    val leadAccent = remember(palette.primary, palette.primarySoft, isDark) {
        lerpColor(palette.primarySoft, Color.White, 0.24f)
    }
    val progressPct = (lead.progress * 100.0).roundToInt().coerceIn(0, 100)
    val latestTimeText = remember(group.latestCreatedAtMillis, nowMillis) {
        formatWallRelativeTime(group.latestCreatedAtMillis, nowMillis)
    }
    val eyebrowText = if (group.items.size == 1) {
        "书签 · ${formatMangaBookmarkPageLabel(lead)}"
    } else {
        "书签 · 共 ${group.items.size} 页"
    }
    val subtitleText = if (group.items.size == 1) {
        "${formatMangaBookmarkPageLabel(lead)} · $progressPct% · $latestTimeText"
    } else {
        "最近收藏 ${formatMangaBookmarkPageLabel(lead)} · $latestTimeText"
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(3.5.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPaddingDp,
                end = horizontalPaddingDp,
                top = topPaddingDp,
                bottom = bottomPaddingDp,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(leadAccent),
            )
            Text(
                text = eyebrowText,
                color = heroTheme.eyebrowColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TabularNumStyle.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    shadow = HeroTitleShadow,
                ),
            )
        }
        Text(
            text = lead.customTitle ?: group.bookTitle,
            color = heroTheme.titleColor,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 19.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                shadow = HeroTitleShadow,
            ),
        )
        Text(
            text = subtitleText,
            color = heroTheme.subtitleColor,
            fontSize = 11.sp,
            lineHeight = 14.5.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularNumStyle.copy(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                shadow = HeroTitleShadow,
            ),
        )
    }
}

/**
 * Route A Apple Music / Apple Books Editorial One-Shot Header:
 * - At `morphT == 0f`: 100% pixel-identical to the outer portrait Bento card (full-bleed cover +
 *   bottom saturated color wash + bottom-left caption).
 * - Across `morphT: 0f -> 1f`:
 *   1. Seamless ReadingNow-style luminous Prism-Cloud (`棱镜光云`) atmosphere blooms across the full header;
 *   2. The ACTUAL portrait cover glides smoothly in one continuous shot from full-bleed card into a crisp,
 *      floating `104x148dp` standing portrait book cover on the left (ZERO upscaling blur, ZERO side wings,
 *      ZERO face chop-off!), shedding its bottom scrim while blooming a realistic floating book shadow;
 *   3. The SINGLE caption stack glides smoothly from bottom-left to right-of-cover (1.000x constant scale,
 *      ZERO double-text ghosting, safely clearing the top-right Liquid Glass orbs).
 */
@Composable
internal fun StatsEditorialOneShotHeroHeader(
    group: StatsAnnotationBookGroup,
    coverBitmap: ImageBitmap?,
    heroTheme: TodayHeroCardTheme,
    sourceWDp: Dp,
    sourceHDp: Dp,
    targetWDp: Dp,
    morphT: Float,
    isDark: Boolean,
    heroDragModifier: Modifier,
    captionContent: @Composable () -> Unit,
) {
    val t = morphT.coerceIn(0f, 1f)
    val coverT = smoothstep01(0f, 0.88f, t)
    val backdropAlpha = smoothstep01(0.03f, 0.36f, t)
    val shadowAlpha = smoothstep01(0.16f, 0.74f, coverT)
    val scrimMult = (1f - t * 2.5f).coerceIn(0f, 1f)
    val headerHeightDp = lerp(sourceHDp.value, EDITORIAL_EXPANDED_HEADER_HEIGHT_DP, t).dp

    val coverLeftDp = lerp(0f, EDITORIAL_STANDING_COVER_LEFT_DP, coverT).dp
    val coverTopDp = lerp(0f, EDITORIAL_STANDING_COVER_TOP_DP, coverT).dp
    val coverWidthDp = lerp(sourceWDp.value, EDITORIAL_STANDING_COVER_WIDTH_DP, coverT).dp
    val coverHeightDp = lerp(sourceHDp.value, EDITORIAL_STANDING_COVER_HEIGHT_DP, coverT).dp
    val coverShape = remember { AppleContinuousRoundedCornerShape(TODAY_CARD_CORNER_DP.dp) }
    val mangaLeadPageNum = if (group.isMangaBookmarkOnly) {
        resolveMangaBookmarkDisplayPageNumber(group.items.first())
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeightDp)
            .then(heroDragModifier),
    ) {
        // Layer 1: Full-bleed seamless ReadingNow-inspired luminous Prism-Cloud atmospheric backdrop
        AppleEditorialPrismBackdrop(
            coverBitmap = coverBitmap,
            baseColor = heroTheme.heroBgColor,
            cloudPrimaryColor = heroTheme.cloudPrimary,
            cloudSecondaryColor = heroTheme.cloudSecondary,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = backdropAlpha },
        )

        // Subtle crisp editorial bottom hairline separating colored poster stage from modal body
        if (t > 0.20f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(
                        (if (isDark) Color.White else Color.Black).copy(
                            alpha = (if (isDark) 0.085f else 0.06f) * smoothstep01(0.20f, 0.65f, t),
                        ),
                    ),
            )
        }

        // Layer 2: One-shot gliding standing portrait book cover (full-bleed Bento -> standing 104x148dp cover)
        Box(
            modifier = Modifier
                .offset(x = coverLeftDp, y = coverTopDp)
                .size(width = coverWidthDp, height = coverHeightDp)
                .drawBehind {
                    if (shadowAlpha > 0.01f) {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 4.dp.toPx(),
                            width = size.width,
                            height = size.height,
                            spreadPx = 15.dp.toPx(),
                            tint = Color(0xFF05070E),
                            alpha = 0.36f * shadowAlpha,
                            cornerRadiusPx = TODAY_CARD_CORNER_DP.dp.toPx(),
                        )
                    }
                }
                .clip(coverShape),
        ) {
            StatsTodayNovelHeroArtworkAndGradient(
                bookTitle = group.bookTitle,
                coverBitmap = coverBitmap,
                heroTheme = heroTheme,
                blurSpec = AppleProgressiveBlurSpec.BentoCard,
                scrimAlphaMultiplier = scrimMult,
                mangaPlaceholderPageNumber = mangaLeadPageNum,
                modifier = Modifier.fillMaxSize(),
            )
            if (shadowAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = 0.16f * shadowAlpha),
                            shape = coverShape,
                        ),
                )
            }
        }

        // Layer 3: Single un-magnified caption stack gliding smoothly from bottom-left -> right-of-cover
        val density = LocalDensity.current
        Layout(
            content = captionContent,
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val maxW = constraints.maxWidth
            val maxH = constraints.maxHeight
            val collapsedW = ((sourceWDp.toPx() - 24.dp.toPx()).coerceAtLeast(80.dp.toPx()))
            val expandedW = ((targetWDp.toPx() - (EDITORIAL_EXPANDED_TEXT_LEFT_DP + 18f).dp.toPx()).coerceAtLeast(110.dp.toPx()))
            val targetTextW = lerp(collapsedW, expandedW, t).roundToInt().coerceIn(1, maxW.coerceAtLeast(1))
            val childConstraints = Constraints(
                minWidth = targetTextW,
                maxWidth = targetTextW,
                minHeight = 0,
                maxHeight = maxH.coerceAtLeast(1),
            )
            val placeable = measurables.firstOrNull()?.measure(childConstraints)
            layout(maxW, maxH) {
                if (placeable != null) {
                    val collapsedX = with(density) { 12.dp.toPx() }
                    val expandedX = with(density) { EDITORIAL_EXPANDED_TEXT_LEFT_DP.dp.toPx() }
                    val collapsedY = (maxH - placeable.height - with(density) { 11.dp.toPx() }).coerceAtLeast(0f)
                    val coverCenterY = with(density) {
                        (EDITORIAL_STANDING_COVER_TOP_DP + EDITORIAL_STANDING_COVER_HEIGHT_DP * 0.5f).dp.toPx()
                    }
                    val minExpandedY = with(density) { EDITORIAL_EXPANDED_TEXT_TOP_MIN_DP.dp.toPx() }
                    val maxExpandedY = (with(density) { EDITORIAL_EXPANDED_HEADER_HEIGHT_DP.dp.toPx() } -
                        placeable.height - with(density) { 14.dp.toPx() }).coerceAtLeast(minExpandedY)
                    val expandedY = (coverCenterY - placeable.height * 0.5f).coerceIn(minExpandedY, maxExpandedY)
                    placeable.placeRelative(
                        x = lerp(collapsedX, expandedX, t).roundToInt(),
                        y = lerp(collapsedY, expandedY, t).roundToInt(),
                    )
                }
            }
        }
    }
}
