package com.squartor.reader.ui.reader

import android.graphics.Bitmap
import android.util.LruCache
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toSoftwareReadableOrSelf
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.screens.TabularNumStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
internal data class AudioPlayerThemeColors(
    val baseBg: Color,
    val coverPrimary: Color,
    val coverSecondary: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentPillBg: Color,
    val activeSquareBg: Color,
    val activeSquareIconTint: Color,
    val activeChipBg: Color,
    val inactiveChipBg: Color,
    val popoverTint: Color,
    val trackInactive: Color,
    val trackActive: Color,
)

internal data class AudiobookCoverAmbientState(
    val thumbBitmap: ImageBitmap?,
    val coverBitmap: ImageBitmap?,
    val ambientCoverBitmap: ImageBitmap?,
    val playerColors: AudioPlayerThemeColors,
    val breathPhase: Float,
)

private fun calibrateAmbientOrbColor(raw: Color, fallback: Color): Color {
    val src = if (raw.alpha > 0.01f) raw.copy(alpha = 1f) else fallback
    val lum = src.luminance()
    return when {
        lum > 0.62f -> lerpColor(src, Color(0xFF1A2238), 0.48f)
        lum > 0.44f -> lerpColor(src, Color(0xFF141826), 0.28f)
        lum < 0.08f -> lerpColor(src, Color(0xFF3E4B78), 0.34f)
        else -> src
    }
}

/**
 * Apple Music iOS 26 always-immersive dark fluid cover palette (independent of system Light/Dark
 * mode): pure-white high-contrast typography (`100%` primary / `65%` secondary / `40%` muted)
 * floating over rich cover-extracted ambient blooms and translucent dark glass popovers.
 */
internal fun buildAudioPlayerThemeColors(
    coverPrimary: Color,
    coverSecondary: Color,
    surfaceMaterial: SurfaceMaterialMode,
): AudioPlayerThemeColors {
    val orbPrimary = calibrateAmbientOrbColor(coverPrimary, Color(0xFF3B4F7A))
    val orbSecondary = calibrateAmbientOrbColor(coverSecondary, Color(0xFF5A3F73))
    val deepBase = lerpColor(Color(0xFF0A0C14), orbPrimary, 0.26f)
    val luminousAccent = lerpColor(orbPrimary, Color.White, 0.48f)
    val deepInvertedTint = lerpColor(orbPrimary, Color(0xFF0D101B), 0.68f)
    return AudioPlayerThemeColors(
        baseBg = deepBase,
        coverPrimary = orbPrimary,
        coverSecondary = orbSecondary,
        inkPrimary = Color.White,
        inkSecondary = Color.White.copy(alpha = 0.65f),
        inkMuted = Color.White.copy(alpha = 0.40f),
        accent = luminousAccent,
        accentPillBg = Color.White.copy(alpha = 0.16f),
        activeSquareBg = Color.White.copy(alpha = 0.94f),
        activeSquareIconTint = deepInvertedTint,
        activeChipBg = Color.White.copy(alpha = 0.94f),
        inactiveChipBg = Color.White.copy(alpha = 0.12f),
        popoverTint = Color(0xFF181B26).copy(alpha = if (surfaceMaterial.usesRealtimeBackdrop) 0.56f else 0.94f),
        trackInactive = Color.White.copy(alpha = 0.22f),
        trackActive = Color.White.copy(alpha = 0.92f),
    )
}

@Composable
internal fun rememberAudioPlayerThemeColors(
    coverPrimary: Color,
    coverSecondary: Color,
    surfaceMaterial: SurfaceMaterialMode,
): AudioPlayerThemeColors = remember(coverPrimary, coverSecondary, surfaceMaterial) {
    buildAudioPlayerThemeColors(
        coverPrimary = coverPrimary,
        coverSecondary = coverSecondary,
        surfaceMaterial = surfaceMaterial,
    )
}

private object AudiobookPreBlurredAmbientCache {
    private const val TARGET_W = 96
    private const val TARGET_H = 128
    private const val BLUR_RADIUS = 12
    private val cache = object : LruCache<String, ImageBitmap>(12) {}

    fun get(bookId: String): ImageBitmap? = synchronized(cache) { cache.get(bookId) }

