package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.reader.PREDICTED_COVER_TARGET_SENTINEL
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.computeFixedLayoutPagedCardRect
import com.squartor.reader.ui.reader.computeReaderPaginationMetrics
import com.squartor.reader.ui.reader.decodeReaderImageBitmap
import com.squartor.reader.ui.reader.predictInitialCoverTargetForPage0
import com.squartor.reader.ui.reader.resolveSingleCoverTargetOnPage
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
    private val scratch = FloatArray(6)

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        scratch[5] = -1f
        if (!rectFiller(scratch)) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val left = scratch[0].coerceIn(0f, size.width)
        val top = scratch[1].coerceIn(0f, size.height)
        val right = scratch[2].coerceIn(left + 1f, size.width.coerceAtLeast(left + 1f))
        val bottom = scratch[3].coerceIn(top + 1f, size.height.coerceAtLeast(top + 1f))
        val topR = scratch[4].coerceAtLeast(0f)
        val botR = if (scratch[5] >= 0f) scratch[5] else topR
        return Outline.Rounded(
            RoundRect(
                rect = Rect(left, top, right, bottom),
                topLeft = CornerRadius(topR, topR),
                topRight = CornerRadius(topR, topR),
                bottomRight = CornerRadius(botR, botR),
                bottomLeft = CornerRadius(botR, botR),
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
