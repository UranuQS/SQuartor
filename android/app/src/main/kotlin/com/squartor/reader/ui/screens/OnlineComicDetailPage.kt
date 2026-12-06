package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.HERO_GEOMETRY_SIZE
import com.squartor.reader.HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER
import com.squartor.reader.HeroBackdropPrebakedShadowLayer
import com.squartor.reader.HeroDynamicCoverRectShape
import com.squartor.reader.HeroFrameGeometry
import com.squartor.reader.HeroGeo
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.computeHeroCardSize
import com.squartor.reader.computeHeroCoverBoxFrameState
import com.squartor.reader.computeNonSeamlessHeroCoverAlpha
import com.squartor.reader.computeNonSeamlessLoadingAwareCoverAlpha
import com.squartor.reader.computeNonSeamlessReaderContentAlpha
import com.squartor.reader.heroFlightLerpFloat
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.resolveHeroShadowVisibility
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.toPreUploadedHardwareOrSelf
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toSoftwareReadableOrSelf
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootModalHost
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SAFE_COMIC_ID_REGEX = Regex("[^a-zA-Z0-9._-]")

internal data class ActiveOnlineComicLaunch(
    val summary: VeneraComicSummary,
    val originRect: Rect,
    val initialCoverBitmap: Bitmap?,
    val skipOpenHeroAnimation: Boolean = false,
    val originContainerRect: Rect? = null,
    val launchedOverReader: Boolean = false,
    /** Library card id whose resting cover must stay hidden for the whole open/close flight. */
    val sourceBookId: String? = null,
    /** Unique monotonic launch id so re-tapping the same comic mid-close interrupts and reopens cleanly. */
    val launchId: Long = System.nanoTime(),
    /** Reclaimed mid-air progress when re-tapping a comic currently flying in the retiring pool. */
    val initialProgress: Float = 0f,
    /** Reclaimed mid-air velocity when re-tapping a comic currently flying in the retiring pool. */
    val initialVelocity: Float = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
)

/**
 * Snapshot of the currently active/closing Online Comic Detail Hero card, handed off to
 * [HomeSearchFlipHost.spawnRetiringDetailFlight] when the user taps a different comic mid-close
 * so the old comic continues landing smoothly in parallel while the new comic launches immediately.
 */
internal data class LiveOnlineComicDetailFlightSnapshot(
    val summaryKey: String,
    val sourceBookId: String?,
    val originRect: Rect,
    val startCornerPx: Float,
    val coverBitmap: Bitmap?,
    val canvasBgColor: Color,
    val auraPrimary: Color,
    val isDark: Boolean,
    val progress: Float,
    val velocity: Float,
    val coverAlpha: Float,
)

/**
 * Parallel retiring Online Comic Detail Hero flight (1:1 mirror of [com.squartor.reader.RetiringHeroFlight]).
 * Runs its own spring coroutine back to [originRect] completely decoupled from the active Detail host.
 */
internal class RetiringOnlineComicDetailFlight(
    val flightId: Long,
    val summaryKey: String,
    val sourceBookId: String?,
    val originRect: Rect,
    val startCornerPx: Float,
    val coverBitmap: Bitmap?,
    val canvasBgColor: Color,
    val auraPrimary: Color,
    val isDark: Boolean,
    val progress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    val coverAlpha: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    var animJob: kotlinx.coroutines.Job? = null,
)

/**
 * Zero-allocation, touch-transparent parallel retiring flight overlay for Online Comic Details
 * (1:1 mirror of [com.squartor.reader.RetiringHeroFlightOverlayLayer]).
 */
@Composable
internal fun RetiringOnlineComicDetailOverlayLayer(
    retiringFlights: List<RetiringOnlineComicDetailFlight>,
    liveRectResolver: ((String) -> Rect?)? = null,
) {
    if (retiringFlights.isEmpty()) return
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val screenW = windowInfo.containerSize.width.toFloat().takeIf { it > 0f }
        ?: with(density) { 390.dp.toPx() }
    val screenH = windowInfo.containerSize.height.toFloat().takeIf { it > 0f }
        ?: with(density) { 844.dp.toPx() }
    val deviceCornerPx = with(density) { 34.dp.toPx() }
    val maxElevationPx = with(density) { 18.dp.toPx() }

    for (flight in retiringFlights) {
        androidx.compose.runtime.key(flight.flightId) {
            val coverImage = remember(flight.flightId, flight.coverBitmap) {
                flight.coverBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
            }
            val clipPath = remember(flight.flightId) { androidx.compose.ui.graphics.Path() }
            val shadowTint = if (flight.isDark) Color(0x8A000000) else Color(0x360C111E)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val t = flight.progress.value.coerceIn(0f, 1f)
                        if (t <= 0.002f) return@drawBehind
                        val start = liveRectResolver?.invoke(flight.summaryKey)
                            ?.takeIf { it.width >= 8f && it.height >= 8f }
                            ?: flight.originRect
                        val bounds = computeHeroCardSize(
                            startW = start.width,
                            startH = start.height,
                            screenW = screenW,
                            screenH = screenH,
                            tx = t,
                            ty = t,
                        )
                        val startCx = start.left + start.width * 0.5f
                        val startCy = start.top + start.height * 0.5f
                        val curCx = heroFlightLerpFloat(startCx, screenW * 0.5f, t)
                        val curCy = heroFlightLerpFloat(startCy, screenH * 0.5f, t)
                        val left = curCx - bounds.width * 0.5f
                        val top = curCy - bounds.height * 0.5f
                        val cornerPx = heroFlightLerpFloat(flight.startCornerPx, deviceCornerPx, t)
                            .coerceIn(0f, minOf(bounds.width, bounds.height) * 0.5f)

                        // 1. Prebaked 9-patch outer drop shadow
                        val elevPx = maxElevationPx * heroFlightSmoothstep01(t / 0.35f) *
                            (1f - heroFlightSmoothstep01((t - 0.85f) / 0.15f))
                        val shadowAlpha = resolveHeroShadowVisibility(elevPx)
                        if (shadowAlpha > 0.004f) {
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = left,
                                top = top,
                                width = bounds.width,
                                height = bounds.height,
                                spreadPx = elevPx * HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER,
                                tint = shadowTint,
                                alpha = shadowAlpha,
                                cornerRadiusPx = cornerPx,
                            )
                        }

                        // 2. Hardware rounded-rect clipped card: canvas backing + center-cropped cover
                        clipPath.rewind()
                        clipPath.addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = left,
                                top = top,
                                right = left + bounds.width,
                                bottom = top + bounds.height,
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                            ),
                        )
                        clipPath(clipPath) {
                            drawRect(
                                color = flight.canvasBgColor,
                                topLeft = Offset(left, top),
                                size = Size(bounds.width, bounds.height),
                            )
                            val coverVis = flight.coverAlpha.value.coerceIn(0f, 1f)
                            if (coverImage != null && coverVis > 0.004f) {
                                val srcW = coverImage.width.coerceAtLeast(1)
                                val srcH = coverImage.height.coerceAtLeast(1)
                                val srcAspect = srcW.toFloat() / srcH.toFloat()
                                val dstAspect = bounds.width / bounds.height.coerceAtLeast(1f)
                                val cropW: Int
                                val cropH: Int
                                val cropX: Int
                                val cropY: Int
                                if (srcAspect > dstAspect) {
                                    cropH = srcH
                                    cropW = (srcH * dstAspect).roundToInt().coerceIn(1, srcW)
                                    cropX = ((srcW - cropW) / 2).coerceAtLeast(0)
                                    cropY = 0
                                } else {
                                    cropW = srcW
                                    cropH = (srcW / dstAspect).roundToInt().coerceIn(1, srcH)
                                    cropX = 0
                                    cropY = ((srcH - cropH) / 2).coerceAtLeast(0)
                                }
                                drawImage(
                                    image = coverImage,
                                    srcOffset = IntOffset(cropX, cropY),
                                    srcSize = IntSize(cropW, cropH),
                                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                    dstSize = IntSize(
                                        bounds.width.roundToInt().coerceAtLeast(1),
                                        bounds.height.roundToInt().coerceAtLeast(1),
                                    ),
                                    alpha = coverVis,
                                )
                            }
                        }
                    },
            )
        }
    }
}

private const val CHAPTER_RANGE_SIZE = 50

/**
 * Progress-bound crossfade curves for Online Comic Detail Hero transitions (100% locked to the
 * critical-damped HeroMotionSpec spring — zero desynced wall-clock timers, zero giant cover swap).
 * - Open (`0 -> 1`): cover dissolves early (`0.02 -> 0.40`) while Detail emerges smoothly (`0.04 -> 0.50`).
 * - Close (`1 -> 0`): Detail dissolves smoothly (`0.80 -> 0.18`) while cover materializes (`0.58 -> 0.10`)
 *   only after the card has already shrunk down toward slot proportions.
 */
private fun computeOnlineComicDetailAlpha(
    p: Float,
    closing: Boolean,
    closeEntryReveal: Float,
): Float {
    val c = p.coerceIn(0f, 1f)
    return if (!closing) {
        heroFlightSmoothstep01(((c - 0.04f) / 0.46f).coerceIn(0f, 1f))
    } else {
        heroFlightSmoothstep01(((c - 0.18f) / 0.62f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
    }
}

private fun computeOnlineComicCoverOverlayAlpha(
    p: Float,
    closing: Boolean,
): Float {
    val c = p.coerceIn(0f, 1f)
    return if (!closing) {
        1f - heroFlightSmoothstep01(((c - 0.02f) / 0.38f).coerceIn(0f, 1f))
    } else {
        1f - heroFlightSmoothstep01(((c - 0.10f) / 0.48f).coerceIn(0f, 1f))
    }
}

/**
 * Tiny pre-blurred header backdrop cache (72px max dim + 2-pass box blur, <1.5ms once on Default):
 * eliminates the 13.5ms/frame live 30dp GPU RenderEffect blur cost during 144Hz Hero scaling while
 * producing an identical, seam-free frosted cover header aura.
 */
private object OnlineComicDetailsMemoryCache {
    private val cache = android.util.LruCache<String, VeneraComicDetails>(16)

    fun get(key: String): VeneraComicDetails? = synchronized(cache) { cache.get(key) }

    fun put(key: String, details: VeneraComicDetails) {
        synchronized(cache) { cache.put(key, details) }
    }
}

internal object OnlineComicBlurredHeaderCache {
    private val cache = android.util.LruCache<String, Bitmap>(16)

    fun get(key: String): Bitmap? = synchronized(cache) {
        cache.get(key)?.takeIf { !it.isRecycled }
    }

    fun getOrCreate(key: String, source: Bitmap): Bitmap? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        get(key)?.let { return it }
        val (readable, recycleReadable) = source.toSoftwareReadableOrSelf()
        if (readable.isRecycled || readable.width <= 0 || readable.height <= 0) return null
        val maxDim = 72
        val scale = maxDim.toFloat() / maxOf(readable.width, readable.height).coerceAtLeast(1)
        val w = (readable.width * scale).roundToInt().coerceIn(24, maxDim)
        val h = (readable.height * scale).roundToInt().coerceIn(24, maxDim)
        val mutable = try {
            val scaled = runCatching { Bitmap.createScaledBitmap(readable, w, h, true) }.getOrNull() ?: return null
            if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
                if (scaled === readable && recycleReadable) {
                    scaled.copy(Bitmap.Config.ARGB_8888, true) ?: return null
                } else {
                    scaled
                }
            } else {
                val copy = scaled.copy(Bitmap.Config.ARGB_8888, true)
                if (scaled !== readable && scaled !== copy && !scaled.isRecycled) scaled.recycle()
                copy ?: return null
            }
        } finally {
            if (recycleReadable && !readable.isRecycled) {
                readable.recycle()
            }
        }
        val pixels = IntArray(w * h)
        mutable.getPixels(pixels, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        // 2-pass separable box blur (radius=5 on 72px ≈ 30dp on 1080px, clamped edges = zero seam)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, w, h, 5)
            boxBlurVertical(temp, pixels, w, h, 5)
        }
        mutable.setPixels(pixels, 0, w, 0, 0, w, h)
        synchronized(cache) { cache.put(key, mutable) }
        return mutable
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val p = src[row + i.coerceIn(0, w - 1)]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outP = src[row + (x - radius).coerceIn(0, w - 1)]
                val inP = src[row + (x + radius + 1).coerceIn(0, w - 1)]
                rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outP = src[(y - radius).coerceIn(0, h - 1) * w + x]
                val inP = src[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }
}

internal fun BookEntry.toOnlineComicSummary(): VeneraComicSummary? {
    val meta = remoteComicMeta ?: return null
    return VeneraComicSummary(
        sourceKey = meta.sourceKey,
        sourceName = meta.sourceName,
        id = meta.comicId,
        title = title,
        subtitle = author,
        cover = meta.coverUrl,
        tags = meta.tags,
        description = meta.description,
    )
}

/**
 * Scheme A (v3) — Centered Editorial Apple iOS 26 Liquid Glass Online Comic Detail Page lifted into
 * [LocalRootModalHost] (`zIndex = 84f`), featuring:
 * - Full-bleed blurred actual comic cover backdrop feathering organically into open canvas;
 * - Real Vitro Liquid Glass top orbs (`[ ← ]` back & `[ 💬 ]` comments) refracting the blurred cover art;
 * - Exact [HeroMotionSpec] critical-damped spring curve (`0.96f`, `230f/280f`, `v0 = 0.6/-0.8`);
 * - Bookmark button opening an Apple iOS 26 multi-select `加入书架` bottom sheet;
 * - Open-canvas zero-box-in-box chapters wall with feathered horizontal tags & underline range selector.
 */
private class OnlineComicDetailOverlayBridge {
    val launchState = mutableStateOf<ActiveOnlineComicLaunch?>(null)
    val isReaderOpenState = mutableStateOf(false)
    val paletteState = mutableStateOf<AppPalette?>(null)
    val libraryBooksState = mutableStateOf<List<BookEntry>>(emptyList())
    val availableShelvesState = mutableStateOf<List<String>>(emptyList())
    var flipHost: HomeSearchFlipHost? = null
    var repo: VeneraSourceRepository? = null
    var cachedLaunchKey: String? = null
    var cachedDetails: VeneraComicDetails? = null
    var cachedCover: Bitmap? = null
    var cachedReverseChapters: Boolean = false
    var cachedSelectedGroupIndex: Int = 0
    var cachedSelectedRangeIndex: Int = 0
    var onHeroSlotStateChanged: (String?, Float) -> Unit = { _, _ -> }
    var onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit = { _, _, _ -> }
    var onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry? = { _, _, _ -> null }
    var onCreateShelf: (String) -> Unit = {}
    var onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)? = null
    var onDismissFinished: () -> Unit = {}
}

@Composable
internal fun OnlineComicDetailFullScreenHost(
    launch: ActiveOnlineComicLaunch?,
    isReaderOpen: Boolean = false,
    flipHost: HomeSearchFlipHost? = null,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    onHeroSlotStateChanged: (String?, Float) -> Unit,
    onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
    onCreateShelf: (String) -> Unit,
    onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)? = null,
    renderInline: Boolean = false,
    onDismissFinished: () -> Unit,
) {
    val fallbackModalHost = LocalRootModalHost.current
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val glassDarkTheme = !palette.isLight
    val token = remember { Any() }

    val launchKey = launch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
    val bridge = remember { OnlineComicDetailOverlayBridge() }
    if (bridge.cachedLaunchKey != launchKey) {
        bridge.cachedLaunchKey = launchKey
        bridge.cachedDetails = launchKey?.let { OnlineComicDetailsMemoryCache.get(it) }
        bridge.cachedCover = launch?.initialCoverBitmap
        bridge.cachedReverseChapters = false
        bridge.cachedSelectedGroupIndex = 0
        bridge.cachedSelectedRangeIndex = 0
    } else if (bridge.cachedCover == null && launch?.initialCoverBitmap != null) {
        bridge.cachedCover = launch.initialCoverBitmap
    }
    bridge.flipHost = flipHost
    bridge.repo = repo
    bridge.onHeroSlotStateChanged = onHeroSlotStateChanged
    bridge.onOpenChapterInReader = onOpenChapterInReader
    bridge.onSaveShelves = onSaveShelves
    bridge.onCreateShelf = onCreateShelf
    bridge.onSearchByTag = onSearchByTag
    bridge.onDismissFinished = onDismissFinished
    if (bridge.launchState.value != launch) bridge.launchState.value = launch
    if (bridge.isReaderOpenState.value != isReaderOpen) bridge.isReaderOpenState.value = isReaderOpen
    if (bridge.paletteState.value != palette) bridge.paletteState.value = palette
    if (bridge.libraryBooksState.value !== libraryBooks) bridge.libraryBooksState.value = libraryBooks
    if (bridge.availableShelvesState.value !== availableShelves) bridge.availableShelvesState.value = availableShelves

    // Single stable composable lambda: prevents ReadingNowOnlineComicSearchFace recompositions
    // (e.g. heroSlotGlowAlphaState / explore paging) from rewriting detailPageOverlayContentState
    // and triggering redundant full-Detail recompositions during open/close flights.
    val stableOverlayContent: @Composable () -> Unit = remember(bridge) {
        {
            val activeLaunch = bridge.launchState.value
            val activePalette = bridge.paletteState.value
            val activeRepo = bridge.repo
            if (activeLaunch != null && activePalette != null && activeRepo != null) {
                val activeKey = "${activeLaunch.summary.sourceKey}::${activeLaunch.summary.id}"
                OnlineComicDetailFullScreenContent(
                    launch = activeLaunch,
                    isReaderOpen = bridge.isReaderOpenState.value,
                    flipHost = bridge.flipHost,
                    initialDetails = bridge.cachedDetails,
                    initialCover = bridge.cachedCover,
                    initialReverseChapters = bridge.cachedReverseChapters,
                    initialSelectedGroupIndex = bridge.cachedSelectedGroupIndex,
                    initialSelectedRangeIndex = bridge.cachedSelectedRangeIndex,
                    onDetailsUpdated = {
                        bridge.cachedDetails = it
                        OnlineComicDetailsMemoryCache.put(activeKey, it)
                    },
                    onCoverUpdated = { bridge.cachedCover = it },
                    onReverseChaptersUpdated = { bridge.cachedReverseChapters = it },
                    onSelectedGroupIndexUpdated = { bridge.cachedSelectedGroupIndex = it },
                    onSelectedRangeIndexUpdated = { bridge.cachedSelectedRangeIndex = it },
                    repo = activeRepo,
                    palette = activePalette,
                    libraryBooks = bridge.libraryBooksState.value,
                    availableShelves = bridge.availableShelvesState.value,
                    onHeroSlotStateChanged = { k, g -> bridge.onHeroSlotStateChanged(k, g) },
                    onOpenChapterInReader = { d, idx, rect -> bridge.onOpenChapterInReader(d, idx, rect) },
                    onSaveShelves = { d, inc, custom -> bridge.onSaveShelves(d, inc, custom) },
                    onCreateShelf = { name -> bridge.onCreateShelf(name) },
                    onSearchByTag = { src, ns, tag -> bridge.onSearchByTag?.invoke(src, ns, tag) },
                    onDismissFinished = { bridge.onDismissFinished() },
                )
            }
        }
    }

    // Inline mount (used by MainOnlineComicDetailSlot when jumping directly from Reader Book Info at z=65f)
    if (renderInline) {
        if (launch != null) {
            stableOverlayContent()
        }
        return
    }

    // Preferred mount: `flipHost.detailPageOverlayContentState` -> `MainOnlineComicDetailSlot` (z=65f, BELOW MainReaderHeroOverlayHost!)
    // so Detail Page stays LIVE underneath Reader & Hero cover flies directly out of / back into Detail's centered cover!
    if (flipHost != null) {
        SideEffect {
            val target = if (launch != null) stableOverlayContent else null
            if (flipHost.detailPageOverlayContentState.value !== target) {
                flipHost.detailPageOverlayContentState.value = target
            }
        }
        DisposableEffect(flipHost) {
            onDispose {
                onHeroSlotStateChanged(null, 1f)
                flipHost.detailPageOverlayContentState.value = null
            }
        }
    } else if (fallbackModalHost != null) {
        SideEffect {
            if (launch != null && !isReaderOpen) {
                fallbackModalHost.upsert(
                    token = token,
                    zIndex = 84f,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                    content = stableOverlayContent,
                )
            } else {
                fallbackModalHost.remove(token)
            }
        }
        DisposableEffect(fallbackModalHost, token) {
            onDispose {
                onHeroSlotStateChanged(null, 1f)
                fallbackModalHost.remove(token)
            }
        }
    } else if (launch != null) {
        stableOverlayContent()
    }
}

