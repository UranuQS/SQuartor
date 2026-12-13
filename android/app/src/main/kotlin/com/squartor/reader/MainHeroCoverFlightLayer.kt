package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.reader.PREDICTED_COVER_TARGET_SENTINEL
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.computeFixedLayoutPagedCardRect
import com.squartor.reader.ui.reader.computeReaderPaginationMetrics
import com.squartor.reader.ui.reader.decodeReaderImageBitmap
import com.squartor.reader.ui.reader.predictInitialCoverTargetForPage0
import com.squartor.reader.ui.reader.resolveSingleCoverTargetOnPage
import com.squartor.reader.ui.screens.BookCoverFrame
import com.squartor.reader.ui.screens.CoverBitmapCache
import com.squartor.reader.ui.screens.TypographicCoverPlaceholder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun heroFlightLerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun heroFlightSmoothstep01(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal const val HERO_GEOMETRY_SIZE = 19

/** HeroFrameGeometry.data 的槽位定义（全部为 root 坐标 px）。 */
internal object HeroGeo {
    const val COVER_LEFT = 0
    const val COVER_TOP = 1
    const val COVER_W = 2
    const val COVER_H = 3
    const val COVER_CORNER = 4
    const val COVER_SCALE = 5
    const val BLEND = 6
    const val CARD_LEFT = 7
    const val CARD_TOP = 8
    const val CARD_W = 9
    const val CARD_H = 10
    const val CARD_CORNER = 11
    const val PAPER = 12
    const val HOST_LEFT = 13
    const val HOST_TOP = 14
    const val HOST_W = 15
    const val HOST_H = 16
    const val HOST_CORNER = 17
    const val START_W = 18
}

private const val HERO_GEOMETRY_MAX_AGE_NANOS = 3_000_000L

/**
 * 单帧几何缓存：Hero 在同一帧内被 [0.8]/[0.9]/卡片裁切/阅读器/封面/[2.5] 多处读取，输入（动画值/靶点矩形/关书标志）不变且距上次计算 < 3ms
 * 时直接复用上一次结果，避免重复 resolveLiveStartRect(LayoutCoordinates 向上求根) + computeHeroCardSize 等每帧多次重算与对象分配。
 */
internal class HeroFrameGeometry {
    val data = FloatArray(HERO_GEOMETRY_SIZE)
    var hasSeamless = false
        private set
    private var valid = false
    private var tx = 0f
    private var ty = 0f
    private var blend = 0f
    private var retarget = 0f
    private var revealT = 0f
    private var closing = false
    private var targetRect: Rect? = null
    private var stampNanos = 0L

    fun isFresh(
        tx: Float,
        ty: Float,
        blend: Float,
        retarget: Float,
        revealT: Float,
        closing: Boolean,
        targetRect: Rect?,
        nowNanos: Long,
    ): Boolean = valid &&
        this.tx == tx &&
        this.ty == ty &&
        this.blend == blend &&
        this.retarget == retarget &&
        this.revealT == revealT &&
        this.closing == closing &&
        this.targetRect === targetRect &&
        (nowNanos - stampNanos) in 0..HERO_GEOMETRY_MAX_AGE_NANOS

    fun stamp(
        tx: Float,
        ty: Float,
        blend: Float,
        retarget: Float,
        revealT: Float,
        closing: Boolean,
        targetRect: Rect?,
        nowNanos: Long,
        hasSeamless: Boolean,
    ) {
        this.tx = tx
        this.ty = ty
        this.blend = blend
        this.retarget = retarget
        this.revealT = revealT
        this.closing = closing
        this.targetRect = targetRect
        this.stampNanos = nowNanos
        this.hasSeamless = hasSeamless
        this.valid = true
    }
}

internal class HeroDynamicReaderBoundsShape(
    private val startRectProvider: () -> Rect,
    private val screenW: Float,
    private val screenH: Float,
    private val startCornerPxProvider: () -> Float,
    private val startBottomCornerPxProvider: () -> Float = startCornerPxProvider,
    private val endCornerPx: Float,
    private val xProgressProvider: () -> Float,
    private val yProgressProvider: () -> Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val tx = xProgressProvider().coerceIn(0f, 1f)
        val ty = yProgressProvider().coerceIn(0f, 1f)
        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
        val activeRect = startRectProvider()
        val cardSize = computeHeroCardSize(
            startW = activeRect.width,
            startH = activeRect.height,
            screenW = screenW,
            screenH = screenH,
            tx = tx,
            ty = ty,
        )
        val startCx = activeRect.left + activeRect.width * 0.5f
        val startCy = activeRect.top + activeRect.height * 0.5f
        val curCx = heroFlightLerpFloat(startCx, screenW * 0.5f, tx)
        val curCy = heroFlightLerpFloat(startCy, screenH * 0.5f, ty)
        val curW = cardSize.width
        val curH = cardSize.height
        val safeL = (curCx - curW * 0.5f).coerceIn(0f, size.width)
        val safeT = (curCy - curH * 0.5f).coerceIn(0f, size.height)
        val safeR = (curCx + curW * 0.5f).coerceIn(safeL + 1f, size.width.coerceAtLeast(safeL + 1f))
        val safeB = (curCy + curH * 0.5f).coerceIn(safeT + 1f, size.height.coerceAtLeast(safeT + 1f))
        val topCr = heroFlightLerpFloat(startCornerPxProvider(), endCornerPx, tAvg).coerceAtLeast(0f)
        val bottomCr = heroFlightLerpFloat(startBottomCornerPxProvider(), endCornerPx, tAvg).coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(safeL, safeT, safeR, safeB),
                topLeft = CornerRadius(topCr, topCr),
                topRight = CornerRadius(topCr, topCr),
                bottomRight = CornerRadius(bottomCr, bottomCr),
                bottomLeft = CornerRadius(bottomCr, bottomCr),
            ),
        )
    }
}

