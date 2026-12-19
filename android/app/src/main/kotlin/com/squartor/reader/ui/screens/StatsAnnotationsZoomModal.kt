package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.AppleEditorialPrismBackdrop
import com.squartor.reader.ui.glass.AppleProgressiveBlurArtwork
import com.squartor.reader.ui.glass.AppleProgressiveBlurSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

private fun decodeHdCoverBitmap(coverPath: String?, maxDimPx: Int = 960): ImageBitmap? {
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
private fun StatsEditorialOneShotHeroHeader(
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

/**
 * Route A Floating Apple Books / App Store Today One-Shot Zoom Modal driven 1:1 by native iOS 26
 * `UIZoomTransition` & `ZoomDismissPhysics.ios26`:
 * - **Floating Card with Bokeh Breathing Margins**: Centered card over the real Gaussian-blurred
 *   colorful Bento wall (`DIMMING_DARK_ALPHA = 0.24f`), `22.dp` Apple continuous squircle corners.
 * - **True One-Shot Editorial Open / Close**: Outer Bento portrait cover glides smoothly into a crisp
 *   standing `104x148dp` portrait cover on the left over a luminous Prism-Cloud (`棱镜光云`) poster header,
 *   while the single caption glides smoothly right beside it (ZERO magnification, ZERO side wings,
 *   ZERO white-to-black cliff, ZERO double-text ghosting!).
 * - **Interactive Pull-to-Dismiss & Back-Swipe**: Holding and dragging shrinks the entire floating modal
 *   uniformly around the finger grab-point (`ZoomDismissPhysics.ios26`) with 144Hz tracking-spring
 *   horizontal rubber-band and velocity-carrying arc landing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsAnnotationBookZoomModal(
    visible: Boolean,
    group: StatsAnnotationBookGroup?,
    sourceRectInRoot: Rect?,
    bookCoverThumb: ImageBitmap?,
    initialHeroTheme: TodayHeroCardTheme? = null,
    nowMillis: Long,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float = { 1f },
    onZoomDepthChanged: (Float) -> Unit = {},
    onClickItem: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
    onExportBookMarkdown: (StatsAnnotationBookGroup) -> Unit,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val retainedGroupRef = remember { arrayOfNulls<StatsAnnotationBookGroup>(1) }
    val retainedRectRef = remember { arrayOfNulls<Rect>(1) }
    val retainedCoverRef = remember { arrayOfNulls<ImageBitmap>(1) }
    val retainedHeroThemeRef = remember { arrayOfNulls<TodayHeroCardTheme>(1) }
    if (group != null) {
        retainedGroupRef[0] = group
        retainedCoverRef[0] = bookCoverThumb
        retainedHeroThemeRef[0] = initialHeroTheme
    }
    if (sourceRectInRoot != null && !sourceRectInRoot.isEmpty) {
        retainedRectRef[0] = sourceRectInRoot
    }
    val activeGroup = group ?: retainedGroupRef[0] ?: return
    val baseHeroThumb = if (group != null) bookCoverThumb else retainedCoverRef[0]
    val lockedHeroTheme = if (group != null) initialHeroTheme else retainedHeroThemeRef[0]

    // Both novel AND manga books use their crisp book cover for the Hero stage (never bookmark page)
    val resolvedHeroBitmap by produceState<ImageBitmap?>(
        initialValue = baseHeroThumb,
        activeGroup.book.id,
        activeGroup.book.coverPath,
        baseHeroThumb,
    ) {
        value = baseHeroThumb
        val path = activeGroup.book.coverPath
        if (!path.isNullOrBlank()) {
            val hd = withContext(Dispatchers.IO) {
                runCatching { decodeHdCoverBitmap(path, maxDimPx = 960) }.getOrNull()
            }
            if (hd != null && (baseHeroThumb == null || hd.width > baseHeroThumb.width)) {
                value = hd
            }
        }
    }

    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val latestOnZoomDepthChanged by rememberUpdatedState(onZoomDepthChanged)
    val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val latestOnDismissFinished by rememberUpdatedState(onDismissFinished)

    val flightProgress = remember { Animatable(0f) }
    val departureProgress = remember { Animatable(0f) }
    val carryX = remember { Animatable(0f) }
    val carryY = remember { Animatable(0f) }

    var isMounted by remember { mutableStateOf(visible) }
    var isOpeningFlight by remember { mutableStateOf(true) }
    var isHeaderScrolledOut by remember { mutableStateOf(false) }
    var activeDeparture by remember { mutableStateOf<Ios26ZoomDeparture?>(null) }
    var liveDragFrame by remember { mutableStateOf<Ios26ZoomFrame?>(null) }
    var liveDragProgress by remember { mutableFloatStateOf(1f) }
    var activeDragGesture by remember { mutableStateOf<Ios26DismissGesture?>(null) }
    var pendingInteractiveCommit by remember { mutableStateOf(false) }

    val horizontalChase = remember { Ios26SpringChase(0f) }
    var restingDragRect by remember { mutableStateOf(Rect.Zero) }
    var restingDragProgress by remember { mutableFloatStateOf(1f) }
    var dragAnchorRoot by remember { mutableStateOf(Offset.Zero) }
    var dragOriginHorizontalX by remember { mutableFloatStateOf(0f) }
    var dragTravelPx by remember { mutableFloatStateOf(0f) }
    var dragVerticalDeltaPx by remember { mutableFloatStateOf(0f) }
    var dragCrossRawPx by remember { mutableFloatStateOf(0f) }
    var dragChaseTick by remember { mutableIntStateOf(0) }
    var activeCancelJob by remember { mutableStateOf<Job?>(null) }
    var activeFlightJob by remember { mutableStateOf<Job?>(null) }

    val passivePointerRootRef = remember { arrayOf(Offset.Zero) }
    val passiveDownRootRef = remember { arrayOf(Offset.Zero) }
    val passiveVelocityTracker = remember { VelocityTracker() }
    val currentModalFrameRef = remember { arrayOf<Ios26ZoomFrame?>(null) }
    val currentRenderScaleRef = remember { floatArrayOf(1f) }
    val currentTargetRectRef = remember { arrayOf(Rect.Zero) }
    val currentSourceRectRef = remember { arrayOf(Rect.Zero) }

    fun publishDepth(depth: Float) {
        latestOnZoomDepthChanged(depth.coerceIn(0f, 1f))
    }

    DisposableEffect(Unit) {
        onDispose {
            latestOnZoomDepthChanged(0f)
        }
    }

    // 144Hz tracking-spring loop active strictly while a finger holds the card
    LaunchedEffect(activeDragGesture) {
        if (activeDragGesture == null) return@LaunchedEffect
        var lastNanos = 0L
        while (activeDragGesture != null) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0.008f else ((frameNanos - lastNanos) * 1e-9f)
                lastNanos = frameNanos
                val gesture = activeDragGesture ?: return@withFrameNanos
                horizontalChase.step(dt)
                val (nextFrame, nextProg) = when (gesture) {
                    Ios26DismissGesture.Pan -> ios26PanDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalOffsetPx = horizontalChase.value,
                        anchor = dragAnchorRoot,
                    )
                    Ios26DismissGesture.BackSwipe -> ios26BackSwipeDismissedFrame(
                        restingRect = restingDragRect,
                        restingProgress = restingDragProgress,
                        travelPx = dragTravelPx,
                        horizontalTrackedPx = horizontalChase.value,
                        verticalDeltaPx = dragVerticalDeltaPx,
                        anchor = dragAnchorRoot,
                    )
                }
                liveDragFrame = nextFrame
                liveDragProgress = nextProg
                publishDepth(nextProg)
                dragChaseTick += 1
            }
        }
    }

    fun beginInteractiveDrag(gesture: Ios26DismissGesture, anchorInRoot: Offset) {
        if (!visible || pendingInteractiveCommit) return
        activeCancelJob?.cancel()
        activeCancelJob = null
        activeFlightJob?.cancel()
        activeFlightJob = null
        val curFrame = currentModalFrameRef[0]
        val restRect = curFrame?.rect?.takeIf { !it.isEmpty }
            ?: currentTargetRectRef[0].takeIf { !it.isEmpty }
            ?: return
        val curProg = when {
            liveDragFrame != null -> liveDragProgress
            activeDeparture != null -> {
                val dep = activeDeparture!!
                val u = departureProgress.value.coerceIn(0f, 1f)
                if (dep.toSource) dep.progress * (1f - u) else dep.progress + (1f - dep.progress) * u
            }
            else -> flightProgress.value.coerceIn(0f, 1f)
        }.coerceAtLeast(0.05f)

        activeDeparture = null
        restingDragRect = restRect
        restingDragProgress = curProg
        dragAnchorRoot = anchorInRoot
        dragOriginHorizontalX = anchorInRoot.x
        dragTravelPx = 0f
        dragVerticalDeltaPx = 0f
        dragCrossRawPx = 0f
        horizontalChase.snapTo(0f)
        activeDragGesture = gesture
    }

    fun updateInteractivePanDelta(deltaY: Float, pointerRoot: Offset) {
        if (activeDragGesture != Ios26DismissGesture.Pan) return
        dragTravelPx = (dragTravelPx + deltaY).coerceAtLeast(0f)
        if (dragTravelPx > 0f) {
            dragCrossRawPx = pointerRoot.x - dragOriginHorizontalX
            horizontalChase.target = ios26CrossAxisOffset(dragCrossRawPx, restingDragRect.width)
        } else {
            dragOriginHorizontalX = pointerRoot.x
            dragCrossRawPx = 0f
            horizontalChase.target = 0f
        }
        val (nextFrame, nextProg) = ios26PanDismissedFrame(
            restingRect = restingDragRect,
            restingProgress = restingDragProgress,
            travelPx = dragTravelPx,
            horizontalOffsetPx = horizontalChase.value,
            anchor = dragAnchorRoot,
        )
        liveDragFrame = nextFrame
        liveDragProgress = nextProg
        publishDepth(nextProg)
    }

    fun updateInteractiveBackSwipe(pointerRoot: Offset) {
        if (activeDragGesture != Ios26DismissGesture.BackSwipe) return
        val dx = (pointerRoot.x - dragAnchorRoot.x).coerceAtLeast(0f)
        val dy = pointerRoot.y - dragAnchorRoot.y
        dragTravelPx = dx
        dragVerticalDeltaPx = dy
        horizontalChase.target = pointerRoot.x - dragOriginHorizontalX
        val (nextFrame, nextProg) = ios26BackSwipeDismissedFrame(
            restingRect = restingDragRect,
            restingProgress = restingDragProgress,
            travelPx = dragTravelPx,
            horizontalTrackedPx = horizontalChase.value,
            verticalDeltaPx = dragVerticalDeltaPx,
            anchor = dragAnchorRoot,
        )
        liveDragFrame = nextFrame
        liveDragProgress = nextProg
        publishDepth(nextProg)
    }

    fun endInteractiveDrag(velocityRoot: Offset) {
        val gesture = activeDragGesture ?: return
        activeDragGesture = null
        val heldFrame = liveDragFrame ?: currentModalFrameRef[0] ?: run {
            liveDragFrame = null
            return
        }
        val heldProgress = liveDragProgress.coerceIn(0.02f, 1f)
        val commit = when (gesture) {
            Ios26DismissGesture.Pan -> ios26ShouldCommitPan(
                travelPx = dragTravelPx,
                velocityYPxPerSec = velocityRoot.y,
                cardHeightPx = restingDragRect.height,
            )
            Ios26DismissGesture.BackSwipe -> ios26ShouldCommitBackSwipe(
                travelPx = dragTravelPx,
                velocityXPxPerSec = velocityRoot.x,
                cardWidthPx = restingDragRect.width,
            )
        }
        val releaseCarryVel = when (gesture) {
            Ios26DismissGesture.Pan -> Offset(
                x = horizontalChase.velocity.coerceIn(-1800f, 1800f),
                y = velocityRoot.y.coerceIn(-1200f, 2200f),
            )
            Ios26DismissGesture.BackSwipe -> Offset(
                x = horizontalChase.velocity.coerceIn(-1200f, 2400f),
                y = (ios26CrossAxisSlope(dragVerticalDeltaPx, restingDragRect.width) * velocityRoot.y)
                    .coerceIn(-1400f, 1400f),
            )
        }
        val departure = Ios26ZoomDeparture(
            frame = heldFrame,
            progress = heldProgress,
            toSource = commit,
            velocityPxPerSec = releaseCarryVel,
        )
        liveDragFrame = null
        activeDeparture = departure

        if (commit) {
            pendingInteractiveCommit = true
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val srcW = currentSourceRectRef[0].width.coerceAtLeast(1f)
            val tgtW = currentTargetRectRef[0].width.coerceAtLeast(1f)
            val remainingScale = ((heldFrame.rect.width - srcW) / tgtW).coerceAtLeast(0.05f)
            val speedWidthsPerSec = when (gesture) {
                Ios26DismissGesture.Pan -> 0f
                Ios26DismissGesture.BackSwipe -> (velocityRoot.x.coerceAtLeast(0f) / restingDragRect.width.coerceAtLeast(1f))
            }
            val rate = when (gesture) {
                Ios26DismissGesture.Pan -> 0f
                Ios26DismissGesture.BackSwipe -> Ios26ZoomSpec.SCALE_GAIN * velocityRoot.x.coerceAtLeast(0f) /
                    restingDragRect.width.coerceAtLeast(1f)
            }
            val commitSeed = ios26CommitVelocity(rate = rate, remainingScale = remainingScale)
            activeFlightJob?.cancel()
            activeFlightJob = scope.launch {
                departureProgress.snapTo(0f)
                carryX.snapTo(0f)
                carryY.snapTo(0f)
                val carryJobX = launch {
                    if (abs(releaseCarryVel.x) > 12f) {
                        carryX.animateTo(
                            targetValue = 0f,
                            initialVelocity = releaseCarryVel.x,
                            animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                        )
                    }
                }
                val carryJobY = launch {
                    if (abs(releaseCarryVel.y) > 12f) {
                        carryY.animateTo(
                            targetValue = 0f,
                            initialVelocity = releaseCarryVel.y,
                            animationSpec = Ios26ZoomSpec.carrySpringSpec(),
                        )
                    }
                }
                departureProgress.animateTo(
                    targetValue = 1f,
                    initialVelocity = commitSeed,
                    animationSpec = Ios26ZoomSpec.landingSpringSpec(speedWidthsPerSec),
                ) {
                    val depth = (departure.progress * (1f - value.coerceIn(0f, 1f))).coerceIn(0f, 1f)
                    publishDepth(depth)
                }
                carryJobX.join()
                carryJobY.join()
                flightProgress.snapTo(0f)
                activeDeparture = null
                pendingInteractiveCommit = false
                publishDepth(0f)
                isMounted = false
                latestOnDismissFinished()
            }
            latestOnDismissRequest()
        } else {
            activeCancelJob?.cancel()
            activeCancelJob = scope.launch {
                departureProgress.snapTo(0f)
                carryX.snapTo(0f)
                carryY.snapTo(0f)
                val returnRate = when (gesture) {
                    Ios26DismissGesture.Pan -> Ios26ZoomSpec.SCALE_GAIN * (-velocityRoot.y).coerceAtLeast(0f) /
                        restingDragRect.height.coerceAtLeast(1f)
                    Ios26DismissGesture.BackSwipe -> Ios26ZoomSpec.SCALE_GAIN * (-velocityRoot.x).coerceAtLeast(0f) /
                        restingDragRect.width.coerceAtLeast(1f)
                }
                val seed = ios26CommitVelocity(rate = returnRate, remainingScale = 1f)
                departureProgress.animateTo(
                    targetValue = 1f,
                    initialVelocity = seed,
                    animationSpec = Ios26ZoomSpec.returnSpringSpec(),
                ) {
                    val depth = (departure.progress + (1f - departure.progress) * value.coerceIn(0f, 1f))
                        .coerceIn(0f, 1f)
                    publishDepth(depth)
                }
                flightProgress.snapTo(1f)
                activeDeparture = null
                publishDepth(1f)
            }
        }
    }

    var lastFlightBookId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible, activeGroup.book.id) {
        if (visible) {
            val switchedCard = lastFlightBookId != null && lastFlightBookId != activeGroup.book.id
            val interruptedDeparture = activeDeparture
            lastFlightBookId = activeGroup.book.id
            activeCancelJob?.cancel()
            activeFlightJob?.cancel()
            pendingInteractiveCommit = false
            activeDragGesture = null
            liveDragFrame = null
            activeDeparture = null
            isHeaderScrolledOut = false
            isMounted = true
            isOpeningFlight = true
            carryX.snapTo(0f)
            carryY.snapTo(0f)
            if (switchedCard) {
                flightProgress.snapTo(0f)
                publishDepth(0f)
            } else if (interruptedDeparture != null) {
                val u = departureProgress.value.coerceIn(0f, 1f)
                val liveProg = if (interruptedDeparture.toSource) {
                    interruptedDeparture.progress * (1f - u)
                } else {
                    interruptedDeparture.progress + (1f - interruptedDeparture.progress) * u
                }.coerceIn(0f, 1f)
                flightProgress.snapTo(liveProg)
                publishDepth(liveProg)
            }
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = Ios26ZoomSpec.pushSpringSpec(),
            ) { publishDepth(value) }
            publishDepth(1f)
        } else if (isMounted && !pendingInteractiveCommit) {
            activeCancelJob?.cancel()
            activeDragGesture = null
            liveDragFrame = null
            activeDeparture = null
            isOpeningFlight = false
            carryX.snapTo(0f)
            carryY.snapTo(0f)
            flightProgress.animateTo(
                targetValue = 0f,
                animationSpec = Ios26ZoomSpec.pushSpringSpec(),
            ) { publishDepth(value) }
            publishDepth(0f)
            isMounted = false
            latestOnDismissFinished()
        }
    }

    if (!visible && !isMounted && flightProgress.value <= 0.002f && activeDeparture == null) return

    BackHandler(enabled = visible) {
        onDismissRequest()
    }

    val bodySurface = remember(activeGroup.book.id, activeGroup.isMangaBookmarkOnly, palette.primary, isDark) {
        resolveAnnotationTodayCardSurface(
            book = activeGroup.book,
            isMangaBookmarkOnly = activeGroup.isMangaBookmarkOnly,
            palette = palette,
            isDark = isDark,
        )
    }
    val heroTheme = lockedHeroTheme ?: remember(
        activeGroup.book.id,
        resolvedHeroBitmap,
        palette.primary,
        isDark,
    ) {
        resolveTodayCardHeroTheme(
            book = activeGroup.book,
            coverThumb = resolvedHeroBitmap,
            palette = palette,
            isDarkAppTheme = isDark,
        )
    }
    val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
    val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val subtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val hairlineColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.07f)
    val noteCalloutBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color(0xFFF3F4F8)
    val modalOrbPreBlurBundle = com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle(
        readingStyle = com.squartor.reader.ui.glass.LocalReadingStyle.current,
        isLight = !isDark,
    )
    val modalOrbBackdrop = modalOrbPreBlurBundle.effectiveBackdrop
    val orbIconColor by animateColorAsState(
        targetValue = if (!isDark && isHeaderScrolledOut) Color(0xFF14161F) else Color.White,
        animationSpec = tween(durationMillis = 180),
        label = "editorialModalOrbIconTint",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(68f),
    ) {
        @Suppress("UNUSED_VARIABLE")
        val chaseTickRead = dragChaseTick
        val rootW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val rootH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // Use visibility-invariant system bar insets so exiting immersive Reader never shifts the modal!
        val statusBarPx = maxOf(
            WindowInsets.statusBarsIgnoringVisibility.getTop(density),
            WindowInsets.displayCutout.getTop(density),
        ).toFloat()
        val navBarPx = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toFloat()

        val targetRect = computeFloatingTodayModalRect(
            rootWidthPx = rootW,
            rootHeightPx = rootH,
            statusBarPx = statusBarPx,
            navBarPx = navBarPx,
            density = density.density,
        )
        val fallbackSource = Rect(
            left = rootW * 0.14f,
            top = rootH * 0.25f,
            right = rootW * 0.86f,
            bottom = rootH * 0.56f,
        )
        val sourceRect = retainedRectRef[0] ?: fallbackSource
        currentTargetRectRef[0] = targetRect
        currentSourceRectRef[0] = sourceRect

        val isInteractiveScalePhase = liveDragFrame != null || activeDeparture != null
        val currentFrame: Ios26ZoomFrame = when {
            liveDragFrame != null -> liveDragFrame!!
            activeDeparture != null -> {
                val dep = activeDeparture!!
                ios26DepartureFrame(
                    u = departureProgress.value,
                    from = dep.frame,
                    toRect = if (dep.toSource) sourceRect else targetRect,
                    toCornerDp = if (dep.toSource) {
                        Ios26ZoomSpec.BENTO_CARD_CORNER_DP
                    } else {
                        Ios26ZoomSpec.FLOATING_MODAL_CORNER_DP
                    },
                    toSource = dep.toSource,
                    carryOffset = if (dep.toSource) Offset(carryX.value, carryY.value) else Offset.Zero,
                )
            }
            else -> ios26FlightFrame(
                t = flightProgress.value,
                sourceRect = sourceRect,
                targetRect = targetRect,
                pushing = isOpeningFlight,
            )
        }
        currentModalFrameRef[0] = currentFrame

        val effectiveDepth = when {
            liveDragFrame != null -> liveDragProgress
            activeDeparture != null -> {
                val dep = activeDeparture!!
                val u = departureProgress.value.coerceIn(0f, 1f)
                if (dep.toSource) dep.progress * (1f - u) else dep.progress + (1f - dep.progress) * u
            }
            else -> flightProgress.value.coerceIn(0f, 1f)
        }.coerceIn(0f, 1f)

        val scrimAlpha = (if (isDark) Ios26ZoomSpec.DIMMING_DARK_ALPHA else Ios26ZoomSpec.DIMMING_LIGHT_ALPHA) *
            effectiveDepth
        val targetWDp = with(density) { targetRect.width.toDp() }
        val targetHDp = with(density) { targetRect.height.toDp() }
        val sourceWDp = with(density) { sourceRect.width.toDp().value }.coerceIn(110f, targetWDp.value).dp
        val sourceHDp = with(density) { sourceRect.height.toDp().value }.coerceIn(216f, 252f).dp

        val curW = currentFrame.rect.width.coerceAtLeast(32f)
        val curH = currentFrame.rect.height.coerceAtLeast(32f)
        val curWDp = with(density) { curW.toDp() }
        val curHDp = with(density) { curH.toDp() }

        // During non-interactive one-shot open/close (`!isInteractiveScalePhase`), renderScale == 1.000f
        // and headerMorphT == flightProgress (actual cover & caption glide seamlessly into Route A header!).
        // During interactive pull-to-dismiss / back-swipe, headerMorphT locks at 1f and the entire settled
        // floating modal scales rigidly around the finger grab-point (`ZoomDismissPhysics.ios26`).
        val renderScale = if (isInteractiveScalePhase) {
            (curW / targetRect.width.coerceAtLeast(1f)).coerceIn(0.22f, 1.15f)
        } else {
            1f
        }
        val headerMorphT = if (isInteractiveScalePhase) 1f else flightProgress.value.coerceIn(0f, 1f)
        currentRenderScaleRef[0] = renderScale

        val cornerDp = currentFrame.cornerDp.coerceAtLeast(2f).dp
        val cardShape = AppleContinuousRoundedCornerShape(cornerDp)
        val shadowFade = ios26ShadowFade(
            currentWidthPx = curW,
            sourceWidthPx = sourceRect.width,
            targetWidthPx = targetRect.width,
        )
        val orbAlpha = ((effectiveDepth - 0.34f) / 0.34f).coerceIn(0f, 1f)
        val bodyContentAlpha = if (isInteractiveScalePhase) {
            (1f - currentFrame.sourceOpacity * 0.85f).coerceIn(0f, 1f)
        } else {
            ((effectiveDepth - 0.16f) / 0.32f).coerceIn(0f, 1f)
        }

        // Light dimming scrim preserving blurred colorful cover bokeh around all 4 floating card margins
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = visible && activeDragGesture == null,
                    onClick = onDismissRequest,
                ),
        )

        // Centered Floating Apple Editorial Modal Card
        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .offset {
                    IntOffset(
                        currentFrame.rect.left.roundToInt(),
                        currentFrame.rect.top.roundToInt(),
                    )
                }
                .size(width = curWDp, height = curHDp)
                .drawBehind {
                    if (shadowFade > 0.01f) {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = (16f + 14f * effectiveDepth).dp.toPx(),
                            tint = Color(0xFF060810),
                            alpha = (if (isDark) 0.48f else 0.22f) * shadowFade,
                            cornerRadiusPx = cornerDp.toPx(),
                        )
                    }
                }
                .graphicsLayer {
                    shape = cardShape
                    clip = true
                }
                .background(bodySurface)
                .pointerInput(visible) {
                    if (!visible) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val frameTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                        val downRoot = frameTopLeft + down.position
                        passiveDownRootRef[0] = downRoot
                        passivePointerRootRef[0] = downRoot
                        passiveVelocityTracker.resetTracking()
                        passiveVelocityTracker.addPosition(down.uptimeMillis, downRoot)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                if (activeDragGesture == Ios26DismissGesture.Pan) {
                                    val vel = runCatching { passiveVelocityTracker.calculateVelocity() }
                                        .getOrDefault(Velocity.Zero)
                                    endInteractiveDrag(Offset(vel.x, vel.y))
                                }
                                break
                            }
                            val liveTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                            val curRoot = liveTopLeft + change.position
                            passivePointerRootRef[0] = curRoot
                            passiveVelocityTracker.addPosition(change.uptimeMillis, curRoot)
                            if (activeDragGesture == Ios26DismissGesture.Pan) {
                                dragCrossRawPx = curRoot.x - dragOriginHorizontalX
                                horizontalChase.target = ios26CrossAxisOffset(dragCrossRawPx, restingDragRect.width)
                            }
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            val edgeReservePx = with(density) { com.squartor.reader.ui.components.SYSTEM_EDGE_RESERVE_DP.dp.toPx() }
            val heroDragModifier = Modifier.pointerInput(visible, touchSlop, rootW, edgeReservePx) {
                if (!visible) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                    val startScale = currentRenderScaleRef[0]
                    val startRoot = startTopLeft + down.position * startScale
                    val inSystemEdge = startRoot.x < edgeReservePx || startRoot.x > (rootW - edgeReservePx)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, startRoot)
                    var accX = 0f
                    var accY = 0f
                    var lockedGesture: Ios26DismissGesture? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            if (lockedGesture != null) {
                                val vel = runCatching { tracker.calculateVelocity() }
                                    .getOrDefault(Velocity.Zero)
                                endInteractiveDrag(Offset(vel.x, vel.y))
                            }
                            break
                        }
                        val liveScale = currentRenderScaleRef[0]
                        val deltaLocal = change.positionChange()
                        val deltaRoot = deltaLocal * liveScale
                        val liveTopLeft = currentModalFrameRef[0]?.rect?.topLeft ?: Offset.Zero
                        val curRoot = liveTopLeft + change.position * liveScale
                        tracker.addPosition(change.uptimeMillis, curRoot)
                        if (lockedGesture == null) {
                            accX += deltaRoot.x
                            accY += deltaRoot.y
                            if (accY > touchSlop && accY >= abs(accX)) {
                                lockedGesture = Ios26DismissGesture.Pan
                                beginInteractiveDrag(Ios26DismissGesture.Pan, startRoot)
                                change.consume()
                                updateInteractivePanDelta(accY - touchSlop, curRoot)
                            } else if (!inSystemEdge && accX > touchSlop && accX > abs(accY) * 1.15f) {
                                lockedGesture = Ios26DismissGesture.BackSwipe
                                beginInteractiveDrag(Ios26DismissGesture.BackSwipe, startRoot)
                                change.consume()
                                updateInteractiveBackSwipe(curRoot)
                            }
                        } else {
                            change.consume()
                            when (lockedGesture) {
                                Ios26DismissGesture.Pan -> updateInteractivePanDelta(deltaRoot.y, curRoot)
                                Ios26DismissGesture.BackSwipe -> updateInteractiveBackSwipe(curRoot)
                            }
                        }
                    }
                }
            }

            val onBodyOverscrollDelta: (Float) -> Unit = { deltaY ->
                val rootDeltaY = deltaY * currentRenderScaleRef[0]
                if (activeDragGesture == null && rootDeltaY > 0f) {
                    beginInteractiveDrag(Ios26DismissGesture.Pan, passivePointerRootRef[0])
                }
                if (activeDragGesture == Ios26DismissGesture.Pan) {
                    updateInteractivePanDelta(rootDeltaY, passivePointerRootRef[0])
                }
            }
            val onBodyOverscrollFling: (Float) -> Unit = { velY ->
                if (activeDragGesture == Ios26DismissGesture.Pan) {
                    val passiveVel = runCatching { passiveVelocityTracker.calculateVelocity() }
                        .getOrDefault(Velocity.Zero)
                    val fallbackVelY = velY * currentRenderScaleRef[0]
                    val effectiveVelY = if (abs(passiveVel.y) > 1f) passiveVel.y else fallbackVelY
                    endInteractiveDrag(Offset(passiveVel.x, effectiveVelY))
                }
            }
            val isPanActiveNow = { activeDragGesture == Ios26DismissGesture.Pan && dragTravelPx > 0f }

            val stageModifier = if (isInteractiveScalePhase) {
                Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(width = targetWDp, height = targetHDp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = renderScale
                        scaleY = renderScale
                    }
            } else {
                Modifier.fillMaxSize()
            }

            Box(modifier = stageModifier) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .subpageGlassSceneBackdrop(
                            bundle = modalOrbPreBlurBundle,
                            topOnly = true,
                            topOnlyFraction = 0.24f,
                            useHeroPatchFreeze = false,
                        )
                        .background(bodySurface),
                ) {
                    if (activeGroup.isMangaBookmarkOnly) {
                        StatsFloatingMangaBookBody(
                            group = activeGroup,
                            bookCoverBitmap = resolvedHeroBitmap,
                            heroTheme = heroTheme,
                            sourceWDp = sourceWDp,
                            sourceHDp = sourceHDp,
                            bodyFixedWidthDp = targetWDp,
                            headerMorphT = headerMorphT,
                            heroDragModifier = heroDragModifier,
                            bodySurface = bodySurface,
                            bodyContentAlpha = bodyContentAlpha,
                            nowMillis = nowMillis,
                            palette = palette,
                            isDark = isDark,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            subtleText = subtleText,
                            resolveMangaBookmarkThumb = resolveMangaBookmarkThumb,
                            activeActionItemKey = activeActionItemKey,
                            slotAlphaProvider = slotAlphaProvider,
                            isPanActiveProvider = isPanActiveNow,
                            panTravelProvider = { dragTravelPx },
                            onHeaderScrolledOutChanged = { isHeaderScrolledOut = it },
                            onOverscrollDelta = onBodyOverscrollDelta,
                            onOverscrollFling = onBodyOverscrollFling,
                            onClickItem = onClickItem,
                            onLongPressItem = onLongPressItem,
                        )
                    } else {
                        StatsFloatingNovelBookBody(
                            group = activeGroup,
                            bookCoverThumb = resolvedHeroBitmap,
                            heroTheme = heroTheme,
                            sourceWDp = sourceWDp,
                            sourceHDp = sourceHDp,
                            bodyFixedWidthDp = targetWDp,
                            headerMorphT = headerMorphT,
                            heroDragModifier = heroDragModifier,
                            bodySurface = bodySurface,
                            bodyContentAlpha = bodyContentAlpha,
                            nowMillis = nowMillis,
                            colorSemantics = colorSemantics,
                            palette = palette,
                            isDark = isDark,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            subtleText = subtleText,
                            hairlineColor = hairlineColor,
                            noteCalloutBg = noteCalloutBg,
                            activeActionItemKey = activeActionItemKey,
                            slotAlphaProvider = slotAlphaProvider,
                            isPanActiveProvider = isPanActiveNow,
                            panTravelProvider = { dragTravelPx },
                            onHeaderScrolledOutChanged = { isHeaderScrolledOut = it },
                            onOverscrollDelta = onBodyOverscrollDelta,
                            onOverscrollFling = onBodyOverscrollFling,
                            onClickItem = { item, rect -> onClickItem(item, rect, null) },
                            onLongPressItem = onLongPressItem,
                        )
                    }
                }

                // Concentric top-right Liquid Glass Orbs: [ Share Markdown ] + [ × Close ]
                com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur(modalOrbPreBlurBundle) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp)
                        .graphicsLayer { alpha = orbAlpha },
                ) {
                    LiquidGlassOrb(
                        onTap = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExportBookMarkdown(activeGroup)
                        },
                        palette = palette,
                        size = 34.dp,
                        backdrop = modalOrbBackdrop,
                        contentDescription = "导出本书 Markdown",
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Share,
                            contentDescription = null,
                            tint = orbIconColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    LiquidGlassOrb(
                        onTap = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismissRequest()
                        },
                        palette = palette,
                        size = 34.dp,
                        backdrop = modalOrbBackdrop,
                        contentDescription = "关闭书籍标注卡片",
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Close,
                            contentDescription = null,
                            tint = orbIconColor,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                }
            }

            // Source cross-fade ONLY during interactive drag-release landing OR when closing after scrolling
            // past the editorial header (normal open/close at scroll top is 100% single-layer one-shot!).
            val landingCrossFadeAlpha = when {
                isInteractiveScalePhase && activeDeparture?.toSource == true -> currentFrame.sourceOpacity
                !isInteractiveScalePhase && !isOpeningFlight && isHeaderScrolledOut -> currentFrame.sourceOpacity
                else -> 0f
            }
            if (landingCrossFadeAlpha > 0.004f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = landingCrossFadeAlpha },
                ) {
                    StatsTodayNovelHeroArtworkAndGradient(
                        bookTitle = activeGroup.bookTitle,
                        coverBitmap = resolvedHeroBitmap,
                        heroTheme = heroTheme,
                        blurSpec = AppleProgressiveBlurSpec.BentoCard,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (activeGroup.isMangaBookmarkOnly) {
                        StatsTodayMangaHeroCollapsedCaption(
                            group = activeGroup,
                            nowMillis = nowMillis,
                            palette = palette,
                            isDark = isDark,
                            heroTheme = heroTheme,
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    } else {
                        StatsTodayNovelHeroCollapsedCaption(
                            group = activeGroup,
                            colorSemantics = colorSemantics,
                            palette = palette,
                            isDark = isDark,
                            heroTheme = heroTheme,
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsFloatingNovelBookBody(
    group: StatsAnnotationBookGroup,
    bookCoverThumb: ImageBitmap?,
    heroTheme: TodayHeroCardTheme,
    sourceWDp: Dp,
    sourceHDp: Dp,
    bodyFixedWidthDp: Dp,
    headerMorphT: Float,
    heroDragModifier: Modifier,
    bodySurface: Color,
    bodyContentAlpha: Float,
    nowMillis: Long,
    colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    hairlineColor: Color,
    noteCalloutBg: Color,
    activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float,
    isPanActiveProvider: () -> Boolean,
    panTravelProvider: () -> Float,
    onHeaderScrolledOutChanged: (Boolean) -> Unit,
    onOverscrollDelta: (Float) -> Unit,
    onOverscrollFling: (Float) -> Unit,
    onClickItem: (StatsAnnotationWallItem, Rect?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
) {
    val listState = rememberLazyListState()
    val scrolledPastHeader by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    LaunchedEffect(scrolledPastHeader) {
        onHeaderScrolledOutChanged(scrolledPastHeader)
    }
    val activeHighlightBg = if (isDark) {
        palette.primarySoft.copy(alpha = 0.16f)
    } else {
        palette.primary.copy(alpha = 0.09f)
    }

    val pullToDismissConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isPanActiveProvider() && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = available.y.coerceAtLeast(-panTravelProvider())
                    onOverscrollDelta(consumedY)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f && source == NestedScrollSource.UserInput) {
                    onOverscrollDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isPanActiveProvider()) {
                    onOverscrollFling(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 22.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(bodySurface)
                .nestedScroll(pullToDismissConnection),
        ) {
            item(key = "hero_header") {
                StatsEditorialOneShotHeroHeader(
                    group = group,
                    coverBitmap = bookCoverThumb,
                    heroTheme = heroTheme,
                    sourceWDp = sourceWDp,
                    sourceHDp = sourceHDp,
                    targetWDp = bodyFixedWidthDp,
                    morphT = headerMorphT,
                    isDark = isDark,
                    heroDragModifier = heroDragModifier,
                ) {
                    StatsTodayNovelHeroCollapsedCaption(
                        group = group,
                        colorSemantics = colorSemantics,
                        palette = palette,
                        isDark = isDark,
                        heroTheme = heroTheme,
                        horizontalPaddingDp = 0.dp,
                        topPaddingDp = 0.dp,
                        bottomPaddingDp = 0.dp,
                    )
                }
            }

            item(key = "body_top_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }

            itemsIndexed(
                items = group.items,
                key = { _, it -> it.key },
            ) { idx, item ->
                val accentColor = remember(item.highlightColorArgb, item.kind, palette.primary, palette.primarySoft, isDark) {
                    item.highlightColorArgb?.let { Color(it) }
                        ?: if (isDark) lerpColor(palette.primarySoft, Color.White, 0.14f) else palette.primary
                }
                val kindBadgeText = remember(item.kind, item.highlightColorArgb, item.annotationStyle, colorSemantics) {
                    when (item.kind) {
                        StatsAnnotationItemKind.Bookmark -> "书签"
                        StatsAnnotationItemKind.Highlight ->
                            item.highlightColorArgb?.let { resolveStatsHighlightLabel(it, colorSemantics) } ?: "划线"
                        StatsAnnotationItemKind.Note -> "想法"
                    }
                }
                val timeText = remember(item.createdAtMillis, nowMillis) {
                    formatWallRelativeTime(item.createdAtMillis, nowMillis)
                }
                val itemExcerpt = item.excerptText.ifBlank {
                    val pct = com.squartor.reader.model.formatReadingProgressPercent(item.progress)
                    "${item.chapterTitle} · $pct%"
                }
                var rowRect by remember(item.key) { mutableStateOf<Rect?>(null) }
                val rowShape = RoundedCornerShape(10.dp)

                // Unbounded fixed-width wrapper prevents body text reflow while card widens during one-shot flight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                        .width(bodyFixedWidthDp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .graphicsLayer { alpha = bodyContentAlpha * slotAlphaProvider(item.key) },
                    ) {
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .height(0.5.dp)
                                    .background(hairlineColor),
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) rowRect = coords.unclippedBoundsInRoot()
                                }
                                .clip(rowShape)
                                .then(
                                    if (activeActionItemKey == item.key) Modifier.background(activeHighlightBg) else Modifier,
                                )
                                .glassPressable(
                                    onClick = { onClickItem(item, rowRect) },
                                    shape = rowShape,
                                    tier = GlassPressTier.Row,
                                    isDarkSurface = isDark,
                                    onLongPressStart = { onLongPressItem(item, rowRect) },
                                    longPressDelayMs = 360L,
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            if (!item.customTitle.isNullOrBlank()) {
                                Text(
                                    text = item.customTitle,
                                    color = primaryText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = itemExcerpt,
                                    color = primaryText.copy(alpha = if (isDark) 0.95f else 0.93f),
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (!item.noteText.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 13.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(noteCalloutBg)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.Edit,
                                        contentDescription = null,
                                        tint = secondaryText.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(12.dp),
                                    )
                                    Text(
                                        text = item.noteText,
                                        color = if (isDark) Color(0xFFE4E7EE) else Color(0xFF2D313F),
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 13.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                    Text(
                                        text = kindBadgeText,
                                        color = secondaryText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                    Text(
                                        text = "· ${item.chapterTitle}",
                                        color = subtleText,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = timeText,
                                    color = subtleText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsFloatingMangaBookBody(
    group: StatsAnnotationBookGroup,
    bookCoverBitmap: ImageBitmap?,
    heroTheme: TodayHeroCardTheme,
    sourceWDp: Dp,
    sourceHDp: Dp,
    bodyFixedWidthDp: Dp,
    headerMorphT: Float,
    heroDragModifier: Modifier,
    bodySurface: Color,
    bodyContentAlpha: Float,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    activeActionItemKey: String?,
    slotAlphaProvider: (String) -> Float,
    isPanActiveProvider: () -> Boolean,
    panTravelProvider: () -> Float,
    onHeaderScrolledOutChanged: (Boolean) -> Unit,
    onOverscrollDelta: (Float) -> Unit,
    onOverscrollFling: (Float) -> Unit,
    onClickItem: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    onLongPressItem: (StatsAnnotationWallItem, Rect?) -> Unit,
) {
    val listState = rememberLazyListState()
    val scrolledPastHeader by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    LaunchedEffect(scrolledPastHeader) {
        onHeaderScrolledOutChanged(scrolledPastHeader)
    }
    val pagePlaceholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFECEEF3)
    val tileFixedWidthDp = ((bodyFixedWidthDp.value - 44f) * 0.5f).coerceAtLeast(110f).dp
    val pageRows = remember(group.items) { group.items.chunked(2) }

    val pullToDismissConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isPanActiveProvider() && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = available.y.coerceAtLeast(-panTravelProvider())
                    onOverscrollDelta(consumedY)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f && source == NestedScrollSource.UserInput) {
                    onOverscrollDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isPanActiveProvider()) {
                    onOverscrollFling(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 22.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(bodySurface)
                .nestedScroll(pullToDismissConnection),
        ) {
            item(key = "manga_hero_header") {
                StatsEditorialOneShotHeroHeader(
                    group = group,
                    coverBitmap = bookCoverBitmap,
                    heroTheme = heroTheme,
                    sourceWDp = sourceWDp,
                    sourceHDp = sourceHDp,
                    targetWDp = bodyFixedWidthDp,
                    morphT = headerMorphT,
                    isDark = isDark,
                    heroDragModifier = heroDragModifier,
                ) {
                    StatsTodayMangaHeroCollapsedCaption(
                        group = group,
                        nowMillis = nowMillis,
                        palette = palette,
                        isDark = isDark,
                        heroTheme = heroTheme,
                        horizontalPaddingDp = 0.dp,
                        topPaddingDp = 0.dp,
                        bottomPaddingDp = 0.dp,
                    )
                }
            }

            item(key = "manga_body_top_spacer") {
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Pure #FFFFFF / #1C1C1E 2-column gallery of all bookmarked real manga pages.
            itemsIndexed(
                items = pageRows,
                key = { rowIdx, rowItems -> "manga_row_${rowIdx}_${rowItems.first().key}" },
            ) { rowIdx, rowItems ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                        .width(bodyFixedWidthDp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = if (rowIdx > 0) 14.dp else 0.dp,
                            ),
                    ) {
                        @Composable
                        fun MangaBookmarkTile(item: StatsAnnotationWallItem, modifier: Modifier) {
                            val pageNum = resolveMangaBookmarkDisplayPageNumber(item)
                            val progressPct = (item.progress * 100.0).roundToInt().coerceIn(0, 100)
                            var pageRect by remember(item.key) { mutableStateOf<Rect?>(null) }
                            val pageThumb by produceState<ImageBitmap?>(
                                initialValue = null,
                                item.book.id,
                                item.chapterIndex,
                                item.pageIndex,
                                resolveMangaBookmarkThumb,
                            ) {
                                if (resolveMangaBookmarkThumb != null) {
                                    value = withContext(Dispatchers.IO) {
                                        runCatching {
                                            resolveMangaBookmarkThumb(item.book, item.chapterIndex, item.pageIndex)
                                        }.getOrNull()
                                    }
                                }
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = modifier
                                    .graphicsLayer { alpha = bodyContentAlpha * slotAlphaProvider(item.key) }
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) pageRect = coords.unclippedBoundsInRoot()
                                    }
                                    .clip(AppleContinuousRoundedCornerShape(9.dp))
                                    .then(
                                        if (activeActionItemKey == item.key) {
                                            Modifier.background(
                                                if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .glassPressable(
                                        onClick = { onClickItem(item, pageRect, pageThumb) },
                                        shape = AppleContinuousRoundedCornerShape(9.dp),
                                        tier = GlassPressTier.Row,
                                        isDarkSurface = isDark,
                                        onLongPressStart = { onLongPressItem(item, pageRect) },
                                        longPressDelayMs = 360L,
                                    ),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(tileFixedWidthDp / 0.74f)
                                        .clip(AppleContinuousRoundedCornerShape(9.dp))
                                        .background(pagePlaceholderBg),
                                ) {
                                    StatsMangaRealPageImage(
                                        pageThumb = pageThumb,
                                        bookTitle = group.bookTitle,
                                        pageNumber = pageNum,
                                        secondaryText = secondaryText,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp),
                                ) {
                                    Text(
                                        text = formatMangaBookmarkPageLabel(item),
                                        color = primaryText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                    Text(
                                        text = "$progressPct%",
                                        color = subtleText,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                }
                            }
                        }

                        MangaBookmarkTile(item = rowItems[0], modifier = Modifier.weight(1f))
                        if (rowItems.size > 1) {
                            MangaBookmarkTile(item = rowItems[1], modifier = Modifier.weight(1f))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