private data class ComicChapterGroup(
    val id: String,
    val label: String,
    val chapters: List<VeneraComicChapter>,
)

private val VOLUME_CHAPTER_PATTERN = Regex(
    """(第?\s*\d+\s*卷|卷\s*\d+|vol\.?\s*\d+|volume\s*\d+|单行本|單行本|全一册|全一冊|番外卷)""",
    RegexOption.IGNORE_CASE,
)

/**
 * Scheme 2A: Automatically detects mixed Volume (`卷01~卷35`) + Episode (`33 / 150 / 182~189`) chapters
 * and splits them cleanly into `单行本` & `连载话` tabs. If a comic only contains one type, returns a single group.
 */
private fun partitionComicChapters(chapters: List<VeneraComicChapter>): List<ComicChapterGroup> {
    if (chapters.isEmpty()) return emptyList()
    val volumes = mutableListOf<VeneraComicChapter>()
    val episodes = mutableListOf<VeneraComicChapter>()
    for (ch in chapters) {
        if (VOLUME_CHAPTER_PATTERN.containsMatchIn(ch.title.trim())) {
            volumes.add(ch)
        } else {
            episodes.add(ch)
        }
    }
    if (volumes.isNotEmpty() && episodes.isNotEmpty()) {
        return listOf(
            ComicChapterGroup(id = "volumes", label = "单行本 · ${volumes.size}", chapters = volumes),
            ComicChapterGroup(id = "episodes", label = "连载话 · ${episodes.size}", chapters = episodes),
        )
    }
    return listOf(ComicChapterGroup(id = "all", label = "全部", chapters = chapters))
}