internal class HeroDynamicCoverRectShape(
    private val rectFiller: (FloatArray) -> Boolean,
) : Shape {
    private val scratch = FloatArray(5)

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (!rectFiller(scratch)) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val left = scratch[0].coerceIn(0f, size.width)
        val top = scratch[1].coerceIn(0f, size.height)
        val right = scratch[2].coerceIn(left + 1f, size.width.coerceAtLeast(left + 1f))
        val bottom = scratch[3].coerceIn(top + 1f, size.height.coerceAtLeast(top + 1f))
        val r = scratch[4].coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(left, top, right, bottom),
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

/**
 * Holds Frame-0 deterministic seamless cover target, eager cold-open image decode, and 2-frame handoff state.
 */
@Stable
internal class HeroSeamlessCoverFlightState(
    initialTarget: HeroCoverTarget?,
    private val seamlessSupported: Boolean = true,
) {
    var liveCoverTargetSrc by mutableStateOf(if (seamlessSupported) initialTarget?.imageSrc else null)
    var liveCoverTargetRect by mutableStateOf(if (seamlessSupported) initialTarget?.rect else null)
    var seamlessOpenAllowed by mutableStateOf(seamlessSupported && initialTarget != null)
    val seamlessBlendAnim = Animatable(if (seamlessSupported && initialTarget != null) 1f else 0f)
    val seamlessBlendReadyState = derivedStateOf { seamlessBlendAnim.value >= 0.995f }
    var liveCoverBitmapState by mutableStateOf<ImageBitmap?>(
        if (!seamlessSupported) {
            null
        } else {
            initialTarget?.imageSrc
                ?.takeIf { it != PREDICTED_COVER_TARGET_SENTINEL }
                ?.let { ReaderImageCache.getBitmap(it) }
        },
    )
    var seamlessHandedOff by mutableStateOf(false)
    var seamlessOverlayDismissed by mutableStateOf(false)

    val seamlessBlendReady: Boolean
        get() = seamlessBlendReadyState.value

    fun isSeamlessActive(isOpen: Boolean): Boolean {
        if (!seamlessSupported) return false
        val hasTarget = liveCoverTargetSrc != null && liveCoverTargetRect != null
        return if (isOpen) {
            hasTarget && seamlessOpenAllowed
        } else {
            hasTarget
        }
    }

    fun resolveLiveCoverBitmap(isOpen: Boolean): ImageBitmap? =
        if (isSeamlessActive(isOpen)) {
            liveCoverBitmapState
                ?: liveCoverTargetSrc
                    ?.takeIf { it != PREDICTED_COVER_TARGET_SENTINEL }
                    ?.let { ReaderImageCache.getBitmap(it) }
        } else {
            null
        }

    fun onHeroCoverTargetChanged(
        src: String?,
        rect: Rect?,
        isPage0Target: Boolean,
        isOpen: Boolean,
        tAvgNow: Float,
    ) {
        if (!seamlessSupported) {
            liveCoverTargetSrc = null
            liveCoverTargetRect = null
            seamlessOpenAllowed = false
            return
        }
        if (isPage0Target && src != null && rect != null && isOpen && !seamlessOpenAllowed && tAvgNow <= 0.10f) {
            seamlessOpenAllowed = true
        } else if (src == null && isOpen && seamlessOpenAllowed) {
            seamlessOpenAllowed = false
        }
        liveCoverTargetSrc = src
        liveCoverTargetRect = rect
    }
}

/**
 * Frame-0 deterministic cover-target predictor & eager cold-open decode controller:
 * - Strictly predicts Page-0 cover target synchronously at Frame 0 (`ReaderPreloadCache` hit or
 *   zero-I/O `predictInitialCoverTargetForPage0`) so Hero liftoff never kinks mid-air.
 * - Eagerly decodes target single-image page at t=0ms on cold open so `liveCoverBitmapState`
 *   resolves in mid-air instead of mutating after landing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberHeroSeamlessCoverFlightState(
    readerBook: BookEntry,
    screenW: Float,
    screenH: Float,
    rootDensity: Density,
    coverAspect: Float,
    effectiveReaderStyle: ReadingStyle,
    targetReaderThemePalette: AppPalette,
    isClosingNow: Boolean,
    readerExpandSettledState: State<Boolean>,
    readerFirstContentReadyState: State<Boolean>,
): HeroSeamlessCoverFlightState {
    val heroCoverInsetStatusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val heroCoverInsetCutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val heroCoverSafeTopDp = maxOf(heroCoverInsetStatusTop, heroCoverInsetCutoutTop)
    val heroCoverSafeBottomDp = maxOf(
        WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding(),
        12.dp,
    )
    val preloadedCoverTarget = remember(
        readerBook.id,
        readerBook.coverPath,
        readerBook.currentChapterIndex,
        readerBook.currentPage,
        screenW,
        screenH,
        coverAspect,
        effectiveReaderStyle,
        targetReaderThemePalette,
    ) {
        val targetCh = readerBook.currentChapterIndex.coerceIn(0, (readerBook.chapters.size - 1).coerceAtLeast(0))
        val targetPg = readerBook.currentPage.coerceAtLeast(0)
        val metrics = computeReaderPaginationMetrics(
            bookId = readerBook.id,
            style = effectiveReaderStyle,
            palette = targetReaderThemePalette,
            screenWidthPx = screenW.roundToInt(),
            screenHeightPx = screenH.roundToInt(),
            density = rootDensity.density,
            safeTopDp = heroCoverSafeTopDp,
            safeBottomDp = heroCoverSafeBottomDp,
        )
        val cachedPage = ReaderPreloadCache.getPages(readerBook.id, targetCh, "${metrics.signature}#0")
            ?.getOrNull(targetPg)
        // Only enter 1:1 seamless cover-to-image trajectory for true Page 0 cover pages (where the
        // shelf cover art matches the interior page art). Interior manga/illustrated pages (e.g. Ch 32)
        // have different artwork & aspect ratios than the volume cover, so they use the clean centered
        // cover showcase -> crossfade trajectory instead of cropping top/bottom into coverAspect.
        if (targetCh == 0 && targetPg == 0) {
            val fxlArchiveSource = if (readerBook.format == BookFormat.epub) {
                val localExists = readerBook.sourcePath.isNotBlank() &&
                    !readerBook.sourcePath.startsWith("content://") &&
                    java.io.File(readerBook.sourcePath).isFile
                if (localExists) readerBook.sourcePath else (readerBook.sourceUri?.takeIf { it.isNotBlank() } ?: readerBook.sourcePath)
            } else {
                ""
            }
            val fxlMeta = if (fxlArchiveSource.isNotBlank() && !fxlArchiveSource.startsWith("content://")) {
                EpubStreamEngine.getCachedFixedLayoutMetadata(fxlArchiveSource, readerBook.bookDir)
                    ?: EpubStreamEngine.inspectFixedLayout(fxlArchiveSource, readerBook.bookDir)
            } else {
                null
            }
            if (readerBook.format == BookFormat.pdf && effectiveReaderStyle.readingFlow.isPaged) {
                val pdfHeroId = "pdf-cover-${readerBook.id}"
                val pdfAspect = (com.squartor.reader.data.PdfStreamEngine.getCachedDefaultAspect(readerBook.sourcePath)
                    ?: coverAspect).coerceIn(0.45f, 1.85f)
                val pdfThumb = CoverAssetCache.getThumb(readerBook.id)
                if (pdfThumb != null && ReaderImageCache.getBitmap(pdfHeroId) == null) {
                    ReaderImageCache.putBitmap(pdfHeroId, pdfThumb)
                }
                if (ReaderImageCache.getBitmap(pdfHeroId) != null) {
                    HeroCoverTarget(
                        imageSrc = pdfHeroId,
                        rect = computeFixedLayoutPagedCardRect(
                            screenWidthPx = screenW.roundToInt(),
                            screenHeightPx = screenH.roundToInt(),
                            topPadPx = with(rootDensity) { (heroCoverSafeTopDp + 20.dp).toPx() },
                            bottomPadPx = with(rootDensity) { (heroCoverSafeBottomDp + 28.dp).toPx() },
                            horizontalPadPx = with(rootDensity) { 8.dp.toPx() },
                            pageAspect = pdfAspect,
                        ),
                        cornerRadiusDp = 3f,
                    )
                } else {
                    null
                }
            } else if (fxlMeta != null && effectiveReaderStyle.readingFlow.isPaged) {
                val fxlHeroId = "fxl-cover-${readerBook.id}"
                val pageW = fxlMeta.defaultViewportWidth.takeIf { it > 0 } ?: 1024
                val pageH = fxlMeta.defaultViewportHeight.takeIf { it > 0 } ?: 1448
                val pageAspect = (pageW.toFloat() / pageH.toFloat()).coerceIn(0.45f, 1.85f)
                val fxlThumb = CoverAssetCache.getThumb(readerBook.id)
                if (fxlThumb != null && ReaderImageCache.getBitmap(fxlHeroId) == null) {
                    ReaderImageCache.putBitmap(fxlHeroId, fxlThumb)
                }
                if (ReaderImageCache.getBitmap(fxlHeroId) != null) {
                    HeroCoverTarget(
                        imageSrc = fxlHeroId,
                        rect = computeFixedLayoutPagedCardRect(
                            screenWidthPx = screenW.roundToInt(),
                            screenHeightPx = screenH.roundToInt(),
                            topPadPx = with(rootDensity) { (heroCoverSafeTopDp + 20.dp).toPx() },
                            bottomPadPx = with(rootDensity) { (heroCoverSafeBottomDp + 28.dp).toPx() },
                            horizontalPadPx = with(rootDensity) { 8.dp.toPx() },
                            pageAspect = pageAspect,
                        ),
                        cornerRadiusDp = 3f,
                    )
                } else {
                    null
                }
            } else if (cachedPage != null) {
                resolveSingleCoverTargetOnPage(
                    chapterIndex = targetCh,
                    pageIndex = targetPg,
                    page = cachedPage,
                    horizontalMarginPx = metrics.horizontalMarginPx,
                    topMarginPx = metrics.topMarginPx,
                    contentWidthPx = metrics.contentWidthPx,
                    contentHeightPx = metrics.contentHeightPx,
                    fallbackCoverAspect = coverAspect,
                    isMangaScrollMode = com.squartor.reader.data.BookMangaDetector.isMangaBook(readerBook) &&
                        !effectiveReaderStyle.readingFlow.isPaged,
                    screenWidthPx = screenW.roundToInt(),
                )
            } else {
                predictInitialCoverTargetForPage0(
                    book = readerBook,
                    horizontalMarginPx = metrics.horizontalMarginPx,
                    topMarginPx = metrics.topMarginPx,
                    contentWidthPx = metrics.contentWidthPx,
                    contentHeightPx = metrics.contentHeightPx,
                    coverAspect = coverAspect,
                )
            }
        } else {
            null
        }
    }
    // For online web comics: if Detail Page prefetched Chapter Page 1 into RAM, enable seamless Hero zoom
    // straight into crisp Page 1 (zero blurry low-res thumbnail showcase!), with exact Frame-0 scroll target!
    val prefetchedWebComicPage1 = remember(readerBook.id, readerBook.currentChapterIndex) {
        if (readerBook.format == BookFormat.webComic) {
            val meta = readerBook.remoteComicMeta
            val targetCh = readerBook.currentChapterIndex.coerceIn(0, (readerBook.chapters.size - 1).coerceAtLeast(0))
            val epId = readerBook.chapters.getOrNull(targetCh)?.href
            if (meta != null) {
                com.squartor.reader.comic.WebComicStreamEngine
                    .getPrefetchedFirstPageBitmap(meta.sourceKey, meta.comicId, epId)
                    ?.asImageBitmap()
            } else {
                null
            }
        } else {
            null
        }
    }
    val webComicScrollFrame0Target = remember(
        readerBook.id,
        prefetchedWebComicPage1,
        effectiveReaderStyle.readingFlow.isPaged,
        screenW,
    ) {
        if (readerBook.format == BookFormat.webComic &&
            prefetchedWebComicPage1 != null &&
            !effectiveReaderStyle.readingFlow.isPaged
        ) {
            val page1Aspect = if (prefetchedWebComicPage1.height > 0) {
                (prefetchedWebComicPage1.width.toFloat() / prefetchedWebComicPage1.height.toFloat()).coerceIn(0.20f, 4.0f)
            } else {
                coverAspect.coerceIn(0.25f, 4.0f)
            }
            val fullW = screenW.coerceAtLeast(1f)
            val fullH = (fullW / page1Aspect).coerceAtLeast(1f)
            HeroCoverTarget(
                imageSrc = PREDICTED_COVER_TARGET_SENTINEL,
                rect = Rect(0f, 0f, fullW, fullH),
                cornerRadiusDp = 0f,
            )
        } else {
            null
        }
    }
    val effectiveInitialCoverTarget = preloadedCoverTarget ?: webComicScrollFrame0Target
    val seamlessSupported = readerBook.format != BookFormat.webComic || prefetchedWebComicPage1 != null
    val state = remember(readerBook.id, seamlessSupported) {
        HeroSeamlessCoverFlightState(
            initialTarget = if (seamlessSupported) effectiveInitialCoverTarget else null,
            seamlessSupported = seamlessSupported,
        ).also { s ->
            if (prefetchedWebComicPage1 != null) {
                s.liveCoverBitmapState = prefetchedWebComicPage1
            }
        }
    }

    LaunchedEffect(readerBook.id, isClosingNow, state.seamlessOpenAllowed) {
        if (!isClosingNow && state.seamlessOpenAllowed && state.seamlessBlendAnim.value < 0.999f) {
            state.seamlessBlendAnim.snapTo(1f)
        }
    }

    // Eagerly decode target single-image page at t=0ms on cold open so liveCoverBitmapState
    // is ready in mid-air (~80-110ms, while tAvg < 0.55) instead of mutating after landing.
    LaunchedEffect(readerBook.id, state.liveCoverTargetSrc, state.seamlessOpenAllowed) {
        if (!state.seamlessOpenAllowed) {
            state.liveCoverBitmapState = null
            return@LaunchedEffect
        }
        val rawSrc = state.liveCoverTargetSrc
        if (rawSrc == null) {
            state.liveCoverBitmapState = null
            return@LaunchedEffect
        }
        if (rawSrc != PREDICTED_COVER_TARGET_SENTINEL) {
            ReaderImageCache.getBitmap(rawSrc)?.let {
                state.liveCoverBitmapState = it
                return@LaunchedEffect
            }
            val decoded = withContext(Dispatchers.IO) {
                decodeReaderImageBitmap(rawSrc) { s ->
                    when {
                        s.startsWith("sq-webcomic://", ignoreCase = true) ->
                            com.squartor.reader.comic.WebComicStreamEngine.readWebComicImageBytes(s)
                        s.startsWith("sq-cbz://", ignoreCase = true) ->
                            com.squartor.reader.data.CbzStreamEngine.readCbzImageBytes(s)
                        s.startsWith("sq-mobi://", ignoreCase = true) ->
                            com.squartor.reader.data.MobiStreamEngine.readMobiImageBytes(s)
                        else -> EpubStreamEngine.readEpubImageBytes(s)
                    }
                }
            }
            if (decoded != null) {
                state.liveCoverBitmapState = decoded
            }
        } else {
            val targetCh = readerBook.currentChapterIndex.coerceIn(0, (readerBook.chapters.size - 1).coerceAtLeast(0))
            val targetPg = readerBook.currentPage.coerceAtLeast(0)
            val blocks = ReaderPreloadCache.getBlocks(readerBook.id, targetCh)
                ?: withContext(Dispatchers.IO) {
                    readBookChapterBlocksSync(readerBook, targetCh)
                }.also {
                    ReaderPreloadCache.putBlocks(readerBook.id, targetCh, it)
                }
            val candidateBlock = blocks.getOrNull(targetPg) ?: blocks.firstOrNull()
            val resolvedSrc = candidateBlock?.takeIf {
                it.kind.equals("image", ignoreCase = true) || (!it.imageSrc.isNullOrBlank() && it.text.isBlank())
            }?.let { (it.imageSrc ?: it.text).trim() }?.takeIf { it.isNotEmpty() }
            if (resolvedSrc != null) {
                // Never poison NativeStaticLayoutPager's aspectRatioCache with volume coverAspect
                // before decoding real image dimensions (prevents top/bottom crop-then-snap on manga pages).
                if (state.liveCoverTargetSrc == PREDICTED_COVER_TARGET_SENTINEL) {
                    state.liveCoverTargetSrc = resolvedSrc
                }
                val cachedBmp = ReaderImageCache.getBitmap(resolvedSrc)
                if (cachedBmp != null) {
                    state.liveCoverBitmapState = cachedBmp
                } else {
                    val decoded = withContext(Dispatchers.IO) {
                        decodeReaderImageBitmap(resolvedSrc) { s ->
                            when {
                                s.startsWith("sq-webcomic://", ignoreCase = true) ->
                                    com.squartor.reader.comic.WebComicStreamEngine.readWebComicImageBytes(s)
                                s.startsWith("sq-cbz://", ignoreCase = true) ->
                                    com.squartor.reader.data.CbzStreamEngine.readCbzImageBytes(s)
                                s.startsWith("sq-mobi://", ignoreCase = true) ->
                                    com.squartor.reader.data.MobiStreamEngine.readMobiImageBytes(s)
                                else -> EpubStreamEngine.readEpubImageBytes(s)
                            }
                        }
                    }
                    if (decoded != null) {
                        state.liveCoverBitmapState = decoded
                    }
                }
            }
        }
    }

    LaunchedEffect(
        readerBook.id,
        isClosingNow,
        state.seamlessOpenAllowed,
        state.liveCoverTargetSrc,
        state.liveCoverTargetRect,
        readerExpandSettledState.value,
        readerFirstContentReadyState.value,
        state.seamlessBlendReady,
        state.liveCoverBitmapState,
    ) {
        if (isClosingNow) {
            state.seamlessHandedOff = false
            state.seamlessOverlayDismissed = false
        } else if (
            state.seamlessOpenAllowed &&
            state.liveCoverTargetSrc != null &&
            state.liveCoverTargetSrc != PREDICTED_COVER_TARGET_SENTINEL &&
            state.liveCoverTargetRect != null &&
            readerExpandSettledState.value &&
            readerFirstContentReadyState.value &&
            state.seamlessBlendReady &&
            (state.liveCoverBitmapState != null || ReaderImageCache.getBitmap(state.liveCoverTargetSrc!!) != null)
        ) {
            if (!state.seamlessHandedOff) {
                state.seamlessHandedOff = true
                withFrameNanos { }
                withFrameNanos { }
                state.seamlessOverlayDismissed = true
            }
        }
    }

    return state
}

/**
 * Single-frame cached Hero geometry calculator: computes cover box, card bounds, paper visibility,
 * and visible host bounds once per frame into [frameGeometry] (zero heap allocation).
 * Returns whether seamless cover-to-image trajectory is active.
 */
internal fun computeHeroCoverBoxFrameState(
    out: FloatArray,
    frameGeometry: HeroFrameGeometry,
    tx: Float,
    ty: Float,
    closing: Boolean,
    isSeamlessActive: Boolean,
    targetRect: Rect?,
    seamlessBlendRaw: Float,
    retarget: Float,
    revealT: Float,
    screenW: Float,
    screenH: Float,
    fitW: Float,
    fitH: Float,
    coverAspect: Float,
    deviceCornerPx: Float,
    targetCoverCornerPx: Float,
    showcaseCornerPx: Float,
    resolveLiveStartRect: () -> Rect,
    resolveEffectiveStartCornerPx: () -> Float,
): Boolean {
    val seamlessBlend = if (isSeamlessActive && targetRect != null) {
        if (!closing) seamlessBlendRaw.coerceIn(0f, 1f) else 1f
    } else {
        0f
    }
    val nowNanos = System.nanoTime()
    if (!frameGeometry.isFresh(tx, ty, seamlessBlend, retarget, revealT, closing, targetRect, nowNanos)) {
        val d = frameGeometry.data
        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
        val activeStartRect = resolveLiveStartRect()
        val cardSize = computeHeroCardSize(
            startW = activeStartRect.width,
            startH = activeStartRect.height,
            screenW = screenW,
            screenH = screenH,
            tx = tx,
            ty = ty,
        )
        val startCx = activeStartRect.left + activeStartRect.width * 0.5f
        val startCy = activeStartRect.top + activeStartRect.height * 0.5f
        val nsCx = heroFlightLerpFloat(startCx, screenW * 0.5f, tx)
        val nsCy = heroFlightLerpFloat(startCy, screenH * 0.5f, ty)
        val cardLeft = nsCx - cardSize.width * 0.5f
        val cardTop = nsCy - cardSize.height * 0.5f
        val effectiveStartCorner = resolveEffectiveStartCornerPx()
        val cardCorner = heroFlightLerpFloat(effectiveStartCorner, deviceCornerPx, tAvg).coerceAtLeast(0f)
        val hasSeamless = seamlessBlend > 0.001f && targetRect != null
        val paperVis = resolveHeroPaperVisibility(
            closing = closing,
            tAvg = tAvg,
            revealT = revealT,
            isSeamless = hasSeamless,
        )
        val fitScale = minOf(
            cardSize.width / fitW.coerceAtLeast(1f),
            cardSize.height / fitH.coerceAtLeast(1f),
        ).coerceAtLeast(0.05f)
        val cropScale = maxOf(
            cardSize.width / fitW.coerceAtLeast(1f),
            cardSize.height / fitH.coerceAtLeast(1f),
        ).coerceAtLeast(0.05f)
        val nsScale = computeNonSeamlessCoverScale(
            fitScale = fitScale,
            cropScale = cropScale,
            tAvg = tAvg,
            closing = closing,
        )
        if (targetRect != null && seamlessBlend > 0.001f) {
            val nsW = fitW * nsScale
            val nsH = fitH * nsScale
            val nsLeft = nsCx - nsW * 0.5f
            val nsTop = nsCy - nsH * 0.5f
            val sLeft = heroFlightLerpFloat(activeStartRect.left, targetRect.left, tx)
            val sTop = heroFlightLerpFloat(activeStartRect.top, targetRect.top, ty)
            val sW = heroFlightLerpFloat(activeStartRect.width, targetRect.width, tx).coerceAtLeast(1f)
            val sH = heroFlightLerpFloat(activeStartRect.height, targetRect.height, ty).coerceAtLeast(1f)
            val curLeft = heroFlightLerpFloat(nsLeft, sLeft, seamlessBlend)
            val curTop = heroFlightLerpFloat(nsTop, sTop, seamlessBlend)
            val curW = heroFlightLerpFloat(nsW, sW, seamlessBlend).coerceAtLeast(1f)
            val curH = heroFlightLerpFloat(nsH, sH, seamlessBlend).coerceAtLeast(1f)
            val curUniformScale = computeUniformCoverScaleForRect(
                rectW = curW,
                rectH = curH,
                baseW = fitW,
                baseH = fitH,
            )
            val effectiveCorner = heroFlightLerpFloat(effectiveStartCorner, targetCoverCornerPx, tAvg).coerceAtLeast(0f)
            val nonSeamlessCorner = heroFlightLerpFloat(effectiveStartCorner, showcaseCornerPx, tAvg).coerceAtLeast(0f)
            d[HeroGeo.COVER_LEFT] = curLeft
            d[HeroGeo.COVER_TOP] = curTop
            d[HeroGeo.COVER_W] = curW
            d[HeroGeo.COVER_H] = curH
            d[HeroGeo.COVER_CORNER] = heroFlightLerpFloat(nonSeamlessCorner, effectiveCorner, seamlessBlend)
            d[HeroGeo.COVER_SCALE] = curUniformScale
            d[HeroGeo.BLEND] = seamlessBlend
        } else if (!closing) {
            // Non-seamless open: smoothly enlarge cover to full centered reading-page scale
            // on the paper while loading, then crossfade cleanly into book content once ready.
            val showcaseRect = computeFittedCoverRectInBox(
                boxLeft = screenW * 0.07f,
                boxTop = screenH * 0.11f,
                boxWidth = screenW * 0.86f,
                boxHeight = screenH * 0.76f,
                imageAspect = coverAspect,
            )
            val revealLift = 1f + 0.03f * heroFlightSmoothstep01(revealT)
            val curW = (heroFlightLerpFloat(activeStartRect.width, showcaseRect.width, tx) * revealLift).coerceAtLeast(1f)
            val curH = (heroFlightLerpFloat(activeStartRect.height, showcaseRect.height, ty) * revealLift).coerceAtLeast(1f)
            val curCx = heroFlightLerpFloat(startCx, showcaseRect.center.x, tx)
            val curCy = heroFlightLerpFloat(startCy, showcaseRect.center.y, ty)
            d[HeroGeo.COVER_LEFT] = curCx - curW * 0.5f
            d[HeroGeo.COVER_TOP] = curCy - curH * 0.5f
            d[HeroGeo.COVER_W] = curW
            d[HeroGeo.COVER_H] = curH
            d[HeroGeo.COVER_CORNER] = heroFlightLerpFloat(effectiveStartCorner, showcaseCornerPx, tAvg).coerceAtLeast(0f)
            d[HeroGeo.COVER_SCALE] = computeUniformCoverScaleForRect(
                rectW = curW,
                rectH = curH,
                baseW = fitW,
                baseH = fitH,
            )
            d[HeroGeo.BLEND] = 0f
        } else {
            val nsW = fitW * nsScale
            val nsH = fitH * nsScale
            d[HeroGeo.COVER_LEFT] = nsCx - nsW * 0.5f
            d[HeroGeo.COVER_TOP] = nsCy - nsH * 0.5f
            d[HeroGeo.COVER_W] = nsW
            d[HeroGeo.COVER_H] = nsH
            d[HeroGeo.COVER_CORNER] = heroFlightLerpFloat(effectiveStartCorner, showcaseCornerPx, tAvg).coerceAtLeast(0f)
            d[HeroGeo.COVER_SCALE] = nsScale
            d[HeroGeo.BLEND] = 0f
        }
        d[HeroGeo.CARD_LEFT] = cardLeft
        d[HeroGeo.CARD_TOP] = cardTop
        d[HeroGeo.CARD_W] = cardSize.width
        d[HeroGeo.CARD_H] = cardSize.height
        d[HeroGeo.CARD_CORNER] = cardCorner
        d[HeroGeo.PAPER] = paperVis
        // host = 当前“肉眼可见的外框”：纸面可见时跟随 card（阴影/光晕恒与卡片外轮廓同源），
        // 纸面溶出后在 seamless 轨道下平滑收拢到封面框，避免出现悬空的卡片阴影。
        if (hasSeamless) {
            d[HeroGeo.HOST_LEFT] = heroFlightLerpFloat(d[HeroGeo.COVER_LEFT], cardLeft, paperVis)
            d[HeroGeo.HOST_TOP] = heroFlightLerpFloat(d[HeroGeo.COVER_TOP], cardTop, paperVis)
            d[HeroGeo.HOST_W] = heroFlightLerpFloat(d[HeroGeo.COVER_W], cardSize.width, paperVis)
            d[HeroGeo.HOST_H] = heroFlightLerpFloat(d[HeroGeo.COVER_H], cardSize.height, paperVis)
            d[HeroGeo.HOST_CORNER] = heroFlightLerpFloat(d[HeroGeo.COVER_CORNER], cardCorner, paperVis)
        } else {
            d[HeroGeo.HOST_LEFT] = cardLeft
            d[HeroGeo.HOST_TOP] = cardTop
            d[HeroGeo.HOST_W] = cardSize.width
            d[HeroGeo.HOST_H] = cardSize.height
            d[HeroGeo.HOST_CORNER] = cardCorner
        }
        d[HeroGeo.START_W] = activeStartRect.width
        frameGeometry.stamp(tx, ty, seamlessBlend, retarget, revealT, closing, targetRect, nowNanos, hasSeamless)
    }
    System.arraycopy(frameGeometry.data, 0, out, 0, minOf(out.size, frameGeometry.data.size))
    return frameGeometry.hasSeamless
}

/**
 * [1] Shared open/close GPU offscreen freeze snapshot wrapper for ReaderScreen:
 * - Records 1:1 full-screen offscreen texture once during non-seamless open (f27..f64) to prevent
 *   38 frames of live CJK glyph atlas re-rasterization under fractional scaling.
 * - Releases seamlessly to live ReaderScreen on fullyExpanded frame, and reuses for smooth close shrink.
 */
@Composable
internal fun HeroFrozenReaderContentLayer(
    readerBookId: String,
    isClosingNow: Boolean,
    hasHeroCoverOverlay: Boolean,
    isBitmapOnlyReader: Boolean = false,
    isAnnotationCardLaunch: Boolean = false,
    hasAnnotationHeroSpec: Boolean = false,
    screenW: Float,
    screenH: Float,
    closeEntryReveal: Float,
    activeReaderBookIdState: State<String?>,
    readerFirstContentReadyState: State<Boolean>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    readerContentReveal: Animatable<Float, AnimationVector1D>,
    resolveIsSeamlessActive: () -> Boolean,
    resolveLiveCoverBitmap: () -> ImageBitmap?,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    content: @Composable () -> Unit,
) {
    val readerTransitionFreezeLayer = rememberGraphicsLayer()
    val readerTransitionFreezeState = remember {
        object {
            var recorded = false
            var bookId: String? = null
            var isClosing = false
            var size: IntSize = IntSize.Zero
            var recSize: IntSize = IntSize.Zero
        }
    }
    val heroFullyExpandedState = remember(readerBookId) {
        derivedStateOf {
            heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
        }
    }
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                val isClosing = activeReaderBookIdState.value == null
                val isSeamless = resolveIsSeamlessActive()
                val fullyExpanded = heroFullyExpandedState.value
                if (fullyExpanded) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = 0f
                    translationY = 0f
                    scaleX = 1f
                    scaleY = 1f
                } else {
                    resolveCoverBoxState(scratch)
                    val cardLeft = scratch[HeroGeo.CARD_LEFT]
                    val cardTop = scratch[HeroGeo.CARD_TOP]
                    val cardW = scratch[HeroGeo.CARD_W]
                    val cardH = scratch[HeroGeo.CARD_H]
                    val curCx = cardLeft + cardW * 0.5f
                    val curCy = cardTop + cardH * 0.5f
                    val uniformScale = if (isAnnotationCardLaunch) {
                        maxOf(
                            cardW / screenW.coerceAtLeast(1f),
                            cardH / screenH.coerceAtLeast(1f),
                        ).coerceAtLeast(0.05f)
                    } else {
                        minOf(
                            cardW / screenW.coerceAtLeast(1f),
                            cardH / screenH.coerceAtLeast(1f),
                        ).coerceAtLeast(0.05f)
                    }
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = curCx - screenW * uniformScale * 0.5f
                    translationY = curCy - screenH * uniformScale * 0.5f
                    scaleX = uniformScale
                    scaleY = uniformScale
                }
                val freezeOpenActive = !isClosing &&
                    hasHeroCoverOverlay &&
                    !fullyExpanded &&
                    !isSeamless &&
                    !isBitmapOnlyReader &&
                    readerFirstContentReadyState.value &&
                    revealT > 0.002f
                // seamless 关书仅在 liveCoverBitmap 就绪时由封面 Hero 1:1 立即接管并隐藏阅读器（杜绝双层封面残影及缓存驱逐闪封面）；
                // 非 seamless 正文关书在 tAvg 0.88->0.48 期间平滑溶出正文到洁净纸面，随后在 0.62->0.25 淡入卡片封面。
                val tAvg = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                val seamlessTakeover = isClosing && isSeamless && resolveLiveCoverBitmap() != null
                val closeContentAlpha = when {
                    isSeamless -> heroFlightSmoothstep01(revealT)
                    isAnnotationCardLaunch && hasAnnotationHeroSpec ->
                        // 方案A：退场先在 0.90->0.54 干脆溶出正文到纯净纸底，与 0.46->0.14 浮现的标注卡完全错峰，零重影！
                        heroFlightSmoothstep01(((tAvg - 0.54f) / 0.36f).coerceIn(0f, 1f)) * closeEntryReveal
                    isAnnotationCardLaunch -> closeEntryReveal
                    else -> computeNonSeamlessReaderContentAlpha(
                        closing = true,
                        tAvg = tAvg,
                        revealT = closeEntryReveal,
                    )
                }
                val closeHidden = seamlessTakeover ||
                    (if (isSeamless) revealT <= 0.01f else closeContentAlpha <= 0.005f)
                val freezeCloseActive = isClosing &&
                    hasHeroCoverOverlay &&
                    !closeHidden &&
                    !isBitmapOnlyReader
                val resolvedAlpha = when {
                    !isClosing -> when {
                        revealT <= 0.002f -> 0f
                        freezeOpenActive -> 1f // 冻结纹理内部直接调制 alpha，避免 f27..f38 外层套第二层全屏 saveLayer
                        else -> heroFlightSmoothstep01(revealT)
                    }
                    closeHidden -> 0f
                    freezeCloseActive -> 1f
                    else -> closeContentAlpha
                }
                // PDF/漫画本身已是预光栅化位图（无字形图集重光栅化开销），直接使用 ModulateAlpha 避免
                // 关书首帧创建离屏 FBO 重绘整屏 3 张高分漫画位图造成的 31ms GPU 尖峰！
                compositingStrategy = if (isBitmapOnlyReader && resolvedAlpha in 0.004f..0.996f) {
                    CompositingStrategy.ModulateAlpha
                } else {
                    CompositingStrategy.Auto
                }
                clip = false
                alpha = resolvedAlpha
            }
            .drawWithContent {
                val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                val isClosing = activeReaderBookIdState.value == null
                val isSeamless = resolveIsSeamlessActive()
                val tAvg = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                val seamlessTakeover = isClosing && isSeamless && resolveLiveCoverBitmap() != null
                val closeContentAlpha = when {
                    isSeamless -> heroFlightSmoothstep01(revealT)
                    isAnnotationCardLaunch && hasAnnotationHeroSpec ->
                        // 方案A：退场先在 0.90->0.54 干脆溶出正文到纯净纸底，与 0.46->0.14 浮现的标注卡完全错峰，零重影！
                        heroFlightSmoothstep01(((tAvg - 0.54f) / 0.36f).coerceIn(0f, 1f)) * closeEntryReveal
                    isAnnotationCardLaunch -> closeEntryReveal
                    else -> computeNonSeamlessReaderContentAlpha(
                        closing = true,
                        tAvg = tAvg,
                        revealT = closeEntryReveal,
                    )
                }
                val closeHidden = seamlessTakeover ||
                    (if (isSeamless) revealT <= 0.01f else closeContentAlpha <= 0.005f)
                val shouldSkip = (isClosing && closeHidden) ||
                    (!isClosing && revealT <= 0.002f)
                if (shouldSkip) {
                    if (readerTransitionFreezeState.recorded) {
                        readerTransitionFreezeState.recorded = false
                        readerTransitionFreezeLayer.alpha = 1f
                        readerTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    return@drawWithContent
                }
                val fullyExpanded = heroFullyExpandedState.value
                val shouldFreezeOpen = !isClosing &&
                    hasHeroCoverOverlay &&
                    !fullyExpanded &&
                    !isSeamless &&
                    !isBitmapOnlyReader &&
                    readerFirstContentReadyState.value
                val shouldFreezeClose = isClosing && hasHeroCoverOverlay && !isBitmapOnlyReader
                if (shouldFreezeOpen || shouldFreezeClose) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 0 && hPx > 0) {
                        val sizeInt = IntSize(wPx, hPx)
                        val canReuse = readerTransitionFreezeState.recorded &&
                            readerTransitionFreezeState.bookId == readerBookId &&
                            readerTransitionFreezeState.isClosing == isClosing &&
                            readerTransitionFreezeState.size == sizeInt
                        if (!canReuse) {
                            // 关书溶出期（tAvg 1.0->0.48）采用 1/2 分辨率（像素量降至 1/4），开书飞入淡入期
                            // （tAvg < 0.995，画面持续缩放且落地即无缝切回 100% 锐利活正文）采用 3/4 分辨率（像素量降 44%），
                            // 显著压低全屏离屏光栅化与缩放 GPU 填充带宽！
                            val recW = if (isClosing) (wPx / 2).coerceAtLeast(1) else ((wPx * 3) / 4).coerceAtLeast(1)
                            val recH = if (isClosing) (hPx / 2).coerceAtLeast(1) else ((hPx * 3) / 4).coerceAtLeast(1)
                            val recSizeInt = IntSize(recW, recH)
                            val sx = recW.toFloat() / wPx.toFloat()
                            val sy = recH.toFloat() / hPx.toFloat()
                            readerTransitionFreezeLayer.alpha = 1f
                            readerTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            readerTransitionFreezeLayer.record(size = recSizeInt) {
                                if (recW != wPx || recH != hPx) {
                                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                        this@drawWithContent.drawContent()
                                    }
                                } else {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            readerTransitionFreezeState.recorded = true
                            readerTransitionFreezeState.bookId = readerBookId
                            readerTransitionFreezeState.isClosing = isClosing
                            readerTransitionFreezeState.size = sizeInt
                            readerTransitionFreezeState.recSize = recSizeInt
                        }
                        readerTransitionFreezeLayer.alpha = if (!isClosing) {
                            heroFlightSmoothstep01(revealT)
                        } else {
                            closeContentAlpha
                        }
                        val rec = readerTransitionFreezeState.recSize
                        if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                            scale(
                                scaleX = wPx.toFloat() / rec.width.toFloat(),
                                scaleY = hPx.toFloat() / rec.height.toFloat(),
                                pivot = Offset.Zero,
                            ) {
                                drawLayer(readerTransitionFreezeLayer)
                            }
                        } else {
                            drawLayer(readerTransitionFreezeLayer)
                        }
                        return@drawWithContent
                    }
                }
                if (readerTransitionFreezeState.recorded) {
                    readerTransitionFreezeState.recorded = false
                    readerTransitionFreezeLayer.alpha = 1f
                    readerTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
                drawContent()
            },
    ) {
        content()
    }
}

