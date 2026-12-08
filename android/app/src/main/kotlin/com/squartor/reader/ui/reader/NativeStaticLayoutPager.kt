package com.squartor.reader.ui.reader

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.asAndroidBitmap
import com.squartor.reader.data.CssLength
import com.squartor.reader.data.CssLengthUnit
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.ImageSizeHint
import com.squartor.reader.data.InlineStyleKind
import com.squartor.reader.data.InlineStyleSpan
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.FULLWIDTH_INDENT
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.applyAlpha
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.buildPageSnippet
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.computeFootnoteBadgeRect
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.computeJapaneseParagraphDimFlags
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.computeJapaneseParagraphHideFlags
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.footnoteRectLocal
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.isBlankOrFullwidthSpace
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.normalizeAndExpandBlocks
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.resolveImageAspectRatio
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.resolveLayoutAlignment
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.trimTrailingLineBreaks
import com.squartor.reader.ui.reader.NativeTextJustifierAndHitTest.buildJustifiedSliceData
import com.squartor.reader.ui.reader.NativeTextJustifierAndHitTest.buildMasterKinsokuToLogicalMap
import com.squartor.reader.ui.reader.NativeTextJustifierAndHitTest.containsCjkOrFullwidth
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ReaderBlockItem(
    val kind: String,
    val text: String,
    val imageSrc: String? = null,
    val inlineSpans: List<InlineStyleSpan> = emptyList(),
    val align: String? = null,
    val noIndent: Boolean = false,
    val imageSizeHint: ImageSizeHint? = null,
)

data class PageFootnoteHit(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String,
    val content: String,
)

sealed interface PageElement {
    val yOffset: Float
    val height: Float

    data class TextSlice(
        val text: CharSequence,
        val isTitle: Boolean,
        override val yOffset: Float,
        override val height: Float,
        val masterLayout: StaticLayout? = null,
        val startLine: Int = 0,
        val endLine: Int = 0,
        val lineTopPx: Int = 0,
        val lineBottomPx: Int = 0,
        val isQuote: Boolean = false,
        val align: String? = null,
        val quoteInsetPx: Float = 0f,
        val cachedWidthPx: Int = 0,
        val cachedColorArgb: Int = 0,
        val startCharOffset: Int = 0,
        val endCharOffset: Int = 0,
        val justifiedData: JustifiedSliceData? = null,
        val footnotes: List<PageFootnoteHit> = emptyList(),
        val hasLeadingIndent: Boolean = false,
        val paraBaseOffset: Int = 0,
        val verticalData: VerticalPageSliceData? = null,
    ) : PageElement

    data class ImageSlice(
        val imageSrc: String,
        override val yOffset: Float,
        override val height: Float,
        val startCharOffset: Int = 0,
        val endCharOffset: Int = 0,
        val maxWidthPx: Float = 0f,
        val align: String? = null,
        val isSmallOrnament: Boolean = false,
    ) : PageElement
}

data class ComposedPage(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val totalPagesInChapter: Int,
    val elements: List<PageElement>,
    val plainSnippet: String,
    val startCharOffset: Int = 0,
    val endCharOffset: Int = 0,
)

typealias PaginatedPage = ComposedPage

data class CharHitResult(
    val sliceIndex: Int,
    val logicalCharOffset: Int,
    val lineRect: ComposeRect,
)

internal data class CjkKernAdjustment(
    val index: Int,
    val advanceEm: Float,
    val drawShiftEm: Float,
)

data class JustifiedDrawRun(
    val text: String,
    val x: Float,
    val styleBits: Int,
    val alphaFactor: Float,
    val isFootnote: Boolean = false,
    val colorArgb: Int? = null,
    val startLogicalOffset: Int = -1,
    val endLogicalOffset: Int = -1,
    val advanceWidth: Float = 0f,
)

data class JustifiedLineDecoration(
    val startX: Float,
    val endX: Float,
    val isUnderline: Boolean,
    val isStrikethrough: Boolean,
    val alphaFactor: Float,
)

data class JustifiedLineData(
    val lineIndex: Int,
    val baselineOffsetPx: Float,
    val runs: List<JustifiedDrawRun>,
    val decorations: List<JustifiedLineDecoration>? = null,
    val footnotes: List<PageFootnoteHit>? = null,
)

data class JustifiedSliceData(
    val lines: List<JustifiedLineData?>,
    val boldTypeface: Typeface?,
)

class NativeStaticLayoutPager(private val appContext: Context? = null) {

    fun paginate(
        chapterIndex: Int,
        chapterTitle: String,
        blocks: List<ReaderBlockItem>,
        style: ReadingStyle,
        contentWidthPx: Int,
        contentHeightPx: Int,
        density: Float,
        imageAspectRatios: Map<String, Float> = emptyMap(),
    ): List<ComposedPage> {
        val ctx = requireNotNull(appContext) { "Context is required for NativeStaticLayoutPager.paginate" }
        return paginateChapter(
            context = ctx,
            chapterIndex = chapterIndex,
            chapterTitle = chapterTitle,
            blocks = blocks,
            style = style,
            contentWidthPx = contentWidthPx,
            contentHeightPx = contentHeightPx,
            density = density,
            imageAspectRatios = imageAspectRatios,
        )
    }

    companion object {
        internal const val WORD_JOINER = '\u2060'
        internal const val DEFAULT_FOOTNOTE_ACCENT_ARGB = 0xFF5B63B7.toInt()

        internal fun drawFootnoteBadgeExact(
            canvas: Canvas,
            label: String,
            rect: RectF,
            baseTextSizePx: Float,
            accentColorArgb: Int,
            alphaMultiplier: Float = 1f,
        ) = NativeLayoutPaintAndCache.drawFootnoteBadgeExact(
            canvas = canvas,
            label = label,
            rect = rect,
            baseTextSizePx = baseTextSizePx,
            accentColorArgb = accentColorArgb,
            alphaMultiplier = alphaMultiplier,
        )

        internal fun applyCjkKinsokuWithSpans(
            text: String,
            spans: List<InlineStyleSpan> = emptyList(),
        ): Pair<String, List<InlineStyleSpan>> =
            NativeLayoutPaintAndCache.applyCjkKinsokuWithSpans(text = text, spans = spans)

        internal fun computeCjkKernAdjustments(text: CharSequence): List<CjkKernAdjustment> =
            NativeLayoutPaintAndCache.computeCjkKernAdjustments(text)

        fun recordImageDimensions(imageSrc: String, width: Int, height: Int) =
            NativeLayoutPaintAndCache.recordImageDimensions(imageSrc, width, height)

        fun recordAspectRatioIfAbsent(imageSrc: String, ratio: Float) =
            NativeLayoutPaintAndCache.recordAspectRatioIfAbsent(imageSrc, ratio)

        fun getCachedAspectRatio(imageSrc: String): Float? =
            NativeLayoutPaintAndCache.getCachedAspectRatio(imageSrc)

        fun getCachedImageDimensions(imageSrc: String): Pair<Int, Int>? =
            NativeLayoutPaintAndCache.getCachedImageDimensions(imageSrc)

        internal data class ResolvedImageLayoutBox(
            val widthPx: Float,
            val heightPx: Float,
            val isSmallOrnament: Boolean,
        )

        internal fun computeImageLayoutBox(
            aspectRatio: Float,
            intrinsicSizePx: Pair<Int, Int>?,
            sizeHint: ImageSizeHint?,
            safeWidthPx: Int,
            safeHeightPx: Int,
            density: Float,
            bodyTextSizePx: Float,
            isImageOnlyChapter: Boolean = false,
            maxHeightFraction: Float = 0.96f,
        ): ResolvedImageLayoutBox {
            val safeW = safeWidthPx.coerceAtLeast(120).toFloat()
            val safeH = safeHeightPx.coerceAtLeast(180).toFloat()
            val safeDensity = density.coerceAtLeast(1f)
            val safeEm = bodyTextSizePx.coerceAtLeast(12f * safeDensity)
            val maxAllowedH = (safeH * maxHeightFraction).coerceAtLeast(64f * safeDensity)
            val minOrnamentPx = 8f * safeDensity

            val exactAspect = intrinsicSizePx
                ?.takeIf { it.first > 0 && it.second > 0 }
                ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.05f, 40f) }
                ?: aspectRatio.coerceIn(0.25f, 4.0f)