    fun getOrBake(bookId: String, source: ImageBitmap): ImageBitmap? {
        get(bookId)?.let { return it }
        val baked = bakeSoftAmbientBitmap(source) ?: return null
        synchronized(cache) {
            cache.put(bookId, baked)
        }
        return baked
    }

    private fun bakeSoftAmbientBitmap(source: ImageBitmap): ImageBitmap? {
        val raw = runCatching { source.asAndroidBitmap() }.getOrNull() ?: return null
        if (raw.isRecycled || raw.width <= 0 || raw.height <= 0) return null
        val (readable, recycleReadable) = raw.toSoftwareReadableOrSelf()
        if (readable.isRecycled || readable.width <= 0 || readable.height <= 0) return null
        val working = try {
            val scaled = runCatching {
                Bitmap.createScaledBitmap(readable, TARGET_W, TARGET_H, true)
            }.getOrNull() ?: return null
            if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
                if (scaled === readable && recycleReadable) {
                    scaled.copy(Bitmap.Config.ARGB_8888, true) ?: return null
                } else {
                    scaled
                }
            } else {
                val copied = scaled.copy(Bitmap.Config.ARGB_8888, true)
                if (scaled !== readable && scaled !== copied && !scaled.isRecycled) scaled.recycle()
                copied ?: return null
            }
        } finally {
            if (recycleReadable && !readable.isRecycled) {
                readable.recycle()
            }
        }
        val pixels = IntArray(TARGET_W * TARGET_H)
        val scratch = IntArray(TARGET_W * TARGET_H)
        working.getPixels(pixels, 0, TARGET_W, 0, 0, TARGET_W, TARGET_H)
        // Two separable box-blur passes at r=12 on 96x128 ≈ smooth ~135px fullscreen Gaussian glow (<0.7ms CPU, 0 GPU blur cost!)
        repeat(2) {
            boxBlurHorizontal(pixels, scratch, TARGET_W, TARGET_H, BLUR_RADIUS)
            boxBlurVertical(scratch, pixels, TARGET_W, TARGET_H, BLUR_RADIUS)
        }
        working.setPixels(pixels, 0, TARGET_W, 0, 0, TARGET_W, TARGET_H)
        return working.asImageBitmap()
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val span = r * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -r..r) {
                val p = src[row + k.coerceIn(0, w - 1)]
                sr += (p ushr 16) and 0xFF
                sg += (p ushr 8) and 0xFF
                sb += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((sr / span) shl 16) or ((sg / span) shl 8) or (sb / span)
                val outP = src[row + (x - r).coerceIn(0, w - 1)]
                val inP = src[row + (x + r + 1).coerceIn(0, w - 1)]
                sr += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                sg += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                sb += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val span = r * 2 + 1
        for (x in 0 until w) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -r..r) {
                val p = src[k.coerceIn(0, h - 1) * w + x]
                sr += (p ushr 16) and 0xFF
                sg += (p ushr 8) and 0xFF
                sb += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sr / span) shl 16) or ((sg / span) shl 8) or (sb / span)
                val outP = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inP = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sr += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                sg += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                sb += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }
}