/**
 * 方案 A：标注卡片共享容器无缝变形层（iOS Apple Notes 风格）。
 * - 底层原标注卡片在飞行全程隐身（`alpha = 0f`），仅此单卡作为唯一视觉实体起飞与归槽；
 * - 打开时（`0.04 -> 0.30`）标注卡内容平滑溶出到阅读纸底；
 * - 退场时等阅读正文在 `0.90 -> 0.54` 完全溶出后，再于 `0.46 -> 0.14` 清晰浮现标注卡内容，
 *   最后 100% 实心落回空槽完成 0.00px 原子交接（零双层文字重影、零半空淡出）。
 */
@Composable
internal fun HeroAnnotationCardMorphLayer(
    spec: AnnotationHeroCardSpec,
    startRect: Rect,
    rootDensity: Density,
    activeReaderBookIdState: State<String?>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    resolveCoverBoxState: (FloatArray) -> Boolean,
) {
    val startW = startRect.width.coerceAtLeast(16f)
    val startH = startRect.height.coerceAtLeast(16f)
    val startWidthDp = with(rootDensity) { startW.toDp() }
    val startHeightDp = with(rootDensity) { startH.toDp() }
    val borderStrokePx = with(rootDensity) { spec.borderWidthDp.toPx().coerceAtLeast(1f) }
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val borderScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val cardFreezeLayer = rememberGraphicsLayer()
    val freezeRecorded = remember(spec.key) { booleanArrayOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. 冻结标注卡片内容层：按精确起落位尺寸录制一次 GPU 纹理，飞行全程零文字重排
        Box(
            modifier = Modifier
                .size(width = startWidthDp, height = startHeightDp)
                .graphicsLayer {
                    val tx = heroExpandX.value.coerceIn(0f, 1f)
                    val ty = heroExpandY.value.coerceIn(0f, 1f)
                    val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                    val isClosing = activeReaderBookIdState.value == null
                    val cardAlpha = if (!isClosing) {
                        1f - heroFlightSmoothstep01(((tAvg - 0.04f) / 0.26f).coerceIn(0f, 1f))
                    } else if (spec.centerContentVertically) {
                        // Compact chapter pill: reveal cleanly in the final docking stretch so the
                        // small pill text never floats stretched across a large mid-air slab.
                        1f - heroFlightSmoothstep01(((tAvg - 0.08f) / 0.24f).coerceIn(0f, 1f))
                    } else {
                        1f - heroFlightSmoothstep01(((tAvg - 0.14f) / 0.32f).coerceIn(0f, 1f))
                    }
                    if (cardAlpha <= 0.004f) {
                        alpha = 0f
                    } else {
                        resolveCoverBoxState(scratch)
                        val cardLeft = scratch[HeroGeo.CARD_LEFT]
                        val cardTop = scratch[HeroGeo.CARD_TOP]
                        val cardW = scratch[HeroGeo.CARD_W]
                        val cardH = scratch[HeroGeo.CARD_H]
                        val scale = if (spec.centerContentVertically) {
                            minOf(cardW / startW, cardH / startH).coerceIn(0.05f, 1.35f)
                        } else {
                            (cardW / startW).coerceAtLeast(0.05f)
                        }
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = if (spec.centerContentVertically) {
                            cardLeft + (cardW - startW * scale) * 0.5f
                        } else {
                            cardLeft
                        }
                        translationY = if (spec.centerContentVertically) {
                            cardTop + (cardH - startH * scale) * 0.5f
                        } else {
                            cardTop
                        }
                        scaleX = scale
                        scaleY = scale
                        alpha = cardAlpha
                    }
                }
                .drawWithContent {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 0 && hPx > 0) {
                        if (!freezeRecorded[0]) {
                            cardFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            cardFreezeLayer.record(size = IntSize(wPx, hPx)) {
                                this@drawWithContent.drawContent()
                            }
                            freezeRecorded[0] = true
                        }
                        drawLayer(cardFreezeLayer)
                    }
                },
        ) {
            spec.renderContent()
        }

        // 2. 与原标注卡片一致的 0.5dp 细边框，在起落点精确贴合、展开全屏途中平滑淡出
        if (spec.showBorder) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val tx = heroExpandX.value.coerceIn(0f, 1f)
                        val ty = heroExpandY.value.coerceIn(0f, 1f)
                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                        val borderAlpha = 1f - heroFlightSmoothstep01((tAvg / 0.35f).coerceIn(0f, 1f))
                        if (borderAlpha <= 0.004f) return@drawBehind
                        resolveCoverBoxState(borderScratch)
                        val left = borderScratch[HeroGeo.CARD_LEFT]
                        val top = borderScratch[HeroGeo.CARD_TOP]
                        val w = borderScratch[HeroGeo.CARD_W]
                        val h = borderScratch[HeroGeo.CARD_H]
                        val r = borderScratch[HeroGeo.CARD_CORNER]
                        val half = borderStrokePx * 0.5f
                        drawRoundRect(
                            color = spec.cardBorderColor.copy(alpha = spec.cardBorderColor.alpha * borderAlpha),
                            topLeft = Offset(left + half, top + half),
                            size = Size((w - borderStrokePx).coerceAtLeast(1f), (h - borderStrokePx).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius((r - half).coerceAtLeast(0f), (r - half).coerceAtLeast(0f)),
                            style = Stroke(width = borderStrokePx),
                        )
                    },
            )
        }
    }
}

