package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.AnnotationHeroCardSpec
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.screens.BookCoverFrame
import com.squartor.reader.ui.screens.CoverBitmapCache
import com.squartor.reader.ui.screens.TypographicCoverPlaceholder
import kotlin.math.roundToInt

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
    isScrollViewport: Boolean = false,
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
                    val fillCardWidth = isAnnotationCardLaunch || (isBitmapOnlyReader && !isSeamless)
                    val uniformScale = if (fillCardWidth) {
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
                    translationY = if (isBitmapOnlyReader && !isSeamless && isScrollViewport) {
                        cardTop
                    } else {
                        curCy - screenH * uniformScale * 0.5f
                    }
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
                        computeAnnotationHeroCloseAlphas(
                            tAvg = tAvg,
                            closeEntryReveal = closeEntryReveal,
                            centerContentVertically = false,
                        ).first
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
                        computeAnnotationHeroCloseAlphas(
                            tAvg = tAvg,
                            closeEntryReveal = closeEntryReveal,
                            centerContentVertically = false,
                        ).first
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
                            // Record static transition snapshot once at native 1:1 resolution so open landing
                            // (t -> 1.0) and close start (t = 1.0) hand off with ZERO downsampled text sharpness pop.
                            readerTransitionFreezeLayer.alpha = 1f
                            readerTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            readerTransitionFreezeLayer.record(size = sizeInt) {
                                this@drawWithContent.drawContent()
                            }
                            readerTransitionFreezeState.recorded = true
                            readerTransitionFreezeState.bookId = readerBookId
                            readerTransitionFreezeState.isClosing = isClosing
                            readerTransitionFreezeState.size = sizeInt
                        }
                        readerTransitionFreezeLayer.alpha = if (!isClosing) {
                            heroFlightSmoothstep01(revealT)
                        } else {
                            closeContentAlpha
                        }
                        drawLayer(readerTransitionFreezeLayer)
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
 * Computes loading-aware opening card alpha for AnnotationCard Hero shared-container transitions:
 * holds the modal/annotation card crisp while Reader is still warming (`revealT == 0f`), then
 * cross-fades directly into Reader prose/manga (`revealT: 0 -> 0.72`) with zero blank white flash.
 */
internal fun computeAnnotationHeroOpenCardAlpha(
    revealT: Float,
): Float {
    val r = revealT.coerceIn(0f, 1f)
    return 1f - heroFlightSmoothstep01(((r - 0.12f) / 0.80f).coerceIn(0f, 1f))
}

/**
 * Computes overlapping closing alphas (`readerAlpha to cardAlpha`) for AnnotationCard Hero
 * transitions so Reader dissolution (`tAvg: 0.86 -> 0.30`) overlaps cleanly with modal card
 * re-emergence (`tAvg: 0.66 -> 0.22`), eliminating any mid-flight white flash gap while landing
 * 100% opaque onto the resting modal slot over the final `0.22 -> 0.00` docking stretch.
 */
internal fun computeAnnotationHeroCloseAlphas(
    tAvg: Float,
    closeEntryReveal: Float,
    centerContentVertically: Boolean,
): Pair<Float, Float> {
    val t = tAvg.coerceIn(0f, 1f)
    val readerAlpha = heroFlightSmoothstep01(((t - 0.30f) / 0.56f).coerceIn(0f, 1f)) *
        closeEntryReveal.coerceIn(0f, 1f)
    val cardAlpha = if (centerContentVertically) {
        1f - heroFlightSmoothstep01(((t - 0.08f) / 0.28f).coerceIn(0f, 1f))
    } else {
        1f - heroFlightSmoothstep01(((t - 0.22f) / 0.44f).coerceIn(0f, 1f))
    }
    return readerAlpha to cardAlpha
}

/**
 * 方案 A：标注卡片共享容器无缝变形层（iOS Apple Notes 风格）。
 * - 底层原标注卡片/展开浮层在飞行全程隐身（`alpha = 0f`），仅此单卡作为唯一视觉实体起飞与归槽；
 * - 打开时跟随 `readerContentReveal` 直接溶入真实阅读正文/漫画页（零空白白屏闪断）；
 * - 退场时阅读正文 (`0.86->0.30`) 与标注卡 (`0.66->0.22`) 平滑交叠，最后 100% 实心落回原位完成 0.00px 原子交接。
 */