            fun resolveLenPx(len: CssLength?, isHorizontal: Boolean): Float? {
                if (len == null || len.unit == CssLengthUnit.AUTO || len.unit == CssLengthUnit.NONE) return null
                if (!len.value.isFinite() || len.value <= 0f) return null
                return when (len.unit) {
                    CssLengthUnit.PX -> len.value * safeDensity
                    CssLengthUnit.EM -> len.value * safeEm
                    CssLengthUnit.PERCENT -> (len.value / 100f) * (if (isHorizontal) safeW else safeH)
                    CssLengthUnit.VW -> (len.value / 100f) * safeW
                    CssLengthUnit.VH -> (len.value / 100f) * safeH
                    CssLengthUnit.AUTO, CssLengthUnit.NONE -> null
                }
            }

            val rawHintW = sizeHint?.width?.takeIf { it.unit != CssLengthUnit.AUTO && it.unit != CssLengthUnit.NONE }
            val rawHintH = sizeHint?.height?.takeIf { it.unit != CssLengthUnit.AUTO && it.unit != CssLengthUnit.NONE }
            val rawMaxW = sizeHint?.maxWidth?.takeIf { it.unit != CssLengthUnit.AUTO && it.unit != CssLengthUnit.NONE }
            val rawMaxH = sizeHint?.maxHeight?.takeIf { it.unit != CssLengthUnit.AUTO && it.unit != CssLengthUnit.NONE }

            val maxBoundW = (resolveLenPx(rawMaxW, isHorizontal = true) ?: safeW).coerceIn(minOrnamentPx, safeW)
            val maxBoundH = (resolveLenPx(rawMaxH, isHorizontal = false) ?: maxAllowedH).coerceIn(minOrnamentPx, maxAllowedH)

            val isFullPercentWidthHint = rawHintW != null &&
                (rawHintW.unit == CssLengthUnit.PERCENT || rawHintW.unit == CssLengthUnit.VW) &&
                rawHintW.value >= 99f
            val isFullPercentHeightHint = rawHintH != null &&
                (rawHintH.unit == CssLengthUnit.PERCENT || rawHintH.unit == CssLengthUnit.VH) &&
                rawHintH.value >= 99f
            val isTinyRaster = intrinsicSizePx != null &&
                intrinsicSizePx.first > 0 && intrinsicSizePx.second > 0 &&
                max(intrinsicSizePx.first, intrinsicSizePx.second) <= 128

            val effectiveHintW = if (isFullPercentWidthHint && isTinyRaster) null else rawHintW
            val effectiveHintH = if (isFullPercentHeightHint && isTinyRaster) null else rawHintH
            val resolvedHintW = resolveLenPx(effectiveHintW, isHorizontal = true)
            val resolvedHintH = resolveLenPx(effectiveHintH, isHorizontal = false)

            if (resolvedHintW != null || resolvedHintH != null) {
                var targetW: Float
                var targetH: Float
                if (resolvedHintW != null && resolvedHintH != null) {
                    val boxW = resolvedHintW.coerceIn(minOrnamentPx, maxBoundW)
                    val boxH = resolvedHintH.coerceIn(minOrnamentPx, maxBoundH)
                    val boxAspect = boxW / boxH
                    if (exactAspect > boxAspect) {
                        targetW = boxW
                        targetH = (boxW / exactAspect).coerceAtLeast(minOrnamentPx)
                    } else {
                        targetH = boxH
                        targetW = (boxH * exactAspect).coerceAtLeast(minOrnamentPx)
                    }
                } else if (resolvedHintW != null) {
                    targetW = resolvedHintW.coerceIn(minOrnamentPx, maxBoundW)
                    targetH = targetW / exactAspect
                    if (targetH > maxBoundH) {
                        targetH = maxBoundH
                        targetW = (targetH * exactAspect).coerceAtMost(maxBoundW)
                    }
                } else {
                    targetH = resolvedHintH!!.coerceIn(minOrnamentPx, maxBoundH)
                    targetW = targetH * exactAspect
                    if (targetW > maxBoundW) {
                        targetW = maxBoundW
                        targetH = (targetW / exactAspect).coerceAtMost(maxBoundH)
                    }
                }
                targetW = targetW.coerceIn(minOrnamentPx, safeW)
                targetH = targetH.coerceIn(minOrnamentPx, maxAllowedH)
                val isSmall = targetW < safeW * 0.65f || targetH < safeH * 0.14f
                return ResolvedImageLayoutBox(
                    widthPx = targetW,
                    heightPx = targetH,
                    isSmallOrnament = isSmall,
                )
            }

            if (intrinsicSizePx != null && intrinsicSizePx.first > 0 && intrinsicSizePx.second > 0) {
                val (iw, ih) = intrinsicSizePx
                val naturalW = iw.toFloat() * safeDensity
                val isThinRule = ih <= 64 && exactAspect >= 3.0f
                val isFullIllustrationCandidate = !isThinRule && (
                    (isImageOnlyChapter && iw >= 260 && ih >= 320) ||
                        (max(iw, ih) >= 420 && naturalW >= maxBoundW * 0.55f)
                    )
                var targetW = if (isFullIllustrationCandidate) {
                    maxBoundW
                } else {
                    min(naturalW, maxBoundW)
                }
                var targetH = targetW / exactAspect
                if (targetH > maxBoundH) {
                    targetH = maxBoundH
                    targetW = (targetH * exactAspect).coerceAtMost(maxBoundW)
                }
                targetW = targetW.coerceIn(minOrnamentPx, safeW)
                targetH = targetH.coerceIn(minOrnamentPx, maxAllowedH)
                val isSmall = isThinRule || targetW < safeW * 0.65f || targetH < safeH * 0.14f
                return ResolvedImageLayoutBox(
                    widthPx = targetW,
                    heightPx = targetH,
                    isSmallOrnament = isSmall,
                )
            }