/**
 * [2] Hero Cover Flight Display Layer: keeps full original aspect ratio on non-cover pages
 * (zero horizontal cropping), and flies 1:1 pixel-aligned into target image rect on EPUB cover pages.
 */
@Composable
internal fun HeroCoverFlightDisplayLayer(
    readerBook: BookEntry,
    doubleBackLeadBook: BookEntry?,
    coverThumb: ImageBitmap?,
    liveCoverBitmap: ImageBitmap?,
    liveCoverTargetRect: Rect?,
    coverAspect: Float,
    screenW: Float,
    fitW: Float,
    fitH: Float,
    fitWidthDp: Dp,
    fitHeightDp: Dp,
    startRect: Rect,
    startCornerDp: Dp,
    rootDensity: Density,
    landingPalette: AppPalette,
    activeReaderBookIdState: State<String?>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    doubleBackRetargetAnim: Animatable<Float, AnimationVector1D>,
    resolveHeroCoverAlpha: () -> Float,
    resolveCoverBoxState: (FloatArray) -> Boolean,
) {
    val latestResolveCoverBoxState = rememberUpdatedState(resolveCoverBoxState)
    val coverShapeScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val seamlessCoverRectShape = remember {
        HeroDynamicCoverRectShape { outRect ->
            val arr = coverShapeScratch
            val hasClip = latestResolveCoverBoxState.value(arr)
            outRect[0] = arr[0]
            outRect[1] = arr[1]
            outRect[2] = arr[0] + arr[2]
            outRect[3] = arr[1] + arr[3]
            outRect[4] = arr[4]
            hasClip || (arr[2] > 1f && arr[3] > 1f && arr[4] > 0.1f)
        }
    }
    val clipScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val baseScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val liveScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }

    val doubleBackLeadThumb = remember(doubleBackLeadBook?.id, doubleBackLeadBook?.coverPath, CoverAssetCache.versionTick) {
        doubleBackLeadBook?.takeIf { it.id != readerBook.id }?.let { lead ->
            CoverAssetCache.getThumb(lead.id)
                ?: lead.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
        }
    }
    val baseCoverBmp = coverThumb ?: liveCoverBitmap
    val hasBitmapCover = baseCoverBmp != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val heroAlphaNow = resolveHeroCoverAlpha().coerceIn(0f, 1f)
                compositingStrategy = if (hasBitmapCover && doubleBackLeadThumb == null && liveCoverBitmap == null) {
                    if (heroAlphaNow < 0.999f) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
                } else {
                    if (heroAlphaNow in 0.004f..0.996f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }
                alpha = heroAlphaNow
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val hasSeamless = resolveCoverBoxState(clipScratch)
                    val hasRoundedCoverClip = clipScratch[HeroGeo.COVER_W] > 1f &&
                        clipScratch[HeroGeo.COVER_H] > 1f &&
                        clipScratch[HeroGeo.COVER_CORNER] > 0.1f
                    val shouldClipCoverRect = (hasSeamless || hasRoundedCoverClip) &&
                        clipScratch[HeroGeo.START_W] >= 1f
                    shape = if (shouldClipCoverRect) seamlessCoverRectShape else RectangleShape
                    clip = shouldClipCoverRect
                },
        ) {
            Box(
                modifier = Modifier
                    .size(width = fitWidthDp, height = fitHeightDp)
                    .graphicsLayer {
                        if (resolveHeroCoverAlpha() <= 0.003f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        alpha = 1f
                        resolveCoverBoxState(baseScratch)
                        val curLeft = baseScratch[0]
                        val curTop = baseScratch[1]
                        val curW = baseScratch[2]
                        val curH = baseScratch[3]
                        val uniformScale = baseScratch[5]
                        transformOrigin = TransformOrigin.Center
                        scaleX = uniformScale
                        scaleY = uniformScale
                        translationX = (curLeft + curW * 0.5f) - fitW * 0.5f
                        translationY = (curTop + curH * 0.5f) - fitH * 0.5f
                        shadowElevation = 0f
                    },
            ) {
                if (baseCoverBmp != null) {
                    Image(
                        bitmap = baseCoverBmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (doubleBackLeadThumb != null) {
                        Image(
                            bitmap = doubleBackLeadThumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = heroFlightSmoothstep01((doubleBackRetargetAnim.value - 0.35f) / 0.55f)
                                },
                        )
                    }
                } else {
                    val cardW = startRect.width.coerceAtLeast(1f)
                    val cardH = startRect.height.coerceAtLeast(1f)
                    val cardWDp = with(rootDensity) { cardW.toDp() }
                    val cardHDp = with(rootDensity) { cardH.toDp() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = cardWDp, height = cardHDp)
                                .graphicsLayer {
                                    scaleX = (fitW / cardW).coerceAtLeast(0.1f)
                                    scaleY = (fitH / cardH).coerceAtLeast(0.1f)
                                },
                        ) {
                            BookCoverFrame(
                                palette = landingPalette,
                                modifier = Modifier.fillMaxSize(),
                                width = cardWDp,
                                height = cardHDp,
                                cornerRadius = startCornerDp,
                                showPlaceholderBacking = true,
                            ) {
                                TypographicCoverPlaceholder(
                                    book = readerBook,
                                    palette = landingPalette,
                                    isCompact = cardWDp < 72.dp || cardHDp < 96.dp,
                                    isLarge = cardWDp >= 132.dp,
                                )
                            }
                        }
                    }
                }
            }
            if (liveCoverBitmap != null && liveCoverBitmap !== baseCoverBmp && doubleBackLeadThumb == null) {
                val liveBmpAspect = remember(liveCoverTargetRect, liveCoverBitmap, coverAspect) {
                    val r = liveCoverTargetRect
                    when {
                        r != null && r.width > 1f && r.height > 1f -> (r.width / r.height).coerceIn(0.25f, 4.0f)
                        liveCoverBitmap.width > 0 && liveCoverBitmap.height > 0 ->
                            (liveCoverBitmap.width.toFloat() / liveCoverBitmap.height.toFloat()).coerceIn(0.25f, 4.0f)
                        else -> coverAspect
                    }
                }
                val liveFitW = screenW.coerceAtLeast(1f)
                val liveFitH = (liveFitW / liveBmpAspect).coerceAtLeast(1f)
                val liveFitWidthDp = with(rootDensity) { liveFitW.roundToInt().coerceAtLeast(1).toDp() }
                val liveFitHeightDp = with(rootDensity) { liveFitH.roundToInt().coerceAtLeast(1).toDp() }
                Box(
                    modifier = Modifier
                        .size(width = liveFitWidthDp, height = liveFitHeightDp)
                        .graphicsLayer {
                            if (resolveHeroCoverAlpha() <= 0.003f) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            resolveCoverBoxState(liveScratch)
                            val curLeft = liveScratch[0]
                            val curTop = liveScratch[1]
                            val curW = liveScratch[2]
                            val curH = liveScratch[3]
                            val liveScale = computeUniformCoverScaleForRect(
                                rectW = curW,
                                rectH = curH,
                                baseW = liveFitW,
                                baseH = liveFitH,
                            )
                            val tAvg = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin.Center
                            scaleX = liveScale
                            scaleY = liveScale
                            translationX = (curLeft + curW * 0.5f) - liveFitW * 0.5f
                            translationY = (curTop + curH * 0.5f) - liveFitH * 0.5f
                            shadowElevation = 0f
                            alpha = if (activeReaderBookIdState.value == null) {
                                heroFlightSmoothstep01((tAvg - 0.15f) / 0.40f)
                            } else {
                                heroFlightSmoothstep01((tAvg - 0.12f) / 0.44f)
                            }
                        },
                ) {
                    Image(
                        bitmap = liveCoverBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Fallback transition container when launching Reader without a valid cover source rect.
 */
@Composable
internal fun HeroFallbackReaderTransitionLayer(
    startRect: Rect,
    screenW: Float,
    screenH: Float,
    baseScale: Float,
    dynamicBoundsShape: Shape,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    readerContentReveal: Animatable<Float, AnimationVector1D>,
    readerPaperBgState: State<Color>,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val tx = heroExpandX.value.coerceIn(0f, 1f)
                val ty = heroExpandY.value.coerceIn(0f, 1f)
                val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                alpha = heroFlightSmoothstep01((tAvg - 0.04f) / 0.44f)
                if (tx < HeroMotionSpec.FULLY_EXPANDED_THRESHOLD || ty < HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) {
                    shape = dynamicBoundsShape
                    clip = true
                } else {
                    clip = false
                }
                shadowElevation = 0f
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent { drawRect(color = readerPaperBgState.value) },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val tx = heroExpandX.value.coerceIn(0f, 1f)
                    val ty = heroExpandY.value.coerceIn(0f, 1f)
                    val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                    val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                    if (tx >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD && ty >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD && revealT >= 0.998f) {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        alpha = 1f
                    } else {
                        val startCx = startRect.left + startRect.width * 0.5f
                        val startCy = startRect.top + startRect.height * 0.5f
                        val curCx = heroFlightLerpFloat(startCx, screenW * 0.5f, tx)
                        val curCy = heroFlightLerpFloat(startCy, screenH * 0.5f, ty)
                        val readerScale = heroFlightLerpFloat(baseScale, 1f, tx).coerceAtLeast(0.05f)
                        scaleX = readerScale
                        scaleY = readerScale
                        translationX = curCx - screenW * 0.5f
                        translationY = curCy - screenH * 0.5f
                        alpha = 1f
                    }
                },
        ) {
            content()
        }
    }
}

