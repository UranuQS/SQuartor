package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.zIndex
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

internal val SAFE_COMIC_ID_REGEX = Regex("[^a-zA-Z0-9._-]")

internal data class ActiveOnlineComicLaunch(
    val summary: VeneraComicSummary,
    val originRect: Rect,
    val initialCoverBitmap: Bitmap?,
    val skipOpenHeroAnimation: Boolean = false,
    val originContainerRect: Rect? = null,
    val launchedOverReader: Boolean = false,
    /** Library card id whose resting cover must stay hidden for the whole open/close flight. */
    val sourceBookId: String? = null,
    /** Source slot kind (e.g. ReadingNowHero / ShelfList / ShelfGrid3) so landing corner & glow match 1:1. */
    val sourceSlotKind: HeroLandingSlotKind = HeroLandingSlotKind.Other,
    /** Unique monotonic launch id so re-tapping the same comic mid-close interrupts and reopens cleanly. */
    val launchId: Long = System.nanoTime(),
    /** Reclaimed mid-air progress when re-tapping a comic currently flying in the retiring pool. */
    val initialProgress: Float = 0f,
    /** Reclaimed mid-air velocity when re-tapping a comic currently flying in the retiring pool. */
    val initialVelocity: Float = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
    /** Non-null when reusing this unified Detail Page for an Online Light Novel (UI_DESIGN_SPEC §10). */
    val novelSummary: com.squartor.reader.novel.OnlineNovelSummary? = null,
    /** Whether the coverless list row has an adjacent divider above it (false for the very top row idx == 0). */
    val hasCoverlessTopDivider: Boolean = true,
    /** Whether the coverless list row has a divider below it (false for the final row). */
    val hasCoverlessBottomDivider: Boolean = true,
    /** True when launched from a coverless text-only list row (always uses vertical curtain morph). */
    val isCoverlessRowLaunch: Boolean = false,
    /** Mirrors [OnlineNovelTextOnlyListRow]'s `showSourceBadge` so landing preview matches 1:1. */
    val showCoverlessSourceBadge: Boolean = false,
    /** Fixed row height when launched from vertical snap pager so preview centers vertically 1:1. */
    val coverlessSlotHeightDp: androidx.compose.ui.unit.Dp? = null,
    /** Bottom Y (px) of the floating top chrome / search bar for smooth landing clip when partially scrolled behind chrome. */
    val topChromeClearancePx: Float = 0f,
) {
    val isLightNovel: Boolean get() = novelSummary != null
}

/**
 * Snapshot of the currently active/closing Online Comic Detail Hero card, handed off to
 * [HomeSearchFlipHost.spawnRetiringDetailFlight] when the user taps a different comic mid-close
 * so the old comic continues landing smoothly in parallel while the new comic launches immediately.
 */
