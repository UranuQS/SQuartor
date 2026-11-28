package com.squartor.reader.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.text.LineBreakConfig
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.text.style.ReplacementSpan
import android.util.Base64
import android.util.LruCache
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.InlineStyleSpan
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeStaticLayoutPager.Companion.WORD_JOINER
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class NativeLayoutCjkPunctuationKernSpan(
    val advanceEm: Float,
    val drawShiftEm: Float,
) : ReplacementSpan() {
    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        if (fm != null) {
            val pfm = paint.fontMetricsInt
            fm.ascent = pfm.ascent
            fm.descent = pfm.descent
            fm.top = pfm.top
            fm.bottom = pfm.bottom
            fm.leading = pfm.leading
        }
        return (paint.textSize * advanceEm).roundToInt().coerceAtLeast(1)
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val shiftedX = x + paint.textSize * drawShiftEm
        canvas.drawText(text, start, end, shiftedX, y.toFloat(), paint)
    }
}

internal class NativeLayoutCustomTypefaceStyleSpan(
    val customTypeface: Typeface?,
    val italicSkewX: Float = 0f,
) : MetricAffectingSpan() {
    override fun updateMeasureState(textPaint: TextPaint) {
        apply(textPaint)
    }

    override fun updateDrawState(tp: TextPaint) {
        apply(tp)
    }

    private fun apply(paint: TextPaint) {
        if (customTypeface != null) {
            paint.typeface = customTypeface
        }
        if (italicSkewX != 0f) {
            paint.textSkewX = italicSkewX
        }
    }
}

internal class NativeLayoutFootnoteBadgeSpan(
    val label: String,
    val accentColorArgb: Int,
) : ReplacementSpan() {
    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        if (fm != null) {
            val pfm = paint.fontMetricsInt
            fm.ascent = pfm.ascent
            fm.descent = pfm.descent
            fm.top = pfm.top
            fm.bottom = pfm.bottom
            fm.leading = pfm.leading
        }
        return NativeLayoutPaintAndCache.measureFootnoteBadgeWidth(label, paint).roundToInt().coerceAtLeast(1)
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val hidden = NativeLayoutPaintAndCache.footnoteSpanHiddenCenterLocal.get()!!
        NativeLayoutPaintAndCache.drawFootnoteBadgeCanvas(
            canvas = canvas,
            label = label,
            x = x,
            baselineY = y.toFloat(),
            basePaint = paint,
            accentColorArgb = accentColorArgb,
            hiddenCenterX = hidden[0],
            hiddenCenterY = hidden[1],
        )
    }
}

internal class NativeLayoutPaginationScratch(
    private val baseBodyPaint: TextPaint,
    private val boldTypeface: Typeface,
) {
    val styledPaint = TextPaint(baseBodyPaint)
    val noLsPaint = TextPaint(baseBodyPaint).apply { letterSpacing = 0f }
    val bounds = Rect()

    fun prepareStyledPaint(styleBits: Int) {
        styledPaint.set(baseBodyPaint)
        if ((styleBits and NativeLayoutPaintAndCache.STYLE_CODE) != 0) {
            styledPaint.typeface = if ((styleBits and NativeLayoutPaintAndCache.STYLE_BOLD) != 0) {
                NativeLayoutPaintAndCache.monospaceBoldTypeface
            } else {
                Typeface.MONOSPACE
            }
            styledPaint.textSize = baseBodyPaint.textSize * 0.92f
        } else if ((styleBits and NativeLayoutPaintAndCache.STYLE_BOLD) != 0) {
            styledPaint.typeface = boldTypeface
        }
        if ((styleBits and NativeLayoutPaintAndCache.STYLE_ITALIC) != 0) {
            styledPaint.textSkewX = -0.18f
        }
    }

    fun prepareNoLsPaint(styleBits: Int) {
        prepareStyledPaint(styleBits)
        noLsPaint.set(styledPaint)
        noLsPaint.letterSpacing = 0f
    }
}

internal object ReaderPreloadCache {
    private data class BlocksKey(val bookId: String, val chapterIndex: Int)
    private data class PagesKey(val bookId: String, val chapterIndex: Int, val signature: String)

    private val lock = Any()
    private val blocksCache = object : LruCache<BlocksKey, List<ReaderBlockItem>>(24) {}
    private val pagesCache = object : LruCache<PagesKey, List<ComposedPage>>(24) {}