@Composable
internal fun rememberAudiobookCoverAmbientState(
    book: BookEntry?,
    isPlaying: Boolean,
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode,
    powerSave: Boolean,
    isTransitioning: Boolean = false,
): AudiobookCoverAmbientState {
    val coverTick = CoverAssetCache.versionTick
    val thumbBitmap = remember(book?.id, book?.coverPath, coverTick) {
        if (book != null && !book.coverPath.isNullOrBlank()) {
            CoverAssetCache.getThumb(book.id)
        } else {
            null
        }
    }
    val coverBitmap = remember(book?.id, book?.coverPath, coverTick) {
        if (book != null && !book.coverPath.isNullOrBlank()) {
            CoverAssetCache.getRawCoverBitmap(book.id)?.takeIf { !it.isRecycled }?.asImageBitmap()
                ?: CoverAssetCache.getThumb(book.id)
        } else {
            null
        }
    }
    val rawAmbientSource = thumbBitmap ?: coverBitmap
    if (book != null && !book.coverPath.isNullOrBlank() && coverBitmap == null) {
        LaunchedEffect(book.id, book.coverPath) {
            CoverAssetCache.ensureLoaded(book)
        }
    }
    val preBlurredAmbientBitmap by produceState<ImageBitmap?>(
        initialValue = book?.id?.let { AudiobookPreBlurredAmbientCache.get(it) },
        key1 = book?.id,
        key2 = rawAmbientSource,
    ) {
        val id = book?.id
        val src = rawAmbientSource
        if (id == null || src == null) {
            value = null
            return@produceState
        }
        val cached = AudiobookPreBlurredAmbientCache.get(id)
        if (cached != null) {
            value = cached
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            AudiobookPreBlurredAmbientCache.getOrBake(id, src)
        }
    }

    val coverPrimary = remember(book?.id, coverTick, palette.primary) {
        book?.let { CoverAssetCache.getAmbientColor(it, 0, palette) } ?: palette.primary
    }
    val coverSecondary = remember(book?.id, coverTick, palette.primarySoft) {
        book?.let { CoverAssetCache.getSecondaryAmbientColor(it, 1, palette) } ?: palette.primarySoft
    }
    // Always-immersive Apple Music dark fluid cover palette regardless of system Light/Dark mode
    val playerColors = rememberAudioPlayerThemeColors(
        coverPrimary = coverPrimary,
        coverSecondary = coverSecondary,
        surfaceMaterial = surfaceMaterial,
    )

    // Slow breathing ambient aura phase (paused cleanly during expand/close transition, pause, CleanMinimal, or PowerSave)
    val shouldBreathe = isPlaying && !isTransitioning && !powerSave && surfaceMaterial != SurfaceMaterialMode.cleanMinimal
    val breathPhase = if (shouldBreathe) {
        val infinite = rememberInfiniteTransition(label = "audiobookAmbientBreath")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "audiobookAmbientPhase",
        )
        p
    } else {
        0.55f
    }

    return AudiobookCoverAmbientState(
        thumbBitmap = thumbBitmap,
        coverBitmap = coverBitmap,
        ambientCoverBitmap = preBlurredAmbientBitmap,
        playerColors = playerColors,
        breathPhase = breathPhase,
    )
}

@Composable
internal fun AudiobookBreathingAmbientCanvas(
    colors: AudioPlayerThemeColors,
    coverBitmap: ImageBitmap?,
    phase: Float,
    surfaceMaterial: SurfaceMaterialMode,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val isMinimal = surfaceMaterial == SurfaceMaterialMode.cleanMinimal
    val glowScale = if (isMinimal) 0.52f else 1.0f

    Box(modifier = modifier.background(colors.baseBg)) {
        // Pre-baked 96x128 blurred cover stretched via hardware bilinear filtering (0ms GPU blur cost!)
        if (coverBitmap != null && !isMinimal && !powerSave) {
            Image(
                bitmap = coverBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val driftX = sin(phase) * size.width * 0.08f
                        val driftY = cos(phase * 0.85f) * size.height * 0.06f
                        scaleX = 1.62f
                        scaleY = 1.62f
                        translationX = driftX
                        translationY = driftY
                        rotationZ = sin(phase * 0.5f) * 8f
                        alpha = 0.66f
                    },
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)

            val sx = sin(phase)
            val cx = cos(phase)

            // Orb 1: Upper-left cover-primary fluid bloom
            val c1 = Offset(
                x = w * (0.26f + 0.15f * sx),
                y = h * (0.20f + 0.07f * cx),
            )
            val r1 = maxOf(w, h) * 0.76f
            val a1 = 0.44f * glowScale
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.coverPrimary.copy(alpha = a1),
                        colors.coverPrimary.copy(alpha = a1 * 0.36f),
                        Color.Transparent,
                    ),
                    center = c1,
                    radius = r1,
                ),
            )

            // Orb 2: Mid-right secondary harmonic fluid bloom
            val c2 = Offset(
                x = w * (0.80f - 0.13f * cx),
                y = h * (0.46f + 0.09f * sx),
            )
            val r2 = maxOf(w, h) * 0.68f
            val a2 = 0.36f * glowScale
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.coverSecondary.copy(alpha = a2),
                        colors.coverSecondary.copy(alpha = a2 * 0.30f),
                        Color.Transparent,
                    ),
                    center = c2,
                    radius = r2,
                ),
            )

            // Balanced dark ambient legibility gradient (guarantees crisp pure-white typography
            // even on bright pastel/white covers — never a pale white veil!)
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0xFF070910).copy(alpha = 0.30f),
                    0.38f to Color(0xFF080A12).copy(alpha = 0.24f),
                    0.72f to Color(0xFF06080E).copy(alpha = 0.48f),
                    1.0f to Color(0xFF05060B).copy(alpha = 0.72f),
                ),
            )
        }
    }
}