            var targetW = maxBoundW
            var targetH = if (rawMaxW != null || rawMaxH != null) {
                (targetW / exactAspect).coerceIn(minOrnamentPx, maxBoundH)
            } else {
                (targetW / exactAspect).coerceIn(safeH * 0.18f, maxAllowedH)
            }
            if (targetH > maxBoundH) {
                targetH = maxBoundH
                targetW = (targetH * exactAspect).coerceAtMost(maxBoundW)
            }
            val isSmall = (rawMaxW != null || rawMaxH != null) && (targetW < safeW * 0.65f || targetH < safeH * 0.14f)
            return ResolvedImageLayoutBox(
                widthPx = targetW,
                heightPx = targetH,
                isSmallOrnament = isSmall,
            )
        }

        fun resolveTypeface(
            context: Context,
            customFontPath: String?,
            weight: Int,
        ): Typeface = NativeLayoutPaintAndCache.resolveTypeface(
            context = context,
            customFontPath = customFontPath,
            weight = weight,
        )

        fun createBodyPaint(
            context: Context,
            style: ReadingStyle,
            density: Float,
            textColorArgb: Int,
        ): TextPaint = NativeLayoutPaintAndCache.createBodyPaint(
            context = context,
            style = style,
            density = density,
            textColorArgb = textColorArgb,
        )

        fun createTitlePaint(
            context: Context,
            style: ReadingStyle,
            density: Float,
            textColorArgb: Int,
        ): TextPaint = NativeLayoutPaintAndCache.createTitlePaint(
            context = context,
            style = style,
            density = density,
            textColorArgb = textColorArgb,
        )

        fun buildStaticLayout(
            text: CharSequence,
            paint: TextPaint,
            widthPx: Int,
            lineHeightMultiplier: Float,
            isTitle: Boolean,
            alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        ): StaticLayout = NativeLayoutPaintAndCache.buildStaticLayout(
            text = text,
            paint = paint,
            widthPx = widthPx,
            lineHeightMultiplier = lineHeightMultiplier,
            isTitle = isTitle,
            alignment = alignment,
        )

        internal fun adaptEpubColorForPaper(rawArgb: Int, isPaperDark: Boolean): Int? =
            NativeLayoutPaintAndCache.adaptEpubColorForPaper(rawArgb, isPaperDark)

        fun drawTextSlice(
            canvas: Canvas,
            slice: PageElement.TextSlice,
            contentWidthPx: Int,
            xOffset: Float,
            bodyPaint: TextPaint,
            titlePaint: TextPaint,
            style: ReadingStyle,
            yShift: Float = 0f,
            footnoteAccentArgb: Int = DEFAULT_FOOTNOTE_ACCENT_ARGB,
            hiddenFootnoteCenterX: Float = Float.NaN,
            hiddenFootnoteCenterY: Float = Float.NaN,
        ) = NativeTextJustifierAndHitTest.drawTextSlice(
            canvas = canvas,
            slice = slice,
            contentWidthPx = contentWidthPx,
            xOffset = xOffset,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
            style = style,
            yShift = yShift,
            footnoteAccentArgb = footnoteAccentArgb,
            hiddenFootnoteCenterX = hiddenFootnoteCenterX,
            hiddenFootnoteCenterY = hiddenFootnoteCenterY,
        )

        fun findPageIndexForCharOffset(
            pages: List<ComposedPage>,
            charOffset: Int,
        ): Int = NativeTextJustifierAndHitTest.findPageIndexForCharOffset(pages, charOffset)

        fun hitTestLogicalCharOffset(
            page: ComposedPage,
            touchX: Float,
            touchY: Float,
            horizontalMarginPx: Float = 0f,
            topMarginPx: Float = 0f,
            bodyPaint: TextPaint? = null,
            titlePaint: TextPaint? = null,
        ): CharHitResult? = NativeTextJustifierAndHitTest.hitTestLogicalCharOffset(
            page = page,
            touchX = touchX,
            touchY = touchY,
            horizontalMarginPx = horizontalMarginPx,
            topMarginPx = topMarginPx,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
        )

        fun expandSelectionToClause(
            page: ComposedPage,
            anchorOffset: Int,
        ): IntRange = NativeTextJustifierAndHitTest.expandSelectionToClause(page, anchorOffset)

        internal fun resolveJustifiedLineRangeX(
            lineData: JustifiedLineData,
            startLogicalOffset: Int,
            endLogicalOffset: Int,
            measureRunPrefix: ((run: JustifiedDrawRun, endIndex: Int) -> Float)? = null,
        ): Pair<Float, Float>? = NativeTextJustifierAndHitTest.resolveJustifiedLineRangeX(
            lineData = lineData,
            startLogicalOffset = startLogicalOffset,
            endLogicalOffset = endLogicalOffset,
            measureRunPrefix = measureRunPrefix,
        )

        fun resolveCharRangeRects(
            page: ComposedPage,
            startOffset: Int,
            endOffset: Int,
            horizontalMarginPx: Float = 0f,
            topMarginPx: Float = 0f,
            bodyPaint: TextPaint? = null,
            titlePaint: TextPaint? = null,
        ): List<ComposeRect> = NativeTextJustifierAndHitTest.resolveCharRangeRects(
            page = page,
            startOffset = startOffset,
            endOffset = endOffset,
            horizontalMarginPx = horizontalMarginPx,
            topMarginPx = topMarginPx,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
        )

        fun extractTextForLogicalRange(
            page: ComposedPage,
            startOffset: Int,
            endOffset: Int,
        ): String = NativeTextJustifierAndHitTest.extractTextForLogicalRange(
            page = page,
            startOffset = startOffset,
            endOffset = endOffset,
        )

        fun extractPagePlainTextWithOffsets(
            page: ComposedPage,
        ): Pair<String, Int> = NativeTextJustifierAndHitTest.extractPagePlainTextWithOffsets(page)

        fun extractChapterLogicalText(
            chapterIndex: Int,
            chapterTitle: String,
            blocks: List<ReaderBlockItem>,
        ): String = NativeTextJustifierAndHitTest.extractChapterLogicalText(
            chapterIndex = chapterIndex,
            chapterTitle = chapterTitle,
            blocks = blocks,
        )

        fun paginateChapter(
            context: Context,
            chapterIndex: Int,
            chapterTitle: String,
            blocks: List<ReaderBlockItem>,
            style: ReadingStyle,
            contentWidthPx: Int,
            contentHeightPx: Int,
            density: Float,
            imageAspectRatios: Map<String, Float> = emptyMap(),
            textColorArgb: Int = android.graphics.Color.WHITE,
            footnoteAccentArgb: Int = DEFAULT_FOOTNOTE_ACCENT_ARGB,
        ): List<ComposedPage> {
            val safeWidth = contentWidthPx.coerceAtLeast(120)
            val safeHeight = contentHeightPx.coerceAtLeast(180)
            val cleanChapterTitle = chapterTitle.trim().ifEmpty { "第 ${chapterIndex + 1} 章" }
            val textLuma = (((textColorArgb ushr 16) and 0xFF) * 0.299f +
                ((textColorArgb ushr 8) and 0xFF) * 0.587f +
                (textColorArgb and 0xFF) * 0.114f)
            val isPaperDark = textLuma >= 128f

            val bodyPaint = createBodyPaint(context, style, density, textColorArgb)
            val titlePaint = createTitlePaint(context, style, density, textColorArgb)
            val boldBodyTypeface = resolveTypeface(
                context = context,
                customFontPath = style.fontPath,
                weight = (style.fontWeightValue + 260).coerceIn(600, 900),
            )
            val paginationScratch = NativeLayoutPaginationScratch(bodyPaint, boldBodyTypeface)
            val paragraphSpacingPx = (style.paragraphSpacing.coerceIn(0f, 30f) * density)
                .coerceAtLeast(0f)
            val titleBottomSpacingPx = max(paragraphSpacingPx * 1.45f, 12f * density)
            val defaultQuoteInsetPx = 14f * density

            val expandedBlocks = normalizeAndExpandBlocks(chapterIndex, cleanChapterTitle, blocks)
            if (expandedBlocks.isEmpty()) {
                val fallbackLayout = buildStaticLayout(
                    text = cleanChapterTitle,
                    paint = titlePaint,
                    widthPx = safeWidth,
                    lineHeightMultiplier = style.lineHeight,
                    isTitle = true,
                )
                val fallbackHeight = fallbackLayout.height.toFloat().coerceAtLeast(titlePaint.textSize * 1.4f)
                val fallbackTitle = PageElement.TextSlice(
                    text = cleanChapterTitle,
                    isTitle = true,
                    yOffset = 0f,
                    height = fallbackHeight,
                    masterLayout = fallbackLayout,
                    startLine = 0,
                    endLine = (fallbackLayout.lineCount - 1).coerceAtLeast(0),
                    lineTopPx = 0,
                    lineBottomPx = fallbackLayout.height,
                    cachedWidthPx = safeWidth,
                    cachedColorArgb = textColorArgb,
                )
                return listOf(
                    ComposedPage(
                        chapterIndex = chapterIndex,
                        chapterTitle = cleanChapterTitle,
                        pageIndex = 0,
                        totalPagesInChapter = 1,
                        elements = listOf(fallbackTitle),
                        plainSnippet = cleanChapterTitle,
                    )
                )
            }

            if (style.verticalWriting) {
                return VerticalTextLayoutEngine.paginateVerticalChapter(
                    chapterIndex = chapterIndex,
                    cleanChapterTitle = cleanChapterTitle,
                    expandedBlocks = expandedBlocks,
                    style = style,
                    density = density,
                    safeWidth = safeWidth,
                    safeHeight = safeHeight,
                    textColorArgb = textColorArgb,
                    isPaperDark = isPaperDark,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    boldBodyTypeface = boldBodyTypeface,
                    imageAspectRatios = imageAspectRatios,
                )
            }

            val rawPages = mutableListOf<Triple<List<PageElement>, Int, Int>>()
            var currentElements = mutableListOf<PageElement>()
            var currentY = 0f
            var pageMinOffset = Int.MAX_VALUE
            var pageMaxOffset = 0
            var chapterLogicalOffset = 0

            fun recordPageSpan(startOffset: Int, endOffset: Int) {
                if (startOffset < pageMinOffset) pageMinOffset = startOffset
                if (endOffset > pageMaxOffset) pageMaxOffset = endOffset
            }

            fun flushCurrentPage() {
                if (currentElements.isNotEmpty()) {
                    val safeStart = if (pageMinOffset == Int.MAX_VALUE) 0 else pageMinOffset
                    val safeEnd = max(safeStart, pageMaxOffset)
                    rawPages.add(Triple(currentElements.toList(), safeStart, safeEnd))
                    currentElements = mutableListOf()
                    currentY = 0f
                    pageMinOffset = Int.MAX_VALUE
                    pageMaxOffset = 0
                }
            }

            // Pre-scan chapter paragraphs once when `hideJapaneseText` or `dimJapaneseText` is active so bilingual
            // CN/JP pairing can accurately dim or hide Japanese originals with zero false positives on pure-CN/JP books.
            val needJapaneseParagraphScan = style.hideJapaneseText || style.dimJapaneseText
            var chapterJapaneseDimFlags: BooleanArray? = null
            var chapterJapaneseHideFlags: BooleanArray? = null
            if (needJapaneseParagraphScan) {
                val allParaTexts = ArrayList<String>(expandedBlocks.size * 2)
                val allParaIsTitle = ArrayList<Boolean>(expandedBlocks.size * 2)
                for (blk in expandedBlocks) {
                    val kl = blk.kind.trim().lowercase()
                    val imgBlk = kl == "image" || (!blk.imageSrc.isNullOrBlank() && blk.text.isBlank())
                    if (imgBlk) continue
                    val titleBlk = kl == "title"
                    val norm = blk.text.replace("\r\n", "\n").replace('\r', '\n')
                    val lines = if (!norm.contains('\n')) listOf(norm) else norm.split('\n')
                    for (line in lines) {
                        var s = 0
                        while (s < line.length && isBlankOrFullwidthSpace(line[s])) s++
                        var e = line.length
                        while (e > s && isBlankOrFullwidthSpace(line[e - 1])) e--
                        if (e > s) {
                            allParaTexts.add(line.substring(s, e))
                            allParaIsTitle.add(titleBlk)
                        }
                    }
                }
                if (style.hideJapaneseText) {
                    val titleMask = BooleanArray(allParaIsTitle.size) { allParaIsTitle[it] }
                    chapterJapaneseHideFlags = computeJapaneseParagraphHideFlags(allParaTexts, titleMask)
                } else if (style.dimJapaneseText) {
                    chapterJapaneseDimFlags = computeJapaneseParagraphDimFlags(allParaTexts)
                }
            }
            var chapterParaScanIndex = 0

            val isImageOnlyChapter = expandedBlocks.isNotEmpty() && expandedBlocks.all { blk ->
                val kl = blk.kind.trim().lowercase()
                kl == "image" || (!blk.imageSrc.isNullOrBlank() && blk.text.isBlank())
            }

            for (block in expandedBlocks) {
                val kindLower = block.kind.trim().lowercase()
                val isImageBlock = kindLower == "image" ||
                    (!block.imageSrc.isNullOrBlank() && block.text.isBlank())

                if (isImageBlock) {
                    val src = (block.imageSrc ?: block.text).trim()
                    if (src.isEmpty()) continue

                    val imgStartOffset = chapterLogicalOffset
                    val imgEndOffset = imgStartOffset + 1
                    chapterLogicalOffset = imgEndOffset

                    val aspect = resolveImageAspectRatio(src, imageAspectRatios)
                    val intrinsicDims = getCachedImageDimensions(src)
                    val imageBox = computeImageLayoutBox(
                        aspectRatio = aspect,
                        intrinsicSizePx = intrinsicDims,
                        sizeHint = block.imageSizeHint,
                        safeWidthPx = safeWidth,
                        safeHeightPx = safeHeight,
                        density = density,
                        bodyTextSizePx = bodyPaint.textSize,
                        isImageOnlyChapter = isImageOnlyChapter,
                        maxHeightFraction = 0.96f,
                    )
                    val desiredHeight = imageBox.heightPx
                    val sliceMaxWidth = if (imageBox.widthPx < safeWidth - 1f) imageBox.widthPx else 0f

                    val remaining = safeHeight - currentY
                    if (currentElements.isNotEmpty() && desiredHeight > remaining) {
                        if (!imageBox.isSmallOrnament && remaining >= max(desiredHeight * 0.68f, 96f * density)) {
                            val fittedHeight = remaining.coerceAtLeast(72f * density)
                            val fittedMaxWidth = if (sliceMaxWidth > 0f && desiredHeight > 0f) {
                                min(sliceMaxWidth, sliceMaxWidth * (fittedHeight / desiredHeight))
                            } else {
                                sliceMaxWidth
                            }
                            currentElements.add(
                                PageElement.ImageSlice(
                                    imageSrc = src,
                                    yOffset = currentY,
                                    height = fittedHeight,
                                    startCharOffset = imgStartOffset,
                                    endCharOffset = imgEndOffset,
                                    maxWidthPx = fittedMaxWidth,
                                    align = block.align,
                                    isSmallOrnament = imageBox.isSmallOrnament,
                                )
                            )
                            recordPageSpan(imgStartOffset, imgEndOffset)
                            flushCurrentPage()
                            continue
                        } else {
                            flushCurrentPage()
                        }
                    }

                    val finalHeight = min(desiredHeight, safeHeight.toFloat())
                    val isVerticallyCenteredSolo = currentElements.isEmpty() &&
                        !imageBox.isSmallOrnament &&
                        finalHeight >= safeHeight * 0.60f
                    val centeredY = if (isVerticallyCenteredSolo) {
                        ((safeHeight - finalHeight) * 0.5f).coerceAtLeast(0f)
                    } else {
                        currentY
                    }
                    currentElements.add(
                        PageElement.ImageSlice(
                            imageSrc = src,
                            yOffset = centeredY,
                            height = finalHeight,
                            startCharOffset = imgStartOffset,
                            endCharOffset = imgEndOffset,
                            maxWidthPx = sliceMaxWidth,
                            align = block.align,
                            isSmallOrnament = imageBox.isSmallOrnament,
                        )
                    )
                    recordPageSpan(imgStartOffset, imgEndOffset)
                    currentY = centeredY + finalHeight + paragraphSpacingPx
                    if (currentY >= safeHeight - 4f || isVerticallyCenteredSolo) {
                        flushCurrentPage()
                    }
                    continue
                }

                val isTitle = kindLower == "title" ||
                    kindLower == "heading" ||
                    kindLower == "h1" ||
                    kindLower == "h2" ||
                    kindLower == "h3" ||
                    kindLower == "subtitle"
                val isQuote = kindLower == "quote"
                val blockAlign = block.align
                val layoutAlignment = resolveLayoutAlignment(blockAlign)
                val quoteInsetPx = if (isQuote) defaultQuoteInsetPx else 0f
                val layoutWidthPx = (safeWidth - quoteInsetPx.roundToInt()).coerceAtLeast(64)

                val normalizedBlockText = block.text
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                val hasSingleLine = !normalizedBlockText.contains('\n')
                val rawParagraphs = if (hasSingleLine) listOf(normalizedBlockText) else normalizedBlockText.split('\n')

                var paraOffsetInBlock = 0
                for (rawPara in rawParagraphs) {
                    val paraStartInBlock = paraOffsetInBlock
                    val paraEndInBlock = paraOffsetInBlock + rawPara.length
                    paraOffsetInBlock = paraEndInBlock + 1

                    var leadTrim = 0
                    while (leadTrim < rawPara.length && isBlankOrFullwidthSpace(rawPara[leadTrim])) {
                        leadTrim++
                    }
                    var endTrim = rawPara.length
                    while (endTrim > leadTrim && isBlankOrFullwidthSpace(rawPara[endTrim - 1])) {
                        endTrim--
                    }
                    if (endTrim <= leadTrim) continue
                    val trimmed = rawPara.substring(leadTrim, endTrim)
                    // Keep chapterLogicalOffset stable across Normal/Dim/Hide toggles so reading anchor & bookmarks stay exact.
                    val paraBaseOffset = chapterLogicalOffset
                    chapterLogicalOffset += trimmed.length + 1
                    val paraIdxInChapter = chapterParaScanIndex++
                    if (!isTitle && style.hideJapaneseText && (chapterJapaneseHideFlags?.getOrNull(paraIdxInChapter) == true)) {
                        continue
                    }

                    val shouldIndent = !isTitle &&
                        !block.noIndent &&
                        style.firstLineIndent &&
                        layoutAlignment == Layout.Alignment.ALIGN_NORMAL
                    val indentPrefixLen = if (shouldIndent) FULLWIDTH_INDENT.length else 0
                    val baseText = if (shouldIndent) "$FULLWIDTH_INDENT$trimmed" else trimmed

                    // Map block-level inline spans into this paragraph's baseText coordinates
                    val localSpans = if (block.inlineSpans.isEmpty()) {
                        emptyList()
                    } else {
                        val trimmedLen = trimmed.length
                        block.inlineSpans.mapNotNull { sp ->
                            val relStart = (sp.start - paraStartInBlock - leadTrim).coerceIn(0, trimmedLen)
                            val relEnd = (sp.end - paraStartInBlock - leadTrim).coerceIn(0, trimmedLen)
                            if (relEnd > relStart) {
                                sp.copy(
                                    start = relStart + indentPrefixLen,
                                    end = relEnd + indentPrefixLen,
                                )
                            } else {
                                null
                            }
                        }
                    }

                    val (kinsokuText, kinsokuSpans) = applyCjkKinsokuWithSpans(baseText, localSpans)
                    val logicalOffsetAtKinsokuIdx = IntArray(kinsokuText.length + 1)
                    run {
                        var logicalCount = 0
                        var nonJoinerCount = 0
                        for (k in 0 until kinsokuText.length) {
                            logicalOffsetAtKinsokuIdx[k] = logicalCount
                            val ch = kinsokuText[k]
                            if (ch != WORD_JOINER) {
                                if (nonJoinerCount >= indentPrefixLen) {
                                    logicalCount++
                                }
                                nonJoinerCount++
                            }
                        }
                        logicalOffsetAtKinsokuIdx[kinsokuText.length] = logicalCount
                    }
                    val kernAdjustments = computeCjkKernAdjustments(kinsokuText)
                    val dimJapanese = !isTitle && !style.hideJapaneseText && style.dimJapaneseText &&
                        (chapterJapaneseDimFlags?.getOrNull(paraIdxInChapter) == true)
                    val quoteDimAlpha = if (isQuote && !dimJapanese) 0.88f else 1f

                    val formattedText: CharSequence = if (
                        kinsokuSpans.isEmpty() &&
                        kernAdjustments.isEmpty() &&
                        !dimJapanese &&
                        quoteDimAlpha >= 0.999f
                    ) {
                        kinsokuText
                    } else {
                        SpannableString(kinsokuText).apply {
                            if (dimJapanese) {
                                setSpan(
                                    ForegroundColorSpan(applyAlpha(textColorArgb, 0.38f)),
                                    0,
                                    length,
                                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                )
                            } else if (quoteDimAlpha < 0.999f) {
                                setSpan(
                                    ForegroundColorSpan(applyAlpha(textColorArgb, quoteDimAlpha)),
                                    0,
                                    length,
                                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                )
                            }

                            for (sp in kinsokuSpans) {
                                val s = sp.start.coerceIn(0, length)
                                val e = sp.end.coerceIn(0, length)
                                if (e <= s) continue
                                when (sp.kind) {
                                    InlineStyleKind.BOLD -> setSpan(
                                        NativeLayoutCustomTypefaceStyleSpan(customTypeface = boldBodyTypeface),
                                        s,
                                        e,
                                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                    )
                                    InlineStyleKind.ITALIC -> setSpan(
                                        NativeLayoutCustomTypefaceStyleSpan(customTypeface = null, italicSkewX = -0.18f),
                                        s,
                                        e,
                                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                    )
                                    InlineStyleKind.UNDERLINE -> setSpan(
                                        UnderlineSpan(),
                                        s,
                                        e,
                                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                    )
                                    InlineStyleKind.STRIKETHROUGH -> setSpan(
                                        StrikethroughSpan(),
                                        s,
                                        e,
                                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                    )
                                    InlineStyleKind.CODE -> {
                                        setSpan(
                                            TypefaceSpan("monospace"),
                                            s,
                                            e,
                                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                        )
                                        setSpan(
                                            RelativeSizeSpan(0.92f),
                                            s,
                                            e,
                                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                        )
                                    }
                                    InlineStyleKind.COLOR -> {
                                        val rawColor = sp.colorArgb
                                        val adapted = if (rawColor != null) adaptEpubColorForPaper(rawColor, isPaperDark) else null
                                        if (adapted != null) {
                                            setSpan(
                                                ForegroundColorSpan(adapted),
                                                s,
                                                e,
                                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                            )
                                        }
                                    }
                                    InlineStyleKind.FONT_SCALE -> {
                                        val scale = sp.fontScale
                                        if (scale != null && kotlin.math.abs(scale - 1f) > 0.04f) {
                                            setSpan(
                                                RelativeSizeSpan(scale.coerceIn(0.78f, 1.60f)),
                                                s,
                                                e,
                                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                            )
                                        }
                                    }
                                    InlineStyleKind.FOOTNOTE_REF -> {
                                        val rawLabel = sp.noteLabel ?: kinsokuText.substring(s, e)
                                        val label = EpubStreamEngine.normalizeFootnoteBadgeLabel(rawLabel)
                                        setSpan(
                                            NativeLayoutFootnoteBadgeSpan(
                                                label = label,
                                                accentColorArgb = footnoteAccentArgb,
                                            ),
                                            s,
                                            e,
                                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                        )
                                    }
                                }
                            }

                            for (adj in kernAdjustments) {
                                if (adj.index in 0 until length) {
                                    setSpan(
                                        NativeLayoutCjkPunctuationKernSpan(
                                            advanceEm = adj.advanceEm,
                                            drawShiftEm = adj.drawShiftEm,
                                        ),
                                        adj.index,
                                        adj.index + 1,
                                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                                    )
                                }
                            }
                        }
                    }

                    val paint = if (isTitle) titlePaint else bodyPaint
                    val layout = buildStaticLayout(
                        text = formattedText,
                        paint = paint,
                        widthPx = layoutWidthPx,
                        lineHeightMultiplier = style.lineHeight,
                        isTitle = isTitle,
                        alignment = layoutAlignment,
                    )

                    val totalLines = layout.lineCount
                    if (totalLines <= 0) continue

                    val alphaFactor = when {
                        dimJapanese -> 0.38f
                        quoteDimAlpha < 0.999f -> quoteDimAlpha
                        else -> 1f
                    }
                    val canJustifyParagraph = !isTitle &&
                        layoutAlignment == Layout.Alignment.ALIGN_NORMAL &&
                        totalLines > 1 &&
                        containsCjkOrFullwidth(kinsokuText) &&
                        kinsokuSpans.none { it.kind == InlineStyleKind.FONT_SCALE }
                    val kernByIndex = if (canJustifyParagraph && kernAdjustments.isNotEmpty()) {
                        HashMap<Int, CjkKernAdjustment>(kernAdjustments.size * 2).apply {
                            for (adj in kernAdjustments) {
                                put(adj.index, adj)
                            }
                        }
                    } else {
                        null
                    }

                    // Keep titles paired with at least one body line on the same page
                    if (isTitle && currentElements.isNotEmpty()) {
                        val minTitleSpace = layout.height + (bodyPaint.textSize * style.lineHeight)
                        if (currentY + min(minTitleSpace, safeHeight * 0.45f) > safeHeight) {
                            flushCurrentPage()
                        }
                    }

                    var startLine = 0
                    while (startLine < totalLines) {
                        val availableHeight = safeHeight - currentY
                        val firstLineHeight = (layout.getLineBottom(startLine) - layout.getLineTop(startLine)).toFloat()

                        if (firstLineHeight > availableHeight && currentElements.isNotEmpty()) {
                            flushCurrentPage()
                            continue
                        }

                        var endLine = startLine
                        while (endLine + 1 < totalLines) {
                            val nextHeight = (layout.getLineBottom(endLine + 1) - layout.getLineTop(startLine)).toFloat()
                            if (nextHeight <= (safeHeight - currentY) + 0.5f) {
                                endLine++
                            } else {
                                break
                            }
                        }

                        val charStart = layout.getLineStart(startLine)
                        val charEnd = layout.getLineEnd(endLine)
                        val sliceStartOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[charStart.coerceIn(0, kinsokuText.length)]
                        val sliceEndOffset = max(
                            sliceStartOffset,
                            paraBaseOffset + logicalOffsetAtKinsokuIdx[charEnd.coerceIn(0, kinsokuText.length)],
                        )
                        val sliceSeq = trimTrailingLineBreaks(
                            formattedText.subSequence(charStart, charEnd)
                        )
                        val lineTopPx = layout.getLineTop(startLine)
                        val lineBottomPx = layout.getLineBottom(endLine)
                        val sliceHeight = (lineBottomPx - lineTopPx).toFloat().coerceAtLeast(1f)

                        if (sliceSeq.isNotEmpty()) {
                            val justifiedData = if (canJustifyParagraph) {
                                buildJustifiedSliceData(
                                    kinsokuText = kinsokuText,
                                    layout = layout,
                                    startLine = startLine,
                                    endLine = endLine,
                                    lineTopPx = lineTopPx,
                                    effectiveWidth = layoutWidthPx,
                                    basePaint = bodyPaint,
                                    boldBodyTypeface = boldBodyTypeface,
                                    kinsokuSpans = kinsokuSpans,
                                    kernByIndex = kernByIndex,
                                    alphaFactor = alphaFactor,
                                    hasLeadingIndent = shouldIndent,
                                    isPaperDark = isPaperDark,
                                    paraBaseOffset = paraBaseOffset,
                                    logicalOffsetAtKinsokuIdx = logicalOffsetAtKinsokuIdx,
                                    scratch = paginationScratch,
                                )
                            } else {
                                null
                            }
                            val sliceFootnotes = if (kinsokuSpans.none { it.kind == InlineStyleKind.FOOTNOTE_REF }) {
                                emptyList()
                            } else {
                                val hits = ArrayList<PageFootnoteHit>()
                                val justifiedLines = justifiedData?.lines
                                if (justifiedLines != null) {
                                    for (ld in justifiedLines) {
                                        if (ld?.footnotes != null) {
                                            hits.addAll(ld.footnotes)
                                        }
                                    }
                                }
                                for (sp in kinsokuSpans) {
                                    if (sp.kind != InlineStyleKind.FOOTNOTE_REF) continue
                                    val content = sp.noteContent ?: continue
                                    val pos = sp.start.coerceIn(0, kinsokuText.length)
                                    if (pos < charStart || pos >= charEnd) continue
                                    val lineIdx = layout.getLineForOffset(pos)
                                    if (lineIdx < startLine || lineIdx > endLine) continue
                                    val relIdx = lineIdx - startLine
                                    if (justifiedLines?.getOrNull(relIdx) != null) continue
                                    val rawLabel = sp.noteLabel ?: kinsokuText.substring(sp.start, sp.end.coerceAtMost(kinsokuText.length))
                                    val xLeft = layout.getPrimaryHorizontal(pos)
                                    val baselineRel = (layout.getLineBaseline(lineIdx) - lineTopPx).toFloat()
                                    val badgeRect = footnoteRectLocal.get()!!
                                    val label = computeFootnoteBadgeRect(xLeft, baselineRel, rawLabel, paint, badgeRect)
                                    hits.add(
                                        PageFootnoteHit(
                                            left = badgeRect.left,
                                            top = badgeRect.top,
                                            right = badgeRect.right,
                                            bottom = badgeRect.bottom,
                                            label = label,
                                            content = content,
                                        ),
                                    )
                                }
                                hits
                            }
                            currentElements.add(
                                PageElement.TextSlice(
                                    text = sliceSeq,
                                    isTitle = isTitle,
                                    yOffset = currentY,
                                    height = sliceHeight,
                                    masterLayout = layout,
                                    startLine = startLine,
                                    endLine = endLine,
                                    lineTopPx = lineTopPx,
                                    lineBottomPx = lineBottomPx,
                                    isQuote = isQuote,
                                    align = blockAlign,
                                    quoteInsetPx = quoteInsetPx,
                                    cachedWidthPx = layoutWidthPx,
                                    cachedColorArgb = paint.color,
                                    startCharOffset = sliceStartOffset,
                                    endCharOffset = sliceEndOffset,
                                    justifiedData = justifiedData,
                                    footnotes = sliceFootnotes,
                                    hasLeadingIndent = shouldIndent,
                                    paraBaseOffset = paraBaseOffset,
                                )
                            )
                            recordPageSpan(sliceStartOffset, sliceEndOffset)
                        }

                        currentY += sliceHeight
                        val reachedParagraphEnd = (endLine == totalLines - 1)
                        if (reachedParagraphEnd) {
                            currentY += if (isTitle) titleBottomSpacingPx else paragraphSpacingPx
                        } else {
                            flushCurrentPage()
                        }
                        startLine = endLine + 1
                    }
                }

                // If block also carried an inline image alongside text
                if (!block.imageSrc.isNullOrBlank() && block.text.isNotBlank()) {
                    val src = block.imageSrc.trim()
                    val imgStartOffset = chapterLogicalOffset
                    val imgEndOffset = imgStartOffset + 1
                    chapterLogicalOffset = imgEndOffset
                    val aspect = resolveImageAspectRatio(src, imageAspectRatios)
                    val intrinsicDims = getCachedImageDimensions(src)
                    val imageBox = computeImageLayoutBox(
                        aspectRatio = aspect,
                        intrinsicSizePx = intrinsicDims,
                        sizeHint = block.imageSizeHint,
                        safeWidthPx = safeWidth,
                        safeHeightPx = safeHeight,
                        density = density,
                        bodyTextSizePx = bodyPaint.textSize,
                        isImageOnlyChapter = false,
                        maxHeightFraction = 0.86f,
                    )
                    val desiredHeight = imageBox.heightPx
                    val sliceMaxWidth = if (imageBox.widthPx < safeWidth - 1f) imageBox.widthPx else 0f
                    if (currentElements.isNotEmpty() && currentY + desiredHeight > safeHeight) {
                        flushCurrentPage()
                    }
                    val finalHeight = min(desiredHeight, safeHeight.toFloat())
                    currentElements.add(
                        PageElement.ImageSlice(
                            imageSrc = src,
                            yOffset = currentY,
                            height = finalHeight,
                            startCharOffset = imgStartOffset,
                            endCharOffset = imgEndOffset,
                            maxWidthPx = sliceMaxWidth,
                            align = block.align,
                            isSmallOrnament = imageBox.isSmallOrnament,
                        )
                    )
                    recordPageSpan(imgStartOffset, imgEndOffset)
                    currentY += finalHeight + paragraphSpacingPx
                }
            }

            flushCurrentPage()

            if (rawPages.isEmpty()) {
                val fallbackLayout = buildStaticLayout(
                    text = cleanChapterTitle,
                    paint = titlePaint,
                    widthPx = safeWidth,
                    lineHeightMultiplier = style.lineHeight,
                    isTitle = true,
                )
                rawPages.add(
                    Triple(
                        listOf(
                            PageElement.TextSlice(
                                text = cleanChapterTitle,
                                isTitle = true,
                                yOffset = 0f,
                                height = fallbackLayout.height.toFloat().coerceAtLeast(titlePaint.textSize * 1.4f),
                                masterLayout = fallbackLayout,
                                startLine = 0,
                                endLine = (fallbackLayout.lineCount - 1).coerceAtLeast(0),
                                lineTopPx = 0,
                                lineBottomPx = fallbackLayout.height,
                                cachedWidthPx = safeWidth,
                                cachedColorArgb = textColorArgb,
                            )
                        ),
                        0,
                        cleanChapterTitle.length,
                    )
                )
            }

            val totalPages = rawPages.size
            return rawPages.mapIndexed { idx, (elements, pageStart, pageEnd) ->
                ComposedPage(
                    chapterIndex = chapterIndex,
                    chapterTitle = cleanChapterTitle,
                    pageIndex = idx,
                    totalPagesInChapter = totalPages,
                    elements = elements,
                    plainSnippet = buildPageSnippet(elements, cleanChapterTitle),
                    startCharOffset = pageStart,
                    endCharOffset = pageEnd,
                )
            }
        }

        /**
         * O(N) zero-relayout fast path for paragraphSpacing slider drags (~0.01ms): shifts only
         * element [yOffset] values in place while reusing existing StaticLayout & CJK justifiedData.
         */
        fun repositionFixedPageParagraphSpacing(
            page: ComposedPage,
            paragraphSpacingDp: Float,
            density: Float,
            contentHeightPx: Int,
        ): ComposedPage {
            if (page.elements.isEmpty()) return page
            val paragraphSpacingPx = (paragraphSpacingDp.coerceIn(0f, 30f) * density).coerceAtLeast(0f)
            val titleBottomSpacingPx = max(paragraphSpacingPx * 1.45f, 12f * density)
            val isSingleElementImagePage = page.elements.size == 1 &&
                page.elements.first() is PageElement.ImageSlice
            if (isSingleElementImagePage) return page
            val outElements = ArrayList<PageElement>(page.elements.size)
            var currentY = 0f
            val safeHeight = contentHeightPx.coerceAtLeast(120).toFloat()
            val maxPreviewY = safeHeight + 280f
            for (el in page.elements) {
                if (currentY > maxPreviewY) break
                when (el) {
                    is PageElement.TextSlice -> {
                        outElements.add(el.copy(yOffset = currentY))
                        currentY += el.height.coerceAtLeast(1f) +
                            if (el.isTitle) titleBottomSpacingPx else paragraphSpacingPx
                    }
                    is PageElement.ImageSlice -> {
                        outElements.add(el.copy(yOffset = currentY))
                        currentY += el.height.coerceAtLeast(1f) + paragraphSpacingPx
                    }
                }
            }
            return page.copy(elements = outElements)
        }

        /**
         * Reflows ONLY the frozen elements of [snapshotPage] (~300-500 chars) under [previewStyle]
         * without touching or re-paginating the rest of the chapter. Preserves CJK justification,
         * punctuation kerning, inline bold/italic/underline/color/footnote spans, quote bars, and
         * centered single-image geometry while allowing enlarged text to overflow cleanly past the
         * bottom edge of the viewport.
         *
         * When [isInteractiveDrag] is true, skips expensive per-character [buildJustifiedSliceData]
         * so 144Hz slider drags stay <3ms; finger lift runs with [isInteractiveDrag] = false for a
         * pixel-exact justified handoff to the re-paginated chapter.
         */
        fun composeFixedPagePreview(
            context: Context,
            snapshotPage: ComposedPage,
            previewStyle: ReadingStyle,
            density: Float,
            contentWidthPx: Int,
            contentHeightPx: Int,
            textColorArgb: Int,
            footnoteAccentArgb: Int,
            isPaperDark: Boolean,
            bodyPaint: TextPaint,
            titlePaint: TextPaint,
            isInteractiveDrag: Boolean = false,
        ): ComposedPage {
            val safeWidth = contentWidthPx.coerceAtLeast(120)
            val safeHeight = contentHeightPx.coerceAtLeast(120)
            val paragraphSpacingPx = (previewStyle.paragraphSpacing.coerceIn(0f, 30f) * density).coerceAtLeast(0f)
            val titleBottomSpacingPx = max(paragraphSpacingPx * 1.45f, 12f * density)
            val defaultQuoteInsetPx = 14f * density
            val boldBodyTypeface = resolveTypeface(
                context = context,
                customFontPath = previewStyle.fontPath,
                weight = (previewStyle.fontWeightValue + 260).coerceIn(600, 900),
            )
            val paginationScratch = NativeLayoutPaginationScratch(bodyPaint, boldBodyTypeface)
            val maxPreviewY = safeHeight.toFloat() + 280f
            val baseAlpha = ((textColorArgb ushr 24) and 0xFF).coerceAtLeast(1)
            val isSingleElementImagePage = snapshotPage.elements.size == 1 &&
                snapshotPage.elements.first() is PageElement.ImageSlice

            val outElements = ArrayList<PageElement>(snapshotPage.elements.size)
            var currentY = 0f

            for (el in snapshotPage.elements) {
                if (currentY > maxPreviewY) break
                when (el) {
                    is PageElement.TextSlice -> {
                        if (el.text.isEmpty()) continue
                        val insetPx = if (el.isQuote) (el.quoteInsetPx.takeIf { it > 1f } ?: defaultQuoteInsetPx) else 0f
                        val layoutWidthPx = (safeWidth - insetPx.roundToInt()).coerceAtLeast(64)
                        val alignment = resolveLayoutAlignment(el.align)
                        val paint = if (el.isTitle) titlePaint else bodyPaint
                        val rawStr = el.text.toString()
                        val textLen = rawStr.length

                        var alphaFactor = 1f
                        var hasFontScale = false
                        var kinsokuSpans: List<InlineStyleSpan> = emptyList()
                        var kernByIndex: HashMap<Int, CjkKernAdjustment>? = null
                        val formattedText: CharSequence = if (el.text is Spanned) {
                            val spanned = el.text
                            val copy = SpannableString(spanned)
                            val extractedSpans = ArrayList<InlineStyleSpan>(4)
                            val codeRanges = ArrayList<IntRange>(2)
                            for (span in copy.getSpans(0, textLen, Any::class.java)) {
                                val s = copy.getSpanStart(span).coerceIn(0, textLen)
                                val e = copy.getSpanEnd(span).coerceIn(s, textLen)
                                if (e <= s) continue
                                when (span) {
                                    is TypefaceSpan -> {
                                        if (span.family == "monospace") {
                                            extractedSpans.add(InlineStyleSpan(s, e, InlineStyleKind.CODE))
                                            codeRanges.add(s until e)
                                        }
                                    }
                                    is NativeLayoutCustomTypefaceStyleSpan -> {
                                        if (span.customTypeface != null) {
                                            extractedSpans.add(InlineStyleSpan(s, e, InlineStyleKind.BOLD))
                                            val flags = copy.getSpanFlags(span)
                                            copy.removeSpan(span)
                                            copy.setSpan(
                                                NativeLayoutCustomTypefaceStyleSpan(
                                                    customTypeface = boldBodyTypeface,
                                                    italicSkewX = span.italicSkewX,
                                                ),
                                                s,
                                                e,
                                                flags,
                                            )
                                        }
                                        if (span.italicSkewX != 0f) {
                                            extractedSpans.add(InlineStyleSpan(s, e, InlineStyleKind.ITALIC))
                                        }
                                    }
                                    is UnderlineSpan -> extractedSpans.add(InlineStyleSpan(s, e, InlineStyleKind.UNDERLINE))
                                    is StrikethroughSpan -> extractedSpans.add(InlineStyleSpan(s, e, InlineStyleKind.STRIKETHROUGH))
                                    is NativeLayoutFootnoteBadgeSpan -> extractedSpans.add(
                                        InlineStyleSpan(
                                            start = s,
                                            end = e,
                                            kind = InlineStyleKind.FOOTNOTE_REF,
                                            noteLabel = span.label,
                                            noteContent = "",
                                        )
                                    )
                                    is NativeLayoutCjkPunctuationKernSpan -> {
                                        val map = kernByIndex ?: HashMap<Int, CjkKernAdjustment>(8).also { kernByIndex = it }
                                        map[s] = CjkKernAdjustment(s, span.advanceEm, span.drawShiftEm)
                                    }
                                    is ForegroundColorSpan -> {
                                        if (s == 0 && e == textLen) {
                                            val fgAlpha = (span.foregroundColor ushr 24) and 0xFF
                                            alphaFactor = (fgAlpha.toFloat() / baseAlpha.toFloat()).coerceIn(0.15f, 1f)
                                        } else {
                                            extractedSpans.add(
                                                InlineStyleSpan(s, e, InlineStyleKind.COLOR, colorArgb = span.foregroundColor)
                                            )
                                        }
                                    }
                                    is RelativeSizeSpan -> {
                                        val isCodeSize = codeRanges.any { it.first == s && it.last + 1 == e }
                                        if (!isCodeSize && abs(span.sizeChange - 0.92f) > 0.005f) {
                                            hasFontScale = true
                                            extractedSpans.add(
                                                InlineStyleSpan(s, e, InlineStyleKind.FONT_SCALE, fontScale = span.sizeChange)
                                            )
                                        }
                                    }
                                }
                            }
                            kinsokuSpans = extractedSpans
                            copy
                        } else {
                            el.text
                        }

                        val layout = buildStaticLayout(
                            text = formattedText,
                            paint = paint,
                            widthPx = layoutWidthPx,
                            lineHeightMultiplier = previewStyle.lineHeight,
                            isTitle = el.isTitle,
                            alignment = alignment,
                        )
                        val totalLines = layout.lineCount
                        if (totalLines <= 0) continue

                        val sliceHasLeadingIndent = el.startLine == 0 && el.hasLeadingIndent
                        val canJustify = !isInteractiveDrag &&
                            !el.isTitle &&
                            alignment == Layout.Alignment.ALIGN_NORMAL &&
                            totalLines > 1 &&
                            containsCjkOrFullwidth(rawStr) &&
                            !hasFontScale
                        val justifiedData = if (canJustify) {
                            val logMap = buildMasterKinsokuToLogicalMap(rawStr, sliceHasLeadingIndent)
                            buildJustifiedSliceData(
                                kinsokuText = rawStr,
                                layout = layout,
                                startLine = 0,
                                endLine = totalLines - 1,
                                lineTopPx = 0,
                                effectiveWidth = layoutWidthPx,
                                basePaint = bodyPaint,
                                boldBodyTypeface = boldBodyTypeface,
                                kinsokuSpans = kinsokuSpans,
                                kernByIndex = kernByIndex,
                                alphaFactor = alphaFactor,
                                hasLeadingIndent = sliceHasLeadingIndent,
                                isPaperDark = isPaperDark,
                                paraBaseOffset = el.startCharOffset,
                                logicalOffsetAtKinsokuIdx = logMap,
                                scratch = paginationScratch,
                            )
                        } else {
                            null
                        }

                        val sliceHeight = layout.height.toFloat().coerceAtLeast(1f)
                        outElements.add(
                            PageElement.TextSlice(
                                text = formattedText,
                                isTitle = el.isTitle,
                                yOffset = currentY,
                                height = sliceHeight,
                                masterLayout = layout,
                                startLine = 0,
                                endLine = totalLines - 1,
                                lineTopPx = 0,
                                lineBottomPx = layout.height,
                                isQuote = el.isQuote,
                                align = el.align,
                                quoteInsetPx = insetPx,
                                cachedWidthPx = layoutWidthPx,
                                cachedColorArgb = paint.color,
                                startCharOffset = el.startCharOffset,
                                endCharOffset = el.endCharOffset,
                                justifiedData = justifiedData,
                                footnotes = emptyList(),
                                hasLeadingIndent = sliceHasLeadingIndent,
                                paraBaseOffset = el.startCharOffset,
                            )
                        )
                        currentY += sliceHeight + if (el.isTitle) titleBottomSpacingPx else paragraphSpacingPx
                    }

                    is PageElement.ImageSlice -> {
                        val bmp = ReaderImageCache.getBitmap(el.imageSrc)?.asAndroidBitmap()?.takeIf { !it.isRecycled }
                        val intrinsicDims = getCachedImageDimensions(el.imageSrc)
                        val exactAspect = if (el.isSmallOrnament && intrinsicDims != null && intrinsicDims.first > 0 && intrinsicDims.second > 0) {
                            (intrinsicDims.first.toFloat() / intrinsicDims.second.toFloat()).coerceIn(0.05f, 40f)
                        } else {
                            getCachedAspectRatio(el.imageSrc)
                                ?: if (bmp != null && bmp.height > 0) {
                                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.25f, 4.0f)
                                } else {
                                    (safeWidth.toFloat() / el.height.coerceAtLeast(64f)).coerceIn(0.25f, 4.0f)
                                }
                        }
                        val effectiveBoxWidth = if (el.maxWidthPx > 0f) {
                            min(el.maxWidthPx, safeWidth.toFloat())
                        } else {
                            safeWidth.toFloat()
                        }
                        val desiredHeight = if (el.isSmallOrnament) {
                            (effectiveBoxWidth / exactAspect).coerceIn(8f * density, safeHeight * 0.96f)
                        } else {
                            (effectiveBoxWidth / exactAspect).coerceIn(safeHeight * 0.18f, safeHeight * 0.96f)
                        }
                        val finalHeight = min(desiredHeight, safeHeight.toFloat())
                        val drawY = if (isSingleElementImagePage && !el.isSmallOrnament && finalHeight >= safeHeight * 0.60f) {
                            ((safeHeight - finalHeight) * 0.5f).coerceAtLeast(0f)
                        } else {
                            currentY
                        }
                        outElements.add(
                            el.copy(
                                yOffset = drawY,
                                height = finalHeight,
                                maxWidthPx = if (el.maxWidthPx > 0f) effectiveBoxWidth else 0f,
                            )
                        )
                        currentY = drawY + finalHeight + paragraphSpacingPx
                    }
                }
            }

            return snapshotPage.copy(elements = outElements)
        }
    }
}