    private fun normalizeSignature(signature: String): String {
        val firstHash = signature.indexOf('#')
        if (firstHash < 0) return "$signature#0"
        val secondHash = signature.indexOf('#', firstHash + 1)
        return if (secondHash < 0) signature else signature.substring(0, secondHash)
    }

    fun trimMemory(level: Int) {
        if (level < 20) return
        synchronized(lock) {
            if (level >= 60) {
                blocksCache.evictAll()
                pagesCache.evictAll()
            } else {
                blocksCache.trimToSize(10)
                pagesCache.trimToSize(10)
            }
        }
    }

    fun getBlocks(bookId: String, chapterIndex: Int): List<ReaderBlockItem>? =
        synchronized(lock) { blocksCache.get(BlocksKey(bookId, chapterIndex)) }

    fun putBlocks(bookId: String, chapterIndex: Int, blocks: List<ReaderBlockItem>) {
        synchronized(lock) { blocksCache.put(BlocksKey(bookId, chapterIndex), blocks) }
    }

    fun getPages(bookId: String, chapterIndex: Int, signature: String): List<ComposedPage>? =
        synchronized(lock) { pagesCache.get(PagesKey(bookId, chapterIndex, normalizeSignature(signature))) }

    fun putPages(bookId: String, chapterIndex: Int, signature: String, pages: List<ComposedPage>) {
        synchronized(lock) { pagesCache.put(PagesKey(bookId, chapterIndex, normalizeSignature(signature)), pages) }
    }

    fun buildPaginationSignature(
        bookId: String,
        style: ReadingStyle,
        topMarginPx: Int,
        contentWidthPx: Int,
        contentHeightPx: Int,
        textArgb: Int,
    ): String {
        return listOf(
            bookId,
            style.fontSize,
            style.fontWeightValue,
            style.lineHeight,
            style.paragraphSpacing,
            style.letterSpacing,
            style.pageMargin,
            style.verticalMargin,
            topMarginPx,
            style.firstLineIndent,
            style.dimJapaneseText,
            style.fontPath.orEmpty(),
            contentWidthPx,
            contentHeightPx,
            textArgb,
        ).joinToString("|")
    }
}

internal object NativeLayoutPaintAndCache {
    private const val ASSET_VARIABLE_FONT = "fonts/NotoSansSC-VF.ttf"
    internal const val FULLWIDTH_INDENT = "\u3000\u3000"
    internal const val STYLE_BOLD = 1 shl 0
    internal const val STYLE_ITALIC = 1 shl 1
    internal const val STYLE_UNDERLINE = 1 shl 2
    internal const val STYLE_STRIKETHROUGH = 1 shl 3
    internal const val STYLE_CODE = 1 shl 4
    internal const val STYLE_FOOTNOTE = 1 shl 5

    private val footnoteScratchPaintLocal = ThreadLocal.withInitial {
        Paint(Paint.ANTI_ALIAS_FLAG)
    }
    internal val footnoteRectLocal = ThreadLocal.withInitial { RectF() }
    internal val footnoteSpanHiddenCenterLocal = ThreadLocal.withInitial { FloatArray(2) { Float.NaN } }

    internal fun computeFootnoteBadgeRect(
        x: Float,
        baselineY: Float,
        label: String,
        basePaint: Paint,
        outRect: RectF,
    ): String {
        val clean = EpubStreamEngine.normalizeFootnoteBadgeLabel(label)
        val textSize = basePaint.textSize.coerceAtLeast(16f)
        val sideMargin = (textSize * 0.06f).coerceAtLeast(1.5f)
        val badgePaint = footnoteScratchPaintLocal.get()!!
        val pillHeight = (textSize * 0.50f).coerceAtLeast(11f)
        badgePaint.typeface = Typeface.DEFAULT_BOLD
        badgePaint.textSize = (textSize * 0.38f).coerceAtLeast(9f)
        badgePaint.letterSpacing = 0f
        val labelWidth = badgePaint.measureText(clean)
        val hPad = pillHeight * 0.24f
        val pillWidth = max(labelWidth + hPad * 2f, pillHeight)
        // True top-right exponent superscript aligned with upper glyph corner
        val supCenterY = baselineY - textSize * 0.64f
        val left = x + sideMargin
        val top = supCenterY - pillHeight * 0.5f
        outRect.set(left, top, left + pillWidth, top + pillHeight)
        return clean
    }