@Composable
internal fun HeroAnnotationCardMorphLayer(
    spec: AnnotationHeroCardSpec,
    startRect: Rect,
    rootDensity: Density,
    activeReaderBookIdState: State<String?>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    readerContentReveal: Animatable<Float, AnimationVector1D>,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    doubleBackWallRect: Rect? = null,
    doubleBackRetargetAnim: Animatable<Float, AnimationVector1D>? = null,
) {
    val startW = startRect.width.coerceAtLeast(16f)
    val startH = startRect.height.coerceAtLeast(16f)
    val startWidthDp = with(rootDensity) { startW.toDp() }
    val startHeightDp = with(rootDensity) { startH.toDp() }
    val borderStrokePx = with(rootDensity) { spec.borderWidthDp.toPx().coerceAtLeast(1f) }
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val morphScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val borderScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val cardFreezeLayer = rememberGraphicsLayer()
    val freezeRecorded = remember(spec.key) { booleanArrayOf(false) }
    val morphContent = spec.renderDoubleBackMorphContent
    val validWallRect = doubleBackWallRect?.takeIf { it.width >= 16f && it.height >= 16f }
    val isLiveDoubleBackMorph = activeReaderBookIdState.value == null &&
        validWallRect != null &&
        morphContent != null &&
        (doubleBackRetargetAnim?.value ?: 0f) > 0.001f

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. 冻结标注卡片内容层：常规开/关书按精确起落位尺寸录制一次 GPU 纹理，飞行全程零文字重排
        if (!isLiveDoubleBackMorph) {
            Box(
                modifier = Modifier
                    .size(width = startWidthDp, height = startHeightDp)
                    .graphicsLayer {
                        val tx = heroExpandX.value.coerceIn(0f, 1f)
                        val ty = heroExpandY.value.coerceIn(0f, 1f)
                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                        val isClosing = activeReaderBookIdState.value == null
                        val cardAlpha = if (!isClosing) {
                            if (spec.centerContentVertically) {
                                1f - heroFlightSmoothstep01(((tAvg - 0.04f) / 0.26f).coerceIn(0f, 1f))
                            } else {
                                computeAnnotationHeroOpenCardAlpha(readerContentReveal.value)
                            }
                        } else {
                            computeAnnotationHeroCloseAlphas(
                                tAvg = tAvg,
                                closeEntryReveal = 1f,
                                centerContentVertically = spec.centerContentVertically,
                            ).second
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
                                (cardW / startW).coerceIn(0.05f, 1.35f)
                            }
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = if (spec.centerContentVertically) {
                                cardLeft + (cardW - startW * scale) * 0.5f
                            } else {
                                cardLeft
                            }
                            translationY = if (spec.centerContentVertically || spec.centerVerticallyAtFullWidth) {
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
                        val tx = heroExpandX.value.coerceIn(0f, 1f)
                        val ty = heroExpandY.value.coerceIn(0f, 1f)
                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                        val isNearRest = tAvg < 0.045f
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (isNearRest) {
                            // Draw crisp live native pixels near rest so there is zero bilinear-texture
                            // softening -> sharp text snap when the Hero overlay unmounts.
                            this@drawWithContent.drawContent()
                        } else if (wPx > 0 && hPx > 0) {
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
        }

        // 1B. 双连返回（Reader -> 标注展开卡 -> 标注墙）同源单实体一镜到底变形层：
        //     与 StatsAnnotationItemZoomModal 正常缩回共享 1:1 单图/单文 morphT 布局与 popCloseSpringSpec 曲线，
        //     零底栏双字重影、零多出黑边、0.00px 落回原 Bento 槽位。
        if (isLiveDoubleBackMorph) {
            val retargetT = (doubleBackRetargetAnim?.value ?: 0f).coerceIn(0f, 1f)
            val morphT = (1f - retargetT).coerceIn(0f, 1f)
            val wallRectNonNull = validWallRect
            val wallWidthDp = with(rootDensity) { wallRectNonNull.width.coerceAtLeast(16f).toDp() }
            val wallHeightDp = with(rootDensity) { wallRectNonNull.height.coerceAtLeast(16f).toDp() }
            resolveCoverBoxState(morphScratch)
            val curLeft = morphScratch[HeroGeo.CARD_LEFT]
            val curTop = morphScratch[HeroGeo.CARD_TOP]
            val curW = morphScratch[HeroGeo.CARD_W].coerceAtLeast(32f)
            val curH = morphScratch[HeroGeo.CARD_H].coerceAtLeast(32f)
            val curWDp = with(rootDensity) { curW.toDp() }
            val curHDp = with(rootDensity) { curH.toDp() }
            val tx = heroExpandX.value.coerceIn(0f, 1f)
            val ty = heroExpandY.value.coerceIn(0f, 1f)
            val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
            val cardAlpha = computeAnnotationHeroCloseAlphas(
                tAvg = tAvg,
                closeEntryReveal = 1f,
                centerContentVertically = spec.centerContentVertically,
            ).second
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = curLeft
                        translationY = curTop
                        alpha = cardAlpha
                    }
                    .size(width = curWDp, height = curHDp),
            ) {
                morphContent.invoke(
                    morphT,
                    wallWidthDp,
                    wallHeightDp,
                    startWidthDp,
                    startHeightDp,
                )
            }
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
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (doubleBackLeadThumb != null) {
                        Image(
                            bitmap = doubleBackLeadThumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            filterQuality = FilterQuality.High,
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
                                clipToShape = false,
                            ) {
                                TypographicCoverPlaceholder(
                                    book = readerBook,
                                    palette = landingPalette,
                                    isCompact = cardWDp < 72.dp || cardHDp < 96.dp,
                                    // Match `RetiringHeroFlightOverlayLayer` & resting `BookCoverView`:
                                    // only `ComicDetailCover` (`16.dp`) renders large 14sp/4-line typography.
                                    isLarge = startCornerDp >= 15.dp,
                                    // Dissolve small typographic text cleanly during early Hero scale-up so it
                                    // never blows up into coarse stretched letters over reader prose, then fades
                                    // gently back in right as the cover lands to thumbnail size.
                                    contentAlphaProvider = {
                                        val t = ((heroExpandX.value + heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                                        1f - heroFlightSmoothstep01((t - 0.05f) / 0.25f)
                                    },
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
 * 100% solid native iOS UINavigationController-style horizontal Push transition for launching
 * Reader from deep scrolled Detail chapters when the top cover is off-screen:
 * slides cleanly from `+screenW -> 0` on open (`0 -> +screenW` on close) with a crisp 24dp
 * physical left-edge drop shadow and zero mid-air translucency/ghosting.
 */
@Composable
internal fun HeroIosPushReaderTransitionLayer(
    screenW: Float,
    rootDensity: Density,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    readerPaperBgState: State<Color>,
    content: @Composable () -> Unit,
) {
    val edgeShadowWidthPx = with(rootDensity) { 24.dp.toPx().coerceAtLeast(1f) }
    Box(modifier = Modifier.fillMaxSize()) {
        // Soft physical page-edge shadow riding strictly along the incoming Reader's left rim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val p = heroExpandX.value.coerceIn(0f, 1f)
                    if (p <= 0.004f || p >= 0.996f) return@drawBehind
                    val slideX = (1f - p) * screenW
                    val edgeVis = (minOf(p / 0.12f, (1f - p) / 0.12f)).coerceIn(0f, 1f)
                    val shadowLeft = slideX - edgeShadowWidthPx
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.65f to Color.Black.copy(alpha = 0.09f * edgeVis),
                                1.0f to Color.Black.copy(alpha = 0.24f * edgeVis),
                            ),
                            startX = shadowLeft,
                            endX = slideX,
                        ),
                        topLeft = Offset(shadowLeft, 0f),
                        size = Size(edgeShadowWidthPx, size.height),
                    )
                },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = heroExpandX.value.coerceIn(0f, 1f)
                    translationX = if (p >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) 0f else (1f - p) * screenW
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(color = readerPaperBgState.value) },
            )
            content()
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
    shelfBookBoundsResolverState: State<((String) -> Rect?)?>? = null,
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
            val lastKnownRectRef = remember(flight.flightId, flight.startRect) { arrayOf(flight.startRect) }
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

                        val liveStart = when {
                            flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingGrid ||
                                flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingList ->
                                homeFlipHost?.recentReadingBookBoundsResolver?.invoke(flight.book.id)
                                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                            flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.UpdatesList ->
                                homeFlipHost?.updatesBookBoundsResolver?.invoke(flight.book.id)
                                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                            flight.originTabIndex == 1 ->
                                shelfBookBoundsResolverState?.value?.invoke(flight.book.id)
                                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                            else -> null
                        }
                        if (liveStart != null) {
                            lastKnownRectRef[0] = liveStart
                        }
                        val start = liveStart ?: lastKnownRectRef[0]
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
                                val liveStart = when {
                            flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingGrid ||
                                flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingList ->
                                homeFlipHost?.recentReadingBookBoundsResolver?.invoke(flight.book.id)
                                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                            flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.UpdatesList ->
                                homeFlipHost?.updatesBookBoundsResolver?.invoke(flight.book.id)
                                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                            flight.originTabIndex == 1 ->
                                shelfBookBoundsResolverState?.value?.invoke(flight.book.id)
                                    ?.takeIf { it.width >= 8f && it.height >= 8f }
                            else -> null
                        }
                        if (liveStart != null) {
                            lastKnownRectRef[0] = liveStart
                        }
                        val start = liveStart ?: lastKnownRectRef[0]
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
                                isLarge = flight.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.ComicDetailCover,
                                contentAlphaProvider = {
                                    val t = ((flight.expandX.value + flight.expandY.value) * 0.5f).coerceIn(0f, 1f)
                                    1f - heroFlightSmoothstep01((t - 0.05f) / 0.25f)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