internal data class LiveOnlineComicDetailFlightSnapshot(
    val summaryKey: String,
    val sourceBookId: String?,
    val sourceSlotKind: HeroLandingSlotKind = HeroLandingSlotKind.Other,
    val originRect: Rect,
    val startCornerPx: Float,
    val coverBitmap: Bitmap?,
    val canvasBgColor: Color,
    val auraPrimary: Color,
    val slotAmbientColor: Color = auraPrimary,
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
    val sourceSlotKind: HeroLandingSlotKind = HeroLandingSlotKind.Other,
    val originRect: Rect,
    val startCornerPx: Float,
    val coverBitmap: Bitmap?,
    val canvasBgColor: Color,
    val auraPrimary: Color,
    val slotAmbientColor: Color = auraPrimary,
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
            val retiringSlotShadow = remember(flight.sourceSlotKind, flight.isDark, flight.slotAmbientColor) {
                resolveHeroSlotShadowConfig(
                    slotKind = flight.sourceSlotKind,
                    isLight = !flight.isDark,
                    readingNowAmbientColor = flight.slotAmbientColor,
                )
            }
            val retiringSlotElevPx = with(density) { retiringSlotShadow.elevationDp.dp.toPx() }
            val retiringSlotTint = if (retiringSlotElevPx >= 0.5f) retiringSlotShadow.tint else Color.Transparent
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

                        // 1. Prebaked 9-patch outer drop shadow (smoothly blends into ReadingNowHero colored glow!)
                        val riseBlend = heroFlightSmoothstep01((t - 0.10f) / 0.22f)
                        val fullScreenFade = 1f - heroFlightSmoothstep01((t - 0.86f) / 0.12f)
                        val elevPx = heroFlightLerpFloat(retiringSlotElevPx, maxElevationPx, riseBlend) * fullScreenFade
                        val curShadowTint = androidx.compose.ui.graphics.lerp(retiringSlotTint, shadowTint, riseBlend)
                        val shadowAlpha = resolveHeroShadowVisibility(elevPx)
                        if (elevPx > 0.1f && shadowAlpha > 0.004f) {
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = left,
                                top = top,
                                width = bounds.width,
                                height = bounds.height,
                                spreadPx = elevPx * HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER,
                                tint = curShadowTint,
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

internal const val CHAPTER_RANGE_SIZE = 50

/**
 * Progress-bound crossfade curves for Online Comic Detail Hero transitions (100% locked to the
 * critical-damped HeroMotionSpec spring — zero desynced wall-clock timers, zero giant cover swap).
 * - Open (`0 -> 1`): cover dissolves early (`0.02 -> 0.40`) while Detail emerges smoothly (`0.04 -> 0.50`).
 * - Close (`1 -> 0`): Detail dissolves smoothly (`0.80 -> 0.18`) while cover materializes (`0.58 -> 0.10`)
 *   only after the card has already shrunk down toward slot proportions.
 */
internal fun computeOnlineComicDetailAlpha(
    p: Float,
    closing: Boolean,
    closeEntryReveal: Float,
): Float {
    val c = p.coerceIn(0f, 1f)
    return if (!closing) {
        // Broad smooth overlap across flight (0.10 -> 0.66) eliminates 1-frame mid-air hard cuts.
        heroFlightSmoothstep01(((c - 0.10f) / 0.56f).coerceIn(0f, 1f))
    } else {
        heroFlightSmoothstep01(((c - 0.22f) / 0.68f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
    }
}

internal fun computeOnlineComicCoverOverlayAlpha(
    p: Float,
    closing: Boolean,
): Float {
    val c = p.coerceIn(0f, 1f)
    return if (!closing) {
        1f - heroFlightSmoothstep01(((c - 0.06f) / 0.50f).coerceIn(0f, 1f))
    } else {
        1f - heroFlightSmoothstep01(((c - 0.14f) / 0.54f).coerceIn(0f, 1f))
    }
}

/**
 * Progress-bound inner content crossfade for coverless full-width vertical-stretch morphs:
 * The outer stretching curtain and its solid top/bottom boundary hairlines stay strictly `alpha = 1f`;
 * ONLY the inner row preview and Detail page crossfade cleanly inside the curtain.
 */
internal fun computeCoverlessRowPreviewAlpha(
    p: Float,
    closing: Boolean,
): Float {
    val c = p.coerceIn(0f, 1f)
    return if (!closing) {
        1f - heroFlightSmoothstep01(((c - 0.02f) / 0.28f).coerceIn(0f, 1f))
    } else {
        1f - heroFlightSmoothstep01(((c - 0.08f) / 0.37f).coerceIn(0f, 1f))
    }
}

internal fun computeCoverlessDetailContentAlpha(
    p: Float,
    closing: Boolean,
    closeEntryReveal: Float,
): Float {
    val c = p.coerceIn(0f, 1f)
    return if (!closing) {
        heroFlightSmoothstep01(((c - 0.12f) / 0.40f).coerceIn(0f, 1f))
    } else {
        heroFlightSmoothstep01(((c - 0.25f) / 0.60f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
    }
}

/**
 * Computes the clipped top edge (in root px) of the vertical-stretch curtain for coverless rows.
 * - For normal rows sitting below the floating top chrome / search bar (`startTop >= topChromeClearancePx`),
 *   returns the exact linear `lerp(startTop, 0f, p)`.
 * - For rows partially scrolled behind the top chrome / search bar (`startTop < topChromeClearancePx`),
 *   smoothly clips the landing top edge to `minOf(startBottom, topChromeClearancePx)` so the closing
 *   curtain never overlaps the search bar and pops behind it on unmount.
 */
internal fun computeCoverlessCurtainTopPx(
    startTop: Float,
    startBottom: Float,
    progress: Float,
    topChromeClearancePx: Float,
): Float {
    val p = progress.coerceIn(0f, 1f)
    val naturalTop = lerp(startTop, 0f, p)
    if (topChromeClearancePx <= 1f || startTop >= topChromeClearancePx) {
        return naturalTop
    }
    val landingClipTop = minOf(startBottom, topChromeClearancePx)
    val chromeCurtainTop = lerp(
        landingClipTop,
        0f,
        heroFlightSmoothstep01((p / 0.42f).coerceIn(0f, 1f)),
    )
    return maxOf(naturalTop, chromeCurtainTop)
}

/**
 * Tiny pre-blurred header backdrop cache (72px max dim + 2-pass box blur, <1.5ms once on Default):
 * eliminates the 13.5ms/frame live 30dp GPU RenderEffect blur cost during 144Hz Hero scaling while
 * producing an identical, seam-free frosted cover header aura.
 */
internal object OnlineComicDetailsMemoryCache {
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
        val maxDim = 144
        val scale = maxDim.toFloat() / maxOf(readable.width, readable.height).coerceAtLeast(1)
        val w = (readable.width * scale).roundToInt().coerceIn(36, maxDim)
        val h = (readable.height * scale).roundToInt().coerceIn(36, maxDim)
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
        // 2-pass separable box blur (radius=4 on 144px ≈ 12-14dp on 1080px, soft frosted cover detail with zero seam)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, w, h, 4)
            boxBlurVertical(temp, pixels, w, h, 4)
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

internal fun BookEntry.toOnlineNovelSummary(): com.squartor.reader.novel.OnlineNovelSummary? {
    val meta = remoteNovelMeta ?: return null
    return com.squartor.reader.novel.OnlineNovelSummary(
        sourceUrl = meta.sourceUrl,
        sourceName = meta.sourceName,
        bookUrl = meta.bookUrl,
        title = title,
        author = author,
        coverUrl = meta.coverUrl,
        intro = meta.description,
        tags = meta.tags,
        lastChapter = meta.lastChapter,
    )
}

internal data class ComicChapterGroup(
    val id: String,
    val label: String,
    val chapters: List<VeneraComicChapter>,
)

internal val VOLUME_CHAPTER_PATTERN = Regex(
    """(第?\s*\d+\s*卷|卷\s*\d+|vol\.?\s*\d+|volume\s*\d+|单行本|單行本|全一册|全一冊|番外卷)""",
    RegexOption.IGNORE_CASE,
)

/**
 * Scheme 2A: Automatically detects mixed Volume (`卷01~卷35`) + Episode (`33 / 150 / 182~189`) chapters
 * and splits them cleanly into `单行本` & `连载话` tabs. If a comic only contains one type, returns a single group.
 */
internal fun partitionComicChapters(chapters: List<VeneraComicChapter>): List<ComicChapterGroup> {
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
            ComicChapterGroup(id = "volumes", label = "单行本", chapters = volumes),
            ComicChapterGroup(id = "episodes", label = "连载话", chapters = episodes),
        )
    }
    return listOf(ComicChapterGroup(id = "all", label = "全部", chapters = chapters))
}

internal fun compactChapterRangeEndpoint(title: String, fallbackIndex: Int): String {
    val clean = title.trim()
        .replace(Regex("""^(第\s*)"""), "")
        .replace(Regex("""\s*(话|話|章|回)$"""), "")
        .trim()
    if (clean.isEmpty()) return "${fallbackIndex + 1}"
    val firstToken = clean.split(Regex("""[\s:：\-—/]+""")).firstOrNull { it.isNotBlank() } ?: clean
    return if (firstToken.length <= 6) firstToken else firstToken.take(5) + "…"
}