    internal fun measureFootnoteBadgeWidth(
        label: String,
        basePaint: Paint,
    ): Float {
        val clean = EpubStreamEngine.normalizeFootnoteBadgeLabel(label)
        val textSize = basePaint.textSize.coerceAtLeast(16f)
        val badgePaint = footnoteScratchPaintLocal.get()!!
        val sideMargin = (textSize * 0.06f).coerceAtLeast(1.5f)
        val pillHeight = (textSize * 0.50f).coerceAtLeast(11f)
        badgePaint.typeface = Typeface.DEFAULT_BOLD
        badgePaint.textSize = (textSize * 0.38f).coerceAtLeast(9f)
        badgePaint.letterSpacing = 0f
        val labelWidth = badgePaint.measureText(clean)
        val hPad = pillHeight * 0.24f
        return max(labelWidth + hPad * 2f, pillHeight) + sideMargin * 2f
    }

    internal fun drawFootnoteBadgeExact(
        canvas: Canvas,
        label: String,
        rect: RectF,
        baseTextSizePx: Float,
        accentColorArgb: Int,
        alphaMultiplier: Float = 1f,
    ) {
        val a = alphaMultiplier.coerceIn(0f, 1f)
        if (a <= 0.001f) return
        val clean = EpubStreamEngine.normalizeFootnoteBadgeLabel(label)
        val badgePaint = footnoteScratchPaintLocal.get()!!
        val textSize = baseTextSizePx.coerceAtLeast(16f)
        badgePaint.typeface = Typeface.DEFAULT_BOLD
        badgePaint.textSize = (textSize * 0.38f).coerceAtLeast(9f)
        badgePaint.letterSpacing = 0f
        val radius = rect.height() * 0.5f

        // Borderless soft translucent badge fill (no outer circle stroke line)
        badgePaint.style = Paint.Style.FILL
        badgePaint.color = applyAlpha(accentColorArgb, 0.16f * a)
        canvas.drawRoundRect(rect, radius, radius, badgePaint)

        badgePaint.textAlign = Paint.Align.CENTER
        badgePaint.color = applyAlpha(accentColorArgb, 0.96f * a)
        val fm = badgePaint.fontMetrics
        val textBaseline = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(clean, rect.centerX(), textBaseline, badgePaint)
        badgePaint.textAlign = Paint.Align.LEFT
    }

    internal fun drawFootnoteBadgeCanvas(
        canvas: Canvas,
        label: String,
        x: Float,
        baselineY: Float,
        basePaint: Paint,
        accentColorArgb: Int,
        hiddenCenterX: Float = Float.NaN,
        hiddenCenterY: Float = Float.NaN,
    ) {
        val rect = footnoteRectLocal.get()!!
        computeFootnoteBadgeRect(x, baselineY, label, basePaint, rect)
        if (!hiddenCenterX.isNaN() && !hiddenCenterY.isNaN() &&
            abs(rect.centerX() - hiddenCenterX) <= 6f &&
            abs(rect.centerY() - hiddenCenterY) <= 6f
        ) {
            return
        }
        drawFootnoteBadgeExact(
            canvas = canvas,
            label = label,
            rect = rect,
            baseTextSizePx = basePaint.textSize,
            accentColorArgb = accentColorArgb,
            alphaMultiplier = 1f,
        )
    }

    // Line-start prohibited punctuation (CLREQ / JIS X 4051 kinsoku)
    internal val lineStartProhibitedChars = setOf(
        '、', '，', '。', '．', '·', '；', '：', '？', '！', '‽', '％', '‰',
        '）', '］', '｝', '〉', '》', '」', '』', '】', '〕', '〗', '〙', '〛',
        '”', '’', '›', '»', 'ゝ', 'ゞ', 'ー',
        'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ッ', 'ャ', 'ュ', 'ョ', 'ヮ', 'ヵ', 'ヶ',
        'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'っ', 'ゃ', 'ゅ', 'ょ', 'ゎ', '～',
    )

    // Line-end prohibited opening punctuation
    internal val lineEndProhibitedChars = setOf(
        '（', '［', '｛', '〈', '《', '「', '『', '【', '〔', '〖', '〘', '〚',
        '“', '‘', '‹', '«', '￥', '＄',
    )

    // Fullwidth punctuation with ~0.44em trailing dead space on the right side
    internal val rightSparseCjkPunctuation = setOf(
        '，', '。', '、', '；', '：', '）', '］', '｝', '〉', '》', '」', '』', '】', '〕', '”', '’',
    )

    // Fullwidth punctuation with ~0.44em leading dead space on the left side
    internal val leftSparseCjkPunctuation = setOf(
        '（', '［', '｛', '〈', '《', '「', '『', '【', '〔', '“', '‘',
    )