/**
 * Lightweight parallel retiring Hero flight renderer:
 * - Zero live `ReaderScreen`, zero pointer interception (user can immediately tap Book B or switch tabs).
 * - Slides 1:1 horizontally with `flight.originTabIndex` via [HeroMotionSpec.computeRetiringTabSlideOffsetPx]
 *   whenever a tab switch occurs mid-retire.
 * - Uses `PrebakedOuterShadow.draw`, smooth corner radius interpolation, and cached cover bitmap.
 */
@Composable
internal fun RetiringHeroFlightOverlayLayer(
    retiringFlights: List<RetiringHeroFlight>,
    tabCoord: TabTransitionCoordinator,
    palette: AppPalette,
    resolveRootSizePx: () -> Pair<Float, Float>,
    rootDensity: Density,
    isLight: Boolean,
) {
    if (retiringFlights.isEmpty()) return
    val (screenW, screenH) = resolveRootSizePx()
    val deviceCornerPx = with(rootDensity) { 34.dp.toPx() }
    val flightElevPx = with(rootDensity) { (if (isLight) 14.dp else 18.dp).toPx() }
    val flightTint = if (isLight) Color.Black.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.44f)
    val homeFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val t2sEnabled = com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified

    for (flight in retiringFlights) {
        key(flight.flightId) {
            val coverThumb = remember(
                flight.book.id,
                flight.book.coverPath,
                flight.slotKind,
                CoverAssetCache.versionTick,
                palette,
                t2sEnabled,
            ) {
                if (flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.StatsPosterTile) {
                    val realStatsThumb = if (flight.book.format != com.squartor.reader.model.BookFormat.txt) {
                        CoverAssetCache.getThumb(flight.book.id)
                            ?: flight.book.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
                    } else {
                        null
                    }
                    realStatsThumb ?: com.squartor.reader.ui.screens.StatsTypographicCoverCache.getOrCreate(
                        book = flight.book,
                        palette = palette,
                        convertToSimplified = t2sEnabled,
                    )
                } else {
                    CoverAssetCache.getThumb(flight.book.id)
                        ?: flight.book.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
                }
            }
            val activeDetailAuraPrimary = if (flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.ComicDetailCover) {
                homeFlipHost?.activeDetailAuraPrimaryState?.value
            } else {
                null
            }
            val slotAmbientColor = remember(flight.book.id, CoverAssetCache.versionTick, palette, activeDetailAuraPrimary) {
                activeDetailAuraPrimary ?: CoverAssetCache.getAmbientColor(flight.book, 0, palette)
            }
            val slotShadowConfig = remember(flight.slotKind, isLight, slotAmbientColor) {
                resolveHeroSlotShadowConfig(
                    slotKind = flight.slotKind,
                    isLight = isLight,
                    readingNowAmbientColor = slotAmbientColor,
                )
            }
            val slotElevPx = with(rootDensity) { slotShadowConfig.elevationDp.dp.toPx() }
            val slotTint = if (slotElevPx >= 0.5f) slotShadowConfig.tint else Color.Transparent
            val clipPath = remember(flight.flightId) { Path() }
            val startCardW = flight.startRect.width.coerceAtLeast(1f)
            val startCardH = flight.startRect.height.coerceAtLeast(1f)
            val startCardWDp = with(rootDensity) { startCardW.toDp() }
            val startCardHDp = with(rootDensity) { startCardH.toDp() }
            val startCornerDp = with(rootDensity) { flight.startCornerPx.toDp() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val isSliding = tabCoord.isTransitioningState.value && tabCoord.isSlidingState.value
                        val txSlide = HeroMotionSpec.computeRetiringTabSlideOffsetPx(
                            originTabIndex = flight.originTabIndex,
                            isTransitioning = isSliding,
                            fromTab = tabCoord.fromTabState.value,
                            toTab = tabCoord.toTabState.value,
                            progress = tabCoord.progress.value,
                            screenWidthPx = screenW,
                        )
                        translationX = txSlide
                        // Hide cleanly when settled on a different tab after a slide completed
                        val settledOnOtherTab = !tabCoord.isTransitioningState.value &&
                            tabCoord.settledTabState.intValue != flight.originTabIndex
                        alpha = if (settledOnOtherTab) 0f else 1f
                    }
                    .drawBehind {
                        val tx = flight.expandX.value.coerceIn(0f, 1f)
                        val ty = flight.expandY.value.coerceIn(0f, 1f)
                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)

                        val start = flight.startRect
                        val bounds = computeHeroCardSize(
                            startW = start.width,
                            startH = start.height,
                            screenW = screenW,
                            screenH = screenH,
                            tx = tx,
                            ty = ty,
                        )
                        val startCx = start.left + start.width * 0.5f
                        val startCy = start.top + start.height * 0.5f
                        val curCx = heroFlightLerpFloat(startCx, screenW * 0.5f, tx)
                        val curCy = heroFlightLerpFloat(startCy, screenH * 0.5f, ty)
                        val left = curCx - bounds.width * 0.5f
                        val top = curCy - bounds.height * 0.5f
                        val cornerPx = heroFlightLerpFloat(flight.startCornerPx, deviceCornerPx, tAvg)
                            .coerceIn(0f, minOf(bounds.width, bounds.height) * 0.5f)

                        // 1. Prebaked outer drop shadow (1:1 match with HeroBackdropPrebakedShadowLayer & resting slot)
                        val riseBlend = heroFlightSmoothstep01((tAvg - 0.06f) / 0.50f)
                        val fullScreenFade = 1f - heroFlightSmoothstep01((tAvg - 0.86f) / 0.12f)
                        val elevPx = heroFlightLerpFloat(slotElevPx, flightElevPx, riseBlend) * fullScreenFade
                        val shadowAlpha = resolveHeroShadowVisibility(elevPx)
                        if (elevPx > 0.1f && shadowAlpha > 0.004f) {
                            val curTint = androidx.compose.ui.graphics.lerp(slotTint, flightTint, riseBlend)
                            drawHeroSlotPrebakedShadow(
                                scope = this,
                                left = left,
                                top = top,
                                width = bounds.width,
                                height = bounds.height,
                                elevationPx = elevPx,
                                tint = curTint,
                                alpha = shadowAlpha,
                                cornerRadiusPx = cornerPx,
                            )
                        }

                        // 2. Clipped card: reader paper backing + full-bleed center-cropped cover (when bitmap present)
                        if (coverThumb != null) {
                            clipPath.rewind()
                            clipPath.addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + bounds.width,
                                    bottom = top + bounds.height,
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                ),
                            )
                            clipPath(clipPath) {
                                val paperVis = resolveHeroPaperVisibility(
                                    closing = true,
                                    tAvg = tAvg,
                                    revealT = 0f,
                                    isSeamless = false,
                                )
                                if (paperVis > 0.004f) {
                                    drawRect(
                                        color = flight.paperBgColor.copy(alpha = paperVis),
                                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                                        size = Size(bounds.width, bounds.height),
                                    )
                                }
                                val coverVis = flight.coverAlpha.value.coerceIn(0f, 1f)
                                if (coverVis > 0.004f) {
                                    val srcW = coverThumb.width.coerceAtLeast(1)
                                    val srcH = coverThumb.height.coerceAtLeast(1)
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
                                        image = coverThumb,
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
                        }
                    },
            ) {
                if (coverThumb == null) {
                    Box(
                        modifier = Modifier
                            .size(width = startCardWDp, height = startCardHDp)
                            .graphicsLayer {
                                val tx = flight.expandX.value.coerceIn(0f, 1f)
                                val ty = flight.expandY.value.coerceIn(0f, 1f)
                                val start = flight.startRect
                                val bounds = computeHeroCardSize(
                                    startW = start.width,
                                    startH = start.height,
                                    screenW = screenW,
                                    screenH = screenH,
                                    tx = tx,
                                    ty = ty,
                                )
                                val startCx = start.left + start.width * 0.5f
                                val startCy = start.top + start.height * 0.5f
                                val curCx = heroFlightLerpFloat(startCx, screenW * 0.5f, tx)
                                val curCy = heroFlightLerpFloat(startCy, screenH * 0.5f, ty)
                                transformOrigin = TransformOrigin.Center
                                scaleX = (bounds.width / startCardW).coerceAtLeast(0.05f)
                                scaleY = (bounds.height / startCardH).coerceAtLeast(0.05f)
                                translationX = curCx - startCardW * 0.5f
                                translationY = curCy - startCardH * 0.5f
                                alpha = flight.coverAlpha.value.coerceIn(0f, 1f)
                            },
                    ) {
                        BookCoverFrame(
                            palette = palette,
                            modifier = Modifier.fillMaxSize(),
                            width = startCardWDp,
                            height = startCardHDp,
                            cornerRadius = startCornerDp,
                            showPlaceholderBacking = true,
                        ) {
                            TypographicCoverPlaceholder(
                                book = flight.book,
                                palette = palette,
                                isCompact = startCardWDp < 72.dp || startCardHDp < 96.dp,
                                isLarge = startCardWDp >= 132.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