private fun compactChapterRangeEndpoint(title: String, fallbackIndex: Int): String {
    val clean = title.trim()
        .replace(Regex("""^(第\s*)"""), "")
        .replace(Regex("""\s*(话|話|章|回)$"""), "")
        .trim()
    if (clean.isEmpty()) return "${fallbackIndex + 1}"
    val firstToken = clean.split(Regex("""[\s:：\-—/]+""")).firstOrNull { it.isNotBlank() } ?: clean
    return if (firstToken.length <= 6) firstToken else firstToken.take(5) + "…"
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun OnlineComicDetailFullScreenContent(
    launch: ActiveOnlineComicLaunch,
    isReaderOpen: Boolean,
    flipHost: HomeSearchFlipHost?,
    initialDetails: VeneraComicDetails?,
    initialCover: Bitmap?,
    initialReverseChapters: Boolean,
    initialSelectedGroupIndex: Int,
    initialSelectedRangeIndex: Int,
    onDetailsUpdated: (VeneraComicDetails) -> Unit,
    onCoverUpdated: (Bitmap) -> Unit,
    onReverseChaptersUpdated: (Boolean) -> Unit,
    onSelectedGroupIndexUpdated: (Int) -> Unit,
    onSelectedRangeIndexUpdated: (Int) -> Unit,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    onHeroSlotStateChanged: (String?, Float) -> Unit,
    onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
    onCreateShelf: (String) -> Unit,
    onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)?,
    onDismissFinished: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val detailBackdrop = rememberGlassBackdrop()
    val isDark = !palette.isLight
    val summary = launch.summary
    val summaryKey = "${summary.sourceKey}::${summary.id}"

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val windowWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
        .takeIf { it > 0f } ?: with(density) { 390.dp.toPx() }
    val windowHeightPx = LocalWindowInfo.current.containerSize.height.toFloat()
        .takeIf { it > 0f } ?: with(density) { 844.dp.toPx() }

    val heroCoverWidthDp = 138.dp
    val heroCoverHeightDp = heroCoverWidthDp / 0.71f
    val predictedTargetRect = remember(topInset, density, windowWidthPx) {
        with(density) {
            val w = heroCoverWidthDp.toPx()
            val h = heroCoverHeightDp.toPx()
            val left = (windowWidthPx - w) * 0.5f
            val top = (topInset + 10.dp + 44.dp + 12.dp).toPx()
            Rect(left, top, left + w, top + h)
        }
    }
    val measuredTargetRectRef = remember(summaryKey) { arrayOf<Rect?>(null) }
    val heroProgress = remember(summaryKey) {
        Animatable(if (launch.skipOpenHeroAnimation) 1f else launch.initialProgress.coerceIn(0f, 1f))
    }
    val detailRevealAnim = remember(summaryKey) { Animatable(if (launch.skipOpenHeroAnimation) 1f else 0f) }
    val offscreenCloseAlpha = remember(summaryKey) { Animatable(1f) }
    val lazyListState = rememberLazyListState()
    var closeEntryReveal by remember(summaryKey) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var isClosing by remember(summaryKey) { mutableStateOf(false) }
    var suppressCloseHeroFlight by remember(summaryKey) { mutableStateOf(false) }
    // Mount lightweight skeleton UI immediately on Frame 0 (zero mid-flight 24ms composition stall!).
    var mountDetailContent by remember(summaryKey) { mutableStateOf(true) }
    var closeAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val latestLaunchId = rememberUpdatedState(launch.launchId)
    val detailTransitionFreezeLayer = rememberGraphicsLayer()
    val closeFreezeReadyState = remember(summaryKey) { mutableStateOf(false) }
    val warmFreezeRequestTick = remember(summaryKey) { mutableIntStateOf(0) }
    val detailTransitionFreezeState = remember(summaryKey) {
        object {
            var recorded = false
            var warmBaked = false
            var size = IntSize.Zero
            var recSize = IntSize.Zero
            var signature: Int = 0
            var lastHandledWarmTick: Int = 0
            var frozenBitmap: ImageBitmap? = null
            val bitmapBakeTick = mutableIntStateOf(0)
            var currentSignatureProvider: (() -> Int)? = null
            var hasOriginContainer: Boolean = false
            var liveFeedRectSeen: Boolean = false

            fun release() {
                if (recorded || frozenBitmap != null) {
                    recorded = false
                    warmBaked = false
                    size = IntSize.Zero
                    recSize = IntSize.Zero
                    signature = 0
                    frozenBitmap = null
                    detailTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
                closeFreezeReadyState.value = false
            }
        }
    }
    DisposableEffect(detailTransitionFreezeLayer, summaryKey) {
        onDispose { detailTransitionFreezeState.release() }
    }
    // Keep the Detail Compose tree & freeze FBO alive until the close spring reaches 0f
    // (onDismissFinished). Disposing 61 chapter pills or releasing the Offscreen FBO at tAvg=0.46
    // caused a visible mid-animation hitch on 144Hz displays.
    // Keep Vitro backdrop constant across open/close (NEVER flip on heroProgress>=0.98 or isClosing)
    // so the top-left Liquid Glass back orb has ZERO 1-frame flash on landing or close start!
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave

    // Modal bottom sheet + inline lower dual-tab (`章节目录` | `吐槽`) & tag copy toast state
    var showShelfSheet by remember(summaryKey) { mutableStateOf(false) }
    var activeLowerTab by remember(summaryKey) { mutableIntStateOf(0) } // 0 = 章节目录, 1 = 吐槽
    var copiedTagToast by remember(summaryKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(copiedTagToast) {
        if (copiedTagToast != null) {
            delay(1600)
            copiedTagToast = null
        }
    }

    // Inline Comments state (lazily loaded when user switches to `吐槽` tab)
    val allRepoSources by repo.sources.collectAsState()
    val sourceSupportsComments = remember(allRepoSources, summary.sourceKey) {
        allRepoSources.firstOrNull { it.key == summary.sourceKey }?.hasComments ?: true
    }
    var commentsSupported by remember(summaryKey) { mutableStateOf(true) }
    var commentsLoading by remember(summaryKey) { mutableStateOf(false) }
    var commentsLoadingMore by remember(summaryKey) { mutableStateOf(false) }
    var commentsError by remember(summaryKey) { mutableStateOf<String?>(null) }
    var commentsList by remember(summaryKey) { mutableStateOf<List<VeneraComicComment>>(emptyList()) }
    var commentsPage by remember(summaryKey) { mutableIntStateOf(1) }
    var commentsMaxPage by remember(summaryKey) { mutableIntStateOf(1) }
    var commentsLoadedOnce by remember(summaryKey) { mutableStateOf(false) }
    var detailSubId by remember(summaryKey) { mutableStateOf(initialDetails?.subId) }
    var detailSettledForComments by remember(summaryKey) { mutableStateOf(initialDetails != null) }

    fun fetchCommentsPage(targetPage: Int, append: Boolean) {
        if (append) commentsLoadingMore = true else commentsLoading = true
        commentsError = null
        val activeSubId = detailSubId
        scope.launch {
            val res = repo.loadComicComments(
                sourceKey = summary.sourceKey,
                comicId = summary.id,
                subId = activeSubId,
                page = targetPage,
            )
            commentsSupported = res.supported
            commentsError = res.error
            if (res.error == null) {
                commentsList = if (append) {
                    val existing = commentsList.map { it.id }.toHashSet()
                    commentsList + res.comments.filter { it.id !in existing }
                } else {
                    res.comments
                }
                commentsPage = targetPage
                commentsMaxPage = res.maxPage ?: targetPage
            }
            commentsLoadedOnce = true
            commentsLoading = false
            commentsLoadingMore = false
        }
    }

    LaunchedEffect(activeLowerTab, summaryKey, detailSettledForComments) {
        if (activeLowerTab == 1 && !commentsLoadedOnce && sourceSupportsComments && detailSettledForComments) {
            fetchCommentsPage(1, append = false)
        }
    }

    // Keep the resting slot hidden stably across Open -> Settled -> Close (1:1 LocalHeroBookSlotAlpha
    // for local books) and release ONCE when fully closed (`closing && prog <= 0.002f`) or disposed.
    // Avoiding mid-flight `heroSlotGlowAlpha` mutations and `null <-> summaryKey` flips keeps
    // `heroUnifiedSharpLayer` (1080x2400 Offscreen FBO) 100% clean with ZERO re-rasterization spikes!
    DisposableEffect(summaryKey, flipHost) {
        onDispose {
            onHeroSlotStateChanged(null, 1f)
            flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
        }
    }
    LaunchedEffect(summaryKey, flipHost) {
        var lastPublishedKey: String? = "__unset__"
        snapshotFlow { Triple(heroProgress.value, isClosing, suppressCloseHeroFlight) }.collect { (prog, closing, cleanFade) ->
            flipHost?.detailHeroBackdropDepthState?.floatValue = if (cleanFade) 0f else prog.coerceIn(0f, 1f)
            val nextKey: String? = if (cleanFade || launch.originRect == Rect.Zero || (closing && prog <= 0.002f)) {
                null
            } else {
                summaryKey
            }
            if (nextKey != lastPublishedKey) {
                lastPublishedKey = nextKey
                onHeroSlotStateChanged(nextKey, if (nextKey == null) 1f else 0f)
            }
        }
    }

    // Exact SQuartor Book-Open HeroMotionSpec critical-damped spring curve with full mid-flight
    // interruption & velocity handoff (1:1 local-book feel): re-tapping a closing comic reverses
    // smoothly from its current progress without snapping or dropping taps.
    LaunchedEffect(launch.launchId) {
        closeAnimJob?.cancel()
        closeAnimJob = null
        isClosing = false
        suppressCloseHeroFlight = false
        offscreenCloseAlpha.snapTo(1f)
        detailTransitionFreezeState.liveFeedRectSeen =
            flipHost?.liveComicCoverRectResolver?.invoke(summaryKey) != null
        flipHost?.detailPageBackEnabledState?.value = true
        if (launch.skipOpenHeroAnimation) {
            mountDetailContent = true
            heroProgress.snapTo(1f)
            detailRevealAnim.snapTo(1f)
            if (launch.originRect == Rect.Zero) {
                onHeroSlotStateChanged(null, 1f)
            }
            return@LaunchedEffect
        }
        if (launch.originRect != Rect.Zero) {
            onHeroSlotStateChanged(summaryKey, 0f)
        }
        if (powerSave || launch.originRect == Rect.Zero) {
            mountDetailContent = true
            heroProgress.snapTo(1f)
            detailRevealAnim.snapTo(1f)
            if (launch.originRect == Rect.Zero) {
                onHeroSlotStateChanged(null, 1f)
            }
        } else {
            // Let Frame 0 finish initial skeleton composition/measure at p=0f before the spring clock
            // starts ticking so Frame 1->2 NEVER stalls and teleports mid-flight.
            val reversingMidAir = heroProgress.value > 0.002f
            if (!reversingMidAir) {
                androidx.compose.runtime.withFrameNanos { }
            }
            detailRevealAnim.snapTo(1f)
            val startVel = maxOf(
                heroProgress.velocity,
                launch.initialVelocity,
                HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
            )
            heroProgress.animateTo(
                targetValue = 1f,
                initialVelocity = startVel,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
        }
    }

    fun triggerClose(skipHeroFlight: Boolean = false) {
        if (isClosing) return
        if (showShelfSheet) {
            showShelfSheet = false
            return
        }
        val closingLaunchId = launch.launchId
        val useCleanFade = skipHeroFlight || launch.originRect == Rect.Zero
        closeEntryReveal = computeOnlineComicDetailAlpha(
            p = heroProgress.value,
            closing = false,
            closeEntryReveal = 1f,
        )
        // Synchronous Frame-0 handoff to Sibling A when idle warm-bake already matches current
        // signature & scroll offset: Sibling B skips Close Frame 0 completely (0ms Vitro / tree draw!).
        val sigNow = detailTransitionFreezeState.currentSignatureProvider?.invoke()
        val warmReadyNow = !useCleanFade &&
            detailTransitionFreezeState.hasOriginContainer &&
            detailTransitionFreezeState.recorded &&
            detailTransitionFreezeState.warmBaked &&
            sigNow != null &&
            detailTransitionFreezeState.signature == sigNow &&
            detailTransitionFreezeState.size.width > 1 &&
            detailTransitionFreezeState.size.height > 1
        if (warmReadyNow) {
            closeFreezeReadyState.value = true
        }
        suppressCloseHeroFlight = useCleanFade
        isClosing = true
        flipHost?.detailPageBackEnabledState?.value = false
        closeAnimJob?.cancel()
        closeAnimJob = scope.launch {
            if (useCleanFade) {
                onHeroSlotStateChanged(null, 1f)
                if (powerSave) {
                    heroProgress.snapTo(0f)
                    detailRevealAnim.snapTo(0f)
                } else {
                    androidx.compose.runtime.withFrameNanos { }
                    heroProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    )
                    detailRevealAnim.snapTo(0f)
                }
            } else {
                onHeroSlotStateChanged(summaryKey, 0f)
                if (powerSave) {
                    heroProgress.snapTo(0f)
                    detailRevealAnim.snapTo(0f)
                } else {
                    // Only wait 1 VSync before starting the close spring when Close Frame 0 still
                    // has to record the freeze layer; warm-baked closes launch immediately on Frame 0!
                    if (!warmReadyNow && heroProgress.value >= 0.995f) {
                        androidx.compose.runtime.withFrameNanos { }
                    }
                    val startVel = minOf(heroProgress.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
                    // Watch underlying feed scrolling during close:
                    // - Cancel ONLY the child springJob (NEVER call heroProgress.snapTo from a
                    //   parallel coroutine, which would throw MutationInterruptedException out of
                    //   closeAnimJob and skip onDismissFinished()!).
                    // - If the card is already in its sub-pixel landing tail (p <= 0.045f) when the
                    //   user starts scrolling, hand off immediately so the real grid cover scrolls
                    //   natively with ZERO floating ghost and ZERO empty hole.
                    // - If the user flings the target card completely off-screen mid-close, fade
                    //   cleanly in 85ms instead of floating over unrelated cards.
                    var handoffEarly = false
                    var handoffOffscreen = false
                    coroutineScope {
                        val springJob = launch {
                            heroProgress.animateTo(
                                targetValue = 0f,
                                initialVelocity = startVel,
                                animationSpec = spring(
                                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                    stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                                ),
                            )
                        }
                        val scrollHandoffWatcher = launch {
                            val host = flipHost ?: return@launch
                            while (springJob.isActive) {
                                androidx.compose.runtime.withFrameNanos { }
                                val pNow = heroProgress.value
                                val scrolling = host.isUnderlyingComicFeedScrolling?.invoke() == true
                                val liveNow = host.liveComicCoverRectResolver?.invoke(summaryKey)
                                if (liveNow != null) {
                                    detailTransitionFreezeState.liveFeedRectSeen = true
                                }
                                if (scrolling && pNow <= 0.045f) {
                                    handoffEarly = true
                                    springJob.cancel()
                                    break
                                }
                                if (detailTransitionFreezeState.liveFeedRectSeen && liveNow == null) {
                                    handoffOffscreen = true
                                    springJob.cancel()
                                    break
                                }
                            }
                        }
                        springJob.join()
                        scrollHandoffWatcher.cancel()
                    }
                    if (handoffOffscreen) {
                        offscreenCloseAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 85, easing = FastOutSlowInEasing),
                        )
                    }
                    if (handoffEarly || handoffOffscreen) {
                        heroProgress.snapTo(0f)
                    }
                    detailRevealAnim.snapTo(0f)
                }
            }
            if (latestLaunchId.value == closingLaunchId) {
                onHeroSlotStateChanged(null, 1f)
                onDismissFinished()
            }
        }
    }

    // Do NOT read `isClosing` in composition (avoids 12.7ms full-tree recomposition on Close Frame 0);
    // `triggerClose()` already guards `if (isClosing) return`.
    BackHandler(enabled = !isReaderOpen && !showShelfSheet) {
        triggerClose()
    }

    // The Detail content is mounted through `detailPageOverlayContentState`, so also publish the
    // close request to the root Detail slot. Its parent BackHandler is the final guard that keeps
    // system edge-back inside the app instead of letting the Activity finish.
    DisposableEffect(summaryKey, flipHost) {
        val requestClose: () -> Unit = { triggerClose() }
        val requestState = flipHost?.detailPageDismissRequestState
        requestState?.value = requestClose
        flipHost?.detailPageBackEnabledState?.value = true
        onDispose {
            if (requestState?.value === requestClose) {
                requestState.value = null
            }
            flipHost?.detailPageBackEnabledState?.value = true
        }
    }

    var details by remember(summaryKey) { mutableStateOf<VeneraComicDetails?>(initialDetails) }
    var loading by remember(summaryKey) { mutableStateOf(initialDetails == null) }
    var errorMsg by remember(summaryKey) { mutableStateOf<String?>(null) }
    var coverBmp by remember(summaryKey) { mutableStateOf<Bitmap?>(initialCover ?: launch.initialCoverBitmap) }
    var reverseChapters by remember(summaryKey) { mutableStateOf(initialReverseChapters) }
    var reverseComments by remember(summaryKey) { mutableStateOf(false) }
    var selectedGroupIndex by remember(summaryKey) { mutableIntStateOf(initialSelectedGroupIndex) }
    var selectedRangeIndex by remember(summaryKey) { mutableIntStateOf(initialSelectedRangeIndex) }
    var synopsisExpanded by remember(summaryKey) { mutableStateOf(false) }
    var actionBusy by remember(summaryKey) { mutableStateOf(false) }
    var pendingAutoStartReading by remember(summaryKey) { mutableStateOf(false) }
    var reloadNonce by remember(summaryKey) { mutableIntStateOf(0) }

    val existingInShelf = remember(libraryBooks, summary.sourceKey, summary.id) {
        libraryBooks.firstOrNull {
            val meta = it.remoteComicMeta
            meta != null && meta.sourceKey == summary.sourceKey && meta.comicId == summary.id
        }
    }
    // Lightweight transient history progress so Detail shows `继续阅读 · 03` even when NOT added to Shelf!
    // Uses in-memory OnlineComicHistoryCache (warmed off-thread at startup) so Open Frame 0 performs
    // zero synchronous SharedPreferences disk I/O.
    var transientChapterIndex by remember(summaryKey, isReaderOpen, existingInShelf?.id) {
        mutableStateOf(com.squartor.reader.ui.state.OnlineComicHistoryCache.peekChapterIndex(summaryKey))
    }
    LaunchedEffect(summaryKey, isReaderOpen, existingInShelf?.id) {
        if (!com.squartor.reader.ui.state.OnlineComicHistoryCache.isWarmed()) {
            val loadedCh = withContext(Dispatchers.IO) {
                com.squartor.reader.ui.state.OnlineComicHistoryCache.warm(context)
                com.squartor.reader.ui.state.OnlineComicHistoryCache.peekChapterIndex(summaryKey)
            }
            if (loadedCh != transientChapterIndex) {
                transientChapterIndex = loadedCh
            }
        }
    }
    val activeTransientChapterIndex = flipHost?.activeTransientOnlineBookState?.value
        ?.takeIf {
            val meta = it.remoteComicMeta
            meta != null && meta.sourceKey == summary.sourceKey && meta.comicId == summary.id
        }
        ?.currentChapterIndex
    val liveTransientChapterIndex = flipHost?.recentTransientBooksState?.value
        ?.firstOrNull {
            val meta = it.remoteComicMeta
            meta != null && meta.sourceKey == summary.sourceKey && meta.comicId == summary.id
        }
        ?.currentChapterIndex
    val effectiveCurrentChapterIndex = existingInShelf?.currentChapterIndex
        ?: activeTransientChapterIndex
        ?: liveTransientChapterIndex
        ?: transientChapterIndex
    var lastLaunchedFromChapterTile by remember(summaryKey) { mutableStateOf(false) }
    val chapterTileBoundsMap = remember(summaryKey) { java.util.HashMap<Int, Rect>() }
    val deterministicHeroBookId = remember(existingInShelf?.id, summary.sourceKey, summary.id) {
        existingInShelf?.id ?: run {
            val safeSrc = summary.sourceKey.replace(SAFE_COMIC_ID_REGEX, "_").take(24)
            val safeComic = summary.id.replace(SAFE_COMIC_ID_REGEX, "_").take(40)
            "webcomic_${safeSrc}_$safeComic"
        }
    }
    val readerHeroSlotAlpha = LocalHeroBookSlotAlpha.current

    LaunchedEffect(coverBmp) {
        val bmp = coverBmp
        if (bmp != null && !bmp.isRecycled) {
            onCoverUpdated(bmp)
        }
    }

    LaunchedEffect(summaryKey, reloadNonce) {
        if (reloadNonce == 0 && details != null) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        errorMsg = null
        // Wait until the open spring settles (>= 0.985f) so network/QuickJS deserialization and
        // full chapter-grid composition never compete with the 120/144Hz open animation.
        if (reloadNonce == 0 && !launch.skipOpenHeroAnimation && !powerSave) {
            snapshotFlow { heroProgress.value >= 0.985f || isClosing }.first { it }
            if (isClosing) return@LaunchedEffect
        }
        if (coverBmp == null && summary.cover.isNotBlank()) {
            val loaded = repo.loadCoverBitmap(summary.sourceKey, summary.cover)
            if (loaded != null) {
                coverBmp = loaded
                onCoverUpdated(loaded)
            }
        }
        runCatching { repo.loadComicDetails(summary.sourceKey, summary.id) }
            .onSuccess { rawDetails ->
                val authorFromTags = rawDetails.tags.entries
                    .firstOrNull { (k, _) ->
                        k.contains("作者") || k.equals("author", ignoreCase = true) || k.equals("authors", ignoreCase = true)
                    }
                    ?.value
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    ?.joinToString(" / ")
                    .orEmpty()
                val resolvedSubtitle = rawDetails.subtitle.trim()
                    .ifBlank { authorFromTags }
                    .ifBlank { summary.subtitle.trim() }
                val d = if (resolvedSubtitle != rawDetails.subtitle) {
                    rawDetails.copy(subtitle = resolvedSubtitle)
                } else {
                    rawDetails
                }
                details = d
                detailSubId = d.subId
                detailSettledForComments = true
                onDetailsUpdated(d)
                if (coverBmp == null && d.cover.isNotBlank()) {
                    val loaded = repo.loadCoverBitmap(d.sourceKey, d.cover)
                    if (loaded != null) {
                        coverBmp = loaded
                        onCoverUpdated(loaded)
                    }
                }
            }
            .onFailure {
                detailSettledForComments = true
                errorMsg = it.message ?: "加载漫画详情失败"
            }
        loading = false
    }

    val collapseThresholdPx = with(density) { 210.dp.toPx() }
    val showCollapsedBarTitle by remember(collapseThresholdPx) {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0 ||
                lazyListState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }

    // No separate flying thumbnail Hero: the source cover fills the expanding rounded card and
    // cross-fades cleanly into the Detail page (1:1 local-book/manga loading feel).
    // When Apple iOS Container Morph is active (`originRect` present), Layer 1 & Layer 2 already
    // scale and cross-fade smoothly as a unified page via `subAlpha` (1:1 SettingsFastPropertyMorphOverlay),
    // so inner sections stay at 1f to avoid double-fading.
    val detailContentRevealAlphaState = remember(summaryKey, launch.originRect) {
        derivedStateOf {
            val p = heroProgress.value.coerceIn(0f, 1f)
            when {
                suppressCloseHeroFlight -> 1f
                launch.originRect != Rect.Zero -> 1f
                !isClosing -> {
                    val t = ((p - 0.08f) / 0.28f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
                else -> {
                    val t = ((p - 0.16f) / 0.48f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
            }
        }
    }
    // Latched open-settle flag: flips false -> true ONCE when Hero lands (>= 0.985f) and NEVER
    // reverts to false during Close, eliminating the Close Frame 1 14-16ms chapter teardown spike!
    var heroOpenSettled by remember(summaryKey, launch.skipOpenHeroAnimation, powerSave) {
        mutableStateOf(launch.skipOpenHeroAnimation || powerSave)
    }
    LaunchedEffect(summaryKey, launch.skipOpenHeroAnimation, powerSave) {
        if (!heroOpenSettled) {
            snapshotFlow { heroProgress.value >= 0.985f }.first { it }
            heroOpenSettled = true
        }
    }
    // Pause full-screen 1080x2400 Vitro detailBackdrop recording during the 280ms Hero open flight
    // (UI_DESIGN_SPEC §8) so scaling & ModulateAlpha never pay for an offscreen Vitro FBO every frame.
    val enableDetailBackdropNow = useRealtimeBackdrop &&
        (heroOpenSettled || launch.originRect == Rect.Zero || launch.skipOpenHeroAnimation)
    val effectiveDetailBackdrop = if (useRealtimeBackdrop) detailBackdrop else null
    val suspendDetailGlass = !enableDetailBackdropNow
    val shelfSeedCoverColor = remember(existingInShelf?.id, existingInShelf?.coverPath) {
        CoverAssetCache.getExtractedCoverColor(existingInShelf)
    }

    val canvasBg = palette.unifiedCanvasBackground
    // Use the same vibrant-cover extraction as the app-wide book-cover theme pipeline, seeded
    // synchronously from CoverAssetCache when already in shelf so Frame 0 needs ZERO mid-flight
    // 4x animateColorAsState recomposition storms. Cache-miss extraction defers until spring settle.
    val coverAccentTokens = rememberOnlineComicAccentTokens(
        bitmap = coverBmp,
        cacheKey = summaryKey,
        palette = palette,
        seedColor = shelfSeedCoverColor,
        deferExtraction = !heroOpenSettled,
    )
    val auraPrimary = coverAccentTokens.primarySolidBg
    val auraSecondary = coverAccentTokens.accentOnGlass
    val accent by animateColorAsState(
        targetValue = coverAccentTokens.accent,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverAccent",
    )
    val accentOnGlass by animateColorAsState(
        targetValue = coverAccentTokens.accentOnGlass,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverAccentOnGlass",
    )
    val ctaInk by animateColorAsState(
        targetValue = coverAccentTokens.ctaInk,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverCtaInk",
    )
    val primarySolidBg by animateColorAsState(
        targetValue = coverAccentTokens.primarySolidBg,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverPrimarySolidBg",
    )
    // Preserve the global theme hue while applying the contrast-safe solid/glass token pair used
    // by active chapter pills and sheets.
    val comicPalette = remember(palette, accent, accentOnGlass, primarySolidBg) {
        palette.copy(
            primary = primarySolidBg,
            primarySoft = accentOnGlass,
        )
    }
    val chipGlassBg = if (isDark) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.72f)
    val rimCol = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.085f)

    val loadedDetails = details
    val inShelf = existingInShelf != null
    val displayTitle = loadedDetails?.title?.ifBlank { summary.title } ?: summary.title
    val displayAuthor = loadedDetails?.subtitle?.ifBlank { loadedDetails.uploader ?: summary.subtitle } ?: summary.subtitle
    val displayUpdateTime = loadedDetails?.updateTime.orEmpty()
    val taggedItems = remember(loadedDetails, summary, displayAuthor) {
        val pairs = buildList {
            val map = loadedDetails?.tags
            if (!map.isNullOrEmpty()) {
                for ((ns, list) in map) {
                    for (t in list) {
                        val clean = t.trim()
                        if (clean.isNotEmpty() && !clean.equals(displayAuthor, ignoreCase = true)) {
                            add(ns to clean)
                        }
                    }
                }
            } else {
                for (t in summary.tags) {
                    val clean = t.trim()
                    if (clean.isNotEmpty() && !clean.equals(displayAuthor, ignoreCase = true)) {
                        add("" to clean)
                    }
                }
            }
        }
        pairs.distinctBy { it.second.lowercase() }
    }
    val resumeChapterTitle = remember(loadedDetails, effectiveCurrentChapterIndex) {
        val curIdx = effectiveCurrentChapterIndex ?: return@remember null
        loadedDetails?.chapters?.firstOrNull { it.index == curIdx }?.title
    }

    fun buildFallbackDetails(): VeneraComicDetails = loadedDetails ?: VeneraComicDetails(
        sourceKey = summary.sourceKey,
        sourceName = summary.sourceName,
        id = summary.id,
        title = summary.title,
        subtitle = summary.subtitle,
        cover = summary.cover,
        description = summary.description,
        tags = if (summary.tags.isNotEmpty()) mapOf("标签" to summary.tags) else emptyMap(),
    )

    val annotationSpecRegistrar = com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar.current
    val heroAnnotationSlotAlpha = com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha.current

    fun startReading(
        chapterIndex: Int,
        chapterTileRect: Rect? = null,
        chapterTileSpec: com.squartor.reader.ui.glass.AnnotationHeroCardSpec? = null,
    ) {
        // A retiring Detail page must never launch Reader from its still-visible chapter wall.
        if (isClosing) return
        val d = loadedDetails ?: run {
            if (!actionBusy) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pendingAutoStartReading = true
            }
            return
        }
        if (actionBusy) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        actionBusy = true
        pendingAutoStartReading = false
        val topVisibleThreshold = with(density) { (topInset + 54.dp).toPx() }
        val fullCoverH = with(density) { heroCoverHeightDp.toPx() }
        val visibleCoverRect = measuredTargetRectRef[0]?.takeIf { r ->
            if (r.width < 8f || r.height < 8f) return@takeIf false
            val visibleTop = maxOf(r.top, topVisibleThreshold)
            val visibleBottom = minOf(r.bottom, windowHeightPx)
            val visibleH = (visibleBottom - visibleTop).coerceAtLeast(0f)
            visibleH >= fullCoverH * 0.45f
        } ?: if (!showCollapsedBarTitle && lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset <= 24) predictedTargetRect else null

        val validChapterTileRect = chapterTileRect?.takeIf { r ->
            r.width >= 16f && r.height >= 16f &&
                r.bottom > topVisibleThreshold && r.top < windowHeightPx - 8f
        }
        val originRect = if (validChapterTileRect != null && chapterTileSpec != null) {
            // Always morph directly from & back to the tapped chapter tile (even when the cover is visible on screen)
            lastLaunchedFromChapterTile = true
            annotationSpecRegistrar?.invoke(chapterTileSpec)
            validChapterTileRect
        } else if (visibleCoverRect != null) {
            // CTA button launch without a specific chapter tile -> fall back to cover Hero flight
            lastLaunchedFromChapterTile = false
            annotationSpecRegistrar?.invoke(null)
            visibleCoverRect
        } else {
            lastLaunchedFromChapterTile = false
            annotationSpecRegistrar?.invoke(null)
            null
        }
        scope.launch {
            runCatching { onOpenChapterInReader(d, chapterIndex, originRect) }
            actionBusy = false
            if (launch.launchedOverReader) {
                triggerClose(skipHeroFlight = true)
            }
        }
    }

    LaunchedEffect(loadedDetails, pendingAutoStartReading) {
        val d = loadedDetails
        if (pendingAutoStartReading && d != null && !actionBusy) {
            pendingAutoStartReading = false
            startReading(effectiveCurrentChapterIndex ?: 0)
        }
    }

    // Background-prefetch target chapter's episode list + Page 1 full-res bitmap AFTER the open
    // Hero spring & idle warm-bake settle, and CANCEL IMMEDIATELY on `isClosing` so QuickJS/HTTP/
    // 1600px BitmapFactory decode NEVER contends with the 144Hz close animation!
    LaunchedEffect(loadedDetails?.id, loadedDetails?.chapters?.size, effectiveCurrentChapterIndex, heroOpenSettled) {
        val d = loadedDetails ?: return@LaunchedEffect
        if (!heroOpenSettled || isClosing) return@LaunchedEffect
        coroutineScope {
            val prefetchJob = launch {
                delay(500L)
                if (isClosing) return@launch
                val targetIdx = (effectiveCurrentChapterIndex ?: 0).coerceIn(0, (d.chapters.size - 1).coerceAtLeast(0))
                val targetEpId = d.chapters.getOrNull(targetIdx)?.id.orEmpty()
                withContext(Dispatchers.IO) {
                    runCatching {
                        com.squartor.reader.comic.WebComicStreamEngine.prefetchChapterFirstPage(
                            sourceKey = d.sourceKey,
                            comicId = d.id,
                            epId = targetEpId,
                            context = context,
                        )
                    }
                }
            }
            val cancelWatcher = launch {
                snapshotFlow { isClosing }.first { it }
                prefetchJob.cancel()
            }
            prefetchJob.join()
            cancelWatcher.cancel()
        }
    }

    val explicitOriginContainer = launch.originContainerRect?.takeIf { it.width >= 32f && it.height >= 32f }
    // Every Hero launch has a deterministic cover rect. Use Apple iOS Container Morph
    // (1:1 SettingsFastPropertyMorphOverlay): hardware rounded-rect clip from originContainer ->
    // full screen with physical R-corner, while the Detail page & top bar scale and translate
    // proportionally inside the morphing card and cross-fade cleanly on open & close.
    val originContainer = explicitOriginContainer
        ?: launch.originRect.takeIf { it.width >= 16f && it.height >= 16f }
    val cardMorphCornerPx = with(density) {
        if (explicitOriginContainer != null) 28.dp.toPx() else 11.dp.toPx()
    }
    val detailView = androidx.compose.ui.platform.LocalView.current
    val fallbackDeviceCornerPx = with(density) { 34.dp.toPx() }
    val minDeviceCornerPx = with(density) { 16.dp.toPx() }
    val maxDeviceCornerPx = with(density) { 54.dp.toPx() }
    val deviceCornerPx = remember(detailView, windowWidthPx, windowHeightPx) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val insets = detailView.rootWindowInsets
            val tl = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f
            val tr = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius?.toFloat() ?: 0f
            val br = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius?.toFloat() ?: 0f
            val measured = maxOf(tl, tr, br)
            if (measured >= 8f) measured.coerceIn(minDeviceCornerPx, maxDeviceCornerPx) else fallbackDeviceCornerPx
        } else {
            fallbackDeviceCornerPx
        }
    }

    // Exact 1:1 local-book MainHeroTransitions geometry, prebaked 9-patch outer shadow,
    // zero-allocation HeroDynamicCoverRectShape, and uniform-aspect cover cross-fade!
    val startRect = originContainer ?: Rect(
        left = windowWidthPx * 0.18f,
        top = windowHeightPx * 0.18f,
        right = windowWidthPx * 0.82f,
        bottom = windowHeightPx * 0.82f,
    )
    val coverAspect = remember(coverBmp, startRect) {
        val bmp = coverBmp?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (bmp != null) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.55f, 0.85f)
        } else {
            (startRect.width / startRect.height.coerceAtLeast(1f)).coerceIn(0.55f, 0.85f)
        }
    }
    val fitW = windowWidthPx.coerceAtLeast(1f)
    val fitH = (fitW / coverAspect).coerceAtLeast(1f)
    val fitWidthDp = with(density) { fitW.roundToInt().coerceAtLeast(1).toDp() }
    val fitHeightDp = with(density) { fitH.roundToInt().coerceAtLeast(1).toDp() }
    val showcaseCornerPx = with(density) { 12.dp.toPx() }
    val frameGeometry = remember(summaryKey, fitW, fitH, startRect, cardMorphCornerPx, deviceCornerPx) {
        HeroFrameGeometry()
    }
    val liveStartRectRef = remember(summaryKey, startRect) { arrayOf(startRect) }
    val resolveLiveStartRect: () -> Rect = {
        val live = flipHost?.liveComicCoverRectResolver?.invoke(summaryKey)
        if (live != null && live.width >= 8f && live.height >= 8f) {
            detailTransitionFreezeState.liveFeedRectSeen = true
            liveStartRectRef[0] = live
            live
        } else {
            liveStartRectRef[0]
        }
    }
    val resolveCoverBoxState: (FloatArray) -> Boolean = { out ->
        val pNow = heroProgress.value.coerceIn(0f, 1f)
        computeHeroCoverBoxFrameState(
            out = out,
            frameGeometry = frameGeometry,
            tx = pNow,
            ty = pNow,
            closing = isClosing,
            isSeamlessActive = false,
            targetRect = null,
            seamlessBlendRaw = 0f,
            retarget = 0f,
            revealT = detailRevealAnim.value.coerceIn(0f, 1f),
            screenW = windowWidthPx,
            screenH = windowHeightPx,
            fitW = fitW,
            fitH = fitH,
            coverAspect = coverAspect,
            deviceCornerPx = deviceCornerPx,
            targetCoverCornerPx = 0f,
            showcaseCornerPx = showcaseCornerPx,
            resolveLiveStartRect = resolveLiveStartRect,
            resolveEffectiveStartCornerPx = { cardMorphCornerPx },
        )
    }
    val latestResolveCoverBoxState = rememberUpdatedState(resolveCoverBoxState)
    val cardShapeScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val heroCardBoundsShape = remember {
        HeroDynamicCoverRectShape { outRect ->
            latestResolveCoverBoxState.value(cardShapeScratch)
            outRect[0] = cardShapeScratch[HeroGeo.CARD_LEFT]
            outRect[1] = cardShapeScratch[HeroGeo.CARD_TOP]
            outRect[2] = cardShapeScratch[HeroGeo.CARD_LEFT] + cardShapeScratch[HeroGeo.CARD_W]
            outRect[3] = cardShapeScratch[HeroGeo.CARD_TOP] + cardShapeScratch[HeroGeo.CARD_H]
            outRect[4] = cardShapeScratch[HeroGeo.CARD_CORNER]
            true
        }
    }
    val coverShapeScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val heroCoverBoundsShape = remember {
        HeroDynamicCoverRectShape { outRect ->
            latestResolveCoverBoxState.value(coverShapeScratch)
            outRect[0] = coverShapeScratch[HeroGeo.COVER_LEFT]
            outRect[1] = coverShapeScratch[HeroGeo.COVER_TOP]
            outRect[2] = coverShapeScratch[HeroGeo.COVER_LEFT] + coverShapeScratch[HeroGeo.COVER_W]
            outRect[3] = coverShapeScratch[HeroGeo.COVER_TOP] + coverShapeScratch[HeroGeo.COVER_H]
            outRect[4] = coverShapeScratch[HeroGeo.COVER_CORNER]
            true
        }
    }
    val slotShadowConfig = remember(isDark, auraPrimary) {
        resolveHeroSlotShadowConfig(
            slotKind = HeroLandingSlotKind.ReadingNowRecent,
            isLight = !isDark,
            readingNowAmbientColor = auraPrimary,
        )
    }
    val layer1Scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val layer2Scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val coverDrawScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }

    // Publish live flight state to flipHost so tapping another comic mid-close hands this card
    // off to the parallel retiring flight pool seamlessly (1:1 MainReaderHeroCoordinator).
    val latestCoverBmp = rememberUpdatedState(coverBmp)
    val latestOriginRect = rememberUpdatedState(originContainer)
    val latestCanvasBg = rememberUpdatedState(canvasBg)
    val latestAuraPrimary = rememberUpdatedState(auraPrimary)
    val latestIsDark = rememberUpdatedState(isDark)
    DisposableEffect(summaryKey, flipHost, launch.sourceBookId) {
        val provider: () -> LiveOnlineComicDetailFlightSnapshot? = {
            val rect = flipHost?.liveComicCoverRectResolver?.invoke(summaryKey)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
                ?: latestOriginRect.value
            if (rect != null && rect.width >= 8f && rect.height >= 8f && !suppressCloseHeroFlight) {
                val pNow = heroProgress.value.coerceIn(0f, 1f)
                LiveOnlineComicDetailFlightSnapshot(
                    summaryKey = summaryKey,
                    sourceBookId = launch.sourceBookId,
                    originRect = rect,
                    startCornerPx = cardMorphCornerPx,
                    coverBitmap = latestCoverBmp.value?.takeIf { !it.isRecycled },
                    canvasBgColor = latestCanvasBg.value,
                    auraPrimary = latestAuraPrimary.value,
                    isDark = latestIsDark.value,
                    progress = pNow,
                    velocity = heroProgress.velocity,
                    coverAlpha = computeOnlineComicCoverOverlayAlpha(p = pNow, closing = true),
                )
            } else {
                null
            }
        }
        flipHost?.activeDetailFlightSnapshotProvider = provider
        onDispose {
            if (flipHost?.activeDetailFlightSnapshotProvider === provider) {
                flipHost.activeDetailFlightSnapshotProvider = null
            }
        }
    }

    // Idle full-size GPU pre-rasterization: 180ms after chapters/scroll settle, record the 1/2-res
    // Offscreen freeze layer and draw it FULL-SIZE at alpha=1f underneath drawContent() (which
    // covers it completely with opaque canvasBg). Unlike 1x1/low-alpha draws, HWUI cannot cull
    // this, so the GPU texture is 100% rasterized while idle -> 0ms record & 0ms flush layers on
    // Close Frame 0, and 0 black-card risk because the subtree stays placed until Frame 1!
    // Do NOT read scrollState.value in composition (prevents 144Hz full-Detail recomposition on
    // every scroll pixel); combine scrollState.value inside drawWithContent & snapshotFlow instead.
    val freezeContentSignature = remember(
        loadedDetails,
        coverBmp,
        inShelf,
        effectiveCurrentChapterIndex,
        reverseChapters,
        selectedGroupIndex,
        selectedRangeIndex,
        synopsisExpanded,
        activeLowerTab,
        commentsList.size,
        isDark,
        copiedTagToast,
    ) {
        var h = System.identityHashCode(loadedDetails)
        h = 31 * h + System.identityHashCode(coverBmp)
        h = 31 * h + (if (inShelf) 1 else 0)
        h = 31 * h + (effectiveCurrentChapterIndex ?: -1)
        h = 31 * h + (if (reverseChapters) 1 else 0)
        h = 31 * h + selectedGroupIndex
        h = 31 * h + selectedRangeIndex
        h = 31 * h + (if (synopsisExpanded) 1 else 0)
        h = 31 * h + activeLowerTab
        h = 31 * h + commentsList.size
        h = 31 * h + (if (isDark) 1 else 0)
        h = 31 * h + (copiedTagToast?.hashCode() ?: 0)
        h
    }
    val latestFreezeSignature = rememberUpdatedState(freezeContentSignature)
    detailTransitionFreezeState.hasOriginContainer = originContainer != null
    detailTransitionFreezeState.currentSignatureProvider = {
        latestFreezeSignature.value * 31 +
            (lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset)
    }
    LaunchedEffect(summaryKey, freezeContentSignature, showShelfSheet, powerSave, originContainer) {
        if (showShelfSheet || powerSave || originContainer == null) {
            return@LaunchedEffect
        }
        snapshotFlow {
            Triple(
                heroProgress.value >= 0.995f && !lazyListState.isScrollInProgress && !isClosing && !suppressCloseHeroFlight,
                lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset,
                freezeContentSignature,
            )
        }.collectLatest { (ready, _, _) ->
            if (!ready) return@collectLatest
            delay(220L)
            if (!isClosing && !suppressCloseHeroFlight && !showShelfSheet && heroProgress.value >= 0.995f && !lazyListState.isScrollInProgress) {
                warmFreezeRequestTick.intValue += 1
            }
        }
    }
    // Strictly idle-only flattening of the already 1/3-res (360x800) warm close-freeze layer into a
    // pre-uploaded GPU HARDWARE ImageBitmap while Detail is resting & stationary (0ms Open impact;
    // 0ms CPU->GPU upload on Close Frame 0; 100% identical pixels without per-frame HWUI flushes).
    LaunchedEffect(detailTransitionFreezeLayer, detailTransitionFreezeState, summaryKey) {
        snapshotFlow { detailTransitionFreezeState.bitmapBakeTick.intValue }.collect { tick ->
            if (tick <= 0) return@collect
            androidx.compose.runtime.withFrameNanos { }
            if (isClosing ||
                lazyListState.isScrollInProgress ||
                !detailTransitionFreezeState.recorded ||
                !detailTransitionFreezeState.warmBaked
            ) {
                return@collect
            }
            val targetSig = detailTransitionFreezeState.signature
            val rawBmp = runCatching { detailTransitionFreezeLayer.toImageBitmap() }.getOrNull()
            val bmp = rawBmp?.toPreUploadedHardwareOrSelf()
            if (bmp != null &&
                detailTransitionFreezeState.recorded &&
                detailTransitionFreezeState.signature == targetSig
            ) {
                detailTransitionFreezeState.frozenBitmap = bmp
                detailTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val oa = offscreenCloseAlpha.value
                if (oa < 0.999f) {
                    alpha = oa.coerceIn(0f, 1f)
                }
            },
    ) {
        // [0.8] Exact local-book pre-baked 9-patch GPU outer drop shadow beneath the expanding card
        if (!powerSave && originContainer != null && !suppressCloseHeroFlight) {
            HeroBackdropPrebakedShadowLayer(
                rootDensity = density,
                isLight = !isDark,
                slotShadowConfig = slotShadowConfig,
                heroExpandX = heroProgress,
                heroExpandY = heroProgress,
                resolveCloseSeriesStackFade = { 1f },
                resolveCoverBoxState = resolveCoverBoxState,
            )
        }

        // [1 + 2] Unified zero-allocation physical-R-corner hardware clipped card container
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    if (originContainer != null && !suppressCloseHeroFlight && !fullyExpanded) {
                        shape = heroCardBoundsShape
                        clip = true
                    } else {
                        shape = androidx.compose.ui.graphics.RectangleShape
                        clip = false
                    }
                }
                .drawBehind {
                    // Only paint solid canvasBg when neither the frozen detail layer nor the
                    // cover overlay is already 100% opaque — saves a full 1080x2400 overdraw
                    // pass across the heaviest first 60ms of close!
                    if (originContainer != null && !suppressCloseHeroFlight) {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val detailA = computeOnlineComicDetailAlpha(
                            p = pNow,
                            closing = isClosing,
                            closeEntryReveal = closeEntryReveal,
                        )
                        val coverA = computeOnlineComicCoverOverlayAlpha(
                            p = pNow,
                            closing = isClosing,
                        )
                        if (detailA < 0.995f && coverA < 0.995f) {
                            drawRect(color = canvasBg)
                        }
                    }
                },
        ) {
        // ── Sibling A: Touch-Transparent Frozen Close Display Layer (ZERO interactive children!) ──
        // Draws the pre-baked `detailTransitionFreezeLayer` during close while Sibling B (the live
        // interactive subtree) is parked offscreen via outer matrix translation — because the
        // translation lives OUTSIDE the freeze recording source, `detailTransitionFreezeLayer`'s
        // local coordinates always stay at (0, 0) and can NEVER turn black!
        if (originContainer != null && !suppressCloseHeroFlight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val active = isClosing && closeFreezeReadyState.value
                        if (!active) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                        alpha = 1f
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                        if (!fullyExpanded && size.width > 1f && size.height > 1f) {
                            resolveCoverBoxState(layer2Scratch)
                            val cardLeft = layer2Scratch[HeroGeo.CARD_LEFT]
                            val cardTop = layer2Scratch[HeroGeo.CARD_TOP]
                            val cardW = layer2Scratch[HeroGeo.CARD_W]
                            val widthScale = (cardW / size.width).coerceAtLeast(0.05f)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            translationX = cardLeft
                            translationY = cardTop
                            scaleX = widthScale
                            scaleY = widthScale
                        } else {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                            translationX = 0f
                            translationY = 0f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    }
                    .drawBehind {
                        if (!isClosing || !closeFreezeReadyState.value || !detailTransitionFreezeState.recorded) {
                            return@drawBehind
                        }
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val closeAlpha = computeOnlineComicDetailAlpha(
                            p = pNow,
                            closing = true,
                            closeEntryReveal = closeEntryReveal,
                        )
                        if (closeAlpha <= 0.005f) return@drawBehind
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        val frozenBmp = detailTransitionFreezeState.frozenBitmap
                        if (frozenBmp != null && wPx > 0 && hPx > 0) {
                            drawImage(
                                image = frozenBmp,
                                dstSize = IntSize(wPx, hPx),
                                alpha = closeAlpha,
                                filterQuality = FilterQuality.Low,
                            )
                        } else {
                            val rec = detailTransitionFreezeState.recSize
                            detailTransitionFreezeLayer.alpha = closeAlpha
                            if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                                scale(
                                    scaleX = wPx.toFloat() / rec.width.toFloat(),
                                    scaleY = hPx.toFloat() / rec.height.toFloat(),
                                    pivot = Offset.Zero,
                                ) {
                                    drawLayer(detailTransitionFreezeLayer)
                                }
                            } else {
                                drawLayer(detailTransitionFreezeLayer)
                            }
                        }
                    },
            )
        }

        // ── Sibling B: Outer O(1) Touch Pass-Through Parking Wrapper around Live Detail Subtree ──
        // Because `translationX = -100_000f` lives OUTSIDE the inner recording Box, parking this
        // wrapper rejects all hitTests in O(1) (0 measure/layout/unplace) while leaving the inner
        // recording source's local RenderNode coordinates untouched at (0, 0)!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    if (isClosing && originContainer != null && !suppressCloseHeroFlight && closeFreezeReadyState.value) {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        translationX = -100_000f
                        translationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 0f
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                        return@graphicsLayer
                    }
                    val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    if (originContainer != null && !suppressCloseHeroFlight && !fullyExpanded && size.width > 1f && size.height > 1f) {
                        resolveCoverBoxState(layer1Scratch)
                        val cardLeft = layer1Scratch[HeroGeo.CARD_LEFT]
                        val cardTop = layer1Scratch[HeroGeo.CARD_TOP]
                        val cardW = layer1Scratch[HeroGeo.CARD_W]
                        val widthScale = (cardW / size.width).coerceAtLeast(0.05f)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        translationX = cardLeft
                        translationY = cardTop
                        scaleX = widthScale
                        scaleY = widthScale
                        val resolvedAlpha = computeOnlineComicDetailAlpha(
                            p = pNow,
                            closing = isClosing,
                            closeEntryReveal = closeEntryReveal,
                        )
                        alpha = resolvedAlpha
                        compositingStrategy = if (resolvedAlpha in 0.004f..0.996f) {
                            androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        } else {
                            androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                    } else if (suppressCloseHeroFlight) {
                        val s = lerp(0.95f, 1f, pNow)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        translationX = 0f
                        translationY = 0f
                        scaleX = s
                        scaleY = s
                        alpha = pNow
                    } else {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        translationX = 0f
                        translationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = if (originContainer != null) {
                            computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = isClosing,
                                closeEntryReveal = closeEntryReveal,
                            )
                        } else if (!isClosing) {
                            (pNow / 0.16f).coerceIn(0f, 1f)
                        } else {
                            computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = true,
                                closeEntryReveal = closeEntryReveal,
                            )
                        }
                    }
                },
        ) {
        // Inner recording source strictly at local (0, 0) — never translated or unplaced!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val warmReq = warmFreezeRequestTick.intValue
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val freezeSize = IntSize(wPx, hPx)
                    val sigNow = latestFreezeSignature.value * 31 +
                        (lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset)

                    fun recordHalfResFreeze() {
                        // 1/3-res offscreen texture (~360x800): cuts GPU texture fetch bandwidth by
                        // 55% vs 1/2-res during the first 100ms of close while staying crisp as the
                        // card rapidly shrinks and crossfades to cover.
                        val recW = (wPx / 3).coerceAtLeast(1)
                        val recH = (hPx / 3).coerceAtLeast(1)
                        val recSize = IntSize(recW, recH)
                        val sx = recW.toFloat() / wPx.toFloat()
                        val sy = recH.toFloat() / hPx.toFloat()
                        detailTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        detailTransitionFreezeLayer.alpha = 1f
                        detailTransitionFreezeLayer.record(size = recSize) {
                            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        detailTransitionFreezeState.recorded = true
                        detailTransitionFreezeState.size = freezeSize
                        detailTransitionFreezeState.recSize = recSize
                        detailTransitionFreezeState.signature = sigNow
                        detailTransitionFreezeState.frozenBitmap = null
                    }

                    fun drawFrozenFullSize(alphaOverride: Float = 1f) {
                        val frozenBmp = detailTransitionFreezeState.frozenBitmap
                        if (frozenBmp != null && wPx > 0 && hPx > 0) {
                            drawImage(
                                image = frozenBmp,
                                dstSize = IntSize(wPx, hPx),
                                alpha = alphaOverride,
                                filterQuality = FilterQuality.Low,
                            )
                            return
                        }
                        val rec = detailTransitionFreezeState.recSize
                        detailTransitionFreezeLayer.alpha = alphaOverride
                        if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                            scale(
                                scaleX = wPx.toFloat() / rec.width.toFloat(),
                                scaleY = hPx.toFloat() / rec.height.toFloat(),
                                pivot = Offset.Zero,
                            ) {
                                drawLayer(detailTransitionFreezeLayer)
                            }
                        } else {
                            drawLayer(detailTransitionFreezeLayer)
                        }
                    }

                    if (isClosing && originContainer != null && !suppressCloseHeroFlight) {
                        if (closeFreezeReadyState.value) {
                            // Sibling A is already displaying the frozen layer; skip live draw completely.
                            return@drawWithContent
                        }
                        if (wPx > 1 && hPx > 1) {
                            val hasWarmBaked = detailTransitionFreezeState.recorded &&
                                detailTransitionFreezeState.warmBaked &&
                                detailTransitionFreezeState.size == freezeSize &&
                                detailTransitionFreezeState.signature == sigNow
                            if (!hasWarmBaked) {
                                recordHalfResFreeze()
                            }
                            val closeAlpha = computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = true,
                                closeEntryReveal = closeEntryReveal,
                            )
                            drawFrozenFullSize(alphaOverride = closeAlpha)
                            closeFreezeReadyState.value = true
                            return@drawWithContent
                        }
                    } else if (
                        !isClosing &&
                        originContainer != null &&
                        !suppressCloseHeroFlight &&
                        !powerSave &&
                        pNow >= 0.995f &&
                        wPx > 1 &&
                        hPx > 1 &&
                        warmReq != detailTransitionFreezeState.lastHandledWarmTick
                    ) {
                        detailTransitionFreezeState.lastHandledWarmTick = warmReq
                        val alreadyBaked = detailTransitionFreezeState.recorded &&
                            detailTransitionFreezeState.warmBaked &&
                            detailTransitionFreezeState.size == freezeSize &&
                            detailTransitionFreezeState.signature == sigNow
                        if (!alreadyBaked) {
                            recordHalfResFreeze()
                            detailTransitionFreezeState.warmBaked = true
                            detailTransitionFreezeState.bitmapBakeTick.intValue++
                            drawFrozenFullSize(alphaOverride = 1f)
                            drawContent()
                            return@drawWithContent
                        }
                    } else if (!isClosing && closeFreezeReadyState.value) {
                        closeFreezeReadyState.value = false
                    }
                    drawContent()
                },
        ) {
        // ── Layer 1: Full-Screen Detail Canvas with Blurred Cover Header (strict sibling of Layer 2 for Vitro backdrop!) ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (enableDetailBackdropNow) Modifier.glassBackdrop(detailBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            if (mountDetailContent) {
            // ── Derived Lower-Section State (kept above LazyColumn so chapter rows are 100% virtualized!) ──
            val showCommentsTab = sourceSupportsComments && commentsSupported
            val effectiveLowerTab = if (showCommentsTab) activeLowerTab else 0
            val rawChapters = loadedDetails?.chapters.orEmpty()
            val dividerInk = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
            val chapterGroups = remember(rawChapters) { partitionComicChapters(rawChapters) }
            val safeGroupIdx = selectedGroupIndex.coerceIn(0, (chapterGroups.size - 1).coerceAtLeast(0))
            val activeGroup = chapterGroups.getOrNull(safeGroupIdx)
            val groupChapters = activeGroup?.chapters.orEmpty()
            val chapters = remember(groupChapters, reverseChapters) {
                if (reverseChapters) groupChapters.asReversed() else groupChapters
            }
            val totalRanges = if (chapters.isEmpty()) 0 else ((chapters.size - 1) / CHAPTER_RANGE_SIZE) + 1
            val safeRangeIdx = selectedRangeIndex.coerceIn(0, (totalRanges - 1).coerceAtLeast(0))
            val rangeLabels = remember(chapters, totalRanges) {
                (0 until totalRanges).map { rIdx ->
                    val from = rIdx * CHAPTER_RANGE_SIZE
                    val to = min(from + CHAPTER_RANGE_SIZE, chapters.size) - 1
                    val firstCh = chapters[from]
                    val lastCh = chapters[to]
                    val a = compactChapterRangeEndpoint(firstCh.title, firstCh.index)
                    val b = compactChapterRangeEndpoint(lastCh.title, lastCh.index)
                    if (a == b) a else "$a–$b"
                }
            }
            val visibleChapters = remember(chapters, safeRangeIdx) {
                if (chapters.isEmpty()) {
                    emptyList()
                } else {
                    val from = safeRangeIdx * CHAPTER_RANGE_SIZE
                    val to = min(from + CHAPTER_RANGE_SIZE, chapters.size)
                    chapters.subList(from, to)
                }
            }
            val visibleChapterRows = remember(visibleChapters) { visibleChapters.chunked(3) }
            val chapterBodyState = when {
                loading -> "loading"
                errorMsg != null && loadedDetails == null -> "error"
                visibleChapters.isEmpty() -> "empty"
                else -> "ready"
            }
            val chapterIndexLookup = remember(loadedDetails) {
                buildMap<Pair<String, String>, Int>(loadedDetails?.chapters?.size ?: 0) {
                    loadedDetails?.chapters?.forEachIndexed { idx, item ->
                        putIfAbsent(item.id to item.title, idx)
                    }
                }
            }
            val tileActiveBg = remember(isDark, accent) {
                androidx.compose.ui.graphics.lerp(
                    if (isDark) Color(0xFF1F222C) else Color(0xFFF0F2F7),
                    accent,
                    if (isDark) 0.24f else 0.14f,
                )
            }
            val tileCurrentFill = remember(isDark, accent) {
                accent.copy(alpha = if (isDark) 0.24f else 0.14f)
            }
            val tileActiveBorder = remember(isDark, accent) {
                accent.copy(alpha = if (isDark) 0.56f else 0.42f)
            }

            // Lightweight GPU-driven directional reveal for lower tab / group / range / load transitions
            // without duplicating 50-tile subtrees inside AnimatedContent!
            val lowerBodyAlpha = remember(summaryKey) { Animatable(1f) }
            val lowerBodyOffsetX = remember(summaryKey) { Animatable(0f) }
            val prevLowerStateRef = remember(summaryKey) {
                arrayOf<Any?>(effectiveLowerTab, chapterBodyState, safeGroupIdx, safeRangeIdx, reverseChapters)
            }
            LaunchedEffect(effectiveLowerTab, chapterBodyState, safeGroupIdx, safeRangeIdx, reverseChapters, powerSave) {
                val prevTab = prevLowerStateRef[0] as Int
                val prevBody = prevLowerStateRef[1] as String
                val prevGrp = prevLowerStateRef[2] as Int
                val prevRng = prevLowerStateRef[3] as Int
                val prevRev = prevLowerStateRef[4] as Boolean
                prevLowerStateRef[0] = effectiveLowerTab
                prevLowerStateRef[1] = chapterBodyState
                prevLowerStateRef[2] = safeGroupIdx
                prevLowerStateRef[3] = safeRangeIdx
                prevLowerStateRef[4] = reverseChapters
                if (powerSave) {
                    lowerBodyAlpha.snapTo(1f)
                    lowerBodyOffsetX.snapTo(0f)
                    return@LaunchedEffect
                }
                val tabChanged = prevTab != effectiveLowerTab
                val rangeOrGroupChanged = prevGrp != safeGroupIdx || prevRng != safeRangeIdx || prevRev != reverseChapters
                val loadChanged = prevBody != chapterBodyState
                if (!tabChanged && !rangeOrGroupChanged && !loadChanged) return@LaunchedEffect
                val slidePx = when {
                    tabChanged -> (if (effectiveLowerTab > prevTab) 1f else -1f) * (windowWidthPx * 0.14f)
                    rangeOrGroupChanged -> {
                        val fwd = if (safeGroupIdx != prevGrp) safeGroupIdx >= prevGrp else safeRangeIdx >= prevRng
                        (if (fwd) 1f else -1f) * (windowWidthPx * 0.10f)
                    }
                    else -> 0f
                }
                coroutineScope {
                    launch {
                        lowerBodyAlpha.snapTo(if (loadChanged && !tabChanged && !rangeOrGroupChanged) 0f else 0.25f)
                        lowerBodyAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
                    }
                    if (slidePx != 0f) {
                        launch {
                            lowerBodyOffsetX.snapTo(slidePx)
                            lowerBodyOffsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                            )
                        }
                    } else {
                        lowerBodyOffsetX.snapTo(0f)
                    }
                }
            }

            // Plan 1: Silently keep Detail's active chapter range synced while the user advances chapters
            // inside Reader (e.g. entered at ch 96 in `50-98`, read to ch 106 in `99-148`), without
            // fighting manual range taps when browsing Detail.
            var lastSyncedChapterIdx by remember(summaryKey) { mutableStateOf(effectiveCurrentChapterIndex) }
            LaunchedEffect(effectiveCurrentChapterIndex, chapterGroups.size, reverseChapters) {
                val curIdx = effectiveCurrentChapterIndex ?: return@LaunchedEffect
                if (curIdx == lastSyncedChapterIdx) return@LaunchedEffect
                for (gIdx in chapterGroups.indices) {
                    val gList = chapterGroups[gIdx].chapters
                    val ordered = if (reverseChapters) gList.asReversed() else gList
                    val pos = ordered.indexOfFirst { it.index == curIdx }
                    if (pos >= 0) {
                        val rIdx = pos / CHAPTER_RANGE_SIZE
                        if (selectedGroupIndex != gIdx) {
                            selectedGroupIndex = gIdx
                            onSelectedGroupIndexUpdated(gIdx)
                        }
                        if (selectedRangeIndex != rIdx) {
                            selectedRangeIndex = rIdx
                            onSelectedRangeIndexUpdated(rIdx)
                        }
                        lastSyncedChapterIdx = curIdx
                        break
                    }
                }
            }

            // When the user launched THIS Reader session from a chapter tile and read across chapters
            // (e.g. 96 -> 106), silently center the newly-active chapter tile behind the open Reader
            // (works even when the row is virtualized off-screen in LazyColumn!) so closing Reader
            // morphs cleanly into the live `106` tile!
            val topVisibleThresholdPx = with(density) { (topInset + 54.dp).toPx() }
            LaunchedEffect(isReaderOpen, effectiveCurrentChapterIndex, safeGroupIdx, safeRangeIdx, lastLaunchedFromChapterTile, visibleChapters.size) {
                if (!isReaderOpen || !lastLaunchedFromChapterTile) return@LaunchedEffect
                val curIdx = effectiveCurrentChapterIndex ?: return@LaunchedEffect
                val posInVisible = visibleChapters.indexOfFirst { it.index == curIdx }
                if (posInVisible < 0) return@LaunchedEffect
                val existingRect = chapterTileBoundsMap[curIdx]
                val offScreen = existingRect == null ||
                    existingRect.bottom <= topVisibleThresholdPx + 24f ||
                    existingRect.top >= windowHeightPx - 48f
                if (offScreen) {
                    val targetRowIndex = 1 + (posInVisible / 3)
                    lazyListState.scrollToItem(
                        index = targetRowIndex,
                        scrollOffset = -(windowHeightPx * 0.48f).roundToInt(),
                    )
                }
            }

            // Kept in a small leaf composable so the already-large Detail method does not
            // exhaust DEX registers.
            OnlineComicDetailChapterCloseRetargetRegistration(
                flipHost = flipHost,
                launchedOverReader = launch.launchedOverReader,
                summaryKey = summaryKey,
                deterministicHeroBookId = deterministicHeroBookId,
                visibleChapters = visibleChapters,
                chapterTileBoundsMap = chapterTileBoundsMap,
                topVisibleThresholdPx = topVisibleThresholdPx,
                windowHeightPx = windowHeightPx,
                accent = accent,
                accentOnGlass = accentOnGlass,
                isDark = isDark,
            )

            val lowerSwipeModifier = if (showCommentsTab) {
                Modifier.pointerInput(showCommentsTab, activeLowerTab) {
                    var dragTotal = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragTotal = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                        onDragEnd = {
                            if (dragTotal < -90f && activeLowerTab == 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeLowerTab = 1
                            } else if (dragTotal > 90f && activeLowerTab == 1) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeLowerTab = 0
                            }
                        },
                    )
                }
            } else {
                Modifier
            }

            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(bottom = navBottom + 36.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "detail_top_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                // ── Hero Cover Zone with Immersive Blurred Actual Cover Backdrop ──
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    // Blurred Real Cover Backdrop feathered seamlessly into canvasBg.
                    // Keep the blurred image strictly inside the upper region with bounded Rectangle
                    // blur and finish the gradient into solid canvasBg well above the box bottom so
                    // Android 16 HWUI never leaks a 1px horizontal clip seam during Hero scaling.
                    val backdropHeight = topInset + 380.dp
                    val loadedCover = coverBmp
                    val preBlurredHeaderBmp by androidx.compose.runtime.produceState(
                        initialValue = OnlineComicBlurredHeaderCache.get(summaryKey),
                        key1 = summaryKey,
                        key2 = loadedCover,
                    ) {
                        val src = loadedCover
                        if (src != null && !src.isRecycled) {
                            value = OnlineComicBlurredHeaderCache.get(summaryKey)
                                ?: withContext(Dispatchers.Default) {
                                    OnlineComicBlurredHeaderCache.getOrCreate(summaryKey, src)
                                }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(backdropHeight)
                            .clipToBounds(),
                    ) {
                        val headerBackdropBmp = preBlurredHeaderBmp?.takeIf { !it.isRecycled }
                        val headerBackdropImg = remember(headerBackdropBmp) { headerBackdropBmp?.asImageBitmap() }
                        if (headerBackdropImg != null) {
                            Image(
                                bitmap = headerBackdropImg,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.Low,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(topInset + 340.dp)
                                    .align(Alignment.TopCenter)
                                    .graphicsLayer {
                                        scaleX = 1.18f
                                        scaleY = 1.18f
                                        alpha = if (isDark) 0.72f else 0.78f
                                    },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to canvasBg.copy(alpha = if (isDark) 0.28f else 0.36f),
                                                0.36f to canvasBg.copy(alpha = if (isDark) 0.58f else 0.56f),
                                                0.62f to canvasBg.copy(alpha = 0.96f),
                                                0.74f to canvasBg,
                                                1.0f to canvasBg,
                                            ),
                                        ),
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(canvasBg),
                            )
                        } else {
                            // Subtle ambient fallback while cover loads
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        drawRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    auraPrimary.copy(alpha = if (isDark) 0.28f else 0.18f),
                                                    auraSecondary.copy(alpha = if (isDark) 0.10f else 0.06f),
                                                    Color.Transparent,
                                                ),
                                                center = Offset(size.width * 0.5f, size.height * 0.30f),
                                                radius = size.width * 0.90f,
                                            ),
                                        )
                                    },
                            )
                        }
                    }

                    // Centered Editorial Cover + Title + Meta
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topInset + 10.dp + 44.dp + 12.dp, start = 20.dp, end = 20.dp),
                    ) {
                        // Centered Hero Cover Slot (participates in BOTH Explore->Detail Hero AND Detail->Reader Hero!)
                        Box(
                            modifier = Modifier
                                .width(heroCoverWidthDp)
                                .aspectRatio(0.71f)
                                .onGloballyPositioned { coords ->
                                    // Never overwrite target rect while Layer 1 is scaled/translated
                                    // during Hero flight, otherwise the flying cover chases a moving
                                    // target and snaps on the final frame.
                                    if (coords.isAttached && !isClosing && heroProgress.value >= 0.999f) {
                                        measuredTargetRectRef[0] = coords.boundsInRoot()
                                    }
                                }
                                .graphicsLayer {
                                    // Static cover stays at alpha=1f inside Detail (no separate flying
                                    // cover handoff -> 0-frame flash). Ignore detailHeroBookIdState
                                    // (which hides the library source card, not Detail's own cover).
                                    val isHiddenOnlyByDetailSelf = flipHost?.detailHeroBookIdState?.value == deterministicHeroBookId
                                    val readerSlotAlpha = if (launch.launchedOverReader || isHiddenOnlyByDetailSelf) {
                                        1f
                                    } else {
                                        readerHeroSlotAlpha(deterministicHeroBookId).coerceIn(0f, 1f)
                                    }
                                    alpha = readerSlotAlpha
                                }
                                .shadow(
                                    elevation = 20.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = auraPrimary.copy(alpha = 0.42f),
                                    spotColor = auraPrimary.copy(alpha = 0.46f),
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
                        ) {
                            OnlineComicCoverImage(
                                bitmap = loadedCover,
                                initiallyCached = initialCover != null || launch.initialCoverBitmap != null,
                                contentDescription = displayTitle,
                                palette = palette,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Editorial Title + Meta
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val ca = detailContentRevealAlphaState.value
                                    alpha = ca
                                    translationY = if (suppressCloseHeroFlight) 0f else (1f - ca) * 18f
                                },
                        ) {
                            Text(
                                text = displayTitle.displayAppZh(),
                                color = palette.text,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 27.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val compactUpdateDate = remember(displayUpdateTime) {
                                displayUpdateTime.trim().substringBefore('T').substringBefore(' ')
                            }
                            val metaLine = buildList {
                                if (displayAuthor.isNotBlank()) add(displayAuthor)
                                if (summary.sourceName.isNotBlank()) add(summary.sourceName)
                                if (loadedDetails != null && loadedDetails.chapters.isNotEmpty()) {
                                    add("${loadedDetails.chapters.size} 话")
                                }
                                if (compactUpdateDate.isNotBlank()) {
                                    add(compactUpdateDate)
                                }
                            }.joinToString("  ·  ")
                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine.displayAppZh(),
                                    color = palette.muted,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // ── Feathered Edge-to-Edge Horizontal Tag Strip (ZERO right-edge scissor cut!) ──
                if (taggedItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = detailContentRevealAlphaState.value
                            },
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                        ) {
                            taggedItems.take(12).forEach { (tagNamespace, tag) ->
                                val displayTag = tag.displayAppZh()
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSearchByTag?.invoke(summary.sourceKey, tagNamespace, tag)
                                                triggerClose(skipHeroFlight = true)
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                runCatching {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(ClipData.newPlainText("comic_tag", displayTag))
                                                }
                                                copiedTagToast = "已复制「$displayTag」"
                                            },
                                        )
                                        .background(chipGlassBg, CircleShape)
                                        .border(0.6.dp, rimCol, CircleShape)
                                        .padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = displayTag,
                                        color = palette.muted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        // Soft right-edge fade mask into canvasBg
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(28.dp)
                                .height(28.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, canvasBg),
                                    ),
                                ),
                        )
                    }
                }

                // ── Action Row: Multi-Shelf Bookmark Orb [ 🔖 ] + Dominant Reading CTA ──
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 18.dp)
                        .graphicsLayer {
                            if (suppressCloseHeroFlight) {
                                alpha = 1f
                                translationY = 0f
                            } else {
                                    val ca = detailContentRevealAlphaState.value
                                alpha = ca
                                translationY = (1f - ca) * 20f
                            }
                        },
                ) {
                    // Bookmark Orb -> opens Multi-Select `加入书架` Bottom Sheet
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showShelfSheet = true
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.Orb,
                                isDarkSurface = isDark,
                            )
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = null,
                                isInteractive = false,
                                showContrastBorder = false,
                                shadowScale = 0.55f,
                                showFingerHighlight = false,
                            ),
                    ) {
                        Icon(
                            imageVector = if (inShelf) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "加入书架",
                            tint = if (inShelf) accentOnGlass else palette.text,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    // Dominant Start / Continue Reading CTA Capsule:
                    // Keep full cover-harmonized primarySolidBg from Frame 0 (ZERO muddy-to-bright color snap when chapters finish loading!).
                    val showCtaSpinner = actionBusy || (pendingAutoStartReading && loadedDetails == null)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .shadow(
                                elevation = 10.dp,
                                shape = CircleShape,
                                ambientColor = primarySolidBg.copy(alpha = 0.34f),
                                spotColor = primarySolidBg.copy(alpha = 0.38f),
                            )
                            .glassPressable(
                                onClick = {
                                    if (!showCtaSpinner) {
                                        startReading(effectiveCurrentChapterIndex ?: 0)
                                    }
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = true,
                            )
                            .clip(CircleShape)
                            .background(primarySolidBg)
                            .padding(horizontal = 18.dp),
                    ) {
                        if (showCtaSpinner) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                                val ctaLabel = when {
                                    effectiveCurrentChapterIndex != null && !resumeChapterTitle.isNullOrBlank() ->
                                        "继续阅读 · $resumeChapterTitle"
                                    effectiveCurrentChapterIndex != null -> "继续阅读"
                                    else -> "开始阅读"
                                }
                                AnimatedContent(
                                    targetState = ctaLabel,
                                    transitionSpec = {
                                        (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                            androidx.compose.animation.slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 })
                                            .togetherWith(
                                                fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                                    androidx.compose.animation.slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 3 },
                                            )
                                    },
                                    label = "comicDetailCtaLabel",
                                ) { labelText ->
                                    Text(
                                        text = labelText,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // ── Optional Compact Collapsible Synopsis on Open Canvas (ZERO box!) ──
                val descText = loadedDetails?.description?.trim().orEmpty()
                if (descText.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp)
                            .animateContentSize()
                            .graphicsLayer {
                                alpha = detailContentRevealAlphaState.value
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { synopsisExpanded = !synopsisExpanded },
                    ) {
                        Text(
                            text = descText.displayAppZh(),
                            color = palette.muted,
                            fontSize = 13.sp,
                            lineHeight = 19.5.sp,
                            maxLines = if (synopsisExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // ── Inline Dual-Tab Header Strip (`章节目录` | `吐槽`) right at the divider below 「继续阅读」 ──
                val lowerTabBounds = remember(summaryKey, showCommentsTab) { mutableStateMapOf<Int, Pair<Float, Float>>() }
                val lowerIndLeft = remember(summaryKey) { Animatable(0f) }
                val lowerIndWidth = remember(summaryKey) { Animatable(0f) }
                var lowerIndInit by remember(summaryKey) { mutableStateOf(false) }

                LaunchedEffect(effectiveLowerTab, showCommentsTab, powerSave) {
                    snapshotFlow { lowerTabBounds[effectiveLowerTab] }.collectLatest { bounds ->
                        if (bounds == null || bounds.second <= 0f) return@collectLatest
                        val (tLeft, tW) = bounds
                        val barW = (tW * 0.66f).coerceIn(28f, tW)
                        val barLeft = tLeft + (tW - barW) * 0.5f
                        if (!lowerIndInit || powerSave) {
                            lowerIndLeft.snapTo(barLeft)
                            lowerIndWidth.snapTo(barW)
                            lowerIndInit = true
                        } else {
                            coroutineScope {
                                launch {
                                    lowerIndLeft.animateTo(barLeft, spring(dampingRatio = 0.76f, stiffness = 440f))
                                }
                                launch {
                                    lowerIndWidth.animateTo(barW, spring(dampingRatio = 0.76f, stiffness = 440f))
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp)
                        .graphicsLayer {
                            if (suppressCloseHeroFlight) {
                                alpha = 1f
                                translationY = 0f
                            } else {
                                val ca = detailContentRevealAlphaState.value
                                alpha = ca
                                translationY = (1f - ca) * 24f
                            }
                        },
                ) {
                    // Dual-Tab Bar integrated directly into the hairline divider below 「继续阅读」
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    drawLine(
                                        color = dividerInk,
                                        start = Offset(0f, size.height - 0.5.dp.toPx()),
                                        end = Offset(size.width, size.height - 0.5.dp.toPx()),
                                        strokeWidth = 0.8.dp.toPx(),
                                    )
                                    if (lowerIndInit && lowerIndWidth.value > 1f) {
                                        val hPx = 2.6.dp.toPx()
                                        drawRoundRect(
                                            color = accent,
                                            topLeft = Offset(lowerIndLeft.value, size.height - hPx),
                                            size = Size(lowerIndWidth.value, hPx),
                                            cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                                        )
                                    }
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .onPlaced { coords ->
                                        lowerTabBounds[0] = coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        if (activeLowerTab != 0) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            activeLowerTab = 0
                                        }
                                    }
                                    .padding(top = 4.dp, bottom = 11.dp),
                            ) {
                                Text(
                                    text = "章节目录",
                                    color = if (effectiveLowerTab == 0) palette.text else palette.muted,
                                    fontSize = 16.sp,
                                    fontWeight = if (effectiveLowerTab == 0) FontWeight.Bold else FontWeight.Medium,
                                )
                                if (rawChapters.isNotEmpty()) {
                                    Text(
                                        text = "${rawChapters.size}",
                                        color = if (effectiveLowerTab == 0) accentOnGlass else palette.muted.copy(alpha = 0.72f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            if (showCommentsTab) {
                                Spacer(modifier = Modifier.width(22.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .onPlaced { coords ->
                                            lowerTabBounds[1] = coords.positionInParent().x to coords.size.width.toFloat()
                                        }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            if (activeLowerTab != 1) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeLowerTab = 1
                                            }
                                        }
                                        .padding(top = 4.dp, bottom = 11.dp),
                                ) {
                                    Text(
                                        text = "吐槽",
                                        color = if (effectiveLowerTab == 1) palette.text else palette.muted,
                                        fontSize = 16.sp,
                                        fontWeight = if (effectiveLowerTab == 1) FontWeight.Bold else FontWeight.Medium,
                                    )
                                    if (commentsList.isNotEmpty()) {
                                        Text(
                                            text = "${commentsList.size}",
                                            color = if (effectiveLowerTab == 1) accentOnGlass else palette.muted.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            val showSortPill = (effectiveLowerTab == 0 && chapters.size > 1) ||
                                effectiveLowerTab == 1
                            if (showSortPill) {
                                val isReversedNow = if (effectiveLowerTab == 0) reverseChapters else reverseComments
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .height(30.dp)
                                        .glassPressable(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (effectiveLowerTab == 0) {
                                                    reverseChapters = !reverseChapters
                                                    onReverseChaptersUpdated(reverseChapters)
                                                    selectedRangeIndex = 0
                                                    onSelectedRangeIndexUpdated(0)
                                                } else {
                                                    reverseComments = !reverseComments
                                                }
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.Chrome,
                                            backdrop = null,
                                            isInteractive = false,
                                            showContrastBorder = false,
                                            shadowScale = 0.40f,
                                            showFingerHighlight = false,
                                        )
                                        .padding(horizontal = 11.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapVert,
                                            contentDescription = null,
                                            tint = palette.text.copy(alpha = 0.8f),
                                            modifier = Modifier.size(13.5.dp),
                                        )
                                        Text(
                                            text = if (isReversedNow) "倒序" else "正序",
                                            color = palette.text,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (effectiveLowerTab == 0) {
                    // Scheme 2A: Auto-detected `单行本 · N` / `连载话 · M` type pills wrapped in smooth AnimatedVisibility
                    // so chapter shimmer never jumps/flashes downward when details arrive!
                    AnimatedVisibility(
                        visible = chapterGroups.size >= 2,
                        enter = expandVertically(
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                            expandFrom = Alignment.Top,
                        ) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(140)) + fadeOut(tween(120)),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            chapterGroups.forEachIndexed { gIdx, grp ->
                                val isSel = gIdx == safeGroupIdx
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(32.dp)
                                        .glassPressable(
                                            onClick = {
                                                if (gIdx != safeGroupIdx) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedGroupIndex = gIdx
                                                    onSelectedGroupIndexUpdated(gIdx)
                                                    selectedRangeIndex = 0
                                                    onSelectedRangeIndexUpdated(0)
                                                }
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            if (isSel) {
                                                accent.copy(alpha = if (isDark) 0.22f else 0.14f)
                                            } else {
                                                if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.055f)
                                            },
                                        )
                                        .border(
                                            width = if (isSel) 1.dp else 0.8.dp,
                                            color = if (isSel) {
                                                accent.copy(alpha = if (isDark) 0.52f else 0.38f)
                                            } else {
                                                rimCol
                                            },
                                            shape = CircleShape,
                                        )
                                        .padding(horizontal = 14.dp),
                                ) {
                                    Text(
                                        text = grp.label.displayAppZh(),
                                        color = if (isSel) accentOnGlass else palette.muted,
                                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                                            12.5.sp,
                                            if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        }
                    }

                    // Minimal Feathered Underline Range Selector with Real First-Last Labels & Spring-Gliding Indicator!
                    if (totalRanges > 1) {
                        Spacer(modifier = Modifier.height(14.dp))
                        val rangeScrollState = rememberScrollState()
                        val rangeTabBounds = remember(safeGroupIdx, totalRanges, reverseChapters) {
                            mutableStateMapOf<Int, Pair<Float, Float>>()
                        }
                        val indLeftAnim = remember(summaryKey, safeGroupIdx, reverseChapters) { Animatable(0f) }
                        val indWidthAnim = remember(summaryKey, safeGroupIdx, reverseChapters) { Animatable(0f) }
                        var indInitialized by remember(summaryKey, safeGroupIdx, reverseChapters) { mutableStateOf(false) }

                        LaunchedEffect(safeRangeIdx, safeGroupIdx, totalRanges, reverseChapters, powerSave) {
                            snapshotFlow { rangeTabBounds[safeRangeIdx] }.collectLatest { bounds ->
                                if (bounds == null || bounds.second <= 0f) return@collectLatest
                                val (targetLeft, targetW) = bounds
                                val barW = (targetW * 0.62f).coerceIn(22f, targetW)
                                val barLeft = targetLeft + (targetW - barW) * 0.5f
                                if (!indInitialized || powerSave) {
                                    indLeftAnim.snapTo(barLeft)
                                    indWidthAnim.snapTo(barW)
                                    indInitialized = true
                                } else {
                                    coroutineScope {
                                        launch {
                                            indLeftAnim.animateTo(
                                                targetValue = barLeft,
                                                animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                            )
                                        }
                                        launch {
                                            indWidthAnim.animateTo(
                                                targetValue = barW,
                                                animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                            )
                                        }
                                    }
                                }
                                val viewport = rangeScrollState.viewportSize
                                if (viewport > 0) {
                                    val centerTarget = (targetLeft + targetW * 0.5f - viewport * 0.5f)
                                        .roundToInt()
                                        .coerceIn(0, rangeScrollState.maxValue)
                                    rangeScrollState.animateScrollTo(centerTarget)
                                }
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rangeScrollState)
                                    .padding(horizontal = 20.dp)
                                    .drawBehind {
                                        if (indInitialized && indWidthAnim.value > 1f) {
                                            val hPx = 2.6.dp.toPx()
                                            val yPx = size.height - hPx
                                            drawRoundRect(
                                                color = accent,
                                                topLeft = Offset(indLeftAnim.value, yPx),
                                                size = Size(indWidthAnim.value, hPx),
                                                cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                                            )
                                        }
                                    },
                            ) {
                                rangeLabels.forEachIndexed { rIdx, rangeLabel ->
                                    val isSel = rIdx == safeRangeIdx
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .onPlaced { coords ->
                                                rangeTabBounds[rIdx] = coords.positionInParent().x to coords.size.width.toFloat()
                                            }
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedRangeIndex = rIdx
                                                onSelectedRangeIndexUpdated(rIdx)
                                            }
                                            .padding(bottom = 8.dp),
                                    ) {
                                        Text(
                                            text = rangeLabel,
                                            color = if (isSel) accentOnGlass else palette.muted,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(28.dp)
                                    .height(28.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(Color.Transparent, canvasBg),
                                        ),
                                    ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    }
                }
                }
                }

                if (effectiveLowerTab == 1) {
                    item(key = "detail_comments_section") {
                        val displayedComments = remember(commentsList, reverseComments) {
                            if (reverseComments) commentsList.asReversed() else commentsList
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(lowerSwipeModifier)
                                .graphicsLayer {
                                    alpha = lowerBodyAlpha.value
                                    translationX = lowerBodyOffsetX.value
                                },
                        ) {
                            OnlineComicInlineCommentsSection(
                                sourceKey = summary.sourceKey,
                                repo = repo,
                                comments = displayedComments,
                                loading = commentsLoading || !detailSettledForComments,
                                loadingMore = commentsLoadingMore,
                                errorMsg = commentsError,
                                hasMore = commentsPage < commentsMaxPage,
                                palette = comicPalette,
                                accent = accent,
                                accentOnGlass = accentOnGlass,
                                isDark = isDark,
                                powerSave = powerSave,
                                dividerColor = dividerInk,
                                onRetry = { fetchCommentsPage(1, append = false) },
                                onLoadMore = { fetchCommentsPage(commentsPage + 1, append = true) },
                            )
                        }
                    }
                } else if (chapterBodyState != "ready") {
                    item(key = "detail_chapter_state_$chapterBodyState") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(lowerSwipeModifier)
                                .graphicsLayer {
                                    alpha = lowerBodyAlpha.value
                                    translationX = lowerBodyOffsetX.value
                                },
                        ) {
                            when (chapterBodyState) {
                                "loading" -> {
                                    OnlineComicChapterShimmerGrid(
                                        isDark = isDark,
                                        powerSave = powerSave,
                                        animateShimmer = heroOpenSettled && !powerSave,
                                    )
                                }

                                "error" -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 28.dp, horizontal = 20.dp),
                                    ) {
                                        Text(
                                            text = errorMsg ?: "加载失败",
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .height(36.dp)
                                                .glassPressable(
                                                    onClick = { reloadNonce += 1 },
                                                    shape = CircleShape,
                                                    tier = GlassPressTier.CapsuleItem,
                                                    isDarkSurface = isDark,
                                                )
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f))
                                                .padding(horizontal = 18.dp),
                                        ) {
                                            Text(
                                                text = "重新加载",
                                                color = ctaInk,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                    ) {
                                        Text(
                                            text = "点击「开始阅读」直接进入正文",
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Virtualized 3-column chapter rows: composes ONLY the ~3-4 visible rows (9-12 tiles)
                    // instead of all 50 tiles at once (~5x smaller tree, ~5x faster disposal & freeze!).
                    itemsIndexed(
                        items = visibleChapterRows,
                        key = { rowIdx, _ -> "ch_row_${safeGroupIdx}_${safeRangeIdx}_${reverseChapters}_$rowIdx" },
                    ) { rowIdx, rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(lowerSwipeModifier)
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    bottom = if (rowIdx < visibleChapterRows.lastIndex) 9.dp else 0.dp,
                                )
                                .graphicsLayer {
                                    alpha = lowerBodyAlpha.value
                                    translationX = lowerBodyOffsetX.value
                                },
                        ) {
                            rowItems.forEach { ch ->
                                val resolvedChIdx = chapterIndexLookup[ch.id to ch.title] ?: ch.index
                                androidx.compose.runtime.key("${ch.id}_$resolvedChIdx") {
                                    OnlineComicChapterTile(
                                        ch = ch,
                                        resolvedChIdx = resolvedChIdx,
                                        summaryKey = summaryKey,
                                        isCurrent = effectiveCurrentChapterIndex == resolvedChIdx,
                                        heroSettled = heroOpenSettled,
                                        accentOnGlass = accentOnGlass,
                                        textColorNormal = palette.text,
                                        chipGlassBg = chipGlassBg,
                                        rimCol = rimCol,
                                        tileCurrentFill = tileCurrentFill,
                                        tileActiveBg = tileActiveBg,
                                        tileActiveBorder = tileActiveBorder,
                                        heroAnnotationSlotAlpha = heroAnnotationSlotAlpha,
                                        onMeasuredBounds = { idx, bounds ->
                                            chapterTileBoundsMap[idx] = bounds
                                        },
                                        onTileClick = { chIdx, rect, spec ->
                                            startReading(
                                                chapterIndex = chIdx,
                                                chapterTileRect = rect,
                                                chapterTileSpec = spec,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            }
        }
        }

        // Floating chrome stays a strict sibling of Layer 1's detailBackdrop inside the shared
        // transition freeze wrapper (zero duplicated transform, zero extra FBO!).
        Box(modifier = Modifier.fillMaxSize()) {
        if (mountDetailContent) {
        // ── Layer 2: Floating Real Liquid Glass Top Bar (1:1 SettingsAboutSubPage.kt:1643-1671 Orbs, ZERO Flash!) ──
        val topOrbTint = if (palette.isLight) {
            Color.White.copy(alpha = 0.56f)
        } else {
            Color(0xFF1A1420).copy(alpha = 0.52f)
        }
        val topOrbIconTint = if (palette.isLight) Color(0xFF1D1721) else Color.White
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp),
        ) {
            // Left Back Orb (exact SettingsAboutSubPage Liquid Glass interactive orb!)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "返回"
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = effectiveDetailBackdrop,
                        disableVitroBackdrop = effectiveDetailBackdrop == null,
                        suspendVitroBlur = suspendDetailGlass,
                        tintOverride = topOrbTint,
                        showFloatingCapsuleChrome = true,
                        verticalOnly = false,
                        maxPullDp = 14.dp,
                        pressScaleTarget = 1.12f,
                        onClick = { triggerClose() },
                    ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = topOrbIconTint,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Center Collapsing Liquid Glass Title Pill (fades in once scrolled past cover)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f),
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showCollapsedBarTitle,
                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(140)),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(44.dp)
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = effectiveDetailBackdrop,
                                isInteractive = false,
                                showContrastBorder = false,
                                suspendVitroBlur = suspendDetailGlass,
                                showFingerHighlight = false,
                                tintOverride = topOrbTint,
                            )
                            .padding(horizontal = 18.dp),
                    ) {
                        Text(
                            text = displayTitle.displayAppZh(),
                            color = topOrbIconTint,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Right balance spacer (keeps collapsed title pill dead-center; comments moved inline into lower dual-tab!)
            Spacer(modifier = Modifier.size(44.dp))
        }

        // Bottom-Left Floating Liquid Glass Back-to-Top Orb (1:1 visual parity with Top-Left Back Orb!)
        val showBackToTopOrb by remember(summaryKey) {
            derivedStateOf { showCollapsedBarTitle && heroProgress.value > 0.85f && !isClosing }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = showBackToTopOrb,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                androidx.compose.animation.scaleIn(initialScale = 0.86f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(140)) +
                androidx.compose.animation.scaleOut(targetScale = 0.88f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = navBottom + 24.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "回到顶部"
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = effectiveDetailBackdrop,
                        disableVitroBackdrop = effectiveDetailBackdrop == null,
                        tintOverride = topOrbTint,
                        showFloatingCapsuleChrome = true,
                        verticalOnly = false,
                        maxPullDp = 14.dp,
                        pressScaleTarget = 1.12f,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch { lazyListState.animateScrollToItem(0) }
                        },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = topOrbIconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Subtle floating Liquid Glass toast pill when user long-presses a tag to copy
        AnimatedVisibility(
            visible = copiedTagToast != null,
            enter = fadeIn(tween(180)) + androidx.compose.animation.slideInVertically(tween(200)) { it / 2 },
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBottom + 28.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(36.dp)
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = effectiveDetailBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        suspendVitroBlur = suspendDetailGlass,
                        showFingerHighlight = false,
                    )
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = copiedTagToast.orEmpty(),
                    color = palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        }
        }

        }
        }

        // ── [2] Flush Card-Fill Cover Overlay (clipped by outer heroCardBoundsShape) ──
        // Fills the expanding/shrinking card 100% edge-to-edge with zero aspect distortion and zero
        // black showcase gaps, crossfading smoothly with heroProgress (early dissolve on open,
        // late materialize on close so a giant cropped cover never pops in mid-screen).
        if (originContainer != null && !suppressCloseHeroFlight) {
            val loadedCover = coverBmp
            Box(
                modifier = Modifier
                    .size(width = fitWidthDp, height = fitHeightDp)
                    .graphicsLayer {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val coverAlpha = computeOnlineComicCoverOverlayAlpha(
                            p = pNow,
                            closing = isClosing,
                        )
                        if (coverAlpha <= 0.003f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        alpha = coverAlpha
                        compositingStrategy = if (coverAlpha < 0.999f) {
                            androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        } else {
                            androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                        resolveCoverBoxState(coverDrawScratch)
                        val cardLeft = coverDrawScratch[HeroGeo.CARD_LEFT]
                        val cardTop = coverDrawScratch[HeroGeo.CARD_TOP]
                        val cardW = coverDrawScratch[HeroGeo.CARD_W]
                        val cardH = coverDrawScratch[HeroGeo.CARD_H]
                        val coverScale = maxOf(
                            cardW / fitW.coerceAtLeast(1f),
                            cardH / fitH.coerceAtLeast(1f),
                        ).coerceAtLeast(0.05f)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        scaleX = coverScale
                        scaleY = coverScale
                        translationX = (cardLeft + cardW * 0.5f) - fitW * 0.5f
                        translationY = (cardTop + cardH * 0.5f) - fitH * 0.5f
                    }
                    .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
            ) {
                if (loadedCover != null && !loadedCover.isRecycled) {
                    Image(
                        bitmap = loadedCover.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        }
    }

    // ── Bottom Sheet 1: Lazily mount `加入书架` only once requested (zero Frame-0 modal overhead!) ──
    var mountShelfSheet by remember(summaryKey) { mutableStateOf(false) }
    if (showShelfSheet && !mountShelfSheet) {
        mountShelfSheet = true
    }
    if (mountShelfSheet) {
        OnlineComicMultiShelfSheet(
            visible = showShelfSheet,
            onDismiss = { showShelfSheet = false },
            comicTitle = displayTitle,
            comicMeta = listOfNotNull(
                displayAuthor.takeIf { it.isNotBlank() },
                summary.sourceName.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            coverBitmap = coverBmp,
            auraColor = auraPrimary,
            palette = comicPalette,
            backdrop = effectiveDetailBackdrop,
            libraryBooks = libraryBooks,
            availableShelves = availableShelves,
            existingBook = existingInShelf,
            onCreateShelf = onCreateShelf,
            onConfirm = { includeDefaultShelf, selectedCustomShelves ->
                showShelfSheet = false
                val targetDetails = buildFallbackDetails()
                scope.launch {
                    runCatching {
                        onSaveShelves(targetDetails, includeDefaultShelf, selectedCustomShelves)
                    }
                }
            },
        )
    }
}

/**
 * Ultra-lightweight skippable chapter tile leaf composable:
 * replaces 3x per-tile `animateColorAsState` + per-tile `glassPressable` (250 Animatables &
 * 50 CoroutineScopes per 50-chapter page) with zero-Animatable tactile press scaling.
 */
@Composable
private fun OnlineComicChapterTile(
    ch: VeneraComicChapter,
    resolvedChIdx: Int,
    summaryKey: String,
    isCurrent: Boolean,
    heroSettled: Boolean,
    accentOnGlass: Color,
    textColorNormal: Color,
    chipGlassBg: Color,
    rimCol: Color,
    tileCurrentFill: Color,
    tileActiveBg: Color,
    tileActiveBorder: Color,
    heroAnnotationSlotAlpha: (String) -> Float,
    onMeasuredBounds: (Int, Rect) -> Unit,
    onTileClick: (Int, Rect?, com.squartor.reader.ui.glass.AnnotationHeroCardSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileHeroKey = "comic_chapter_${summaryKey}_${ch.index}"
    val rawLabel = ch.title.ifBlank { "第 ${ch.index + 1} 话" }
    val tileLabel = rawLabel.displayAppZh()
    val tileBoundsRef = remember(tileHeroKey) { arrayOf<Rect?>(null) }
    val interactionSource = remember(tileHeroKey) { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tileShape = remember { RoundedCornerShape(13.dp) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(41.dp)
            .onGloballyPositioned { coords ->
                if (heroSettled && coords.isAttached) {
                    val bounds = coords.boundsInRoot()
                    tileBoundsRef[0] = bounds
                    onMeasuredBounds(ch.index, bounds)
                }
            }
            .graphicsLayer {
                alpha = heroAnnotationSlotAlpha(tileHeroKey).coerceIn(0f, 1f)
                val s = if (isPressed) 0.965f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(tileShape)
            .background(if (isCurrent) tileCurrentFill else chipGlassBg, tileShape)
            .border(
                width = if (isCurrent) 0.9.dp else 0.6.dp,
                color = if (isCurrent) tileActiveBorder else rimCol,
                shape = tileShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                val tileSpec = com.squartor.reader.ui.glass.AnnotationHeroCardSpec(
                    key = tileHeroKey,
                    cardBgColor = tileActiveBg,
                    cardBorderColor = tileActiveBorder,
                    showBorder = true,
                    cornerDp = 13.dp,
                    centerContentVertically = true,
                    renderContent = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tileActiveBg, tileShape)
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(
                                text = tileLabel,
                                color = accentOnGlass,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    },
                )
                onTileClick(resolvedChIdx, tileBoundsRef[0], tileSpec)
            }
            .padding(horizontal = 8.dp),
    ) {
        Text(
            text = tileLabel,
            color = if (isCurrent) accentOnGlass else textColorNormal,
            fontSize = 12.5.sp,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Registers the live chapter-tile close target for Detail launched underneath Reader.
 *
 * This intentionally lives outside [OnlineComicDetailFullScreenContent]: keeping the conditional
 * effect inline pushed that very large Compose method over the DEX register budget and produced
 * an Android runtime `VerifyError` when the Detail class was first loaded.
 */
@Composable
private fun OnlineComicDetailChapterCloseRetargetRegistration(
    flipHost: HomeSearchFlipHost?,
    launchedOverReader: Boolean,
    summaryKey: String,
    deterministicHeroBookId: String,
    visibleChapters: List<VeneraComicChapter>,
    chapterTileBoundsMap: Map<Int, Rect>,
    topVisibleThresholdPx: Float,
    windowHeightPx: Float,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
) {
    val latestVisibleChapters by rememberUpdatedState(visibleChapters)
    val latestAccent by rememberUpdatedState(accent)
    val latestAccentOnGlass by rememberUpdatedState(accentOnGlass)
    val latestIsDark by rememberUpdatedState(isDark)

    if (flipHost == null || launchedOverReader) return

    DisposableEffect(flipHost, summaryKey, deterministicHeroBookId) {
        val resolver: (String, Int) -> Pair<Rect, com.squartor.reader.ui.glass.AnnotationHeroCardSpec>? =
            { closingBookId, closingChIdx ->
                if (closingBookId != deterministicHeroBookId || closingChIdx < 0) {
                    null
                } else {
                    val chapter = latestVisibleChapters.firstOrNull { it.index == closingChIdx }
                    val rect = chapter?.let { chapterTileBoundsMap[closingChIdx] }
                    val isOnScreen = rect != null &&
                        rect.width >= 16f &&
                        rect.height >= 16f &&
                        rect.bottom > topVisibleThresholdPx &&
                        rect.top < windowHeightPx - 8f
                    if (chapter != null && isOnScreen && rect != null) {
                        val tileHeroKey = "comic_chapter_${summaryKey}_${chapter.index}"
                        val rawTileLabel = chapter.title.ifBlank { "第 ${chapter.index + 1} 话" }
                        val darkNow = latestIsDark
                        val accentNow = latestAccent
                        val accentOnGlassNow = latestAccentOnGlass
                        val tileActiveBg = lerpColor(
                            if (darkNow) Color(0xFF1F222C) else Color(0xFFF0F2F7),
                            accentNow,
                            if (darkNow) 0.24f else 0.14f,
                        )
                        val tileActiveBorder = accentNow.copy(alpha = if (darkNow) 0.56f else 0.42f)
                        val spec = com.squartor.reader.ui.glass.AnnotationHeroCardSpec(
                            key = tileHeroKey,
                            cardBgColor = tileActiveBg,
                            cardBorderColor = tileActiveBorder,
                            showBorder = true,
                            cornerDp = 13.dp,
                            centerContentVertically = true,
                            renderContent = {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(tileActiveBg, RoundedCornerShape(13.dp))
                                        .padding(horizontal = 8.dp),
                                ) {
                                    Text(
                                        text = rawTileLabel.displayAppZh(),
                                        color = accentOnGlassNow,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            },
                        )
                        rect to spec
                    } else {
                        null
                    }
                }
            }
        flipHost.resolveLiveDetailChapterCloseTarget = resolver
        onDispose {
            if (flipHost.resolveLiveDetailChapterCloseTarget === resolver) {
                flipHost.resolveLiveDetailChapterCloseTarget = null
            }
        }
    }
}

private class DetailMorphRectOutlineShape(
    private val left: Float,
    private val top: Float,
    private val right: Float,
    private val bottom: Float,
    private val cornerPx: Float,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val r = right.coerceAtLeast(left + 1f)
        val b = bottom.coerceAtLeast(top + 1f)
        val c = cornerPx.coerceIn(0f, minOf(r - left, b - top) * 0.5f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(
                left = left,
                top = top,
                right = r,
                bottom = b,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(c, c),
            ),
        )
    }
}

@Composable
private fun OnlineComicDetailHeroCoverFlightLayer(
    startRect: Rect,
    endRect: Rect,
    heroProgressProvider: () -> Float,
    auraPrimary: Color,
    isDark: Boolean,
    coverBmp: Bitmap?,
) {
    // 100% GPU-driven graphicsLayer flight: ZERO Compose recomposition or re-layout at 120Hz!
    val density = LocalDensity.current
    val endW = endRect.width.coerceAtLeast(1f)
    val endH = endRect.height.coerceAtLeast(1f)
    val endWidthDp = with(density) { endW.toDp() }
    val endHeightDp = with(density) { endH.toDp() }
    val coverShape = remember { RoundedCornerShape(16.dp) }

    Box(
        modifier = Modifier
            .size(width = endWidthDp, height = endHeightDp)
            .graphicsLayer {
                val pFlight = heroProgressProvider().coerceIn(0f, 1f)
                val curLeft = lerp(startRect.left, endRect.left, pFlight)
                val curTop = lerp(startRect.top, endRect.top, pFlight)
                val curW = lerp(startRect.width, endW, pFlight).coerceAtLeast(1f)
                val curH = lerp(startRect.height, endH, pFlight).coerceAtLeast(1f)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                translationX = curLeft
                translationY = curTop
                scaleX = curW / endW
                scaleY = curH / endH
                shadowElevation = lerp(4f, 20f, pFlight).dp.toPx()
                ambientShadowColor = auraPrimary.copy(alpha = 0.42f * pFlight)
                spotShadowColor = auraPrimary.copy(alpha = 0.46f * pFlight)
                shape = coverShape
                clip = true
            }
            .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
    ) {
        if (coverBmp != null && !coverBmp.isRecycled) {
            Image(
                bitmap = coverBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlineComicMultiShelfSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    comicTitle: String,
    comicMeta: String,
    coverBitmap: Bitmap?,
    auraColor: Color,
    palette: AppPalette,
    backdrop: io.github.itshedimisawi.vitro.GlassBackdrop?,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    existingBook: BookEntry?,
    onCreateShelf: (String) -> Unit,
    onConfirm: (includeDefaultShelf: Boolean, customShelves: Set<String>) -> Unit,
) {
    val isDark = !palette.isLight
    val haptics = LocalHapticFeedback.current
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val primarySolidBg = if (palette.isLight) palette.primary else lerpColor(palette.primary, Color.White, 0.10f)
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    val closeBtnBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val unselectedChipBg = if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.052f)
    val unselectedChipBorder = if (isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.09f)
    val selectedChipBg = accent.copy(alpha = if (isDark) 0.22f else 0.14f)
    val selectedChipBorder = accent.copy(alpha = if (isDark) 0.54f else 0.40f)

    var includeDefaultShelf by remember { mutableStateOf(true) }
    var selectedCustomShelves by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showNewShelfInput by remember { mutableStateOf(false) }
    var newShelfDraft by remember { mutableStateOf("") }
    val newShelfFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(showNewShelfInput) {
        if (showNewShelfInput) {
            kotlinx.coroutines.delay(80)
            runCatching { newShelfFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    LaunchedEffect(visible, existingBook?.id, existingBook?.shelfName, existingBook?.extraShelfNames) {
        if (visible) {
            includeDefaultShelf = true
            selectedCustomShelves = existingBook?.allCustomShelfNames ?: emptySet()
            showNewShelfInput = false
            newShelfDraft = ""
        }
    }

    val customShelfList = remember(availableShelves, selectedCustomShelves) {
        (availableShelves + selectedCustomShelves)
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
            .distinct()
    }
    val selectedTotalCount = (if (includeDefaultShelf) 1 else 0) + selectedCustomShelves.size
    val isRemovingFromShelf = existingBook != null && selectedTotalCount == 0
    val canConfirm = selectedTotalCount > 0 || existingBook != null

    // Smoked Obsidian / Milky Frosted Liquid Glass tint (crisp readability + live Vitro blur, ZERO dirty grey!)
    val smokedSheetTint = remember(isDark, auraColor) {
        if (isDark) {
            lerpColor(Color(0xFF0E111A), auraColor, 0.08f).copy(alpha = 0.86f)
        } else {
            lerpColor(Color(0xFFF7F8FC), auraColor, 0.04f).copy(alpha = 0.88f)
        }
    }

    InWindowVitroBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 92f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 20.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
        tintOverride = smokedSheetTint,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f))
                .imePadding(),
        ) {
            // Apple iOS 26 3-Part Header: true geometric center title (`ShelfDialogs.kt:2754-2831`)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(34.dp)
                        .glassPressable(
                            onClick = onDismiss,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = isDark,
                        )
                        .clip(CircleShape)
                        .background(closeBtnBg),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = palette.text,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = "加入书架",
                    color = palette.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onConfirm(includeDefaultShelf, selectedCustomShelves)
                            },
                            enabled = canConfirm,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = isDark,
                        )
                        .clip(CircleShape)
                        .background(
                            when {
                                isRemovingFromShelf -> Color(0xFFEF4444)
                                canConfirm -> primarySolidBg
                                else -> closeBtnBg
                            },
                        )
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = if (isRemovingFromShelf) "移出" else "保存",
                        color = if (canConfirm) Color.White else palette.muted,
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Compact Cover Preview Strip (Zero box-in-box, matching Shelf's Book Meta / Merge Series sheet!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 64.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(9.dp),
                            ambientColor = auraColor.copy(alpha = 0.36f),
                            spotColor = auraColor.copy(alpha = 0.40f),
                        )
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isDark) Color(0xFF232734) else Color(0xFFE7EAF2))
                        .border(0.7.dp, Color.White.copy(alpha = if (isDark) 0.22f else 0.55f), RoundedCornerShape(9.dp)),
                ) {
                    if (coverBitmap != null && !coverBitmap.isRecycled) {
                        Image(
                            bitmap = coverBitmap.asImageBitmap(),
                            contentDescription = comicTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = palette.muted.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.Center),
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = comicTitle,
                        color = palette.text,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (comicMeta.isNotBlank()) {
                        Text(
                            text = comicMeta,
                            color = palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = when {
                            isRemovingFromShelf -> "点击右上角「移出」可从书架移除"
                            selectedTotalCount > 0 -> "已选 $selectedTotalCount 个书架"
                            else -> "请选择至少一个书架"
                        },
                        color = if (isRemovingFromShelf) Color(0xFFEF4444) else accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = dividerColor)
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "选择要放入的书架",
                color = palette.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Scheme 1A: Open-Canvas FlowRow Liquid Glass Capsule Chips (ZERO ugly dark boxes!)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                ShelfCapsuleChip(
                    title = "默认书架",
                    count = libraryBooks.size,
                    checked = includeDefaultShelf,
                    accent = accent,
                    selectedBg = selectedChipBg,
                    selectedBorder = selectedChipBorder,
                    unselectedBg = unselectedChipBg,
                    unselectedBorder = unselectedChipBorder,
                    palette = palette,
                    onToggle = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        includeDefaultShelf = !includeDefaultShelf
                    },
                )
                customShelfList.forEach { shelfName ->
                    val isChecked = shelfName in selectedCustomShelves
                    val count = remember(libraryBooks, shelfName) {
                        libraryBooks.count { it.belongsToCustomShelf(shelfName) }
                    }
                    ShelfCapsuleChip(
                        title = shelfName,
                        count = count,
                        checked = isChecked,
                        accent = accent,
                        selectedBg = selectedChipBg,
                        selectedBorder = selectedChipBorder,
                        unselectedBg = unselectedChipBg,
                        unselectedBorder = unselectedChipBorder,
                        palette = palette,
                        onToggle = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedCustomShelves = if (isChecked) {
                                selectedCustomShelves - shelfName
                            } else {
                                selectedCustomShelves + shelfName
                            }
                        },
                    )
                }
                if (!showNewShelfInput) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showNewShelfInput = true
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .border(1.dp, selectedChipBorder, CircleShape)
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "新建书架",
                            color = accent,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Inline 48dp Frosted Input Slot when "+ 新建书架" is tapped (smooth animated height transition!)
            AnimatedVisibility(
                visible = showNewShelfInput,
                enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.84f, stiffness = 440f)),
                exit = fadeOut(tween(130)) + shrinkVertically(spring(dampingRatio = 0.88f, stiffness = 480f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDark) Color.White.copy(alpha = 0.088f) else Color.Black.copy(alpha = 0.055f))
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (newShelfDraft.isEmpty()) {
                                Text(
                                    text = "输入新书架名称",
                                    color = palette.muted.copy(alpha = 0.7f),
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = newShelfDraft,
                                onValueChange = { newShelfDraft = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val clean = newShelfDraft.trim()
                                        if (clean.isNotEmpty() && clean != DEFAULT_SHELF_NAME) {
                                            onCreateShelf(clean)
                                            selectedCustomShelves = selectedCustomShelves + clean
                                            newShelfDraft = ""
                                            showNewShelfInput = false
                                        }
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(newShelfFocusRequester),
                            )
                        }
                        if (newShelfDraft.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { newShelfDraft = "" },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清空",
                                    tint = palette.text.copy(alpha = 0.56f),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                    val canCreate = newShelfDraft.trim().let { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(48.dp)
                            .glassPressable(
                                onClick = {
                                    val clean = newShelfDraft.trim()
                                    if (clean.isNotEmpty() && clean != DEFAULT_SHELF_NAME) {
                                        onCreateShelf(clean)
                                        selectedCustomShelves = selectedCustomShelves + clean
                                        newShelfDraft = ""
                                        showNewShelfInput = false
                                    }
                                },
                                enabled = canCreate,
                                shape = RoundedCornerShape(16.dp),
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (canCreate) primarySolidBg else closeBtnBg)
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "创建",
                            color = if (canCreate) Color.White else palette.muted,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ShelfCapsuleChip(
    title: String,
    count: Int,
    checked: Boolean,
    accent: Color,
    selectedBg: Color,
    selectedBorder: Color,
    unselectedBg: Color,
    unselectedBorder: Color,
    palette: AppPalette,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .height(40.dp)
            .glassPressable(
                onClick = onToggle,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !palette.isLight,
            )
            .clip(CircleShape)
            .background(if (checked) selectedBg else unselectedBg, CircleShape)
            .border(
                width = if (checked) 1.1.dp else 0.85.dp,
                color = if (checked) selectedBorder else unselectedBorder,
                shape = CircleShape,
            )
            .padding(horizontal = 14.dp),
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = title,
            color = if (checked) accent else palette.text,
            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                13.5.sp,
                if (checked) FontWeight.Bold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Text(
            text = "$count",
            color = if (checked) accent.copy(alpha = 0.78f) else palette.muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * Standalone full-screen Apple iOS 26 Liquid Glass Comments Page (`zIndex = 90f` above Detail Page).
 * Opaque canvas (`palette.unifiedCanvasBackground`) with floating `vitroInteractiveCard` `[ ← ]` / `[ ↻ ]` orbs,
 * smooth horizontal slide transition, and ZERO background bleed-through!
 */
@Composable
private fun OnlineComicCommentsFullScreenPage(
    visible: Boolean,
    onDismiss: () -> Unit,
    comicTitle: String,
    sourceKey: String,
    comicId: String,
    repo: VeneraSourceRepository,
    palette: AppPalette,
) {
    val host = LocalRootModalHost.current
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val glassDarkTheme = !palette.isLight
    val token = remember { Any() }

    val slideProgress = remember { Animatable(if (visible) 1f else 0f) }
    var keepMounted by remember { mutableStateOf(visible) }

    LaunchedEffect(visible, powerSave) {
        if (visible) {
            keepMounted = true
            if (powerSave) {
                slideProgress.snapTo(1f)
            } else {
                slideProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f, visibilityThreshold = 0.001f),
                )
            }
        } else {
            if (powerSave) {
                slideProgress.snapTo(0f)
            } else {
                slideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                )
            }
            keepMounted = false
        }
    }

    val shouldMount = visible || keepMounted

    if (host != null) {
        SideEffect {
            if (shouldMount) {
                host.upsert(
                    token = token,
                    zIndex = 90f,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                ) {
                    OnlineComicCommentsPageContent(
                        visible = visible,
                        slideProgress = slideProgress.value,
                        onDismiss = onDismiss,
                        comicTitle = comicTitle,
                        sourceKey = sourceKey,
                        comicId = comicId,
                        repo = repo,
                        palette = palette,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
    } else if (shouldMount) {
        OnlineComicCommentsPageContent(
            visible = visible,
            slideProgress = slideProgress.value,
            onDismiss = onDismiss,
            comicTitle = comicTitle,
            sourceKey = sourceKey,
            comicId = comicId,
            repo = repo,
            palette = palette,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlineComicCommentsPageContent(
    visible: Boolean,
    slideProgress: Float,
    onDismiss: () -> Unit,
    comicTitle: String,
    sourceKey: String,
    comicId: String,
    repo: VeneraSourceRepository,
    palette: AppPalette,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val commentsBackdrop = rememberGlassBackdrop()
    val effectiveBackdrop = if (useRealtimeBackdrop) commentsBackdrop else null
    val isDark = !palette.isLight
    val canvasBg = palette.unifiedCanvasBackground
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = visible) {
        onDismiss()
    }

    var loading by remember(sourceKey, comicId) { mutableStateOf(false) }
    var loadingMore by remember(sourceKey, comicId) { mutableStateOf(false) }
    var supported by remember(sourceKey, comicId) { mutableStateOf(true) }
    var errorMsg by remember(sourceKey, comicId) { mutableStateOf<String?>(null) }
    var comments by remember(sourceKey, comicId) { mutableStateOf<List<VeneraComicComment>>(emptyList()) }
    var page by remember(sourceKey, comicId) { mutableIntStateOf(1) }
    var maxPage by remember(sourceKey, comicId) { mutableIntStateOf(1) }
    var loadedOnce by remember(sourceKey, comicId) { mutableStateOf(false) }

    fun fetchPage(targetPage: Int, append: Boolean) {
        if (append) loadingMore = true else loading = true
        errorMsg = null
        scope.launch {
            val res = repo.loadComicComments(sourceKey, comicId, page = targetPage)
            supported = res.supported
            errorMsg = res.error
            if (res.error == null) {
                comments = if (append) {
                    val existing = comments.map { it.id }.toHashSet()
                    comments + res.comments.filter { it.id !in existing }
                } else {
                    res.comments
                }
                page = targetPage
                maxPage = res.maxPage ?: targetPage
            }
            loadedOnce = true
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(visible, sourceKey, comicId) {
        if (visible && !loadedOnce) {
            fetchPage(1, append = false)
        }
    }

    val p = slideProgress.coerceIn(0f, 1f)
    val topBarClearance = topInset + 10.dp + 44.dp + 12.dp
    val commentsListState = rememberLazyListState()
    val commentsScrolled by remember(commentsListState) {
        derivedStateOf {
            commentsListState.firstVisibleItemIndex > 0 || commentsListState.firstVisibleItemScrollOffset > 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = (1f - p) * size.width
                alpha = (p / 0.35f).coerceIn(0f, 1f)
            },
    ) {
        // Layer 1: Full-screen opaque canvas captured by commentsBackdrop (glassBackdrop BEFORE background!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(commentsBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            when {
                loading && comments.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                !supported -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                    ) {
                        Text(
                            text = "当前书源暂不支持评论",
                            color = palette.muted,
                            fontSize = 14.sp,
                        )
                    }
                }

                errorMsg != null && comments.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                    ) {
                        Text(
                            text = errorMsg ?: "评论加载失败",
                            color = palette.muted,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(36.dp)
                                .glassPressable(
                                    onClick = { fetchPage(1, append = false) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                )
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f))
                                .padding(horizontal = 18.dp),
                        ) {
                            Text(
                                text = "重试",
                                color = accent,
                                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                            )
                        }
                    }
                }

                comments.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                    ) {
                        Text(
                            text = "暂无评论",
                            color = palette.muted,
                            fontSize = 14.sp,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = commentsListState,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            top = topBarClearance,
                            bottom = navBottom + 28.dp,
                            start = 20.dp,
                            end = 20.dp,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            items = comments,
                            key = { idx, cm -> "${cm.id}_$idx" },
                        ) { idx, cm ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 15.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = if (isDark) 0.26f else 0.15f)),
                                    ) {
                                        Text(
                                            text = cm.userName.trim().take(1).ifEmpty { "读" },
                                            color = if (palette.isLight) palette.accentText else palette.primarySoft,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = cm.userName,
                                        color = palette.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!cm.time.isNullOrBlank()) {
                                        Text(
                                            text = formatComicCommentTime(cm.time),
                                            color = palette.muted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(7.dp))
                                Text(
                                    text = cm.content,
                                    color = palette.text.copy(alpha = 0.92f),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    modifier = Modifier.padding(start = 40.dp),
                                )
                                val footerMeta = buildList {
                                    if (cm.score != null && cm.score > 0) add("♥ ${cm.score}")
                                    if (cm.replyCount != null && cm.replyCount > 0) add("${cm.replyCount} 条回复")
                                }.joinToString("  ·  ")
                                if (footerMeta.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = footerMeta,
                                        color = palette.muted,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(start = 40.dp),
                                    )
                                }
                            }
                            if (idx < comments.lastIndex) {
                                HorizontalDivider(color = dividerColor)
                            }
                        }
                        if (page < maxPage) {
                            item(key = "load_more_comments") {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                ) {
                                    if (loadingMore) {
                                        CircularProgressIndicator(
                                            color = accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .height(36.dp)
                                                .glassPressable(
                                                    onClick = { fetchPage(page + 1, append = true) },
                                                    shape = CircleShape,
                                                    tier = GlassPressTier.CapsuleItem,
                                                    isDarkSurface = isDark,
                                                )
                                                .padding(horizontal = 16.dp),
                                        ) {
                                            Text(
                                                text = "加载更多评论",
                                                color = if (palette.isLight) palette.accentText else palette.primarySoft,
                                                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Soft top scroll feather veil behind floating header orbs (only when scrolled, 1:1 Shelf!)
            if (commentsScrolled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topBarClearance + 14.dp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to canvasBg,
                                0.62f to canvasBg.copy(alpha = 0.90f),
                                1.0f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        // Layer 2: Floating Real Liquid Glass Top Bar (1:1 SettingsAboutSubPage & Detail Page Orbs!)
        val topOrbTint = if (palette.isLight) {
            Color.White.copy(alpha = 0.56f)
        } else {
            Color(0xFF1A1420).copy(alpha = 0.52f)
        }
        val topOrbIconTint = if (palette.isLight) Color(0xFF1D1721) else Color.White
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "返回" }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = effectiveBackdrop,
                        disableVitroBackdrop = effectiveBackdrop == null,
                        tintOverride = topOrbTint,
                        showFloatingCapsuleChrome = true,
                        verticalOnly = false,
                        maxPullDp = 14.dp,
                        pressScaleTarget = 1.12f,
                        onClick = onDismiss,
                    ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = topOrbIconTint,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (comments.isNotEmpty()) "评论 · ${comments.size}" else "评论",
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (comicTitle.isNotBlank()) {
                    Text(
                        text = comicTitle,
                        color = palette.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right balance spacer (keeps title optically dead-center, NO redundant refresh button!)
            Spacer(modifier = Modifier.size(44.dp))
        }
    }
}

/**
 * Scheme A: 3×4 Chapter Pill Shimmer Skeleton matching the exact `41.dp` / `13.dp`-radius chapter pill grid.
 */
@Composable
private fun OnlineComicChapterShimmerGrid(
    isDark: Boolean,
    powerSave: Boolean,
    animateShimmer: Boolean = !powerSave,
) {
    val baseBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    val shimmerHi = if (isDark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.72f)
    // Read animated phase ONLY inside drawBehind (never in composition) and pause during Hero flight
    // so Vitro detailBackdrop is NEVER invalidated at 144Hz while the card is expanding!
    val phaseState = if (!animateShimmer || powerSave) {
        null
    } else {
        val infinite = rememberInfiniteTransition(label = "chapterPillShimmer")
        infinite.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1220, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "chapterPillShimmerPhase",
        )
    }
    val pillShape = remember { RoundedCornerShape(13.dp) }
    Column(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        repeat(4) { rowIdx ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                repeat(3) { colIdx ->
                    val staggerShift = (rowIdx * 0.08f + colIdx * 0.12f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(41.dp)
                            .clip(pillShape)
                            .drawBehind {
                                drawRect(baseBg)
                                val p = phaseState?.value
                                if (p != null) {
                                    val w = size.width.coerceAtLeast(1f)
                                    val sx = w * (p - staggerShift) - w * 0.5f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(Color.Transparent, shimmerHi, Color.Transparent),
                                            start = Offset(sx, 0f),
                                            end = Offset(sx + w, size.height),
                                        ),
                                    )
                                }
                            }
                            .border(0.65.dp, rimColor, pillShape),
                    )
                }
            }
        }
    }
}

/**
 * Inline open-canvas `吐槽` tab rendered directly in the lower half of [OnlineComicDetailFullScreenContent].
 */
@Composable
private fun OnlineComicInlineCommentsSection(
    sourceKey: String,
    repo: VeneraSourceRepository,
    comments: List<VeneraComicComment>,
    loading: Boolean,
    loadingMore: Boolean,
    errorMsg: String?,
    hasMore: Boolean,
    palette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    powerSave: Boolean,
    dividerColor: Color,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        when {
            loading && comments.isEmpty() -> {
                val baseBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color.Black.copy(alpha = 0.055f)
                val shimmerHi = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
                val phaseState = if (powerSave) {
                    null
                } else {
                    val infinite = rememberInfiniteTransition(label = "commentsShimmer")
                    infinite.animateFloat(
                        initialValue = -0.5f,
                        targetValue = 1.5f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1260, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "commentsShimmerPhase",
                    )
                }
                repeat(3) { idx ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(baseBg),
                            )
                            Box(
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(13.dp)
                                    .clip(CircleShape)
                                    .drawBehind {
                                        drawRect(baseBg)
                                        val p = phaseState?.value
                                        if (p != null) {
                                            val w = size.width.coerceAtLeast(1f)
                                            val sx = w * (p - idx * 0.12f) - w * 0.5f
                                            drawRect(
                                                brush = Brush.linearGradient(
                                                    listOf(Color.Transparent, shimmerHi, Color.Transparent),
                                                    start = Offset(sx, 0f),
                                                    end = Offset(sx + w, size.height),
                                                ),
                                            )
                                        }
                                    },
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .fillMaxWidth(0.92f)
                                .height(13.dp)
                                .clip(CircleShape)
                                .background(baseBg),
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .fillMaxWidth(0.64f)
                                .height(13.dp)
                                .clip(CircleShape)
                                .background(baseBg),
                        )
                    }
                    if (idx < 2) HorizontalDivider(color = dividerColor)
                }
            }

            errorMsg != null && comments.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                ) {
                    Text(
                        text = errorMsg,
                        color = palette.muted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(34.dp)
                            .glassPressable(
                                onClick = onRetry,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .background(accent.copy(alpha = if (isDark) 0.22f else 0.14f))
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "重试",
                            color = accentOnGlass,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            comments.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                ) {
                    Text(
                        text = "暂无吐槽",
                        color = palette.muted,
                        fontSize = 13.5.sp,
                    )
                }
            }

            else -> {
                comments.forEachIndexed { idx, cm ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val avatarUrl = cm.avatar?.trim().orEmpty()
                            val cachedAvatar = remember(sourceKey, avatarUrl) {
                                if (avatarUrl.isNotEmpty()) repo.getCachedCoverBitmap(sourceKey, avatarUrl) else null
                            }
                            var loadedAvatar by remember(sourceKey, avatarUrl) { mutableStateOf(cachedAvatar) }
                            LaunchedEffect(sourceKey, avatarUrl) {
                                if (avatarUrl.isNotEmpty() && loadedAvatar == null) {
                                    loadedAvatar = repo.loadCoverBitmap(sourceKey, avatarUrl)
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f)),
                            ) {
                                val bmp = loadedAvatar
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = cm.userName.trim().take(1).ifEmpty { "读" },
                                        color = accentOnGlass,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = cm.userName.displayAppZh(),
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!cm.time.isNullOrBlank()) {
                                Text(
                                    text = formatComicCommentTime(cm.time),
                                    color = palette.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cm.content.displayAppZh(),
                            color = palette.text.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(start = 38.dp),
                        )
                        val footerMeta = buildList {
                            if (cm.score != null && cm.score > 0) add("♥ ${cm.score}")
                            if (cm.replyCount != null && cm.replyCount > 0) add("${cm.replyCount} 条回复")
                        }.joinToString("  ·  ")
                        if (footerMeta.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = footerMeta,
                                color = palette.muted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(start = 38.dp),
                            )
                        }
                    }
                    if (idx < comments.lastIndex) {
                        HorizontalDivider(color = dividerColor)
                    }
                }
                if (hasMore) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 6.dp),
                    ) {
                        if (loadingMore) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(34.dp)
                                    .glassPressable(
                                        onClick = onLoadMore,
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (isDark) 0.20f else 0.12f))
                                    .padding(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = "加载更多吐槽",
                                    color = accentOnGlass,
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(12.5.sp, FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Cleans ISO-8601 comment timestamps (e.g. `2026-03-13T02:27:33Z` -> `2026-03-13 02:27`).
 */
private fun formatComicCommentTime(raw: String): String {
    val trimmed = raw.trim()
    val iso = Regex("""^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})(?::\d{2})?(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?$""")
        .matchEntire(trimmed)
    if (iso != null) {
        return "${iso.groupValues[1]} ${iso.groupValues[2]}"
    }
    return trimmed
}