    private val allFullwidthClusterPunctuation = rightSparseCjkPunctuation +
        leftSparseCjkPunctuation +
        setOf('？', '！')

    private val typefaceCache = object : LruCache<String, Typeface>(64) {}
    private val aspectRatioCache = object : LruCache<String, Float>(256) {}

    private val inlineImgTagRegex = Regex(
        """<img\b[^>]*?\bsrc\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Inserts Unicode Word Joiners (\u2060) to enforce CJK kinsoku rules across all Android API levels
     * (including API 26-32 where LineBreakConfig is unavailable) and remaps InlineStyleSpan offsets.
     */
    internal fun applyCjkKinsokuWithSpans(
        text: String,
        spans: List<InlineStyleSpan> = emptyList(),
    ): Pair<String, List<InlineStyleSpan>> {
        if (text.length <= 1) return text to spans
        val sb = StringBuilder(text.length + 16)
        val charPositions = IntArray(text.length)
        var consecutiveBoundRun = 0

        for (i in text.indices) {
            val ch = text[i]
            val prev = if (i > 0) text[i - 1] else '\u0000'

            val bindWithPrev = if (i > 0 &&
                prev != WORD_JOINER &&
                ch != WORD_JOINER &&
                !prev.isWhitespace() &&
                prev != '\u3000' &&
                consecutiveBoundRun < 3
            ) {
                lineStartProhibitedChars.contains(ch) ||
                    lineEndProhibitedChars.contains(prev) ||
                    (ch == '—' && prev == '—') ||
                    (ch == '…' && prev == '…')
            } else {
                false
            }

            if (bindWithPrev) {
                sb.append(WORD_JOINER)
                consecutiveBoundRun++
            } else {
                consecutiveBoundRun = 0
            }

            charPositions[i] = sb.length
            sb.append(ch)
        }

        if (sb.length == text.length) return text to spans
        val outText = sb.toString()
        if (spans.isEmpty()) return outText to emptyList()

        val remapped = spans.mapNotNull { span ->
            val s = span.start.coerceIn(0, text.length)
            val e = span.end.coerceIn(0, text.length)
            if (e <= s) {
                null
            } else {
                val newStart = charPositions[s]
                val newEnd = charPositions[e - 1] + 1
                if (newEnd > newStart) span.copy(start = newStart, end = newEnd) else null
            }
        }
        return outText to remapped
    }

    /**
     * Computes non-distorting advance compressions for consecutive CJK fullwidth punctuation
     * (CLREQ / Apple Books contextual punctuation spacing), skipping invisible Word Joiners.
     */
    internal fun computeCjkKernAdjustments(text: CharSequence): List<CjkKernAdjustment> {
        if (text.length < 2) return emptyList()
        val adjustments = mutableListOf<CjkKernAdjustment>()
        var i = 0
        while (i < text.length) {
            val curr = text[i]
            if (curr == WORD_JOINER) {
                i++
                continue
            }
            var nextIdx = i + 1
            while (nextIdx < text.length && text[nextIdx] == WORD_JOINER) {
                nextIdx++
            }
            if (nextIdx < text.length) {
                val next = text[nextIdx]
                if (rightSparseCjkPunctuation.contains(curr) &&
                    allFullwidthClusterPunctuation.contains(next)
                ) {
                    // Trim trailing right sidebearing on the first mark (e.g., ”。 / ）， / ：“)
                    adjustments.add(
                        CjkKernAdjustment(
                            index = i,
                            advanceEm = 0.60f,
                            drawShiftEm = 0f,
                        )
                    )
                } else if (leftSparseCjkPunctuation.contains(curr) &&
                    leftSparseCjkPunctuation.contains(next)
                ) {
                    // Tuck consecutive opening marks (e.g., “《 / 「『 / （《) by trimming second mark's left sidebearing
                    adjustments.add(
                        CjkKernAdjustment(
                            index = nextIdx,
                            advanceEm = 0.62f,
                            drawShiftEm = -0.36f,
                        )
                    )
                    i = nextIdx
                    continue
                }
            }
            i++
        }
        return adjustments
    }

    fun recordImageDimensions(imageSrc: String, width: Int, height: Int) {
        if (imageSrc.isNotBlank() && width > 0 && height > 0) {
            val ratio = (width.toFloat() / height.toFloat()).coerceIn(0.25f, 4.0f)
            synchronized(aspectRatioCache) {
                aspectRatioCache.put(imageSrc, ratio)
            }
        }
    }

    fun recordAspectRatioIfAbsent(imageSrc: String, ratio: Float) {
        if (imageSrc.isNotBlank() && ratio > 0f) {
            val clamped = ratio.coerceIn(0.25f, 4.0f)
            synchronized(aspectRatioCache) {
                if (aspectRatioCache.get(imageSrc) == null) {
                    aspectRatioCache.put(imageSrc, clamped)
                }
            }
        }
    }

    fun getCachedAspectRatio(imageSrc: String): Float? {
        if (imageSrc.isBlank()) return null
        synchronized(aspectRatioCache) {
            return aspectRatioCache.get(imageSrc)
        }
    }

    fun resolveTypeface(
        context: Context,
        customFontPath: String?,
        weight: Int,
    ): Typeface {
        val clampedWeight = weight.coerceIn(100, 900)
        val cleanCustomPath = customFontPath?.trim()?.takeIf { it.isNotEmpty() }
        val cacheKey = "${cleanCustomPath ?: ASSET_VARIABLE_FONT}|$clampedWeight"
        synchronized(typefaceCache) {
            typefaceCache.get(cacheKey)?.let { return it }
        }

        val loaded: Typeface = try {
            if (cleanCustomPath != null) {
                val file = File(cleanCustomPath)
                if (file.exists() && file.canRead() && file.length() > 0L) {
                    Typeface.Builder(file)
                        .setFontVariationSettings("'wght' $clampedWeight")
                        .build()
                        ?: Typeface.createFromFile(file)
                } else {
                    buildAssetVariableTypeface(context, clampedWeight)
                }
            } else {
                buildAssetVariableTypeface(context, clampedWeight)
            }
        } catch (_: Throwable) {
            try {
                buildAssetVariableTypeface(context, clampedWeight)
            } catch (_: Throwable) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Typeface.create(Typeface.DEFAULT, clampedWeight, false)
                } else {
                    Typeface.DEFAULT
                }
            }
        }

        synchronized(typefaceCache) {
            typefaceCache.put(cacheKey, loaded)
        }
        return loaded
    }

    private fun buildAssetVariableTypeface(context: Context, weight: Int): Typeface {
        val built = Typeface.Builder(context.assets, ASSET_VARIABLE_FONT)
            .setFontVariationSettings("'wght' ${weight.coerceIn(100, 900)}")
            .build()
        if (built != null) return built
        val base = Typeface.createFromAsset(context.assets, ASSET_VARIABLE_FONT)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, weight.coerceIn(100, 900), false)
        } else {
            base
        }
    }

    fun createBodyPaint(
        context: Context,
        style: ReadingStyle,
        density: Float,
        textColorArgb: Int,
    ): TextPaint {
        val scaledSizePx = (style.fontSize.coerceIn(14f, 32f) * density * 1.06f)
            .coerceAtLeast(12f)
        val weight = style.fontWeightValue.coerceIn(100, 900)
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = scaledSizePx
            typeface = resolveTypeface(context, style.fontPath, weight)
            color = textColorArgb
            letterSpacing = (style.letterSpacing / style.fontSize.coerceAtLeast(10f))
                .coerceIn(0f, 0.25f)
        }
    }

    fun createTitlePaint(
        context: Context,
        style: ReadingStyle,
        density: Float,
        textColorArgb: Int,
    ): TextPaint {
        val scaledSizePx = (style.fontSize.coerceIn(14f, 32f) * density * 1.40f)
            .coerceAtLeast(16f)
        val titleWeight = (style.fontWeightValue + 200).coerceIn(600, 900)
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = scaledSizePx
            typeface = resolveTypeface(context, style.fontPath, titleWeight)
            color = textColorArgb
            letterSpacing = (style.letterSpacing / style.fontSize.coerceAtLeast(10f))
                .coerceIn(0f, 0.25f)
        }
    }

    fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        lineHeightMultiplier: Float,
        isTitle: Boolean,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(64)
        val fm = paint.fontMetrics
        val naturalLineHeight = (fm.descent - fm.ascent).coerceAtLeast(1f)
        val effectiveMultiplier = if (isTitle) {
            1.35f
        } else {
            lineHeightMultiplier.coerceIn(1.2f, 2.6f)
        }
        val targetLineHeight = paint.textSize * effectiveMultiplier
        val extraSpacing = (targetLineHeight - naturalLineHeight).coerceAtLeast(0f)

        val builder = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setLineSpacing(extraSpacing, 1.0f)
            .setIncludePad(false)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)

        val shouldJustify = !isTitle && alignment == Layout.Alignment.ALIGN_NORMAL
        applyBreakStrategyAndJustification(builder, shouldJustify)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val wordStyle = if (isTitle) {
                LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE
            } else {
                LineBreakConfig.LINE_BREAK_WORD_STYLE_NONE
            }
            val lineBreakConfig = LineBreakConfig.Builder()
                .setLineBreakStyle(LineBreakConfig.LINE_BREAK_STYLE_STRICT)
                .setLineBreakWordStyle(wordStyle)
                .build()
            builder.setLineBreakConfig(lineBreakConfig)
        }

        return builder.build()
    }

    private fun applyBreakStrategyAndJustification(
        builder: StaticLayout.Builder,
        justify: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            if (justify) {
                builder.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_WORD)
            }
        } else {
            applyLegacyBreakStrategyAndJustification(builder, justify)
        }
    }

    @SuppressLint("WrongConstant")
    private fun applyLegacyBreakStrategyAndJustification(
        builder: StaticLayout.Builder,
        justify: Boolean,
    ) {
        builder.setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
        if (justify) {
            builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        }
    }

    internal val monospaceBoldTypeface: Typeface by lazy {
        Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    internal fun resolveLayoutAlignment(align: String?): Layout.Alignment {
        return when (align?.lowercase()) {
            "center" -> Layout.Alignment.ALIGN_CENTER
            "right" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
    }

    internal fun normalizeAndExpandBlocks(
        chapterIndex: Int,
        chapterTitle: String,
        blocks: List<ReaderBlockItem>,
    ): List<ReaderBlockItem> {
        val out = mutableListOf<ReaderBlockItem>()
        val cleanTitle = chapterTitle.trim()
        val normTitle = cleanTitle.replace(Regex("""[\s\u3000()（）\[\]【】]+"""), "")

        val isImageOnlyChapter = blocks.isNotEmpty() && blocks.all {
            it.kind.equals("image", ignoreCase = true) || (!it.imageSrc.isNullOrBlank() && it.text.isBlank())
        }
        val firstBlock = blocks.firstOrNull()
        val startsWithCoverImageOnCh0 = chapterIndex == 0 && firstBlock != null && (
            firstBlock.kind.equals("image", ignoreCase = true) ||
                (!firstBlock.imageSrc.isNullOrBlank() && firstBlock.text.isBlank())
            )

        if (cleanTitle.isNotBlank() && !isImageOnlyChapter && !startsWithCoverImageOnCh0) {
            out.add(ReaderBlockItem(kind = "title", text = cleanTitle))
        }

        var skippedDuplicateTitle = false
        for ((idx, block) in blocks.withIndex()) {
            val text = block.text.trim()
            val normText = text.replace(Regex("""[\s\u3000()（）\[\]【】]+"""), "")
            if (!skippedDuplicateTitle && idx < 4 && normTitle.isNotEmpty() && normText == normTitle && block.imageSrc.isNullOrBlank()) {
                skippedDuplicateTitle = true
                continue
            }
            if (block.kind.equals("image", ignoreCase = true) || !block.imageSrc.isNullOrBlank()) {
                out.add(block)
                continue
            }
            val matches = inlineImgTagRegex.findAll(text).toList()
            if (matches.isEmpty()) {
                appendBlockSplitIfHuge(block, out)
            } else {
                var cursor = 0
                for (match in matches) {
                    if (match.range.first > cursor) {
                        val before = text.substring(cursor, match.range.first).trim()
                        if (before.isNotEmpty()) {
                            out.add(ReaderBlockItem(kind = block.kind, text = before, align = block.align, noIndent = block.noIndent))
                        }
                    }
                    val src = match.groupValues.getOrNull(1)?.trim().orEmpty()
                    if (src.isNotEmpty()) {
                        out.add(ReaderBlockItem(kind = "image", text = "", imageSrc = src, align = block.align))
                    }
                    cursor = match.range.last + 1
                }
                if (cursor < text.length) {
                    val after = text.substring(cursor).trim()
                    if (after.isNotEmpty()) {
                        out.add(ReaderBlockItem(kind = block.kind, text = after, align = block.align, noIndent = block.noIndent))
                    }
                }
            }
        }
        return out
    }

    private fun appendBlockSplitIfHuge(
        block: ReaderBlockItem,
        out: MutableList<ReaderBlockItem>,
    ) {
        val text = block.text
        if (text.length <= 2600 || !block.imageSrc.isNullOrBlank()) {
            out.add(block)
            return
        }
        var start = 0
        val n = text.length
        while (start < n) {
            val remaining = n - start
            if (remaining <= 2600) {
                val tail = text.substring(start)
                if (tail.isNotBlank()) {
                    out.add(sliceBlock(block, start, n))
                }
                break
            }
            val minSplit = start + 1000
            val maxSplit = min(start + 2200, n - 1)
            var splitAt = -1
            for (i in maxSplit downTo minSplit) {
                val ch = text[i]
                if (ch == '\n' || ch == '。' || ch == '！' || ch == '？' || ch == '；' ||
                    ch == '.' || ch == '!' || ch == '?' || ch == ';'
                ) {
                    var endIdx = i + 1
                    while (endIdx < n && (text[endIdx] == '”' || text[endIdx] == '"' ||
                            text[endIdx] == '’' || text[endIdx] == '」' || text[endIdx] == '』' ||
                            text[endIdx] == '）' || text[endIdx] == ')')
                    ) {
                        endIdx++
                    }
                    splitAt = endIdx
                    break
                }
            }
            if (splitAt <= start) {
                for (i in maxSplit downTo minSplit) {
                    if (text[i].isWhitespace()) {
                        splitAt = i + 1
                        break
                    }
                }
            }
            if (splitAt <= start) {
                splitAt = min(start + 2000, n)
            }
            if (text.substring(start, splitAt).isNotBlank()) {
                out.add(sliceBlock(block, start, splitAt))
            }
            start = splitAt
        }
    }

    private fun sliceBlock(
        block: ReaderBlockItem,
        start: Int,
        end: Int,
    ): ReaderBlockItem {
        val subText = block.text.substring(start, end)
        val subSpans = if (block.inlineSpans.isEmpty()) {
            emptyList()
        } else {
            block.inlineSpans.mapNotNull { sp ->
                val s = (sp.start - start).coerceIn(0, subText.length)
                val e = (sp.end - start).coerceIn(0, subText.length)
                if (e > s) sp.copy(start = s, end = e) else null
            }
        }
        return block.copy(text = subText, inlineSpans = subSpans)
    }

    internal fun resolveImageAspectRatio(
        imageSrc: String,
        overrides: Map<String, Float>,
    ): Float {
        overrides[imageSrc]?.let { return it.coerceIn(0.25f, 4.0f) }
        getCachedAspectRatio(imageSrc)?.let { return it.coerceIn(0.25f, 4.0f) }

        val decodedRatio: Float? = try {
            when {
                imageSrc.startsWith("sq-epub://", ignoreCase = true) -> {
                    com.squartor.reader.data.EpubStreamEngine.readEpubImageBoundsRatio(imageSrc)
                }
                imageSrc.startsWith("sq-cbz://", ignoreCase = true) -> {
                    com.squartor.reader.data.CbzStreamEngine.readCbzImageBoundsRatio(imageSrc)
                }
                imageSrc.startsWith("sq-mobi://", ignoreCase = true) -> {
                    com.squartor.reader.data.MobiStreamEngine.readMobiImageBoundsRatio(imageSrc)
                }
                imageSrc.startsWith("file://", ignoreCase = true) -> {
                    val path = UriOrFilePath(imageSrc.removePrefix("file://"))
                    decodeBoundsRatioFromFile(path)
                }
                imageSrc.startsWith("/") -> {
                    decodeBoundsRatioFromFile(imageSrc)
                }
                imageSrc.startsWith("data:image/", ignoreCase = true) -> {
                    val commaIdx = imageSrc.indexOf(',')
                    if (commaIdx > 0) {
                        val base64Part = imageSrc.substring(commaIdx + 1)
                        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (opts.outWidth > 0 && opts.outHeight > 0) {
                            opts.outWidth.toFloat() / opts.outHeight.toFloat()
                        } else null
                    } else null
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }

        if (decodedRatio != null && decodedRatio > 0f) {
            val clamped = decodedRatio.coerceIn(0.25f, 4.0f)
            synchronized(aspectRatioCache) {
                aspectRatioCache.put(imageSrc, clamped)
            }
            return clamped
        }
        return 0.75f
    }

    private fun UriOrFilePath(raw: String): String {
        return try {
            java.net.URLDecoder.decode(raw, "UTF-8")
        } catch (_: Throwable) {
            raw
        }
    }

    private fun decodeBoundsRatioFromFile(path: String): Float? {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth.toFloat() / opts.outHeight.toFloat()
        } else {
            null
        }
    }

    internal fun buildPageSnippet(
        elements: List<PageElement>,
        fallbackTitle: String,
    ): String {
        val sb = StringBuilder()
        for (element in elements) {
            if (element is PageElement.TextSlice) {
                val cleaned = trimLeadingTrailingBlank(
                    element.text.toString().replace(WORD_JOINER.toString(), "")
                ).replace(Regex("\\s+"), " ")
                if (cleaned.isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append(" ")
                    sb.append(cleaned)
                    if (sb.length >= 96) break
                }
            }
        }
        val result = sb.toString().trim()
        return if (result.isEmpty()) {
            fallbackTitle
        } else if (result.length > 90) {
            result.substring(0, 90) + "…"
        } else {
            result
        }
    }

    private fun trimLeadingTrailingBlank(input: String): String {
        var start = 0
        var end = input.length
        while (start < end && isBlankOrFullwidthSpace(input[start])) {
            start++
        }
        while (end > start && isBlankOrFullwidthSpace(input[end - 1])) {
            end--
        }
        return if (start == 0 && end == input.length) input else input.substring(start, end)
    }

    internal fun trimTrailingLineBreaks(seq: CharSequence): CharSequence {
        var end = seq.length
        while (end > 0 && (seq[end - 1] == '\n' || seq[end - 1] == '\r')) {
            end--
        }
        return if (end == seq.length) seq else seq.subSequence(0, end)
    }

    internal fun isBlankOrFullwidthSpace(ch: Char): Boolean {
        return ch.isWhitespace() || ch == '\u3000' || ch == '\u00A0' || ch == '\uFEFF'
    }

    internal fun adaptEpubColorForPaper(rawArgb: Int, isPaperDark: Boolean): Int? {
        val alpha = (rawArgb ushr 24) and 0xFF
        if (alpha <= 12) return null
        val r = ((rawArgb ushr 16) and 0xFF) / 255f
        val g = ((rawArgb ushr 8) and 0xFF) / 255f
        val b = (rawArgb and 0xFF) / 255f
        val cMax = maxOf(r, g, b)
        val cMin = minOf(r, g, b)
        val delta = cMax - cMin
        val light = (cMax + cMin) * 0.5f
        val sat = if (delta <= 0.0001f) {
            0f
        } else {
            delta / (1f - kotlin.math.abs(2f * light - 1f)).coerceAtLeast(0.0001f)
        }
        if (sat < 0.12f) {
            if (light < 0.28f || light > 0.85f) return null
            val mapped = ((if (isPaperDark) 0.68f else 0.42f) * 255f).roundToInt().coerceIn(0, 255)
            return (alpha shl 24) or (mapped shl 16) or (mapped shl 8) or mapped
        }
        val hueDeg = when {
            delta <= 0.0001f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val effSat = sat.coerceAtLeast(0.45f).coerceIn(0f, 1f)
        val effLight = if (isPaperDark) {
            light.coerceIn(0.62f, 0.84f)
        } else {
            light.coerceIn(0.24f, 0.46f)
        }
        val c = (1f - kotlin.math.abs(2f * effLight - 1f)) * effSat
        val x = c * (1f - kotlin.math.abs((hueDeg / 60f) % 2f - 1f))
        val m = effLight - c * 0.5f
        val (r1, g1, b1) = when {
            hueDeg < 60f -> Triple(c, x, 0f)
            hueDeg < 120f -> Triple(x, c, 0f)
            hueDeg < 180f -> Triple(0f, c, x)
            hueDeg < 240f -> Triple(0f, x, c)
            hueDeg < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val outR = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val outG = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val outB = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (alpha shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    internal fun applyAlpha(colorArgb: Int, factor: Float): Int {
        val origAlpha = (colorArgb ushr 24) and 0xFF
        val newAlpha = (origAlpha * factor).roundToInt().coerceIn(0, 255)
        return (colorArgb and 0x00FFFFFF) or (newAlpha shl 24)
    }

    internal fun isLikelyJapaneseParagraph(text: String): Boolean {
        var kana = 0
        var visible = 0
        for (i in 0 until text.length) {
            val code = text[i].code
            if (text[i].isWhitespace() || code == 0x3000) continue
            visible++
            if (code in 0x3040..0x309F || code in 0x30A0..0x30FF || code in 0xFF66..0xFF9D) {
                kana++
            }
        }
        if (visible == 0) return false
        val ratio = kana.toFloat() / visible.toFloat()
        return kana >= 6 && ratio >= 0.25f
    }
}