@Composable
internal fun AudiobookFramelessTopChrome(
    state: AudiobookPlaybackState,
    colors: AudioPlayerThemeColors,
    onMinimize: () -> Unit,
    onStopAndClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val powerSave = LocalPowerSaveMode.current
    val wavePhase = if (state.isPlaying && !powerSave) {
        val t = rememberInfiniteTransition(label = "audioTopWave")
        val p by t.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "audioTopWavePhase",
        )
        p
    } else {
        0f
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        // Minimal Apple Music top grabber handle
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.5.dp)
                .clip(CircleShape)
                .background(colors.inkPrimary.copy(alpha = 0.32f)),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onMinimize,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        isDarkSurface = true,
                        contentDescription = "收起播放器",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.inkPrimary.copy(alpha = 0.74f),
                    modifier = Modifier.size(26.dp),
                )
            }

            // Frameless chapter & engine micro-caption
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Canvas(modifier = Modifier.size(width = 13.dp, height = 11.dp)) {
                    val barCount = 3
                    val barW = 2.2.dp.toPx()
                    val gap = (size.width - barCount * barW) / (barCount - 1)
                    for (i in 0 until barCount) {
                        val frac = if (state.isPlaying) {
                            val s = sin(wavePhase + i * 1.15f) * 0.5f + 0.5f
                            (0.28f + 0.72f * s).coerceIn(0.25f, 1f)
                        } else {
                            0.35f
                        }
                        val bh = size.height * frac
                        val x = i * (barW + gap)
                        drawRoundRect(
                            color = if (state.isPlaying) colors.accent else colors.inkMuted,
                            topLeft = Offset(x, (size.height - bh) * 0.5f),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                        )
                    }
                }
                val chLabel = "第 ${state.chapterIndex + 1}/${state.chapterCount.coerceAtLeast(1)} 章"
                Text(
                    text = "$chLabel · ${state.engineKind.badge}",
                    color = colors.inkSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onStopAndClose,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        isDarkSurface = true,
                        contentDescription = "停止听书并关闭",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.inkPrimary.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Unified Apple Music iOS 26 Cover <-> Immersive Lyrics (`词句`) shared-element stage:
 * - Cover mode (`lyricsT = 0`): centered hero portrait cover (`1.0x` playing with warm glow shadow,
 *   softly springing to `0.84x` with tightened shadow when paused) + frameless title/author +
 *   ultra-light frameless active-sentence preview. Tapping the cover enters Lyrics mode cleanly
 *   (play/pause is exclusively controlled by the central transport button).
 * - Lyrics mode (`lyricsT = 1`): the exact same cover glides smoothly to a compact top-left
 *   thumbnail beside the title/chapter while large highlighted scrollable Apple-Music-style lyrics
 *   expand cleanly below (tap top-left cover/header to return to Cover mode, tap any sentence to seek!).
 */
@Composable
internal fun AudiobookSharedCoverLyricsStage(
    book: BookEntry?,
    coverBitmap: ImageBitmap?,
    state: AudiobookPlaybackState,
    colors: AudioPlayerThemeColors,
    lyricsMode: Boolean,
    onToggleLyricsMode: (Boolean) -> Unit,
    onSelectSentence: (Int) -> Unit,
    controlsAlphaProvider: () -> Float = { 1f },
    controlsOffsetYPxProvider: () -> Float = { 0f },
    coverVisibilityProvider: () -> Float = { 1f },
    onHeroCoverBoundsInRoot: ((Rect) -> Unit)? = null,
) {
    val lyricsT by animateFloatAsState(
        targetValue = if (lyricsMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f, visibilityThreshold = 0.001f),
        label = "audiobookCoverLyricsMorph",
    )
    // Apple Music breathing cover scale: 1.0f when playing -> 0.84f when paused
    val playBreathScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.84f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 240f, visibilityThreshold = 0.001f),
        label = "audiobookCoverPlayBreath",
    )
    val playShadowWeight by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "audiobookCoverShadowWeight",
    )

    val bookTitle = book?.title?.let(::cleanBookTitle) ?: "正在听书"
    val authorText = book?.author?.takeIf { it.isNotBlank() && it != "未知作者" }
    val chapterSubtitle = state.chapterTitle.ifBlank { "第 ${state.chapterIndex + 1} 章" }
    val coverSubMeta = buildString {
        if (state.chapterTitle.isNotBlank()) append(state.chapterTitle)
        if (authorText != null) {
            if (isNotEmpty()) append(" · ")
            append(authorText)
        }
    }.ifBlank { chapterSubtitle }
    val currentText = state.errorMessage
        ?: state.currentSentence?.text
        ?: if (state.isLoading) "正在加载章节文本…" else "准备开始朗读…"

    val listState = rememberLazyListState()
    LaunchedEffect(lyricsMode, state.chapterIndex, state.sentenceIndex) {
        if (lyricsMode && state.sentenceIndex in state.sentences.indices) {
            runCatching {
                listState.animateScrollToItem(
                    index = (state.sentenceIndex - 1).coerceAtLeast(0),
                    scrollOffset = -32,
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val stageW = maxWidth
        val stageH = maxHeight

        // Compute responsive hero cover geometry (0.70 portrait aspect)
        val maxHeroH = (stageH - 144.dp).coerceIn(160.dp, 322.dp)
        val maxHeroW = (stageW * 0.68f).coerceAtMost(maxHeroH * 0.70f)
        val heroW = maxHeroW.coerceAtLeast(116.dp)
        val heroH = (heroW / 0.70f).coerceAtMost(maxHeroH)
        val heroX = (stageW - heroW) * 0.5f
        val heroY = ((stageH - heroH - 124.dp) * 0.44f).coerceAtLeast(6.dp)

        // Compact top-left thumbnail geometry in Lyrics mode
        val miniW = 44.dp
        val miniH = 62.dp
        val miniX = 0.dp
        val miniY = 4.dp

        val t = lyricsT.coerceIn(0f, 1f)
        val curW = lerpDp(heroW, miniW, t)
        val curH = lerpDp(heroH, miniH, t)
        val curX = lerpDp(heroX, miniX, t)
        val curY = lerpDp(heroY, miniY, t)
        val curCorner = lerpDp(14.dp, 8.dp, t)
        val effectiveScale = lerp(playBreathScale, 1.0f, t)
        val shadowElevationDp = lerpDp(lerpDp(12.dp, 26.dp, playShadowWeight), 6.dp, t)

        // 1. Cover Mode frameless title/author + active sentence preview (below hero cover)
        val coverMetaAlpha = (1f - t * 2.2f).coerceIn(0f, 1f)
        if (coverMetaAlpha > 0.01f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = heroY + heroH + 18.dp)
                    .graphicsLayer {
                        alpha = coverMetaAlpha * controlsAlphaProvider().coerceIn(0f, 1f)
                        translationY = -20.dp.toPx() * t + controlsOffsetYPxProvider()
                    },
            ) {
                Text(
                    text = bookTitle,
                    color = colors.inkPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = coverSubMeta,
                    color = colors.inkSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                // Frameless ultra-light active-sentence preview (tap to expand synced lyrics)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleLyricsMode(true) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    AnimatedContent(
                        targetState = currentText,
                        transitionSpec = {
                            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                        },
                        label = "framelessActiveSentencePreview",
                    ) { sentenceText ->
                        Text(
                            text = sentenceText,
                            color = if (state.errorMessage != null) {
                                Color(0xFFFF867C)
                            } else {
                                colors.inkSecondary
                            },
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 2. Lyrics Mode frameless compact header text beside top-left thumbnail
        val lyricsHeaderAlpha = ((t - 0.34f) / 0.66f).coerceIn(0f, 1f)
        if (lyricsHeaderAlpha > 0.01f) {
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(miniH)
                    .offset(y = miniY)
                    .padding(start = miniW + 14.dp)
                    .graphicsLayer {
                        alpha = lyricsHeaderAlpha * controlsAlphaProvider().coerceIn(0f, 1f)
                        translationX = (1f - lyricsHeaderAlpha) * 14.dp.toPx()
                        translationY = controlsOffsetYPxProvider()
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onToggleLyricsMode(false) },
                    ),
            ) {
                Text(
                    text = bookTitle,
                    color = colors.inkPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = coverSubMeta,
                    color = colors.inkSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 3. Immersive Apple-Music-style scrollable lyrics stream
        val lyricsBodyAlpha = ((t - 0.18f) / 0.82f).coerceIn(0f, 1f)
        if (lyricsBodyAlpha > 0.01f) {
            val topHeaderClearance = miniY + miniH + 14.dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topHeaderClearance)
                    .graphicsLayer {
                        alpha = lyricsBodyAlpha * controlsAlphaProvider().coerceIn(0f, 1f)
                        translationY = (1f - lyricsBodyAlpha) * 26.dp.toPx() + controlsOffsetYPxProvider()
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.09f to Color.Black,
                                0.86f to Color.Black,
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                if (state.sentences.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.errorMessage ?: if (state.isLoading) "正在解析章节…" else "本章无可朗读文本",
                            color = colors.inkSecondary,
                            fontSize = 15.sp,
                        )
                    }
                } else {
                    val activeTextShadow = remember(colors.accent) {
                        Shadow(
                            color = colors.accent.copy(alpha = 0.28f),
                            offset = Offset.Zero,
                            blurRadius = 14f,
                        )
                    }
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 26.dp, bottom = 52.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(state.sentences, key = { _, s -> s.index }) { idx, sentence ->
                            val isCurrent = idx == state.sentenceIndex
                            val dist = abs(idx - state.sentenceIndex)
                            // Apple Music pure-white typography contrast: active 100%, inactive 34%~42%
                            val targetAlpha = when {
                                isCurrent -> 1.0f
                                dist == 1 -> 0.42f
                                dist == 2 -> 0.37f
                                else -> 0.34f
                            }
                            val animAlpha by animateFloatAsState(
                                targetValue = targetAlpha,
                                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                label = "appleMusicLyricAlpha",
                            )
                            val activeScale by animateFloatAsState(
                                targetValue = if (isCurrent) 1.0f else 0.965f,
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
                                label = "appleMusicLyricScale",
                            )
                            Text(
                                text = sentence.text,
                                color = colors.inkPrimary.copy(alpha = animAlpha),
                                fontSize = if (isCurrent) 22.sp else 18.5.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                lineHeight = if (isCurrent) 32.sp else 27.sp,
                                style = TextStyle(
                                    shadow = if (isCurrent) activeTextShadow else null,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = activeScale
                                        scaleY = activeScale
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    }
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectSentence(idx) }
                                    .padding(horizontal = 2.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // 4. Shared Morphing Book Cover Art (glides seamlessly from hero center <-> compact top-left;
        //    tapping cover ALWAYS toggles Cover <-> Lyrics mode, never toggles Play/Pause;
        //    hidden via coverVisibilityProvider during Apple Music flight while top-level flying cover renders)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(x = curX, y = curY)
                .size(width = curW, height = curH)
                .graphicsLayer {
                    scaleX = effectiveScale
                    scaleY = effectiveScale
                    alpha = coverVisibilityProvider().coerceIn(0f, 1f)
                }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val r = coords.unclippedBoundsInRoot()
                        if (r.width >= 40f && r.height >= 40f) {
                            onHeroCoverBoundsInRoot?.invoke(r)
                        }
                    }
                }
                .drawBehind {
                    // Warm cover-tinted ambient glow behind playing hero cover (zero FBO)
                    val glowAlpha = (1f - t) * (0.16f + 0.20f * playShadowWeight)
                    if (glowAlpha > 0.01f) {
                        val r = maxOf(size.width, size.height) * 0.78f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    colors.coverPrimary.copy(alpha = glowAlpha),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.56f),
                                radius = r,
                            ),
                            radius = r,
                            center = Offset(size.width * 0.5f, size.height * 0.56f),
                        )
                    }
                }
                .shadow(
                    elevation = shadowElevationDp,
                    shape = RoundedCornerShape(curCorner),
                    ambientColor = colors.coverPrimary.copy(alpha = 0.52f),
                    spotColor = Color.Black.copy(alpha = 0.68f),
                )
                .clip(RoundedCornerShape(curCorner))
                .background(colors.coverPrimary.copy(alpha = 0.34f))
                .semantics {
                    contentDescription = if (lyricsMode) "返回封面视图" else "展开同步词句"
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onToggleLyricsMode(!lyricsMode) },
                ),
        ) {
            if (coverBitmap != null && book?.format != BookFormat.txt) {
                Image(
                    bitmap = coverBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Refined frameless editorial gradient cover for TXT / coverless books
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    colors.coverPrimary.copy(alpha = 0.90f),
                                    lerpColor(colors.coverSecondary, Color(0xFF141622), 0.60f),
                                ),
                            ),
                        )
                        .padding(if (t > 0.5f) 6.dp else 20.dp),
                ) {
                    if (t > 0.5f) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = bookTitle,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (authorText != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = authorText,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
internal fun ColumnScope.AudiobookPlayerContentBody(
    book: BookEntry?,
    coverBitmap: ImageBitmap?,
    state: AudiobookPlaybackState,
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    lyricsMode: Boolean,
    activeTray: AudiobookPlayerTray,
    swipeDownDismissModifier: Modifier,
    onMinimize: () -> Unit,
    onStopAndClose: () -> Unit,
    onLyricsModeChange: (Boolean) -> Unit,
    onActiveTrayChange: (AudiobookPlayerTray) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipSentence: (Int) -> Unit,
    onSkipChapter: (Int) -> Unit,
    onSeekSentence: (Int) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetSleepTimer: (Int?, Boolean) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSetFollowHighlight: (Boolean) -> Unit,
    controlsAlphaProvider: () -> Float = { 1f },
    controlsOffsetYPxProvider: () -> Float = { 0f },
    coverVisibilityProvider: () -> Float = { 1f },
    onHeroCoverBoundsInRoot: ((Rect) -> Unit)? = null,
) {
    val view = LocalView.current

    // Top minimal grabber + frameless status row
    AudiobookFramelessTopChrome(
        state = state,
        colors = colors,
        onMinimize = onMinimize,
        onStopAndClose = onStopAndClose,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = controlsAlphaProvider().coerceIn(0f, 1f)
                translationY = controlsOffsetYPxProvider()
            }
            .then(swipeDownDismissModifier),
    )

    Spacer(modifier = Modifier.height(10.dp))

    // Center stage: Shared-element Cover <-> Immersive Scrollable Lyrics morph
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .then(if (!lyricsMode) swipeDownDismissModifier else Modifier),
    ) {
        AudiobookSharedCoverLyricsStage(
            book = book,
            coverBitmap = coverBitmap,
            state = state,
            colors = colors,
            lyricsMode = lyricsMode,
            onToggleLyricsMode = { target ->
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onLyricsModeChange(target)
                if (target) onActiveTrayChange(AudiobookPlayerTray.None)
            },
            onSelectSentence = { idx ->
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onSeekSentence(idx)
            },
            controlsAlphaProvider = controlsAlphaProvider,
            controlsOffsetYPxProvider = controlsOffsetYPxProvider,
            coverVisibilityProvider = coverVisibilityProvider,
            onHeroCoverBoundsInRoot = onHeroCoverBoundsInRoot,
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Tray popovers + elastic progress scrubber + frameless transport + 4 square bottom buttons
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = controlsAlphaProvider().coerceIn(0f, 1f)
                translationY = controlsOffsetYPxProvider()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AudiobookControlsAndTraysSection(
            state = state,
            palette = palette,
            colors = colors,
            backdrop = backdrop,
            lyricsMode = lyricsMode,
            activeTray = activeTray,
            onActiveTrayChange = onActiveTrayChange,
            onToggleLyricsMode = {
                val next = !lyricsMode
                onLyricsModeChange(next)
                if (next) onActiveTrayChange(AudiobookPlayerTray.None)
            },
            onTogglePlayPause = onTogglePlayPause,
            onSkipSentence = onSkipSentence,
            onSkipChapter = onSkipChapter,
            onSeekSentence = onSeekSentence,
            onSetSpeechRate = onSetSpeechRate,
            onSetSleepTimer = onSetSleepTimer,
            onSelectVoice = onSelectVoice,
            onSetFollowHighlight = onSetFollowHighlight,
        )
    }
}
